package com.yasinjahantigh.logarhythm.desktop.playback

import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.domain.library.TrackIdentity
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.playback.PlayEndReason
import com.yasinjahantigh.logarhythm.domain.playback.PlaySession
import com.yasinjahantigh.logarhythm.domain.playback.PlaySessionTracker
import com.yasinjahantigh.logarhythm.domain.playback.PlaySource
import com.yasinjahantigh.logarhythm.domain.playback.QueueOrder
import com.yasinjahantigh.logarhythm.domain.playback.ReplayGain
import com.yasinjahantigh.logarhythm.domain.playback.ReplayGainMode
import com.yasinjahantigh.logarhythm.domain.stats.ListenPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class DesktopRepeatMode {
    OFF,
    ALL,
    ONE;

    fun next(): DesktopRepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    companion object {
        fun fromRaw(raw: String?): DesktopRepeatMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OFF
    }
}

class DesktopPlaybackController(
    private val backend: DesktopAudioBackend,
    private val database: DesktopDatabase,
    private val settingsStore: DesktopSettingsStore
) {
    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _volume = MutableStateFlow(settingsStore.current.volume)
    val volume: StateFlow<Float> = _volume.asStateFlow()
    private var preMuteVolume: Float = settingsStore.current.volume.takeIf { it > 0.01f } ?: 0.85f

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(settingsStore.current.shuffleEnabled)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(DesktopRepeatMode.fromRaw(settingsStore.current.repeatMode))
    val repeatMode: StateFlow<DesktopRepeatMode> = _repeatMode.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _supportsSpeedControl = MutableStateFlow(true)
    val supportsSpeedControl: StateFlow<Boolean> = _supportsSpeedControl.asStateFlow()

    private val _seekRevision = MutableStateFlow(0L)
    val seekRevision: StateFlow<Long> = _seekRevision.asStateFlow()

    private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()

    private var sleepTimerExecutor: java.util.concurrent.ScheduledExecutorService? = null
    private var sleepTimerFuture: ScheduledFuture<*>? = null
    @Volatile
    private var sleepTimerDeadlineMs: Long = 0L

    private val seekLatchUntilMs = AtomicLong(0L)
    private val shuffleLock = Any()
    private var originalQueue: List<Track> = emptyList()
    private val playHistory = ArrayDeque<Int>()

    private var activeTrackId: String? = null
    private var activeTrackDurationMs: Long = 0L
    private var recordedActiveListen: Boolean = false

    /** Recommendation contract tracker; shares its rules with Android through shared-core. */
    private val sessionTracker = PlaySessionTracker()
    private var lastSessionFlushAtMs = 0L
    private val sessionWriter = Executors.newSingleThreadExecutor { r ->
        Thread(r, "desktop-reco-sessions").apply { isDaemon = true }
    }

    fun play(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        flushCurrentPlayEvent(completedNaturally = false)
        val original = tracks.toList()
        val startTrack = original[safeIdx]
        val targetQueue = if (_shuffleEnabled.value && original.size > 1) {
            val rest = original.filterIndexed { i, _ -> i != safeIdx }.shuffled()
            ArrayList<Track>(original.size).apply {
                add(startTrack)
                addAll(rest)
            }
        } else {
            original
        }
        val targetIdx = if (_shuffleEnabled.value && original.size > 1) 0 else safeIdx
        synchronized(shuffleLock) {
            originalQueue = original
            playHistory.clear()
        }
        _queue.value = targetQueue
        startTrackAtIndex(targetIdx)
        persistQueueSnapshot()
    }

    /** Updates the queue without interrupting playback when the active track stays the same. */
    fun replaceQueueKeepingCurrent(tracks: List<Track>, currentIndex: Int) {
        if (tracks.isEmpty()) return
        val safeIdx = currentIndex.coerceIn(0, tracks.lastIndex)
        synchronized(shuffleLock) {
            originalQueue = tracks.toList()
        }
        _queue.value = tracks.toList()
        _currentIndex.value = safeIdx
        if (_currentTrack.value?.id == tracks[safeIdx].id) {
            _currentTrack.value = tracks[safeIdx]
        }
    }

    fun playTrack(track: Track) {
        val existingIdx = _queue.value.indexOfFirst { it.id == track.id }
        if (existingIdx >= 0) {
            val cur = _currentIndex.value
            if (cur >= 0 && cur != existingIdx) {
                synchronized(shuffleLock) { playHistory.addLast(cur) }
            }
            flushCurrentPlayEvent(completedNaturally = false)
            startTrackAtIndex(existingIdx)
        } else {
            play(listOf(track), 0)
        }
    }

    fun playNextInQueue(track: Track) {
        val current = _queue.value
        if (current.isEmpty()) {
            play(listOf(track), 0)
            return
        }
        val curIdx = _currentIndex.value.coerceAtLeast(0)
        val mutable = current.toMutableList()
        val existingAfter = mutable.withIndex()
            .firstOrNull { (i, t) -> i > curIdx && t.id == track.id }
            ?.index
        if (existingAfter != null) {
            val origIdx = synchronized(shuffleLock) {
                QueueOrder.originalOccurrence(originalQueue, mutable, existingAfter).also { idx ->
                    if (idx >= 0) originalQueue = originalQueue.filterIndexed { i, _ -> i != idx }
                }
            }
            mutable.removeAt(existingAfter)
            @Suppress("UNUSED_VARIABLE")
            val ignored = origIdx
        }
        val insertIdx = (curIdx + 1).coerceAtMost(mutable.size)
        synchronized(shuffleLock) {
            originalQueue = QueueOrder.insertOriginal(originalQueue, mutable, insertIdx, track)
        }
        mutable.add(insertIdx, track)
        _queue.value = mutable
        persistQueueSnapshot()
    }

    fun addToQueue(track: Track) {
        val current = _queue.value
        if (current.isEmpty()) {
            play(listOf(track), 0)
            return
        }
        synchronized(shuffleLock) {
            originalQueue = originalQueue + track
        }
        _queue.value = current + track
        persistQueueSnapshot()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val q = _queue.value
        if (fromIndex !in q.indices || toIndex !in q.indices || fromIndex == toIndex) return
        val updated = q.toMutableList()
        val moved = updated.removeAt(fromIndex)
        updated.add(toIndex, moved)
        val cur = _currentIndex.value
        val nextCur = when {
            cur == fromIndex -> toIndex
            fromIndex < cur && toIndex >= cur -> cur - 1
            fromIndex > cur && toIndex <= cur -> cur + 1
            else -> cur
        }
        synchronized(shuffleLock) {
            if (!_shuffleEnabled.value) {
                originalQueue = updated.toList()
            }
        }
        _queue.value = updated
        _currentIndex.value = nextCur
        persistQueueSnapshot()
    }

    fun restoreSavedQueue(availableTracks: List<Track>) {
        if (_queue.value.isNotEmpty() || availableTracks.isEmpty()) return
        val cfg = settingsStore.current
        if (cfg.savedQueueTrackIds.isEmpty()) return
        val byId = availableTracks.associateBy { it.id }
        val restored = cfg.savedQueueTrackIds.mapNotNull { byId[it] }
        if (restored.isEmpty()) return
        val safeIdx = cfg.savedQueueIndex.coerceIn(0, restored.lastIndex)
        synchronized(shuffleLock) {
            originalQueue = restored
            playHistory.clear()
        }
        _queue.value = restored
        _currentIndex.value = safeIdx
        _currentTrack.value = restored[safeIdx]
        _durationMs.value = restored[safeIdx].durationMs
        _positionMs.value = 0L
        _isPlaying.value = false
    }

    private fun persistQueueSnapshot() {
        val ids = _queue.value.take(500).map { it.id }
        val idx = if (ids.isEmpty()) -1 else _currentIndex.value.coerceIn(0, ids.lastIndex)
        settingsStore.update { it.copy(savedQueueTrackIds = ids, savedQueueIndex = idx) }
    }

    fun clearError() {
        _lastError.value = null
    }

    fun removeFromQueue(index: Int) {
        val q = _queue.value
        if (index !in q.indices) return
        val cur = _currentIndex.value
        val updated = q.toMutableList()
        synchronized(shuffleLock) {
            val origIdx = QueueOrder.originalOccurrence(originalQueue, updated, index)
            if (origIdx >= 0) {
                originalQueue = originalQueue.filterIndexed { i, _ -> i != origIdx }
            }
            // Re-index playHistory entries after removal
            if (playHistory.isNotEmpty()) {
                val adjusted = ArrayDeque<Int>(playHistory.size)
                for (h in playHistory) {
                    when {
                        h < index -> adjusted.addLast(h)
                        h > index -> adjusted.addLast(h - 1)
                    }
                }
                playHistory.clear()
                playHistory.addAll(adjusted)
            }
        }
        updated.removeAt(index)
        _queue.value = updated
        if (updated.isEmpty()) {
            stop()
            return
        }
        when {
            index < cur -> {
                _currentIndex.value = cur - 1
                persistQueueSnapshot()
            }
            index == cur -> {
                flushCurrentPlayEvent(completedNaturally = false)
                val nextIdx = cur.coerceAtMost(updated.lastIndex)
                startTrackAtIndex(nextIdx)
            }
            else -> persistQueueSnapshot()
        }
    }

    fun clearQueue() {
        stop()
        synchronized(shuffleLock) {
            originalQueue = emptyList()
            playHistory.clear()
        }
        _queue.value = emptyList()
        _currentIndex.value = -1
        _currentTrack.value = null
        activeTrackId = null
        persistQueueSnapshot()
    }

    fun togglePlayPause() {
        if (_currentTrack.value == null) {
            _queue.value.firstOrNull() ?: return
            play(_queue.value, 0)
            return
        }
        if (!_isPlaying.value && activeTrackId == null && _currentIndex.value in _queue.value.indices) {
            startTrackAtIndex(_currentIndex.value)
            return
        }
        if (_isPlaying.value) pause() else resume()
    }

fun pause() {
        if (!_isPlaying.value) return
        sessionTracker.onPosition(_positionMs.value, _durationMs.value, isPlaying = false)
        _isPlaying.value = false
        backend.pause()
    }

    fun resume() {
        val track = _currentTrack.value ?: return
        if (_isPlaying.value) return
        if (recordedActiveListen) {
            // Track was already flushed (e.g., at end of queue with repeat OFF); start a fresh listen session.
            activeTrackId = track.id
            activeTrackDurationMs = track.durationMs
            recordedActiveListen = false
            beginSession(track)
        }
        _isPlaying.value = true
        backend.resume()
    }

    fun seekTo(ms: Long) {
        val dur = _durationMs.value
        val clamped = if (dur > 0L) ms.coerceIn(0L, dur) else ms.coerceAtLeast(0L)
        seekLatchUntilMs.set(System.currentTimeMillis() + 450L)
        _positionMs.value = clamped
        _seekRevision.value = _seekRevision.value + 1L
        sessionTracker.onSeek(clamped)
        backend.seekTo(clamped)
    }

    fun seekRelative(deltaMs: Long) {
        seekTo(_positionMs.value + deltaMs)
    }

    fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        if (v > 0.01f) {
            preMuteVolume = v
        }
        _volume.value = v
        backend.setVolume((v * activeReplayGainFactor * lastAppliedFadeGain).coerceIn(0f, 1f))
        settingsStore.update { it.copy(volume = v) }
    }

    fun toggleMute() {
        if (_volume.value > 0.01f) {
            preMuteVolume = _volume.value
            setVolume(0f)
        } else {
            setVolume(preMuteVolume.coerceIn(0.05f, 1f))
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val s = speed.coerceIn(0.5f, 2.0f)
        _playbackSpeed.value = s
        backend.setSpeed(s)
    }

    fun toggleShuffle() {
        val next = !_shuffleEnabled.value
        _shuffleEnabled.value = next
        settingsStore.update { it.copy(shuffleEnabled = next) }
        val visible = _queue.value
        val current = _currentTrack.value ?: return
        if (visible.isEmpty()) return
        val curIdx = _currentIndex.value.takeIf { it in visible.indices }
            ?: visible.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
        synchronized(shuffleLock) {
            if (originalQueue.isEmpty()) originalQueue = visible
            val newQueue = QueueOrder.shuffleUpcoming(visible, originalQueue, current, curIdx, next)
            _queue.value = newQueue
            _currentIndex.value = curIdx
        }
    }

    fun cycleRepeatMode() {
        val next = _repeatMode.value.next()
        _repeatMode.value = next
        settingsStore.update { it.copy(repeatMode = next.name) }
    }

    fun playNext(fromNaturalCompletion: Boolean = false) {
        val q = _queue.value
        if (q.isEmpty()) return
        val cur = _currentIndex.value
        if (fromNaturalCompletion && _repeatMode.value == DesktopRepeatMode.ONE && cur in q.indices) {
            flushCurrentPlayEvent(completedNaturally = true)
            startTrackAtIndex(cur)
            return
        }
        val nextIdx = when {
            cur + 1 < q.size -> cur + 1
            _repeatMode.value == DesktopRepeatMode.ALL -> 0
            else -> {
                flushCurrentPlayEvent(completedNaturally = fromNaturalCompletion)
                pause()
                seekTo(0L)
                return
            }
        }
        if (cur in q.indices) {
            synchronized(shuffleLock) {
                playHistory.addLast(cur)
                while (playHistory.size > 200) playHistory.removeFirst()
            }
        }
        flushCurrentPlayEvent(completedNaturally = fromNaturalCompletion)
        startTrackAtIndex(nextIdx)
    }

    fun playPrevious() {
        val q = _queue.value
        if (q.isEmpty()) return
        if (_positionMs.value > 3_500L) {
            seekTo(0L)
            return
        }
        val cur = _currentIndex.value
        val prevFromHistory = if (_shuffleEnabled.value) {
            synchronized(shuffleLock) {
                var popped: Int? = null
                while (playHistory.isNotEmpty()) {
                    val idx = playHistory.removeLast()
                    if (idx in q.indices && idx != cur) {
                        popped = idx
                        break
                    }
                }
                popped
            }
        } else null

        val prevIdx = prevFromHistory ?: when {
            cur - 1 >= 0 -> cur - 1
            _repeatMode.value == DesktopRepeatMode.ALL -> q.lastIndex
            else -> 0
        }
        flushCurrentPlayEvent(completedNaturally = false)
        startTrackAtIndex(prevIdx)
    }

    fun stop() {
        flushCurrentPlayEvent(completedNaturally = false)
        backend.stop()
        _isPlaying.value = false
        _positionMs.value = 0L
    }

    fun release() {
        cancelSleepTimer()
        sleepTimerExecutor?.shutdownNow()
        sleepTimerExecutor = null
        flushCurrentPlayEvent(completedNaturally = false)
        sessionWriter.shutdownNow()
        backend.release()
    }

    fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        val deadline = System.currentTimeMillis() + minutes * 60_000L
        sleepTimerDeadlineMs = deadline
        _sleepTimerRemainingMs.value = minutes * 60_000L
        val exec = sleepTimerExecutor ?: Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "desktop-sleep-timer").apply { isDaemon = true }
        }.also { sleepTimerExecutor = it }
        sleepTimerFuture = exec.scheduleAtFixedRate({
            val rem = sleepTimerDeadlineMs - System.currentTimeMillis()
            if (rem <= 0L) {
                cancelSleepTimer()
                pause()
            } else {
                _sleepTimerRemainingMs.value = rem
            }
        }, 1L, 1L, TimeUnit.SECONDS)
    }

    fun cancelSleepTimer() {
        sleepTimerFuture?.cancel(false)
        sleepTimerFuture = null
        sleepTimerDeadlineMs = 0L
        _sleepTimerRemainingMs.value = null
    }

    fun updateTrackMetadata(updated: Track) {
        val q = _queue.value
        val idx = q.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            _queue.value = q.toMutableList().apply { set(idx, updated) }
        }
        if (_currentTrack.value?.id == updated.id) {
            _currentTrack.value = updated
        }
    }

    @Volatile
    private var lastAppliedFadeGain: Float = 1.0f

    @Volatile
    private var activeReplayGainFactor: Float = 1.0f

    private val replayGainCache = object : LinkedHashMap<String, Pair<Float?, Float?>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Float?, Float?>>?): Boolean =
            size > 64
    }

    init {
        backend.setEqualizer(settingsStore.current.eqEnabled, settingsStore.current.eqBandsDb)
    }

    fun setEqualizer(enabled: Boolean, bandsDb: List<Float>) {
        val clamped = List(10) { idx -> bandsDb.getOrNull(idx)?.coerceIn(-12f, 12f) ?: 0f }
        backend.setEqualizer(enabled, clamped)
        settingsStore.update { it.copy(eqEnabled = enabled, eqBandsDb = clamped) }
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        settingsStore.update { it.copy(replayGainMode = mode.name) }
        val track = _currentTrack.value
        activeReplayGainFactor = if (track != null) computeReplayGainFactor(File(track.filePath), mode) else 1.0f
        backend.setVolume((_volume.value * activeReplayGainFactor * lastAppliedFadeGain).coerceIn(0f, 1f))
    }

    private fun computeReplayGainFactor(file: File, mode: ReplayGainMode): Float {
        if (mode == ReplayGainMode.OFF || !file.isFile) return 1.0f
        val (trackDb, albumDb) = readReplayGainDb(file)
        val picked = ReplayGain.pick(mode, trackDb, albumDb) ?: return 1.0f
        return ReplayGain.splitForOutput(picked, 0f).first
    }

    private fun readReplayGainDb(file: File): Pair<Float?, Float?> {
        val key = file.absolutePath
        synchronized(replayGainCache) {
            replayGainCache[key]?.let { return it }
        }
        val regex = Regex("""(?i)(replaygain_track_gain|replaygain_album_gain|r128_track_gain|r128_album_gain)\x00?=?\s*([-+]?\d+(?:[.,]\d+)?(?:\s*dB)?)""")
        var trackDb: Float? = null
        var albumDb: Float? = null
        runCatching {
            val len = file.length()
            val sampleSize = minOf(len, 65_536L).toInt()
            if (sampleSize <= 0) return@runCatching
            java.io.RandomAccessFile(file, "r").use { raf ->
                val head = ByteArray(sampleSize)
                raf.readFully(head)
                val scanText = buildString(sampleSize * 2) {
                    append(String(head, Charsets.ISO_8859_1))
                    if (len > sampleSize * 2L) {
                        val tail = ByteArray(sampleSize)
                        raf.seek(len - sampleSize)
                        raf.readFully(tail)
                        append(' ')
                        append(String(tail, Charsets.ISO_8859_1))
                    }
                }
                for (m in regex.findAll(scanText)) {
                    val tag = m.groupValues[1].lowercase()
                    val rawVal = m.groupValues[2]
                    when (tag) {
                        "replaygain_track_gain" -> if (trackDb == null) trackDb = ReplayGain.parseDb(rawVal)
                        "replaygain_album_gain" -> if (albumDb == null) albumDb = ReplayGain.parseDb(rawVal)
                        "r128_track_gain" -> if (trackDb == null) trackDb = ReplayGain.parseR128(rawVal)
                        "r128_album_gain" -> if (albumDb == null) albumDb = ReplayGain.parseR128(rawVal)
                    }
                }
            }
        }
        val result = trackDb to albumDb
        synchronized(replayGainCache) { replayGainCache[key] = result }
        return result
    }

    private fun startTrackAtIndex(index: Int) {
        val q = _queue.value
        if (index !in q.indices) return
        val track = q[index]
        _currentIndex.value = index
        _currentTrack.value = track
        _positionMs.value = 0L
        _durationMs.value = track.durationMs
        _lastError.value = null

activeTrackId = track.id
        activeTrackDurationMs = track.durationMs
        recordedActiveListen = false
        beginSession(track)
        _isPlaying.value = true
        persistQueueSnapshot()

        val file = File(track.filePath)
        val rgMode = ReplayGainMode.from(settingsStore.current.replayGainMode)
        activeReplayGainFactor = computeReplayGainFactor(file, rgMode)
        val fadeSec = settingsStore.current.crossfadeSec.coerceIn(0, 8)
        val initialVol = if (fadeSec > 0) (_volume.value * activeReplayGainFactor * 0.2f) else (_volume.value * activeReplayGainFactor)
        lastAppliedFadeGain = if (fadeSec > 0) 0.2f else 1.0f

        backend.play(
            file = file,
            knownDurationMs = track.durationMs,
            volume = initialVol,
            speed = _playbackSpeed.value,
onProgress = { pos, dur ->
                if (System.currentTimeMillis() >= seekLatchUntilMs.get()) {
                    _positionMs.value = pos
                }
                if (dur > 0L) {
                    _durationMs.value = dur
                    activeTrackDurationMs = dur
                }
                if (_isPlaying.value) {
                    sessionTracker.onPosition(pos, activeTrackDurationMs, isPlaying = true)
                    val flushNow = System.currentTimeMillis()
                    if (flushNow - lastSessionFlushAtMs >= SESSION_FLUSH_INTERVAL_MS) {
                        lastSessionFlushAtMs = flushNow
                        sessionTracker.snapshot(flushNow)?.let(::persistSession)
                    }
                }
                val activeFadeMs = settingsStore.current.crossfadeSec.coerceIn(0, 8) * 1000L
                if (activeFadeMs > 0L) {
                    val gain = when {
                        pos < activeFadeMs -> 0.15f + 0.85f * (pos.toFloat() / activeFadeMs.toFloat())
                        dur > activeFadeMs * 2L && pos > (dur - activeFadeMs) ->
                            ((dur - pos).coerceAtLeast(0L).toFloat() / activeFadeMs.toFloat()).coerceIn(0.15f, 1.0f)
                        else -> 1.0f
                    }
                    if (kotlin.math.abs(gain - lastAppliedFadeGain) >= 0.04f || (gain == 1.0f && lastAppliedFadeGain < 1.0f)) {
                        lastAppliedFadeGain = gain
                        backend.setVolume((_volume.value * activeReplayGainFactor * gain).coerceIn(0f, 1f))
                    }
                } else if (lastAppliedFadeGain < 1.0f) {
                    lastAppliedFadeGain = 1.0f
                    backend.setVolume((_volume.value * activeReplayGainFactor).coerceIn(0f, 1f))
                }
            },
            onCompleted = {
                playNext(fromNaturalCompletion = true)
            },
            onError = { err ->
                _lastError.value = err
                _isPlaying.value = false
            }
        )
        _supportsSpeedControl.value = backend.supportsSpeedControl
    }

