package com.yasinjahantigh.logarhythm.data.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Separate 16 kHz (or arbitrary-rate) left and right PCM channels in [-1.0, 1.0]. */
data class StereoPcm(
    val left: FloatArray,
    val right: FloatArray
) {
    /** Averages left and right into a mono buffer. */
    fun mono(): FloatArray {
        val n = minOf(left.size, right.size)
        return FloatArray(n) { i -> 0.5f * (left[i] + right[i]) }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StereoPcm) return false
        return left.contentEquals(other.left) && right.contentEquals(other.right)
    }

    override fun hashCode(): Int = 31 * left.contentHashCode() + right.contentHashCode()
}

/** A detected region of singing/speech activity derived from vocal-band energy. */
data class VocalInterval(
    val startMs: Long,
    val endMs: Long,
    val energy: Double
)

/**
 * 2nd-order RBJ biquad filter (Direct Form II Transposed) with Double internal precision.
 */
class BiquadFilter(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double
) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }

    fun processSample(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun process(samples: FloatArray): FloatArray {
        if (samples.isEmpty()) return FloatArray(0)
        return FloatArray(samples.size) { i ->
            processSample(samples[i].toDouble()).toFloat()
        }
    }

    companion object {
        private const val BUTTERWORTH_Q = 0.7071067811865476

        fun lowPass(freqHz: Double, sampleRate: Int, q: Double = BUTTERWORTH_Q): BiquadFilter {
            val safeFreq = freqHz.coerceIn(1.0, sampleRate * 0.49)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            val b0 = (1.0 - cosW0) * 0.5 / a0
            val b1 = (1.0 - cosW0) / a0
            val b2 = b0
            val a1 = (-2.0 * cosW0) / a0
            val a2 = (1.0 - alpha) / a0
            return BiquadFilter(b0, b1, b2, a1, a2)
        }

        fun highPass(freqHz: Double, sampleRate: Int, q: Double = BUTTERWORTH_Q): BiquadFilter {
            val safeFreq = freqHz.coerceIn(1.0, sampleRate * 0.49)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            val b0 = (1.0 + cosW0) * 0.5 / a0
            val b1 = -(1.0 + cosW0) / a0
            val b2 = b0
            val a1 = (-2.0 * cosW0) / a0
            val a2 = (1.0 - alpha) / a0
            return BiquadFilter(b0, b1, b2, a1, a2)
        }

        fun peakingEq(freqHz: Double, gainDb: Double, sampleRate: Int, q: Double): BiquadFilter {
            val safeFreq = freqHz.coerceIn(1.0, sampleRate * 0.49)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * safeFreq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha / a
            val b0 = (1.0 + alpha * a) / a0
            val b1 = (-2.0 * cosW0) / a0
            val b2 = (1.0 - alpha * a) / a0
            val a1 = (-2.0 * cosW0) / a0
            val a2 = (1.0 - alpha / a) / a0
            return BiquadFilter(b0, b1, b2, a1, a2)
        }
    }
}

/**
 * Streaming anti-aliased linear-interpolation resampler.
 *
 * Applies a 2nd-order Butterworth low-pass filter at `toRate * 0.44` before downsampling so
 * high-frequency instruments/hi-hats cannot fold back into the vocal band as aliasing noise.
 * Keeps exact fractional output position across buffer boundaries to prevent cumulative drift.
 */
