package com.yasinjahantigh.logarhythm.data.audio

import android.content.Context
import android.media.AudioFormat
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

        fun emit(samples: FloatArray) {
            if (samples.isNotEmpty()) {
                outputBuffers.add(samples)
                totalFrames += samples.size
            }
        }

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

            val inputSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            else 44_100

            val inputChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            else 2

            // Decoders may emit a different sample rate / channel count than the container
            // reports (e.g. HE-AAC doubles the sample rate, some codecs down-mix). Keeping the
            // input values here would silently make every timestamp drift progressively toward
            // the end of the song, so track the *output* format and update it on the callback.
            var outputSampleRate = inputSampleRate
            var outputChannels = inputChannels
            var outputEncoding = pcmEncodingOf(format)
            var resampler = StreamingLinearResampler(outputSampleRate)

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
                            val channels = outputChannels.coerceAtLeast(1)
                            val ordered = outBuffer.order(ByteOrder.nativeOrder())
                            val mono = decodeMono(ordered, channels, outputEncoding)
                            emit(resampler.process(mono))
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFormat = codec.outputFormat
                        if (newFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            val newRate = newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            if (newRate > 0 && newRate != outputSampleRate) {
                                // Flush any samples already decoded at the old rate before switching.
                                emit(resampler.flush())
                                outputSampleRate = newRate
                                resampler = StreamingLinearResampler(outputSampleRate)
                            }
                        }
                        if (newFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            val newChannels = newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            if (newChannels > 0) outputChannels = newChannels
                        }
                        if (newFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            outputEncoding = pcmEncodingOf(newFormat)
                        }
                    }
                }
            }

            emit(resampler.flush())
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

    private fun pcmEncodingOf(format: MediaFormat): Int {
        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            return runCatching { format.getInteger(MediaFormat.KEY_PCM_ENCODING) }
                .getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
        }
        return AudioFormat.ENCODING_PCM_16BIT
    }

    /** Decodes one MediaCodec output buffer (16-bit PCM or float PCM) to mono float [-1, 1]. */
    private fun decodeMono(
        buffer: java.nio.ByteBuffer,
        channels: Int,
        encoding: Int
    ): FloatArray {
        val safeChannels = channels.coerceAtLeast(1)
        return if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floats = buffer.asFloatBuffer()
            val frames = floats.remaining() / safeChannels
            FloatArray(frames) { f ->
                var sum = 0f
                for (c in 0 until safeChannels) {
                    sum += floats.get(f * safeChannels + c)
                }
                sum / safeChannels
            }
        } else {
            val shorts = buffer.asShortBuffer()
            val frames = shorts.remaining() / safeChannels
            FloatArray(frames) { f ->
                var sum = 0
                for (c in 0 until safeChannels) {
                    sum += shorts.get(f * safeChannels + c)
                }
                (sum.toFloat() / safeChannels) / 32768f
            }
        }
    }

    /**
     * Streaming linear-interpolation resampler. Keeping the fractional output position across
     * MediaCodec buffers avoids losing up to one output sample per buffer, which could otherwise
     * add up to hundreds of milliseconds of drift on long tracks.
     */
    private class StreamingLinearResampler(
        private val fromRate: Int,
        private val toRate: Int = TARGET_SAMPLE_RATE
    ) {
        private val ratio = fromRate.toDouble() / toRate.toDouble()
        private var nextOutPosition = 0.0
        private var lastSample = 0f
        private var totalInput = 0L

        fun process(input: FloatArray): FloatArray {
            if (input.isEmpty()) return FloatArray(0)
            if (fromRate == toRate) return input
            // At most ~input.size * toRate/fromRate + 2 outputs can come out of one buffer.
            val capacity = (input.size * toRate / fromRate) + 4
            val out = FloatArray(capacity.coerceAtLeast(4))
            var outCount = 0
            for (sample in input) {
                val globalIndex = totalInput
                while (nextOutPosition < globalIndex.toDouble()) {
                    val left = kotlin.math.floor(nextOutPosition)
                    val frac = (nextOutPosition - left).toFloat()
                    if (outCount == out.size) {
                        // Safety guard; should not happen with the capacity above.
                        return out
                    }
                    out[outCount++] = if (left.toLong() >= globalIndex - 1) {
                        lastSample + (sample - lastSample) * frac
                    } else {
                        lastSample
                    }
                    nextOutPosition += ratio
                }
                lastSample = sample
                totalInput++
            }
            return out.copyOf(outCount)
        }

        /** Emits any output positions still pending at the very end of the stream. */
        fun flush(): FloatArray {
            if (fromRate == toRate || totalInput == 0L) return FloatArray(0)
            val pending = ArrayList<Float>()
            while (nextOutPosition < totalInput.toDouble()) {
                pending.add(lastSample)
                nextOutPosition += ratio
            }
            return if (pending.isEmpty()) FloatArray(0) else FloatArray(pending.size) { pending[it] }
        }
    }
}
