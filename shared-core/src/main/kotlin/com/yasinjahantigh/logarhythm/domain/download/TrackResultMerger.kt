package com.yasinjahantigh.logarhythm.domain.download

import com.yasinjahantigh.logarhythm.core.utils.SearchUtils
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import java.util.Locale

/**
 * Deduplicates matching track results returned by multiple download sources (iTunes, Deezer,
 * Saavn, Radio Javan, Persian Web, yt-dlp) into a single clean result card per track.
 * Albums and artists are left untouched (handled by [ArtistMerger]).
 */
object TrackResultMerger {

    private val NOISE_BRACKETS_REGEX = Regex(
        """[\(\[\{][^\)\]\}]*(?:official|audio|video|lyric|lyrics|hq|hd|320|128|kbps|remix\s*free|full\s*version)[^\)\]\}]*[\)\]\}]""",
        RegexOption.IGNORE_CASE
    )
    private val NOISE_SUFFIX_REGEX = Regex(
        """\b(?:320\s*kbps|128\s*kbps|official\s+(?:audio|video|music\s+video))\b""",
        RegexOption.IGNORE_CASE
    )
    private val PUNCT_REGEX = Regex("""[^\p{L}\p{N}\s]""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun mergeTrackResults(
        results: List<DownloadSearchResult>,
        sourcePriority: Map<DownloadSource, Int> = emptyMap()
    ): List<DownloadSearchResult> {
        if (results.size <= 1) return results

        val out = mutableListOf<DownloadSearchResult>()
        val trackIndexByKey = HashMap<String, Int>()

        for (item in results) {
            if (item.kind != DownloadResultKind.TRACK) {
                out.add(item)
                continue
            }
            val key = normalizedTrackKey(item.artist, item.title)
            if (key.isBlank()) {
                out.add(item)
                continue
            }
            val existingIdx = trackIndexByKey[key]
            if (existingIdx == null) {
                trackIndexByKey[key] = out.size
                out.add(item)
            } else {
                val existing = out[existingIdx]
                out[existingIdx] = pickBetter(existing, item, sourcePriority)
            }
        }
        return out
    }

    internal fun normalizedTrackKey(artist: String, title: String): String {
        val cleanTitle = cleanField(title)
        if (cleanTitle.isBlank()) return ""
        val cleanArtist = cleanField(artist)
            .let { if (it in PLACEHOLDER_ARTISTS) "" else it }
        return if (cleanArtist.isBlank()) cleanTitle else "$cleanArtist|$cleanTitle"
    }

    private fun cleanField(raw: String): String {
        if (raw.isBlank()) return ""
        val base = raw
            .replace(NOISE_BRACKETS_REGEX, " ")
            .replace(NOISE_SUFFIX_REGEX, " ")
        return SearchUtils.normalize(base)
            .lowercase(Locale.ROOT)
            .replace(PUNCT_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun pickBetter(
        existing: DownloadSearchResult,
        candidate: DownloadSearchResult,
        sourcePriority: Map<DownloadSource, Int>
    ): DownloadSearchResult {
        val existingScore = score(existing, sourcePriority)
        val candidateScore = score(candidate, sourcePriority)
        val winner = if (candidateScore > existingScore) candidate else existing
        val loser = if (winner === candidate) existing else candidate

        // Fill in missing metadata from the secondary match so the single card is as rich as possible.
        return winner.copy(
            thumbnailUrl = winner.thumbnailUrl?.takeIf { it.isNotBlank() } ?: loser.thumbnailUrl,
            album = winner.album.takeIf { it.isNotBlank() } ?: loser.album,
            durationMs = if (winner.durationMs > 0L) winner.durationMs else loser.durationMs
        )
    }

    private fun score(
        item: DownloadSearchResult,
        sourcePriority: Map<DownloadSource, Int>
    ): Int {
        var s = 0
        val rank = sourcePriority[item.source]
        if (rank != null) {
            s += (20 - rank).coerceAtLeast(0) * 10
        }
        if (item.hasReadyAudio) s += 8
        if (!item.thumbnailUrl.isNullOrBlank()) s += 6
        if (item.durationMs > 0L) s += 4
        if (item.album.isNotBlank()) s += 2
        if (item.source == DownloadSource.PERSIAN_WEB) s -= 15
        return s
    }

    private val PLACEHOLDER_ARTISTS = setOf("unknown", "unknown artist", "various artists")
}