class AntiAliasedStreamingResampler(
    private val fromRate: Int,
    private val toRate: Int = 16_000
) {
    private val antiAlias: BiquadFilter? = if (fromRate > toRate) {
        BiquadFilter.lowPass(toRate * 0.44, fromRate)
    } else {
        null
    }
    private var outIndex = 0L
    private var lastSample = 0f
    private var totalInput = 0L

    private fun nextOutPosition(): Double =
        (outIndex.toDouble() * fromRate.toDouble()) / toRate.toDouble()

    fun process(input: FloatArray): FloatArray {
        if (input.isEmpty()) return FloatArray(0)
        if (fromRate == toRate) return input
        val initialCapacity = ((input.size.toLong() * toRate.toLong()) / fromRate.toLong()).toInt() + 4
        var out = FloatArray(initialCapacity.coerceAtLeast(4))
        var outCount = 0
        for (raw in input) {
            val sample = antiAlias?.processSample(raw.toDouble())?.toFloat() ?: raw
            val globalIndex = totalInput
            var pos = nextOutPosition()
            while (pos < globalIndex.toDouble()) {
                val left = kotlin.math.floor(pos)
                val frac = (pos - left).toFloat()
                if (outCount == out.size) {
                    out = out.copyOf(out.size * 2)
                }
                out[outCount++] = if (left.toLong() >= globalIndex - 1L) {
                    lastSample + (sample - lastSample) * frac
                } else {
                    lastSample
                }
                outIndex++
                pos = nextOutPosition()
            }
            lastSample = sample
            totalInput++
        }
        return if (outCount == out.size) out else out.copyOf(outCount)
    }

    /** Emits any output positions still pending at the very end of the stream. */
    fun flush(): FloatArray {
        if (fromRate == toRate || totalInput == 0L) return FloatArray(0)
        val pending = ArrayList<Float>()
        while (nextOutPosition() < totalInput.toDouble()) {
            pending.add(lastSample)
            outIndex++
        }
        return if (pending.isEmpty()) FloatArray(0) else FloatArray(pending.size) { pending[it] }
    }
}

/**
 * Pure-Kotlin on-device vocal preprocessing DSP for improving TinyASR lyrics alignment.
 *
 * Includes:
 * 1. Mid/Side STFT Wiener center-channel vocal isolation (attenuates panned instruments/reverb)
 * 2. Band-limiting + vocal presence EQ + smooth windowed AGC + soft tanh limiter
 * 3. Formant-band vocal activity detection for accurate fallback placement over instrumental breaks
 */
object VocalAudioPreprocessor {

    private const val FFT_SIZE = 512
    private const val FFT_HOP = 256
    private const val MIN_VOCAL_HZ = 110.0
    private const val ROLLOFF_START_HZ = 6_200.0
    private const val ROLLOFF_END_HZ = 6_500.0

    private val SINE_WINDOW = DoubleArray(FFT_SIZE) { i ->
        sin(PI * (i + 0.5) / FFT_SIZE)
    }

    /**
     * Suppresses wide-panned stereo accompaniment by keeping center-panned energy using a
     * 512-point STFT soft Wiener mask. Falls back to plain `(L + R) * 0.5` for mono or
     * phase-inverted tracks.
     */
    fun isolateCenterVocals(
        left: FloatArray,
        right: FloatArray,
        sampleRate: Int = 16_000
    ): FloatArray {
        val n = minOf(left.size, right.size)
        if (n == 0) return FloatArray(0)

        var midSq = 0.0
        var sideSq = 0.0
        for (i in 0 until n) {
            val l = left[i].toDouble()
            val r = right[i].toDouble()
            val m = 0.5 * (l + r)
            val s = 0.5 * (l - r)
            midSq += m * m
            sideSq += s * s
        }
        val midRms = sqrt(midSq / n)
        val sideRms = sqrt(sideSq / n)
        if (midRms <= 1e-8 || sideRms / midRms < 0.05 || midRms < sideRms * 0.45) {
            return FloatArray(n) { i -> 0.5f * (left[i] + right[i]) }
        }

        val frameCount = if (n <= FFT_SIZE) 1 else ((n - FFT_SIZE + FFT_HOP - 1) / FFT_HOP) + 1
        val paddedLen = (frameCount - 1) * FFT_HOP + FFT_SIZE
        val out = DoubleArray(paddedLen)

        val mRe = DoubleArray(FFT_SIZE)
        val mIm = DoubleArray(FFT_SIZE)
        val sRe = DoubleArray(FFT_SIZE)
        val sIm = DoubleArray(FFT_SIZE)
        val halfBins = FFT_SIZE / 2

        for (frame in 0 until frameCount) {
            val base = frame * FFT_HOP
            for (i in 0 until FFT_SIZE) {
                val idx = base + i
                val l = if (idx < n) left[idx].toDouble() else 0.0
                val r = if (idx < n) right[idx].toDouble() else 0.0
                val w = SINE_WINDOW[i]
                mRe[i] = 0.5 * (l + r) * w
                mIm[i] = 0.0
                sRe[i] = 0.5 * (l - r) * w
                sIm[i] = 0.0
            }

            fft(mRe, mIm, inverse = false)
            fft(sRe, sIm, inverse = false)

            for (k in 0..halfBins) {
                val freq = k.toDouble() * sampleRate / FFT_SIZE
                val gain = when {
                    freq < MIN_VOCAL_HZ || freq > ROLLOFF_END_HZ -> 0.0
                    else -> {
                        val magM2 = mRe[k] * mRe[k] + mIm[k] * mIm[k]
                        val magS2 = sRe[k] * sRe[k] + sIm[k] * sIm[k]
                        val wiener = ((magM2 - 1.25 * magS2) / (magM2 + 1e-10)).coerceIn(0.08, 1.0)
                        val roll = if (freq > ROLLOFF_START_HZ) {
                            ((ROLLOFF_END_HZ - freq) / (ROLLOFF_END_HZ - ROLLOFF_START_HZ)).coerceIn(0.0, 1.0)
                        } else {
                            1.0
                        }
                        wiener * roll
                    }
                }
                mRe[k] *= gain
                mIm[k] *= gain
                if (k in 1 until halfBins) {
                    val mirror = FFT_SIZE - k
                    mRe[mirror] *= gain
                    mIm[mirror] *= gain
                }
            }

            fft(mRe, mIm, inverse = true)

            for (i in 0 until FFT_SIZE) {
                out[base + i] += mRe[i] * SINE_WINDOW[i]
            }
        }

        return FloatArray(n) { i ->
            val v = out[i]
            if (v.isFinite()) v.coerceIn(-1.0, 1.0).toFloat() else 0f
        }
    }

