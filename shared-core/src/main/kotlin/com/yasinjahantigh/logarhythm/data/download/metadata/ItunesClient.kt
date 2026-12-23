package com.yasinjahantigh.logarhythm.data.download.metadata

import com.yasinjahantigh.logarhythm.domain.download.DownloadMetadataMerge
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.abs
import javax.inject.Inject
import javax.inject.Singleton

/** iTunes Search API: no key, good album data and high-resolution covers. */
@Singleton
class ItunesClient @Inject constructor(
    private val client: OkHttpClient
) {

    data class Result(
        val title: String,
        val artist: String,
        val album: String?,
        val genre: String?,
        val artworkUrl: String?,
        val year: String?,
        val trackNumber: Int?,
        val discNumber: Int?,
        val composer: String?
    )

    data class ArtworkCandidate(val url: String, val title: String, val artist: String, val album: String?)

    suspend fun searchDownload(term: String, limit: Int = 20): List<DownloadSearchResult> =
        withContext(Dispatchers.IO) {
            val query = term.trim()
            if (query.isBlank()) return@withContext emptyList()
            val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(query, "UTF-8")}&media=music&entity=song&limit=${limit.coerceIn(1, 50)}"
            val results = HttpJson.get(client, url)?.optJSONArray("results") ?: return@withContext emptyList()
            (0 until results.length()).mapNotNull { index ->
                val item = results.optJSONObject(index) ?: return@mapNotNull null
                val wrapper = item.optString("wrapperType")
                if (wrapper.isNotBlank() && !wrapper.equals("track", ignoreCase = true)) return@mapNotNull null
                val kind = item.optString("kind")
                if (kind.isNotBlank() && !kind.equals("song", ignoreCase = true)) return@mapNotNull null
                val genre = item.optString("primaryGenreName").lowercase()
                if (genre.contains("audiobook") || genre.contains("spoken word") || genre.contains("podcast")) {
                    return@mapNotNull null
                }
                val id = item.optLong("trackId", 0L).takeIf { it > 0L }?.toString() ?: return@mapNotNull null
                val title = item.optString("trackName").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (NON_SONG_TITLE_REGEX.containsMatchIn(title)) return@mapNotNull null
                val artist = item.optString("artistName").trim()
                val art = highResArtwork(item.optString("artworkUrl100"))
                val album = item.optString("collectionName").trim()
                val releaseDate = item.optString("releaseDate").trim().take(10)
                val trackUrl = item.optString("trackViewUrl").trim()
                    .ifBlank { "https://music.apple.com/song/$id" }
                DownloadSearchResult(
                    id = id,
                    title = title,
                    artist = artist,
                    source = DownloadSource.ITUNES,
                    url = trackUrl,
                    durationMs = item.optLong("trackTimeMillis", 0L).coerceAtLeast(0L),
                    thumbnailUrl = art,
                    kind = DownloadResultKind.TRACK,
                    album = album,
                    albumArtist = artist,
                    trackNumber = item.optInt("trackNumber", 0).coerceAtLeast(0),
                    collectionId = item.optLong("collectionId", 0L).takeIf { it > 0L }?.toString(),
                    artistId = item.optLong("artistId", 0L).takeIf { it > 0L }?.toString(),
                    releaseDate = releaseDate
                )
            }
        }

    suspend fun searchAlbums(term: String, limit: Int = 15): List<DownloadSearchResult> =
        withContext(Dispatchers.IO) {
            val query = term.trim()
            if (query.isBlank()) return@withContext emptyList()
            val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(query, "UTF-8")}&media=music&entity=album&limit=${limit.coerceIn(1, 30)}"
            val results = HttpJson.get(client, url)?.optJSONArray("results") ?: return@withContext emptyList()
            (0 until results.length()).mapNotNull { index ->
                val item = results.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optLong("collectionId", 0L).takeIf { it > 0L }?.toString() ?: return@mapNotNull null
                val title = item.optString("collectionName").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = item.optString("artistName").trim()
                val art = highResArtwork(item.optString("artworkUrl100"))
                val releaseDate = item.optString("releaseDate").trim().take(10)
                val albumUrl = item.optString("collectionViewUrl").trim()
                    .ifBlank { "https://music.apple.com/album/$id" }
                DownloadSearchResult(
                    id = id,
                    title = title,
                    artist = artist,
                    source = DownloadSource.ITUNES,
                    url = albumUrl,
                    durationMs = 0L,
                    thumbnailUrl = art,
                    kind = DownloadResultKind.ALBUM,
                    album = title,
                    albumArtist = artist,
                    trackCount = item.optInt("trackCount", 0).coerceAtLeast(0),
                    collectionId = id,
                    artistId = item.optLong("artistId", 0L).takeIf { it > 0L }?.toString(),
                    releaseDate = releaseDate
                )
            }
        }

    suspend fun lookupAlbumTracks(collectionId: String): Pair<DownloadSearchResult?, List<DownloadSearchResult>> =
        withContext(Dispatchers.IO) {
            val clean = collectionId.trim()
            if (clean.isBlank()) return@withContext null to emptyList()
            val url = "https://itunes.apple.com/lookup?id=$clean&entity=song&limit=200"
            val results = HttpJson.get(client, url)?.optJSONArray("results") ?: return@withContext null to emptyList()
            var header: DownloadSearchResult? = null
            val tracks = mutableListOf<DownloadSearchResult>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                when (item.optString("wrapperType")) {
                    "collection" -> {
                        val title = item.optString("collectionName").trim()
                        if (title.isNotBlank()) {
                            val artist = item.optString("artistName").trim()
                            header = DownloadSearchResult(
                                id = clean,
                                title = title,
                                artist = artist,
                                source = DownloadSource.ITUNES,
                                url = item.optString("collectionViewUrl").ifBlank { "https://music.apple.com/album/$clean" },
                                durationMs = 0L,
                                thumbnailUrl = highResArtwork(item.optString("artworkUrl100")),
                                kind = DownloadResultKind.ALBUM,
                                album = title,
                                albumArtist = artist,
                                trackCount = item.optInt("trackCount", 0).coerceAtLeast(0),
                                collectionId = clean,
                                releaseDate = item.optString("releaseDate").trim().take(10)
                            )
                        }
                    }
                    "track" -> {
                        if (item.optString("kind") != "song") continue
                        val tid = item.optLong("trackId", 0L).takeIf { it > 0L }?.toString() ?: continue
                        val title = item.optString("trackName").trim().takeIf { it.isNotBlank() } ?: continue
                        val artist = item.optString("artistName").trim()
                        tracks += DownloadSearchResult(
                            id = tid,
                            title = title,
                            artist = artist,
                            source = DownloadSource.ITUNES,
                            url = item.optString("trackViewUrl").ifBlank { "https://music.apple.com/song/$tid" },
                            durationMs = item.optLong("trackTimeMillis", 0L).coerceAtLeast(0L),
                            thumbnailUrl = highResArtwork(item.optString("artworkUrl100")) ?: header?.thumbnailUrl,
                            kind = DownloadResultKind.TRACK,
                            album = item.optString("collectionName").trim(),
                            albumArtist = header?.artist?.ifBlank { artist } ?: artist,
                            trackNumber = item.optInt("trackNumber", tracks.size + 1),
                            collectionId = clean,
                            releaseDate = item.optString("releaseDate").trim().take(10)
                        )
                    }
                }
            }
            header to tracks
        }

    suspend fun fetchTopChart(limit: Int = 25): List<DownloadSearchResult> =
        withContext(Dispatchers.IO) {
            val url = "https://itunes.apple.com/us/rss/topsongs/limit=${limit.coerceIn(1, 50)}/json"
            val entries = HttpJson.get(client, url)
                ?.optJSONObject("feed")
                ?.optJSONArray("entry")
                ?: return@withContext emptyList()
            (0 until entries.length()).mapNotNull { index ->
                val item = entries.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optJSONObject("im:name")?.optString("label")?.trim()
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = item.optJSONObject("im:artist")?.optString("label")?.trim().orEmpty()
                val idObj = item.optJSONObject("id")
                val id = idObj?.optJSONObject("attributes")?.optString("im:id")?.trim()
                    ?.takeIf { it.isNotBlank() } ?: "itunes_rss_$index"
                val link = idObj?.optString("label")?.trim()
                    ?.ifBlank { "https://music.apple.com/song/$id" }
                    ?: "https://music.apple.com/song/$id"
                val images = item.optJSONArray("im:image")
                val rawArt = if (images != null && images.length() > 0) {
                    images.optJSONObject(images.length() - 1)?.optString("label").orEmpty()
                } else ""
                val art = highResArtwork(rawArt) ?: rawArt.takeIf { it.startsWith("http") }
                val album = item.optJSONObject("im:collection")
                    ?.optJSONObject("im:name")?.optString("label")?.trim().orEmpty()
                val releaseDate = item.optJSONObject("im:releaseDate")?.optString("label")
                    ?.trim()?.take(10).orEmpty()
                DownloadSearchResult(
                    id = id,
                    title = title,
                    artist = artist,
                    source = DownloadSource.ITUNES,
                    url = link,
                    durationMs = 0L,
                    thumbnailUrl = art,
                    kind = DownloadResultKind.TRACK,
                    album = album,
                    albumArtist = artist,
                    releaseDate = releaseDate
                )
            }
        }

    suspend fun searchCandidates(title: String, artist: String): List<ArtworkCandidate> =
        withContext(Dispatchers.IO) {
            val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
            if (query.isBlank()) return@withContext emptyList()
            val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(query, "UTF-8")}&entity=song&limit=12"
            val results = HttpJson.get(client, url)?.optJSONArray("results") ?: return@withContext emptyList()
            (0 until results.length()).mapNotNull { index ->
                val item = results.optJSONObject(index) ?: return@mapNotNull null
                val art = highResArtwork(item.optString("artworkUrl100")) ?: return@mapNotNull null
                ArtworkCandidate(art, item.optString("trackName"), item.optString("artistName"), item.optString("collectionName").takeIf { it.isNotBlank() })
            }.distinctBy { it.url }
        }

    data class AlbumTrack(val title: String, val artist: String)
    data class AlbumResolution(val name: String, val artist: String, val tracks: List<AlbumTrack>)

    /** Resolves the album a track belongs to, then every song iTunes lists on it. */
    suspend fun albumForTrack(title: String, artist: String): AlbumResolution? = withContext(Dispatchers.IO) {
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return@withContext null
        val searchUrl = "https://itunes.apple.com/search?term=${URLEncoder.encode(query, "UTF-8")}&entity=song&limit=10"
        val matches = HttpJson.get(client, searchUrl)?.optJSONArray("results") ?: return@withContext null
        var best: JSONObject? = null
        var bestScore = 0.0
        for (i in 0 until matches.length()) {
            val candidate = matches.optJSONObject(i) ?: continue
            if (candidate.optLong("collectionId", 0L) <= 0L) continue
            if (candidate.optString("collectionName").isBlank()) continue
            val score = DownloadMetadataMerge.similarity(candidate.optString("trackName"), title) * 0.7 +
                DownloadMetadataMerge.similarity(candidate.optString("artistName"), artist) * 0.3
            if (score > bestScore) { best = candidate; bestScore = score }
        }
        val song = best ?: return@withContext null
        val collectionId = song.optLong("collectionId")
        val lookupUrl = "https://itunes.apple.com/lookup?id=$collectionId&entity=song&limit=200"
        val results = HttpJson.get(client, lookupUrl)?.optJSONArray("results") ?: return@withContext null
        val tracks = (0 until results.length()).mapNotNull { i ->
            val item = results.optJSONObject(i) ?: return@mapNotNull null
            if (item.optString("wrapperType") != "track" || item.optString("kind") != "song") return@mapNotNull null
            val trackTitle = item.optString("trackName")
            if (trackTitle.isBlank()) null else AlbumTrack(trackTitle, item.optString("artistName"))
        }
        if (tracks.isEmpty()) return@withContext null
        AlbumResolution(
            name = song.optString("collectionName"),
            artist = song.optString("artistName"),
            tracks = tracks
        )
    }

    suspend fun search(title: String, artist: String, durationMs: Long): Result? =
        withContext(Dispatchers.IO) {
            val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
            if (query.isBlank()) return@withContext null

            val url = "https://itunes.apple.com/search" +
                "?term=${URLEncoder.encode(query, "UTF-8")}&entity=song&limit=10"
            val results = HttpJson.get(client, url)?.optJSONArray("results")
                ?: return@withContext null
            val best = bestMatch(results, title, artist, durationMs) ?: return@withContext null
            Result(
                title = best.optString("trackName").ifBlank { title },
                artist = best.optString("artistName").ifBlank { artist },
                album = best.optString("collectionName").takeIf { it.isNotBlank() },
                genre = best.optString("primaryGenreName").takeIf { it.isNotBlank() },
                artworkUrl = highResArtwork(best.optString("artworkUrl100")),
                year = best.optString("releaseDate").take(4).takeIf { it.length == 4 && it.all(Char::isDigit) },
                trackNumber = best.optInt("trackNumber", 0).takeIf { it > 0 },
                discNumber = best.optInt("discNumber", 0).takeIf { it > 0 },
                composer = best.optString("composerName").takeIf { it.isNotBlank() }
            )
        }

    private fun bestMatch(
        results: JSONArray,
        title: String,
        artist: String,
        durationMs: Long
    ): JSONObject? {
        var best: JSONObject? = null
        var bestScore = 0.0
        for (index in 0 until results.length()) {
            val candidate = results.optJSONObject(index) ?: continue
            val titleScore = DownloadMetadataMerge.similarity(candidate.optString("trackName"), title)
            if (titleScore < MIN_TITLE_SIMILARITY) continue

            val candidateDuration = candidate.optLong("trackTimeMillis", 0L)
            val durationFits = durationMs <= 0L || candidateDuration <= 0L ||
                abs(candidateDuration - durationMs) <= DURATION_TOLERANCE_MS
            if (!durationFits) continue

            val score = titleScore * 0.7 +
                DownloadMetadataMerge.similarity(candidate.optString("artistName"), artist) * 0.3
            if (score > bestScore) {
                best = candidate
                bestScore = score
            }
        }
        return best
    }

    private fun highResArtwork(url: String): String? {
        if (!url.startsWith("http")) return null
        return url.replace(Regex("""/\d+x\d+bb\.(jpg|png)$"""), "/600x600bb.$1")
    }

    private companion object {
        const val MIN_TITLE_SIMILARITY = 0.55
        const val DURATION_TOLERANCE_MS = 15_000L
        val NON_SONG_TITLE_REGEX = Regex(
            """^(?:kapitel|chapter|episode|part|teil)\s+\d+(?:[.,]\d+)?\b""",
            RegexOption.IGNORE_CASE
        )
    }
}
