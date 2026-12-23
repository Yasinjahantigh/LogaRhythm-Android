package com.yasinjahantigh.logarhythm.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class VocalAudioPreprocessorTest {

    private fun rms(samples: FloatArray, from: Int = 0, to: Int = samples.size): Double {
        if (to <= from) return 0.0
        var sum = 0.0
        for (i in from until to) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / (to - from))
    }

    @Test
    fun `isolateCenterVocals preserves center vocal while attenuating panned side tone`() {
        val sr = 16_000
        val n = sr // 1 second
        val left = FloatArray(n)
        val right = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val vocal = 0.4 * sin(2.0 * PI * 1_000.0 * t) // center-panned
            val guitar = 0.4 * sin(2.0 * PI * 2_500.0 * t) // hard-panned opposite phase (side only)
            left[i] = (vocal + guitar).toFloat()
            right[i] = (vocal - guitar).toFloat()
        }

        val isolated = VocalAudioPreprocessor.isolateCenterVocals(left, right, sr)
        // Measure only the steady middle region to avoid edge window fade-in/out.
        val vocalBand = BiquadFilter.highPass(600.0, sr).process(
            BiquadFilter.lowPass(1_500.0, sr).process(isolated)
        )
        val sideBand = BiquadFilter.highPass(2_200.0, sr).process(
            BiquadFilter.lowPass(2_800.0, sr).process(isolated)
        )
        val vocalRms = rms(vocalBand, 2_000, n - 2_000)
        val sideRms = rms(sideBand, 2_000, n - 2_000)
        assertTrue("vocalRms=$vocalRms should remain strong", vocalRms > 0.20)
        assertTrue("sideRms=$sideRms should be heavily attenuated relative to vocalRms=$vocalRms", sideRms < vocalRms * 0.25)

        // Compare against pure side-only test (hard-panned 2500Hz mixed with 1000Hz center).
        val monoFallback = FloatArray(n) { i -> 0.5f * (left[i] + right[i]) }
        assertEquals(monoFallback.size, isolated.size)
    }

    @Test
    fun `isolateCenterVocals passes mono tracks through unchanged`() {
        val sr = 16_000
        val mono = FloatArray(sr / 2) { i ->
            (0.3 * sin(2.0 * PI * 500.0 * i / sr)).toFloat()
        }
        val out = VocalAudioPreprocessor.isolateCenterVocals(mono, mono.copyOf(), sr)
        assertEquals(mono.size, out.size)
        for (i in mono.indices) {
            assertEquals(mono[i], out[i], 1e-6f)
        }
    }

    @Test
    fun `enhanceVocalsForAsr attenuates 60 Hz sub-bass and preserves 1000 Hz vocal tone`() {
        val sr = 16_000
        val n = sr // 1 second
        val mixed = FloatArray(n) { i ->
            val t = i.toDouble() / sr
            (0.5 * sin(2.0 * PI * 60.0 * t) + 0.5 * sin(2.0 * PI * 1_000.0 * t)).toFloat()
        }

        val cleaned = VocalAudioPreprocessor.enhanceVocalsForAsr(mixed, sr, aggressive = false)
        val bassBand = BiquadFilter.lowPass(100.0, sr).process(cleaned)
        val vocalBand = BiquadFilter.highPass(600.0, sr).process(
            BiquadFilter.lowPass(1_500.0, sr).process(cleaned)
        )

        val bassRms = rms(bassBand, 2_000, n - 2_000)
        val vocalRms = rms(vocalBand, 2_000, n - 2_000)
        assertTrue("bassRms=$bassRms should be much lower than vocalRms=$vocalRms", bassRms < vocalRms * 0.35)
        assertTrue("all output samples must be finite", cleaned.all { it.isFinite() })
    }

    @Test
    fun `enhanceVocalsForAsr handles constant DC input without NaN`() {
        val dc = FloatArray(320) { 0.1f }
        val out = VocalAudioPreprocessor.enhanceVocalsForAsr(dc, 16_000)
        assertEquals(dc.size, out.size)
        assertTrue(out.all { it.isFinite() })
    }

    @Test
    fun `AntiAliasedStreamingResampler matches exact 44100 to 16000 length across chunks and rejects 14 kHz aliasing`() {
        val fromRate = 44_100
        val toRate = 16_000
        val n = fromRate // 1 second
        val highFreq = FloatArray(n) { i ->
            (0.5 * sin(2.0 * PI * 14_000.0 * i / fromRate)).toFloat()
        }

        val resampler = AntiAliasedStreamingResampler(fromRate, toRate)
        val chunks = ArrayList<FloatArray>()
        var offset = 0
        val chunkSize = 1_024
        while (offset < n) {
            val end = minOf(n, offset + chunkSize)
            chunks.add(resampler.process(highFreq.copyOfRange(offset, end)))
            offset = end
        }
        chunks.add(resampler.flush())

        val totalLen = chunks.sumOf { it.size }
        assertEquals(16_000, totalLen)

        val combined = FloatArray(totalLen)
        var pos = 0
        for (c in chunks) {
            System.arraycopy(c, 0, combined, pos, c.size)
            pos += c.size
        }
        val aliasedRms = rms(combined, 1_000, combined.size - 1_000)
        assertTrue("14 kHz tone should be strongly attenuated before downsampling, rms=$aliasedRms", aliasedRms < 0.15)
    }

    @Test
    fun `detectVocalIntervals separates singing interval from silence and sub-bass instrumental`() {
        val sr = 16_000
        val total = sr * 6 // 6 seconds
        val pcm = FloatArray(total)
        // 0..2s: sub-bass instrumental (80 Hz)
        for (i in 0 until sr * 2) {
            pcm[i] = (0.5 * sin(2.0 * PI * 80.0 * i / sr)).toFloat()
        }
        // 2..4s: active vocal formant band (900 Hz)
        for (i in sr * 2 until sr * 4) {
            pcm[i] = (0.5 * sin(2.0 * PI * 900.0 * i / sr)).toFloat()
        }
        // 4..6s: silence (zeros)

        val intervals = VocalAudioPreprocessor.detectVocalIntervals(pcm, sr)
        assertTrue("Expected at least one vocal interval, got $intervals", intervals.isNotEmpty())
        val main = intervals.maxByOrNull { it.endMs - it.startMs }!!
        assertTrue("startMs=${main.startMs} should be near 2000ms", main.startMs in 1_850L..2_200L)
        assertTrue("endMs=${main.endMs} should be near 4000ms", main.endMs in 3_800L..4_150L)
    }
}
