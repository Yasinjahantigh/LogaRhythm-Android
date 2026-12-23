package com.yasinjahantigh.logarhythm.data.lyrics

import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineLyricsSearchEngineTest {

    @Test
    fun raceProviders_returnsFastConfidentSyncedMatchWithoutWaitingOnSlowFirstProvider() = runBlocking {
        val query = LyricsQuery(title = "Test Song", artist = "Test Artist", durationMs = 180_000L)
        val fastCandidate = LyricsCandidate(
            id = "fast-1",
            trackName = "Test Song",
            artistName = "Test Artist",
            durationMs = 180_000L,
            isSynced = true,
            sourceName = "FastProvider",
            providerId = "fast",
            lyrics = Lyrics(
                lines = listOf(
                    LyricLine(0L, "Line one"),
                    LyricLine(10_000L, "Line two"),
                    LyricLine(20_000L, "Line three")
                ),
                isSynced = true,
                source = "FastProvider"
            )
        )

        var slowWasCancelled = false
        val slowFirst = object : OnlineLyricsSource {
            override val id = "slow"
            override val displayName = "SlowProvider"
            override suspend fun search(query: LyricsQuery): LyricsSearchResult {
                try {
                    delay(5_000L)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    slowWasCancelled = true
                    throw e
                }
                return LyricsSearchResult(status = LyricsSourceStatus.EMPTY)
            }
        }
        val fastSecond = object : OnlineLyricsSource {
            override val id = "fast"
            override val displayName = "FastProvider"
            override suspend fun search(query: LyricsQuery): LyricsSearchResult {
                delay(50L)
                return LyricsSearchResult(
                    status = LyricsSourceStatus.OK,
                    candidates = listOf(fastCandidate)
                )
            }
        }

        val engine = OnlineLyricsSearchEngine(
            circuitBreaker = LyricsCircuitBreaker(),
            providerTimeoutMs = 6_000L,
            totalBudgetMs = 6_000L
        )
        val startMs = System.currentTimeMillis()
        val results = engine.raceProviders(
            providers = listOf(slowFirst, fastSecond),
            query = query,
            stopOnConfidentSynced = true
        )
        val elapsedMs = System.currentTimeMillis() - startMs

        assertEquals(1, results.size)
        assertEquals("fast", results.first().first.id)
        assertTrue("Expected fast return without waiting on slow provider, took ${elapsedMs}ms", elapsedMs < 2_000L)
        assertTrue("Expected slow provider coroutine to be cancelled", slowWasCancelled)
    }
}
