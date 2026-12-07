package com.yasinjahantigh.logarhythm.domain.sync

import com.yasinjahantigh.logarhythm.domain.download.DownloadMetadataMerge
import com.yasinjahantigh.logarhythm.domain.model.Track
import java.text.Normalizer

/**
 * Pure-JVM track & artist key normalization shared between Sync matching and Release Radar.
 */
object TrackKeyNormalizer {
    private val COMBINING_MARKS = Regex("""\p{Mn}+""")
    private val WHITESPACE = Regex("""\s+""")
    private val BRACKET_SUFFIX = Regex(
        """\s*[\(\[](?:feat\.?|ft\.?|official|audio|video|lyric|lyrics|remix|live).*?[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val ARTIST_DELIMITERS = Regex("""\s*(?:,|&|feat\.?|ft\.?|x|×|و)\s*""", RegexOption.IGNORE_CASE)

    fun titleKey(artist: String, title: String): String =
        "tk:${normalizeArtistKey(artist)}::${normalizeTrackTitle(title)}"

    fun normalizeTrackTitle(title: String): String {
        val cleaned = title.replace(BRACKET_SUFFIX, "")
        return normalizeArtistKey(cleaned).ifBlank { normalizeArtistKey(title) }
    }

    fun normalizeArtistKey(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFKD)
            .replace(COMBINING_MARKS, "")
            .replace('ي', 'ی')
            .replace('ى', 'ی')
            .replace('ك', 'ک')
            .lowercase()
            .replace(WHITESPACE, " ")
            .trim()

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
