package com.yasinjahantigh.logarhythm.domain.library

import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class DuplicateFinderTest {
    private fun track(id: String, title: String, artist: String, durationMs: Long) =
        Track(id, title, artist, "Album", durationMs, null, SourceType.LOCAL, "uri:$id", filePath = "/music/$id.mp3")

    @Test
    fun `duration chain does not become a transitive duplicate group`() {
        val groups = DuplicateFinder.find(
            listOf(
                track("1", "Same Song", "Artist", 100_000L),
                track("2", "Same Song", "Artist", 104_000L),
                track("3", "Same Song", "Artist", 108_000L)
            )
        )
        assertEquals(1, groups.size)
        assertEquals(setOf("1", "2"), groups.single().tracks.map { it.id }.toSet())
    }

    @Test
    fun `blank artist does not make two titled tracks duplicates`() {
        val groups = DuplicateFinder.find(
            listOf(
                track("1", "Shared Title", "", 200_000L),
                track("2", "Shared Title", "Different Artist", 201_000L)
            )
        )
        assertEquals(0, groups.size)
    }
}
