package com.yasinjahantigh.logarhythm.download

import com.yasinjahantigh.logarhythm.domain.download.PersonalizedDiscoveryFeed
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalizedDiscoveryFeedTest {

    private fun track(id: String, title: String, artist: String) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        durationMs = 200_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "content://media/$id"
    )

    private fun onlineTrack(id: String, title: String, artist: String, source: DownloadSource) =
        DownloadSearchResult(
            id = id,
            title = title,
            artist = artist,
            source = source,
            url = "https://example.com/$id",
            durationMs = 200_000L,
            thumbnailUrl = null
        )

    @Test
    fun rankLibraryArtists_ordersByListeningFrequencyFirstThenTrackCount() {
        val now = 1_700_000_000_000L
        val tracks = listOf(
            track("1", "Song A", "Shadmehr Aghili"),
            track("2", "Song B", "Shadmehr Aghili"),
            track("3", "Song C", "Shadmehr Aghili"),
            track("4", "Song D", "Reza Pishro"),
            track("5", "Song E", "Unknown Artist")
        )
        // User listened heavily to Reza Pishro even though Shadmehr has more files
        val events = listOf(
            PlayEvent(trackId = "4", timestamp = now - 10_000L, listenedMs = 180_000L, skipped = false),
            PlayEvent(trackId = "4", timestamp = now - 20_000L, listenedMs = 180_000L, skipped = false),
            PlayEvent(trackId = "4", timestamp = now - 30_000L, listenedMs = 180_000L, skipped = false)
        )

        val ranked = PersonalizedDiscoveryFeed.rankLibraryArtists(tracks, events, limit = 5)
        assertEquals(listOf("Reza Pishro", "Shadmehr Aghili"), ranked)
    }

    @Test
    fun buildArtistOrderedFeed_keepsTopArtistFirstAndDeduplicatesAcrossSources() {
        val ranked = listOf("Reza Pishro", "Ebi")
        val candidates = mapOf(
            "Reza Pishro" to listOf(
                onlineTrack("it1", "Separ", "Reza Pishro", DownloadSource.ITUNES),
                onlineTrack("dz1", "Separ", "Reza Pishro", DownloadSource.DEEZER),
                onlineTrack("it2", "Kalafegi", "Reza Pishro", DownloadSource.ITUNES)
            ),
            "Ebi" to listOf(
                onlineTrack("dz2", "Peechack", "Ebi", DownloadSource.DEEZER)
            )
        )

        val feed = PersonalizedDiscoveryFeed.buildArtistOrderedFeed(ranked, candidates, limit = 10)
        assertEquals(3, feed.size)
        assertEquals("Reza Pishro", feed[0].artist)
        assertEquals("Separ", feed[0].title)
        assertEquals("Kalafegi", feed[1].title)
        assertTrue(feed.any { it.artist == "Ebi" && it.title == "Peechack" })
    }
}
