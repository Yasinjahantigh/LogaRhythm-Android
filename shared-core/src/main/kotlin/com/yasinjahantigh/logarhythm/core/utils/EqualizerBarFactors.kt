package com.yasinjahantigh.logarhythm.core.utils

import kotlin.math.sin

/**
 * Shared equalizer bar amplitude factors used by both Android and Desktop visualizers.
 *
 * Pure computation (no Compose dependencies) so it can be shared across platforms.
 * Matches Android's EqualizerVisualizer behavior: smooth sinusoidal bars that pulse
 * when playing and hold a subtle baseline when idle.
 */
object EqualizerBarFactors {
    /**
     * Computes per-bar amplitude factors in [0.18, 1.0].
     *
     * @param isPlaying whether animation is active
     * @param phase current animation phase in radians
     * @param barCount number of bars
     */
    fun compute(isPlaying: Boolean, phase: Float, barCount: Int): List<Float> {
        if (barCount <= 0) return emptyList()
        return List(barCount) { i ->
            if (isPlaying) {
                val wave = sin(phase.toDouble() * (1.0 + i * 0.4) + i * 1.2).toFloat()
                ((wave + 1f) / 2f).coerceIn(0.18f, 1.0f)
            } else {
                0.20f
            }
        }
    }
}
