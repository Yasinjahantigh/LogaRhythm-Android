package com.yasinjahantigh.logarhythm.desktop.library

import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEngines
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.ScannedTrackRecord
import com.yasinjahantigh.logarhythm.domain.download.DownloadTitleParser
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.sound.sampled.AudioSystem

data class DesktopAudioScanResult(
    val records: List<ScannedTrackRecord>,
    val unavailableRoots: Set<String>
)

class DesktopAudioScanner(private val paths: DesktopPaths) {

    suspend fun scanFolders(
        folders: List<String>,
        downloadDirectory: String? = null,
        excludedFolders: Set<String> = emptySet(),
        folderWhitelistMode: Boolean = false,
        whitelistedFolders: Set<String> = emptySet(),
        minTrackDurationSec: Int = 0,
        existingTracksByPath: Map<String, Track> = emptyMap()
    ): DesktopAudioScanResult = withContext(Dispatchers.IO) {
        val seenPaths = HashSet<String>()
        val results = ArrayList<ScannedTrackRecord>()
        val unavailableRoots = LinkedHashSet<String>()
        val ignoreCase = DesktopPaths.isWindows()
        val downloadRoot = downloadDirectory
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { File(it).canonicalPath }.getOrNull() }
        val excludedRoots = excludedFolders
            .mapNotNull { raw -> raw.trim().takeIf { it.isNotBlank() }?.let { runCatching { File(it).canonicalPath }.getOrNull() } }
            .toSet()
        val whitelistRoots = whitelistedFolders
            .mapNotNull { raw -> raw.trim().takeIf { it.isNotBlank() }?.let { runCatching { File(it).canonicalPath }.getOrNull() } }
            .toSet()
        val minDurMs = (minTrackDurationSec.coerceAtLeast(0)) * 1000L

        val roots = folders.map { File(it.trim()) }

