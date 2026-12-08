package com.yasinjahantigh.logarhythm.desktop.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Shared spacing, radius, and overlay tokens for LogaRhythm Desktop.
 */
object DesktopSpacing {
    val xxs = 4.dp
    val xs = 6.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 28.dp
    val screenHorizontal = 28.dp
    val screenVertical = 20.dp
    val sidebarExpandedWidth = 244.dp
    val sidebarCollapsedWidth = 74.dp
}

object DesktopRadii {
    val pill = RoundedCornerShape(999.dp)
    val row = RoundedCornerShape(10.dp)
    val control = RoundedCornerShape(12.dp)
    val card = RoundedCornerShape(16.dp)
    val panel = RoundedCornerShape(22.dp)
}

object DesktopOverlayPalette {
    val glassSurface = Color.White.copy(alpha = 0.065f)
    val glassBorder = Color.White.copy(alpha = 0.12f)
    val controlFill = Color.White.copy(alpha = 0.10f)
    val scrimMid = Color(0xFF0A0C0F).copy(alpha = 0.72f)
    val scrimBottom = Color(0xFF08090B).copy(alpha = 0.90f)
    val textPrimary = Color.White
    val textSecondary = Color.White.copy(alpha = 0.72f)
    val textMuted = Color.White.copy(alpha = 0.56f)
}
