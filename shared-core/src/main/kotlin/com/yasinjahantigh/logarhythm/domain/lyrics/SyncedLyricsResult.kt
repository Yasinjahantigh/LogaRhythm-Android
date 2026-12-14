package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.domain.model.LyricLine

/** Per-line outcome of a sync alignment. */
data class SyncedLine(
    val lineIndex: Int,
    val originalText: String,
    val startMs: Long?,
    val endMs: Long?,
    val matchedTokens: Int,
    val textTokens: Int,
    val coverage: Double,
    val reviewRequired: Boolean
)

/**
 * Synchronized lyrics output. The original line texts are always preserved verbatim; only the
 * timing metadata is derived. Lines with no matched tokens carry `startMs = null` and are
 * excluded from the generated LRC.
 */
data class SyncedLyricsResult(
    val lines: List<SyncedLine>,
    val plainText: String,
    val totalTextTokens: Int,
    val matchedTokenCount: Int,
    val totalSpeechTokens: Int,
    val unmappedSpeechTokens: Int,
    val engine: String?,
    val durationMs: Long,
    val warnings: List<String>
) {
    val coverage: Double
        get() = if (totalTextTokens == 0) 0.0 else matchedTokenCount.toDouble() / totalTextTokens

    val matchedLineCount: Int
        get() = lines.count { it.startMs != null }

    val unmatchedLineIndices: List<Int>
        get() = lines.filter { it.startMs == null }.map { it.lineIndex }

    val reviewRequired: Boolean
        get() = coverage < 0.6 || matchedLineCount == 0

    val isSynced: Boolean
        get() = matchedLineCount > 0

    fun toLrc(): String {
        val timed = lines.filter { it.startMs != null }.sortedBy { it.startMs }
        return LrcParser.formatLines(timed.map { LyricLine(it.startMs!!, it.originalText) })
    }

    fun toJsonReport(): String {
        val sb = StringBuilder()
        sb.append("{")
        sb.append("\"schemaVersion\":1")
        sb.append(",\"engine\":").append(jsonStringOrNull(engine))
        sb.append(",\"durationMs\":").append(durationMs)
        sb.append(",\"plainText\":").append(jsonString(plainText))
        sb.append(",\"summary\":{")
        sb.append("\"textLines\":").append(lines.size)
        sb.append(",\"matchedLines\":").append(matchedLineCount)
        sb.append(",\"unmatchedLines\":").append(unmatchedLineIndices.size)
        sb.append(",\"textTokens\":").append(totalTextTokens)
        sb.append(",\"matchedTokens\":").append(matchedTokenCount)
        sb.append(",\"coverage\":").append(String.format(java.util.Locale.US, "%.4f", coverage))
        sb.append(",\"speechTokens\":").append(totalSpeechTokens)
        sb.append(",\"unmappedSpeechTokens\":").append(unmappedSpeechTokens)
        sb.append(",\"needsReview\":").append(if (reviewRequired) "true" else "false")
        sb.append("}")
        sb.append(",\"lines\":[")
        lines.forEachIndexed { index, line ->
            if (index > 0) sb.append(",")
            sb.append("{")
            sb.append("\"index\":").append(line.lineIndex)
            sb.append(",\"text\":").append(jsonString(line.originalText))
            sb.append(",\"startMs\":").append(line.startMs?.toString() ?: "null")
            sb.append(",\"endMs\":").append(line.endMs?.toString() ?: "null")
            sb.append(",\"matchedTokens\":").append(line.matchedTokens)
            sb.append(",\"textTokens\":").append(line.textTokens)
            sb.append(",\"coverage\":").append(String.format(java.util.Locale.US, "%.4f", line.coverage))
            sb.append(",\"reviewRequired\":").append(if (line.reviewRequired) "true" else "false")
            sb.append("}")
        }
        sb.append("]")
        sb.append(",\"unmatchedLines\":[")
        unmatchedLineIndices.forEachIndexed { index, lineIndex ->
            if (index > 0) sb.append(",")
            sb.append(lineIndex)
        }
        sb.append("]")
        sb.append(",\"warnings\":[")
        warnings.forEachIndexed { index, warning ->
            if (index > 0) sb.append(",")
            sb.append(jsonString(warning))
        }
        sb.append("]")
        sb.append("}")
        return sb.toString()
    }

    private fun jsonStringOrNull(value: String?): String =
        if (value == null) "null" else jsonString(value)

    private fun jsonString(value: String): String {
        val sb = StringBuilder("\"")
        for (c in value) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (c < ' ') {
                        sb.append(String.format("\\u%04x", c.code))
                    } else {
                        sb.append(c)
                    }
                }
            }
        }
        sb.append("\"")
        return sb.toString()
    }
}
