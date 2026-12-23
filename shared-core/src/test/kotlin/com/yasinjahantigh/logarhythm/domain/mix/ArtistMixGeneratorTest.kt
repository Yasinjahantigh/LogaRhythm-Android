package com.yasinjahantigh.logarhythm.domain.mix

import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistMixGeneratorTest {

    private fun makeTrack(
        id: String,
        artist: String,
        genre: String = "Pop",
        title: String = "Track $id"
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        durationMs = 180_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "content://media/$id",
        genre = genre
    )

    @Test
    fun `generates This Is mix for artist with at least 4 tracks ranked by plays and favorites`() {
        val tracks = listOf(
            makeTrack("1", "Artist A"),
            makeTrack("2", "Artist A"),
            makeTrack("3", "Artist A"),
            makeTrack("4", "Artist A"),
            makeTrack("5", "Artist B")
        )
        val events = listOf(
            PlayEvent(trackId = "3", timestamp = 1000L, listenedMs = 180_000L, skipped = false),
            PlayEvent(trackId = "3", timestamp = 2000L, listenedMs = 180_000L, skipped = false)
        )
        val mixes = ArtistMixGenerator.generateThisIsMixes(tracks, events, favoriteIds = setOf("2"))
        assertEquals(1, mixes.size)
        assertEquals(ArtistMixKind.THIS_IS, mixes.first().kind)
        assertEquals("Artist A", mixes.first().artistName)
        assertEquals(4, mixes.first().tracks.size)
        assertTrue(mixes.first().tracks.first().id in setOf("2", "3"))
    }

    @Test
    fun `generates Artist Radio combining anchor artist and same-genre or co-listened artists`() {
        val tracks = listOf(
            makeTrack("a1", "Artist A", genre = "Rock"),
            makeTrack("a2", "Artist A", genre = "Rock"),
            makeTrack("a3", "Artist A", genre = "Rock"),
            makeTrack("b1", "Artist B", genre = "Rock"),
            makeTrack("b2", "Artist B", genre = "Rock"),
            makeTrack("c1", "Artist C", genre = "Pop")
        )
        val events = listOf(
            PlayEvent(trackId = "a1", timestamp = 1000L, listenedMs = 180_000L),
            PlayEvent(trackId = "c1", timestamp = 2000L, listenedMs = 180_000L)
        )
        val radio = ArtistMixGenerator.generateArtistRadio("Artist A", tracks, events, emptySet())
        assertNotNull(radio)
        assertEquals(ArtistMixKind.RADIO, radio!!.kind)
        assertTrue(radio.tracks.any { it.artist == "Artist A" })
        assertTrue(radio.tracks.any { it.artist == "Artist B" })
        assertTrue(radio.subtitleArtists.isNotEmpty())
    }
}
