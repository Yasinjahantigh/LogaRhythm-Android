package com.yasinjahantigh.logarhythm.playback

import android.content.Context
import android.net.Uri
import com.yasinjahantigh.logarhythm.data.audio.TrackerWavRenderer
import com.yasinjahantigh.logarhythm.domain.model.Track
import java.io.File

/**
 * Tracker modules stay modules in the library (that is what the user imported) and are turned
 * into a cached WAV the moment the player opens their data source.
 *
 * The conversion happens on Media3's loading thread, never on the main thread, so the first
 * module of a session shows a short buffering pause while every later one is already cached.
 */
object TrackerPlayback {

    private val lock = Any()

    @Volatile
    private var cacheDir: File? = null

    fun init(context: Context) {
        val dir = File(context.applicationContext.cacheDir, "tracker-library").apply { mkdirs() }
        cacheDir = dir
        prune(dir)
    }

    fun isModuleUri(uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        return TrackerWavRenderer.isTrackerFile(uri.lastPathSegment)
    }

    fun isModule(track: Track): Boolean {
        val uri = runCatching { Uri.parse(track.uri) }.getOrNull() ?: return false
        return isModuleUri(uri) || TrackerWavRenderer.isTrackerFile(track.filePath)
    }

    fun cachedWav(uri: Uri): File? {
        val dir = cacheDir ?: return null
        val file = File(dir, fileNameFor(uri))
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    /**
     * Blocking by design: Media3 calls it on its own loading thread. Returns the WAV uri, or null
     * when the file is not a readable module (the caller then lets the player fail normally).
     */
    fun renderBlocking(context: Context, uri: Uri, fallbackTitle: String? = null): String? {
        synchronized(lock) {
            cachedWav(uri)?.let { return Uri.fromFile(it).toString() }

            val dir = cacheDir ?: File(context.cacheDir, "tracker-library").apply { mkdirs() }
                .also { cacheDir = it }
            val source = uri.path?.let(::File) ?: return null
            if (!source.isFile || source.length() <= 0L) return null
            if (source.length() > TrackerWavRenderer.MAX_MODULE_BYTES) return null

            val bytes = runCatching { source.readBytes() }.getOrNull() ?: return null
            val target = File(dir, fileNameFor(uri))
            val rendered = runCatching {
                TrackerWavRenderer.render(
                    moduleBytes = bytes,
                    output = target,
                    fallbackTitle = fallbackTitle ?: source.nameWithoutExtension
                )
            }.getOrNull() ?: return null

            return Uri.fromFile(rendered.wavFile).toString()
        }
    }

    private fun fileNameFor(uri: Uri): String {
        val key = uri.toString().lowercase()
        return "tracker-${Integer.toHexString(key.hashCode())}.wav"
    }

    /** Renders older than a week are only ever re-created from the module, so drop them. */
    private fun prune(dir: File) {
        val cutoff = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) runCatching { file.delete() }
        }
    }
}