        for (root in roots) {
            if (!root.isDirectory || !root.canRead()) {
                unavailableRoots += runCatching { root.canonicalPath }.getOrElse { root.absolutePath }
                continue
            }
            root.walkTopDown()
                .onEnter { dir ->
                    if (dir.name.startsWith(".")) return@onEnter false
                    val dirPath = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
                    if (!dir.canRead()) {
                        unavailableRoots += dirPath
                        return@onEnter false
                    }
                    !isUnderAnyPath(dirPath, excludedRoots, ignoreCase)
                }
                .onFail { file, _ ->
                    unavailableRoots += runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
                }
                .filter { file -> file.isFile && file.extension.lowercase() in SUPPORTED_EXTENSIONS }
                .forEach { file ->
                    val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
                    val parentCanonical = file.parentFile?.let { p -> runCatching { p.canonicalPath }.getOrElse { p.absolutePath } }.orEmpty()
                    if (isUnderAnyPath(parentCanonical, excludedRoots, ignoreCase)) return@forEach
                    if (folderWhitelistMode && !isUnderAnyPath(parentCanonical, whitelistRoots, ignoreCase)) {
                        return@forEach
                    }
                    if (!seenPaths.add(canonical)) return@forEach
                    val isDl = downloadRoot != null && isUnderAnyPath(canonical, setOf(downloadRoot), ignoreCase)
                    val lookupKey = if (ignoreCase) canonical.lowercase() else canonical
                    val existing = existingTracksByPath[lookupKey]
                    val modifiedSec = (file.lastModified() / 1000L).coerceAtLeast(0L)
                    val record = if (
                        existing != null &&
                        existing.dateModified == modifiedSec &&
                        existing.durationMs > 0L &&
                        isExistingArtworkPresent(existing.artworkUri)
                    ) {
                        ScannedTrackRecord(
                            track = existing,
                            embeddedLyrics = null,
                            isDownloaded = isDl
                        )
                    } else {
                        scanSingleFile(file, isDownloaded = isDl)
                    }
                    if (minDurMs > 0L && record.track.durationMs in 1L until minDurMs) return@forEach
                    results.add(record)
                }
        }
        DesktopAudioScanResult(results.sortedBy { it.track.title.lowercase() }, unavailableRoots)
    }

    private fun isExistingArtworkPresent(artworkUri: String?): Boolean {
        if (artworkUri.isNullOrBlank()) return true
        return runCatching {
            val file = if (artworkUri.startsWith("file:", ignoreCase = true)) {
                File(java.net.URI(artworkUri))
            } else {
                File(artworkUri)
            }
            file.isFile
        }.getOrDefault(false)
    }

    private fun isUnderAnyPath(candidate: String, roots: Set<String>, ignoreCase: Boolean): Boolean {
        if (candidate.isBlank() || roots.isEmpty()) return false
        return roots.any { root ->
            candidate.equals(root, ignoreCase = ignoreCase) ||
                candidate.startsWith(root + File.separator, ignoreCase = ignoreCase)
        }
    }

    fun scanSingleFile(file: File, isDownloaded: Boolean = false): ScannedTrackRecord {
        val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
        val trackId = "desktop:" + sha1Hex(canonical)
        val tags = runCatching { TagEngines.detect(file)?.read(file) }.getOrNull()

        val (parsedArtist, parsedTitle) = DownloadTitleParser.parse(file.nameWithoutExtension, null)
        val title = tags?.title?.trim()?.takeIf { it.isNotBlank() } ?: parsedTitle.ifBlank { file.nameWithoutExtension }
        val artist = tags?.artist?.trim()?.takeIf { it.isNotBlank() } ?: parsedArtist.ifBlank { "Unknown Artist" }
        val album = tags?.album?.trim()?.takeIf { it.isNotBlank() }
            ?: file.parentFile?.name?.takeIf { it.isNotBlank() }
            ?: "Unknown Album"
        val albumArtist = tags?.albumArtist?.trim().orEmpty()
        val genre = tags?.genre?.trim().orEmpty()
        val composer = tags?.composer?.trim().orEmpty()
        val mood = tags?.mood?.trim().orEmpty()
        val vibe = tags?.vibe?.trim().orEmpty()
        val year = tags?.year?.trim()?.take(4)?.toIntOrNull() ?: 0
        val trackNumber = tags?.trackNumber ?: 0
        val discNumber = tags?.discNumber ?: 0

        val artworkUri = cacheArtworkIfPresent(trackId, tags?.artwork, tags?.artworkMime)
            ?: findFolderCoverUri(file.parentFile)

        val durationMs = estimateDurationMs(file)
        val lrcSidecar = File(file.parentFile, "${file.nameWithoutExtension}.lrc")
            .takeIf { it.isFile && it.length() in 1L..512_000L }
            ?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
        val embeddedLyrics = lrcSidecar ?: tags?.lyrics?.takeIf { it.isNotBlank() }

        val modifiedSec = (file.lastModified() / 1000L).coerceAtLeast(0L)
        val track = Track(
            id = trackId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUri = artworkUri,
            sourceType = SourceType.LOCAL,
            uri = file.toURI().toString(),
            dateModified = modifiedSec,
            folder = file.parentFile?.name.orEmpty(),
            genre = genre,
            dateAdded = modifiedSec,
            albumArtist = albumArtist,
            filePath = canonical,
            year = year,
            trackNumber = trackNumber,
            discNumber = discNumber,
            composer = composer,
            mood = mood,
            vibe = vibe
        )
        return ScannedTrackRecord(
            track = track,
            embeddedLyrics = embeddedLyrics,
            isDownloaded = isDownloaded
        )
    }

    private fun cacheArtworkIfPresent(trackId: String, bytes: ByteArray?, mime: String?): String? {
        if (bytes == null || bytes.isEmpty()) return null
        val ext = when {
            mime?.contains("png", ignoreCase = true) == true -> "png"
            mime?.contains("webp", ignoreCase = true) == true -> "webp"
            bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() -> "png"
            else -> "jpg"
        }
        val hash = trackId.removePrefix("desktop:").take(24)
        val out = File(paths.artworkCacheDir, "$hash.$ext")
        if (!out.isFile || out.length() != bytes.size.toLong()) {
            runCatching { out.writeBytes(bytes) }
        }
        return if (out.isFile) out.toURI().toString() else null
    }

    private fun findFolderCoverUri(dir: File?): String? {
        if (dir == null || !dir.isDirectory) return null
        for (name in FOLDER_COVER_NAMES) {
            val f = File(dir, name)
            if (f.isFile && f.length() > 0L) return f.toURI().toString()
        }
        return null
    }

    private fun estimateDurationMs(file: File): Long {
        // Fast JavaSound header read for WAV/PCM and SPI-supported formats (MP3/OGG properties)
        val spiMs = runCatching {
            val aff = AudioSystem.getAudioFileFormat(file)
            val props = aff.properties()
            val micros = (props["duration"] as? Number)?.toLong()
            if (micros != null && micros > 0L) return@runCatching micros / 1000L
            val frameLen = aff.frameLength
            val frameRate = aff.format.frameRate
            if (frameLen > 0 && frameRate > 0f) {
                return@runCatching ((frameLen.toDouble() / frameRate.toDouble()) * 1000.0).toLong()
            }
            0L
        }.getOrDefault(0L)
        if (spiMs > 0L) return spiMs

        // Fallback FLAC STREAMINFO header reader (sample rate & total samples)
        if (file.extension.equals("flac", ignoreCase = true)) {
            val flacMs = runCatching { readFlacDurationMs(file) }.getOrDefault(0L)
            if (flacMs > 0L) return flacMs
        }
        // Fallback MP4/M4A mvhd atom duration reader
        if (file.extension.lowercase() in setOf("m4a", "mp4", "aac")) {
            val mp4Ms = runCatching { readMp4DurationMs(file) }.getOrDefault(0L)
            if (mp4Ms > 0L) return mp4Ms
        }
        return 0L
    }

    private fun readMp4DurationMs(file: File): Long {
        java.io.RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            fun scan(start: Long, end: Long): Long {
                var pos = start
                val hdr = ByteArray(8)
                while (pos + 8 <= end) {
                    raf.seek(pos)
                    if (raf.read(hdr) != 8) break
                    var boxSize = ((hdr[0].toLong() and 0xFF) shl 24) or
                        ((hdr[1].toLong() and 0xFF) shl 16) or
                        ((hdr[2].toLong() and 0xFF) shl 8) or
                        (hdr[3].toLong() and 0xFF)
                    val type = String(hdr, 4, 4, Charsets.ISO_8859_1)
                    var headerSize = 8L
                    if (boxSize == 1L && pos + 16 <= end) {
                        val ext = ByteArray(8)
                        raf.readFully(ext)
                        boxSize = 0L
                        for (b in ext) boxSize = (boxSize shl 8) or (b.toLong() and 0xFF)
                        headerSize = 16L
                    } else if (boxSize == 0L) {
                        boxSize = end - pos
                    }
                    if (boxSize < headerSize || pos + boxSize > end) break
                    if (type == "moov") {
                        val inner = scan(pos + headerSize, pos + boxSize)
                        if (inner > 0L) return inner
                    } else if (type == "mvhd") {
                        val payloadStart = pos + headerSize
                        val payloadSize = (pos + boxSize - payloadStart).toInt().coerceAtMost(64)
                        if (payloadSize >= 20) {
                            val buf = ByteArray(payloadSize)
                            raf.seek(payloadStart)
                            raf.readFully(buf)
                            val version = buf[0].toInt() and 0xFF
                            if (version == 0 && payloadSize >= 20) {
                                val timescale = ((buf[12].toLong() and 0xFF) shl 24) or
                                    ((buf[13].toLong() and 0xFF) shl 16) or
                                    ((buf[14].toLong() and 0xFF) shl 8) or
                                    (buf[15].toLong() and 0xFF)
                                val duration = ((buf[16].toLong() and 0xFF) shl 24) or
                                    ((buf[17].toLong() and 0xFF) shl 16) or
                                    ((buf[18].toLong() and 0xFF) shl 8) or
                                    (buf[19].toLong() and 0xFF)
                                if (timescale > 0L && duration > 0L) return (duration * 1000L) / timescale
                            } else if (version == 1 && payloadSize >= 32) {
                                val timescale = ((buf[20].toLong() and 0xFF) shl 24) or
                                    ((buf[21].toLong() and 0xFF) shl 16) or
                                    ((buf[22].toLong() and 0xFF) shl 8) or
                                    (buf[23].toLong() and 0xFF)
                                var duration = 0L
                                for (i in 24..31) duration = (duration shl 8) or (buf[i].toLong() and 0xFF)
                                if (timescale > 0L && duration > 0L) return (duration * 1000L) / timescale
                            }
                        }
                    }
                    pos += boxSize
                }
                return 0L
            }
            return scan(0L, len)
        }
    }

    private fun readFlacDurationMs(file: File): Long {
        file.inputStream().use { input ->
            val header = ByteArray(42)
            if (input.read(header) < 26) return 0L
            val magic = String(header, 0, 4, Charsets.ISO_8859_1)
            if (magic != "fLaC") return 0L
            val blockType = header[4].toInt() and 0x7F
            if (blockType != 0) return 0L
            // STREAMINFO starts at offset 8; sampleRate is 20 bits at byte 18..20, totalSamples is 36 bits at byte 21..25
            val b0 = header[18].toLong() and 0xFF
            val b1 = header[19].toLong() and 0xFF
            val b2 = header[20].toLong() and 0xFF
            val b3 = header[21].toLong() and 0xFF
            val b4 = header[22].toLong() and 0xFF
            val b5 = header[23].toLong() and 0xFF
            val b6 = header[24].toLong() and 0xFF
            val b7 = header[25].toLong() and 0xFF
            val sampleRate = ((b0 shl 12) or (b1 shl 4) or (b2 ushr 4)).toInt()
            val totalSamples = ((b2 and 0x0FL) shl 32) or (b3 shl 24) or (b4 shl 16) or (b5 shl 8) or b6
            val _unused = b7
            if (sampleRate <= 0 || totalSamples <= 0L) return 0L
            return (totalSamples * 1000L) / sampleRate.toLong()
        }
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav")
        private val FOLDER_COVER_NAMES = listOf(
            "cover.jpg", "cover.png", "cover.webp",
            "folder.jpg", "folder.png", "folder.webp",
            "artwork.jpg", "artwork.png", "album.jpg", "front.jpg", "thumb.jpg"
        )
    }
}
