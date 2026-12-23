package com.yasinjahantigh.logarhythm.domain.lyrics

/**
 * Offset-preserving tokenizer for lyric text. Applies the same character mapping as
 * [com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize] (Persian/Arabic glyph
 * variants, harakat stripping, ASCII/Arabic punctuation collapse, whitespace collapse) but also
 * keeps the original source span of each normalized token, so the exact original text is
 * always rendered verbatim in the final output.
 *
 * Persian ZWNJ is dropped entirely before tokenization and normalization, so compound words such
 * as the ZWNJ-joined form align against ASR output that drops the joiner.
 */
object LyricsTokenizer {

    /** Tokenizes one line. Blank/whitespace-only lines yield no tokens. */
    fun tokenize(line: String, lineIndex: Int): List<TextToken> {
        val tokens = ArrayList<TextToken>()
        var start = -1
        var lastContrib = -1
        val norm = StringBuilder()

        fun flush() {
            if (start >= 0) {
                tokens.add(TextToken(lineIndex, start, lastContrib + 1, norm.toString()))
            }
            start = -1
            lastContrib = -1
            norm.setLength(0)
        }

        for (i in line.indices) {
            val raw = line[i]
            val mapped = mapChar(raw) ?: continue // harakat/marks dropped
            val ch = mapped.lowercaseChar()
            if (ch.isLetterOrDigit() || ch == '\'') {
                if (start < 0) start = i
                lastContrib = i
                norm.append(ch)
            } else {
                flush()
            }
        }
        flush()
        return tokens
    }

    /** Tokenizes every line, keeping an [lineIndex] on each token. Lines are not filtered. */
    fun tokenizeLines(lines: List<String>): List<TextToken> {
        val out = ArrayList<TextToken>()
        for (i in lines.indices) {
            out.addAll(tokenize(lines[i], i))
        }
        return out
    }

    /** Normalizes a single word/token the same way as the tokenizer (used for ASR output). */
    fun normalizeToken(token: String): String {
        val sb = StringBuilder(token.length)
        for (i in token.indices) {
            val mapped = mapChar(token[i]) ?: continue
            val ch = mapped.lowercaseChar()
            if (ch.isLetterOrDigit() || ch == '\'') sb.append(ch)
        }
        return sb.toString()
    }

    /**
     * Infers a narrow ASR language hint (`"fa"` or `"en"`) when the lyrics are strongly
     * dominated (>= 90% of at least 10 letters) by one script. Returns null for bilingual,
     * very short, or ambiguous lyrics so the engine keeps multi-language decoding enabled.
     */
    fun detectLanguageHint(lines: List<String>): String? {
        var persianCount = 0
        var latinCount = 0
        for (line in lines) {
            for (ch in line) {
                when (ch) {
                    in '\u0600'..'\u06FF' -> if (ch.isLetter()) persianCount++
                    in 'a'..'z', in 'A'..'Z' -> latinCount++
                }
            }
        }
        val total = persianCount + latinCount
        if (total < 10) return null
        return when {
            persianCount.toDouble() / total >= 0.90 -> "fa"
            latinCount.toDouble() / total >= 0.90 -> "en"
            else -> null
        }
    }

    internal fun mapChar(raw: Char): Char? = when {
        raw == '‌' -> null // ZWNJ dropped entirely (word joiner across styles)
        raw == '\u064A' || raw == '\u0649' || raw == '\u0626' -> '\u06CC'
        raw == '\u0643' -> '\u06A9'
        raw == '\u0622' || raw == '\u0623' || raw == '\u0625' || raw == '\u0671' -> '\u0627'
        raw == '\u0629' || raw == '\u06C0' -> '\u0647'
        raw in '\u064B'..'\u065F' -> null
        raw == '\u0670' -> null
        raw == '\u0640' -> null // kashida
        raw == '\u00A0' -> ' '
        else -> raw
    }
}
