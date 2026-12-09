package com.yasinjahantigh.logarhythm.domain.library

import java.text.Normalizer

/**
 * A recording-level identity for a track, shared by Android, Desktop and the trainer pipeline.
 *
 * Different from [com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer], which exists for
 * cross-device sync and must stay untouched. This one additionally:
 *  - folds Persian/Arabic letter variants and diacritics,
 *  - removes download noise such as `[320]`, `(Official Audio)` or channel suffixes,
 *  - keeps a version tag so live / remix / acoustic / cover versions stay separate keys.
 */
object TrackIdentity {

    /** Bracket groups that only describe the file/upload, not the recording. */
    private val NOISE_KEYWORDS = listOf(
        "official", "audio", "video", "lyric", "lyrics", "visualizer", "music video",
        "mv", "hq", "hd", "320", "128", "192", "64kbps", "kbps", "mp3", "m4a",
        "full song", "new song", "دانلود", "آهنگ جدید", "کلیپ", "متن آهنگ"
    )

    /** Bracket groups that describe a distinct recording and must survive in the key. */
    private val VERSION_KEYWORDS = listOf(
        "live", "remix", "acoustic", "unplugged", "cover", "instrumental", "karaoke",
        "demo", "extended", "edit", "remaster", "remastered", "speed up", "slowed", "8d",
        "زنده", "ریمیکس", "بدون کلام", "بیکلام", "کاور"
    )

    private val BRACKET_GROUP = Regex("""[\(\[]([^\)\]]*)[\)\]]""")
    private val FEATURING = Regex("""\s*[\(\[]?\s*\b(?:feat|ft|featuring|با همکاری)\b\.?\s+.*$""", RegexOption.IGNORE_CASE)
    private val COMBINING_MARKS = Regex("""\p{Mn}+""")
    private val NON_KEY_CHARS = Regex("""[^\p{L}\p{N}]+""")

    /** Canonical key for a recording, e.g. `rk:artist::title` or `rk:artist::title::live`. */
    fun trackKey(artist: String, title: String): String {
        val baseArtist = normalize(artist)
        val (strippedTitle, version) = extractVersion(title)
        val baseTitle = cleanTitle(strippedTitle)
        val cleanTitle = normalize(baseTitle)
        if (cleanTitle.isEmpty()) return ""
        val prefix = if (baseArtist.isEmpty()) "unknown" else baseArtist
        return buildString {
            append("rk:")
            append(prefix)
            append("::")
            append(cleanTitle)
            if (version.isNotEmpty()) {
                append("::")
                append(version)
            }
        }
    }

    /** Removes upload noise but keeps readable metadata, for display and for the trainer's alias view. */
    fun cleanTitle(title: String): String {
        val withoutNoise = BRACKET_GROUP.replace(title) { match ->
            val inner = match.groupValues[1]
            if (hasVersionKeyword(inner) || !hasNoiseKeyword(inner)) match.value else " "
        }
        return stripFeaturing(withoutNoise).replace(Regex("""\s{2,}"""), " ").trim()
    }

    /** Version tag of a title, empty for the plain studio recording. */
    fun versionTag(title: String): String = extractVersion(title).second

    /** Folds Arabic/Persian variants and strips punctuation so two spellings collapse to one key. */
    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val withoutMarks = COMBINING_MARKS.replace(
            Normalizer.normalize(raw, Normalizer.Form.NFKD),
            ""
        )
        val folded = StringBuilder(withoutMarks.length)
        for (ch in withoutMarks) {
            folded.append(
                when (ch) {
                    '\u064A', '\u0649', '\u0626' -> '\u06CC' // ي / ى / ئ -> ی
                    '\u0643' -> '\u06A9'                     // ك -> ک
                    '\u0629' -> '\u0647'                     // ة -> ه
                    '\u0623', '\u0625', '\u0622' -> '\u0627' // أ إ آ -> ا
                    '\u0624' -> '\u0648'                     // ؤ -> و
                    '\u0640' -> ' '                          // tatweel
                    '\u200C', '\u200D', '\u200E', '\u200F' -> ' '
                    in '\u0660'..'\u0669' -> ('0' + (ch - '\u0660'))
                    in '\u06F0'..'\u06F9' -> ('0' + (ch - '\u06F0'))
                    else -> ch
                }
            )
        }
        val lowered = folded.toString().lowercase()
        return NON_KEY_CHARS.replace(lowered, " ").trim().replace(Regex("""\s+"""), " ")
    }

    private fun stripFeaturing(title: String): String =
        title.replace(FEATURING, " ").trim()

    private fun extractVersion(title: String): Pair<String, String> {
        var version = ""
        val base = BRACKET_GROUP.replace(title) { match ->
            val inner = match.groupValues[1]
            val keyword = VERSION_KEYWORDS.firstOrNull { inner.contains(it, ignoreCase = true) }
            if (keyword != null) {
                if (version.isEmpty()) version = canonicalVersion(inner, keyword)
                " "
            } else {
                match.value
            }
        }
        // A bare trailing "- Live" / "- Remix" also marks a version.
        if (version.isEmpty()) {
            val keyword = VERSION_KEYWORDS.firstOrNull { title.contains(" - $it", ignoreCase = true) }
            if (keyword != null) {
                version = canonicalVersion(title, keyword)
                val stripped = title.replace(
                    Regex("""\s*[-–—]\s*.*\b${Regex.escape(keyword)}\b.*$""", RegexOption.IGNORE_CASE),
                    " "
                )
                return stripped.trim() to version
            }
        }
        return base to version
    }

    private fun canonicalVersion(text: String, keyword: String): String {
        val lower = keyword.lowercase()
        return when (lower) {
            "remaster", "remastered" -> "remaster"
            "speed up" -> "speedup"
            "slowed" -> "slowed"
            "8d" -> "8d"
            "زنده" -> "live"
            "ریمیکس" -> "remix"
            "بدون کلام", "بیکلام" -> "instrumental"
            "کاور" -> "cover"
            else -> lower
        }.ifEmpty { normalize(text).ifEmpty { "version" } }
    }

    private fun hasNoiseKeyword(text: String): Boolean =
        NOISE_KEYWORDS.any { text.contains(it, ignoreCase = true) }

    private fun hasVersionKeyword(text: String): Boolean =
        VERSION_KEYWORDS.any { text.contains(it, ignoreCase = true) }
}
