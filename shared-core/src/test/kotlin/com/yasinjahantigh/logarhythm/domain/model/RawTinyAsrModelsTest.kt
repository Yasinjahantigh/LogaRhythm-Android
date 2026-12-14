package com.yasinjahantigh.logarhythm.domain.model

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RawTinyAsrModelsTest {

    private fun gzip(raw: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(raw) }
        return out.toByteArray()
    }

    @Test
    fun `gunzip round-trips gzipped bytes`() {
        val raw = ByteArray(4096) { (it % 256).toByte() }
        assertArrayEquals(raw, RawTinyAsrModels.gunzip(gzip(raw), "test"))
    }

    @Test
    fun `uncompress gunzips both models`() {
        val asr = ByteArray(1024) { 1 }
        val vad = ByteArray(512) { 2 }
        val raw = RawTinyAsrModels.uncompress(gzip(asr), gzip(vad))
        assertArrayEquals(asr, raw.asr)
        assertArrayEquals(vad, raw.vad)
        assertEquals(asr.size + vad.size, raw.totalBytes)
    }

    @Test
    fun `corrupt bytes throw IllegalArgumentException`() {
        assertThrows(IllegalArgumentException::class.java) {
            RawTinyAsrModels.gunzip(byteArrayOf(1, 2, 3, 4, 5), "asr")
        }
    }

    @Test
    fun `empty bytes throw IllegalArgumentException`() {
        assertThrows(IllegalArgumentException::class.java) {
            RawTinyAsrModels.gunzip(ByteArray(0), "asr")
        }
    }
}
