package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.data.audio.PcmExtractor
import com.yasinjahantigh.logarhythm.data.model.ModelDownloader
import com.yasinjahantigh.logarhythm.data.model.TinyAsrModelStore
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsrProvider
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrEngine
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrManifest
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of [LyricsSyncManager] using the TinyASR engine.
 *
 * Everything happens on-device: the model is downloaded once into [modelStore] and the audio
 * never leaves the phone/desktop. The native library is supplied by the platform through
 * [nativeProvider]; when it is missing the manager reports the failure honestly instead of
 * fabricating a transcript.
 */
@Singleton
class LyricsSyncManagerImpl @Inject constructor(
    private val modelDownloader: ModelDownloader,
    private val pcmExtractor: PcmExtractor,
    private val modelStore: TinyAsrModelStore,
    private val nativeProvider: NativeTinyAsrProvider
) : LyricsSyncManager {

    private val model: TinyAsrModel = TinyAsrManifest.EN_FA

    private val _downloadProgress = MutableStateFlow(0f)
    override val downloadProgress: Flow<Float> = _downloadProgress.asStateFlow()

    private val _modelAvailable = MutableStateFlow(false)
    override val modelAvailability: Flow<Boolean> = _modelAvailable.asStateFlow()

    override val modelPath: String?
        get() = modelStore.directory.absolutePath.takeIf { _modelAvailable.value }

    override val isModelAvailable: Boolean
        get() = modelStore.isInstalled()

    override val isNativeEngineAvailable: Boolean
        get() = nativeProvider.isAvailable()

    init {
        refreshAvailability()
    }

    private fun refreshAvailability() {
        _modelAvailable.value = modelStore.isInstalled()
    }

    override suspend fun downloadModel(onProgress: (Float) -> Unit): Boolean {
        _downloadProgress.value = 0f
        return try {
            modelDownloader.download(model, modelStore.directory) { ratio, _ ->
                _downloadProgress.value = ratio
                onProgress(ratio)
            }
            refreshAvailability()
            _downloadProgress.value = 1f
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _downloadProgress.value = 0f
            refreshAvailability()
            false
        }
    }

    override suspend fun syncExistingLyrics(
        track: Track,
        plainTextLyrics: String,
        onProgress: (Float) -> Unit
    ): LyricsSyncResult {
        val textLines = plainTextLyrics
            .split('\n')
            .map { it.trim() }
            // Keep every non-blank line verbatim, including [Verse]/[Chorus]-style headers.
            // The aligner interpolates any line it cannot match instead of dropping user text.
            .filter { it.isNotEmpty() }
        if (textLines.isEmpty()) {
            return LyricsSyncResult.Failure("There is no lyric text to synchronize.")
        }

        onProgress(0.02f)
        val engine = createEngine() ?: return LyricsSyncResult.Failure(engineUnavailableMessage())
        onProgress(0.05f)

        val pcm = extractPcm(track) ?: return LyricsSyncResult.Failure(
            "Could not decode the audio of this track."
        )
        onProgress(0.1f)

        return try {
            val service = LyricsSyncService(engine)
            val result = service.syncExisting(
                textLines = textLines,
                pcm = pcm,
                songDurationMs = track.durationMs.takeIf { it > 0L },
                languageHint = null,
                onProgress = { ratio -> onProgress(0.1f + ratio.coerceIn(0f, 1f) * 0.9f) }
            )
            val lrc = result.toLrc()
            if (lrc.isBlank()) {
                // Never report success with an empty LRC: callers would overwrite the user's
                // existing plain lyrics with nothing.
                return LyricsSyncResult.Failure("No lyric lines could be aligned with the audio.")
            }
            LyricsSyncResult.Success(lrcContent = lrc, result = result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LyricsSyncResult.Failure(error.message ?: "Lyrics synchronization failed.")
        }
    }

    override suspend fun generateLyricsFromAudio(
        track: Track,
        onProgress: (Float) -> Unit
    ): LyricsDraftResult {
        onProgress(0.02f)
        val engine = createEngine() ?: return LyricsDraftResult.Failure(engineUnavailableMessage())
        onProgress(0.05f)

        val pcm = extractPcm(track) ?: return LyricsDraftResult.Failure(
            "Could not decode the audio of this track."
        )
        onProgress(0.1f)

        return try {
            val service = LyricsSyncService(engine)
            val draft = service.draftFromAudio(
                pcm = pcm,
                languageHint = null,
                onProgress = { ratio -> onProgress(0.1f + ratio.coerceIn(0f, 1f) * 0.9f) }
            )
            LyricsDraftResult.Success(
                draft = draft,
                transcriptText = draft.transcript.tokens.joinToString(" ") { it.text }
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LyricsDraftResult.Failure(error.message ?: "Could not generate lyrics from audio.")
        }
    }

    override suspend fun reAlignDraft(
        track: Track,
        draft: LyricsDraft,
        onProgress: (Float) -> Unit
    ): LyricsSyncResult {
        if (draft.lines.isEmpty()) {
            return LyricsSyncResult.Failure("The draft has no lines to align.")
        }
        return try {
            // Re-alignment reuses the kept transcript, so no engine call and no audio decode.
            val service = LyricsSyncService.forReAlign()
            val result = service.reAlign(
                draft = draft,
                songDurationMs = track.durationMs.takeIf { it > 0L } ?: draft.durationMs
            )
            val lrc = result.toLrc()
            if (lrc.isBlank()) {
                return LyricsSyncResult.Failure("No lyric lines could be aligned with the audio.")
            }
            onProgress(1f)
            LyricsSyncResult.Success(lrcContent = lrc, result = result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LyricsSyncResult.Failure(error.message ?: "Re-alignment failed.")
        }
    }

    /** Builds the engine from the downloaded model files and the platform native binding. */
    private fun createEngine(): TinyAsrEngine? {
        if (!modelStore.isInstalled()) return null
        val native = nativeProvider.provide() ?: return null
        return try {
            val asrGz = modelStore.asrFile().readBytes()
            val vadGz = modelStore.vadFile().readBytes()
            TinyAsrEngine.fromDownloadedFiles(asrGz, vadGz, model, native)
        } catch (error: Exception) {
            null
        }
    }

    private suspend fun extractPcm(track: Track): FloatArray? = withContext(Dispatchers.IO) {
        pcmExtractor.extractFullPcm(track)
    }

    private fun engineUnavailableMessage(): String = when {
        !isModelAvailable ->
            "The TinyASR model is not downloaded yet. Download it in Settings first."
        !isNativeEngineAvailable ->
            "The tinyasr native engine is not available on this device."
        else ->
            "The tinyasr engine could not be initialized."
    }
}