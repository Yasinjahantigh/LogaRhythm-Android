package com.yasinjahantigh.logarhythm.data.download.metadata

import com.yasinjahantigh.logarhythm.domain.download.DownloadMetadataMerge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class SoundCloudTrackMeta(
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val genre: String? = null,
    val durationMs: Long = 0L,
    val permalinkUrl: String? = null
)

/**
 * Fetches track metadata and high-resolution (500x500) cover art from SoundCloud:
 * - [resolveUrl] uses the public oEmbed endpoint (works without a client_id).
 * - [search] / [searchCandidates] resolves SoundCloud's public web `client_id` dynamically
 *   from its JS bundle and queries `api-v2.soundcloud.com/search/tracks`.
 * Gracefully returns null/empty when blocked or unreachable (e.g. without VPN).
 */
@Singleton
class SoundCloudMetadataClient @Inject constructor(
    baseClient: OkHttpClient
) {
    private val http: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val clientIdMutex = Mutex()
    @Volatile
    private var cachedClientId: String? = null
    @Volatile
    private var cachedClientIdAtMs: Long = 0L

    suspend fun resolveUrl(url: String): SoundCloudTrackMeta? = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (!clean.contains("soundcloud.com", ignoreCase = true)) return@withContext null
        val encoded = URLEncoder.encode(clean, Charsets.UTF_8.name())
        val body = fetchText("https://soundcloud.com/oembed?format=json&url=$encoded") ?: return@withContext null
        parseOEmbedJson(body, clean)
    }

    suspend fun search(
        title: String,
        artist: String = "",
        durationMs: Long = 0L
    ): SoundCloudTrackMeta? = withContext(Dispatchers.IO) {
        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (query.length < 2) return@withContext null
        val hits = searchCandidates(query, limit = 8)
        hits.filter { candidate ->
            if (durationMs > 0L && candidate.durationMs > 0L && abs(candidate.durationMs - durationMs) > 30_000L) {
                return@filter false
            }
            val titleSim = DownloadMetadataMerge.similarity(candidate.title, title)
            val artistSim = if (artist.isBlank()) 1.0 else DownloadMetadataMerge.similarity(candidate.artist, artist)
            titleSim >= 0.60 && artistSim >= 0.50
        }.maxByOrNull { candidate ->
            val titleSim = DownloadMetadataMerge.similarity(candidate.title, title)
            val artistSim = if (artist.isBlank()) 0.7 else DownloadMetadataMerge.similarity(candidate.artist, artist)
            titleSim * 0.65 + artistSim * 0.35
        }
    }

    suspend fun searchCandidates(query: String, limit: Int = 6): List<SoundCloudTrackMeta> =
        withContext(Dispatchers.IO) {
            val term = query.trim()
            if (term.length < 2) return@withContext emptyList()
            val clientId = getOrFetchClientId() ?: return@withContext emptyList()
            val encoded = URLEncoder.encode(term, Charsets.UTF_8.name())
            val url = "https://api-v2.soundcloud.com/search/tracks?q=$encoded&client_id=$clientId&limit=${limit.coerceIn(1, 20)}"
            val body = fetchText(url) ?: run {
                // Retry once after invalidating cached client_id in case SoundCloud rotated it.
                if (cachedClientId == clientId) cachedClientId = null
                return@withContext emptyList()
            }
            parseSearchJson(body, limit)
        }

    private suspend fun getOrFetchClientId(): String? {
        val now = System.currentTimeMillis()
        cachedClientId?.let { id ->
            if (now - cachedClientIdAtMs < CLIENT_ID_TTL_MS) return id
        }
        return clientIdMutex.withLock {
            val recheck = System.currentTimeMillis()
            cachedClientId?.let { id ->
                if (recheck - cachedClientIdAtMs < CLIENT_ID_TTL_MS) return@withLock id
            }
            val html = fetchText("https://soundcloud.com/") ?: return@withLock null
            val scriptUrls = JS_BUNDLE_REGEX.findAll(html).map { it.value }.toList().asReversed()
            for (scriptUrl in scriptUrls.take(6)) {
                val js = fetchText(scriptUrl) ?: continue
                val id = CLIENT_ID_REGEX.find(js)?.groupValues?.getOrNull(1)?.trim()
                if (!id.isNullOrBlank() && id.length >= 16) {
                    cachedClientId = id
                    cachedClientIdAtMs = System.currentTimeMillis()
                    return@withLock id
                }
            }
            null
        }
    }

    private fun fetchText(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json,text/html,*/*;q=0.8")
            .build()
        return try {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()?.takeIf { it.isNotBlank() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val CLIENT_ID_TTL_MS = 6 * 60 * 60 * 1000L
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val JS_BUNDLE_REGEX = Regex("""https://a-v2\.sndcdn\.com/assets/[^\s"'<>]+\.js""")
        private val CLIENT_ID_REGEX = Regex("""client_id\s*[:=]\s*["']([a-zA-Z0-9]{16,40})["']""")

        internal fun upgradeArtworkUrl(raw: String?): String? {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank() || !clean.startsWith("http", ignoreCase = true)) return null
            val https = if (clean.startsWith("http://", ignoreCase = true)) {
                "https://" + clean.substring(7)
            } else clean
            return https
                .replace("-large.", "-t500x500.")
                .replace("-t300x300.", "-t500x500.")
                .replace("-badge.", "-t500x500.")
                .replace("-tiny.", "-t500x500.")
        }

        internal fun parseOEmbedJson(json: String, originalUrl: String? = null): SoundCloudTrackMeta? {
            val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null
            val rawTitle = obj.optString("title").trim()
            val author = obj.optString("author_name").trim()
            if (rawTitle.isBlank()) return null
            val cleanTitle = if (author.isNotBlank()) {
                rawTitle.removeSuffix(" by $author").trim().ifBlank { rawTitle }
            } else rawTitle
            val artwork = upgradeArtworkUrl(obj.optString("thumbnail_url"))
            return SoundCloudTrackMeta(
                title = cleanTitle,
                artist = author,
                artworkUrl = artwork,
                permalinkUrl = originalUrl
            )
        }

        internal fun parseSearchJson(json: String, limit: Int = 10): List<SoundCloudTrackMeta> {
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
            val collection = root.optJSONArray("collection") ?: return emptyList()
            val out = mutableListOf<SoundCloudTrackMeta>()
            for (i in 0 until collection.length()) {
                if (out.size >= limit) break
                val item = collection.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                if (title.isBlank()) continue
                val userObj = item.optJSONObject("user")
                val artist = userObj?.optString("username")?.trim().orEmpty()
                val art = upgradeArtworkUrl(
                    item.optString("artwork_url").ifBlank { userObj?.optString("avatar_url").orEmpty() }
                )
                val genre = item.optString("genre").trim().takeIf { it.isNotBlank() }
                val duration = item.optLong("duration", 0L).coerceAtLeast(0L)
                val permalink = item.optString("permalink_url").trim().takeIf { it.isNotBlank() }
                out += SoundCloudTrackMeta(
                    title = title,
                    artist = artist,
                    artworkUrl = art,
                    genre = genre,
                    durationMs = duration,
                    permalinkUrl = permalink
                )
            }
            return out
        }
    }
}
