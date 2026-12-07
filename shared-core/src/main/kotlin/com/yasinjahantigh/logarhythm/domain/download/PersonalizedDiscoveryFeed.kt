package com.yasinjahantigh.logarhythm.domain.download

import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitter
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.taste.TasteProfile

/**
 * Ranks the listener's own library artists by how heavily they play them and builds an
 * ordered, deduplicated discovery feed from online catalog recommendations.
 */
object PersonalizedDiscoveryFeed {

    private val IGNORED_ARTISTS = setOf(
        "unknown",
        "unknown artist",
        "<unknown>",
        "various artists",
        "نامشخص",
        "هنرمند ناشناس"
    )

    /**
     * Returns up to [limit] artist display names from [tracks], ordered primarily by
     * listening affinity/play history ([events]) and secondarily by library track count.
     */
    fun rankLibraryArtists(
        tracks: List<Track>,
        events: List<PlayEvent>,
        limit: Int = 6
    ): List<String> {
        if (tracks.isEmpty() || limit <= 0) return emptyList()

        val tracksById = tracks.associateBy { it.id }
        val profile = TasteProfile.build(events = events, library = tracks)

        val playScoreByArtistKey = HashMap<String, Double>()
        for (ev in events) {
            val track = tracksById[ev.trackId] ?: continue
            val weight = if (ev.skipped) {
                0.0
            } else {
                val mins = (ev.listenedMs.coerceAtLeast(15_000L) / 60_000.0).coerceAtMost(10.0)
                1.0 + mins * 0.25
            }
            if (weight <= 0.0) continue
            for (part in ArtistSplitter.split(track.artist)) {
                val key = normalizeKey(part)
                if (isUsableArtistKey(key)) {
                    playScoreByArtistKey[key] = (playScoreByArtistKey[key] ?: 0.0) + weight
                }
            }
        }

        data class ArtistBucket(
            var displayName: String,
            var ownedCount: Int = 0,
            var score: Double = 0.0
        )

        val buckets = LinkedHashMap<String, ArtistBucket>()
        for (track in tracks) {
            for (part in ArtistSplitter.split(track.artist)) {
                val clean = part.trim()
                val key = normalizeKey(clean)
                if (!isUsableArtistKey(key)) continue
                val bucket = buckets.getOrPut(key) { ArtistBucket(displayName = clean) }
                bucket.ownedCount++
            }
        }

        if (buckets.isEmpty()) return emptyList()

        for ((key, bucket) in buckets) {
            val affinity = profile.artistAffinity(bucket.displayName).coerceAtLeast(0.0)
            val directPlayScore = playScoreByArtistKey[key] ?: 0.0
            // Listening weight dominates; owned track count breaks ties and ranks unplayed libraries.
            bucket.score = (affinity * 10.0) + (directPlayScore * 5.0) + bucket.ownedCount.toDouble()
        }

        return buckets.values
            .sortedWith(
                compareByDescending<ArtistBucket> { it.score }
                    .thenByDescending { it.ownedCount }
                    .thenBy { it.displayName.lowercase() }
            )
            .take(limit)
            .map { it.displayName }
    }

    /**
     * Combines candidate tracks fetched for each ranked artist while keeping the user's
     * most-listened artists first, interleaving across artists after top picks, and
     * deduplicating tracks across iTunes / Deezer.
     */
    fun buildArtistOrderedFeed(
        rankedArtists: List<String>,
        candidatesByArtist: Map<String, List<DownloadSearchResult>>,
        limit: Int = 24
    ): List<DownloadSearchResult> {
        if (rankedArtists.isEmpty() || limit <= 0) return emptyList()

        val seenKeys = HashSet<String>()
        val queues = rankedArtists.map { artist ->
            val raw = candidatesByArtist[artist].orEmpty()
            ArrayDeque(
                raw.filter { item ->
                    val artistMatches = ArtistMerger.areArtistsMatching(item.artist, artist) ||
                        normalizeKey(item.artist).contains(normalizeKey(artist))
                    artistMatches && item.title.isNotBlank()
                }
            )
        }

        val out = ArrayList<DownloadSearchResult>(limit)

        fun tryAdd(item: DownloadSearchResult): Boolean {
            val key = trackDedupeKey(item)
            if (key.isBlank() || !seenKeys.add(key)) return false
            out += item
            return true
        }

        // First pass: give the user's #1 and #2 most-listened artists immediate presence,
        // then round-robin through the rest in strict listening order so variety stays high.
        var round = 0
        while (out.size < limit && round < 10) {
            var addedThisRound = false
            for (index in queues.indices) {
                val queue = queues[index]
                val takesInRound = if (round == 0 && index < 2) 2 else 1
                var taken = 0
                while (taken < takesInRound && queue.isNotEmpty() && out.size < limit) {
                    if (tryAdd(queue.removeFirst())) {
                        taken++
                        addedThisRound = true
                    }
                }
            }
            if (!addedThisRound && queues.all { it.isEmpty() }) break
            round++
        }

        return out
    }

    private fun isUsableArtistKey(key: String): Boolean =
        key.length >= 2 && key !in IGNORED_ARTISTS

    private fun normalizeKey(raw: String): String =
        ArtistMerger.normalizeRawString(raw)

    private fun trackDedupeKey(item: DownloadSearchResult): String {
        val t = ArtistMerger.normalizeRawString(item.title)
        val a = ArtistMerger.normalizeRawString(item.artist)
        return if (t.isBlank()) "" else "$t|$a"
    }
}
