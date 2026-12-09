package com.yasinjahantigh.logarhythm.domain.reco

import com.yasinjahantigh.logarhythm.domain.playback.PlayEndReason
import com.yasinjahantigh.logarhythm.domain.playback.PlaySession
import com.yasinjahantigh.logarhythm.domain.playback.PlaySource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CohortSignalsTest {

    private val bundle = """
        {
          "version": "v1",
          "generatedAtMs": 1765000000000,
          "items": {
            "rk:a::x": [["rk:b::y", 0.9], ["rk:c::z", 0.4]]
          },
          "popularity": {"rk:b::y": 2.0},
          "artists": {"artist b": 0.5}
        }
    """.trimIndent()

    @Test
    fun `bundle parses into neighbours and maps`() {
        val signals = CohortSignals.parse(bundle)
        assertNotNull(signals)
        assertEquals("v1", signals!!.version)
        assertEquals(2, signals.neighborsOf("rk:a::x").size)
        assertEquals(0, signals.neighborsOf("rk:unknown").size)
        assertEquals("rk:b::y", signals.neighborsOf("rk:a::x").first().trackKey)
    }

    @Test
    fun `score combines the best edge with a small popularity term`() {
        val signals = CohortSignals.parse(bundle)!!
        val score = signals.scoreFor(listOf("rk:a::x"), "rk:b::y")
        assertEquals(1.2, score, 0.0001)
        assertEquals(0.0, signals.scoreFor(listOf("rk:a::x"), "rk:a::x"), 0.0001)
    }

    @Test
    fun `artist boost and empty fallback behave`() {
        val signals = CohortSignals.parse(bundle)!!
        assertEquals(0.5, signals.artistBoost("artist b"), 0.0001)
        assertEquals(0.0, signals.artistBoost("artist z"), 0.0001)
        assertNull(CohortSignals.parse("{not json"))
        assertNull(CohortSignals.parse(""))
        assertTrue(CohortSignals.EMPTY.isEmpty)
    }

    @Test
    fun `session codec round trips the shared contract`() {
        val session = PlaySession(
            eventId = "evt-9",
            revision = 2,
            localTrackId = "local:9",
            trackKey = "rk:artist::song",
            title = "Song",
            artist = "Artist",
            album = "Album",
            durationMs = 200_000L,
            startedAtMs = 1_700_000_000_000L,
            updatedAtMs = 1_700_000_100_000L,
            activePlayMs = 180_000L,
            completed = true,
            endReason = PlayEndReason.COMPLETED,
            source = PlaySource.SMART_MIX,
            recommendationId = "mix-1"
        )
        val decoded = RecoSessionCodec.fromJson(RecoSessionCodec.toJson(session))
        assertNotNull(decoded)
        assertEquals(session.eventId, decoded!!.eventId)
        assertEquals(session.trackKey, decoded.trackKey)
        assertEquals(session.activePlayMs, decoded.activePlayMs)
        assertTrue(decoded.completed)
        assertEquals(PlaySource.SMART_MIX, decoded.source)
        assertEquals("mix-1", decoded.recommendationId)
        assertFalse(!decoded.isLocalOrigin)
    }

    @Test
    fun `codec drops rows without id or title`() {
        assertNull(RecoSessionCodec.fromJson(org.json.JSONObject("{}")))
    }
}