package com.yasinjahantigh.logarhythm.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TrackerWavRendererTest {

    @Test
    fun trackerExtensionsAreRecognised() {
        assertTrue(TrackerWavRenderer.isTrackerFile("song.mod"))
        assertTrue(TrackerWavRenderer.isTrackerFile("DEMO.XM"))
        assertTrue(TrackerWavRenderer.isTrackerFile("tracker 2.s3m"))
        assertTrue(TrackerWavRenderer.isTrackerFile("chip.it"))
        assertTrue(!TrackerWavRenderer.isTrackerFile("song.mp3"))
        assertTrue(!TrackerWavRenderer.isTrackerFile(null))
    }

    @Test
    fun minimalProTrackerModuleRendersToAPlayableWav() {
        val wav = File(System.getProperty("java.io.tmpdir"), "tracker-test-${System.nanoTime()}.wav")
        try {
            val rendered = TrackerWavRenderer.render(minimalModFile(), wav)

            assertEquals("Test Module", rendered.title)
            assertTrue("duration should be positive", rendered.durationMs > 0L)
            assertTrue("wav should contain audio", wav.length() > 44L)

            val headerBytes = ByteArray(44)
            java.io.RandomAccessFile(wav, "r").use { it.readFully(headerBytes) }
            val header = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("RIFF", String(header.array(), 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(header.array(), 8, 4, Charsets.US_ASCII))
            assertEquals(1, header.getShort(20).toInt()) // PCM
            assertEquals(2, header.getShort(22).toInt()) // stereo
            assertEquals(44_100, header.getInt(24))
            assertEquals(16, header.getShort(34).toInt()) // bits per sample
            assertEquals((wav.length() - 44).toInt(), header.getInt(40))
        } finally {
            runCatching { wav.delete() }
        }
    }

    @Test
    fun inspectReadsMetadataWithoutRenderingAudio() {
        val info = TrackerWavRenderer.inspect(minimalModFile(), "fallback name")

        assertEquals("Test Module", info?.title)
        assertTrue("duration should be positive", (info?.durationMs ?: 0L) > 0L)
    }

    @Test(expected = Exception::class)
    fun garbageInputFailsInsteadOfHanging() {
        val wav = File(System.getProperty("java.io.tmpdir"), "tracker-bad-${System.nanoTime()}.wav")
        try {
            TrackerWavRenderer.render(ByteArray(64) { 0x7F }, wav)
        } finally {
            runCatching { wav.delete() }
        }
    }

    /** One pattern, four channels, one 128-byte sample: a valid "M.K." ProTracker module. */
    private fun minimalModFile(): ByteArray {
        val patternBytes = 64 * 4 * 4
        val sampleBytes = 128
        val bytes = ByteArray(1084 + patternBytes + sampleBytes)

        "Test Module".toByteArray(Charsets.US_ASCII).copyInto(bytes, 0)

        // Sample 1 header at offset 20: name(22) + lengthWords(2) + finetune(1) + volume(1)
        // + repeatStart(2) + repeatLength(2).
        var offset = 20
        "Sample".toByteArray(Charsets.US_ASCII).copyInto(bytes, offset)
        offset += 22
        bytes[offset++] = 0x00
        bytes[offset++] = 0x40 // 64 words = 128 bytes
        bytes[offset++] = 0x00 // finetune
        bytes[offset++] = 0x40 // volume 64
        bytes[offset++] = 0x00
        bytes[offset++] = 0x00
        bytes[offset++] = 0x00
        bytes[offset] = 0x01

        bytes[950] = 1 // one order entry
        bytes[951] = 0 // restart position
        bytes[952] = 0 // order 0 -> pattern 0
        "M.K.".toByteArray(Charsets.US_ASCII).copyInto(bytes, 1080)

        // Row 0, channel 0: period 428 (C-3), sample 1.
        val cell = 1084
        bytes[cell] = 0x01 // sample high nibble
        bytes[cell + 1] = 0xAC.toByte() // period 0x01AC

        val sampleStart = 1084 + patternBytes
        for (i in 0 until sampleBytes) {
            bytes[sampleStart + i] = if ((i / 8) % 2 == 0) 0x40 else 0xC0.toByte()
        }
        return bytes
    }
}