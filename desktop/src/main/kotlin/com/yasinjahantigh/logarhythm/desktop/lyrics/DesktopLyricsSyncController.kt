package com.yasinjahantigh.logarhythm.desktop.lyrics

import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsDraftResult
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncErrors
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncManager
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncResult
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** UI-facing state of the on-device lyrics synchronization pipeline. */
data class DesktopLyricsSyncState(
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val isModelAvailable: Boolean = false,
    val isNativeEngineAvailable: Boolean = false,
    val message: String? = null
)

/**
 * Drives [LyricsSyncManager] on desktop: aligns plain lyrics with the audio, generates a draft
 * for tracks without lyrics, and persists the result in the local database.
 */
class DesktopLyricsSyncController(
    private val syncManager: LyricsSyncManager,
    private val database: DesktopDatabase,
    private val onLyricsSaved: suspend (Track) -> Unit = {},
    private val onLyricsShareable: suspend (Track, String, Boolean) -> Unit = { _, _, _ -> }
) {

    private val _state = MutableStateFlow(
        DesktopLyricsSyncState(
            isModelAvailable = syncManager.isModelAvailable,
            isNativeEngineAvailable = syncManager.isNativeEngineAvailable
        )
    )
    val state: StateFlow<DesktopLyricsSyncState> = _state.asStateFlow()

    /** True when the pipeline can actually run: model present and native library loadable. */
    val isReady: Boolean
        get() = syncManager.isModelAvailable && syncManager.isNativeEngineAvailable

    suspend fun downloadModel(onProgress: (Float) -> Unit = {}): Boolean {
        val ok = syncManager.downloadModel(onProgress)
        _state.value = _state.value.copy(
            isModelAvailable = syncManager.isModelAvailable,
            isNativeEngineAvailable = syncManager.isNativeEngineAvailable
        )
        return ok
    }

    /** Downloads the pretrained model when needed, then immediately aligns the current lyrics. */
    suspend fun downloadModelAndSync(track: Track): Boolean {
        if (_state.value.isRunning) return false
        val needsDownload = !syncManager.isModelAvailable
        return runSync {
            if (needsDownload) {
                val downloaded = downloadModel { ratio -> publishProgress(ratio * 0.2f) }
                if (!downloaded) {
                    _state.value = _state.value.copy(message = "download_failed")
                    return@runSync false
                }
            }
            syncExistingLyrics(
                track = track,
                progressOffset = if (needsDownload) 0.2f else 0f,
                progressScale = if (needsDownload) 0.8f else 1f
            )
        }
    }

    /** Aligns the track's existing plain lyrics with its audio and stores the LRC. */
    suspend fun syncExistingLyrics(track: Track): Boolean {
        if (_state.value.isRunning) return false
        return runSync { syncExistingLyrics(track, progressOffset = 0f, progressScale = 1f) }
    }

    private suspend fun syncExistingLyrics(
        track: Track,
        progressOffset: Float,
        progressScale: Float
    ): Boolean {
        val plain = withContext(Dispatchers.IO) {
            val record = database.getLyricsRecord(track.id)
            if (record?.isDeleted == true) {
                ""
            } else {
                record?.storedPlainText?.takeIf { it.isNotBlank() }
                    ?: record?.lyrics?.plainText?.takeIf { it.isNotBlank() }
                    ?: record?.lyrics?.lines?.joinToString("\n") { it.text }
                    ?: ""
            }
        }
        if (plain.isBlank()) {
            _state.value = _state.value.copy(message = "no_text")
            return false
        }
        return when (
            val result = syncManager.syncExistingLyrics(track, plain) { ratio ->
                publishProgress(progressOffset + ratio * progressScale)
            }
        ) {
            is LyricsSyncResult.Success -> {
                if (result.lrcContent.isBlank()) {
                    _state.value = _state.value.copy(message = "no_alignment")
                    return false
                }
                withContext(Dispatchers.IO) {
                    database.saveLyrics(
                        trackId = track.id,
                        lrcText = result.lrcContent,
                        plainText = plain,
                        source = "tinyasr_sync",
                        offsetMs = 0L
                    )
                }
                onLyricsSaved(track)
                onLyricsShareable(track, result.lrcContent, true)
                if (result.approximate) {
                    _state.value = _state.value.copy(message = "approximate_saved")
                }
                true
            }
            is LyricsSyncResult.Failure -> {
                _state.value = _state.value.copy(message = syncFailureMessage(result.error))
                false
            }
        }
    }

    /**
     * Fallback path for tracks without lyrics: transcribe the audio into a draft (downloading
     * the model when needed) and persist the timed alignment without overwriting existing lyrics.
     */
    suspend fun generateLyricsFromAudio(track: Track): Boolean {
        if (_state.value.isRunning) return false
        return runSync {
            val existing = withContext(Dispatchers.IO) { database.getLyrics(track.id) }
            if (existing != null && !existing.isEmpty) {
                _state.value = _state.value.copy(message = "already_has_lyrics")
                return@runSync false
            }

            val needsDownload = !syncManager.isModelAvailable
            if (needsDownload) {
                val downloaded = downloadModel { ratio -> publishProgress(ratio * 0.2f) }
                if (!downloaded) {
                    _state.value = _state.value.copy(message = "download_failed")
                    return@runSync false
                }
            }
            val progressOffset = if (needsDownload) 0.2f else 0f
            val progressScale = if (needsDownload) 0.8f else 1f

            when (
                val result = syncManager.generateLyricsFromAudio(track) { ratio ->
                    publishProgress(progressOffset + ratio * progressScale)
                }
            ) {
                is LyricsDraftResult.Success -> {
                    val text = result.draft.lines.joinToString("\n").trim()
                    if (text.isBlank()) {
                        _state.value = _state.value.copy(message = "no_speech")
                        return@runSync false
                    }
                    // Reuse the kept transcript timing so the generated draft starts out synced.
                    val aligned = try {
                        syncManager.reAlignDraft(track, result.draft)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    val syncedLrc = (aligned as? LyricsSyncResult.Success)
                        ?.lrcContent
                        ?.takeIf { it.isNotBlank() }
                    withContext(Dispatchers.IO) {
                        database.saveLyrics(
                            trackId = track.id,
                            lrcText = syncedLrc,
                            plainText = text,
                            source = "tinyasr_generated",
                            offsetMs = 0L
                        )
                    }
                    onLyricsSaved(track)
                    onLyricsShareable(track, syncedLrc ?: text, syncedLrc != null)
                    true
                }
                is LyricsDraftResult.Failure -> {
                    _state.value = _state.value.copy(message = syncFailureMessage(result.error))
                    false
                }
            }
        }
    }

    fun consumeMessage() {
        _state.value = _state.value.copy(message = null)
    }

    private fun syncFailureMessage(error: String): String = when (error) {
        LyricsSyncErrors.NO_TEXT -> "no_text"
        LyricsSyncErrors.DECODE_FAILED -> "decode_failed"
        LyricsSyncErrors.NO_ALIGNMENT -> "no_alignment"
        LyricsSyncErrors.LOW_CONFIDENCE -> "low_confidence"
        else -> error
    }

    private suspend fun runSync(block: suspend () -> Boolean): Boolean {
        _state.value = _state.value.copy(isRunning = true, progress = 0f, message = null)
        return try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _state.value = _state.value.copy(message = error.message ?: "unknown")
            false
        } finally {
            _state.value = _state.value.copy(isRunning = false, progress = 1f)
        }
    }

    private fun publishProgress(ratio: Float) {
        _state.value = _state.value.copy(progress = ratio.coerceIn(0f, 1f))
    }
}
