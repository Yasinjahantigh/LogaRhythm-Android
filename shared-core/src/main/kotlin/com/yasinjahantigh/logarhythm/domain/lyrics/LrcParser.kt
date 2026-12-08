package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.LyricWord
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import java.util.regex.Pattern

/**
 * Standard LRC parser supporting:
 * - Timestamps: [mm:ss.xx], [mm:ss.xxx], [mm:ss]
 * - Multiple timestamps per line: [00:12.00][00:24.00]Lyric line
 * - Offset tag: [offset:+/-millis]
 * - Enhanced LRC word timing: [00:12.00]<00:12.00>Hello <00:12.50>world
 * - Metadata tag exclusion ([ti:], [ar:], [al:], etc.)
 * - Unsynced plain text fallback
 */
object LrcParser {
    private val TIMESTAMP_PATTERN = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]")
    private val OFFSET_PATTERN = Pattern.compile("^\\[offset:\\s*([+-]?\\d+)\\s*\\]", Pattern.CASE_INSENSITIVE)
    private val WORD_TAG_PATTERN = Pattern.compile("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>")
    private val METADATA_TAG_PATTERN = Pattern.compile("^\\[[a-zA-Z]{1,10}:.*\\]")

    fun parse(content: String?): Lyrics {
        if (content.isNullOrBlank()) {
            return Lyrics()
        }

        val len = content.length
        var offsetMs = 0L

        // Pass 1: Scan lines in-place for global [offset:xxx] tag without copying the whole string
        var scan = 0
        while (scan < len) {
            val nl = content.indexOf('\n', scan).let { if (it < 0) len else it }
            val trimmed = trimLineSlice(content, scan, nl)
            if (trimmed.length >= 9 && (trimmed[0] == '[') &&
                trimmed.regionMatches(1, "offset:", 0, 7, ignoreCase = true)
            ) {
                val m = OFFSET_PATTERN.matcher(trimmed)
                if (m.find()) {
                    offsetMs = m.group(1)?.toLongOrNull() ?: 0L
                    break
                }
            }
            scan = nl + 1
        }

        val parsedLines = ArrayList<LyricLine>(32)
        var plainLines: ArrayList<String>? = null
        var needSort = false
        var lastTimestamp = Long.MIN_VALUE

        // Pass 2: Extract timestamped and plain lines
        scan = 0
        while (scan < len) {
            val nl = content.indexOf('\n', scan).let { if (it < 0) len else it }
            val trimmed = trimLineSlice(content, scan, nl)
            scan = nl + 1
            if (trimmed.isEmpty()) continue

            if (trimmed[0] == '[' && trimmed.length >= 9 &&
                trimmed.regionMatches(1, "offset:", 0, 7, ignoreCase = true) &&
                OFFSET_PATTERN.matcher(trimmed).matches()
            ) {
                continue
            }

            // Fast path: standard leading timestamp(s) "[mm:ss.xx]text" with no later '[' and no '<' word tags
            val fast = if (trimmed[0] == '[') tryParseLeadingTimestamp(trimmed, offsetMs) else null
            if (fast != null) {
                val ts = fast.first
                if (ts < lastTimestamp) needSort = true
                lastTimestamp = ts
                parsedLines.add(LyricLine(timestampMs = ts, text = fast.second))
                continue
            }

            if (trimmed.indexOf('[') >= 0) {
                val matcher = TIMESTAMP_PATTERN.matcher(trimmed)
                var timestamps: MutableList<Long>? = null
                var firstMatchTime = 0L
                var count = 0

                while (matcher.find()) {
                    val min = matcher.group(1)?.toLongOrNull() ?: 0L
                    val sec = matcher.group(2)?.toLongOrNull() ?: 0L
                    val fracStr = matcher.group(3)
                    val frac = when (fracStr?.length) {
                        1 -> fracStr.toLong() * 100L
                        2 -> fracStr.toLong() * 10L
                        3 -> fracStr.toLong()
                        else -> 0L
                    }
                    val finalTime = (min * 60_000L + sec * 1_000L + frac + offsetMs).coerceAtLeast(0L)
                    if (count == 0) {
                        firstMatchTime = finalTime
                    } else {
                        if (timestamps == null) timestamps = ArrayList<Long>(4).apply { add(firstMatchTime) }
                        timestamps.add(finalTime)
                    }
                    count++
                }

                if (count > 0) {
                    val body = TIMESTAMP_PATTERN.matcher(trimmed).replaceAll("").trim()
                    val words = if (body.indexOf('<') >= 0) parseWords(body, offsetMs) else emptyList()
                    val text = if (words.isEmpty()) body else WORD_TAG_PATTERN.matcher(body).replaceAll("").trim()
                    if (timestamps == null) {
                        if (firstMatchTime < lastTimestamp) needSort = true
                        lastTimestamp = firstMatchTime
                        parsedLines.add(LyricLine(timestampMs = firstMatchTime, text = text, words = words))
                    } else {
                        for (time in timestamps) {
                            if (time < lastTimestamp) needSort = true
                            lastTimestamp = time
                            val shift = time - firstMatchTime
                            parsedLines.add(
                                LyricLine(
                                    timestampMs = time,
                                    text = text,
                                    words = if (shift == 0L) words else words.map { it.copy(startMs = it.startMs + shift) }
                                )
                            )
                        }
                    }
                    continue
                }
            }

            if (!METADATA_TAG_PATTERN.matcher(trimmed).matches()) {
                val list = plainLines ?: ArrayList<String>(16).also { plainLines = it }
                list.add(trimmed)
            }
        }

        val sortedLines = if (needSort) parsedLines.sortedBy { it.timestampMs } else parsedLines
        val isSynced = sortedLines.isNotEmpty()
        val plainText = if (isSynced) {
            sortedLines.joinToString("\n") { it.text }
        } else {
            plainLines?.joinToString("\n").orEmpty()
        }

        return Lyrics(
            lines = sortedLines,
            plainText = plainText.ifBlank { null },
            isSynced = isSynced,
            offsetMs = offsetMs
        )
    }

    private fun trimLineSlice(source: String, start: Int, end: Int): String {
        var s = start
        var e = end
        while (s < e) {
            val ch = source[s]
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\uFEFF' || ch == '\u0000') s++ else break
        }
        while (e > s) {
            val ch = source[e - 1]
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\uFEFF' || ch == '\u0000') e-- else break
        }
        if (s >= e) return ""
        val slice = source.substring(s, e)
        return if (slice.indexOf('\u0000') >= 0 || slice.indexOf('\uFEFF') >= 0) {
            slice.replace("\uFEFF", "").replace("\u0000", "").trim()
        } else {
            slice
        }
    }

    /**
     * Zero-regex fast path for standard single-timestamp lines "[mm:ss.xx]text" without word tags
     * or multiple timestamps. Returns null if the line needs full regex parsing.
     */
    private fun tryParseLeadingTimestamp(line: String, offsetMs: Long): Pair<Long, String>? {
        val close = line.indexOf(']', 1)
        if (close <= 3 || close > 11) return null
        // Bail to regex if there's another '[' (multi-timestamp) or '<' (word timing)
        if (line.indexOf('[', close + 1) >= 0 || line.indexOf('<', close + 1) >= 0) return null

        val colon = line.indexOf(':', 1)
        if (colon <= 1 || colon >= close - 1) return null
        val min = parseAsciiDigits(line, 1, colon) ?: return null
        if (colon - 1 > 3) return null

        val sep = line.indexOf('.', colon + 1).let { if (it in (colon + 1) until close) it else line.indexOf(':', colon + 1) }
        val secEnd = if (sep in (colon + 1) until close) sep else close
        if (secEnd - (colon + 1) !in 1..2) return null
        val sec = parseAsciiDigits(line, colon + 1, secEnd) ?: return null

        val frac = if (sep in (colon + 1) until close) {
            val fracLen = close - (sep + 1)
            if (fracLen !in 1..3) return null
            val rawFrac = parseAsciiDigits(line, sep + 1, close) ?: return null
            when (fracLen) {
                1 -> rawFrac * 100L
                2 -> rawFrac * 10L
                else -> rawFrac
            }
        } else 0L

        val ts = (min * 60_000L + sec * 1_000L + frac + offsetMs).coerceAtLeast(0L)
        val text = line.substring(close + 1).trim()
        return ts to text
    }

    private fun parseAsciiDigits(s: String, start: Int, end: Int): Long? {
        if (start >= end) return null
        var acc = 0L
        for (i in start until end) {
            val d = s[i] - '0'
            if (d !in 0..9) return null
            acc = acc * 10L + d
        }
        return acc
    }

    /** Splits "<t>word <t>word" into timed words; empty when the line has no word tags. */
    private fun parseWords(body: String, offsetMs: Long): List<LyricWord> {
        val matcher = WORD_TAG_PATTERN.matcher(body)
        val starts = mutableListOf<Triple<Long, Int, Int>>() // time, tag start, tag end
        while (matcher.find()) {
            val min = matcher.group(1)?.toLongOrNull() ?: 0L
            val sec = matcher.group(2)?.toLongOrNull() ?: 0L
            val fracStr = matcher.group(3)
            val frac = when (fracStr?.length) {
                1 -> fracStr.toLong() * 100L
                2 -> fracStr.toLong() * 10L
                3 -> fracStr.toLong()
                else -> 0L
            }
            starts += Triple((min * 60_000L + sec * 1_000L + frac + offsetMs).coerceAtLeast(0L), matcher.start(), matcher.end())
        }
        if (starts.isEmpty()) return emptyList()
        val words = ArrayList<LyricWord>(starts.size)
        for (i in starts.indices) {
            val end = if (i + 1 < starts.size) starts[i + 1].second else body.length
            val text = body.substring(starts[i].third, end)
            if (text.isNotBlank()) words += LyricWord(starts[i].first, text)
        }
        return words
    }

    fun formatTimestamp(ms: Long): String {
        val sb = StringBuilder(8)
        appendTimestamp(sb, ms)
        return sb.toString()
    }

    private fun appendTimestamp(sb: StringBuilder, ms: Long) {
        val clamped = ms.coerceAtLeast(0L)
        val totalSeconds = clamped / 1_000L
        val minutes = totalSeconds / 60L
        val seconds = (totalSeconds % 60L).toInt()
        val hundredths = ((clamped % 1_000L) / 10L).toInt()
        if (minutes < 10L) sb.append('0')
        sb.append(minutes)
        sb.append(':')
        if (seconds < 10) sb.append('0')
        sb.append(seconds)
        sb.append('.')
        if (hundredths < 10) sb.append('0')
        sb.append(hundredths)
    }

    fun formatLines(lines: List<LyricLine>): String {
        if (lines.isEmpty()) return ""
        val sorted = lines.sortedBy { it.timestampMs }
        val sb = StringBuilder(sorted.size * 32)
        for (i in sorted.indices) {
            if (i > 0) sb.append('\n')
            val line = sorted[i]
            sb.append('[')
            appendTimestamp(sb, line.timestampMs)
            sb.append(']')
            if (line.words.isEmpty()) {
                sb.append(line.text)
            } else {
                for (w in line.words) {
                    sb.append('<')
                    appendTimestamp(sb, w.startMs)
                    sb.append('>')
                    sb.append(w.text)
                }
            }
        }
        return sb.toString()
    }

    fun format(lyrics: Lyrics): String = when {
        lyrics.lines.isNotEmpty() -> formatLines(lyrics.lines)
        !lyrics.plainText.isNullOrBlank() -> lyrics.plainText.trim()
        else -> ""
    }
}
