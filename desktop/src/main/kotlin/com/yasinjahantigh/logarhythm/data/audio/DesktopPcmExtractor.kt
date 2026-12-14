package com.yasinjahantigh.logarhythm.data.audio

import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem

private const val TARGET_SAMPLE_RATE = 16_000
private const val TARGET_CHANNELS = 1
private val TARGET_FORMAT = AudioFormat.Encoding.PCM_SIGNED

/**
 * Desktop implementation of [PcmExtractor] using Java Sound API with SPI decoders.
 * Supports MP3, FLAC, OGG, WAV, AIFF, AU, and other formats supported by installed SPIs.
 */
class DesktopPcmExtractor @Inject constructor() : PcmExtractor {

    override suspend fun extractFullPcm(track: Track): FloatArray? = withContext(Dispatchers.IO) {
        val path = toDesktopPath(track) ?: return@withContext null
        extractPcmInternal(path, 0, null)
    }

    override suspend fun extractPcmRange(track: Track, startMs: Long, durationMs: Long?): FloatArray? = withContext(Dispatchers.IO) {
        val path = toDesktopPath(track) ?: return@withContext null
        extractPcmInternal(path, startMs, durationMs)
    }

    /** Resolves the track to a filesystem path (accepts a plain path or a `file://` URI). */
    private fun toDesktopPath(track: Track): String? {
        val filePath = track.filePath.trim()
        if (filePath.isNotEmpty() && File(filePath).isFile) return filePath

        val uri = track.uri.trim()
        if (uri.isEmpty()) return null
        val path = if (uri.startsWith("file:")) {
            runCatching { java.net.URI(uri).path }.getOrNull()
        } else {
            uri
        }
        return path?.takeIf { it.isNotBlank() }
    }

    private suspend fun extractPcmInternal(
        path: String,
        startMs: Long,
        durationMs: Long?
    ): FloatArray? {
        val file = File(path)
        if (!file.exists() || !file.isFile) return null

        var audioInputStream: AudioInputStream? = null
        try {
            // Get audio input stream (SPI decoders handle MP3/FLAC/OGG/etc.)
            audioInputStream = AudioSystem.getAudioInputStream(file)
            val baseFormat = audioInputStream.format

            // Convert to PCM_SIGNED if needed
            var pcmStream = audioInputStream
            if (baseFormat.encoding != TARGET_FORMAT) {
                val pcmFormat = AudioFormat(
                    TARGET_FORMAT,
                    baseFormat.sampleRate,
                    16, // sample size in bits
                    baseFormat.channels,
                    baseFormat.channels * 2, // frame size
                    baseFormat.sampleRate,
                    baseFormat.isBigEndian
                )
                if (!AudioSystem.isConversionSupported(pcmFormat, baseFormat)) {
                    return null
                }
                pcmStream = AudioSystem.getAudioInputStream(pcmFormat, audioInputStream)
            }

            val pcmFormat = pcmStream.format
            val originalSampleRate = pcmFormat.sampleRate.toInt()
            val originalChannels = pcmFormat.channels

            // Calculate frame positions for seeking
            val framesPerMs = originalSampleRate / 1000.0
            val startFrame = (startMs * framesPerMs).toLong()
            val maxFrames = durationMs?.let { (it * framesPerMs).toLong() }

            // Skip to start position
            if (startFrame > 0) {
                val skipped = pcmStream.skip(startFrame * originalChannels * 2) // 2 bytes per sample
                if (skipped < startFrame * originalChannels * 2) {
                    return null // Could not seek to position
                }
            }

            // Read all frames
            val buffer = ByteArray(8192)
            val outputFrames = mutableListOf<FloatArray>()
            var totalFramesRead = 0L
            val frameSize = originalChannels * 2 // 16-bit = 2 bytes

            while (true) {
                currentCoroutineContext().ensureActive()

                val bytesRead = pcmStream.read(buffer)
                if (bytesRead < 0) break

                val framesRead = bytesRead / frameSize
                if (framesRead == 0) continue

                // Check duration limit
                if (maxFrames != null && totalFramesRead + framesRead > maxFrames) {
                    val allowedFrames = (maxFrames - totalFramesRead).toInt()
                    processFrames(buffer, allowedFrames, originalChannels, outputFrames)
                    totalFramesRead += allowedFrames
                    break
                }

                processFrames(buffer, framesRead, originalChannels, outputFrames)
                totalFramesRead += framesRead
            }

            if (outputFrames.isEmpty()) return null

            // Concatenate and resample
            val totalSize = outputFrames.sumOf { it.size }
            var result = FloatArray(totalSize)
            var pos = 0
            for (buf in outputFrames) {
                System.arraycopy(buf, 0, result, pos, buf.size)
                pos += buf.size
            }

            // Resample to 16 kHz if needed
            if (originalSampleRate != TARGET_SAMPLE_RATE) {
                result = resampleLinear(result, originalSampleRate, TARGET_SAMPLE_RATE)
            }

            return result

        } catch (e: Exception) {
            return null
        } finally {
            runCatching { audioInputStream?.close() }
        }
    }

    private fun processFrames(
        buffer: ByteArray,
        frameCount: Int,
        channels: Int,
        outputFrames: MutableList<FloatArray>
    ) {
        val byteBuffer = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val floatFrames = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            var sum = 0
            for (c in 0 until channels) {
                sum += byteBuffer.get(f * channels + c)
            }
            floatFrames[f] = (sum.toFloat() / channels) / 32768f
        }
        outputFrames.add(floatFrames)
    }

    /**
     * Linear interpolation resampling.
     * Simple but effective for ASR purposes.
     */
    private fun resampleLinear(input: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (fromRate == toRate) return input
        val ratio = fromRate.toDouble() / toRate
        val outputSize = (input.size / ratio).toInt()
        val output = FloatArray(outputSize)
        for (i in 0 until outputSize) {
            val srcPos = i * ratio
            val idx = srcPos.toInt()
            val frac = srcPos - idx
            if (idx + 1 < input.size) {
                output[i] = input[idx] + (input[idx + 1] - input[idx]) * frac.toFloat()
            } else if (idx < input.size) {
                output[i] = input[idx]
            }
        }
        return output
    }
}