    /**
     * Shapes mono audio for speech/vocal recognition: cuts sub-bass rumble and high-frequency
     * percussion, boosts the vocal presence band, applies smooth windowed AGC, and soft-limits.
     */
    fun enhanceVocalsForAsr(
        mono: FloatArray,
        sampleRate: Int = 16_000,
        aggressive: Boolean = false
    ): FloatArray {
        if (mono.size < 64) return mono.copyOf()

        val hpfHz = if (aggressive) 210.0 else 150.0
        val lpfHz = if (aggressive) 4_200.0 else 6_200.0
        val eqHz = if (aggressive) 2_000.0 else 2_200.0
        val eqGainDb = if (aggressive) 4.5 else 3.0
        val eqQ = if (aggressive) 0.85 else 0.9
        val targetRms = if (aggressive) 0.16 else 0.10
        val maxGain = if (aggressive) 10.0 else 6.0

        val hpf = BiquadFilter.highPass(hpfHz, sampleRate)
        val lpf = BiquadFilter.lowPass(lpfHz, sampleRate)
        val eq = BiquadFilter.peakingEq(eqHz, eqGainDb, sampleRate, eqQ)

        val n = mono.size
        val filtered = DoubleArray(n)
        for (i in 0 until n) {
            val s = eq.processSample(lpf.processSample(hpf.processSample(mono[i].toDouble())))
            filtered[i] = if (s.isFinite()) s else 0.0
        }

        val blockSize = (sampleRate * 0.5).toInt().coerceAtLeast(64)
        val blockCount = (n + blockSize - 1) / blockSize
        val rawGains = DoubleArray(blockCount) { b ->
            val start = b * blockSize
            val end = min(n, start + blockSize)
            var sumSq = 0.0
            for (i in start until end) {
                val v = filtered[i]
                sumSq += v * v
            }
            val rms = sqrt(sumSq / max(1, end - start))
            if (rms > 0.002) (targetRms / rms).coerceIn(0.25, maxGain) else 1.0
        }

        val smoothedGains = DoubleArray(blockCount) { b ->
            val from = max(0, b - 1)
            val to = min(blockCount - 1, b + 1)
            var acc = 0.0
            for (k in from..to) acc += rawGains[k]
            acc / (to - from + 1)
        }

        val out = FloatArray(n)
        for (i in 0 until n) {
            val blockPos = (i.toDouble() + 0.5) / blockSize - 0.5
            val b0 = blockPos.toInt().coerceIn(0, blockCount - 1)
            val b1 = (b0 + 1).coerceIn(0, blockCount - 1)
            val frac = (blockPos - b0).coerceIn(0.0, 1.0)
            val gain = smoothedGains[b0] + (smoothedGains[b1] - smoothedGains[b0]) * frac
            val shaped = 0.95 * tanh((filtered[i] * gain) / 0.95)
            out[i] = if (shaped.isFinite()) shaped.toFloat() else 0f
        }
        return out
    }

