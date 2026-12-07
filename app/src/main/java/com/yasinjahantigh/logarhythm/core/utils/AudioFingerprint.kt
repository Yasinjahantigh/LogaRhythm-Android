package com.yasinjahantigh.logarhythm.core.utils

import android.content.Context
import android.net.Uri
import com.yasinjahantigh.logarhythm.domain.model.Track
import java.io.File
import java.io.FileInputStream
import java.nio.channels.FileChannel

/**
 * Computes fast, deterministic audio-payload SHA-256 fingerprints for duplicate candidate tracks.
 *
 * Strips ID3v2 headers and ID3v1 trailers so two copies of the exact same audio stream still
 * match even when one has different tags or embedded cover art, while different songs never match
 * solely because of similar file size.
 */
object AudioFingerprint {

    fun findCandidateIds(tracks: List<Track>, fileSizes: Map<String, Long>): Set<String> =
        AudioPayloadFingerprint.findCandidateIds(tracks, fileSizes)

    fun computeForTrack(context: Context, track: Track): String? {
        if (track.filePath.isNotBlank()) {
            val f = File(track.filePath)
            if (f.isFile && f.canRead()) {
                return AudioPayloadFingerprint.computeFromFile(f)
            }
        }
        if (track.uri.startsWith("content://")) {
            return runCatching {
                context.contentResolver.openFileDescriptor(Uri.parse(track.uri), "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { fis -> AudioPayloadFingerprint.computeFromChannel(fis.channel) }
                }
            }.getOrNull()
        }
        return null
    }

    fun computeFromFile(file: File): String? = AudioPayloadFingerprint.computeFromFile(file)

    internal fun computeFromChannel(channel: FileChannel): String? =
        AudioPayloadFingerprint.computeFromChannel(channel)
}
