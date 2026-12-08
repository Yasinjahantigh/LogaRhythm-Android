package com.yasinjahantigh.logarhythm.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.yasinjahantigh.logarhythm.core.artwork.ArtworkVersionStore
import com.yasinjahantigh.logarhythm.playback.AudioBitmapLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

internal object WidgetArtworkCache {

    /** Decoded copies, so a periodic refresh does not decode the same png over and over. */
    private val memory = LruCache<String, Bitmap>(12)

    suspend fun cover(context: Context, uri: String?, edge: Int = 320): Bitmap? = withContext(Dispatchers.IO) {
        uri ?: return@withContext null
        val version = ArtworkVersionStore.versionOf(uri)
        val key = "cover_${uri.hashCode().toUInt().toString(16)}_v${version}_$edge"
        memory.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }
        cached(context, "cover", uri, version, edge)?.let {
            memory.put(key, it)
            return@withContext it
        }
        val source = AudioBitmapLoader.loadAudioArtwork(context, Uri.parse(uri), edge) ?: return@withContext null
        val scaled = fit(source, edge)
        if (scaled !== source && !source.isRecycled) source.recycle()
        store(context, "cover", uri, version, scaled, edge)
        memory.put(key, scaled)
        scaled
    }

    /**
     * Soft focus backdrop: a heavy downsample followed by a bilinear upscale rebuilds smooth
     * gradients without the cost of a real blur. RGB_565 keeps the bitmap small enough for the
     * RemoteViews binder limit while staying visually clean under the dark scrim.
     */
    suspend fun blurred(context: Context, uri: String?, edge: Int = 540): Bitmap? = withContext(Dispatchers.IO) {
        uri ?: return@withContext null
        val version = ArtworkVersionStore.versionOf(uri)
        val key = "blurred_${uri.hashCode().toUInt().toString(16)}_v${version}_$edge"
        memory.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }
        cached(context, "blurred", uri, version, edge, Bitmap.Config.RGB_565)?.let {
            memory.put(key, it)
            return@withContext it
        }
        val source = AudioBitmapLoader.loadAudioArtwork(context, Uri.parse(uri), edge) ?: return@withContext null
        val base = fit(source, edge)
        if (base !== source && !source.isRecycled) source.recycle()
        val tiny = Bitmap.createScaledBitmap(
            base,
            (base.width / 3).coerceAtLeast(8),
            (base.height / 3).coerceAtLeast(8),
            true
        )
        if (tiny !== base && !base.isRecycled) base.recycle()
        val upscaled = Bitmap.createScaledBitmap(tiny, base.width, base.height, true)
        if (upscaled !== tiny && !tiny.isRecycled) tiny.recycle()
        val blurred = upscaled.copy(Bitmap.Config.RGB_565, false)
        if (blurred !== upscaled && !upscaled.isRecycled) upscaled.recycle()
        store(context, "blurred", uri, version, blurred, edge)
        memory.put(key, blurred)
        blurred
    }

    suspend fun thumbnail(context: Context, uri: String?, edge: Int = 96): Bitmap? = withContext(Dispatchers.IO) {
        uri ?: return@withContext null
        val version = ArtworkVersionStore.versionOf(uri)
        val key = "thumb_${uri.hashCode().toUInt().toString(16)}_v${version}_$edge"
        memory.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }
        cached(context, "thumb", uri, version, edge)?.let {
            memory.put(key, it)
            return@withContext it
        }
        val source = AudioBitmapLoader.loadAudioArtwork(context, Uri.parse(uri), edge) ?: return@withContext null
        val scaled = fit(source, edge)
        if (scaled !== source && !source.isRecycled) source.recycle()
        store(context, "thumb", uri, version, scaled, edge)
        memory.put(key, scaled)
        scaled
    }

    private fun fit(source: Bitmap, edge: Int): Bitmap {
        val longest = maxOf(source.width, source.height).coerceAtLeast(1)
        if (longest <= edge) return source
        val scale = edge.toFloat() / longest
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun cached(
        context: Context,
        variant: String,
        uri: String,
        version: Long,
        targetEdge: Int,
        config: Bitmap.Config = Bitmap.Config.ARGB_8888
    ): Bitmap? {
        val base = baseFile(context, variant, uri, version, targetEdge)
        val marker = File(base.parentFile, "${base.name}.uri")
        if (!base.isFile || !marker.isFile || marker.readText() != "$uri#v$version") return null
        val options = BitmapFactory.Options().apply { inPreferredConfig = config }
        return BitmapFactory.decodeFile(base.absolutePath, options)
    }

    private fun store(context: Context, variant: String, uri: String, version: Long, bitmap: Bitmap, targetEdge: Int) {
        val base = baseFile(context, variant, uri, version, targetEdge)
        FileOutputStream(base).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(base.parentFile, "${base.name}.uri").writeText("$uri#v$version")
    }

    private fun baseFile(context: Context, variant: String, uri: String, version: Long, targetEdge: Int): File {
        val key = "${uri.hashCode().toUInt().toString(16)}_v${version}_$targetEdge.png"
        return File(context.cacheDir, "widget_${variant}_$key")
    }
}
