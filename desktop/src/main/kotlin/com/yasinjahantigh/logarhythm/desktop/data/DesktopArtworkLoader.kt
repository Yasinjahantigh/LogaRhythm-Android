package com.yasinjahantigh.logarhythm.desktop.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopArtworkColorExtractor
import com.yasinjahantigh.logarhythm.domain.download.DownloadMetadataMerge
import com.yasinjahantigh.logarhythm.domain.download.DownloadSafetyVerifier
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlin.math.roundToInt

/**
 * Memory-bounded, downscaling artwork loader & online cover lookup cache.
 *
 * Every decoded bitmap is downscaled to the requested display bucket before caching,
 * keeping total decoded bitmap memory strictly within [maxCacheBytes] (~28 MB).
 */
class DesktopArtworkLoader(
    private val httpClient: OkHttpClient,
    private val maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES
) {
    enum class SizeBucket(val maxDimPx: Int) {
        THUMB(128),
        CARD(256),
        LARGE(640)
    }

    private data class CachedEntry(
        val bitmap: ImageBitmap,
        val byteSize: Long
    )

    private val cacheLock = Any()
    private val bitmapCache = LinkedHashMap<String, CachedEntry>(64, 0.75f, true)
    private var currentCacheBytes: Long = 0L

    private val onlineCoverLock = Any()
    private val onlineCoverCache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_ONLINE_COVER_ENTRIES
    }

    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

    suspend fun loadBitmap(
        uriOrPath: String?,
        maxDimPx: Int = SizeBucket.CARD.maxDimPx
    ): ImageBitmap? {
        val cleanKey = uriOrPath?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val bucketPx = normalizeBucket(maxDimPx)
        val cacheKey = "$bucketPx|$cleanKey"

        synchronized(cacheLock) {
            bitmapCache[cacheKey]?.let { return it.bitmap }
        }

        val created = CompletableDeferred<ImageBitmap?>()
        val existing = inFlight.putIfAbsent(cacheKey, created)
        if (existing != null) {
            return existing.await()
        }

        return try {
            val loaded = withContext(Dispatchers.IO) {
                decodeAndDownscale(cleanKey, bucketPx)
            }
            if (loaded != null) {
                putInCache(cacheKey, loaded)
            }
            created.complete(loaded)
            loaded
        } catch (t: Throwable) {
            created.complete(null)
            null
        } finally {
            inFlight.remove(cacheKey, created)
        }
    }

    fun invalidate(uriOrPath: String?) {
        val clean = uriOrPath?.trim()?.takeIf { it.isNotBlank() } ?: return
        synchronized(cacheLock) {
            val iter = bitmapCache.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                if (entry.key.endsWith("|$clean")) {
                    currentCacheBytes = (currentCacheBytes - entry.value.byteSize).coerceAtLeast(0L)
                    iter.remove()
                }
            }
        }
    }

    fun clear() {
        synchronized(cacheLock) {
            bitmapCache.clear()
            currentCacheBytes = 0L
        }
        synchronized(onlineCoverLock) {
            onlineCoverCache.clear()
        }
    }

    internal fun cachedByteSize(): Long = synchronized(cacheLock) { currentCacheBytes }

    internal fun cachedEntryCount(): Int = synchronized(cacheLock) { bitmapCache.size }

    suspend fun fetchOnlineArtworkUrl(artist: String, title: String, album: String = ""): String? {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val cleanAlbum = album.trim()
        if (cleanTitle.isBlank()) return null
        val cacheKey = "${cleanArtist.lowercase()}|${cleanTitle.lowercase()}|${cleanAlbum.lowercase()}"
        synchronized(onlineCoverLock) {
            onlineCoverCache[cacheKey]?.let { cached ->
                return cached.takeIf { it.isNotEmpty() }
            }
        }

        val found = withContext(Dispatchers.IO) {
            runCatching {
                val query = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
                val encoded = URLEncoder.encode(query, "UTF-8")
                val req = Request.Builder()
                    .url("https://itunes.apple.com/search?term=$encoded&entity=song&limit=8")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body?.string().orEmpty()
                    val arr = JSONObject(body).optJSONArray("results") ?: return@runCatching null
                    var bestUrl: String? = null
                    var bestScore = 0.0
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val cTitle = obj.optString("trackName").trim()
                        val cArtist = obj.optString("artistName").trim()
                        val cAlbum = obj.optString("collectionName").trim()
                        val art = obj.optString("artworkUrl100")
                            .trim()
                            .takeIf { it.startsWith("https://") }
                            ?.replace("100x100", "600x600")
                            ?: continue
                        val titleSim = DownloadSafetyVerifier.titleSimilarity(
                            DownloadMetadataMerge.normalize(cleanTitle),
                            DownloadMetadataMerge.normalize(cTitle)
                        )
                        if (titleSim < 0.72) continue
                        val artistSim = if (cleanArtist.isBlank()) 0.7 else DownloadSafetyVerifier.artistSimilarity(
                            DownloadMetadataMerge.normalize(cleanArtist),
                            DownloadMetadataMerge.normalize(cArtist)
                        )
                        if (cleanArtist.isNotBlank() && artistSim < 0.60) continue
                        val albumBonus = if (cleanAlbum.isNotBlank() && DownloadMetadataMerge.similarity(cleanAlbum, cAlbum) >= 0.6) 0.15 else 0.0
                        val score = titleSim * 0.6 + artistSim * 0.4 + albumBonus
                        if (score > bestScore) {
                            bestScore = score
                            bestUrl = art
                        }
                    }
                    bestUrl
                }
            }.getOrNull()
        }

        synchronized(onlineCoverLock) {
            onlineCoverCache[cacheKey] = found.orEmpty()
        }
        return found
    }

    private fun putInCache(key: String, bitmap: ImageBitmap) {
        val bytes = bitmap.width.toLong().coerceAtLeast(1L) * bitmap.height.toLong().coerceAtLeast(1L) * 4L
        if (bytes > maxCacheBytes) return
        synchronized(cacheLock) {
            bitmapCache.remove(key)?.let { old ->
                currentCacheBytes = (currentCacheBytes - old.byteSize).coerceAtLeast(0L)
            }
            bitmapCache[key] = CachedEntry(bitmap, bytes)
            currentCacheBytes += bytes

            val iter = bitmapCache.entries.iterator()
            while (currentCacheBytes > maxCacheBytes && iter.hasNext()) {
                val eldest = iter.next()
                currentCacheBytes = (currentCacheBytes - eldest.value.byteSize).coerceAtLeast(0L)
                iter.remove()
            }
        }
    }

    private fun decodeAndDownscale(key: String, maxDimPx: Int): ImageBitmap? {
        val bytes: ByteArray? = when {
            key.startsWith("http://", ignoreCase = true) || key.startsWith("https://", ignoreCase = true) -> {
                runCatching {
                    val req = Request.Builder().url(key).get().build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            resp.body?.bytes()?.takeIf { it.size <= MAX_IMAGE_BYTES }
                        } else null
                    }
                }.getOrNull()
            }
            else -> {
                val file = DesktopArtworkColorExtractor.resolveLocalFile(key)
                if (file != null && file.isFile && file.length() in 1L..MAX_IMAGE_BYTES) {
                    runCatching { file.readBytes() }.getOrNull()
                } else null
            }
        }
        if (bytes == null || bytes.isEmpty()) return null
        return decodeBytesDownscaled(bytes, maxDimPx)
    }

    companion object {
        const val DEFAULT_MAX_CACHE_BYTES: Long = 28L * 1024L * 1024L
        private const val MAX_IMAGE_BYTES: Long = 16L * 1024L * 1024L
        private const val MAX_ONLINE_COVER_ENTRIES = 200

        fun normalizeBucket(maxDimPx: Int): Int = when {
            maxDimPx <= SizeBucket.THUMB.maxDimPx -> SizeBucket.THUMB.maxDimPx
            maxDimPx <= SizeBucket.CARD.maxDimPx -> SizeBucket.CARD.maxDimPx
            else -> SizeBucket.LARGE.maxDimPx
        }

        internal fun decodeBytesDownscaled(bytes: ByteArray, maxDimPx: Int): ImageBitmap? {
            val skiaDecoded = runCatching { downscaleViaSkia(bytes, maxDimPx) }.getOrNull()
            if (skiaDecoded != null) return skiaDecoded

            // Fallback via ImageIO -> PNG -> Skia downscale for legacy codecs (e.g., BMP/WBMP)
            return runCatching {
                val buffered = ImageIO.read(ByteArrayInputStream(bytes)) ?: return@runCatching null
                val out = ByteArrayOutputStream()
                ImageIO.write(buffered, "png", out)
                downscaleViaSkia(out.toByteArray(), maxDimPx)
            }.getOrNull()
        }

        private fun downscaleViaSkia(bytes: ByteArray, maxDimPx: Int): ImageBitmap? {
            val src = Image.makeFromEncoded(bytes) ?: return null
            return try {
                val srcW = src.width
                val srcH = src.height
                if (srcW <= 0 || srcH <= 0) return null
                val longest = maxOf(srcW, srcH)
                if (longest <= maxDimPx) {
                    return src.toComposeImageBitmap()
                }
                val scale = maxDimPx.toFloat() / longest.toFloat()
                val dstW = (srcW * scale).roundToInt().coerceAtLeast(1)
                val dstH = (srcH * scale).roundToInt().coerceAtLeast(1)
                val surface = Surface.makeRasterN32Premul(dstW, dstH)
                try {
                    surface.canvas.drawImageRect(
                        image = src,
                        src = Rect.makeWH(srcW.toFloat(), srcH.toFloat()),
                        dst = Rect.makeWH(dstW.toFloat(), dstH.toFloat()),
                        samplingMode = SamplingMode.LINEAR,
                        paint = null,
                        strict = true
                    )
                    surface.makeImageSnapshot().use { snapshot ->
                        snapshot.toComposeImageBitmap()
                    }
                } finally {
                    surface.close()
                }
            } finally {
                src.close()
            }
        }
    }
}
