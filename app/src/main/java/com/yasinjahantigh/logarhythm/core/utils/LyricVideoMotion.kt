package com.yasinjahantigh.logarhythm.core.utils

import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import kotlin.math.PI
import kotlin.math.cos

/** Pure animation curves & timing math for Lyric Video Clip transitions, audio fade-out, and outro. */
object LyricVideoMotion {

    const val LINE_TRANSITION_MS = 340L
    const val LYRIC_LEAD_MS = 120L
    const val AUDIO_FADE_IN_MS = 250L
    const val AUDIO_FADE_OUT_MS = 1_600L
    const val AUDIO_TAIL_EXTEND_MS = 400L
    const val OUTRO_DURATION_MS = 2_300L
    const val OUTRO_CROSSFADE_MS = 450L

    data class LineTransitionState(
        val activeIdx: Int,
        /** 0f right as [activeIdx] starts; eases smoothly to 1f over [LINE_TRANSITION_MS]. */
        val progress: Float
    )

    fun easeOutCubic(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        val inv = 1f - t
        return 1f - inv * inv * inv
    }

    /** Equal-power cosine S-curve so audio fades sound musical rather than abrupt. */
    fun smoothFadeGain(
        sampleIndex: Long,
        audioFadeInSamples: Long,
        audioFadeOutSamples: Long,
        audioContentSamples: Long
    ): Float {
        if (sampleIndex < 0L || sampleIndex >= audioContentSamples) return 0f
        if (audioFadeInSamples > 0L && sampleIndex < audioFadeInSamples) {
            val t = (sampleIndex.toFloat() / audioFadeInSamples.toFloat()).coerceIn(0f, 1f)
            return 0.5f * (1f - cos(PI * t).toFloat())
        }
        val fadeOutStart = (audioContentSamples - audioFadeOutSamples).coerceAtLeast(0L)
        if (audioFadeOutSamples > 0L && sampleIndex >= fadeOutStart) {
            val t = ((sampleIndex - fadeOutStart).toFloat() / audioFadeOutSamples.toFloat()).coerceIn(0f, 1f)
            return 0.5f * (1f + cos(PI * t).toFloat())
        }
        return 1f
    }

    fun computeLineTransition(
        synced: List<LyricLine>,
        songPosMs: Long,
        clipStartMs: Long
    ): LineTransitionState {
        if (synced.isEmpty()) return LineTransitionState(-1, 1f)
        val effectivePos = songPosMs + LYRIC_LEAD_MS
        var activeIdx = -1
        for (i in synced.indices) {
            if (synced[i].timestampMs <= effectivePos) activeIdx = i else break
        }
        if (activeIdx < 0) return LineTransitionState(-1, 1f)

        val lineStart = synced[activeIdx].timestampMs
        // If this line was already active before the clip began, start settled without a fake jump.
        if (lineStart <= clipStartMs) {
            return LineTransitionState(activeIdx, 1f)
        }
        val elapsed = (effectivePos - lineStart).coerceAtLeast(0L)
        val raw = (elapsed.toFloat() / LINE_TRANSITION_MS.toFloat()).coerceIn(0f, 1f)
        return LineTransitionState(activeIdx, easeOutCubic(raw))
    }

    /** Returns 0f during the main clip, then 0f..1f across the ending LogaRhythm outro card. */
    fun outroProgress(elapsedClipMs: Long, mainClipDurationMs: Long): Float {
        if (elapsedClipMs <= mainClipDurationMs) return 0f
        return ((elapsedClipMs - mainClipDurationMs).toFloat() / OUTRO_DURATION_MS.toFloat()).coerceIn(0f, 1f)
    }

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)
}
