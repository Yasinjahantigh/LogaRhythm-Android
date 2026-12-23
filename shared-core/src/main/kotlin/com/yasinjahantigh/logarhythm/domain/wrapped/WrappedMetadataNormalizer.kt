package com.yasinjahantigh.logarhythm.domain.wrapped

/**
 * Cleans and canonicalizes messy local music metadata (downloaded MP3s, Telegram/WhatsApp audio,
 * Persian/Arabic character variants, site tags, bitrates, track numbers) so Wrapped aggregates
 * true listening habits instead of showing "Unknown", "www.site.com", or duplicate entries.
 */
object WrappedMetadataNormalizer {

    private val GARBAGE_EXACT = setOf(
        "", "unknown", "<unknown>", "unknown artist", "unknown album", "various",
        "various artists", "va", "artist", "album", "untitled", "track", "audio",
        "music", "song", "mp3", "download", "downloads", "telegram", "whatsapp",
        "whatsapp audio", "telegram audio", "instagram", "youtube", "soundcloud",
        "spotify", "ringtone", "voice", "recording", "call", "memo", "podcast",
        "ناشناس", "نامشخص", "بی‌نام", "بی نام", "آهنگ", "موزیک", "موسیقی",
        "دانلود", "تلگرام", "واتساپ", "اینستاگرام", "پادکست", "بدون نام"
    )

    private val URL_OR_HANDLE_REGEX = Regex(
        """(https?://\S+|www\.\S+|t\.me/\S+|@[A-Za-z0-9_.-]+|\b[A-Za-z0-9-]+\.(com|ir|net|org|me|tv|fm|music|cc)\b)""",
        RegexOption.IGNORE_CASE
    )
    private val FILE_EXT_REGEX = Regex("""\.(mp3|flac|m4a|wav|ogg|opus|aac|wma|alac)$""", RegexOption.IGNORE_CASE)
    private val LEADING_TRACK_NUM_REGEX = Regex("""^\s*\d{1,3}\s*[-._)]\s+""")
    private val JUNK_BRACKETS_REGEX = Regex(
        """[\[(][^\]\)]*(320|128|192|256|flac|mp3|official|video|audio|lyrics?|lyric|hq|hd|mv|visualizer|music|download|radiojavan|bia2|nex1|tehran|upmusic|sakhamusic|ir|com|net|t\.me|www)[^\]\)]*[\])]""",
        RegexOption.IGNORE_CASE
    )
    private val FEAT_SPLIT_REGEX = Regex("""\s+(feat\.?|ft\.?|featuring|با\s*همراهی|همراه)\s+""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val EDGE_PUNCT_REGEX = Regex("""^[\s\-_–—·•|/\\]+|[\s\-_–—·•|/\\]+$""")
    private val PURE_NUM_OR_SYMBOL_REGEX = Regex("""^[\d\s\-_–—.,:;!?/\\()\[\]]+$""")

    /** Normalizes Arabic/Persian character variants & collapses whitespace/ZWNJ differences. */
    fun normalizeChars(raw: String): String = raw
        .replace('\u064A', '\u06CC') // Arabic Yeh -> Persian Yeh
        .replace('\u0649', '\u06CC') // Alef Maksura -> Persian Yeh
        .replace('\u0643', '\u06A9') // Arabic Kaf -> Persian Kaf
        .replace('\u0629', '\u0647') // Teh Marbuta -> Heh
        .replace('\u06C0', '\u0647')
        .replace("\u200E", "")
        .replace("\u200F", "")
        .replace('\u00A0', ' ')
        .replace('_', ' ')
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()

    fun isGarbage(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return true
        val cleaned = normalizeChars(raw)
            .replace(URL_OR_HANDLE_REGEX, "")
            .replace(EDGE_PUNCT_REGEX, "")
            .lowercase()
        if (cleaned.length < 2) return true
        if (cleaned in GARBAGE_EXACT) return true
        if (PURE_NUM_OR_SYMBOL_REGEX.matches(cleaned)) return true
        if (cleaned.startsWith("track ") && cleaned.removePrefix("track ").trim().all { it.isDigit() }) return true
        if (cleaned.startsWith("aud-") || cleaned.startsWith("ptt-") || cleaned.startsWith("img_")) return true
        return false
    }

    /** Produces a clean human-readable track title. */
    fun cleanTitle(raw: String): String {
        val step1 = normalizeChars(raw)
            .replace(FILE_EXT_REGEX, "")
            .replace(URL_OR_HANDLE_REGEX, "")
            .replace(JUNK_BRACKETS_REGEX, "")
            .replace(LEADING_TRACK_NUM_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .replace(EDGE_PUNCT_REGEX, "")
            .trim()
        return step1.ifBlank { normalizeChars(raw).ifBlank { "Untitled" } }
    }

    /**
     * Cleans an artist string. Returns null if the tag is garbage/placeholder
     * (so it won't pollute Top Artists, while still counting in total listening minutes).
     */
    fun cleanArtist(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = normalizeChars(raw)
            .replace(URL_OR_HANDLE_REGEX, "")
            .replace(JUNK_BRACKETS_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .replace(EDGE_PUNCT_REGEX, "")
            .trim()
        if (isGarbage(cleaned)) return null
        // Extract primary credited artist when formatted like "Artist A feat. Artist B"
        val primary = cleaned.split(FEAT_SPLIT_REGEX, limit = 2).firstOrNull()?.trim().orEmpty()
        return if (!isGarbage(primary)) primary else cleaned
    }

    /** Cleans an album string. Returns null if empty/placeholder/junk. */
    fun cleanAlbum(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = normalizeChars(raw)
            .replace(URL_OR_HANDLE_REGEX, "")
            .replace(JUNK_BRACKETS_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .replace(EDGE_PUNCT_REGEX, "")
            .trim()
        if (isGarbage(cleaned)) return null
        return cleaned
    }

    /** Canonical deduplication key for artists (ignores ZWNJ, case, diacritics, punctuation). */
    fun canonicalKey(value: String): String {
        return normalizeChars(value)
            .replace("\u200C", "") // ZWNJ
            .replace(Regex("""[\u064B-\u065F\u0670]"""), "") // Persian/Arabic diacritics
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .lowercase()
    }

    /** Canonical key for deduplicating duplicate downloaded copies of the same song. */
    fun trackCanonicalKey(trackKeyFallback: String, title: String, artist: String?): String {
        val tKey = canonicalKey(title)
        if (tKey.length < 2) return trackKeyFallback
        val aKey = artist?.let { canonicalKey(it) }.orEmpty()
        return if (aKey.isNotEmpty()) "$aKey::$tKey" else tKey
    }
}
