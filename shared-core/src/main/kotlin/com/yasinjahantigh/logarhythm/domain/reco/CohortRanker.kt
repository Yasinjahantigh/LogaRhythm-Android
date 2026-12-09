package com.yasinjahantigh.logarhythm.domain.reco

import com.yasinjahantigh.logarhythm.domain.library.TrackIdentity
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.Track

/**
 * Applies the collective slice as a small, bounded nudge. It never replaces the local engine:
 * the local score keeps deciding, cohort edges only break ties and lift tracks that listeners
 * with overlapping taste actually play together.
 */
object CohortRanker {

    /** Keys of the most recent completed listens, used as the "who am I like right now" seeds. */
    fun seedKeys(
        events: List<PlayEvent>,
        library: List<Track>,
        limit: Int = 5
    ): List<String> {
        if (events.isEmpty() || library.isEmpty() || limit <= 0) return emptyList()
        val byId = library.associateBy { it.id }
        val keys = LinkedHashSet<String>(limit)
        for (event in events.asSequence().filter { !it.skipped }.sortedByDescending { it.timestamp }) {
            val track = byId[event.trackId] ?: continue
            val key = TrackIdentity.trackKey(track.artist, track.title)
            if (key.isNotEmpty()) keys.add(key)
            if (keys.size >= limit) break
        }
        return keys.toList()
    }

    /**
     * Re-ranks an already ordered list. [strength] 0 keeps the original order; 1 is the default
     * small nudge (a cohort hit can move a track a few places, not to the top of everything).
     */
    fun rerank(
        tracks: List<Track>,
        seeds: List<String>,
        signals: CohortSignals,
        strength: Double = 1.0
    ): List<Track> {
        if (tracks.size < 2 || seeds.isEmpty() || signals.isEmpty || strength <= 0.0) return tracks
        val total = tracks.size
        val relevanceCache = HashMap<String, Double>(total)
        val scored = tracks.mapIndexed { index, track ->
            val key = TrackIdentity.trackKey(track.artist, track.title)
            val relevance = if (key.isEmpty()) 0.0 else relevanceCache.getOrPut(key) {
                signals.scoreFor(seeds, key)
            }
            val localPosition = (total - index).toDouble()
            val blended = localPosition + relevance * total * 0.35 * strength
            track to blended
        }
        return scored
            .sortedWith(compareByDescending<Pair<Track, Double>> { it.second }.thenBy { it.first.title.lowercase() })
            .map { it.first }
    }

    /** True when a fetched catalogue item is an artist the cohort listens to more than average. */
    fun cohortArtistBoost(artist: String, signals: CohortSignals): Double {
        if (signals.isEmpty) return 0.0
        val key = TrackIdentity.normalize(artist)
        if (key.isEmpty()) return 0.0
        return signals.artistAffinity[key] ?: 0.0
    }

    /** Nudges searchable discovery results towards artists the cohort actually plays. */
    fun boostExternalResults(
        results: List<DownloadSearchResult>,
        signals: CohortSignals,
        strength: Double = 1.0
    ): List<DownloadSearchResult> {
        if (results.size < 2 || signals.isEmpty || strength <= 0.0) return results
        val total = results.size
        return results.mapIndexed { index, item ->
            val boost = cohortArtistBoost(item.artist, signals)
            val blended = (total - index).toDouble() + boost * total * 0.25 * strength
            item to blended
        }
            .sortedWith(compareByDescending<Pair<DownloadSearchResult, Double>> { it.second }.thenBy { it.first.title.lowercase() })
            .map { it.first }
    }

}