package com.yasinjahantigh.logarhythm.feature.floating

import androidx.compose.ui.graphics.Color
import com.yasinjahantigh.logarhythm.domain.model.Track

/**
 * Represents the active frameless floating lyric line (or subtle instrumental break / track whisper)
 * displayed cleanly across the screen without any enclosing window frame.
 */
data class FloatingLyricDisplay(
    val key: String,
    val text: String,
    val isInstrumental: Boolean = false,
    val isTrackWhisper: Boolean = false
)

/**
 * Dynamic anchor describing where the frameless lyric sits relative to the floating orb
 * so the lyrics follow the orb anywhere the user drags it without overlapping it.
 */
enum class FloatingLyricsPlacement {
    LEFT_OF_ORB,
    RIGHT_OF_ORB,
    ABOVE_OR_BELOW_ORB
}

data class FloatingLyricsAnchor(
    val placement: FloatingLyricsPlacement = FloatingLyricsPlacement.LEFT_OF_ORB,
    val startPaddingDp: Float = 16f,
    val endPaddingDp: Float = 72f
)

/** State driving the tiny edge-docked orb and its blooming circular radial controls. */
data class FloatingOrbUiState(
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val accentColor: Color = Color(0xFFF4B266),
    val isExpanded: Boolean = false,
    val dockedRight: Boolean = true,
    val orbCenterYInExpandedDp: Float = 110f,
    val lyricsVisible: Boolean = true,
    val interactionNonce: Int = 0
)
