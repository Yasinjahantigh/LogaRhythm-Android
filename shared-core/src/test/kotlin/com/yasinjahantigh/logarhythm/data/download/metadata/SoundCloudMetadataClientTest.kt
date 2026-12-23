package com.yasinjahantigh.logarhythm.data.download.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SoundCloudMetadataClientTest {

    @Test
    fun `upgrades SoundCloud artwork urls to t500x500 https`() {
        assertEquals(
            "https://i1.sndcdn.com/artworks-abc-t500x500.jpg",
            SoundCloudMetadataClient.upgradeArtworkUrl("http://i1.sndcdn.com/artworks-abc-large.jpg")
        )
    }

    @Test
    fun `parses oEmbed json stripping trailing by author`() {
        val json = """
            {
              "title": "Midnight City (Slowed) by WaveMaker",
              "author_name": "WaveMaker",
              "thumbnail_url": "https://i1.sndcdn.com/artworks-xyz-t300x300.jpg"
            }
        """.trimIndent()
        val meta = SoundCloudMetadataClient.parseOEmbedJson(json, "https://soundcloud.com/wavemaker/midnight")
        assertNotNull(meta)
        assertEquals("Midnight City (Slowed)", meta!!.title)
        assertEquals("WaveMaker", meta.artist)
        assertEquals("https://i1.sndcdn.com/artworks-xyz-t500x500.jpg", meta.artworkUrl)
    }

    @Test
    fun `parses search tracks json`() {
        val json = """
            {
              "collection": [
                {
                  "title": "Tehran Nights",
                  "genre": "Hip-Hop",
                  "duration": 215000,
                  "artwork_url": "https://i1.sndcdn.com/artworks-123-large.jpg",
                  "permalink_url": "https://soundcloud.com/user/tehran-nights",
                  "user": { "username": "PersianProducer" }
                }
              ]
            }
        """.trimIndent()
        val list = SoundCloudMetadataClient.parseSearchJson(json)
        assertEquals(1, list.size)
        assertEquals("Tehran Nights", list[0].title)
        assertEquals("PersianProducer", list[0].artist)
        assertEquals("Hip-Hop", list[0].genre)
        assertEquals(215_000L, list[0].durationMs)
        assertEquals("https://i1.sndcdn.com/artworks-123-t500x500.jpg", list[0].artworkUrl)
    }
}
