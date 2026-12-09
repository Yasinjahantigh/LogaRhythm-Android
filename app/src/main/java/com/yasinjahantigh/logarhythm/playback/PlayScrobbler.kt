package com.yasinjahantigh.logarhythm.playback

import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.domain.library.TrackIdentity
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.playback.PlayEndReason
import com.yasinjahantigh.logarhythm.domain.playback.PlaySession
import com.yasinjahantigh.logarhythm.domain.playback.PlaySessionTracker
import com.yasinjahantigh.logarhythm.domain.repository.PlaySessionRepository
import com.yasinjahantigh.logarhythm.domain.repository.StatsRepository
import com.yasinjahantigh.logarhythm.domain.stats.ListenPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlayScrobbler @Inject constructor(
    private val statsRepository: StatsRepository,
    private val preferencesManager: PreferencesManager,
    private val playSessionRepository: PlaySessionRepository,
    private val playOriginTracker: PlayOriginTracker
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    @Volatile
    private var isPrivateSession = false

    init {
        ioScope.launch {
            preferencesManager.privateSession.collect { isPrivateSession = it }
        }
        ioScope.launch {
            // Keep the local session table bounded; uploaded rows are only kept for diagnostics.
            runCatching {
                playSessionRepository.pruneUploadedBefore(
                    System.currentTimeMillis() - SESSION_RETENTION_MS
                )
            }
        }
    }

    private var currentTrackId: String? = null
    private var currentDurationMs = 0L
    private var currentTrackListenedMs = 0L
    private var lastTickTimestamp = 0L
    private var lastKnownPositionMs = 0L

    private var recordedTimestamp = 0L
    private var lastFlushedListenedMs = 0L

    private val sessionTracker = PlaySessionTracker()
    private var sessionTrackId: String? = null
    private var lastSessionFlushAtMs = 0L
    private var naturalEndHandled = false

    /**
     * Avoids resetting listen progress when a queue is rebuilt around the same playing track.
     * Explicitly replaying a track from the UI or advancing passes force=true to begin a new listening session.
     */
    fun onTrackChanged(trackId: String? = null, force: Boolean = false) {
        if (!force && trackId == currentTrackId) return
        finalizeCurrent()
        finishSession(PlayEndReason.SKIPPED)
        currentTrackId = trackId
        currentDurationMs = 0L
        currentTrackListenedMs = 0L
        recordedTimestamp = 0L
        lastFlushedListenedMs = 0L
        lastTickTimestamp = System.currentTimeMillis()
        lastKnownPositionMs = 0L
        lastSessionFlushAtMs = 0L
        naturalEndHandled = false
    }

    /**
     * Called when the current track repeats/loops back to the start (e.g. repeat mode ONE,
     * single-track playlist repeat, or track position discontinuity).
     * Finalizes the completed play and begins a fresh session for the next repetition.
     */
    fun onTrackLooped(trackId: String? = null) {
        val targetId = trackId ?: currentTrackId ?: return
        if (recordedTimestamp != 0L) {
            finalizeCurrent()
        }
        finishSession(PlayEndReason.COMPLETED)
        currentTrackId = targetId
        currentTrackListenedMs = 0L
        recordedTimestamp = 0L
        lastFlushedListenedMs = 0L
        lastTickTimestamp = System.currentTimeMillis()
        lastKnownPositionMs = 0L
        lastSessionFlushAtMs = 0L
        naturalEndHandled = false
    }

    fun onTick(isPlaying: Boolean, track: Track?, durationMs: Long, positionMs: Long = -1L) {
        val now = System.currentTimeMillis()
        if (currentTrackId == null && track != null) currentTrackId = track.id
        if (isPlaying && track != null && track.id == currentTrackId) {
            val dur = if (track.durationMs > 0L) track.durationMs else durationMs
            currentDurationMs = dur
            ensureSession(track, dur, now)

            // Fallback loop detection: only if position wrapped around from near-end back to the start.
            val nearEndThreshold = (dur * 0.80).toLong().coerceAtLeast(ListenPolicy.playThresholdMs(dur))
            if (positionMs in 0L..3_000L &&
                dur > 10_000L &&
                lastKnownPositionMs >= nearEndThreshold
            ) {
                onTrackLooped(track.id)
            }

            val wallDelta = if (lastTickTimestamp > 0L) (now - lastTickTimestamp).coerceIn(0L, 1_500L) else 500L
            val delta = if (positionMs > lastKnownPositionMs && lastKnownPositionMs >= 0L) {
                (positionMs - lastKnownPositionMs).coerceIn(0L, 1_500L)
            } else {
                wallDelta.coerceIn(0L, 1_000L)
            }
            currentTrackListenedMs += delta
            if (positionMs >= 0L) {
                lastKnownPositionMs = positionMs
            }
            if (positionMs >= 0L) {
                sessionTracker.onPosition(positionMs, dur, isPlaying = true, nowMs = now)
            }
            maybeRecordPlay(track.id, now)
            maybeFlush(track.id)
            maybeFlushSession(now)
        } else if (!isPlaying && positionMs >= 0L) {
            // Paused or buffering: keep the playhead but never add active time.
            sessionTracker.onPosition(positionMs, currentDurationMs, isPlaying = false, nowMs = now)
            // Android has no "ended" callback in the scrobbler; a playhead parked at the end is the signal.
            if (!naturalEndHandled &&
                track != null &&
                currentDurationMs > 20_000L &&
                positionMs >= currentDurationMs - 2_000L
            ) {
                naturalEndHandled = true
                finalizeCurrent()
                finishSession(PlayEndReason.COMPLETED)
            }
        }
        lastTickTimestamp = now
    }

    private fun ensureSession(track: Track, durationMs: Long, now: Long) {
        if (isPrivateSession) return
        if (sessionTrackId == track.id && sessionTracker.isActive) return
        finishSession(PlayEndReason.SKIPPED)
        val origin = playOriginTracker.current()
        sessionTracker.begin(
            track = track,
            trackKey = TrackIdentity.trackKey(track.artist, track.title),
            source = origin.source,
            nowMs = now
        )
        if (durationMs > 0L) sessionTracker.setDuration(durationMs, nowMs = now)
        sessionTrackId = track.id
        lastSessionFlushAtMs = now
        naturalEndHandled = false
    }

    private fun maybeRecordPlay(trackId: String, now: Long) {
        if (isPrivateSession) return
        if (recordedTimestamp != 0L) return
        if (currentTrackListenedMs < ListenPolicy.playThresholdMs(currentDurationMs)) return
        recordedTimestamp = now
        lastFlushedListenedMs = currentTrackListenedMs
        val listened = currentTrackListenedMs
        val timestamp = now
        ioScope.launch {
            statsRepository.recordPlayEvent(
                PlayEvent(trackId = trackId, timestamp = timestamp, listenedMs = listened)
            )
        }
    }

    /** Keeps the stored listened time close to reality even if the process is killed mid-track. */
    private fun maybeFlush(trackId: String) {
        if (isPrivateSession) return
        if (recordedTimestamp == 0L) return
        if (currentTrackListenedMs - lastFlushedListenedMs < FLUSH_INTERVAL_MS) return
        lastFlushedListenedMs = currentTrackListenedMs
        val listened = currentTrackListenedMs
        val timestamp = recordedTimestamp
        ioScope.launch { statsRepository.updatePlayEventListened(trackId, timestamp, listened) }
    }

    /**
     * Periodic session snapshot so a killed process still keeps a recent session. The final
     * revision replaces it because the event id is stable and the server deduplicates by event id.
     */
    private fun maybeFlushSession(now: Long) {
        if (isPrivateSession) return
        if (!sessionTracker.isActive) return
        if (now - lastSessionFlushAtMs < SESSION_FLUSH_INTERVAL_MS) return
        lastSessionFlushAtMs = now
        val snapshot = sessionTracker.snapshot(nowMs = now) ?: return
        persist(snapshot)
    }

    private fun finishSession(reason: PlayEndReason) {
        if (isPrivateSession) {
            sessionTrackId = null
            return
        }
        val session = sessionTracker.finish(reason) ?: run {
            sessionTrackId = null
            return
        }
        sessionTrackId = null
        persist(session)
    }

    private fun persist(session: PlaySession) {
        ioScope.launch { runCatching { playSessionRepository.upsert(session) } }
    }

    private fun finalizeCurrent() {
        if (isPrivateSession) return
        val trackId = currentTrackId ?: return
        val listened = currentTrackListenedMs
        if (recordedTimestamp != 0L) {
            if (listened > lastFlushedListenedMs) {
                val timestamp = recordedTimestamp
                ioScope.launch { statsRepository.updatePlayEventListened(trackId, timestamp, listened) }
            }
            return
        }
        if (ListenPolicy.classify(listened, currentDurationMs) == ListenPolicy.Outcome.SKIP) {
            val timestamp = System.currentTimeMillis()
            ioScope.launch {
                statsRepository.recordPlayEvent(
                    PlayEvent(trackId = trackId, timestamp = timestamp, listenedMs = listened, skipped = true)
                )
            }
        }
    }

    private companion object {
        const val FLUSH_INTERVAL_MS = 20_000L
        const val SESSION_FLUSH_INTERVAL_MS = 20_000L
        const val SESSION_RETENTION_MS = 400L * 24L * 60L * 60L * 1000L
    }
}
