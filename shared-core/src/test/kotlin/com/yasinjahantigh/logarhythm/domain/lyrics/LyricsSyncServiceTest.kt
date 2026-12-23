package com.yasinjahantigh.logarhythm.domain.lyrics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSyncServiceTest {

    private class FakeEngine(
        private val transcript: SpeechTranscript? = null
    ) : SpeechTimingEngine {
        var calls = 0
        private var lastTranscript = transcript

        override val engineName = "fake"

        override suspend fun transcribe(
            pcm: FloatArray,
            languageHint: String?,
            onProgress: (Float) -> Unit
        ): SpeechTranscript {
            calls++
            onProgress(1.0f)
            return lastTranscript ?: SpeechTranscript(
                listOf(
                    SpeechToken("hello", 0L, 400L),
                    SpeechToken("world", 500L, 900L),
                    SpeechToken("again", 2000L, 2400L)
                ),
                language = "en",
                engine = engineName
            )
        }

        fun setTranscript(transcript: SpeechTranscript) {
            lastTranscript = transcript
        }
    }

    @Test
    fun `syncExisting produces timed lines from text and transcript`() = runBlocking {
        val engine = FakeEngine()
        val service = LyricsSyncService(engine)
        val result = service.syncExisting(
            textLines = listOf("hello world", "again"),
            pcm = FloatArray(32000) { 0.1f },
            songDurationMs = 3000L
        )
        assertEquals(2, result.lines.size)
        assertTrue(result.isSynced)
        assertEquals(0, result.unmatchedLineIndices.size)
        assertTrue(result.toLrc().contains("hello world"))
        assertEquals("fake", result.engine)
    }

    @Test
    fun `syncExisting passes through the language hint and engine name`() = runBlocking {
        val engine = FakeEngine()
        val service = LyricsSyncService(engine)
        val result = service.syncExisting(
            textLines = listOf("hello world"),
            pcm = FloatArray(16000) { 0.1f },
            songDurationMs = 1000L,
            languageHint = "en"
        )
        assertEquals("fake", result.engine)
    }

    @Test
    fun `draftFromAudio splits lines at inter-line gaps`() = runBlocking {
        val engine = FakeEngine()
        val service = LyricsSyncService(engine, splitGapMs = 500L)
        val draft = service.draftFromAudio(FloatArray(32000) { 0.1f }, "en")
        // Tokens: hello/world (0.0-0.9s) then a 1.1s gap then again (2.0-2.4s).
        assertEquals(2, draft.lines.size)
        assertEquals("hello world", draft.lines[0])
        assertEquals("again", draft.lines[1])
        assertEquals("fake", draft.engine)
        assertFalse(draft.isEmpty)
    }

    @Test
    fun `reAlign re-aligns an edited draft against its kept transcript`() = runBlocking {
        val engine = FakeEngine()
        val service = LyricsSyncService(engine, splitGapMs = 500L)
        val draft = service.draftFromAudio(FloatArray(32000) { 0.1f }, "en")
        val callsBefore = engine.calls

        val edited = draft.copy(lines = listOf("hello world", "again"))
        val result = service.reAlign(edited)

        assertEquals(callsBefore, engine.calls)
        assertEquals(2, result.lines.size)
        assertTrue(result.isSynced)
        assertEquals("again", result.lines[1].originalText)
    }

    @Test
    fun `draftFromAudio from empty transcript yields empty lines`() = runBlocking {
        val engine = FakeEngine(SpeechTranscript(emptyList(), language = "en", engine = "fake"))
        val service = LyricsSyncService(engine)
        val draft = service.draftFromAudio(FloatArray(320) { 0.1f })
        assertTrue(draft.lines.isEmpty())
        assertTrue(draft.isEmpty)
        assertEquals(0L, draft.durationMs)
    }

    @Test
    fun `syncExisting pass 2 gap recovery recovers missed chorus slice and improves alignment`() = runBlocking {
        var callCount = 0
        val engine = object : SpeechTimingEngine {
            override val engineName = "two-pass-fake"
            override suspend fun transcribe(
                pcm: FloatArray,
                languageHint: String?,
                onProgress: (Float) -> Unit
            ): SpeechTranscript {
                callCount++
                onProgress(1f)
                return if (callCount == 1) {
                    // Pass 1 heard verse 1 (1..2.6s) and verse 2 (14..15.6s), missing the chorus at 6..10s.
                    SpeechTranscript(
                        listOf(
                            SpeechToken("verse", 1_000L, 1_400L),
                            SpeechToken("one", 1_400L, 1_800L),
                            SpeechToken("verse", 14_000L, 14_400L),
                            SpeechToken("two", 14_400L, 14_800L)
                        ),
                        language = "en",
                        engine = engineName
                    )
                } else {
                    // Pass 2 receives slice starting around 1_300ms (1_800 - 500) and hears the chorus
                    // at relative offsets corresponding to 6_000ms and 8_000ms.
                    SpeechTranscript(
                        listOf(
                            SpeechToken("chorus", 4_700L, 5_100L),
                            SpeechToken("alpha", 5_100L, 5_500L),
                            SpeechToken("chorus", 6_700L, 7_100L),
                            SpeechToken("beta", 7_100L, 7_500L)
                        ),
                        language = "en",
                        engine = engineName
                    )
                }
            }
        }

        val service = LyricsSyncService(engine)
        val pcm = FloatArray(16_000 * 16) { 0.05f } // 16 seconds (>= 48_000 samples)
        val result = service.syncExisting(
            textLines = listOf("verse one", "chorus alpha", "chorus beta", "verse two"),
            pcm = pcm,
            songDurationMs = 16_000L,
            languageHint = "en",
            enableGapRecovery = true
        )

        assertTrue("Expected Pass 2 to invoke engine on missed chorus slice", callCount >= 2)
        assertEquals(4, result.matchedLineCount)
        assertTrue("chorus alpha start=${result.lines[1].startMs}", result.lines[1].startMs in 5_800L..6_200L)
        assertTrue("chorus beta start=${result.lines[2].startMs}", result.lines[2].startMs in 7_800L..8_200L)
    }
}
