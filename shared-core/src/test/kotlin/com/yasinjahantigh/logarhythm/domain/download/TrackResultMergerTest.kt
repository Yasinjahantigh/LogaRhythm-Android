package com.yasinjahantigh.logarhythm.domain.download

import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackResultMergerTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        source: DownloadSource,
        thumb: String? = null,
        durationMs: Long = 0L,
        ready: Boolean = false,
        album: String = ""
    ) = DownloadSearchResult(
        id = id,
        title = title,
        artist = artist,
        source = source,
        url = "https://example.com/$id",
        durationMs = durationMs,
        thumbnailUrl = thumb,
        kind = DownloadResultKind.TRACK,
        album = album,
        hasReadyAudio = ready
    )

    @Test
    fun `merges duplicate tracks across sources and keeps richest metadata`() {
        val deezer = track(
            id = "dz1",
            title = "Blinding Lights",
            artist = "The Weeknd",
            source = DownloadSource.DEEZER,
            thumb = "https://cdn.deezer.com/cover.jpg",
            durationMs = 200_000L,
            ready = false,
            album = "After Hours"
        )
        val persian = track(
            id = "pw1",
            title = "Blinding Lights (320kbps)",
            artist = "The Weeknd",
            source = DownloadSource.PERSIAN_WEB,
            thumb = null,
            ready = true
        )
        val merged = TrackResultMerger.mergeTrackResults(
            listOf(deezer, persian),
            sourcePriority = mapOf(DownloadSource.DEEZER to 0, DownloadSource.PERSIAN_WEB to 4)
        )
        assertEquals(1, merged.size)
        assertEquals("dz1", merged.first().id)
        assertEquals("https://cdn.deezer.com/cover.jpg", merged.first().thumbnailUrl)
        assertEquals("After Hours", merged.first().album)
        assertEquals(200_000L, merged.first().durationMs)
    }

    @Test
    fun `keeps distinct tracks and non-track results untouched`() {
        val t1 = track("1", "Song A", "Artist One", DownloadSource.DEEZER)
        val t2 = track("2", "Song B", "Artist One", DownloadSource.DEEZER)
        val album = DownloadSearchResult(
            id = "alb1",
            title = "Song A",
            artist = "Artist One",
            source = DownloadSource.DEEZER,
            url = "https://example.com/alb1",
            durationMs = 0L,
            thumbnailUrl = null,
            kind = DownloadResultKind.ALBUM
        )
        val merged = TrackResultMerger.mergeTrackResults(listOf(t1, t2, album))
        assertEquals(3, merged.size)
    }
}
