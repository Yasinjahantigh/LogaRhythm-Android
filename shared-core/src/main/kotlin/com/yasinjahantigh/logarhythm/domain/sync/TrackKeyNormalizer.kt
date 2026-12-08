package com.yasinjahantigh.logarhythm.domain.sync

import com.yasinjahantigh.logarhythm.domain.download.DownloadMetadataMerge
import com.yasinjahantigh.logarhythm.domain.model.Track
import java.text.Normalizer

/**
 * Pure-JVM track & artist key normalization shared between Sync matching and Release Radar.
 */
object TrackKeyNormalizer {
    private val COMBINING_MARKS = Regex("""\p{Mn}+""")
    private val BRACKET_SUFFIX = Regex(
        """\s*[\(\[](?:feat\.?|ft\.?|official|audio|video|lyric|lyrics|remix|live).*?[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    internal val ARTIST_DELIMITERS = Regex("""\s*(?:,|&|feat\.?|ft\.?|x|×|و)\s*""", RegexOption.IGNORE_CASE)

    fun titleKey(artist: String, title: String): String =
        "tk:${normalizeArtistKey(artist)}::${normalizeTrackTitle(title)}"

    fun titleKeyNormalized(normalizedArtist: String, normalizedTitle: String): String =
        "tk:$normalizedArtist::$normalizedTitle"

    fun normalizeTrackTitle(title: String): String {
        val cleaned = if (title.indexOf('(') >= 0 || title.indexOf('[') >= 0) {
            title.replace(BRACKET_SUFFIX, "")
        } else {
            title
        }
        return normalizeArtistKey(cleaned).ifBlank { normalizeArtistKey(title) }
    }

    fun normalizeArtistKey(name: String): String {
        val len = name.length
        if (len == 0) return ""

        // Fast single-pass ASCII path (zero Normalizer.normalize or Regex overhead)
        var isSimpleAscii = true
        for (i in 0 until len) {
            if (name[i].code >= 0x80) {
                isSimpleAscii = false
                break
            }
        }
        if (isSimpleAscii) {
            val sb = StringBuilder(len)
            var prevSpace = true
            for (i in 0 until len) {
                val ch = name[i]
                if (ch.isWhitespace()) {
                    if (!prevSpace) {
                        sb.append(' ')
                        prevSpace = true
                    }
                } else {
                    sb.append(if (ch in 'A'..'Z') (ch.code + 32).toChar() else ch)
                    prevSpace = false
                }
            }
            val outLen = sb.length
            if (outLen > 0 && sb[outLen - 1] == ' ') sb.setLength(outLen - 1)
            return sb.toString()
        }

        val nfkd = Normalizer.normalize(name, Normalizer.Form.NFKD)
        val noMarks = COMBINING_MARKS.replace(nfkd, "")
        val sb = StringBuilder(noMarks.length)
        var prevSpace = true
        for (i in 0 until noMarks.length) {
            val raw = noMarks[i]
            val ch = when (raw) {
                'ي', 'ى' -> 'ی'
                'ك' -> 'ک'
                '\u200C', '\u200D' -> ' '
                else -> raw
            }
            if (ch.isWhitespace()) {
                if (!prevSpace) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else {
                sb.append(ch.lowercaseChar())
                prevSpace = false
            }
        }
        val outLen = sb.length
        if (outLen > 0 && sb[outLen - 1] == ' ') sb.setLength(outLen - 1)
        return sb.toString()
    }

    fun isArtistMatch(candidateArtist: String, targetArtist: String): Boolean {
        val a = normalizeArtistKey(candidateArtist)
        val b = normalizeArtistKey(targetArtist)
        if (a.isBlank() || b.isBlank()) return false
        if (a == b || a.contains(b) || b.contains(a)) return true
        return DownloadMetadataMerge.similarity(a, b) >= 0.78
    }

    fun ownedTrackKeys(tracks: Collection<Track>): Set<String> = buildSet(tracks.size * 2) {
        for (track in tracks) {
            val tTitle = track.title
            if (tTitle.isBlank()) continue
            if (track.artist.isNotBlank()) {
                add(titleKey(track.artist, tTitle))
                track.artist.split(ARTIST_DELIMITERS).forEach { part ->
                    if (part.isNotBlank()) add(titleKey(part, tTitle))
                }
            }
            if (track.albumArtist.isNotBlank() && !track.albumArtist.equals(track.artist, ignoreCase = true)) {
                add(titleKey(track.albumArtist, tTitle))
            }
        }
    }

    fun isTrackOwned(artist: String, title: String, ownedKeys: Set<String>): Boolean {
        if (ownedKeys.isEmpty() || title.isBlank()) return false
        if (titleKey(artist, title) in ownedKeys) return true
        return artist.split(ARTIST_DELIMITERS).any { part ->
            part.isNotBlank() && titleKey(part, title) in ownedKeys
        }
    }
}
