package com.yasinjahantigh.logarhythm.domain.mix

import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitter
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.Track
import java.util.Locale

enum class ArtistMixKind {
    THIS_IS,
    RADIO
}

data class ArtistMix(
    val id: String,
    val kind: ArtistMixKind,
    val artistName: String,
    val subtitleArtists: List<String>,
    val tracks: List<Track>,
    val artworkUris: List<String>
)

/**
 * Generates Spotify-style "This Is [Artist]" and "[Artist] Radio" mixes purely from the
 * user's local library and listening history.
 */
object ArtistMixGenerator {

    private const val MIN_TRACKS_FOR_THIS_IS = 4
    private const val MAX_ARTISTS = 6
    private const val MAX_THIS_IS_TRACKS = 25
    private const val MAX_RADIO_TRACKS = 28

    fun generateHomeArtistMixes(
        tracks: List<Track>,
        playEvents: List<PlayEvent>,
        favoriteIds: Set<String>,
        maxArtists: Int = MAX_ARTISTS
    ): List<ArtistMix> {
        if (tracks.isEmpty()) return emptyList()
        val playScoreByTrack = computeTrackPlayScores(playEvents, favoriteIds)
        val byArtist = groupTracksByArtist(tracks)

        val rankedArtists = byArtist.entries
            .filter { (name, artistTracks) ->
                name.isNotBlank() &&
                    !isPlaceholderArtist(name) &&
                    artistTracks.size >= MIN_TRACKS_FOR_THIS_IS
            }
            .sortedByDescending { (_, artistTracks) ->
                val plays = artistTracks.sumOf { playScoreByTrack[it.id] ?: 0.0 }
                plays * 3.0 + artistTracks.size.toDouble()
            }
            .take(maxArtists)

        if (rankedArtists.isEmpty()) return emptyList()

        // Build all mixes and shuffle with a daily seed while avoiding placing the same artist back-to-back.
        val allMixes = ArrayList<ArtistMix>(rankedArtists.size * 2)
        for ((artistName, _) in rankedArtists) {
            buildThisIsMix(artistName, tracks, playScoreByTrack, byArtist)?.let { allMixes.add(it) }
            generateArtistRadio(artistName, tracks, playEvents, favoriteIds)
                ?.takeIf { it.tracks.size >= 4 }
                ?.let { allMixes.add(it) }
        }
        val daySeed = System.currentTimeMillis() / 86_400_000L
        val pool = allMixes.shuffled(kotlin.random.Random(daySeed)).toMutableList()
        val ordered = ArrayList<ArtistMix>(pool.size)
        while (pool.isNotEmpty()) {
            val prevArtist = ordered.lastOrNull()?.artistName?.lowercase(Locale.ROOT)
            val pickIdx = pool.indexOfFirst { it.artistName.lowercase(Locale.ROOT) != prevArtist }
                .takeIf { it >= 0 } ?: 0
            ordered.add(pool.removeAt(pickIdx))
        }
        return ordered
    }

    fun generateThisIsMixes(
        tracks: List<Track>,
        playEvents: List<PlayEvent>,
        favoriteIds: Set<String>,
        maxArtists: Int = MAX_ARTISTS
    ): List<ArtistMix> {
        if (tracks.isEmpty()) return emptyList()
        val playScoreByTrack = computeTrackPlayScores(playEvents, favoriteIds)
        val byArtist = groupTracksByArtist(tracks)
        return byArtist.entries
            .filter { (name, list) ->
                name.isNotBlank() && !isPlaceholderArtist(name) && list.size >= MIN_TRACKS_FOR_THIS_IS
            }
            .sortedByDescending { (_, list) ->
                list.sumOf { playScoreByTrack[it.id] ?: 0.0 } * 3.0 + list.size
            }
            .take(maxArtists)
            .mapNotNull { (artistName, _) -> buildThisIsMix(artistName, tracks, playScoreByTrack, byArtist) }
    }