private fun beginSession(track: Track) {
        sessionTracker.finish(PlayEndReason.SKIPPED)?.let(::persistSession)
        val source = if (_shuffleEnabled.value) PlaySource.SHUFFLE else PlaySource.MANUAL
        sessionTracker.begin(
            track = track,
            trackKey = TrackIdentity.trackKey(track.artist, track.title),
            source = source
        )
        lastSessionFlushAtMs = System.currentTimeMillis()
    }

    private fun persistSession(session: PlaySession) {
        runCatching {
            sessionWriter.execute { runCatching { database.upsertPlaySession(session) } }
        }
    }

    private fun flushCurrentPlayEvent(completedNaturally: Boolean) {
        val tid = activeTrackId ?: return
        if (recordedActiveListen) return
        val listened = sessionTracker.liveActivePlayMs.coerceAtLeast(0L)
        if (!completedNaturally && listened < ListenPolicy.MIN_SKIP_SIGNAL_MS) {
            sessionTracker.finish(PlayEndReason.SKIPPED)?.let(::persistSession)
            return
        }
        val countsAsPlay = completedNaturally || ListenPolicy.classify(listened, activeTrackDurationMs) == ListenPolicy.Outcome.PLAY
        recordedActiveListen = true
        val track = _currentTrack.value?.takeIf { it.id == tid }
        runCatching {
            database.recordPlayEvent(
                trackId = tid,
                listenedMs = listened,
                skipped = !countsAsPlay,
                title = track?.title.orEmpty(),
                artist = track?.artist.orEmpty(),
                album = track?.album.orEmpty(),
                durationMs = activeTrackDurationMs
            )
        }
        val reason = if (completedNaturally) PlayEndReason.COMPLETED else PlayEndReason.SKIPPED
        sessionTracker.finish(reason)?.let(::persistSession)
    }

    private companion object {
        const val SESSION_FLUSH_INTERVAL_MS = 20_000L
    }
}
