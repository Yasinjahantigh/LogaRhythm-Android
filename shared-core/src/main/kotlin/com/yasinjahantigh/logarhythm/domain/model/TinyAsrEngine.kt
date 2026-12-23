package com.yasinjahantigh.logarhythm.domain.model

import com.yasinjahantigh.logarhythm.domain.lyrics.SpeechTranscript
import com.yasinjahantigh.logarhythm.domain.lyrics.SpeechToken
import com.yasinjahantigh.logarhythm.domain.lyrics.SpeechTimingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Tinyasr-backed implementation of [SpeechTimingEngine].
 *
 * The actual native binding is injected behind the [NativeTinyAsr] seam so shared-core stays
 * testable and platform-independent. Pass `native = null` (the default) to get an engine that
 * throws [NativeEngineUnavailableException] with the exact build instructions instead of
 * fabricating a transcript.
 */
class TinyAsrEngine(
    private val binding: NativeTinyAsr?,
    private val asrRaw: ByteArray = ByteArray(0),
    private val vadRaw: ByteArray = ByteArray(0),
    private val model: TinyAsrModel = TinyAsrManifest.EN_FA,
    private val beam: Int = 4
) : SpeechTimingEngine {

    override val engineName: String = "tinyasr"

    init {
        require(beam >= 1) { "beam must be >= 1 (1 = greedy decoding)." }
    }

    override suspend fun transcribe(
        pcm: FloatArray,
        languageHint: String?,
        onProgress: (Float) -> Unit
    ): SpeechTranscript = withContext(Dispatchers.IO) {
        val impl = binding
            ?: throw NativeEngineUnavailableException(NATIVE_ENGINE_BUILD_HINT)
        if (asrRaw.isEmpty() || vadRaw.isEmpty()) {
            throw NativeEngineUnavailableException(
                "Tinyasr model bytes are missing; download the pinned en-fa model with the in-app downloader first."
            )
        }
        if (pcm.isEmpty()) return@withContext SpeechTranscript(emptyList(), languageHint, engineName)

        val langs = if (languageHint != null && languageHint in model.languages) {
            listOf(languageHint)
        } else {
            model.languages
        }
        val segments = impl.transcribe(
            asr = asrRaw,
            vad = vadRaw,
            pcm = pcm,
            langs = langs,
            beam = beam,
            onProgress = onProgress
        )
        val tokens = segments.map { segment ->
            SpeechToken(
                text = segment.text,
                startMs = (segment.startSec * 1000.0).toLong(),
                endMs = (segment.endSec * 1000.0).toLong()
            )
        }
        SpeechTranscript(tokens, languageHint, engineName)
    }

    companion object {
        /** Build an engine from freshly-downloaded gzip artifacts (gunzips in memory). */
        fun fromDownloadedFiles(
            asrGz: ByteArray,
            vadGz: ByteArray,
            model: TinyAsrModel = TinyAsrManifest.EN_FA,
            native: NativeTinyAsr? = null,
            beam: Int = 4
        ): TinyAsrEngine {
            val raw = RawTinyAsrModels.uncompress(asrGz, vadGz)
            return TinyAsrEngine(
                binding = native,
                asrRaw = raw.asr,
                vadRaw = raw.vad,
                model = model,
                beam = beam
            )
        }

        /** Build an engine from already-decompressed raw bytes (e.g. from a loaded model cache). */
        fun fromRaw(
            asrRaw: ByteArray,
            vadRaw: ByteArray,
            model: TinyAsrModel = TinyAsrManifest.EN_FA,
            native: NativeTinyAsr? = null,
            beam: Int = 4
        ): TinyAsrEngine = TinyAsrEngine(native, asrRaw, vadRaw, model, beam)
    }
}
