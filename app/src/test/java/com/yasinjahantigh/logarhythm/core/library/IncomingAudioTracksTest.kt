package com.yasinjahantigh.logarhythm.core.library

import com.yasinjahantigh.logarhythm.domain.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Test

class IncomingAudioTracksTest {

    @Test
    fun mediaStoreRowKeepsTheLibraryIdShape() {
        val track = IncomingAudioTracks.build(
            uri = "content://media/external/audio/media/42",
            mediaStoreId = 42L,
            rawTitle = "Tehran",
            rawArtist = "  Sogand  ",
            rawAlbum = " Tehran Album ",
            displayName = "whatever.mp3",
            durationMs = 210_000L,
            artworkUri = "content://media/external/audio/media/42",
            unknownTitle = "Unknown track"
        )

        assertEquals("local:42", track.id)
        assertEquals("Tehran", track.title)
        assertEquals("Sogand", track.artist)
        assertEquals("Tehran Album", track.album)
        assertEquals(210_000L, track.durationMs)
        assertEquals(SourceType.LOCAL, track.sourceType)
        assertEquals("content://media/external/audio/media/42", track.uri)
    }

    @Test
    fun foreignUriUsesFileIdAndFileNameWithoutExtension() {
        val track = IncomingAudioTracks.build(
            uri = "content://com.telegram.messenger.provider/media/voice/xyz",
            mediaStoreId = null,
            rawTitle = null,
            rawArtist = null,
            rawAlbum = null,
            displayName = "My Song.flac",
            durationMs = 1_000L,
            artworkUri = null,
            unknownTitle = "Unknown track"
        )

        assertEquals("file:content://com.telegram.messenger.provider/media/voice/xyz", track.id)
        assertEquals("My Song", track.title)
        assertEquals("", track.artist)
        assertEquals(SourceType.LOCAL, track.sourceType)
    }

    @Test
    fun blankMetadataFallsBackToTheUnknownTitle() {
        val track = IncomingAudioTracks.build(
            uri = "file:///storage/emulated/0/Download/audio.bin",
            mediaStoreId = null,
            rawTitle = "   ",
            rawArtist = " ",
            rawAlbum = null,
            displayName = null,
            durationMs = 0L,
            artworkUri = null,
            unknownTitle = "Unknown track"
        )

        assertEquals("Unknown track", track.title)
        assertEquals("file:file:///storage/emulated/0/Download/audio.bin", track.id)
    }

    @Test
    fun nonPositiveDurationIsClampedToZero() {
        val track = IncomingAudioTracks.build(
            uri = "content://media/external/audio/media/7",
            mediaStoreId = 7L,
            rawTitle = "Song",
            rawArtist = "Artist",
            rawAlbum = "Album",
            displayName = null,
            durationMs = -12_000L,
            artworkUri = null,
            unknownTitle = "Unknown track"
        )

        assertEquals(0L, track.durationMs)
    }

    @Test
    fun zeroMediaStoreIdIsNotTreatedAsALibraryRow() {
        val track = IncomingAudioTracks.build(
            uri = "content://example/audio/1",
            mediaStoreId = 0L,
            rawTitle = "Song",
            rawArtist = "Artist",
            rawAlbum = "Album",
            displayName = null,
            durationMs = 10L,
            artworkUri = null,
            unknownTitle = "Unknown track"
        )

        assertEquals("file:content://example/audio/1", track.id)
    }
}