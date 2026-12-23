package com.yasinjahantigh.logarhythm.data.audio

import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem

private const val TARGET_SAMPLE_RATE = 16_000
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

    override suspend fun extractFullStereoPcm(track: Track): StereoPcm? = withContext(Dispatchers.IO) {
        val path = toDesktopPath(track) ?: return@withContext null
        extractStereoPcmInternal(path)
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

    private fun openPcmStream(file: File): AudioInputStream? {
        val audioInputStream = AudioSystem.getAudioInputStream(file)
        val baseFormat = audioInputStream.format
        if (baseFormat.encoding == TARGET_FORMAT && !baseFormat.isBigEndian && baseFormat.sampleSizeInBits == 16) {
            return audioInputStream
        }
        val pcmFormat = AudioFormat(
            TARGET_FORMAT,
            baseFormat.sampleRate,
            16,
            baseFormat.channels,
            baseFormat.channels * 2,
            baseFormat.sampleRate,
            false // Force little-endian to match ByteOrder.LITTLE_ENDIAN decoding.
        )
        if (!AudioSystem.isConversionSupported(pcmFormat, baseFormat)) {
            audioInputStream.close()
            return null
        }
        return AudioSystem.getAudioInputStream(pcmFormat, audioInputStream)
    }

    private suspend fun extractPcmInternal(
        path: String,
        startMs: Long,
        durationMs: Long?
    ): FloatArray? {
        val file = File(path)
        if (!file.exists() || !file.isFile) return null

        var pcmStream: AudioInputStream? = null
        try {
            pcmStream = openPcmStream(file) ?: return null
            val pcmFormat = pcmStream.format
            val originalSampleRate = pcmFormat.sampleRate.toInt()
            val originalChannels = pcmFormat.channels.coerceAtLeast(1)
            val frameSize = originalChannels * 2

            val framesPerMs = originalSampleRate / 1000.0
            val startFrame = (startMs * framesPerMs).toLong()
            val maxFrames = durationMs?.let { (it * framesPerMs).toLong() }

            if (startFrame > 0) {
                val targetSkip = startFrame * frameSize
                var totalSkipped = 0L
                while (totalSkipped < targetSkip) {
                    val skipped = pcmStream.skip(targetSkip - totalSkipped)
                    if (skipped <= 0L) return null
                    totalSkipped += skipped
                }
            }

            val buffer = ByteArray(8192)
            var leftover = 0
            val outputFrames = mutableListOf<FloatArray>()
            var totalFramesRead = 0L
            val resampler = AntiAliasedStreamingResampler(originalSampleRate, TARGET_SAMPLE_RATE)

            while (true) {
                currentCoroutineContext().ensureActive()

                val bytesRead = pcmStream.read(buffer, leftover, buffer.size - leftover)
                if (bytesRead < 0) break

                val available = leftover + bytesRead
                val framesRead = available / frameSize
                val consumed = framesRead * frameSize
                leftover = available - consumed

                if (framesRead > 0) {
                    if (maxFrames != null && totalFramesRead + framesRead > maxFrames) {
                        val allowedFrames = (maxFrames - totalFramesRead).toInt()
                        val mono = decodeMonoFrames(buffer, allowedFrames, originalChannels)
                        val resampled = resampler.process(mono)
                        if (resampled.isNotEmpty()) outputFrames.add(resampled)
                        totalFramesRead += allowedFrames
                        break
                    }
                    val mono = decodeMonoFrames(buffer, framesRead, originalChannels)
                    val resampled = resampler.process(mono)
                    if (resampled.isNotEmpty()) outputFrames.add(resampled)
                    totalFramesRead += framesRead
                }

                if (leftover > 0 && consumed > 0) {
                    System.arraycopy(buffer, consumed, buffer, 0, leftover)
                }
            }

            val tail = resampler.flush()
            if (tail.isNotEmpty()) outputFrames.add(tail)
            if (outputFrames.isEmpty()) return null

            return concat(outputFrames)
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { pcmStream?.close() }
        }
    }

    private suspend fun extractStereoPcmInternal(path: String): StereoPcm? {
        val file = File(path)
        if (!file.exists() || !file.isFile) return null

        var pcmStream: AudioInputStream? = null
        try {
            pcmStream = openPcmStream(file) ?: return null
            val pcmFormat = pcmStream.format
            val originalSampleRate = pcmFormat.sampleRate.toInt()
            val originalChannels = pcmFormat.channels.coerceAtLeast(1)
            val frameSize = originalChannels * 2

            val buffer = ByteArray(8192)
            var leftover = 0
            val leftOutputs = mutableListOf<FloatArray>()
            val rightOutputs = mutableListOf<FloatArray>()
            val leftResampler = AntiAliasedStreamingResampler(originalSampleRate, TARGET_SAMPLE_RATE)
            val rightResampler = AntiAliasedStreamingResampler(originalSampleRate, TARGET_SAMPLE_RATE)

            while (true) {
                currentCoroutineContext().ensureActive()

                val bytesRead = pcmStream.read(buffer, leftover, buffer.size - leftover)
                if (bytesRead < 0) break

                val available = leftover + bytesRead
                val framesRead = available / frameSize
                val consumed = framesRead * frameSize
                leftover = available - consumed

                if (framesRead > 0) {
                    val (left, right) = decodeStereoFrames(buffer, framesRead, originalChannels)
                    val resL = leftResampler.process(left)
                    val resR = rightResampler.process(right)
                    if (resL.isNotEmpty() && resR.isNotEmpty()) {
                        leftOutputs.add(resL)
                        rightOutputs.add(resR)
                    }
                }

                if (leftover > 0 && consumed > 0) {
                    System.arraycopy(buffer, consumed, buffer, 0, leftover)
                }
            }

            val tailL = leftResampler.flush()
            val tailR = rightResampler.flush()
            if (tailL.isNotEmpty() && tailR.isNotEmpty()) {
                leftOutputs.add(tailL)
                rightOutputs.add(tailR)
            }
            if (leftOutputs.isEmpty()) return null

            val leftAll = concat(leftOutputs)
            val rightAll = concat(rightOutputs)
            val minLen = minOf(leftAll.size, rightAll.size)
            return StereoPcm(
                if (leftAll.size == minLen) leftAll else leftAll.copyOf(minLen),
                if (rightAll.size == minLen) rightAll else rightAll.copyOf(minLen)
            )
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { pcmStream?.close() }
        }
    }

    private fun decodeMonoFrames(buffer: ByteArray, frameCount: Int, channels: Int): FloatArray {
        val shorts = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(frameCount) { f ->
            var sum = 0
            val base = f * channels
            for (c in 0 until channels) sum += shorts.get(base + c)
            (sum.toFloat() / channels) / 32768f
        }
    }

    private fun decodeStereoFrames(
        buffer: ByteArray,
        frameCount: Int,
        channels: Int
    ): Pair<FloatArray, FloatArray> {
        val shorts = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val left = FloatArray(frameCount)
        val right = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            val base = f * channels
            val l = shorts.get(base).toFloat() / 32768f
            left[f] = l
            right[f] = if (channels >= 2) shorts.get(base + 1).toFloat() / 32768f else l
        }
        return left to right
    }

    private fun concat(buffers: List<FloatArray>): FloatArray {
        val totalSize = buffers.sumOf { it.size }
        val result = FloatArray(totalSize)
        var pos = 0
        for (buf in buffers) {
            System.arraycopy(buf, 0, result, pos, buf.size)
            pos += buf.size
        }
        return result
    }
}