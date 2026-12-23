package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.data.audio.VocalAudioPreprocessor
import com.yasinjahantigh.logarhythm.data.audio.VocalInterval
import com.yasinjahantigh.logarhythm.domain.model.NativeEngineUnavailableException
import kotlinx.coroutines.CancellationException

/**
 * Editable lyric draft produced by the missing-lyrics path. The ASR transcript is kept so an
 * edited re-alignment can run against the same timing data without re-invoking the engine.
 *
 * Re-alignment NEVER touches the network and NEVER overwrites the transcript: the engine
 * output remains the single source of timing truth until the user saves.
 */
data class LyricsDraft(
    val lines: List<String>,
    val transcript: SpeechTranscript,
    val language: String?,
    val engine: String?,
    val durationMs: Long
) {
    val isEmpty: Boolean get() = lines.isEmpty()

    companion object {
        /** Build a draft from a plain-text ASR transcript, splitting on inter-line gaps. */
        fun fromTranscript(
            transcript: SpeechTranscript,
            language: String?,
            engine: String?,
            segmentGapMs: Long = DEFAULT_SPLIT_GAP_MS
        ): LyricsDraft {
            val lines = splitIntoLines(transcript.tokens, segmentGapMs)
            return LyricsDraft(
                lines = lines,
                transcript = transcript,
                language = language ?: transcript.language,
                engine = engine ?: transcript.engine,
                durationMs = transcript.durationMs
            )
        }

        const val DEFAULT_SPLIT_GAP_MS = 600L

        private fun splitIntoLines(tokens: List<SpeechToken>, segmentGapMs: Long): List<String> {
            if (tokens.isEmpty()) return emptyList()
            val lines = ArrayList<StringBuilder>()
            var current = StringBuilder(tokens.first().text)
            for (i in 1 until tokens.size) {
                val gap = (tokens[i].startMs - tokens[i - 1].endMs).coerceAtLeast(0L)
                if (gap >= segmentGapMs) {
                    lines.add(current)
                    current = StringBuilder(tokens[i].text)
                } else {
                    current.append(" ").append(tokens[i].text)
                }
            }
            lines.add(current)
            return lines.map { it.toString().trim() }.filter { it.isNotEmpty() }
        }
    }
}

/**
 * Orchestration facade around the ASR engine and the shared aligner.
 *
 * [syncExisting] is the "text already exists" path: text lines plus audio in, a synced result
 * out. [draftFromAudio] is the "no lyrics" path: audio in, an editable draft out. [reAlign]
 * re-aligns an (edited) draft against its kept transcript.
 */
