
package com.yasinjahantigh.logarhythm.domain.model
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TinyAsrEngineTest {

    private fun rawBytes(name: String) = ByteArray(64) { it.toByte() }

    @Test
    fun `null native throws with build instructions`() = runBlocking {
        val engine = TinyAsrEngine(binding = null, asrRaw = rawBytes("asr"), vadRaw = rawBytes("vad"))
        val error = try {
            engine.transcribe(FloatArray(320) { 0.1f })
            throw AssertionError("expected NativeEngineUnavailableException")
        } catch (e: NativeEngineUnavailableException) {
            e
        }
        assertTrue(
            "error should carry the build hint",
            error.message.orEmpty().contains("cargo build --release --features c-api")
        )
    }

    @Test
    fun `missing model bytes throw even with native present`() = runBlocking {
        val engine = TinyAsrEngine(
            binding = { _, _, _, _, _, _ -> emptyList() },
            asrRaw = ByteArray(0),
            vadRaw = rawBytes("vad")
        )
        try {
            engine.transcribe(FloatArray(320) { 0.1f })
            throw AssertionError("expected NativeEngineUnavailableException")
        } catch (ignored: NativeEngineUnavailableException) {
            // expected: missing model bytes throw even with native present
        }
    }

    @Test
    fun `segments map to transcript with second-to-ms timing`() = runBlocking {
        val engine = TinyAsrEngine(
            binding = { _, _, _, _, _, onProgress ->
                onProgress(0.5f)
                listOf(
                    NativeSegment("first", 0.0, 0.5),
                    NativeSegment("second", 0.75, 1.25)
                )
            },
            asrRaw = rawBytes("asr"),
            vadRaw = rawBytes("vad")
        )
        val transcript = engine.transcribe(FloatArray(32000) { 0.1f }, "en")
        assertEquals(2, transcript.tokens.size)
        assertEquals("first", transcript.tokens[0].text)
        assertEquals(0L, transcript.tokens[0].startMs)
        assertEquals(500L, transcript.tokens[0].endMs)
        assertEquals(750L, transcript.tokens[1].startMs)
        assertEquals(1250L, transcript.tokens[1].endMs)
        assertEquals("en", transcript.language)
        assertEquals("tinyasr", transcript.engine)
    }

    @Test
    fun `empty pcm short-circuits without calling native`() = runBlocking {
        var calls = 0
        val engine = TinyAsrEngine(
            binding = { _, _, _, _, _, _ -> calls++; emptyList() },
            asrRaw = rawBytes("asr"),
            vadRaw = rawBytes("vad")
        )
        val transcript = engine.transcribe(FloatArray(0))
        assertEquals(0, calls)
        assertEquals(0, transcript.tokens.size)
        assertEquals(0L, transcript.durationMs)
    }

    @Test
    fun `beam below 1 throws`() {
        assertThrows(IllegalArgumentException::class.java) {
            TinyAsrEngine(binding = null, beam = 0)
        }
    }

    @Test
    fun `fromDownloadedFiles gunzips and wires both models`() = runBlocking {
        val raw = ByteArray(128) { 7 }
        val gz = ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { it.write(raw) }
            out.toByteArray()
        }
        val engine = TinyAsrEngine.fromDownloadedFiles(gz, gz, native = { _, _, _, _, _, _ -> emptyList() })
        val transcript = engine.transcribe(FloatArray(160) { 0.1f })
        assertEquals(0, transcript.tokens.size)
    }
}
