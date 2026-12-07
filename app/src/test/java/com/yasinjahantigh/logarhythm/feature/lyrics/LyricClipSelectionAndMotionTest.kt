package com.yasinjahantigh.logarhythm.feature.lyrics

import com.yasinjahantigh.logarhythm.core.utils.LyricVideoMotion
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricClipSelectionAndMotionTest {

    private val sampleLines = listOf(
        LyricLine(5_000L, "Line 1"),
        LyricLine(10_000L, "Line 2"),
        LyricLine(15_000L, "Line 3"),
        LyricLine(20_000L, "Line 4"),
        LyricLine(25_000L, "Line 5")
    )

    @Test
    fun twoTapSelection_picksRangeAndSupportsReverseAndSingleLine() {
        val init = LyricClipSelection.initialRange(sampleLines, 1)
        assertEquals(1..4, init)

        // Tap 1 sets start = 2 and waits for end
        val (r1, await1) = LyricClipSelection.onLineTap(init, awaitingEnd = false, tappedIndex = 2, lineCount = sampleLines.size)
        assertEquals(2..2, r1)
        assertTrue(await1)

        // Tap 2 on earlier index auto-swaps cleanly to 1..2
        val (r2, await2) = LyricClipSelection.onLineTap(r1, awaitingEnd = await1, tappedIndex = 1, lineCount = sampleLines.size)
        assertEquals(1..2, r2)
        assertFalse(await2)

        // Tapping same line while awaiting end yields single-line clip
        val (rStart, awaitStart) = LyricClipSelection.onLineTap(r2, awaitingEnd = false, tappedIndex = 3, lineCount = sampleLines.size)
        val (rSingle, awaitSingle) = LyricClipSelection.onLineTap(rStart, awaitingEnd = awaitStart, tappedIndex = 3, lineCount = sampleLines.size)
        assertEquals(3..3, rSingle)
        assertFalse(awaitSingle)

        val (startMs, endMs) = LyricClipSelection.toTimeRangeMs(sampleLines, 1..2, totalDurationMs = 40_000L)
        assertEquals(10_000L, startMs)
        assertEquals(20_000L, endMs)
    }

    @Test
    fun motion_computesSmoothLineTransitionsFadeOutAndOutro() {
        val beforeFirst = LyricVideoMotion.computeLineTransition(sampleLines, songPosMs = 1_000L, clipStartMs = 0L)
        assertEquals(-1, beforeFirst.activeIdx)

        // Just as line 2 starts (10_000L), effectivePos = 10_120L -> elapsed 120ms -> mid-transition
        val mid = LyricVideoMotion.computeLineTransition(sampleLines, songPosMs = 10_000L, clipStartMs = 5_000L)
        assertEquals(1, mid.activeIdx)
        assertTrue(mid.progress in 0.1f..0.99f)

        // Settled well after transition duration
        val settled = LyricVideoMotion.computeLineTransition(sampleLines, songPosMs = 10_600L, clipStartMs = 5_000L)
        assertEquals(1, settled.activeIdx)
        assertEquals(1f, settled.progress, 0.0001f)

        // Audio fade curve: starts at 0, reaches 1 mid-clip, smoothly drops to 0 at end & silent tail
        assertEquals(0f, LyricVideoMotion.smoothFadeGain(0L, 100L, 400L, 2000L), 0.001f)
        assertEquals(1f, LyricVideoMotion.smoothFadeGain(1000L, 100L, 400L, 2000L), 0.001f)
        val midFadeOut = LyricVideoMotion.smoothFadeGain(1800L, 100L, 400L, 2000L)
        assertTrue(midFadeOut in 0.4f..0.6f)
        assertEquals(0f, LyricVideoMotion.smoothFadeGain(2000L, 100L, 400L, 2000L), 0.001f)

        // Outro progress stays 0 during main clip and advances 0..1 afterwards
        assertEquals(0f, LyricVideoMotion.outroProgress(4_000L, 10_000L), 0.0001f)
        val outroMid = LyricVideoMotion.outroProgress(10_000L + LyricVideoMotion.OUTRO_DURATION_MS / 2L, 10_000L)
        assertTrue(outroMid in 0.45f..0.55f)
    }
}