class LyricsSyncService(
    private val engine: SpeechTimingEngine?,
    private val alignmentConfig: AlignmentConfig = AlignmentConfig(),
    private val splitGapMs: Long = LyricsDraft.DEFAULT_SPLIT_GAP_MS
) {
    /**
     * Service that can only re-align kept transcripts. [reAlign] never touches the engine, so
     * the missing native library does not block editing an already transcribed draft.
     */
    companion object {
        private const val SAMPLE_RATE_HZ = 16_000
        private const val MIN_GAP_RECOVERY_SAMPLES = 48_000
        private const val MAX_RECOVERY_GAPS = 2
        private const val MIN_GAP_DURATION_MS = 3_000L
        private const val MAX_GAP_DURATION_MS = 45_000L
        private const val GAP_SLICE_PAD_MS = 500L
        private const val GAP_KEEP_TOLERANCE_MS = 250L
        private const val PASS1_PROGRESS_SHARE = 0.80f
        private const val PASS2_PROGRESS_SHARE = 0.20f

        fun forReAlign(splitGapMs: Long = LyricsDraft.DEFAULT_SPLIT_GAP_MS): LyricsSyncService =
            LyricsSyncService(engine = null, splitGapMs = splitGapMs)
    }

    /** Sync existing text lines against the audio. Never modifies the inputs. */
    suspend fun syncExisting(
        textLines: List<String>,
        pcm: FloatArray,
        songDurationMs: Long? = null,
        languageHint: String? = null,
        vocalIntervals: List<VocalInterval> = emptyList(),
        enableGapRecovery: Boolean = true,
        onProgress: (Float) -> Unit = {}
    ): SyncedLyricsResult {
        val activeEngine = requireEngine()
        val transcript = activeEngine.transcribe(pcm, languageHint) { ratio ->
            onProgress(ratio.coerceIn(0f, 1f) * PASS1_PROGRESS_SHARE)
        }
        val pass1 = LyricsAligner.alignAndBuild(
            textLines = textLines,
            speechTranscript = transcript,
            songDurationMs = songDurationMs,
            config = alignmentConfig,
            engine = activeEngine.engineName,
            vocalIntervals = vocalIntervals
        )

        if (!enableGapRecovery || pcm.size < MIN_GAP_RECOVERY_SAMPLES || pass1.matchedLineCount < 1) {
            onProgress(1f)
            return pass1
        }

        val pcmDurationMs = (pcm.size.toLong() * 1_000L) / SAMPLE_RATE_HZ
        val gaps = findRecoveryGaps(pass1.lines, pcmDurationMs)
        if (gaps.isEmpty()) {
            onProgress(1f)
            return pass1
        }

        val keptTokens = transcript.tokens.toMutableList()
        var recoveredAny = false
        gaps.forEachIndexed { idx, gap ->
            val sliceStartMs = maxOf(0L, gap.startMs - GAP_SLICE_PAD_MS)
            val sliceEndMs = minOf(pcmDurationMs, gap.endMs + GAP_SLICE_PAD_MS)
            val startSample = ((sliceStartMs * SAMPLE_RATE_HZ) / 1_000L).toInt().coerceIn(0, pcm.size)
            val endSample = ((sliceEndMs * SAMPLE_RATE_HZ) / 1_000L).toInt().coerceIn(startSample, pcm.size)
            if (endSample - startSample < SAMPLE_RATE_HZ / 2) return@forEachIndexed

            val boostedSlice = VocalAudioPreprocessor.enhanceVocalsForAsr(
                mono = pcm.copyOfRange(startSample, endSample),
                sampleRate = SAMPLE_RATE_HZ,
                aggressive = true
            )
            val baseProgress = PASS1_PROGRESS_SHARE + (idx.toFloat() / gaps.size) * PASS2_PROGRESS_SHARE
            val sliceSpan = PASS2_PROGRESS_SHARE / gaps.size
            val sliceTranscript = try {
                activeEngine.transcribe(boostedSlice, languageHint) { ratio ->
                    onProgress(baseProgress + ratio.coerceIn(0f, 1f) * sliceSpan)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return@forEachIndexed
            }

            val shifted = sliceTranscript.tokens.mapNotNull { token ->
                val shiftedStart = token.startMs + sliceStartMs
                val shiftedEnd = token.endMs + sliceStartMs
                if (shiftedStart in (gap.startMs - GAP_KEEP_TOLERANCE_MS)..(gap.endMs + GAP_KEEP_TOLERANCE_MS)) {
                    SpeechToken(token.text, shiftedStart, maxOf(shiftedEnd, shiftedStart))
                } else {
                    null
                }
            }
            if (shifted.isNotEmpty()) {
                keptTokens.removeAll { it.startMs > gap.startMs && it.startMs < gap.endMs }
                keptTokens.addAll(shifted)
                recoveredAny = true
            }
        }

        onProgress(1f)
        if (!recoveredAny) return pass1

        keptTokens.sortBy { it.startMs }
        val mergedTranscript = transcript.copy(tokens = keptTokens)
        val pass2 = LyricsAligner.alignAndBuild(
            textLines = textLines,
            speechTranscript = mergedTranscript,
            songDurationMs = songDurationMs,
            config = alignmentConfig,
            engine = activeEngine.engineName,
            vocalIntervals = vocalIntervals
        )

        val improved = pass2.matchedLineCount > pass1.matchedLineCount ||
            (pass2.matchedLineCount == pass1.matchedLineCount && pass2.matchedTokenCount > pass1.matchedTokenCount)
        return if (improved) pass2 else pass1
    }

    private data class RecoveryGap(val startMs: Long, val endMs: Long, val untimedCount: Int)

    private fun findRecoveryGaps(lines: List<SyncedLine>, pcmDurationMs: Long): List<RecoveryGap> {
        if (lines.isEmpty() || pcmDurationMs < MIN_GAP_DURATION_MS) return emptyList()
        val gaps = ArrayList<RecoveryGap>()
        var i = 0
        while (i < lines.size) {
            val isUntimedLyric = lines[i].startMs == null && lines[i].textTokens > 0
            if (!isUntimedLyric) {
                i++
                continue
            }
            val runStart = i
            var untimedCount = 0
            while (i < lines.size && lines[i].startMs == null) {
                if (lines[i].textTokens > 0) untimedCount++
                i++
            }
            val runEnd = i - 1
            if (untimedCount < 2) continue

            val prevAnchor = (runStart - 1 downTo 0).firstOrNull { lines[it].startMs != null }?.let { lines[it] }
            val nextAnchor = (runEnd + 1 until lines.size).firstOrNull { lines[it].startMs != null }?.let { lines[it] }
            val rawStart = prevAnchor?.let { it.endMs ?: it.startMs } ?: 0L
            val rawEnd = nextAnchor?.startMs ?: pcmDurationMs
            val startMs = rawStart.coerceIn(0L, pcmDurationMs)
            val endMs = rawEnd.coerceIn(startMs, pcmDurationMs)
            val span = endMs - startMs
            if (span in MIN_GAP_DURATION_MS..MAX_GAP_DURATION_MS) {
                gaps.add(RecoveryGap(startMs, endMs, untimedCount))
            }
        }
        return gaps
            .sortedByDescending { it.untimedCount }
            .take(MAX_RECOVERY_GAPS)
            .sortedBy { it.startMs }
    }

    /** Build an editable draft from audio (missing-lyrics path). No text input. */
    suspend fun draftFromAudio(
        pcm: FloatArray,
        languageHint: String? = null,
        onProgress: (Float) -> Unit = {}
    ): LyricsDraft {
        val transcript = requireEngine().transcribe(pcm, languageHint, onProgress)
        return LyricsDraft.fromTranscript(
            transcript = transcript,
            language = languageHint,
            engine = engine?.engineName,
            segmentGapMs = splitGapMs
        )
    }

    /** Re-align an edited draft against its kept transcript. No engine call. */
    fun reAlign(
        draft: LyricsDraft,
        songDurationMs: Long? = null
    ): SyncedLyricsResult {
        return LyricsAligner.alignAndBuild(
            textLines = draft.lines,
            speechTranscript = draft.transcript,
            songDurationMs = songDurationMs ?: draft.durationMs,
            config = alignmentConfig,
            engine = draft.engine
        )
    }

    private fun requireEngine(): SpeechTimingEngine = engine
        ?: throw NativeEngineUnavailableException(
            "This operation needs the tinyasr native engine, which is not available."
        )
}
