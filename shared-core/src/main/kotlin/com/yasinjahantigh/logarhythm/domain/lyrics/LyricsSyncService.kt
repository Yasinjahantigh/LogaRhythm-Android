package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.domain.model.NativeEngineUnavailableException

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
        fun forReAlign(splitGapMs: Long = LyricsDraft.DEFAULT_SPLIT_GAP_MS): LyricsSyncService =
            LyricsSyncService(engine = null, splitGapMs = splitGapMs)
    }

    /** Sync existing text lines against the audio. Never modifies the inputs. */
    suspend fun syncExisting(
        textLines: List<String>,
        pcm: FloatArray,
        songDurationMs: Long? = null,
        languageHint: String? = null,
        onProgress: (Float) -> Unit = {}
    ): SyncedLyricsResult {
        val transcript = requireEngine().transcribe(pcm, languageHint, onProgress)
        return LyricsAligner.alignAndBuild(
            textLines = textLines,
            speechTranscript = transcript,
            songDurationMs = songDurationMs,
            config = alignmentConfig,
            engine = engine?.engineName
        )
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