    private fun buildThisIsMix(
        artistName: String,
        allTracks: List<Track>,
        playScoreByTrack: Map<String, Double>,
        byArtist: Map<String, List<Track>>
    ): ArtistMix? {
        val canonicalKey = normalizeKey(artistName)
        val artistTracks = byArtist.entries
            .firstOrNull { normalizeKey(it.key) == canonicalKey }
            ?.value
            ?: allTracks.filter { trackMatchesArtist(it, canonicalKey) }

        if (artistTracks.isEmpty()) return null

        val ranked = artistTracks
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<Track> { playScoreByTrack[it.id] ?: 0.0 }
                    .thenByDescending { !it.artworkUri.isNullOrBlank() }
                    .thenByDescending { it.dateAdded }
            )
            .take(MAX_THIS_IS_TRACKS)

        val artworks = ranked.mapNotNull { it.artworkUri?.takeIf(String::isNotBlank) }.distinct().take(4)
        return ArtistMix(
            id = "this_is:$canonicalKey",
            kind = ArtistMixKind.THIS_IS,
            artistName = artistName,
            subtitleArtists = emptyList(),
            tracks = ranked,
            artworkUris = artworks
        )
    }

    fun generateArtistRadio(
        artistName: String,
        tracks: List<Track>,
        playEvents: List<PlayEvent>,
        favoriteIds: Set<String>,
        maxTracks: Int = MAX_RADIO_TRACKS
    ): ArtistMix? {
        val targetKey = normalizeKey(artistName)
        if (targetKey.isBlank() || tracks.isEmpty()) return null

        val playScoreByTrack = computeTrackPlayScores(playEvents, favoriteIds)
        val anchorTracks = tracks
            .filter { trackMatchesArtist(it, targetKey) }
            .distinctBy { it.id }
            .sortedByDescending { playScoreByTrack[it.id] ?: 0.0 }

        if (anchorTracks.isEmpty()) return null

        val anchorIds = anchorTracks.map { it.id }.toHashSet()
        val anchorGenres = anchorTracks
            .map { it.genre.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotBlank() && it != "unknown" && it != "<unknown>" }
            .toHashSet()

        // Co-listening adjacency: tracks played close in time to the anchor artist
        val sortedEvents = playEvents.sortedBy { it.timestamp }
        val coArtistScores = HashMap<String, Double>()
        val trackById = tracks.associateBy { it.id }
        for (i in sortedEvents.indices) {
            val ev = sortedEvents[i]
            if (ev.trackId !in anchorIds) continue
            for (offset in listOf(-2, -1, 1, 2)) {
                val neighborIdx = i + offset
                if (neighborIdx !in sortedEvents.indices) continue
                val neighbor = trackById[sortedEvents[neighborIdx].trackId] ?: continue
                if (neighbor.id in anchorIds) continue
                for (nArtist in splitArtists(neighbor.artist)) {
                    val nk = normalizeKey(nArtist)
                    if (nk.isBlank() || nk == targetKey || isPlaceholderArtist(nArtist)) continue
                    val weight = if (kotlin.math.abs(offset) == 1) 2.0 else 1.0
                    coArtistScores[nk] = (coArtistScores[nk] ?: 0.0) + weight
                }
            }
        }

        val candidates = tracks
            .filter { it.id !in anchorIds }
            .mapNotNull { candidate ->
                val primaryArtist = splitArtists(candidate.artist).firstOrNull()?.let(::normalizeKey).orEmpty()
                if (primaryArtist.isBlank() || primaryArtist == targetKey) return@mapNotNull null
                val genre = candidate.genre.trim().lowercase(Locale.ROOT)
                val genreScore = if (genre.isNotBlank() && genre in anchorGenres) 4.0 else 0.0
                val coScore = coArtistScores[primaryArtist] ?: 0.0
                val affinityScore = (playScoreByTrack[candidate.id] ?: 0.0).coerceAtMost(6.0) * 0.6
                val total = genreScore + coScore * 1.5 + affinityScore
                if (total <= 0.25) return@mapNotNull null
                candidate to total
            }
            .sortedByDescending { it.second }

        val anchorBudget = (maxTracks * 0.40).toInt().coerceAtLeast(3).coerceAtMost(anchorTracks.size)
        val selectedAnchor = anchorTracks.take(anchorBudget)
        val companionBudget = (maxTracks - selectedAnchor.size).coerceAtLeast(0)

        // Limit tracks per companion artist so the radio stays varied like Spotify
        val perArtistCount = HashMap<String, Int>()
        val selectedCompanions = ArrayList<Track>(companionBudget)
        val companionArtistDisplay = LinkedHashMap<String, Int>()
        for ((track, _) in candidates) {
            if (selectedCompanions.size >= companionBudget) break
            val display = splitArtists(track.artist).firstOrNull().orEmpty().trim()
            val key = normalizeKey(display)
            if (key.isBlank() || isPlaceholderArtist(display)) continue
            val count = perArtistCount[key] ?: 0
            if (count >= 3) continue
            perArtistCount[key] = count + 1
            selectedCompanions.add(track)
            companionArtistDisplay[display] = (companionArtistDisplay[display] ?: 0) + 1
        }

        // Interleave anchor and companion tracks smoothly
        val mixed = ArrayList<Track>(selectedAnchor.size + selectedCompanions.size)
        var aIdx = 0
        var cIdx = 0
        while (aIdx < selectedAnchor.size || cIdx < selectedCompanions.size) {
            if (aIdx < selectedAnchor.size) mixed.add(selectedAnchor[aIdx++])
            if (cIdx < selectedCompanions.size) mixed.add(selectedCompanions[cIdx++])
            if (cIdx < selectedCompanions.size && (selectedCompanions.size - cIdx) > (selectedAnchor.size - aIdx)) {
                mixed.add(selectedCompanions[cIdx++])
            }
        }

        val subtitleArtists = companionArtistDisplay.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(3)

        val artworks = mixed.mapNotNull { it.artworkUri?.takeIf(String::isNotBlank) }.distinct().take(4)
        return ArtistMix(
            id = "radio:$targetKey",
            kind = ArtistMixKind.RADIO,
            artistName = artistName,
            subtitleArtists = subtitleArtists,
            tracks = mixed,
            artworkUris = artworks
        )
    }

    private fun computeTrackPlayScores(
        playEvents: List<PlayEvent>,
        favoriteIds: Set<String>
    ): Map<String, Double> {
        val scores = HashMap<String, Double>()
        for (ev in playEvents) {
            val delta = if (ev.skipped) -0.4 else 1.2
            scores[ev.trackId] = ((scores[ev.trackId] ?: 0.0) + delta).coerceAtLeast(0.0)
        }
        for (favId in favoriteIds) {
            scores[favId] = (scores[favId] ?: 0.0) + 3.0
        }
        return scores
    }

    private fun groupTracksByArtist(tracks: List<Track>): Map<String, List<Track>> {
        val displayByKey = LinkedHashMap<String, String>()
        val tracksByKey = LinkedHashMap<String, MutableList<Track>>()
        for (track in tracks) {
            for (raw in splitArtists(track.artist)) {
                val trimmed = raw.trim()
                val key = normalizeKey(trimmed)
                if (key.isBlank() || isPlaceholderArtist(trimmed)) continue
                displayByKey.putIfAbsent(key, trimmed)
                val list = tracksByKey.getOrPut(key) { mutableListOf() }
                if (list.none { it.id == track.id }) list.add(track)
            }
        }
        return tracksByKey.mapKeys { (k, _) -> displayByKey[k] ?: k }
    }

    private fun trackMatchesArtist(track: Track, targetKey: String): Boolean =
        splitArtists(track.artist).any { normalizeKey(it) == targetKey }

    private fun splitArtists(raw: String): List<String> =
        ArtistSplitter.split(raw).ifEmpty { listOf(raw) }

    private fun normalizeKey(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ")

    private fun isPlaceholderArtist(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.ROOT)
        return lower.isBlank() ||
            lower == "<unknown>" ||
            lower == "unknown" ||
            lower == "unknown artist" ||
            lower == "various artists"
    }
}