    /**
     * Detects likely vocal/singing intervals inside [cleanedPcm] using the 300–3400 Hz formant
     * band energy relative to full-band energy. Useful for placing unrecognized choruses inside
     * singing phrases rather than instrumental breaks.
     */
    fun detectVocalIntervals(
        cleanedPcm: FloatArray,
        sampleRate: Int = 16_000
    ): List<VocalInterval> {
        if (cleanedPcm.size < sampleRate / 2) return emptyList()

        val hpf = BiquadFilter.highPass(300.0, sampleRate)
        val lpf = BiquadFilter.lowPass(3_400.0, sampleRate)
        val hop = (sampleRate / 20).coerceAtLeast(1) // 50ms frames
        val frameCount = cleanedPcm.size / hop
        if (frameCount == 0) return emptyList()

        val vocalRms = DoubleArray(frameCount)
        val fullRms = DoubleArray(frameCount)
        for (f in 0 until frameCount) {
            val start = f * hop
            val end = start + hop
            var vSum = 0.0
            var fSum = 0.0
            for (i in start until end) {
                val full = cleanedPcm[i].toDouble()
                val voc = lpf.processSample(hpf.processSample(full))
                fSum += full * full
                vSum += voc * voc
            }
            fullRms[f] = sqrt(fSum / hop)
            vocalRms[f] = sqrt(vSum / hop)
        }

        val sortedVocal = vocalRms.copyOf().apply { sort() }
        val p20 = percentile(sortedVocal, 0.20)
        val p85 = percentile(sortedVocal, 0.85)
        if (p85 <= 1e-4) return emptyList()

        val threshold = max(p20 * 1.45, p85 * 0.28)
        val active = BooleanArray(frameCount) { f ->
            vocalRms[f] > threshold && vocalRms[f] / (fullRms[f] + 1e-6) >= 0.42
        }

        // Bridge short pauses <= 300ms (6 frames).
        val maxBridgeFrames = 6
        var f = 0
        while (f < frameCount) {
            if (!active[f]) {
                val gapStart = f
                while (f < frameCount && !active[f]) f++
                val gapEnd = f
                if (gapStart > 0 && gapEnd < frameCount && (gapEnd - gapStart) <= maxBridgeFrames) {
                    for (k in gapStart until gapEnd) active[k] = true
                }
            } else {
                f++
            }
        }

        // Collect runs of at least 200ms (4 frames).
        val minRunFrames = 4
        val intervals = ArrayList<VocalInterval>()
        f = 0
        while (f < frameCount) {
            if (!active[f]) {
                f++
                continue
            }
            val startFrame = f
            var energySum = 0.0
            while (f < frameCount && active[f]) {
                energySum += vocalRms[f]
                f++
            }
            val endFrame = f
            val len = endFrame - startFrame
            if (len >= minRunFrames) {
                val startMs = (startFrame.toLong() * hop * 1000L) / sampleRate
                val endMs = (endFrame.toLong() * hop * 1000L) / sampleRate
                intervals.add(VocalInterval(startMs, endMs, energySum / len))
            }
        }
        return intervals
    }

    private fun percentile(sorted: DoubleArray, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val idx = (p.coerceIn(0.0, 1.0) * (sorted.size - 1)).toInt()
        return sorted[idx]
    }

    /** In-place iterative radix-2 Cooley-Tukey FFT. */
    private fun fft(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]
                re[i] = re[j]
                re[j] = tr
                val ti = im[i]
                im[i] = im[j]
                im[j] = ti
            }
        }

        var len = 2
        val sign = if (inverse) 1.0 else -1.0
        while (len <= n) {
            val ang = sign * 2.0 * PI / len
            val wLenRe = cos(ang)
            val wLenIm = sin(ang)
            val half = len shr 1
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + half] * wRe - im[i + k + half] * wIm
                    val vIm = re[i + k + half] * wIm + im[i + k + half] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + half] = uRe - vRe
                    im[i + k + half] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }

        if (inverse) {
            val invN = 1.0 / n
            for (i in 0 until n) {
                re[i] *= invN
                im[i] *= invN
            }
        }
    }
}
