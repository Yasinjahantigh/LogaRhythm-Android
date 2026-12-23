package com.yasinjahantigh.logarhythm.domain.lyrics

/**
 * Distinguishes actual sung lyric lines from section headers like `[Verse]` / `[قسمت ۱: ...]`
 * and from website/lyrics-source boilerplate such as `متن آهنگ «...» از ...`.
 *
 * Section headers (typically imported from Genius) and source boilerplate are not sung lyrics
 * and are removed before synchronization so they never appear in the generated LRC.
 */
object LyricsLineClassifier {

    private val SECTION_HEADER = Regex("""^\s*[؛;]*\s*\[.*\]\s*[؛;]*\s*$""")
    private val CURLY_HEADER = Regex("""^\s*[؛;]*\s*\{.*\}\s*[؛;]*\s*$""")
    // Parenthesised section labels like "(Verse 1)" / "(Chorus)" / "(قسمت ۱: ...)".
    // Require a known label plus an optional number or trailing detail so parenthesised
    // backing-vocal lyric lines are still treated as sung text.
    private val PAREN_HEADER = Regex(
        """^\s*[؛;]*\s*\(\s*(?:verse|chorus|pre[- ]?chorus|bridge|hook|refrain|intro|outro|interlude|""" +
            """instrumental|break|drop|post[- ]?chorus|قسمت|همخوان|کورس|پل|کوییز|ورس|بیت|بند|تکرار)""" +
            """\s*(?:[0-9۰-۹]+)?\s*(?:[:：\-–].*)?\)\s*[؛;]*\s*$""",
        RegexOption.IGNORE_CASE
    )
    // Bracketless Persian section labels occasionally produced by lyrics sites.
    // Require a number or a colon/dash so ordinary lyric lines starting with a label word survive.
    private val PERSIAN_HEADER = Regex(
        """^\s*(قسمت|همخوان|کورس|پل|کوییز|ورس|بیت|بند|تکرار)\s*([0-9۰-۹]+)?\s*(?:[:：\-–].*)?$"""
    )
    private val METADATA = Regex(
        """^\s*(متن\s+(آهنگ|ترانه|موزیک)|دانلود\s+(آهنگ|موزیک|ترانه)|""" +
            """ترانه\s*سرا|شعر\s+(?:از|توسط)|آهنگ\s+(?:از|توسط)|تنظیم\s+(?:از|توسط)|""" +
            """آهنگ\s*[:：]|آلبوم\s*[:：]|تنظیم\s*[:：]|آهنگساز\s*[:：]|خواننده\s*[:：]|""" +
            """تهیه\s*کننده\s*[:：]|کاور\s*[:：]|میکس\s*[:：]|مسترینگ\s*[:：]|""" +
            """(lyrics?|title|artist|album|composer|producer|arranger|mix(?:ing)?|master(?:ing)?)\s*[:：]|""" +
            """(?:lyrics?|written|produced|composed|music|mixed|mastered|arranged)\s+by\s*[:：]?)""",
        RegexOption.IGNORE_CASE
    )
    private val SITE_URL = Regex("""^\s*(https?://|www\.)\S+\s*$""", RegexOption.IGNORE_CASE)

    // Matches explicit trailing inline repeat suffixes like "(2x)", "(x2)", "(×2)", "2x", "x2",
    // "×2", "(۲ بار)", "(2 بار)", "(دو بار)", "(سه بار)", "(چهار بار)".
    // Requires non-empty lyric text before the marker so standalone lines are not touched.
    private val TRAILING_REPEAT_SUFFIX = Regex(
        """^(.+?)(?:\s*\(\s*(?:(?:[x×]\s*([2-9]|[۲-۹])|([2-9]|[۲-۹])\s*[x×])|(?:([2-9]|[۲-۹]|دو|سه|چهار)\s*بار))\s*\)|\s+(?:[x×]\s*([2-9]|[۲-۹])|([2-9]|[۲-۹])\s*[x×]))\s*$""",
        RegexOption.IGNORE_CASE
    )

    fun isSectionHeader(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        return SECTION_HEADER.matches(trimmed) ||
            CURLY_HEADER.matches(trimmed) ||
            PAREN_HEADER.matches(trimmed) ||
            PERSIAN_HEADER.matches(trimmed)
    }

    fun isSourceMetadata(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        return METADATA.containsMatchIn(trimmed) || SITE_URL.matches(trimmed)
    }

    fun isNonLyric(line: String): Boolean = isSectionHeader(line)

    /**
     * Expands clear trailing inline repeat suffixes such as `(2x)`, `x2`, `(۲ بار)`, or `(دو بار)`
     * into repeated lyric lines (clamped to 2..4 repetitions).
     */
    fun expandRepeatMarkers(lines: List<String>): List<String> {
        if (lines.isEmpty()) return emptyList()
        val out = ArrayList<String>(lines.size)
        for (raw in lines) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val match = TRAILING_REPEAT_SUFFIX.matchEntire(trimmed)
            if (match == null) {
                out.add(trimmed)
                continue
            }
            val lyricBody = match.groupValues[1].trim()
            if (lyricBody.isEmpty()) {
                out.add(trimmed)
                continue
            }
            val rawCount = (2..6).firstNotNullOfOrNull { idx ->
                match.groupValues[idx].takeIf { it.isNotEmpty() }
            }
            val count = parseRepeatCount(rawCount)
            if (count == null) {
                out.add(trimmed)
                continue
            }
            val clamped = count.coerceIn(2, 4)
            repeat(clamped) { out.add(lyricBody) }
        }
        return out
    }

    private fun parseRepeatCount(token: String?): Int? {
        if (token.isNullOrBlank()) return null
        return when (token.trim()) {
            "دو" -> 2
            "سه" -> 3
            "چهار" -> 4
            else -> {
                val ascii = buildString(token.length) {
                    for (ch in token) {
                        when (ch) {
                            in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                            in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                            else -> append(ch)
                        }
                    }
                }
                ascii.toIntOrNull()?.takeIf { it >= 2 }
            }
        }
    }

    /** Removes website/source boilerplate and section headers, keeping only lyric lines. */
    fun cleanSourceLines(plainText: String): List<String> = expandRepeatMarkers(
        plainText
            .split('\n')
            .map { it.trim() }
            .filter {
                it.isNotEmpty() && !isSourceMetadata(it) && !isSectionHeader(it)
            }
    )
}
