package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics

/**
 * Editable lyric line with a stable [id] so Compose lists retain scroll position and text-field
 * focus while timestamps change.
 */
data class EditableLyricLine(
    val id: Long,
    val timestampMs: Long,
    val text: String
)

/**
 * Pure-Kotlin state transitions for the manual Lyrics Timing Studio on Android and Desktop.
 */
object LrcEditorOps {

    private const val DEFAULT_PLAIN_STEP_MS = 3_000L
    private const val DEFAULT_DUPLICATE_GAP_MS = 2_000L

    fun fromLyrics(lyrics: Lyrics): List<EditableLyricLine> {
        var nextId = 1L
        return if (lyrics.lines.isNotEmpty()) {
            lyrics.lines.map { line ->
                EditableLyricLine(
                    id = nextId++,
                    timestampMs = line.timestampMs.coerceAtLeast(0L),
                    text = line.text
                )
            }
        } else {
            val rawLines = lyrics.plainText.orEmpty()
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            rawLines.mapIndexed { idx, txt ->
                EditableLyricLine(
                    id = nextId++,
                    timestampMs = idx * DEFAULT_PLAIN_STEP_MS,
                    text = txt
                )
            }
        }
    }

    fun nextIdFor(lines: List<EditableLyricLine>): Long =
        (lines.maxOfOrNull { it.id } ?: 0L) + 1L

    fun nudgeLine(
        lines: List<EditableLyricLine>,
        index: Int,
        deltaMs: Long,
        cascadeFollowing: Boolean
    ): List<EditableLyricLine> {
        if (index !in lines.indices || deltaMs == 0L) return lines
        val oldTs = lines[index].timestampMs
        val newTs = (oldTs + deltaMs).coerceAtLeast(0L)
        val actualDelta = newTs - oldTs
        if (actualDelta == 0L) return lines
        return lines.mapIndexed { i, line ->
            when {
                i == index -> line.copy(timestampMs = newTs)
                cascadeFollowing && i > index -> line.copy(timestampMs = (line.timestampMs + actualDelta).coerceAtLeast(0L))
                else -> line
            }
        }
    }

    fun shiftAll(
        lines: List<EditableLyricLine>,
        deltaMs: Long
    ): List<EditableLyricLine> {
        if (lines.isEmpty() || deltaMs == 0L) return lines
        return lines.map { line ->
            line.copy(timestampMs = (line.timestampMs + deltaMs).coerceAtLeast(0L))
        }
    }

    fun stampLine(
        lines: List<EditableLyricLine>,
        index: Int,
        positionMs: Long,
        cascadeFollowing: Boolean
    ): List<EditableLyricLine> {
        if (index !in lines.indices) return lines
        val oldTs = lines[index].timestampMs
        val newTs = positionMs.coerceAtLeast(0L)
        val actualDelta = newTs - oldTs
        return lines.mapIndexed { i, line ->
            when {
                i == index -> line.copy(timestampMs = newTs)
                cascadeFollowing && i > index -> line.copy(timestampMs = (line.timestampMs + actualDelta).coerceAtLeast(0L))
                else -> line
            }
        }
    }

    fun updateText(
        lines: List<EditableLyricLine>,
        index: Int,
        text: String
    ): List<EditableLyricLine> {
        if (index !in lines.indices) return lines
        return lines.toMutableList().apply {
            this[index] = this[index].copy(text = text)
        }
    }

    fun duplicateLine(
        lines: List<EditableLyricLine>,
        index: Int,
        nextId: Long
    ): List<EditableLyricLine> {
        if (index !in lines.indices) return lines
        val source = lines[index]
        val copy = EditableLyricLine(
            id = nextId,
            timestampMs = (source.timestampMs + DEFAULT_DUPLICATE_GAP_MS).coerceAtLeast(0L),
            text = source.text
        )
        return lines.toMutableList().apply {
            add(index + 1, copy)
        }
    }

    fun insertLineAfter(
        lines: List<EditableLyricLine>,
        index: Int,
        timestampMs: Long,
        nextId: Long
    ): List<EditableLyricLine> {
        val inserted = EditableLyricLine(
            id = nextId,
            timestampMs = timestampMs.coerceAtLeast(0L),
            text = ""
        )
        val targetPos = if (lines.isEmpty()) 0 else (index + 1).coerceIn(0, lines.size)
        return lines.toMutableList().apply {
            add(targetPos, inserted)
        }
    }

    fun deleteLine(
        lines: List<EditableLyricLine>,
        index: Int
    ): List<EditableLyricLine> {
        if (index !in lines.indices) return lines
        return lines.toMutableList().apply {
            removeAt(index)
        }
    }

    fun sortByTimestamp(lines: List<EditableLyricLine>): List<EditableLyricLine> =
        lines.sortedBy { it.timestampMs }

    fun activeLineIndex(
        lines: List<EditableLyricLine>,
        positionMs: Long
    ): Int {
        if (lines.isEmpty()) return -1
        var bestIdx = -1
        var bestTs = Long.MIN_VALUE
        for (i in lines.indices) {
            val ts = lines[i].timestampMs
            if (ts <= positionMs && ts >= bestTs) {
                bestTs = ts
                bestIdx = i
            }
        }
        return bestIdx
    }

    fun toLyricLines(lines: List<EditableLyricLine>): List<LyricLine> =
        lines
            .mapNotNull { line ->
                val trimmed = line.text.trim()
                if (trimmed.isEmpty()) null else LyricLine(line.timestampMs.coerceAtLeast(0L), trimmed)
            }
            .sortedBy { it.timestampMs }

    /** Formats a millisecond position as `mm:ss.xx` (centiseconds) for studio editing. */
    fun formatClockCs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        val cs = (safe % 1000L) / 10L
        return "%02d:%02d.%02d".format(java.util.Locale.ROOT, minutes, seconds, cs)
    }

    /** Formats a millisecond duration as `mm:ss`. */
    fun formatClockSec(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        return "%02d:%02d".format(java.util.Locale.ROOT, minutes, seconds)
    }
}
