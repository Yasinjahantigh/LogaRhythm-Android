package com.yasinjahantigh.logarhythm.domain.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAlignerTest {

    private fun speech(vararg words: Pair<String, Long>): SpeechTranscript {
        val tokens = words.map { (w, startMs) -> SpeechToken(w, startMs, startMs + 400L) }
        return SpeechTranscript(tokens, language = "en", engine = "test-engine")
    }

    // --- tokenizer ---

    @Test
    fun `tokenize Persian ZWNJ joins compound words into one token`() {
        val tokens = LyricsTokenizer.tokenize("می‌کنم", 0)
        assertEquals(1, tokens.size)
        assertEquals("میکنم", tokens.single().normalized)
    }

    @Test
    fun `tokenize strips harakat and Arabic glyph variants`() {
        val tokens = LyricsTokenizer.tokenize("کِتابَ", 0)
        assertEquals("کتاب", tokens.single().normalized)
        val arabic = LyricsTokenizer.tokenize("أَحَد", 0)
        assertEquals("احد", arabic.single().normalized)
    }

    @Test
    fun `tokenize English keeps apostrophes and splits on punctuation`() {
        val tokens = LyricsTokenizer.tokenize("Don't, stop!", 0)
        assertEquals(listOf("don't", "stop"), tokens.map { it.normalized })
    }

    @Test
    fun `tokenize preserves original spans`() {
        val line = "Hello, Wörld!"
        val tokens = LyricsTokenizer.tokenize(line, 0)
        assertEquals(2, tokens.size)
        assertEquals("Hello", line.substring(tokens[0].originalStart, tokens[0].originalEnd))
        assertEquals("Wörld", line.substring(tokens[1].originalStart, tokens[1].originalEnd))
    }

    @Test
    fun `normalizeToken matches tokenize normalization`() {
        assertEquals(
            LyricsTokenizer.tokenize("می‌کنم", 0).single().normalized,
            LyricsTokenizer.normalizeToken("می‌کنم")
        )
        assertEquals(
            LyricsTokenizer.tokenize("don't stop", 0).first().normalized,
            LyricsTokenizer.normalizeToken("don't")
        )
    }

    // --- alignment: perfect match ---

    @Test
    fun `alignAndBuild matches a clean transcript perfectly`() {
        val lines = listOf("Hello world", "I love this")
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("Hello", 0L, 400L),
                SpeechToken("world", 400L, 800L),
                SpeechToken("I", 1000L, 1200L),
                SpeechToken("love", 1200L, 1800L),
                SpeechToken("this", 1800L, 2200L)
            ),
            language = "en",
            engine = "test-engine"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 3000L, engine = "test-engine")
        assertEquals(2, result.lines.size)
        assertEquals(1.0, result.coverage, 0.001)
        assertEquals(2, result.matchedLineCount)
        assertTrue(result.isSynced)
        assertEquals(0, result.unmatchedLineIndices.size)
        assertEquals(0L, result.lines[0].startMs)
        assertEquals(800L, result.lines[0].endMs)
        assertEquals(1000L, result.lines[1].startMs)
        assertEquals(2200L, result.lines[1].endMs)
        assertEquals(lines.joinToString("\n"), result.plainText)
        assertTrue(result.warnings.isEmpty())
    }

    // --- alignment: repeated chorus ---

    @Test
    fun `alignAndBuild maps a repeated line to distinct occurrences`() {
        val lines = listOf("the chorus", "the chorus")
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("the", 1000L, 1200L),
                SpeechToken("chorus", 1200L, 2000L),
                SpeechToken("the", 9000L, 9200L),
                SpeechToken("chorus", 9200L, 10000L)
            ),
            language = "en",
            engine = "test-engine"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 12000L)
        assertEquals(2, result.matchedLineCount)
        assertTrue(result.lines[0].startMs != null && result.lines[0].startMs!! < 5000L)
        assertTrue(result.lines[1].startMs != null && result.lines[1].startMs!! >= 5000L)
        assertTrue(result.lines[1].endMs!! > result.lines[0].endMs!!)
    }

    // --- alignment: unmatched text ---

    @Test
    fun `alignAndBuild flags lines with missing speech tokens`() {
        val lines = listOf("I have a chorus", "wholly unrelated words")
        val transcript = speech(
            "I" to 0L,
            "have" to 200L,
            "a" to 400L,
            "chorus" to 600L
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 2000L)
        assertEquals(1, result.matchedLineCount)
        assertTrue(result.unmatchedLineIndices.contains(1))
        assertEquals(1.0, result.lines[0].coverage, 0.001)
        assertEquals(0.0, result.lines[1].coverage, 0.001)
        assertTrue(result.lines[1].reviewRequired)
        assertTrue(result.warnings.isNotEmpty())
    }

    // --- alignment: empty transcript ---

    @Test
    fun `alignAndBuild with empty transcript leaves everything unmatched`() {
        val lines = listOf("first", "second")
        val result = LyricsAligner.alignAndBuild(lines, SpeechTranscript(emptyList(), language = "en"), 1000L)
        assertEquals(0.0, result.coverage, 0.001)
        assertEquals(0, result.matchedLineCount)
        assertFalse(result.isSynced)
        assertEquals(2, result.unmatchedLineIndices.size)
        assertEquals("", result.toLrc())
        assertTrue(result.warnings.isNotEmpty())
        assertEquals("first\nsecond", result.plainText)
    }

    // --- alignment: noise-tolerant ---

    @Test
    fun `alignAndBuild tolerates punctuation and case noise from ASR`() {
        val lines = listOf("don't cry, baby")
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("Don't", 0L, 300L),
                SpeechToken("cry", 300L, 600L),
                SpeechToken("baby!", 600L, 1000L)
            ),
            language = "en",
            engine = "test-engine"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 2000L)
        assertEquals(1, result.matchedLineCount)
        assertEquals(0L, result.lines[0].startMs)
        assertEquals(1000L, result.lines[0].endMs)
    }

    // --- LRC round-trip ---

    @Test
    fun `toLrc round-trips through LrcParser`() {
        val lines = listOf("First line", "Second line")
        val transcript = speech(
            "First" to 1000L,
            "line" to 1300L,
            "Second" to 4000L,
            "line" to 4300L
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 6000L)
        val lrc = result.toLrc()
        val parsed = LrcParser.parse(lrc)
        assertTrue(parsed.isSynced)
        assertEquals(2, parsed.lines.size)
        assertEquals("First line", parsed.lines[0].text)
        assertEquals("Second line", parsed.lines[1].text)
        assertEquals(1000L, parsed.lines[0].timestampMs)
        assertEquals(4000L, parsed.lines[1].timestampMs)
    }

    @Test
    fun `toLrc keeps unmatched lines and interpolates only their timestamps`() {
        val lines = listOf("first line", "unmatched middle line", "last line")
        val transcript = speech(
            "first" to 1_000L,
            "line" to 1_300L,
            "last" to 5_000L,
            "line" to 5_300L
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 8_000L)

        assertTrue(result.unmatchedLineIndices.contains(1))
        val parsed = LrcParser.parse(result.toLrc())
        assertEquals(lines, parsed.lines.map { it.text })
        assertEquals(1_000L, parsed.lines[0].timestampMs)
        assertEquals(5_000L, parsed.lines[2].timestampMs)
        assertTrue(parsed.lines[1].timestampMs in 1_001L until 5_000L)
    }

    @Test
    fun `toLrc interpolates leading and trailing unmatched lines without reordering`() {
        val lines = listOf("intro line", "matched line", "outro line")
        val transcript = speech(
            "matched" to 2_000L,
            "line" to 2_300L
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 8_000L)

        assertEquals(listOf(0, 2), result.unmatchedLineIndices)
        val parsed = LrcParser.parse(result.toLrc())
        assertEquals(lines, parsed.lines.map { it.text })
        val timestamps = parsed.lines.map { it.timestampMs }
        assertEquals(timestamps.sorted(), timestamps)
        assertEquals(2_000L, timestamps[1])
        assertTrue(timestamps[0] in 1L until 2_000L)
        assertTrue(timestamps[2] in 2_301L..8_000L)
    }

    @Test
    fun `toLrc keeps trailing unmatched lines ordered when duration is zero`() {
        val lines = listOf("matched line", "trailing line")
        val transcript = speech("matched" to 1_000L, "line" to 1_300L)
        val result = LyricsAligner.alignAndBuild(lines, transcript, 0L)

        val parsed = LrcParser.parse(result.toLrc())
        assertEquals(lines, parsed.lines.map { it.text })
        val timestamps = parsed.lines.map { it.timestampMs }
        assertEquals(timestamps.sorted(), timestamps)
        assertTrue(timestamps[1] >= timestamps[0])
    }

    @Test
    fun `toLrc keeps trailing unmatched lines near the last match instead of stretching to song end`() {
        val lines = listOf("first line", "last line", "extra outro line")
        val transcript = speech(
            "first" to 1_000L,
            "line" to 1_300L,
            "last" to 4_000L,
            "line" to 4_300L
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 180_000L)

        assertEquals(listOf(2), result.unmatchedLineIndices)
        val parsed = LrcParser.parse(result.toLrc())
        assertEquals(lines, parsed.lines.map { it.text })
        val trailing = parsed.lines[2].timestampMs
        // The old interpolation stretched this line into the instrumental outro (~95 s).
        assertTrue("trailing=$trailing", trailing in 4_701L..12_000L)
    }

    @Test
    fun `toLrc uses low-confidence positional hint instead of spreading an unmatched line over a gap`() {
        val lines = listOf("sun", "cat", "moon")
        // "cat" vs "cox" similarity is 0.33: below the 0.45 confidence threshold, above the
        // timing-fallback floor. It was still heard at ~3s between the anchors at 1s and 23s.
        val transcript = speech(
            "sun" to 1_000L,
            "cox" to 3_000L,
            "moon" to 23_000L
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 30_000L)

        assertTrue(result.unmatchedLineIndices.contains(1))
        val parsed = LrcParser.parse(result.toLrc())
        assertEquals(lines, parsed.lines.map { it.text })
        val hinted = parsed.lines[1].timestampMs
        assertTrue("hinted=$hinted", hinted in 2_900L..3_900L)
    }

    @Test
    fun `alignAndBuild matches lyrics concentrated near the end despite uniform timing assumption`() {
        val lines = listOf("book tree", "moon star", "wind fire")
        // Every token is a ~0.5-similarity ASR spelling variant and all are sung in the final
        // seconds of a three-minute track with a long intro. Uniform timing guidance used to
        // outweigh the similarity/delete+insert costs and skip the first line entirely.
        val transcript = speech(
            "bark" to 175_000L,
            "tram" to 175_400L,
            "mean" to 176_000L,
            "stop" to 176_400L,
            "ward" to 177_000L,
            "fade" to 177_400L
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 180_000L)

        assertEquals(3, result.matchedLineCount)
        assertEquals(1.0, result.coverage, 0.001)
        assertEquals(175_000L, result.lines[0].startMs)
        assertEquals(176_000L, result.lines[1].startMs)
        assertEquals(177_000L, result.lines[2].startMs)
    }

    @Test
    fun `toLrc preserves order when matched anchors overlap or arrive out of order`() {
        val result = SyncedLyricsResult(
            lines = listOf(
                SyncedLine(0, "first", 5_000L, 6_000L, 1, 1, 1.0, false),
                SyncedLine(1, "middle unmatched", null, null, 0, 2, 0.0, true),
                SyncedLine(2, "last", 1_000L, 1_500L, 1, 1, 1.0, false)
            ),
            plainText = "first\nmiddle unmatched\nlast",
            totalTextTokens = 4,
            matchedTokenCount = 2,
            totalSpeechTokens = 2,
            unmappedSpeechTokens = 0,
            engine = "test-engine",
            durationMs = 8_000L,
            warnings = emptyList()
        )

        val parsed = LrcParser.parse(result.toLrc())
        assertEquals(listOf("first", "middle unmatched", "last"), parsed.lines.map { it.text })
        val timestamps = parsed.lines.map { it.timestampMs }
        assertEquals(timestamps.sorted(), timestamps)
    }

    @Test
    fun `SpeechTranscript duration uses end of last token not span`() {
        val transcript = SpeechTranscript(
            listOf(SpeechToken("late", 10_000L, 12_500L)),
            language = "en"
        )
        assertEquals(12_500L, transcript.durationMs)
    }

    // --- JSON report ---

    @Test
    fun `toJsonReport is parseable and contains lines and summary`() {
        val lines = listOf("first line", "second line")
        val transcript = speech(
            "first" to 500L,
            "line" to 800L,
            "second" to 2000L,
            "line" to 2300L
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 4000L, engine = "test-engine")
        val json = result.toJsonReport()
        val obj = org.json.JSONObject(json)
        assertEquals("test-engine", obj.getString("engine"))
        assertEquals(4000, obj.getLong("durationMs"))
        assertEquals("first line\nsecond line", obj.getString("plainText"))
        val summary = obj.getJSONObject("summary")
        assertEquals(2, summary.getInt("textLines"))
        assertEquals(2, summary.getInt("matchedLines"))
        assertEquals(0, summary.getInt("unmatchedLines"))
        val arr = obj.getJSONArray("lines")
        assertEquals(2, arr.length())
        assertEquals("first line", arr.getJSONObject(0).getString("text"))
        assertEquals(500L, arr.getJSONObject(0).getLong("startMs"))
    }

    @Test
    fun `toJsonReport escapes quotes backslashes and newlines`() {
        val text = "say \"hi\"\nback\\slash"
        val result = LyricsAligner.alignAndBuild(listOf(text), SpeechTranscript(emptyList(), language = "en"))
        val obj = org.json.JSONObject(result.toJsonReport())
        assertEquals(text, obj.getJSONArray("lines").getJSONObject(0).getString("text"))
    }

    // --- config knob ---

    @Test
    fun `alignAndBuild respects minLineDurationMs when speech span is too short`() {
        val lines = listOf("short line")
        val transcript = SpeechTranscript(listOf(SpeechToken("short", 1000L, 1100L)), language = "en")
        val result = LyricsAligner.alignAndBuild(lines, transcript, 5000L)
        assertEquals(1500L, result.lines[0].endMs)
    }

    @Test
    fun `alignAndBuild treats a line starting beyond the duration as untimed`() {
        val lines = listOf("late line")
        val transcript = SpeechTranscript(listOf(SpeechToken("late", 6000L, 6900L)), language = "en")
        val result = LyricsAligner.alignAndBuild(lines, transcript, 5000L)
        assertNull(result.lines[0].startMs)
        assertTrue(result.warnings.isNotEmpty())
    }
}
