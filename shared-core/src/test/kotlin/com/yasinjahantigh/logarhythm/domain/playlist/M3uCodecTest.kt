package com.yasinjahantigh.logarhythm.domain.playlist

import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uCodecTest {
    private fun track(id: String, title: String, artist: String, path: String) =
        Track(id, title, artist, "", 200_000L, null, SourceType.LOCAL, "uri:$id", filePath = path)

    @Test
    fun `duplicate basenames require exact metadata or a unique stem match`() {
        val first = track("1", "Song", "Band A", "/music/a/Song.mp3")
        val second = track("2", "Song", "Band B", "/music/b/Song.mp3")
        val result = M3uCodec.match(
            listOf(M3uEntry("/import/Song.mp3", "Song", "Band B")),
            listOf(first, second)
        )
        assertEquals(listOf("2"), result.matched.map { it.id })
        assertTrue(result.missing.isEmpty())
    }
}
