package com.yasinjahantigh.logarhythm.feature.lyrics

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsTranslationService
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.data.sync.SyncManager
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsInstrumentalDetector
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMismatch
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncErrors
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncPrompt
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncPromptPolicy
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.LyricsRepository
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer
import com.yasinjahantigh.logarhythm.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val playerController: PlayerController,
    private val lyricsRepository: LyricsRepository,
    private val preferencesManager: PreferencesManager,
    private val lyricsTranslationService: LyricsTranslationService,
    private val syncManager: SyncManager,
    private val syncApiClient: SyncApiClient,
    private val trackRepository: TrackRepository,
    private val lyricsSyncManager: com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncManager,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    val currentTrack: StateFlow<Track?> = combine(
        playerController.currentTrack,
        syncManager.controlledRemoteDeviceId,
        syncManager.state,
        trackRepository.getAllTracks()
    ) { localTrack, remoteId, syncState, allTracks ->
        val remotePeer = remoteId?.let { id -> syncState.room?.devices?.firstOrNull { it.deviceId == id } }
        val rls = remotePeer?.listeningState
        if (remoteId != null && rls != null) {
            val matchedId = SyncTrackMatcher.buildIndex(allTracks).match(rls.artist, rls.title, rls.durationMs).localTrackId
            val matched = matchedId?.let { mid -> allTracks.firstOrNull { it.id == mid } }
            matched ?: Track(
                id = "remote_${TrackKeyNormalizer.titleKey(rls.artist, rls.title)}",
                title = rls.title,
                artist = rls.artist,
                album = rls.album,
                durationMs = rls.durationMs,
                artworkUri = rls.artworkUrl.takeIf { it.startsWith("https://") },
                sourceType = SourceType.WEB,
                uri = ""
            )
        } else {
            localTrack
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), playerController.currentTrack.value)

    private val remoteClockTicker = syncManager.controlledRemoteDeviceId.flatMapLatest { id ->
        if (id == null) {
            flowOf(0L)
        } else {
            flow {
                while (true) {
                    emit(System.currentTimeMillis())
                    delay(250L)
                }
            }
        }
    }

    private val positionMs: StateFlow<Long> = combine(
        playerController.position,
        syncManager.controlledRemoteDeviceId,
        syncManager.state,
        remoteClockTicker
    ) { localPos, remoteId, syncState, nowMs ->
        val rls = remoteId?.let { id -> syncState.room?.devices?.firstOrNull { it.deviceId == id }?.listeningState }
        rls?.estimatedPositionMs(nowMs) ?: localPos
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), playerController.position.value)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isManualEditOpen = MutableStateFlow(false)
    val isManualEditOpen: StateFlow<Boolean> = _isManualEditOpen.asStateFlow()

    private val _lyricsCandidates = MutableStateFlow<List<com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate>>(emptyList())
    val lyricsCandidates: StateFlow<List<com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate>> = _lyricsCandidates.asStateFlow()

    private val _isSearchingCandidates = MutableStateFlow(false)
    val isSearchingCandidates: StateFlow<Boolean> = _isSearchingCandidates.asStateFlow()

    private val _showCandidatePicker = MutableStateFlow(false)
    val showCandidatePicker: StateFlow<Boolean> = _showCandidatePicker.asStateFlow()

    private val _saveMessage = MutableStateFlow<String?>(null)
    val saveMessage: StateFlow<String?> = _saveMessage.asStateFlow()

    private val _translatedLines = MutableStateFlow<List<String>?>(null)
    val translatedLines: StateFlow<List<String>?> = _translatedLines.asStateFlow()

    private val _isTranslating = MutableStateFlow(false)
    val isTranslating: StateFlow<Boolean> = _isTranslating.asStateFlow()

    private val _translationFailed = MutableStateFlow(false)
    val translationFailed: StateFlow<Boolean> = _translationFailed.asStateFlow()

    private val _isLyricsSyncRunning = MutableStateFlow(false)
    val isLyricsSyncRunning: StateFlow<Boolean> = _isLyricsSyncRunning.asStateFlow()

    private val _syncingTrackId = MutableStateFlow<String?>(null)
    val syncingTrackId: StateFlow<String?> = _syncingTrackId.asStateFlow()

    private val _isGeneratingLyrics = MutableStateFlow(false)
    val isGeneratingLyrics: StateFlow<Boolean> = _isGeneratingLyrics.asStateFlow()

    private val _lyricsSyncProgress = MutableStateFlow(0f)
    val lyricsSyncProgress: StateFlow<Float> = _lyricsSyncProgress.asStateFlow()

    private val _lyricsSyncMessage = MutableStateFlow<String?>(null)
    val lyricsSyncMessage: StateFlow<String?> = _lyricsSyncMessage.asStateFlow()

    private val _isLyricsSyncModelDownloading = MutableStateFlow(false)
    val isLyricsSyncModelDownloading: StateFlow<Boolean> = _isLyricsSyncModelDownloading.asStateFlow()

    private val _lyricsSyncPrompt = MutableStateFlow<LyricsSyncPrompt?>(null)
    val lyricsSyncPrompt: StateFlow<LyricsSyncPrompt?> = _lyricsSyncPrompt.asStateFlow()
    private val lyricsSyncPromptPolicy = LyricsSyncPromptPolicy()

    val isLyricsSyncModelAvailable: StateFlow<Boolean> = lyricsSyncManager.modelAvailability
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), lyricsSyncManager.isModelAvailable)

    /** True when the TinyASR model is downloaded and the native engine can run. */
    val isLyricsSyncAvailable: StateFlow<Boolean> =
        combine(lyricsSyncManager.modelAvailability, preferencesManager.isLyricsSyncEnabled) { model, enabled ->
            model && enabled
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private var loadJob: Job? = null
    private var translateJob: Job? = null
    private var syncJob: Job? = null

    // Reactive flow of lyrics for the currently active track
    val currentLyrics: StateFlow<Lyrics?> = currentTrack.flatMapLatest { track ->
        if (track == null) flowOf(null) else lyricsRepository.getLyrics(track)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isAnyOnlineEnabled: StateFlow<Boolean> = preferencesManager.anyLyricsSourceEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val lyricsLineSpacingDp: StateFlow<Float> = preferencesManager.lyricsLineSpacing
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 12f)

    fun setLyricsLineSpacing(spacingDp: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesManager.setLyricsLineSpacing(spacingDp)
        }
    }

    /** Live playback position; only the active karaoke line collects it. */
    val livePositionMs: StateFlow<Long> = positionMs

    /** The user's timing correction for the current song (positive = lyrics appear earlier). */
    val offsetMs: StateFlow<Long> = currentTrack.flatMapLatest { track ->
        if (track == null) flowOf(0L) else lyricsRepository.getOffset(track.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    /** True when the song's lyrics were hidden by the user; the UI then offers "Restore". */
    val isHidden: StateFlow<Boolean> = combine(currentTrack, lyricsRepository.getHiddenTrackIds()) { track, hidden ->
        track != null && track.id in hidden
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        viewModelScope.launch {
            combine(
                currentTrack,
                currentLyrics,
                preferencesManager.isLyricsSyncPromptEnabled,
                _isLyricsSyncRunning,
                _isLoading
            ) { track, lyrics, promptsEnabled, isRunning, isLoading ->
                val hasUnsyncedLyrics = lyrics != null && !lyrics.isEmpty && !lyrics.isSynced
                PromptUpdate(track, hasUnsyncedLyrics, promptsEnabled, isRunning || isLoading)
            }.collect { update ->
                val active = _lyricsSyncPrompt.value
                if (active != null && (active.trackId != update.track?.id || !update.hasUnsyncedLyrics)) {
                    _lyricsSyncPrompt.value = null
                }
                val track = update.track
                if (track != null && lyricsSyncPromptPolicy.shouldOffer(
                        trackId = track.id,
                        hasUnsyncedLyrics = update.hasUnsyncedLyrics,
                        promptsEnabled = update.promptsEnabled,
                        isBusy = update.isBusy
                    )
                ) {
                    _lyricsSyncPrompt.value = LyricsSyncPrompt(
                        track.id,
                        track.title,
                        lyricsSyncManager.isModelAvailable
                    )
                }
            }
        }
    }

    private data class PromptUpdate(
        val track: Track?,
        val hasUnsyncedLyrics: Boolean,
        val promptsEnabled: Boolean,
        val isBusy: Boolean
    )

    fun requestLyricsSyncPrompt() {
        val track = currentTrack.value ?: return
        val lyrics = currentLyrics.value ?: return
        if (lyrics.isEmpty || lyrics.isSynced) return
        if (track.id.isBlank()) return
        if (track.sourceType != SourceType.LOCAL || track.uri.isBlank()) {
            _lyricsSyncMessage.value = "lyrics_sync_no_local_audio"
            return
        }
        _lyricsSyncPrompt.value = LyricsSyncPrompt(track.id, track.title, lyricsSyncManager.isModelAvailable)
    }

    fun dismissLyricsSyncPrompt(permanently: Boolean = false) {
        _lyricsSyncPrompt.value = null
        if (permanently) {
            viewModelScope.launch { preferencesManager.setLyricsSyncPromptEnabled(false) }
        }
    }

    fun confirmLyricsSyncPrompt() {
        val trackId = _lyricsSyncPrompt.value?.trackId ?: return
        _lyricsSyncPrompt.value = null
        downloadModelAndSyncCurrentLyrics(currentTrack.value?.takeIf { it.id == trackId })
    }

    /** Synced lyrics whose timestamps cannot fit this song's length: probably the wrong song. */
    val lyricsMismatch: StateFlow<Boolean> =
        combine(currentLyrics, currentTrack, preferencesManager.dismissedMismatchTrackIds) { lyrics, track, dismissed ->
            lyrics != null && lyrics.isSynced && track != null &&
                track.id !in dismissed &&
                LyricsMismatch.isLikely(lyrics.lines, track.durationMs)
        }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** Stops showing the mismatch warning for this song; a newly saved version warns again. */
    fun dismissLyricsMismatch() {
        val trackId = currentTrack.value?.id ?: return
        viewModelScope.launch(Dispatchers.IO) { preferencesManager.dismissLyricsMismatch(trackId) }
    }

    // Derived active line index based on live player position
    val activeLineIndex: StateFlow<Int> = combine(currentLyrics, positionMs, offsetMs) { lyrics, pos, offset ->
        if (lyrics != null && lyrics.isSynced && lyrics.lines.isNotEmpty()) {
            findActiveLineIndex(lyrics.lines, pos + offset)
        } else {
            -1
        }
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), -1)

    val translateLang: StateFlow<String> = preferencesManager.lyricsTranslateLang
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    fun setTranslateLanguage(lang: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesManager.setLyricsTranslateLang(lang)
        }
    }

    /** True when synced playback is currently inside an instrumental intro, interlude, or outro break. */
    val isInstrumentalSilence: StateFlow<Boolean> = combine(
        currentLyrics,
        activeLineIndex,
        positionMs,
        offsetMs,
        currentTrack,
        playerController.isPlaying
    ) { values ->
        val lyrics = values[0] as Lyrics?
        val activeIdx = values[1] as Int
        val pos = values[2] as Long
        val offset = values[3] as Long
        val track = values[4] as Track?
        val playing = values[5] as Boolean
        if (!playing || lyrics == null || !lyrics.isSynced || lyrics.lines.isEmpty()) {
            false
        } else {
            LyricsInstrumentalDetector.findActiveGap(
                lines = lyrics.lines,
                activeIndex = activeIdx,
                effectivePosMs = pos + offset,
                trackDurationMs = track?.durationMs ?: 0L
            ) != null
        }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        viewModelScope.launch {
            combine(
                currentTrack,
                _isLoading,
                currentLyrics,
                isHidden,
                lyricsMismatch,
                _translatedLines,
                _translationFailed
            ) { values ->
                val track = values[0] as Track?
                val loading = values[1] as Boolean
                val lyrics = values[2] as Lyrics?
                val hidden = values[3] as Boolean
                val mismatch = values[4] as Boolean
                @Suppress("UNCHECKED_CAST")
                val translated = values[5] as List<String>?
                val transFail = values[6] as Boolean
                com.yasinjahantigh.logarhythm.data.analytics.AppDiagnosticContext.onLyricsState(
                    trackId = track?.id,
                    loading = loading,
                    hasLyrics = lyrics != null && !lyrics.isEmpty,
                    isSynced = lyrics?.isSynced == true,
                    lineCount = lyrics?.lines?.size ?: lyrics?.plainText?.lines()?.count { it.isNotBlank() } ?: 0,
                    source = lyrics?.source,
                    hidden = hidden,
                    mismatch = mismatch,
                    translatedCount = translated?.size ?: 0,
                    translationFailed = transFail
                )
            }.collect {}
        }
        // Automatically attempt to discover/load lyrics when track changes
        viewModelScope.launch {
            currentTrack.collect { track ->
                if (track != null) {
                    loadLyricsForTrack(track)
                }
            }
        }
        viewModelScope.launch {
            combine(currentTrack, currentLyrics, translateLang) { track, lyrics, lang ->
                Triple(track, lyrics, lang)
            }.collect { (track, lyrics, lang) ->
                translateJob?.cancel()
                if (track == null || lyrics == null || lyrics.isEmpty || lang.isBlank()) {
                    _translatedLines.value = null
                    _isTranslating.value = false
                    _translationFailed.value = false
                } else {
                    translateJob = launch {
                        _isTranslating.value = true
                        _translationFailed.value = false
                        try {
                            val lines = lyricsTranslationService.translateLyrics(track.id, lyrics, lang)
                            _translatedLines.value = lines
                            _translationFailed.value = lines == null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            _translatedLines.value = null
                            _translationFailed.value = true
                        } finally {
                            _isTranslating.value = false
                        }
                    }
                }
            }
        }
    }

    private fun loadLyricsForTrack(track: Track) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _isLoading.value = true
            try {
                lyricsRepository.loadLyrics(track)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep cached/empty state on transient online failure
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun nudgeOffset(deltaMs: Long) {
        val track = currentTrack.value ?: return
        val next = (offsetMs.value + deltaMs).coerceIn(-30_000L, 30_000L)
        viewModelScope.launch(Dispatchers.IO) { lyricsRepository.setOffset(track.id, next) }
    }

    fun setOffset(targetMs: Long) {
        val track = currentTrack.value ?: return
        val clamped = targetMs.coerceIn(-30_000L, 30_000L)
        viewModelScope.launch(Dispatchers.IO) { lyricsRepository.setOffset(track.id, clamped) }
    }

    fun syncLineToCurrentPosition(lineTimestampMs: Long): Long? {
        val track = currentTrack.value ?: return null
        val currentPos = livePositionMs.value
        val newOffset = (lineTimestampMs - currentPos).coerceIn(-30_000L, 30_000L)
        viewModelScope.launch(Dispatchers.IO) { lyricsRepository.setOffset(track.id, newOffset) }
        return newOffset
    }

    fun resetOffset() {
        val track = currentTrack.value ?: return
        viewModelScope.launch(Dispatchers.IO) { lyricsRepository.setOffset(track.id, 0L) }
    }

    /** Un-hides lyrics and looks them up again, so wrong lyrics never trap the user. */
    fun restoreLyrics() {
        val track = currentTrack.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            lyricsRepository.resetLyricsToDefault(track.id)
            loadLyricsForTrack(track)
        }
    }

    val isPlaying: StateFlow<Boolean> = playerController.isPlaying
    val trackDurationMs: StateFlow<Long> = playerController.duration
    val playbackSpeed: StateFlow<Float> = playerController.playbackSpeed

    fun togglePlayPause() {
        if (playerController.isPlaying.value) {
            playerController.pause()
        } else {
            playerController.resume()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        playerController.setPlaybackSpeed(speed.coerceIn(0.5f, 2.0f))
    }

    fun seekTo(positionMs: Long) {
        val remoteId = syncManager.controlledRemoteDeviceId.value
        if (remoteId != null) {
            viewModelScope.launch {
                syncManager.sendDeviceCommand(remoteId, "seek", positionMs.coerceAtLeast(0L))
            }
        } else {
            playerController.seekTo(positionMs)
        }
    }

    fun setManualEditOpen(open: Boolean) {
        _isManualEditOpen.value = open
    }

    fun saveManualLyrics(content: String, targetTrack: Track? = currentTrack.value) {
        val track = targetTrack ?: return
        val trimmed = content.trim()
        if (trimmed.isBlank()) {
            _saveMessage.value = "failed"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            val embedded: Boolean? = try {
                lyricsRepository.saveLyrics(track, trimmed, "user_manual")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null // A thrown cache write is not a successful cache-only save.
            } finally {
                _isLoading.value = false
            }
            _saveMessage.value = when (embedded) {
                true -> "embedded"
                false -> "cached_only"
                null -> "failed"
            }
            if (embedded != null) {
                preferencesManager.clearLyricsMismatchDismissal(track.id)
                _isManualEditOpen.value = false
            }
        }
    }

    fun saveTimestampedLines(lines: List<LyricLine>, targetTrack: Track? = currentTrack.value) {
        val formatted = LrcParser.formatLines(lines)
        if (formatted.isBlank()) return
        saveManualLyrics(formatted, targetTrack)
    }

    /**
     * Aligns the currently loaded lyrics with the track's audio using the on-device TinyASR
     * engine and stores the resulting LRC.
     */
    fun syncCurrentLyrics(targetTrack: Track? = currentTrack.value) {
        startLyricsSync(targetTrack, downloadModel = false)
    }

    fun downloadModelAndSyncCurrentLyrics(targetTrack: Track? = currentTrack.value) {
        startLyricsSync(targetTrack, downloadModel = true)
    }

    fun cancelLyricsSync() {
        syncJob?.cancel()
        syncJob = null
        _syncingTrackId.value = null
        _isLyricsSyncRunning.value = false
        _isGeneratingLyrics.value = false
        _isLyricsSyncModelDownloading.value = false
        _lyricsSyncProgress.value = 0f
    }

    private fun startLyricsSync(targetTrack: Track?, downloadModel: Boolean) {
        val track = targetTrack ?: return
        if (_isLyricsSyncRunning.value) return
        syncJob?.cancel()
        syncJob = viewModelScope.launch(Dispatchers.Default) {
            _isLyricsSyncRunning.value = true
            _syncingTrackId.value = track.id
            _lyricsSyncProgress.value = 0f
            _lyricsSyncMessage.value = null
            try {
                withTimeout(600_000L) {
                    var progressOffset = 0f
                    var progressScale = 1f
                    if (downloadModel) {
                        if (!lyricsSyncManager.isModelAvailable) {
                            _isLyricsSyncModelDownloading.value = true
                            val downloaded = lyricsSyncManager.downloadModel { ratio ->
                                _lyricsSyncProgress.value = ratio * 0.2f
                            }
                            preferencesManager.setTinyasrModelDownloaded(downloaded)
                            lyricsSyncManager.modelPath?.let { preferencesManager.setTinyasrModelPath(it) }
                            _isLyricsSyncModelDownloading.value = false
                            if (!downloaded) {
                                _lyricsSyncMessage.value = "lyrics_sync_download_failed"
                                return@withTimeout
                            }
                            progressOffset = 0.2f
                            progressScale = 0.8f
                        }
                        preferencesManager.setLyricsSyncEnabled(true)
                    }

                    val plain = lyricsRepository.loadSyncSourceText(track)
                    if (plain.isBlank()) {
                        _lyricsSyncMessage.value = "lyrics_sync_no_text"
                        return@withTimeout
                    }

                    when (
                        val result = lyricsSyncManager.syncExistingLyrics(track, plain) { ratio ->
                            _lyricsSyncProgress.value = progressOffset + ratio * progressScale
                        }
                    ) {
                        is com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncResult.Success -> {
                            if (result.lrcContent.isBlank()) {
                                _lyricsSyncMessage.value = "lyrics_sync_no_alignment"
                                return@withTimeout
                            }
                            val embedded = lyricsRepository.saveSyncedLyrics(
                                track = track,
                                lrcContent = result.lrcContent,
                                originalText = plain,
                                source = "tinyasr_sync"
                            )
                            if (embedded) preferencesManager.clearLyricsMismatchDismissal(track.id)
                            _lyricsSyncMessage.value = when {
                                result.approximate && embedded -> "lyrics_sync_approximate_saved"
                                result.approximate -> "lyrics_sync_approximate_cached"
                                embedded -> "lyrics_sync_saved"
                                else -> "lyrics_sync_cached"
                            }
                        }
                        is com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncResult.Failure -> {
                            _lyricsSyncMessage.value = syncFailureMessageKey(result.error)
                        }
                    }
                }
            } catch (_: TimeoutCancellationException) {
                _lyricsSyncMessage.value = "lyrics_sync_failed:timeout"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _lyricsSyncMessage.value = "lyrics_sync_failed:${error.message ?: "unknown"}"
            } finally {
                _isLyricsSyncModelDownloading.value = false
                _isLyricsSyncRunning.value = false
                _syncingTrackId.value = null
                _lyricsSyncProgress.value = 0f
                syncJob = null
            }
        }
    }

    /**
     * Fallback path for tracks without lyrics: transcribe the audio on-device, align the kept
     * transcript timings, and store the result without overwriting existing lyrics.
     */
    fun generateLyricsFromAudio(targetTrack: Track? = currentTrack.value) {
        val track = targetTrack ?: return
        if (_isLyricsSyncRunning.value) return
        if (track.sourceType != SourceType.LOCAL || track.uri.isBlank()) {
            _lyricsSyncMessage.value = "lyrics_sync_no_local_audio"
            return
        }
        syncJob?.cancel()
        syncJob = viewModelScope.launch(Dispatchers.Default) {
            _isLyricsSyncRunning.value = true
            _syncingTrackId.value = track.id
            _isGeneratingLyrics.value = true
            _lyricsSyncProgress.value = 0f
            _lyricsSyncMessage.value = null
            try {
                withTimeout(600_000L) {
                    // Never replace existing lyrics with a transcription. The user can delete/edit
                    // the current lyrics first if they explicitly want a fresh draft.
                    val existing = lyricsRepository.getLyrics(track).first()
                    if (existing != null && !existing.isEmpty) {
                        _lyricsSyncMessage.value = "lyrics_sync_already_has_lyrics"
                        return@withTimeout
                    }

                    var progressOffset = 0f
                    var progressScale = 1f
                    if (!lyricsSyncManager.isModelAvailable) {
                        _isLyricsSyncModelDownloading.value = true
                        val downloaded = lyricsSyncManager.downloadModel { ratio ->
                            _lyricsSyncProgress.value = ratio * 0.2f
                        }
                        preferencesManager.setTinyasrModelDownloaded(downloaded)
                        lyricsSyncManager.modelPath?.let { preferencesManager.setTinyasrModelPath(it) }
                        _isLyricsSyncModelDownloading.value = false
                        if (!downloaded) {
                            _lyricsSyncMessage.value = "lyrics_sync_download_failed"
                            return@withTimeout
                        }
                        progressOffset = 0.2f
                        progressScale = 0.8f
                    }

                    when (
                        val result = lyricsSyncManager.generateLyricsFromAudio(track) { ratio ->
                            _lyricsSyncProgress.value = progressOffset + ratio * progressScale
                        }
                    ) {
                        is com.yasinjahantigh.logarhythm.domain.lyrics.LyricsDraftResult.Success -> {
                            val draftText = result.draft.lines.joinToString("\n").trim()
                            if (draftText.isBlank()) {
                                _lyricsSyncMessage.value = "lyrics_sync_no_speech"
                                return@withTimeout
                            }
                            // The draft already carries the ASR transcript; re-aligning it against
                            // those timings produces a synced draft without running the engine again.
                            val aligned = try {
                                lyricsSyncManager.reAlignDraft(track, result.draft)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                null
                            }
                            val syncedLrc = (aligned as? com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncResult.Success)
                                ?.lrcContent
                                ?.takeIf { it.isNotBlank() }
                            val embedded = lyricsRepository.saveSyncedLyrics(
                                track = track,
                                lrcContent = syncedLrc ?: draftText,
                                originalText = draftText,
                                source = "tinyasr_generated"
                            )
                            if (embedded) preferencesManager.clearLyricsMismatchDismissal(track.id)
                            _lyricsSyncMessage.value = if (embedded) {
                                "lyrics_sync_generated_saved"
                            } else {
                                "lyrics_sync_generated_cached"
                            }
                        }
                        is com.yasinjahantigh.logarhythm.domain.lyrics.LyricsDraftResult.Failure -> {
                            _lyricsSyncMessage.value = syncFailureMessageKey(result.error)
                        }
                    }
                }
            } catch (_: TimeoutCancellationException) {
                _lyricsSyncMessage.value = "lyrics_sync_failed:timeout"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _lyricsSyncMessage.value = "lyrics_sync_failed:${error.message ?: "unknown"}"
            } finally {
                _isLyricsSyncModelDownloading.value = false
                _isGeneratingLyrics.value = false
                _isLyricsSyncRunning.value = false
                _syncingTrackId.value = null
                _lyricsSyncProgress.value = 0f
                syncJob = null
            }
        }
    }

    fun consumeLyricsSyncMessage() {
        _lyricsSyncMessage.value = null
    }

    private fun syncFailureMessageKey(error: String): String = when (error) {
        LyricsSyncErrors.NO_TEXT -> "lyrics_sync_no_text"
        LyricsSyncErrors.DECODE_FAILED -> "lyrics_sync_decode_failed"
        LyricsSyncErrors.NO_ALIGNMENT -> "lyrics_sync_no_alignment"
        LyricsSyncErrors.LOW_CONFIDENCE -> "lyrics_sync_low_confidence"
        else -> "lyrics_sync_failed:$error"
    }

    fun deleteLyrics(targetTrack: Track? = currentTrack.value, removeFromFile: Boolean = true) {
        val track = targetTrack ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fileClean = lyricsRepository.deleteLyrics(track, removeFromFile)
                // "deleted": gone from LogaRhythm and from the audio file.
                // "hidden": hidden in LogaRhythm, but a copy may still sit inside the file.
                _saveMessage.value = if (fileClean) "deleted" else "hidden"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _saveMessage.value = "delete_failed"
            }
        }
    }

    fun pasteAndSaveLyrics(clipboardText: String, targetTrack: Track? = currentTrack.value) {
        val track = targetTrack ?: return
        val trimmed = clipboardText.trim()
        if (trimmed.isBlank()) {
            _saveMessage.value = "failed"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            val embedded: Boolean? = try {
                lyricsRepository.saveLyrics(track, trimmed, "user_clipboard")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } finally {
                _isLoading.value = false
            }
            _saveMessage.value = when (embedded) {
                true -> "embedded"
                false -> "cached_only"
                null -> "failed"
            }
            if (embedded != null) preferencesManager.clearLyricsMismatchDismissal(track.id)
        }
    }

    fun importLyricsFromUri(uri: Uri, targetTrack: Track? = currentTrack.value) {
        val track = targetTrack ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader().readText()
                }
                if (!content.isNullOrBlank()) {
                    val embedded = lyricsRepository.saveLyrics(track, content.trim(), "imported_file")
                    _saveMessage.value = if (embedded) "embedded" else "cached_only"
                    preferencesManager.clearLyricsMismatchDismissal(track.id)
                } else {
                    _saveMessage.value = "failed"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _saveMessage.value = "failed"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun exportLyricsToUri(uri: Uri) {
        val lyrics = currentLyrics.value ?: return
        val raw = if (lyrics.isSynced) {
            lyrics.lines.joinToString("\n") { line ->
                val min = line.timestampMs / 60_000L
                val sec = (line.timestampMs % 60_000L) / 1_000L
                val frac = (line.timestampMs % 1_000L) / 10L
                String.format(Locale.US, "[%02d:%02d.%02d]%s", min, sec, frac, line.text)
            }
        } else {
            lyrics.plainText.orEmpty()
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.bufferedWriter().apply {
                        write(raw)
                        flush()
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Retries every enabled online source (including Genius) before opening the picker.
     * The automatic lookup runs once per track; without this a transient network failure leaves
     * the screen stuck on "no lyrics" until the next song.
     */
    fun retryOnlineLyrics() {
        val track = currentTrack.value ?: return
        viewModelScope.launch {
            _isLoading.value = true
            val found = try {
                lyricsRepository.fetchOnlineLyrics(track)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } finally {
                _isLoading.value = false
            }
            if (found == null) searchCandidatesOnline()
        }
    }

    fun searchCandidatesOnline(
        customTitle: String? = null,
        customArtist: String? = null
    ) {
        val track = currentTrack.value ?: return
        val title = customTitle?.ifBlank { null } ?: track.title
        val artist = customArtist?.ifBlank { null } ?: track.artist
        viewModelScope.launch {
            _isSearchingCandidates.value = true
            _showCandidatePicker.value = true
            try {
                val results = lyricsRepository.searchLyricsCandidates(
                    title = title,
                    artist = artist,
                    album = track.album,
                    durationMs = track.durationMs
                )
                _lyricsCandidates.value = results
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _lyricsCandidates.value = emptyList()
            } finally {
                _isSearchingCandidates.value = false
            }
        }
    }

    fun selectCandidate(
        candidate: com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate,
        targetTrack: Track? = currentTrack.value
    ) {
        val track = targetTrack ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            val embedded: Boolean? = try {
                lyricsRepository.saveCandidate(track, candidate)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } finally {
                _isLoading.value = false
            }
            _saveMessage.value = when (embedded) {
                true -> "embedded"
                false -> "cached_only"
                null -> "failed"
            }
            if (embedded != null) {
                preferencesManager.clearLyricsMismatchDismissal(track.id)
                _showCandidatePicker.value = false
            }
        }
    }

    fun reportSaveFailure() {
        _saveMessage.value = "failed"
    }

    fun consumeSaveMessage() {
        _saveMessage.value = null
    }

    fun dismissCandidatePicker() {
        _showCandidatePicker.value = false
    }

    fun resetLyricsToDefault(targetTrack: Track? = currentTrack.value) {
        val track = targetTrack ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            try {
                // Reset is not deletion: remove the Room override/tombstone so local embedded
                // or companion lyrics can be discovered again.
                lyricsRepository.resetLyricsToDefault(track.id)
                lyricsRepository.loadLyrics(track)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _saveMessage.value = "reset_failed"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun fetchOnlineLyrics() {
        val track = currentTrack.value ?: return
        viewModelScope.launch {
            _isLoading.value = true
            try {
                lyricsRepository.fetchOnlineLyrics(track)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Empty/error UI state is preferable to crashing the lyrics screen.
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun findActiveLineIndex(lines: List<LyricLine>, currentPosMs: Long): Int {
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timestampMs <= currentPosMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    // ---- Lyrics Request (missing lyrics queue on worker) ----

    sealed class LyricsRequestState {
        data object Idle : LyricsRequestState()
        data object Loading : LyricsRequestState()
        data class Requested(val count: Int) : LyricsRequestState()
        data object AlreadyAvailable : LyricsRequestState()
        data object Error : LyricsRequestState()
    }

    val canRequestLyrics: StateFlow<Boolean> = preferencesManager.syncPreferences
        .combine(currentTrack) { prefs, track -> prefs.lyricsCrowdsourceEnabled && track != null && track.title.isNotBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _lyricsRequestCountOverrides = MutableStateFlow<Map<String, LyricsRequestState>>(emptyMap())

    val lyricsRequestState: StateFlow<LyricsRequestState> = combine(
        currentTrack,
        preferencesManager.lyricsRequestedKeys,
        _lyricsRequestCountOverrides
    ) { track, savedKeys, overrides ->
        if (track == null || track.title.isBlank()) return@combine LyricsRequestState.Idle
        val key = TrackKeyNormalizer.titleKey(track.artist, track.title)
        overrides[key] ?: if (savedKeys.contains(key)) LyricsRequestState.Requested(1) else LyricsRequestState.Idle
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LyricsRequestState.Idle)

    fun requestLyricsForCurrentTrack() {
        val track = currentTrack.value ?: return
        if (track.title.isBlank()) return
        val key = TrackKeyNormalizer.titleKey(track.artist, track.title)
        viewModelScope.launch {
            _lyricsRequestCountOverrides.value = _lyricsRequestCountOverrides.value + (key to LyricsRequestState.Loading)
            val prefs = runCatching { preferencesManager.syncPreferences.first() }.getOrNull()
            if (prefs == null || !prefs.lyricsCrowdsourceEnabled) {
                _lyricsRequestCountOverrides.value = _lyricsRequestCountOverrides.value + (key to LyricsRequestState.Error)
                return@launch
            }
            val baseUrl = syncApiClient.resolveBaseUrl(prefs.customServerBaseUrl)
            when (val res = syncApiClient.requestLyrics(baseUrl, track.title, track.artist, track.album, track.durationMs)) {
                is SyncApiResult.Success -> {
                    val state = if (res.data.status == "available") {
                        LyricsRequestState.AlreadyAvailable
                    } else {
                        preferencesManager.addRequestedLyricsKey(key)
                        LyricsRequestState.Requested(res.data.requestCount.coerceAtLeast(1))
                    }
                    _lyricsRequestCountOverrides.value = _lyricsRequestCountOverrides.value + (key to state)
                }
                is SyncApiResult.Failure -> {
                    _lyricsRequestCountOverrides.value = _lyricsRequestCountOverrides.value + (key to LyricsRequestState.Error)
                }
            }
        }
    }
}
