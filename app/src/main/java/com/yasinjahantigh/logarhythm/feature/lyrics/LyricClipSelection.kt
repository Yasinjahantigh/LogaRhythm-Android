package com.yasinjahantigh.logarhythm.feature.lyrics

import com.yasinjahantigh.logarhythm.domain.model.LyricLine

/** Pure selection state & range math for picking lyric clip lines cleanly. */
object LyricClipSelection {

    const val MIN_CLIP_DURATION_MS = 1_500L
    private const val DEFAULT_TAIL_MS = 4_500L

    fun initialRange(lines: List<LyricLine>, focusIndex: Int): IntRange {
        if (lines.isEmpty()) return 0..0
        val start = focusIndex.coerceIn(0, lines.lastIndex)
        val end = (start + 3).coerceAtMost(lines.lastIndex)
        return start..end
    }

    /**
     * Intuitive two-tap line selection:
     * - If we are picking the start, tapping a line sets it as Start and waits for End.
     * - If we are waiting for End, tapping another line completes Start..End (auto-swapping if earlier),
     *   while tapping the same line again keeps that single line.
     */
    fun onLineTap(
        currentRange: IntRange,
        awaitingEnd: Boolean,
        tappedIndex: Int,
        lineCount: Int
    ): Pair<IntRange, Boolean> {
        if (lineCount <= 0) return (0..0) to false
        val idx = tappedIndex.coerceIn(0, lineCount - 1)
        return if (!awaitingEnd) {
            (idx..idx) to true
        } else {
            val start = currentRange.first.coerceIn(0, lineCount - 1)
            val nextRange = if (idx >= start) start..idx else idx..start
            nextRange to false
        }
    }

    fun singleLineRange(tappedIndex: Int, lineCount: Int): Pair<IntRange, Boolean> {
        if (lineCount <= 0) return (0..0) to false
        val idx = tappedIndex.coerceIn(0, lineCount - 1)
        return (idx..idx) to false
    }

    fun toTimeRangeMs(
        lines: List<LyricLine>,
        range: IntRange,
        totalDurationMs: Long
    ): Pair<Long, Long> {
        val safeTotal = totalDurationMs.coerceAtLeast(MIN_CLIP_DURATION_MS + 500L)
        if (lines.isEmpty()) {
            return 0L to minOf(safeTotal, 25_000L).coerceAtLeast(MIN_CLIP_DURATION_MS)
        }
        val startIdx = range.first.coerceIn(0, lines.lastIndex)
        val endIdx = range.last.coerceIn(startIdx, lines.lastIndex)
        val startMs = lines[startIdx].timestampMs.coerceIn(0L, (safeTotal - MIN_CLIP_DURATION_MS).coerceAtLeast(0L))
        val rawEnd = lines.getOrNull(endIdx + 1)?.timestampMs
            ?: (lines[endIdx].timestampMs + DEFAULT_TAIL_MS)
        val endMs = rawEnd.coerceIn(startMs + MIN_CLIP_DURATION_MS, safeTotal)
        return startMs to endMs
    }

    fun matchingLineRange(
        lines: List<LyricLine>,
        startMs: Long,
        endMs: Long
    ): IntRange {
        if (lines.isEmpty()) return 0..0
        val first = lines.indexOfFirst { it.timestampMs >= startMs - 200L }
            .takeIf { it >= 0 }
            ?: lines.lastIndex
        val last = lines.indexOfLast { it.timestampMs <= endMs - 200L }
            .takeIf { it >= first }
            ?: first
        return first..last
    }
}
