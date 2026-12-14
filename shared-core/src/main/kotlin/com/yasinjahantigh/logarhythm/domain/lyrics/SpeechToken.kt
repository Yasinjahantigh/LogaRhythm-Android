package com.yasinjahantigh.logarhythm.domain.lyrics

/** Speech recognition output supplied by an ASR engine: one normalized word with its timing window. */
data class SpeechToken(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

/** Timed speech recognition output produced by the ASR runtime. */
data class SpeechTranscript(
    val tokens: List<SpeechToken>,
    val language: String? = null,
    val engine: String? = null
) {
    val durationMs: Long
        get() = if (tokens.isEmpty()) 0L
        else (tokens.maxOf { it.endMs } - tokens.minOf { it.startMs }).coerceAtLeast(0L)

    val totalTokens: Int get() = tokens.size
}
