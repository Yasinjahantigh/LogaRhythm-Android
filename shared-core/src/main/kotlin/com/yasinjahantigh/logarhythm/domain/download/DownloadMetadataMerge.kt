package com.yasinjahantigh.logarhythm.domain.download

import com.yasinjahantigh.logarhythm.domain.library.MetadataNormalizer

/** Merge helpers for the Deezer → MusicBrainz → yt-dlp metadata chain. */
object DownloadMetadataMerge {

    private val placeholderValues = setOf(
        "unknown", "unknown artist", "unknown album", "n/a", "na", "none", "null", "-", ""
    )

    fun isPlaceholder(value: String?): Boolean =
        value == null ||
            value.trim().lowercase() in placeholderValues ||
            MetadataNormalizer.isPlaceholderField(value)

    fun pick(vararg candidates: String?): String? =
        candidates.firstOrNull { !isPlaceholder(it) }?.let { MetadataNormalizer.cleanDisplayText(it) }
            ?.takeIf { it.isNotEmpty() }

    /**
     * Keeps the artist that came from the video itself unless a close provider match exists.
     * A compilation or a same-title cover can otherwise replace the real artist, and a provider
     * that only knows the lead artist must not erase the featured artists from the source tag.
     */
    fun preferSourceArtist(sourceArtist: String?, vararg providerArtists: String?): String? {
        val source = sourceArtist?.let { MetadataNormalizer.cleanDisplayText(it) }
            ?.takeUnless { isPlaceholder(it) }
            ?: return pick(*providerArtists)
        val best = providerArtists
            .filter { !isPlaceholder(it) }
            .map { MetadataNormalizer.cleanDisplayText(it!!) }
            .maxByOrNull { similarity(it, source) }
            ?: return source

        if (similarity(best, source) < MIN_ARTIST_SIMILARITY) return source

        val sourceNames = namesIn(source)
        val providerNames = namesIn(best)
        if (sourceNames.isNotEmpty() && providerNames.isNotEmpty() &&
            !providerNames.containsAll(sourceNames)
        ) {
            return source
        }
        return best
    }

    /** Artist names without collaboration words, so "A feat. B" and "A" cannot look equal. */
    private fun namesIn(value: String): Set<String> =
        normalize(value).split(' ')
            .filter { it.isNotBlank() && it !in COLLABORATION_WORDS }
            .toSet()

    private val COLLABORATION_WORDS = setOf("feat", "ft", "featuring", "and", "with", "x", "vs", "و", "با")

    fun normalize(value: String): String =
        MetadataNormalizer.normalizeForComparison(value)

    /** Token Jaccard with a containment boost, enough to reject unrelated covers/songs. */
    fun similarity(a: String, b: String): Double {
        val left = normalize(a).split(' ').filter { it.isNotBlank() }.toSet()
        val right = normalize(b).split(' ').filter { it.isNotBlank() }.toSet()
        if (left.isEmpty() || right.isEmpty()) return 0.0
        val intersection = left.intersect(right).size.toDouble()
        val jaccard = intersection / left.union(right).size
        val containment = intersection / minOf(left.size, right.size)
        return maxOf(jaccard, containment * 0.9)
    }

    private const val MIN_ARTIST_SIMILARITY = 0.5
}
