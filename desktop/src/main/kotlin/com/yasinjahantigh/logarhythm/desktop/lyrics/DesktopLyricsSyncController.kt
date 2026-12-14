package com.yasinjahantigh.logarhythm.desktop.lyrics

import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsDraftResult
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
    private val onLyricsSaved: suspend (Track) -> Unit = {}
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

    /** Aligns the track's existing plain lyrics with its audio and stores the LRC. */
    suspend fun syncExistingLyrics(track: Track): Boolean {
        if (_state.value.isRunning) return false
        val plain = withContext(Dispatchers.IO) {
            val record = database.getLyricsRecord(track.id)
            record?.lyrics?.plainText?.takeIf { it.isNotBlank() }
                ?: record?.lyrics?.lines?.joinToString("\n") { it.text }
                ?: ""
        }
        if (plain.isBlank()) {
            _state.value = _state.value.copy(message = "no_text")
            return false
        }
        return runSync {
            when (val result = syncManager.syncExistingLyrics(track, plain) { ratio -> publishProgress(ratio) }) {
                is LyricsSyncResult.Success -> {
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
                    true
                }
                is LyricsSyncResult.Failure -> {
                    _state.value = _state.value.copy(message = result.error)
                    false
                }
            }
        }
    }

    /** Fallback path for tracks without lyrics: transcribe the audio into a draft. */
    suspend fun generateLyricsFromAudio(track: Track): Boolean {
        if (_state.value.isRunning) return false
        return runSync {
            when (val result = syncManager.generateLyricsFromAudio(track) { ratio -> publishProgress(ratio) }) {
                is LyricsDraftResult.Success -> {
                    val text = result.draft.lines.joinToString("\n")
                    withContext(Dispatchers.IO) {
                        database.saveLyrics(
                            trackId = track.id,
                            lrcText = null,
                            plainText = text,
                            source = "tinyasr_generated",
                            offsetMs = 0L
                        )
                    }
                    onLyricsSaved(track)
                    true
                }
                is LyricsDraftResult.Failure -> {
                    _state.value = _state.value.copy(message = result.error)
                    false
                }
            }
        }
    }

    fun consumeMessage() {
        _state.value = _state.value.copy(message = null)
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
