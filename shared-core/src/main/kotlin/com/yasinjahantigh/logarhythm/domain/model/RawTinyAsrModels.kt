package com.yasinjahantigh.logarhythm.domain.model

import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/**
 * Decompressed tinyasr model bytes ready for [NativeTinyAsr]. The engine copies the bytes at
 * load time, so the gunzipped arrays can be reclaimed by the caller once the native handle is up.
 */
data class RawTinyAsrModels(
    val asr: ByteArray,
    val vad: ByteArray
) {
    val totalBytes: Int get() = asr.size + vad.size

    companion object {
        /** Decompress the pinned gzip-compressed artifacts to raw bytes. */
        fun uncompress(asrGz: ByteArray, vadGz: ByteArray): RawTinyAsrModels =
            RawTinyAsrModels(gunzip(asrGz, "asr"), gunzip(vadGz, "vad"))

        fun gunzip(compressed: ByteArray, what: String): ByteArray {
            if (compressed.isEmpty()) {
                throw IllegalArgumentException("$what model bytes are empty; nothing to gunzip.")
            }
            try {
                GZIPInputStream(ByteArrayInputStream(compressed)).use { stream ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                    }
                    return out.toByteArray()
                }
            } catch (e: Exception) {
                throw IllegalArgumentException(
                    "$what model bytes failed to inflate; the file is not a gzip archive or it is corrupt.",
                    e
                )
            }
        }
    }
}
