package com.yasinjahantigh.logarhythm.data.audio

import ibxm.Channel
import ibxm.IBXM
import ibxm.Module
import java.io.File
import java.io.RandomAccessFile

/**
 * Renders tracker modules (MOD, XM, S3M, IT, MPTM, …) to a temporary WAV file through the
 * pure-Java IBXM replay, so the normal player on every platform can handle them like any track.
 *
 * Rendering the whole song up front keeps seek, duration, notifications, equalizer and sync
 * working without a second playback engine. Kept free of Android and Compose types.
 */
object TrackerWavRenderer {

    const val SAMPLE_RATE = 44_100
    private const val CHANNELS = 2
    private const val BITS_PER_SAMPLE = 16
    private const val HEADER_BYTES = 44

    /** Modules longer than this are cut rather than filling the cache with huge files. */
    const val MAX_DURATION_MS = 15 * 60 * 1000L

    /** Reads at most this much of a module; real files are far smaller than the cap. */
    const val MAX_MODULE_BYTES = 24 * 1024 * 1024

    val EXTENSIONS = setOf(
        "mod", "xm", "s3m", "it", "mptm", "mtm", "stm", "669", "far", "ult", "okt",
        "ptm", "psm", "med", "dbm", "dmf", "dsm", "amf", "ams", "umx", "wow", "j2b", "mt2"
    )

    data class Rendered(
        val title: String,
        val durationMs: Long,
        val wavFile: File
    )

    /** Cheap metadata read: parses the module but never mixes audio. */
    data class Inspected(
        val title: String,
        val durationMs: Long
    )

    fun inspect(moduleBytes: ByteArray, fallbackTitle: String? = null): Inspected? = runCatching {
        val module = Module(moduleBytes)
        val replay = IBXM(module, SAMPLE_RATE)
        val samples = replay.calculateSongDuration().coerceAtLeast(0)
        val capped = minOf(samples, (MAX_DURATION_MS * SAMPLE_RATE / 1000L).toInt())
        val songName = module.songName?.trim().orEmpty()
        Inspected(
            title = songName.ifEmpty {
                fallbackTitle?.trim()?.takeIf { it.isNotEmpty() } ?: "Tracker module"
            },
            durationMs = capped * 1000L / SAMPLE_RATE
        )
    }.getOrNull()

    fun isTrackerFile(fileName: String?): Boolean {
        val extension = extensionOf(fileName)
        return extension.isNotEmpty() && extension in EXTENSIONS
    }

    /** Short label for the UI, e.g. `XM` or `MOD`. */
    fun formatLabel(fileName: String?): String {
        val extension = extensionOf(fileName)
        return if (extension in EXTENSIONS) extension.uppercase() else "TRACKER"
    }

    private fun extensionOf(fileName: String?): String =
        fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()

    /**
     * @param fallbackTitle used when the module carries no song name (usually the file name).
     */
    fun render(moduleBytes: ByteArray, output: File, fallbackTitle: String? = null): Rendered {
        val module = Module(moduleBytes)
        val replay = IBXM(module, SAMPLE_RATE)
        replay.setInterpolation(Channel.SINC)

        val songSamples = replay.calculateSongDuration().coerceAtLeast(0)
        val limitSamples = (MAX_DURATION_MS * SAMPLE_RATE / 1000L).toInt()
        val totalSamples = minOf(songSamples, limitSamples).coerceAtLeast(1)

        output.parentFile?.mkdirs()
        var writtenSamples = 0
        RandomAccessFile(output, "rw").use { out ->
            out.setLength(0)
            writeHeader(out, sampleCount = 0)
            val mixBuffer = IntArray(replay.getMixBufferLength())
            val pcm = ByteArray(4 * 512)
            while (writtenSamples < totalSamples) {
                val frames = replay.getAudio(mixBuffer)
                if (frames <= 0) break
                val toWrite = minOf(frames, totalSamples - writtenSamples)
                var frame = 0
                while (frame < toWrite) {
                    val batch = minOf(toWrite - frame, pcm.size / 4)
                    var index = 0
                    for (i in 0 until batch) {
                        val left = mixBuffer[(frame + i) * 2]
                        val right = mixBuffer[(frame + i) * 2 + 1]
                        pcm[index++] = left.toByte()
                        pcm[index++] = (left shr 8).toByte()
                        pcm[index++] = right.toByte()
                        pcm[index++] = (right shr 8).toByte()
                    }
                    out.write(pcm, 0, index)
                    frame += batch
                }
                writtenSamples += toWrite
            }
            if (writtenSamples <= 0) {
                throw IllegalStateException("The module produced no audio")
            }
            patchHeader(out, writtenSamples)
        }

        val durationMs = writtenSamples * 1000L / SAMPLE_RATE
        val songName = module.songName?.trim().orEmpty()
        val title = songName.ifEmpty {
            fallbackTitle?.trim()?.takeIf { it.isNotEmpty() } ?: output.nameWithoutExtension
        }
        return Rendered(title = title, durationMs = durationMs, wavFile = output)
    }

    private fun writeHeader(out: RandomAccessFile, sampleCount: Int) {
        out.writeBytes("RIFF")
        out.writeIntLe(HEADER_BYTES - 8 + sampleCount * CHANNELS * (BITS_PER_SAMPLE / 8))
        out.writeBytes("WAVE")
        out.writeBytes("fmt ")
        out.writeIntLe(16)
        out.writeShortLe(1) // PCM
        out.writeShortLe(CHANNELS)
        out.writeIntLe(SAMPLE_RATE)
        out.writeIntLe(SAMPLE_RATE * CHANNELS * (BITS_PER_SAMPLE / 8))
        out.writeShortLe(CHANNELS * (BITS_PER_SAMPLE / 8))
        out.writeShortLe(BITS_PER_SAMPLE)
        out.writeBytes("data")
        out.writeIntLe(sampleCount * CHANNELS * (BITS_PER_SAMPLE / 8))
    }

    /** Rewrites the two size fields once the real sample count is known. */
    private fun patchHeader(out: RandomAccessFile, sampleCount: Int) {
        val dataBytes = sampleCount * CHANNELS * (BITS_PER_SAMPLE / 8)
        out.seek(4)
        out.writeIntLe(HEADER_BYTES - 8 + dataBytes)
        out.seek(40)
        out.writeIntLe(dataBytes)
        out.seek(out.length())
    }

    private fun RandomAccessFile.writeIntLe(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun RandomAccessFile.writeShortLe(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }
}