package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.data.audio.PcmExtractor
import com.yasinjahantigh.logarhythm.data.audio.VocalAudioPreprocessor
import com.yasinjahantigh.logarhythm.data.audio.VocalInterval
import com.yasinjahantigh.logarhythm.data.model.ModelDownloader
import com.yasinjahantigh.logarhythm.data.model.TinyAsrModelStore
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsrProvider
import com.yasinjahantigh.logarhythm.domain.model.RawTinyAsrModels
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrEngine
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrManifest
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrModel
import java.lang.ref.SoftReference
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

    @Volatile
    private var cachedModels: SoftReference<Pair<String, RawTinyAsrModels>>? = null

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
        val textLines = LyricsLineClassifier.cleanSourceLines(plainTextLyrics)
        if (textLines.isEmpty()) {
            return LyricsSyncResult.Failure(LyricsSyncErrors.NO_TEXT)
        }

        onProgress(0.02f)
        val engine = createEngine(beam = 2) ?: return LyricsSyncResult.Failure(engineUnavailableMessage())
        onProgress(0.05f)

        val prepared = extractPreparedAudio(track) ?: return LyricsSyncResult.Failure(
            LyricsSyncErrors.DECODE_FAILED
        )
        onProgress(0.1f)

        return try {
            val service = LyricsSyncService(engine)
            val result = service.syncExisting(
                textLines = textLines,
                pcm = prepared.cleanedPcm,
                songDurationMs = track.durationMs.takeIf { it > 0L },
                languageHint = LyricsTokenizer.detectLanguageHint(textLines),
                vocalIntervals = prepared.vocalIntervals,
                onProgress = { ratio -> onProgress(0.1f + ratio.coerceIn(0f, 1f) * 0.9f) }
            )
            buildSyncResult(result)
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
        val engine = createEngine(beam = 3) ?: return LyricsDraftResult.Failure(engineUnavailableMessage())
        onProgress(0.05f)

        val prepared = extractPreparedAudio(track) ?: return LyricsDraftResult.Failure(
            LyricsSyncErrors.DECODE_FAILED
        )
        onProgress(0.1f)

        return try {
            val service = LyricsSyncService(engine)
            val draft = service.draftFromAudio(
                pcm = prepared.cleanedPcm,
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
            val syncResult = buildSyncResult(result)
            if (syncResult is LyricsSyncResult.Success) onProgress(1f)
            syncResult
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LyricsSyncResult.Failure(error.message ?: "Re-alignment failed.")
        }
    }

    /** Builds the engine from cached or freshly decompressed model files and the platform native binding. */
    private fun createEngine(beam: Int = 2): TinyAsrEngine? {
        if (!modelStore.isInstalled()) return null
        val native = nativeProvider.provide() ?: return null
        return try {
            val asrFile = modelStore.asrFile()
            val vadFile = modelStore.vadFile()
            val cacheKey = "${asrFile.lastModified()}_${asrFile.length()}_${vadFile.lastModified()}_${vadFile.length()}"
            val raw = cachedModels?.get()?.takeIf { it.first == cacheKey }?.second ?: run {
                val asrGz = asrFile.readBytes()
                val vadGz = vadFile.readBytes()
                val uncompressed = RawTinyAsrModels.uncompress(asrGz, vadGz)
                cachedModels = SoftReference(cacheKey to uncompressed)
                uncompressed
            }
            TinyAsrEngine.fromRaw(raw.asr, raw.vad, model, native, beam = beam)
        } catch (error: Exception) {
            null
        }
    }

    private data class PreparedAudio(
        val cleanedPcm: FloatArray,
        val vocalIntervals: List<VocalInterval>
    )

    private suspend fun extractPreparedAudio(track: Track): PreparedAudio? = withContext(Dispatchers.IO) {
        val stereo = pcmExtractor.extractFullStereoPcm(track)
        val mono = if (stereo != null && stereo.left.isNotEmpty() && stereo.right.isNotEmpty()) {
            VocalAudioPreprocessor.isolateCenterVocals(stereo.left, stereo.right)
        } else {
            pcmExtractor.extractFullPcm(track)
        } ?: return@withContext null
        val cleaned = VocalAudioPreprocessor.enhanceVocalsForAsr(mono, aggressive = false)
        val vocalIntervals = VocalAudioPreprocessor.detectVocalIntervals(cleaned)
        PreparedAudio(cleanedPcm = cleaned, vocalIntervals = vocalIntervals)
    }

    private fun engineUnavailableMessage(): String = when {
        !isModelAvailable ->
            "The TinyASR model is not downloaded yet. Download it in Settings first."
        !isNativeEngineAvailable ->
            nativeProvider.loadError()?.takeIf { it.isNotBlank() }
                ?: "The tinyasr native engine is not available on this device."
        else ->
            "The tinyasr engine could not be initialized."
    }

    /**
     * Turns an alignment report into either an accurate success, an approximate success, or an
     * honest failure.
     *
     * Strict gate: enough words matched AND enough lines carry positional evidence. When that
     * fails, the alignment is still usable if at least half the lines have an anchor (strong
     * match, weak hint, repeated-block inference, or transcript-guided placement) and either at
     * least one line matched strongly or the ASR heard a meaningful transcript. Those timestamps
     * are returned as [LyricsSyncResult.Success.approximate] so the UI can tell the user and
     * point them at manual fine-tuning instead of dead-ending.
     */
    private fun buildSyncResult(result: SyncedLyricsResult): LyricsSyncResult {
        val lyricLines = result.lines.filter { it.textTokens > 0 }
        if (lyricLines.isEmpty()) return LyricsSyncResult.Failure(LyricsSyncErrors.NO_ALIGNMENT)
        val lrc = result.toLrc()
        if (lrc.isBlank()) {
            // Never report success with an empty LRC: callers would overwrite the user's
            // existing plain lyrics with nothing.
            return LyricsSyncResult.Failure(LyricsSyncErrors.NO_ALIGNMENT)
        }
        val total = lyricLines.size
        val strong = lyricLines.count { it.startMs != null }
        val positioned = lyricLines.count { it.startMs != null || it.fallbackStartMs != null }
        val positionedFraction = positioned.toDouble() / total

        val accurate = result.coverage >= MIN_SYNC_COVERAGE &&
            (total < 4 || positionedFraction >= MIN_SYNC_LINE_FRACTION)
        if (accurate) {
            return LyricsSyncResult.Success(lrcContent = lrc, result = result, approximate = false)
        }

        val hasTranscriptEvidence = result.totalSpeechTokens >= maxOf(4, total)
        val approximate = (positionedFraction >= MIN_APPROXIMATE_LINE_FRACTION &&
            (strong > 0 || hasTranscriptEvidence)) ||
            (strong >= 2 && (positionedFraction >= MIN_ANCHORED_LINE_FRACTION || hasTranscriptEvidence))
        if (approximate) {
            return LyricsSyncResult.Success(lrcContent = lrc, result = result, approximate = true)
        }

        return LyricsSyncResult.Failure(
            if (strong > 0) LyricsSyncErrors.LOW_CONFIDENCE else LyricsSyncErrors.NO_ALIGNMENT
        )
    }

    private companion object {
        const val MIN_SYNC_COVERAGE = 0.40
        const val MIN_SYNC_LINE_FRACTION = 0.60
        const val MIN_APPROXIMATE_LINE_FRACTION = 0.50
        const val MIN_ANCHORED_LINE_FRACTION = 0.20
    }
}