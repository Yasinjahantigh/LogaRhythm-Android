package com.yasinjahantigh.logarhythm.domain.reco

import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CohortRankerTest {

    private fun track(id: String, artist: String, title: String) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "",
        durationMs = 200_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "file:///$id"
    )

    private val library = listOf(
        track("1", "Artist A", "First"),
        track("2", "Artist B", "Second"),
        track("3", "Artist C", "Third"),
        track("4", "Artist D", "Fourth")
    )

    @Test
    fun `seed keys follow the most recent completed listens`() {
        val now = 1_700_000_000_000L
        val events = listOf(
            PlayEvent(trackId = "1", timestamp = now - 60_000, listenedMs = 180_000),
            PlayEvent(trackId = "2", timestamp = now - 30_000, listenedMs = 180_000),
            PlayEvent(trackId = "3", timestamp = now - 10_000, listenedMs = 4_000, skipped = true)
        )
        val seeds = CohortRanker.seedKeys(events, library, limit = 2)
        assertEquals(2, seeds.size)
        assertTrue(seeds[0].endsWith("second"))
        assertTrue(seeds[1].endsWith("first"))
    }

    @Test
    fun `cohort edge lifts a later track without replacing the local order`() {
        val seed = "rk:artist a::first"
        val signals = CohortSignals(
            version = "v1",
            items = mapOf(seed to listOf(CohortNeighbor("rk:artist d::fourth", 1.0)))
        )
        val reranked = CohortRanker.rerank(library, listOf(seed), signals)
        val fourthIndex = reranked.indexOfFirst { it.id == "4" }
        assertTrue("expected the cohort track to move up from index 3", fourthIndex in 0..2)
        assertEquals(4, reranked.size)
    }

    @Test
    fun `empty signals never reorder anything`() {
        val original = library
        assertEquals(original, CohortRanker.rerank(original, listOf("rk:a::b"), CohortSignals.EMPTY))
    }

    @Test
    fun `artist boost is zero without a bundle`() {
        assertEquals(0.0, CohortRanker.cohortArtistBoost("Artist A", CohortSignals.EMPTY), 0.0001)
    }
}