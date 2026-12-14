package com.yasinjahantigh.logarhythm.domain.lyrics

/**
 * One word-ish token from a lyric line, carrying the original source span so the exact
 * original text can always be rendered back verbatim (normalization never rewrites text).
 *
 * [originalStart]/[originalEnd] are exclusive-range indices into the source line slice.
 */
data class TextToken(
    val lineIndex: Int,
    val originalStart: Int,
    val originalEnd: Int,
    val normalized: String
)
