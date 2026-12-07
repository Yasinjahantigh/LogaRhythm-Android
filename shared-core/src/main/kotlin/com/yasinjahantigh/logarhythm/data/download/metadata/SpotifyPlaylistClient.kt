package com.yasinjahantigh.logarhythm.data.download.metadata

import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifyImportedTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val album: String = ""
)

data class SpotifyImportedPlaylist(
    val type: String,
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val totalCount: Int,
    val source: String,
    val tracks: List<SpotifyImportedTrack>
)

enum class SpotifyImportErrorKind {
    INVALID_LINK,
    NOT_FOUND_OR_PRIVATE,
    NETWORK
}

sealed class SpotifyImportResult {
    data class Success(val playlist: SpotifyImportedPlaylist) : SpotifyImportResult()
    data class Failure(val kind: SpotifyImportErrorKind, val detail: String? = null) : SpotifyImportResult()
}

/**
 * Reads public Spotify playlist / album tracklists via the LogaRhythm Cloudflare Worker
 * (so it works without VPN) with a direct Spotify embed fallback if the Worker route isn't deployed yet.
 */
@Singleton
class SpotifyPlaylistClient @Inject constructor(
    baseClient: OkHttpClient,
    private val syncServerConfigProvider: SyncServerConfigProvider,
    private val syncApiClient: SyncApiClient
) {
    private val client = baseClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun fetchPlaylist(rawInput: String): SpotifyImportResult = withContext(Dispatchers.IO) {
        val cleaned = extractSpotifyUrlOrUri(rawInput)
            ?: return@withContext SpotifyImportResult.Failure(SpotifyImportErrorKind.INVALID_LINK)

        val parsed = parseTypeAndId(cleaned)
        val customBaseUrl = runCatching { syncServerConfigProvider.getCustomBaseUrl() }.getOrNull()
        val workerBase = syncApiClient.resolveBaseUrl(customBaseUrl)

        // 1. Primary path: Cloudflare Worker proxy (works without VPN & caches metadata in KV)
        val workerAttempt = fetchViaWorker(workerBase, cleaned, parsed)
        if (workerAttempt is SpotifyImportResult.Success) {
            return@withContext workerAttempt
        }

        // 2. Fallback path: Direct Spotify embed page (works if Worker isn't updated yet and user has VPN)
        if (parsed != null) {
            val directAttempt = fetchViaDirectEmbed(parsed.first, parsed.second)
            if (directAttempt != null) {
                return@withContext SpotifyImportResult.Success(directAttempt)
            }
        }

        workerAttempt
    }

    private fun fetchViaWorker(
        workerBase: String,
        cleanedUrl: String,
        parsed: Pair<String, String>?
    ): SpotifyImportResult {
        val query = if (parsed != null) {
            "type=${URLEncoder.encode(parsed.first, "UTF-8")}&id=${URLEncoder.encode(parsed.second, "UTF-8")}"
        } else {
            "url=${URLEncoder.encode(cleanedUrl, "UTF-8")}"
        }
        val req = Request.Builder()
            .url("$workerBase/spotify/playlist?$query")
            .header("Accept", "application/json")
            .get()
            .build()

        return try {
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val kind = when (resp.code) {
                        400 -> SpotifyImportErrorKind.INVALID_LINK
                        404 -> SpotifyImportErrorKind.NOT_FOUND_OR_PRIVATE
                        else -> SpotifyImportErrorKind.NETWORK
                    }
                    return@use SpotifyImportResult.Failure(kind, "HTTP ${resp.code}")
                }
                val json = JSONObject(bodyStr)
                if (!json.optBoolean("ok", false)) {
                    return@use SpotifyImportResult.Failure(SpotifyImportErrorKind.NOT_FOUND_OR_PRIVATE)
                }
                val typeValue = json.optString("type", parsed?.first ?: "playlist")
                val isAlbum = typeValue.equals("album", ignoreCase = true)
                val playlistArt = json.optString("artworkUrl").takeIf { it.startsWith("https://") }
                val tracksArray = json.optJSONArray("tracks")
                val tracks = buildList {
                    if (tracksArray != null) {
                        for (i in 0 until tracksArray.length()) {
                            val obj = tracksArray.optJSONObject(i) ?: continue
                            val title = obj.optString("title").trim()
                            if (title.isBlank()) continue
                            val rowArt = obj.optString("artworkUrl")
                                .takeIf { it.startsWith("https://") && (isAlbum || it != playlistArt) }
                            add(
                                SpotifyImportedTrack(
                                    id = obj.optString("id").ifBlank { "sp_$i" },
                                    title = title,
                                    artist = obj.optString("artist").trim(),
                                    durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                                    artworkUrl = rowArt,
                                    album = obj.optString("album").trim()
                                )
                            )
                        }
                    }
                }
                if (tracks.isEmpty()) {
                    return@use SpotifyImportResult.Failure(SpotifyImportErrorKind.NOT_FOUND_OR_PRIVATE)
                }
                SpotifyImportResult.Success(
                    SpotifyImportedPlaylist(
                        type = typeValue,
                        id = json.optString("id", parsed?.second.orEmpty()),
                        title = json.optString("title").ifBlank { "Spotify Playlist" },
                        subtitle = json.optString("subtitle").trim(),
                        artworkUrl = playlistArt,
                        totalCount = json.optInt("totalCount", tracks.size).coerceAtLeast(tracks.size),
                        source = json.optString("source", "worker"),
                        tracks = tracks
                    )
                )
            }
        } catch (e: Exception) {
            SpotifyImportResult.Failure(SpotifyImportErrorKind.NETWORK, e.message)
        }
    }

    private fun fetchViaDirectEmbed(type: String, id: String): SpotifyImportedPlaylist? {
        val req = Request.Builder()
            .url("https://open.spotify.com/embed/$type/$id")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val html = resp.body?.string().orEmpty()
                parseEmbedHtml(type, id, html)
            }
        }.getOrNull()
    }

    companion object {
        private val URL_EXTRACT_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
        private val SPOTIFY_URI_REGEX = Regex("""spotify:(playlist|album):([A-Za-z0-9]{22})""", RegexOption.IGNORE_CASE)
        private val SPOTIFY_URL_REGEX = Regex(
            """https?://open\.spotify\.com/(?:intl-[a-z-]+/)?(?:embed/)?(playlist|album)/([A-Za-z0-9]{22})""",
            RegexOption.IGNORE_CASE
        )
        private val SPOTIFY_SHORT_REGEX = Regex(
            """https://spotify\.link/[A-Za-z0-9_-]{4,32}""",
            RegexOption.IGNORE_CASE
        )
        private val NEXT_DATA_REGEX = Regex(
            """<script\s+id="__NEXT_DATA__"[^>]*>([\s\S]*?)</script>""",
            RegexOption.IGNORE_CASE
        )

        fun isSpotifyPlaylistOrAlbumLink(input: String): Boolean {
            val trimmed = input.trim()
            return SPOTIFY_URL_REGEX.containsMatchIn(trimmed) ||
                SPOTIFY_URI_REGEX.containsMatchIn(trimmed)
        }

        fun extractSpotifyUrlOrUri(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return null
            SPOTIFY_URI_REGEX.find(trimmed)?.let { return it.value }
            SPOTIFY_URL_REGEX.find(trimmed)?.let { return it.value }
            SPOTIFY_SHORT_REGEX.find(trimmed)?.let { return it.value }
            val url = URL_EXTRACT_REGEX.find(trimmed)?.value?.trimEnd('.', ',', ')', ']', ';') ?: return null
            return if (url.contains("open.spotify.com", ignoreCase = true) &&
                (url.contains("/playlist/", ignoreCase = true) || url.contains("/album/", ignoreCase = true))
            ) url else null
        }

        fun parseTypeAndId(input: String): Pair<String, String>? {
            SPOTIFY_URI_REGEX.find(input)?.let { m ->
                return m.groupValues[1].lowercase() to m.groupValues[2]
            }
            SPOTIFY_URL_REGEX.find(input)?.let { m ->
                return m.groupValues[1].lowercase() to m.groupValues[2]
            }
            return null
        }

        fun parseEmbedHtml(type: String, id: String, html: String): SpotifyImportedPlaylist? {
            val jsonRaw = NEXT_DATA_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return null
            val root = JSONObject(jsonRaw)
            val entity = root.optJSONObject("props")
                ?.optJSONObject("pageProps")
                ?.optJSONObject("state")
                ?.optJSONObject("data")
                ?.optJSONObject("entity")
                ?: return null
            val trackList = entity.optJSONArray("trackList") ?: return null
            if (trackList.length() == 0) return null

            val coverSources = entity.optJSONObject("coverArt")?.optJSONArray("sources")
                ?: entity.optJSONObject("visualIdentity")?.optJSONArray("image")
            var bestArt: String? = null
            var bestW = -1
            if (coverSources != null) {
                for (i in 0 until coverSources.length()) {
                    val s = coverSources.optJSONObject(i) ?: continue
                    val u = s.optString("url")
                    val w = s.optInt("width", 0)
                    if (u.startsWith("https://") && w >= bestW) {
                        bestW = w
                        bestArt = u
                    }
                }
            }

            val isAlbum = type.equals("album", ignoreCase = true)
            val title = entity.optString("name").ifBlank { entity.optString("title") }.ifBlank { "Spotify Playlist" }
            val subtitle = entity.optString("subtitle").trim()
            val tracks = buildList {
                for (i in 0 until trackList.length()) {
                    val row = trackList.optJSONObject(i) ?: continue
                    val tTitle = row.optString("title").ifBlank { row.optString("name") }.trim()
                    if (tTitle.isBlank()) continue
                    val tArtist = row.optString("subtitle").replace('\u00A0', ' ').trim()
                    val durationMs = row.optLong("duration", 0L).coerceAtLeast(0L)
                    val uri = row.optString("uri").ifBlank { row.optString("uid") }
                    val tid = uri.substringAfterLast(':').ifBlank { "sp_$i" }
                    val albumName = if (isAlbum) {
                        title
                    } else {
                        row.optString("album").ifBlank {
                            row.optJSONObject("albumOfTrack")?.optString("name").orEmpty()
                        }.trim()
                    }
                    val rowArt = extractBestArtwork(
                        row.optJSONObject("coverArt")?.optJSONArray("sources")
                            ?: row.optJSONObject("albumOfTrack")?.optJSONObject("coverArt")?.optJSONArray("sources")
                            ?: row.optJSONObject("visualIdentity")?.optJSONArray("image")
                    ) ?: row.optString("artworkUrl").takeIf { it.startsWith("https://") }
                        ?: row.optString("imageUrl").takeIf { it.startsWith("https://") }
                    val trackArtwork = rowArt ?: if (isAlbum) bestArt else null
                    add(
                        SpotifyImportedTrack(
                            id = tid,
                            title = tTitle,
                            artist = tArtist,
                            durationMs = durationMs,
                            artworkUrl = trackArtwork,
                            album = albumName
                        )
                    )
                }
            }
            if (tracks.isEmpty()) return null
            return SpotifyImportedPlaylist(
                type = type,
                id = id,
                title = title,
                subtitle = subtitle,
                artworkUrl = bestArt,
                totalCount = trackList.length(),
                source = "embed",
                tracks = tracks
            )
        }

        private fun extractBestArtwork(sources: org.json.JSONArray?): String? {
            if (sources == null) return null
            var bestArt: String? = null
            var bestW = -1
            for (i in 0 until sources.length()) {
                val s = sources.optJSONObject(i) ?: continue
                val u = s.optString("url")
                val w = s.optInt("width", 0)
                if (u.startsWith("https://") && w >= bestW) {
                    bestW = w
                    bestArt = u
                }
            }
            return bestArt
        }
    }
}
