package com.yasinjahantigh.logarhythm.download

import com.yasinjahantigh.logarhythm.data.download.DirectWebDownloader
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyPlaylistClient
import com.yasinjahantigh.logarhythm.domain.download.DownloadPipelineException
import com.yasinjahantigh.logarhythm.feature.download.parseSniffedAudioJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SpotifyAndWebDownloadTest {

    @Test
    fun spotifyPlaylistClient_parsesUrlsUrisAndEmbedHtml() {
        val shareText = "Check out this playlist https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123"
        assertTrue(SpotifyPlaylistClient.isSpotifyPlaylistOrAlbumLink(shareText))
        val extracted = SpotifyPlaylistClient.extractSpotifyUrlOrUri(shareText)
        assertNotNull(extracted)
        assertEquals("playlist" to "37i9dQZF1DXcBWIGoYBM5M", SpotifyPlaylistClient.parseTypeAndId(extracted!!))

        val uri = "spotify:album:4yP0hdKOZPNshxUOjY0cZj"
        assertTrue(SpotifyPlaylistClient.isSpotifyPlaylistOrAlbumLink(uri))
        assertEquals("album" to "4yP0hdKOZPNshxUOjY0cZj", SpotifyPlaylistClient.parseTypeAndId(uri))

        assertFalse(SpotifyPlaylistClient.isSpotifyPlaylistOrAlbumLink("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT"))
        assertNull(SpotifyPlaylistClient.extractSpotifyUrlOrUri("https://example.com/playlist/1234567890123456789012"))

        val fakeEmbedHtml = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">{
              "props": { "pageProps": { "state": { "data": { "entity": {
                "name": "Late Night Persian",
                "subtitle": "Yasin",
                "coverArt": { "sources": [
                  { "url": "https://i.scdn.co/image/small.jpg", "width": 300 },
                  { "url": "https://i.scdn.co/image/large.jpg", "width": 640 }
                ] },
                "trackList": [
                  { "uri": "spotify:track:1111111111111111111111", "title": "Gole Yakh", "subtitle": "Kourosh Yaghmaei", "duration": 312000 },
                  { "uri": "spotify:track:2222222222222222222222", "title": "Taghdir", "subtitle": "Shadmehr Aghili", "duration": 255000 }
                ]
              } } } } }
            }</script>
            </body></html>
        """.trimIndent()

        val parsed = SpotifyPlaylistClient.parseEmbedHtml("playlist", "37i9dQZF1DXcBWIGoYBM5M", fakeEmbedHtml)
        assertNotNull(parsed)
        assertEquals("Late Night Persian", parsed!!.title)
        assertEquals("Yasin", parsed.subtitle)
        assertEquals("https://i.scdn.co/image/large.jpg", parsed.artworkUrl)
        assertEquals(2, parsed.tracks.size)
        assertEquals("1111111111111111111111", parsed.tracks[0].id)
        assertEquals("Gole Yakh", parsed.tracks[0].title)
        assertEquals("Kourosh Yaghmaei", parsed.tracks[0].artist)
        assertEquals(312_000L, parsed.tracks[0].durationMs)
        // Playlist cover must NOT be copied onto tracks lacking track-level artwork
        assertNull(parsed.tracks[0].artworkUrl)
        assertNull(parsed.tracks[1].artworkUrl)

        val albumParsed = SpotifyPlaylistClient.parseEmbedHtml("album", "4yP0hdKOZPNshxUOjY0cZj", fakeEmbedHtml)
        assertNotNull(albumParsed)
        assertEquals("https://i.scdn.co/image/large.jpg", albumParsed!!.tracks[0].artworkUrl)

        val perTrackHtml = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">{
              "props": { "pageProps": { "state": { "data": { "entity": {
                "name": "Mixed Playlist",
                "coverArt": { "sources": [{ "url": "https://i.scdn.co/image/playlist_cover.jpg", "width": 640 }] },
                "trackList": [
                  {
                    "uri": "spotify:track:3333333333333333333333",
                    "title": "Track With Art",
                    "subtitle": "Artist A",
                    "duration": 200000,
                    "albumOfTrack": { "name": "Single", "coverArt": { "sources": [{ "url": "https://i.scdn.co/image/track_own.jpg", "width": 640 }] } }
                  }
                ]
              } } } } }
            }</script>
            </body></html>
        """.trimIndent()
        val perTrackParsed = SpotifyPlaylistClient.parseEmbedHtml("playlist", "37i9dQZF1DXcBWIGoYBM5M", perTrackHtml)
        assertNotNull(perTrackParsed)
        assertEquals("https://i.scdn.co/image/track_own.jpg", perTrackParsed!!.tracks[0].artworkUrl)
    }

    @Test
    fun directWebDownloader_validatesAudioUrlsAndBlocksPrivateAndNonHttpHosts() {
        assertTrue(DirectWebDownloader.isAudioUrl("https://cdn.example.com/songs/track_320.mp3?token=abc"))
        assertTrue(DirectWebDownloader.isAudioUrl("https://dl.example.ir/music/album.flac#play"))
        assertFalse(DirectWebDownloader.isAudioUrl("https://example.com/song.html"))
        assertFalse(DirectWebDownloader.isAudioUrl("file:///sdcard/Music/test.mp3"))
        assertFalse(DirectWebDownloader.isAudioUrl("javascript:alert(1)//.mp3"))

        val blockedUrls = listOf(
            "file:///etc/passwd",
            "javascript:alert(1)",
            "content://media/external/audio/1",
            "http://localhost/track.mp3",
            "http://127.0.0.1/track.mp3",
            "http://192.168.1.5/track.mp3",
            "http://10.0.0.1/track.mp3",
            "http://169.254.169.254/latest/meta-data"
        )
        for (bad in blockedUrls) {
            try {
                DirectWebDownloader.validatePublicHttpUrl(bad)
                fail("Expected private or non-http URL to be blocked: $bad")
            } catch (_: DownloadPipelineException) {
                // expected
            }
        }
    }

    @Test
    fun webMusicBrowser_parsesSniffedAudioJsonAndDetectsBitrateBadges() {
        val raw = """
            "[{\"url\":\"https://dl.music.example/song_320.mp3\",\"text\":\"Download 320\"},{\"url\":\"https://dl.music.example/song.flac\",\"text\":\"Lossless\"},{\"url\":\"javascript:evil.mp3\",\"text\":\"Bad\"}]"
        """.trimIndent()
        val parsed = parseSniffedAudioJson(raw)
        assertEquals(2, parsed.size)
        assertEquals("320 kbps", parsed[0].qualityBadge)
        assertEquals("Download 320", parsed[0].label)
        assertEquals("FLAC", parsed[1].qualityBadge)
    }
}
