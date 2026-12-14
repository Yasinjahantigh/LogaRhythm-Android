package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.domain.model.NativeEngineUnavailableException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSyncServiceForReAlignTest {

    private val transcript = SpeechTranscript(
        listOf(
            SpeechToken("hello", 0L, 400L),
            SpeechToken("world", 500L, 900L),
            SpeechToken("again", 2000L, 2400L)
        ),
        language = "en",
        engine = "fake"
    )

    @Test
    fun `forReAlign re-aligns a draft without an engine`() {
        val service = LyricsSyncService.forReAlign()
        val draft = LyricsDraft(
            lines = listOf("hello world", "again"),
            transcript = transcript,
            language = "en",
            engine = "fake",
            durationMs = 3000L
        )

        val result = service.reAlign(draft)

        assertEquals(2, result.lines.size)
        assertTrue(result.isSynced)
        assertEquals("again", result.lines[1].originalText)
        assertEquals("fake", result.engine)
    }

    @Test
    fun `forReAlign rejects the engine-backed operations`() {
        val service = LyricsSyncService.forReAlign()

        assertThrows(NativeEngineUnavailableException::class.java) {
            kotlinx.coroutines.runBlocking {
                service.syncExisting(listOf("hello"), FloatArray(16) { 0.1f }, 1000L)
            }
        }
        assertThrows(NativeEngineUnavailableException::class.java) {
            kotlinx.coroutines.runBlocking {
                service.draftFromAudio(FloatArray(16) { 0.1f })
            }
        }
    }
}
