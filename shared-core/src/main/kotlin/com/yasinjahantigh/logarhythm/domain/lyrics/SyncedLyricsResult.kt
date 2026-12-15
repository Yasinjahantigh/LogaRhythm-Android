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
 * timing metadata is derived. Lines with no matched tokens carry `startMs = null` in [lines] and
 * are reported through [unmatchedLineIndices]; [toLrc] still emits every line, filling those gaps
 * with interpolated timestamps so no lyric text is ever lost.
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
        get() = coverage < 0.5 || matchedLineCount == 0

    val isSynced: Boolean
        get() = matchedLineCount > 0

    fun toLrc(): String {
        val filled = interpolateMissingTimes(lines)
        if (filled.none { it.startMs != null }) return ""
        // Emit every line in the original lyric order. Interpolation already places estimated
        // lines between their neighbours, and clamping any out-of-order measured anchors keeps
        // timestamps monotonic so LrcParser.formatLines cannot reorder or drop user text.
        var previousMs = 0L
        val emitted = filled.map { line ->
            val timestamp = maxOf(line.startMs ?: 0L, previousMs).coerceAtLeast(0L)
            previousMs = timestamp
            LyricLine(timestamp, line.originalText)
        }
        return LrcParser.formatLines(emitted)
    }

    /**
     * Assigns estimated timestamps to lines the aligner could not match, spreading them inside
     * the gap bounded by their nearest matched neighbours (or the song edges). Matched lines keep
     * their measured timing untouched.
     */
    private fun interpolateMissingTimes(lines: List<SyncedLine>): List<SyncedLine> {
        if (lines.isEmpty()) return lines
        if (lines.none { it.startMs == null }) return lines
        if (lines.none { it.startMs != null }) return lines

        val result = lines.toMutableList()

        fun spread(fromPosition: Int, toPosition: Int, rangeStart: Long, rangeEnd: Long) {
            if (toPosition < fromPosition) return
            val count = toPosition - fromPosition + 1
            val start = rangeStart.coerceAtLeast(0L)
            val end = rangeEnd.coerceAtLeast(start)
            val span = end - start
            val step = span.toDouble() / (count + 1)
            for (offset in 0 until count) {
                val t = (start + ((offset + 1) * step).toLong()).coerceIn(start, end)
                val position = fromPosition + offset
                result[position] = result[position].copy(startMs = t, endMs = t)
            }
        }

        val firstPosition = lines.indexOfFirst { it.startMs != null }
        val firstStart = lines[firstPosition].startMs!!
        spread(0, firstPosition - 1, 0L, firstStart)

        var previousPosition = firstPosition
        for (position in firstPosition + 1..lines.lastIndex) {
            val current = lines[position]
            val nextStart = current.startMs ?: continue
            val previous = lines[previousPosition]
            val previousStart = previous.startMs!!
            val previousEnd = (previous.endMs ?: previousStart).coerceAtLeast(previousStart)
            // If anchors are out of order or the previous line's measured end overlaps the next
            // start there is no room to invent distinct timestamps; place the gap at the previous
            // anchor so line order is still preserved by the timestamp clamp in [toLrc].
            val gapStart = previousEnd.coerceAtMost(nextStart).coerceAtLeast(previousStart)
            val gapEnd = maxOf(gapStart, nextStart)
            spread(previousPosition + 1, position - 1, gapStart, gapEnd)
            previousPosition = position
        }

        val last = lines[previousPosition]
        val lastStart = last.startMs!!
        val lastEnd = (last.endMs ?: lastStart).coerceAtLeast(lastStart)
        // Unknown/zero song duration or an end-of-song transcript must not put trailing lines back
        // at timestamp 0 (which would sort them before the song and scramble the lyric order).
        val endAnchor = maxOf(durationMs, lastEnd)
        spread(previousPosition + 1, lines.lastIndex, lastEnd.coerceAtMost(endAnchor), endAnchor)

        return result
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
