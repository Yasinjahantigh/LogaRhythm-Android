package com.yasinjahantigh.logarhythm.core.utils

/**
 * Character-based selection budget for Lyric Share Cards.
 *
 * Instead of a rigid 5-line limit (which cuts short couplets too early and overflows on long verses),
 * each selected line consumes its trimmed character length plus a fixed line-break visual weight.
 * At least one line is always allowed even if that single line exceeds [MAX_WEIGHTED_CHARS].
 */
object LyricSelectionBudget {
    const val MAX_WEIGHTED_CHARS: Int = 340
    const val LINE_BREAK_WEIGHT: Int = 24
    const val MAX_HARD_LINES: Int = 12

    fun lineWeight(text: String): Int = text.trim().length + LINE_BREAK_WEIGHT

    fun totalWeight(lines: List<String>, selectedIndices: Collection<Int>): Int {
        var total = 0
        for (idx in selectedIndices) {
            val line = lines.getOrNull(idx) ?: continue
            total += lineWeight(line)
        }
        return total
    }

    fun canAdd(lines: List<String>, selectedIndices: Set<Int>, candidateIndex: Int): Boolean {
        if (candidateIndex in selectedIndices) return true
        val candidate = lines.getOrNull(candidateIndex) ?: return false
        if (selectedIndices.isEmpty()) return true
        if (selectedIndices.size >= MAX_HARD_LINES) return false
        val current = totalWeight(lines, selectedIndices)
        return current + lineWeight(candidate) <= MAX_WEIGHTED_CHARS
    }

    fun fillFraction(lines: List<String>, selectedIndices: Collection<Int>): Float {
        if (selectedIndices.isEmpty()) return 0f
        return (totalWeight(lines, selectedIndices).toFloat() / MAX_WEIGHTED_CHARS.toFloat()).coerceIn(0f, 1f)
    }

    fun totalRawChars(lines: List<String>, selectedIndices: Collection<Int>): Int {
        var chars = 0
        for (idx in selectedIndices) {
            chars += lines.getOrNull(idx)?.trim()?.length ?: 0
        }
        return chars
    }
}
