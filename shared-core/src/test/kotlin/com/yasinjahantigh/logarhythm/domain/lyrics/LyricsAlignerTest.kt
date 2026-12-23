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

    // --- metadata / headers ---

    @Test
    fun `section headers are removed from the synchronized output`() {
        val lines = listOf("[Verse]", "hello world", "[Chorus]", "again")
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("hello", 1_000L, 1_400L),
                SpeechToken("world", 1_400L, 1_800L),
                SpeechToken("again", 5_000L, 5_400L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 8_000L)
        assertEquals(2, result.matchedLineCount)
        assertEquals(3, result.totalTextTokens)
        assertEquals(listOf("hello world", "again"), result.lines.map { it.originalText })
        val parsed = LrcParser.parse(result.toLrc())
        assertEquals(listOf("hello world", "again"), parsed.lines.map { it.text })
        assertEquals(1_000L, parsed.lines[0].timestampMs)
        assertEquals(5_000L, parsed.lines[1].timestampMs)
    }

    @Test
    fun `website metadata lines are removed before synchronization`() = kotlinx.coroutines.runBlocking {
        val cleaned = LyricsLineClassifier.cleanSourceLines(
            "متن آهنگ «حیف» از زخمی و سوگند\n[قسمت 1: سوگند]\nverse line\n[همخوان: سوگند]\nchorus line"
        )
        assertEquals(listOf("verse line", "chorus line"), cleaned)
    }

    @Test
    fun `parenthesised section labels are headers but backing vocal lyrics are not`() {
        assertTrue(LyricsLineClassifier.isSectionHeader("(Verse 1)"))
        assertTrue(LyricsLineClassifier.isSectionHeader("(Chorus)"))
        assertTrue(LyricsLineClassifier.isSectionHeader("(قسمت 2: زخمی)"))
        assertFalse(LyricsLineClassifier.isSectionHeader("(backing vocal)"))
        assertFalse(LyricsLineClassifier.isSectionHeader("(پل من)"))
    }

    @Test
    fun `english and persian credit lines are removed as metadata`() {
        assertTrue(LyricsLineClassifier.isSourceMetadata("Written by Artist"))
        assertTrue(LyricsLineClassifier.isSourceMetadata("آهنگ: زخمی"))
        assertTrue(LyricsLineClassifier.isSourceMetadata("شعر از شاعر"))
        assertFalse(LyricsLineClassifier.isSourceMetadata("I wrote this song"))
    }

    // --- repeated occurrences / leading-word recovery ---

    @Test
    fun `repeated line uses a weak occurrence for the first chorus and full match for the second`() {
        val lines = listOf(
            "alpha beta gamma delta",
            "one two three four",
            "alpha beta gamma delta"
        )
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("alpha", 10_000L, 10_400L),
                SpeechToken("one", 20_000L, 20_400L),
                SpeechToken("two", 20_400L, 20_800L),
                SpeechToken("three", 20_800L, 21_200L),
                SpeechToken("four", 21_200L, 21_600L),
                SpeechToken("alpha", 40_000L, 40_400L),
                SpeechToken("beta", 40_400L, 40_800L),
                SpeechToken("gamma", 40_800L, 41_200L),
                SpeechToken("delta", 41_200L, 41_600L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 60_000L)
        val parsed = LrcParser.parse(result.toLrc())
        val first = parsed.lines[0].timestampMs
        val second = parsed.lines[2].timestampMs
        assertTrue("first=$first", first in 9_500L..10_500L)
        assertTrue("second=$second", second in 39_500L..40_500L)
        assertTrue(second - first > 20_000L)
        assertEquals(20_000L, parsed.lines[1].timestampMs)
    }

    @Test
    fun `line with missed leading words starts earlier than its first recognised word`() {
        val lines = listOf("one two three four", "last line")
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("two", 21_500L, 21_900L),
                SpeechToken("three", 22_000L, 22_400L),
                SpeechToken("four", 22_500L, 22_900L),
                SpeechToken("last", 40_000L, 40_400L),
                SpeechToken("line", 40_400L, 40_800L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 60_000L)
        val start = result.lines[0].startMs
        assertTrue("start=$start", start != null && start in 20_900L..21_250L)
    }

    @Test
    fun `unrecognised line in a repeated block is timed by the block offset`() {
        val lines = listOf(
            "alpha beta gamma",
            "delta epsilon zeta",
            "alpha beta gamma",
            "delta epsilon zeta"
        )
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("alpha", 10_000L, 10_400L),
                SpeechToken("beta", 10_400L, 10_800L),
                SpeechToken("gamma", 10_800L, 11_200L),
                // First "delta epsilon zeta" is completely misrecognised.
                SpeechToken("unrelated", 16_000L, 16_400L),
                SpeechToken("alpha", 40_000L, 40_400L),
                SpeechToken("beta", 40_400L, 40_800L),
                SpeechToken("gamma", 40_800L, 41_200L),
                SpeechToken("delta", 46_000L, 46_400L),
                SpeechToken("epsilon", 46_400L, 46_800L),
                SpeechToken("zeta", 46_800L, 47_200L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 60_000L)
        val parsed = LrcParser.parse(result.toLrc())
        val inferred = parsed.lines[1].timestampMs
        assertTrue("inferred=$inferred", inferred in 15_500L..16_500L)
    }

    @Test
    fun `completely unrecognised second chorus is placed from the first chorus pattern`() {
        val lines = listOf(
            "verse one",
            "alpha beta",
            "gamma delta",
            "verse two",
            "alpha beta",
            "gamma delta",
            "outro line"
        )
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("verse", 5_000L, 5_400L),
                SpeechToken("one", 5_400L, 5_800L),
                SpeechToken("alpha", 10_000L, 10_400L),
                SpeechToken("beta", 10_400L, 10_800L),
                SpeechToken("gamma", 16_000L, 16_400L),
                SpeechToken("delta", 16_400L, 16_800L),
                SpeechToken("verse", 25_000L, 25_400L),
                SpeechToken("two", 25_400L, 25_800L),
                SpeechToken("outro", 55_000L, 55_400L),
                SpeechToken("line", 55_400L, 55_800L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 60_000L)
        val parsed = LrcParser.parse(result.toLrc())
        val firstChorus = parsed.lines[1].timestampMs
        val secondChorus = parsed.lines[4].timestampMs
        assertTrue("first=$firstChorus", firstChorus in 9_500L..10_500L)
        // The second chorus is not in the transcript at all; its first line is placed from
        // the first chorus pattern anchored to the following verse, not by a uniform stride
        // after the previous line.
        assertTrue("second=$secondChorus", secondChorus in 39_500L..40_500L)
        assertEquals(6_000L, parsed.lines[5].timestampMs - parsed.lines[4].timestampMs)
        assertEquals(55_000L, parsed.lines[6].timestampMs)
    }

    @Test
    fun `phonetic folding matches Persian homophone spelling differences`() {
        assertTrue(LineAwareAligner.tokenSimilarity("قضا", "غزا") >= 0.99)
        assertTrue(LineAwareAligner.tokenSimilarity("سحر", "صهر") >= 0.99)
        // Unrelated Persian words and English tokens keep their normal distance.
        assertTrue(LineAwareAligner.tokenSimilarity("دل", "گل") < 0.45)
        assertEquals(Similarity.score("cat", "cox"), LineAwareAligner.tokenSimilarity("cat", "cox"), 0.0001)
    }

    @Test
    fun `unmatched line is placed from transcript activity inside its anchor gap`() {
        val lines = listOf("first line", "second line", "ab cd", "fourth line", "fifth line")
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("first", 1_000L, 1_400L),
                SpeechToken("line", 1_400L, 1_800L),
                SpeechToken("second", 4_000L, 4_400L),
                SpeechToken("line", 4_400L, 4_800L),
                // "ab cd" is completely misrecognized, but the singer is audible around 8-9.4s.
                SpeechToken("zzzzz", 8_000L, 8_400L),
                SpeechToken("qqqqq", 8_500L, 8_900L),
                SpeechToken("xxxxx", 9_000L, 9_400L),
                SpeechToken("fourth", 14_000L, 14_400L),
                SpeechToken("line", 14_400L, 14_800L),
                SpeechToken("fifth", 18_000L, 18_400L),
                SpeechToken("line", 18_400L, 18_800L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 25_000L)
        val parsed = LrcParser.parse(result.toLrc())
        val middle = parsed.lines[2].timestampMs
        // The old stride interpolation packed this line just before the 14s anchor (~13s).
        assertTrue("middle=$middle", middle in 7_900L..9_600L)
        assertEquals(14_000L, parsed.lines[3].timestampMs)
    }

    @Test
    fun `rich misheard transcript still places all lines without lexical matches`() {
        val lines = listOf("alpha beta", "gamma delta", "epsilon zeta", "eta theta")
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("zzzzz", 4_000L, 4_500L),
                SpeechToken("qqqqq", 7_000L, 7_500L),
                SpeechToken("xxxxx", 10_000L, 10_500L),
                SpeechToken("vvvvv", 13_000L, 13_500L),
                SpeechToken("bbbbb", 16_000L, 16_500L),
                SpeechToken("mmmmm", 19_000L, 19_500L),
                SpeechToken("nnnnn", 22_000L, 22_500L),
                SpeechToken("ppppp", 25_000L, 25_500L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 30_000L)
        assertEquals(4, result.unmatchedLineIndices.size)
        assertTrue(result.lines.all { it.fallbackStartMs != null })
        val parsed = LrcParser.parse(result.toLrc())
        assertEquals(lines, parsed.lines.map { it.text })
        val timestamps = parsed.lines.map { it.timestampMs }
        assertEquals(timestamps.sorted(), timestamps)
        assertTrue("first=${timestamps[0]}", timestamps[0] in 3_500L..5_000L)
        assertTrue("last=${timestamps[3]}", timestamps[3] in 20_500L..26_000L)
    }

    @Test
    fun `completely unrecognised first chorus is placed from the later chorus pattern`() {
        val lines = listOf(
            "intro line",
            "alpha beta",
            "gamma delta",
            "bridge line",
            "alpha beta",
            "gamma delta",
            "outro line"
        )
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("intro", 2_000L, 2_400L),
                SpeechToken("line", 2_400L, 2_800L),
                SpeechToken("bridge", 20_000L, 20_400L),
                SpeechToken("line", 20_400L, 20_800L),
                SpeechToken("alpha", 40_000L, 40_400L),
                SpeechToken("beta", 40_400L, 40_800L),
                SpeechToken("gamma", 46_000L, 46_400L),
                SpeechToken("delta", 46_400L, 46_800L),
                SpeechToken("outro", 55_000L, 55_400L),
                SpeechToken("line", 55_400L, 55_800L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 60_000L)
        val parsed = LrcParser.parse(result.toLrc())
        val firstChorus = parsed.lines[1].timestampMs
        assertTrue("first=$firstChorus", firstChorus in 4_500L..5_500L)
        assertEquals(6_000L, parsed.lines[2].timestampMs - parsed.lines[1].timestampMs)
        assertEquals(20_000L, parsed.lines[3].timestampMs)
    }

    @Test
    fun `explicit inline repeat markers expand and align both occurrences`() {
        val cleaned = LyricsLineClassifier.cleanSourceLines(
            "24 hours\nhello world (x2)\nعاشقتم (2x)\nدل من (۲ بار)\nیاور من (دو بار)"
        )
        assertEquals(
            listOf(
                "24 hours",
                "hello world", "hello world",
                "عاشقتم", "عاشقتم",
                "دل من", "دل من",
                "یاور من", "یاور من"
            ),
            cleaned
        )

        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("hello", 1_000L, 1_400L),
                SpeechToken("world", 1_400L, 1_800L),
                SpeechToken("hello", 5_000L, 5_400L),
                SpeechToken("world", 5_400L, 5_800L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(listOf("hello world (2x)"), transcript, 8_000L)
        assertEquals(2, result.lines.size)
        assertEquals(2, result.matchedLineCount)
        assertEquals(listOf("hello world", "hello world"), result.lines.map { it.originalText })
        assertEquals(1_000L, result.lines[0].startMs)
        assertEquals(5_000L, result.lines[1].startMs)
    }

    @Test
    fun `unwritten repeated chorus stays cohesive and duplicates second occurrence in lrc`() {
        val lines = listOf(
            "intro verse starts here",
            "shine bright tonight",
            "dance under moonlight",
            "final bridge ends now"
        )
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("intro", 1_000L, 1_400L),
                SpeechToken("verse", 1_400L, 1_800L),
                SpeechToken("starts", 1_800L, 2_200L),
                SpeechToken("here", 2_200L, 2_600L),
                // First chorus occurrence
                SpeechToken("shine", 10_000L, 10_400L),
                SpeechToken("bright", 10_400L, 10_800L),
                SpeechToken("tonight", 10_800L, 11_200L),
                SpeechToken("dance", 12_000L, 12_400L),
                SpeechToken("under", 12_400L, 12_800L),
                SpeechToken("moonlight", 12_800L, 13_200L),
                // Second chorus occurrence (not written in lyrics)
                SpeechToken("shine", 20_000L, 20_400L),
                SpeechToken("bright", 20_400L, 20_800L),
                SpeechToken("tonight", 20_800L, 21_200L),
                SpeechToken("dance", 22_000L, 22_400L),
                SpeechToken("under", 22_400L, 22_800L),
                SpeechToken("moonlight", 22_800L, 23_200L),
                // Bridge
                SpeechToken("final", 30_000L, 30_400L),
                SpeechToken("bridge", 30_400L, 30_800L),
                SpeechToken("ends", 30_800L, 31_200L),
                SpeechToken("now", 31_200L, 31_600L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 35_000L)
        assertEquals(6, result.lines.size)
        assertEquals(6, result.matchedLineCount)
        assertEquals(
            listOf(
                "intro verse starts here",
                "shine bright tonight",
                "dance under moonlight",
                "shine bright tonight",
                "dance under moonlight",
                "final bridge ends now"
            ),
            result.lines.map { it.originalText }
        )
        assertEquals(10_000L, result.lines[1].startMs)
        assertEquals(12_000L, result.lines[2].startMs)
        assertEquals(20_000L, result.lines[3].startMs)
        assertEquals(22_000L, result.lines[4].startMs)
        assertEquals(30_000L, result.lines[5].startMs)
    }

    @Test
    fun `persian split compound words and noisy lines align strongly`() {
        val lines = listOf(
            "می‌خواهم با تو بمانم همیشه",
            "یک شب بارانی در خیابان خالی"
        )
        val transcript = SpeechTranscript(
            listOf(
                // TinyASR split "می‌خواهم" into two speech tokens: "می" + "خواهم"
                SpeechToken("می", 1_000L, 1_200L),
                SpeechToken("خواهم", 1_200L, 1_600L),
                SpeechToken("بمانم", 2_000L, 2_500L),
                // Second line has only 2 of 6 words recognized
                SpeechToken("بارانی", 6_000L, 6_500L),
                SpeechToken("خالی", 7_000L, 7_500L)
            ),
            language = "fa"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 10_000L)
        assertEquals(2, result.matchedLineCount)
        assertTrue(result.lines[0].startMs != null && result.lines[0].startMs!! <= 1_100L)
        assertTrue(result.lines[1].startMs != null)
    }

    @Test
    fun `sparse short speech tokens between anchors still place unmatched lines`() {
        val lines = listOf("first anchor", "unheard line one", "unheard line two", "last anchor")
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("first", 1_000L, 1_400L),
                SpeechToken("anchor", 1_400L, 1_800L),
                // Two very short 50ms misrecognized tokens spanning 600ms
                SpeechToken("xx", 5_000L, 5_050L),
                SpeechToken("yy", 5_550L, 5_600L),
                SpeechToken("last", 10_000L, 10_400L),
                SpeechToken("anchor", 10_400L, 10_800L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 12_000L)
        assertNotNullFallback(result.lines[1])
        assertNotNullFallback(result.lines[2])
        assertTrue(result.lines[1].fallbackStartMs!! in 5_000L..5_600L)
        assertTrue(result.lines[2].fallbackStartMs!! in 5_000L..5_600L)
    }

    private fun assertNotNullFallback(line: SyncedLine) {
        assertTrue("Expected fallbackStartMs for '${line.originalText}'", line.fallbackStartMs != null)
    }

    @Test
    fun `curly brace persian headers with semicolons are removed`() {
        val cleaned = LyricsLineClassifier.cleanSourceLines(
            "؛{قسمت ۱: مهراد هیدن}؛\nمثل یه مثال ساده\n؛{همخوان}؛\nلی لی حوضک\n؛{پل: مهرادهیدن}؛\nیکی دور ما دور زد"
        )
        assertEquals(
            listOf("مثل یه مثال ساده", "لی لی حوضک", "یکی دور ما دور زد"),
            cleaned
        )
    }

    @Test
    fun `detectLanguageHint identifies persian english and mixed lyrics`() {
        assertEquals("fa", LyricsTokenizer.detectLanguageHint(listOf("مثل یه مثال ساده مصراع کتاب شعر")))
        assertEquals("en", LyricsTokenizer.detectLanguageHint(listOf("shine bright like a diamond tonight")))
        assertEquals(null, LyricsTokenizer.detectLanguageHint(listOf("من با تو dancing tonight in the rain")))
        assertEquals(null, LyricsTokenizer.detectLanguageHint(listOf("hi")))
    }

    @Test
    fun `pruneCrushedWeakAnchors demotes single-word outlier that crushes neighboring lines`() {
        val lines = listOf(
            "first anchor line",
            "missed line one here",
            "outlier word alpha beta gamma",
            "missed line two here",
            "missed line three here",
            "last anchor line"
        )
        // "outlier" appears right next to "first anchor line" (2.0s), leaving <450ms for
        // "missed line one here", while the true gap between anchors is 10s (plenty of room).
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("first", 1_000L, 1_300L),
                SpeechToken("anchor", 1_300L, 1_600L),
                SpeechToken("line", 1_600L, 1_900L),
                SpeechToken("outlier", 2_000L, 2_300L),
                SpeechToken("last", 12_000L, 12_300L),
                SpeechToken("anchor", 12_300L, 12_600L),
                SpeechToken("line", 12_600L, 12_900L)
            ),
            language = "en"
        )
        val result = LyricsAligner.alignAndBuild(lines, transcript, 15_000L)
        assertNull("Weak crushing anchor should be demoted", result.lines[2].startMs)
        assertTrue(result.lines[0].startMs != null)
        assertTrue(result.lines[5].startMs != null)
    }

    @Test
    fun `vocalIntervals fallback places missed chorus inside singing region instead of instrumental break`() {
        val lines = listOf(
            "verse one ends here",
            "missed chorus line one",
            "missed chorus line two",
            "verse two starts here"
        )
        // Transcript completely missed the chorus between 55s and 83s.
        val transcript = SpeechTranscript(
            listOf(
                SpeechToken("verse", 50_000L, 50_400L),
                SpeechToken("one", 50_400L, 50_800L),
                SpeechToken("ends", 50_800L, 51_200L),
                SpeechToken("here", 51_200L, 51_600L),
                SpeechToken("verse", 83_000L, 83_400L),
                SpeechToken("two", 83_400L, 83_800L),
                SpeechToken("starts", 83_800L, 84_200L),
                SpeechToken("here", 84_200L, 84_600L)
            ),
            language = "en"
        )
        // Vocal activity shows singing at 56s..69s, followed by an instrumental break at 69s..83s.
        val vocalIntervals = listOf(
            com.yasinjahantigh.logarhythm.data.audio.VocalInterval(56_000L, 69_000L, 0.25)
        )
        val result = LyricsAligner.alignAndBuild(
            textLines = lines,
            speechTranscript = transcript,
            songDurationMs = 90_000L,
            vocalIntervals = vocalIntervals
        )
        val parsed = LrcParser.parse(result.toLrc())
        val chorusStart = parsed.lines[1].timestampMs
        val chorusSecond = parsed.lines[2].timestampMs
        assertTrue("chorusStart=$chorusStart should sit in 56s..62s", chorusStart in 56_000L..62_000L)
        assertTrue("chorusSecond=$chorusSecond should sit in 60s..69s", chorusSecond in 60_000L..69_000L)
    }
}
