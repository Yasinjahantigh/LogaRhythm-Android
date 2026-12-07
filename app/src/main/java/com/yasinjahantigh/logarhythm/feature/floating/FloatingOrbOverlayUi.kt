package com.yasinjahantigh.logarhythm.feature.floating

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal object FloatingOrbDimensions {
    const val ORB_DIAMETER_DP = 42f
    const val COLLAPSED_WINDOW_DP = 56f
    const val EXPANDED_WIDTH_DP = 158f
    const val EXPANDED_HEIGHT_DP = 220f
    const val EDGE_MARGIN_DP = 6f
}

/**
 * Tiny edge-docked circular orb that blooms into purely circular radial satellite controls on tap.
 * No rectangular windows, no cards, no boxy frames — every interactive element is an organic circle.
 */
@Composable
internal fun FloatingOrbContent(
    state: FloatingOrbUiState,
    onToggleExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val expandFraction by animateFloatAsState(
        targetValue = if (state.isExpanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 420f),
        label = "floating_orb_bloom"
    )

    // Smooth continuous vinyl rotation while playing; holds its exact angle when paused.
    var rotationDeg by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.isPlaying) {
        if (!state.isPlaying) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dtSec = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    rotationDeg = (rotationDeg + dtSec * 24f) % 360f
                }
                lastNs = now
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "orb_pulse")
    val breath by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val halfCollapsed = FloatingOrbDimensions.COLLAPSED_WINDOW_DP / 2f
        val orbCenterX: Dp = if (state.isExpanded) {
            if (state.dockedRight) maxWidth - halfCollapsed.dp else halfCollapsed.dp
        } else {
            maxWidth / 2f
        }
        val orbCenterY: Dp = if (state.isExpanded) {
            state.orbCenterYInExpandedDp.dp
        } else {
            maxHeight / 2f
        }

        // Direction the radial arc fans out: leftward when docked on right edge, rightward on left.
        val fanDir = if (state.dockedRight) -1f else 1f

        if (expandFraction > 0.02f) {
            // 4 primary playback & lyrics satellites in a smooth semi-circular arc.
            RadialSatelliteButton(
                centerX = orbCenterX,
                centerY = orbCenterY,
                angleDeg = -66f,
                radius = 66.dp,
                fanDirection = fanDir,
                bloom = expandFraction,
                diameter = 38.dp,
                icon = Icons.Default.SkipPrevious,
                contentDescription = stringResource(R.string.cd_skip_prev),
                containerColor = Color(0xD9151519),
                iconTint = Color.White,
                borderColor = Color.White.copy(alpha = 0.22f),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPrevious()
                },
                testTag = "floating_orb_prev"
            )

            RadialSatelliteButton(
                centerX = orbCenterX,
                centerY = orbCenterY,
                angleDeg = -22f,
                radius = 70.dp,
                fanDirection = fanDir,
                bloom = expandFraction,
                diameter = 44.dp,
                icon = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = stringResource(if (state.isPlaying) R.string.cd_pause else R.string.cd_play),
                containerColor = state.accentColor,
                iconTint = Color(0xFF12100E),
                borderColor = Color.White.copy(alpha = 0.40f),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTogglePlayPause()
                },
                testTag = "floating_orb_play_pause"
            )

            RadialSatelliteButton(
                centerX = orbCenterX,
                centerY = orbCenterY,
                angleDeg = 22f,
                radius = 70.dp,
                fanDirection = fanDir,
                bloom = expandFraction,
                diameter = 38.dp,
                icon = Icons.Default.SkipNext,
                contentDescription = stringResource(R.string.cd_skip_next),
                containerColor = Color(0xD9151519),
                iconTint = Color.White,
                borderColor = Color.White.copy(alpha = 0.22f),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNext()
                },
                testTag = "floating_orb_next"
            )

            RadialSatelliteButton(
                centerX = orbCenterX,
                centerY = orbCenterY,
                angleDeg = 66f,
                radius = 66.dp,
                fanDirection = fanDir,
                bloom = expandFraction,
                diameter = 38.dp,
                icon = if (state.lyricsVisible) Icons.Default.Lyrics else Icons.Default.VisibilityOff,
                contentDescription = stringResource(R.string.floating_lyrics_cd_toggle_lyrics),
                containerColor = if (state.lyricsVisible) {
                    state.accentColor.copy(alpha = 0.28f)
                } else {
                    Color(0xD9151519)
                },
                iconTint = if (state.lyricsVisible) state.accentColor else Color.White.copy(alpha = 0.72f),
                borderColor = if (state.lyricsVisible) {
                    state.accentColor.copy(alpha = 0.65f)
                } else {
                    Color.White.copy(alpha = 0.20f)
                },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleLyrics()
                },
                testTag = "floating_orb_lyrics_toggle"
            )

            // Two subtle mini circles stacked cleanly along the screen edge above & below the orb.
            EdgeMiniSatelliteButton(
                centerX = orbCenterX,
                centerY = orbCenterY,
                offsetY = (-50).dp,
                bloom = expandFraction,
                diameter = 30.dp,
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = stringResource(R.string.floating_lyrics_cd_open_app),
                containerColor = Color(0xCC151519),
                iconTint = Color.White.copy(alpha = 0.88f),
                borderColor = Color.White.copy(alpha = 0.18f),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenApp()
                },
                testTag = "floating_orb_open_app"
            )

            EdgeMiniSatelliteButton(
                centerX = orbCenterX,
                centerY = orbCenterY,
                offsetY = 50.dp,
                bloom = expandFraction,
                diameter = 30.dp,
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.floating_lyrics_cd_close),
                containerColor = Color(0xD92A1416),
                iconTint = Color(0xFFFF8A80),
                borderColor = Color(0x66FF8A80),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClose()
                },
                testTag = "floating_orb_close"
            )
        }

        // The tiny floating jewel orb itself.
        val orbSize = FloatingOrbDimensions.ORB_DIAMETER_DP.dp
        val ringCanvasSize = orbSize + 10.dp
        Box(
            modifier = Modifier
                .offset(
                    x = orbCenterX - ringCanvasSize / 2f,
                    y = orbCenterY - ringCanvasSize / 2f
                )
                .size(ringCanvasSize),
            contentAlignment = Alignment.Center
        ) {
            // Breathing outer aura + razor-thin circular progress ring.
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                if (state.isPlaying) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                state.accentColor.copy(alpha = 0.34f + 0.18f * breath),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius
                        ),
                        radius = radius
                    )
                }
                val strokePx = 2.4.dp.toPx()
                val ringDiameter = orbSize.toPx() + 3.dp.toPx()
                val topLeft = Offset(
                    (size.width - ringDiameter) / 2f,
                    (size.height - ringDiameter) / 2f
                )
                val arcSize = Size(ringDiameter, ringDiameter)
                drawArc(
                    color = Color.White.copy(alpha = 0.24f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx)
                )
                val sweep = (state.progress.coerceIn(0f, 1f) * 360f)
                if (sweep > 0.5f) {
                    drawArc(
                        color = state.accentColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }

            // Spinning circular album art inside the tiny orb.
            val orbScale by animateFloatAsState(
                targetValue = if (state.isExpanded) 1.06f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                label = "orb_tap_scale"
            )
            Box(
                modifier = Modifier
                    .size(orbSize)
                    .graphicsLayer {
                        scaleX = orbScale
                        scaleY = orbScale
                    }
                    .shadow(elevation = 8.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(Color(0xFF18181C))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleExpand()
                    }
                    .testTag("floating_orb_main"),
                contentAlignment = Alignment.Center
            ) {
                ArtworkImage(
                    uri = state.track?.artworkUri,
                    fallbackKey = state.track?.title ?: "LogaRhythm",
                    shape = CircleShape,
                    glyphSize = 15.sp,
                    contentDescription = stringResource(R.string.floating_lyrics_cd_orb),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = rotationDeg }
                )

                // Tiny vinyl center spindle dot when playing, or frosted Play glyph when paused.
                if (state.isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC121216))
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.44f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadialSatelliteButton(
    centerX: Dp,
    centerY: Dp,
    angleDeg: Float,
    radius: Dp,
    fanDirection: Float,
    bloom: Float,
    diameter: Dp,
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    iconTint: Color,
    borderColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val rad = angleDeg * (PI / 180.0)
    val dx = (cos(rad) * radius.value * fanDirection * bloom).dp
    val dy = (sin(rad) * radius.value * bloom).dp
    val alpha = bloom.coerceIn(0f, 1f)
    val scale = (0.35f + 0.65f * bloom).coerceIn(0.35f, 1.08f)

    Box(
        modifier = Modifier
            .offset(
                x = centerX + dx - diameter / 2f,
                y = centerY + dy - diameter / 2f
            )
            .size(diameter)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(diameter * 0.54f)
        )
    }
}

@Composable
private fun EdgeMiniSatelliteButton(
    centerX: Dp,
    centerY: Dp,
    offsetY: Dp,
    bloom: Float,
    diameter: Dp,
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    iconTint: Color,
    borderColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val dy = (offsetY.value * bloom).dp
    val alpha = bloom.coerceIn(0f, 1f)
    val scale = (0.3f + 0.7f * bloom).coerceIn(0.3f, 1.08f)

    Box(
        modifier = Modifier
            .offset(
                x = centerX - diameter / 2f,
                y = centerY + dy - diameter / 2f
            )
            .size(diameter)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .shadow(elevation = 5.dp, shape = CircleShape, clip = false)
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(diameter * 0.54f)
        )
    }
}
