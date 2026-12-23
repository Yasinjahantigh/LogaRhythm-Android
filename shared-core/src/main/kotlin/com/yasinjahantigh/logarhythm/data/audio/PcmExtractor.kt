package com.yasinjahantigh.logarhythm.data.audio

import com.yasinjahantigh.logarhythm.domain.model.Track
import java.io.IOException

/**
 * Extracts 16 kHz mono float PCM from a track's audio for on-device ASR.
 *
 * The output is a FloatArray of samples in the range [-1.0, 1.0], 16 kHz, mono. Platform
 * implementations (Android MediaCodec, Desktop Java Sound) provide the actual decoding; this
 * interface stays free of platform types so shared-core remains a pure JVM module. Each
 * implementation resolves the [Track] to its own source (content URI on Android, file path on
 * desktop).
 */
interface PcmExtractor {

    /**
     * Extracts the entire audio track as 16 kHz mono float PCM.
     *
     * @return FloatArray of 16 kHz mono samples, or null when the track cannot be decoded.
     */
    suspend fun extractFullPcm(track: Track): FloatArray?

    /**
     * Extracts the entire audio track as separate 16 kHz left and right float PCM channels for
     * stereo center-channel vocal isolation. Returns null when stereo extraction is unsupported
     * or the track cannot be decoded; callers should fall back to [extractFullPcm].
     */
    suspend fun extractFullStereoPcm(track: Track): StereoPcm? = null

    /**
     * Extracts a portion of the audio track as 16 kHz mono float PCM.
     *
     * @param startMs start position in milliseconds.
     * @param durationMs duration to extract in milliseconds (null = to the end).
     * @return FloatArray of 16 kHz mono samples, or null when the track cannot be decoded.
     */
    suspend fun extractPcmRange(track: Track, startMs: Long, durationMs: Long?): FloatArray?
}

/** Result of PCM extraction with metadata. */
data class PcmExtractionResult(
    val pcm: FloatArray,
    val sampleRate: Int = 16_000,
    val channels: Int = 1,
    val durationMs: Long
) {
    val frameCount: Int get() = pcm.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PcmExtractionResult) return false
        return sampleRate == other.sampleRate &&
            channels == other.channels &&
            durationMs == other.durationMs &&
            pcm.contentEquals(other.pcm)
    }

    override fun hashCode(): Int {
        var result = pcm.contentHashCode()
        result = 31 * result + sampleRate
        result = 31 * result + channels
        result = 31 * result + durationMs.hashCode()
        return result
    }
}

/** Exception thrown when PCM extraction fails due to unsupported format or platform limitation. */
class PcmExtractionException(message: String, cause: Throwable? = null) : IOException(message, cause)