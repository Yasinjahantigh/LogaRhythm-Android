package com.yasinjahantigh.logarhythm.desktop.playback

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jflac.FLACDecoder
import org.jflac.PCMProcessor
import org.jflac.metadata.StreamInfo
import org.jflac.util.ByteData
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Extracts compact normalized waveform amplitude envelopes for Desktop playback timelines.
 * Uses LRU memory + tiny 120-byte disk caches so each file is analyzed at most once.
 */
object DesktopWaveformExtractor {
    const val BAR_COUNT = 120
    private const val MAX_DECODE_FILE_BYTES = 120L * 1024L * 1024L
    private const val MAX_MEMORY_ENTRIES = 128

    private val memoryCache = object : LinkedHashMap<String, FloatArray>(MAX_MEMORY_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?): Boolean =
            size > MAX_MEMORY_ENTRIES
    }

    suspend fun extract(filePath: String, cacheDir: File? = null): FloatArray? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.isFile) return@withContext null
        val len = file.length()
        if (len <= 0L) return@withContext null

        val key = "${file.absolutePath}|${file.lastModified()}|$len"
        synchronized(memoryCache) {
            memoryCache[key]?.let { return@withContext it }
        }

        val diskFile = cacheDir?.let { dir ->
            File(dir, "${sha1Hex(key).take(24)}.wf")
        }
        if (diskFile != null && diskFile.isFile && diskFile.length() == BAR_COUNT.toLong()) {
            val loaded = runCatching {
                val bytes = diskFile.readBytes()
                FloatArray(BAR_COUNT) { i ->
                    ((bytes[i].toInt() and 0xFF) / 255f).coerceIn(0.16f, 1f)
                }
            }.getOrNull()
            if (loaded != null) {
                synchronized(memoryCache) { memoryCache[key] = loaded }
                return@withContext loaded
            }
        }

        val ext = file.extension.lowercase()
        val rawPeaks: FloatArray? = when {
            len <= MAX_DECODE_FILE_BYTES && ext == "flac" -> runCatching { extractFlac(file) }.getOrNull()
            len <= MAX_DECODE_FILE_BYTES && ext in setOf("wav", "mp3", "ogg") -> runCatching { extractAudioSystem(file) }.getOrNull()
            else -> null
        } ?: runCatching { extractEntropyEnvelope(file) }.getOrNull()

        val normalized = rawPeaks?.let(::normalizeAndSmooth) ?: return@withContext null
        synchronized(memoryCache) { memoryCache[key] = normalized }
        if (diskFile != null) {
            runCatching {
                diskFile.parentFile?.mkdirs()
                val packed = ByteArray(BAR_COUNT) { i ->
                    (normalized[i].coerceIn(0f, 1f) * 255f).toInt().toByte()
                }
                diskFile.writeBytes(packed)
            }
        }
        normalized
    }

    private fun extractFlac(file: File): FloatArray? {
        val peaks = FloatArray(BAR_COUNT)
        var foundSamples = false
        file.inputStream().use { input ->
            val decoder = FLACDecoder(input)
            var totalBytes = 0L
            var seenBytes = 0L
            var bps = 16
            var fullScale = 32768f

            decoder.addPCMProcessor(object : PCMProcessor {
                override fun processStreamInfo(info: StreamInfo) {
                    bps = info.bitsPerSample.coerceIn(8, 24)
                    val bytesPerSample = (bps / 8).coerceAtLeast(1)
                    totalBytes = (info.totalSamples * info.channels * bytesPerSample).coerceAtLeast(1L)
                    fullScale = when (bps) {
                        8 -> 128f
                        24 -> 8_388_608f
                        else -> 32_768f
                    }
                }

                override fun processPCM(pcm: ByteData) {
                    val data = pcm.data
                    val len = pcm.len
                    if (len <= 0) return
                    foundSamples = true
                    val step = when (bps) {
                        8 -> 1
                        24 -> 3
                        else -> 2
                    }
                    val bucket = ((seenBytes * BAR_COUNT) / totalBytes).toInt().coerceIn(0, BAR_COUNT - 1)
                    var localPeak = peaks[bucket]
                    var i = 0
                    val stride = step * 8
                    while (i + step <= len) {
                        val amp = when (bps) {
                            8 -> abs(data[i].toInt()) / fullScale
                            24 -> {
                                val v = ((data[i + 2].toInt()) shl 16) or
                                    ((data[i + 1].toInt() and 0xFF) shl 8) or
                                    (data[i].toInt() and 0xFF)
                                abs(v) / fullScale
                            }
                            else -> {
                                val v = (data[i + 1].toInt() shl 8) or (data[i].toInt() and 0xFF)
                                abs(v) / fullScale
                            }
                        }
                        if (amp > localPeak) localPeak = amp
                        i += stride
                    }
                    peaks[bucket] = localPeak
                    seenBytes += len
                }
            })
            decoder.decode()
        }
        return if (foundSamples) peaks else null
    }

    private fun extractAudioSystem(file: File): FloatArray? {
        AudioSystem.getAudioInputStream(file).use { raw ->
            val base = raw.format
            val sr = if (base.sampleRate > 0f) base.sampleRate else 44100f
            val ch = if (base.channels > 0) base.channels else 2
            val pcmFormat = AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sr, 16, ch, ch * 2, sr, false)
            AudioSystem.getAudioInputStream(pcmFormat, raw).use { pcm ->
                val samples = ArrayList<Float>(512)
                val buf = ByteArray(16_384)
                var sumSq = 0.0
                var count = 0
                val chunkTargetSamples = (sr * ch * 0.25f).toInt().coerceAtLeast(1024)
                while (true) {
                    val read = pcm.read(buf, 0, buf.size)
                    if (read <= 0) break
                    var i = 0
                    while (i + 1 < read) {
                        val sample = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)) / 32768.0
                        sumSq += sample * sample
                        count++
                        if (count >= chunkTargetSamples) {
                            samples.add(sqrt(sumSq / count).toFloat())
                            sumSq = 0.0
                            count = 0
                        }
                        i += 8
                    }
                }
                if (count > 0) samples.add(sqrt(sumSq / count).toFloat())
                if (samples.isEmpty()) return null
                return FloatArray(BAR_COUNT) { idx ->
                    val start = (idx * samples.size) / BAR_COUNT
                    val end = (((idx + 1) * samples.size) / BAR_COUNT).coerceAtLeast(start + 1).coerceAtMost(samples.size)
                    var peak = 0f
                    for (j in start until end) {
                        if (samples[j] > peak) peak = samples[j]
                    }
                    peak
                }
            }
        }
    }

    /** Fast fallback for formats unsupported by JavaSound SPI (e.g., M4A/AAC/Opus). */
    private fun extractEntropyEnvelope(file: File): FloatArray? {
        val len = file.length()
        if (len < 16_384L) return null
        val startOffset = minOf(len / 10L, 128L * 1024L)
        val usable = (len - startOffset - 4096L).coerceAtLeast(BAR_COUNT.toLong())
        val windowSize = 2048
        val buf = ByteArray(windowSize)
        val peaks = FloatArray(BAR_COUNT)
        RandomAccessFile(file, "r").use { raf ->
            for (i in 0 until BAR_COUNT) {
                val pos = startOffset + ((usable * i) / BAR_COUNT)
                raf.seek(pos.coerceIn(0L, (len - windowSize).coerceAtLeast(0L)))
                val read = raf.read(buf, 0, windowSize)
                if (read <= 1) continue
                var sumDiff = 0L
                for (j in 1 until read) {
                    sumDiff += abs((buf[j].toInt() and 0xFF) - (buf[j - 1].toInt() and 0xFF))
                }
                peaks[i] = (sumDiff.toFloat() / (read - 1).toFloat())
            }
        }
        return peaks
    }

    private fun normalizeAndSmooth(raw: FloatArray): FloatArray {
        val maxVal = raw.maxOrNull()?.takeIf { it > 1e-6f } ?: return FloatArray(BAR_COUNT) { 0.35f }
        val minVal = raw.minOrNull() ?: 0f
        val range = (maxVal - minVal).takeIf { it > 1e-6f } ?: maxVal
        val norm = FloatArray(raw.size) { i ->
            ((raw[i] - minVal) / range).coerceIn(0f, 1f)
        }
        return FloatArray(BAR_COUNT) { i ->
            val srcIdx = (i * norm.size / BAR_COUNT).coerceIn(0, norm.lastIndex)
            val prev = norm[(srcIdx - 1).coerceAtLeast(0)]
            val curr = norm[srcIdx]
            val next = norm[(srcIdx + 1).coerceAtMost(norm.lastIndex)]
            val smoothed = (prev + 2f * curr + next) / 4f
            (0.16f + 0.84f * smoothed).coerceIn(0.16f, 1f)
        }
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                val v = b.toInt() and 0xFF
                append("0123456789abcdef"[v ushr 4])
                append("0123456789abcdef"[v and 0x0F])
            }
        }
    }
}
