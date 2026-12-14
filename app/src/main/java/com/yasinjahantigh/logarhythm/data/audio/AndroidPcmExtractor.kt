package com.yasinjahantigh.logarhythm.data.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import javax.inject.Inject

/** Android-specific source for a content URI or a plain file path. */
sealed interface AndroidPcmSource {
    data class ContentUri(val context: Context, val uri: Uri) : AndroidPcmSource
    data class FilePath(val path: String) : AndroidPcmSource
}

private const val TARGET_SAMPLE_RATE = 16_000
private const val TARGET_CHANNELS = 1

/**
 * Android implementation of [PcmExtractor] using MediaExtractor + MediaCodec.
 * Decodes the full audio track and resamples to 16 kHz mono float [-1, 1].
 */
class AndroidPcmExtractor @Inject constructor(
    private val context: Context
) : PcmExtractor {

    override suspend fun extractFullPcm(track: Track): FloatArray? = withContext(Dispatchers.IO) {
        val androidSource = toAndroidSource(track) ?: return@withContext null
        extractPcmInternal(androidSource, 0, null)
    }

    override suspend fun extractPcmRange(track: Track, startMs: Long, durationMs: Long?): FloatArray? = withContext(Dispatchers.IO) {
        val androidSource = toAndroidSource(track) ?: return@withContext null
        extractPcmInternal(androidSource, startMs, durationMs)
    }

    /**
     * Resolves the track to a MediaExtractor data source: a `content://` URI when MediaStore
     * gave us one, otherwise the plain file path.
     */
    private fun toAndroidSource(track: Track): AndroidPcmSource? {
        val uriString = track.uri.trim()
        if (uriString.isNotEmpty()) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            if (uri?.scheme == "content") return AndroidPcmSource.ContentUri(context, uri)
            if (uri?.scheme == "file") {
                val path = uri.path
                if (!path.isNullOrBlank()) return AndroidPcmSource.FilePath(path)
            } else if (uri?.scheme == null) {
                return AndroidPcmSource.FilePath(uriString)
            }
        }
        val filePath = track.filePath.trim()
        if (filePath.isNotEmpty()) return AndroidPcmSource.FilePath(filePath)
        return null
    }

    private suspend fun extractPcmInternal(
        source: AndroidPcmSource,
        startMs: Long,
        durationMs: Long?
    ): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var inputDone = false
        var outputDone = false
        val outputBuffers = mutableListOf<FloatArray>()
        var totalFrames = 0L

        try {
            // Set data source
            when (source) {
                is AndroidPcmSource.FilePath -> extractor.setDataSource(source.path)
                is AndroidPcmSource.ContentUri -> extractor.setDataSource(source.context, source.uri, null)
            }

            // Find audio track
            val trackIndex = (0 until extractor.trackCount).firstOrNull {
                val format = extractor.getTrackFormat(it)
                format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null

            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null

            val originalSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            else 44_100

            val originalChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            else 2

            // Seek to start position if needed
            if (startMs > 0) {
                val startUs = startMs * 1000L
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            // Configure decoder
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val maxFrames = durationMs?.let { (it * TARGET_SAMPLE_RATE / 1000L).toInt() } ?: Int.MAX_VALUE

            while (!outputDone && totalFrames < maxFrames) {
                currentCoroutineContext().ensureActive()

                // Feed input
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(5_000)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val sampleTime = extractor.sampleTime
                            // Check if we've passed the requested duration
                            if (durationMs != null && sampleTime > (startMs + durationMs) * 1000L) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, size, sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                // Process output
                val outIndex = codec.dequeueOutputBuffer(info, 5_000)
                when {
                    outIndex >= 0 -> {
                        val outBuffer = codec.getOutputBuffer(outIndex)
                        if (outBuffer != null && info.size > 0) {
                            outBuffer.position(info.offset)
                            outBuffer.limit(info.offset + info.size)
                            val shorts = outBuffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                            val frames = shorts.remaining() / originalChannels.coerceAtLeast(1)

                            // Convert to float [-1, 1] and downmix to mono
                            val floatFrames = FloatArray(frames)
                            for (f in 0 until frames) {
                                var sum = 0
                                for (c in 0 until originalChannels) {
                                    sum += shorts.get(f * originalChannels + c)
                                }
                                floatFrames[f] = (sum.toFloat() / originalChannels) / 32768f
                            }

                            // Resample if needed
                            val resampled = if (originalSampleRate != TARGET_SAMPLE_RATE) {
                                resampleLinear(floatFrames, originalSampleRate, TARGET_SAMPLE_RATE)
                            } else {
                                floatFrames
                            }

                            outputBuffers.add(resampled)
                            totalFrames += resampled.size
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFormat = codec.outputFormat
                        if (newFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            // Channel count changed - should not happen mid-stream
                        }
                        if (newFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            // Sample rate changed - should not happen mid-stream
                        }
                    }
                }
            }

            if (outputBuffers.isEmpty()) return null

            // Concatenate all buffers
            val totalSize = outputBuffers.sumOf { it.size }
            val result = FloatArray(totalSize)
            var pos = 0
            for (buf in outputBuffers) {
                System.arraycopy(buf, 0, result, pos, buf.size)
                pos += buf.size
            }

            // Trim to exact duration if requested
            if (durationMs != null) {
                val maxFrames = (durationMs * TARGET_SAMPLE_RATE / 1000L).toInt()
                if (result.size > maxFrames) {
                    return result.copyOf(maxFrames)
                }
            }

            return result

        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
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