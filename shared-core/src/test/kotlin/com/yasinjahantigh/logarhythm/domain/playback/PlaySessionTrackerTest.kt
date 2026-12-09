package com.yasinjahantigh.logarhythm.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaySessionTrackerTest {

    private var now = 1_700_000_000_000L

    private fun tracker(): PlaySessionTracker = PlaySessionTracker(
        idFactory = { "evt-1" },
        clock = { now }
    )

    private fun PlaySessionTracker.playFullTrack(durationMs: Long, stepMs: Long = 1_000L) {
        var position = 0L
        onPosition(0L, durationMs, isPlaying = true, nowMs = now)
        while (position < durationMs) {
            position = (position + stepMs).coerceAtMost(durationMs)
            now += stepMs
            onPosition(position, durationMs, isPlaying = true, nowMs = now)
        }
    }

    @Test
    fun `natural full listen is completed`() {
        val tracker = tracker()
        tracker.begin("local:1", title = "Song", artist = "Artist", durationMs = 200_000L, nowMs = now)
        tracker.playFullTrack(200_000L)
        val session = tracker.finish(PlayEndReason.COMPLETED, nowMs = now)

        assertNotNull(session)
        assertEquals(true, session!!.completed)
        assertEquals(PlayEndReason.COMPLETED, session.endReason)
        assertTrue(session.activePlayMs >= 190_000L)
        assertTrue(session.isLocalOrigin)
    }

    @Test
    fun `jumping to the end does not count as completed`() {
        val tracker = tracker()
        tracker.begin("local:2", title = "Song", durationMs = 200_000L, nowMs = now)
        tracker.onPosition(0L, 200_000L, nowMs = now)
        repeat(5) {
            now += 1_000L
            tracker.onPosition((it + 1) * 1_000L, 200_000L, nowMs = now)
        }
        now += 1_000L
        tracker.onSeek(199_000L, nowMs = now)
        now += 1_000L
        tracker.onPosition(200_000L, 200_000L, nowMs = now)

        val session = tracker.finish(PlayEndReason.COMPLETED, nowMs = now)
        assertNotNull(session)
        assertFalse(session!!.completed)
        assertEquals(PlayEndReason.COMPLETED, session.endReason)
    }

    @Test
    fun `pause and buffering do not add active time`() {
        val tracker = tracker()
        tracker.begin("local:3", title = "Song", durationMs = 200_000L, nowMs = now)
        tracker.onPosition(0L, 200_000L, isPlaying = true, nowMs = now)
        repeat(10) {
            now += 1_000L
            tracker.onPosition(30_000L, 200_000L, isPlaying = false, nowMs = now)
        }
        assertEquals(0L, tracker.liveActivePlayMs)
    }

    @Test
    fun `early skip is stored with the real listened time`() {
        val tracker = tracker()
        tracker.begin("local:4", title = "Song", durationMs = 200_000L, nowMs = now)
        tracker.onPosition(0L, 200_000L, nowMs = now)
        repeat(5) {
            now += 1_000L
            tracker.onPosition((it + 1) * 1_000L, 200_000L, nowMs = now)
        }
        val session = tracker.finish(PlayEndReason.SKIPPED, nowMs = now)

        assertNotNull(session)
        assertEquals(PlayEndReason.SKIPPED, session!!.endReason)
        assertFalse(session.completed)
        assertTrue(session.activePlayMs in 4_000L..5_000L)
    }

    @Test
    fun `browsing tap is dropped`() {
        val tracker = tracker()
        tracker.begin("local:5", title = "Song", durationMs = 200_000L, nowMs = now)
        tracker.onPosition(0L, 200_000L, nowMs = now)
        now += 400L
        tracker.onPosition(400L, 200_000L, nowMs = now)
        assertNull(tracker.finish(PlayEndReason.SKIPPED, nowMs = now))
    }

    @Test
    fun `player error is never reported as a taste skip`() {
        val tracker = tracker()
        tracker.begin("local:6", title = "Song", durationMs = 200_000L, nowMs = now)
        tracker.playFullTrack(200_000L)
        tracker.onError(nowMs = now)
        val session = tracker.finish(PlayEndReason.COMPLETED, nowMs = now)

        assertNotNull(session)
        assertEquals(PlayEndReason.ERROR, session!!.endReason)
        assertFalse(session.completed)
    }

    @Test
    fun `snapshot keeps the same event and bumps revision`() {
        val tracker = tracker()
        tracker.begin("local:7", title = "Song", durationMs = 200_000L, nowMs = now)
        tracker.playFullTrack(60_000L)
        val first = tracker.snapshot(nowMs = now)
        val second = tracker.snapshot(nowMs = now)
        val final = tracker.finish(PlayEndReason.STOPPED, nowMs = now)

        assertEquals("evt-1", first!!.eventId)
        assertEquals(1, first.revision)
        assertEquals("evt-1", second!!.eventId)
        assertEquals(2, second.revision)
        assertEquals("evt-1", final!!.eventId)
        assertEquals(3, final.revision)
        assertEquals(PlayEndReason.STOPPED, final.endReason)
    }

    @Test
    fun `seeking forward does not add the jumped distance`() {
        val tracker = tracker()
        tracker.begin("local:8", title = "Song", durationMs = 200_000L, nowMs = now)
        tracker.onPosition(0L, 200_000L, nowMs = now)
        repeat(10) {
            now += 1_000L
            tracker.onPosition((it + 1) * 1_000L, 200_000L, nowMs = now)
        }
        tracker.onSeek(150_000L, nowMs = now)
        vals(tracker)
    }

    private fun vals(tracker: PlaySessionTracker) {
        val session = tracker.finish(PlayEndReason.SKIPPED, nowMs = now)
        assertNotNull(session)
        assertTrue(session!!.activePlayMs in 9_000L..11_000L)
    }
}