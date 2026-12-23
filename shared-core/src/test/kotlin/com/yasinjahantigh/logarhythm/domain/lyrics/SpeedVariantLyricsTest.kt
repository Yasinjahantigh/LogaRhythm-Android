package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.data.lyrics.LyricsCircuitBreaker
import com.yasinjahantigh.logarhythm.data.lyrics.OnlineLyricsSearchEngine
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedVariantLyricsTest {

    @Test
    fun `strips slowed and reverb suffixes and detects speed variant`() {
        assertTrue(LyricsTextNormalizer.isSpeedVariant("After Dark (Slowed + Reverb)"))
        assertTrue(LyricsTextNormalizer.isSpeedVariant("After Dark - slowed and reverb"))
        assertEquals("After Dark", LyricsTextNormalizer.queryTitle("After Dark (Slowed + Reverb)"))
        assertEquals("After Dark", LyricsTextNormalizer.queryTitle("After Dark - slowed and reverb"))
    }

    @Test
    fun `matches slowed variant even with fan YouTube channel and different duration`() {
        val query = LyricsQuery(
            title = "After Dark (Slowed + Reverb)",
            artist = "VibeChannel",
            durationMs = 310_000L
        )
        val candidate = LyricsCandidate(
            id = "c1",
            trackName = "After Dark",
            artistName = "Mr.Kitty",
            albumName = "Time",
            durationMs = 258_000L,
            isSynced = true,
            sourceName = "LRCLIB",
            providerId = "lrclib",
            lyrics = Lyrics(
                lines = listOf(LyricLine(10_000L, "I see you")),
                isSynced = true
            )
        )
        val score = LyricsMatchScorer.match(query, candidate)
        assertTrue(score.confident)
    }

    @Test
    fun `scales synced lyric timestamps proportionally for slowed track`() {
        val engine = OnlineLyricsSearchEngine(LyricsCircuitBreaker())
        val query = LyricsQuery(title = "Song (Slowed + Reverb)", artist = "Artist", durationMs = 240_000L)
        val candidate = LyricsCandidate(
            id = "c1",
            trackName = "Song",
            artistName = "Artist",
            albumName = "",
            durationMs = 200_000L,
            isSynced = true,
            sourceName = "LRCLIB",
            providerId = "lrclib",
            lyrics = Lyrics(
                lines = listOf(LyricLine(10_000L, "Line 1"), LyricLine(100_000L, "Line 2")),
                isSynced = true
            )
        )
        val scaled = engine.maybeScaleForSpeedVariant(candidate, query)
        assertEquals(12_000L, scaled.lines[0].timestampMs)
        assertEquals(120_000L, scaled.lines[1].timestampMs)
    }
}
