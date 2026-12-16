package com.yasinjahantigh.logarhythm.core.library

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.analytics.AppLog
import com.yasinjahantigh.logarhythm.data.audio.TrackerWavRenderer
import com.yasinjahantigh.logarhythm.data.download.MediaStoreSaver
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns an audio file handed over by another app into something LogaRhythm can play or import.
 *
 * The caller shows a small dialog first, so nothing plays or copies until the user picks an action.
 * Tracker modules are rendered to a cached WAV here, because Media3 cannot decode them.
 */
@Singleton
class IncomingAudioHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaStoreSaver: MediaStoreSaver,
    private val librarySync: LibrarySync
) {

    data class OpenedAudio(
        val uri: Uri,
        val track: Track,
        val canAddToLibrary: Boolean,
        /** Where the original bytes live when this file needs a format-specific import. */
        val importSource: Uri = uri,
        /** Original file name, kept so the library copy keeps its extension. */
        val importName: String? = null
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Resolves the first playable file; null means the app cannot open it at all. */
    suspend fun inspect(uris: List<Uri>): OpenedAudio? = inspectAll(uris).firstOrNull()

    /** Resolves every playable file, keeping the order the caller sent. */
    suspend fun inspectAll(uris: List<Uri>): List<OpenedAudio> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            runCatching { resolve(uri) }
                .onFailure { AppLog.w("Incoming", "Could not open $uri: ${it.message}") }
                .getOrNull()
        }
    }

    /** Android 9 and below write into shared storage directly, which needs this permission. */
    fun needsLegacyWritePermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) != PackageManager.PERMISSION_GRANTED
    }

    suspend fun importToLibrary(opened: OpenedAudio): Boolean = withContext(Dispatchers.IO) {
        val saved = runCatching { copyIntoLibrary(opened) }
            .onFailure { AppLog.w("Incoming", "Import failed: ${it.message}") }
            .getOrDefault(false)
        if (saved) librarySync.requestRefresh(force = true)
        saved
    }

    /**
     * Imports without tying the work to a screen: the dialog finishes immediately, and the result
     * is announced with a toast once the copy and the media rescan are done.
     */
    fun importInBackground(opened: OpenedAudio) {
        scope.launch {
            val saved = importToLibrary(opened)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (saved) R.string.incoming_audio_added else R.string.incoming_audio_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private suspend fun resolve(uri: Uri): OpenedAudio? {
        val displayName = displayNameOf(uri)
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()

        // Tracker modules are not decodable by Media3; render them to WAV first. File managers
        // are inconsistent here: some send a tracker mime, some only `application/octet-stream`,
        // and some keep no file name at all, so all three signals are used.
        if (TrackerWavRenderer.isTrackerFile(displayName) ||
            TrackerWavRenderer.isTrackerFile(uri.lastPathSegment) ||
            isTrackerMime(mime)
        ) {
            return resolveTracker(uri, displayName)
        }

        if (mime != null && !isAudioMime(mime) && mime != "application/octet-stream") return null

        val mediaStoreId = mediaStoreIdOf(uri)
        var rawTitle: String? = null
        var rawArtist: String? = null
        var rawAlbum: String? = null
        var durationMs = 0L
        var artworkUri: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            rawAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            artworkUri = embeddedArtworkFile(uri, retriever)
        } catch (_: Exception) {
            // Metadata is optional; playback only needs a readable stream.
        } finally {
            runCatching { retriever.release() }
        }

        // A module renamed to an unknown extension (or served without a name) still has valid
        // IBXM data; if the media scanner could not read it at all, give the module parser a try.
        if (durationMs <= 0L && (mime == null || mime == "application/octet-stream")) {
            resolveTracker(uri, displayName)?.let { return it }
        }

        val track = IncomingAudioTracks.build(
            uri = uri.toString(),
            mediaStoreId = mediaStoreId,
            rawTitle = rawTitle,
            rawArtist = rawArtist,
            rawAlbum = rawAlbum,
            displayName = displayName,
            durationMs = durationMs,
            artworkUri = artworkUri ?: uri.toString(),
            unknownTitle = context.getString(R.string.incoming_audio_unknown_title)
        )
        return OpenedAudio(uri = uri, track = track, canAddToLibrary = mediaStoreId == null)
    }

    /**
     * Tracker modules are rendered to a cached WAV so the normal player path can play them.
     * The rendered file is a throwaway: modules are never copied into the library.
     */
    private suspend fun resolveTracker(uri: Uri, displayName: String?): OpenedAudio? {
        val cacheDir = File(context.cacheDir, "tracker")
        val tempModule = File(cacheDir, "incoming-${System.currentTimeMillis()}.module")
        return try {
            cacheDir.mkdirs()
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                readAtMost(input, TrackerWavRenderer.MAX_MODULE_BYTES)
            } ?: return null
            if (bytes.isEmpty()) return null

            val fallbackTitle = displayName?.substringBeforeLast('.')?.trim().orEmpty()
            val target = File(cacheDir, "${tempModule.nameWithoutExtension}-${System.currentTimeMillis()}.wav")
            val rendered = TrackerWavRenderer.render(bytes, target, fallbackTitle.ifEmpty { null })
            pruneTrackerRenders()

            val label = TrackerWavRenderer.formatLabel(displayName ?: uri.lastPathSegment)
            val artwork = TrackerArtwork.create(
                context = context,
                title = rendered.title,
                formatLabel = label,
                seed = displayName ?: uri.toString()
            )
            val wavUri = Uri.fromFile(rendered.wavFile)
            val track = Track(
                id = "file:$wavUri",
                title = rendered.title,
                artist = context.getString(R.string.incoming_audio_tracker_artist, label),
                album = "",
                durationMs = rendered.durationMs,
                artworkUri = artwork,
                sourceType = SourceType.LOCAL,
                uri = wavUri.toString()
            )
            OpenedAudio(
                uri = wavUri,
                track = track,
                canAddToLibrary = true,
                importSource = uri,
                importName = displayName
            )
        } catch (error: Exception) {
            AppLog.w("Incoming", "Tracker render failed for $uri: ${error.message}")
            null
        } finally {
            runCatching { tempModule.delete() }
        }
    }

    /** Copies at most [limit] bytes; anything bigger is not a tracker module. */
    private fun readAtMost(input: java.io.InputStream, limit: Int): ByteArray {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val read = input.read(chunk)
            if (read <= 0) break
            total += read
            if (total > limit) return ByteArray(0)
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    /** Rendering leaves one WAV per played module; keep only the recent ones. */
    private fun pruneTrackerRenders() {
        val cutoff = System.currentTimeMillis() - TRACKER_RENDER_RETENTION_MS
        File(context.cacheDir, "tracker").listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) runCatching { file.delete() }
        }
    }

    /** Cover art baked into the file: copied to the cache so Coil can load it as a normal image. */
    private fun embeddedArtworkFile(uri: Uri, retriever: MediaMetadataRetriever): String? {
        val bytes = runCatching { retriever.embeddedPicture }.getOrNull()
        if (bytes == null || bytes.isEmpty()) return null
        val dir = File(context.cacheDir, "incoming-art")
        dir.mkdirs()
        val name = "art-${Integer.toHexString(uri.toString().hashCode())}-${System.currentTimeMillis()}.jpg"
        val file = File(dir, name)
        return runCatching {
            file.writeBytes(bytes)
            Uri.fromFile(file).toString()
        }.getOrNull()
    }

    /**
     * Copies the opened stream into shared Music storage through [MediaStoreSaver], which handles
     * the scoped-storage and legacy-scanner paths and returns the indexed row.
     */
    private suspend fun copyIntoLibrary(opened: OpenedAudio): Boolean {
        if (TrackerWavRenderer.isTrackerFile(opened.importName) ||
            TrackerWavRenderer.isTrackerFile(opened.importSource.lastPathSegment)
        ) {
            return copyModuleIntoLibrary(opened)
        }
        val extension = extensionOf(opened.uri)
        val temp = File(context.cacheDir, "incoming-${System.currentTimeMillis()}.$extension")
        return try {
            context.contentResolver.openInputStream(opened.uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            if (temp.length() <= 0L) return false
            val saved = mediaStoreSaver.save(
                source = temp,
                title = opened.track.title,
                artist = opened.track.artist,
                album = opened.track.album
            )
            saved.mediaStoreId > 0L
        } finally {
            runCatching { temp.delete() }
        }
    }

    /**
     * Tracker modules go into the app's private folder: MediaStore never indexes them, and raw
     * shared-storage paths are not readable on Android 10+, while the private folder works
     * everywhere and needs no extra permission.
     */
    private fun copyModuleIntoLibrary(opened: OpenedAudio): Boolean {
        val dir = File(context.filesDir, "tracker-library").apply { mkdirs() }
        val label = TrackerWavRenderer.formatLabel(opened.importName ?: opened.importSource.lastPathSegment)
        val rawName = opened.importName?.substringAfterLast('/')?.trim().orEmpty()
        val safeName = sanitizeFileName(rawName.ifEmpty { "module.${label.lowercase()}" })
        val name = if (safeName.substringAfterLast('.', "").isEmpty()) "$safeName.${label.lowercase()}" else safeName
        val target = uniqueTarget(dir, name)
        val copied = runCatching {
            context.contentResolver.openInputStream(opened.importSource)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.length() > 0L
        }.getOrDefault(false)
        if (!copied) runCatching { target.delete() }
        return copied
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(80)

    private fun uniqueTarget(dir: File, name: String): File {
        val base = name.substringBeforeLast('.')
        val extension = name.substringAfterLast('.', "")
        var candidate = File(dir, name)
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, if (extension.isEmpty()) "$base ($index)" else "$base ($index).$extension")
            index++
        }
        return candidate
    }

    private fun mediaStoreIdOf(uri: Uri): Long? {
        if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY) return null
        val segments = uri.pathSegments
        if (segments.size < 3 || segments[1] != "audio") return null
        return segments.lastOrNull()?.toLongOrNull()
    }

    private fun displayNameOf(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull() ?: uri.lastPathSegment

    private fun extensionOf(uri: Uri): String {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        when (mime) {
            "audio/mpeg", "audio/mp3" -> return "mp3"
            "audio/mp4", "audio/x-m4a", "audio/m4a" -> return "m4a"
            "audio/aac", "audio/aacp" -> return "aac"
            "audio/ogg", "application/ogg" -> return "ogg"
            "audio/opus" -> return "opus"
            "audio/flac", "audio/x-flac" -> return "flac"
            "audio/webm" -> return "webm"
            "audio/wav", "audio/x-wav", "audio/wave" -> return "wav"
        }
        val fromName = uri.lastPathSegment
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
        return fromName ?: "audio"
    }

    private fun isAudioMime(mime: String): Boolean =
        mime.startsWith("audio/") || mime == "application/ogg"

    /** Mime types file managers use for tracker modules; they all map to IBXM replay. */
    private fun isTrackerMime(mime: String?): Boolean {
        val clean = mime?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        if (clean.isEmpty()) return false
        if (clean in TRACKER_MIME_TYPES) return true
        // Covers audio/x-mod, audio/x-xm, application/x-it and similar variants.
        val subtype = clean.substringAfter('/', "")
        return subtype in TRACKER_MIME_SUBTYPES
    }

    private companion object {
        const val TRACKER_RENDER_RETENTION_MS = 6L * 60L * 60L * 1000L

        val TRACKER_MIME_TYPES = setOf(
            "application/x-tracker", "audio/tracker", "audio/x-tracker"
        )

        val TRACKER_MIME_SUBTYPES = setOf(
            "mod", "x-mod", "xm", "x-xm", "s3m", "x-s3m", "it", "x-it", "mptm", "x-mptm",
            "mtm", "x-mtm", "stm", "x-stm", "669", "x-669", "far", "x-far", "ult", "x-ult",
            "okt", "x-okt", "ptm", "x-ptm", "psm", "x-psm", "med", "x-med", "dbm", "x-dbm",
            "dmf", "x-dmf", "dsm", "x-dsm", "amf", "x-amf", "ams", "x-ams", "umx", "x-umx",
            "j2b", "x-j2b", "mt2", "x-mt2"
        )
    }
}