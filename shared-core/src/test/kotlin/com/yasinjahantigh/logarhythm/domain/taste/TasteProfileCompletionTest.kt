package com.yasinjahantigh.logarhythm.domain.taste

import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteProfileCompletionTest {

    private val now = 1_700_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun track(id: String) = Track(
        id = id,
        title = "Song $id",
        artist = "Same Artist",
        album = "Same Album",
        durationMs = 200_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "file:///$id",
        genre = "pop"
    )

    private val library = listOf(track("A"), track("B"))

    @Test
    fun `abandoned track is demoted even when it is never marked as a skip`() {
        val events = buildList {
            for (i in 0 until 5) {
                add(PlayEvent(trackId = "A", timestamp = now - i * day, listenedMs = 190_000L))
                // 40% listens: not a skip by the old rule, but clearly abandoned.
                add(PlayEvent(trackId = "B", timestamp = now - i * day, listenedMs = 80_000L))
            }
        }
        val profile = TasteProfile.build(events = events, nowMs = now, library = library)

        val avgA = profile.avgCompletion("A")
        val avgB = profile.avgCompletion("B")
        assertNotNull(avgA)
        assertNotNull(avgB)
        assertTrue(avgA!! > 0.9)
        assertTrue(avgB!! < 0.45)
        assertTrue(profile.completionReliability("A") > 0.0)
        assertTrue(profile.completionReliability("B") < 0.0)
        assertTrue(
            "track heard to the end must outrank the abandoned one",
            profile.tasteMatchScore(library[0]) > profile.tasteMatchScore(library[1])
        )
    }

    @Test
    fun `single play is not enough to judge reliability`() {
        val events = listOf(PlayEvent(trackId = "B", timestamp = now, listenedMs = 40_000L))
        val profile = TasteProfile.build(events = events, nowMs = now, library = library)
        assertTrue(profile.completionReliability("B") == 0.0)
    }
}