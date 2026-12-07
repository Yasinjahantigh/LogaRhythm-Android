package com.yasinjahantigh.logarhythm.feature.floating

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure frameless floating lyrics rendered over any app without a rectangular box, card, or border.
 * Follows the floating orb wherever the user moves it and uses a soft atmospheric halo + crisp
 * foreground typography so every line stays readable while touches pass right through.
 */
@Composable
internal fun FloatingCenterLyricsContent(
    display: FloatingLyricDisplay?,
    visible: Boolean,
    fontScale: Float,
    accentColor: Color,
    anchor: FloatingLyricsAnchor = FloatingLyricsAnchor(),
    onMeasuredHeightPx: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val showContent = visible && display != null
    val boxAlignment = when (anchor.placement) {
        FloatingLyricsPlacement.LEFT_OF_ORB -> Alignment.CenterEnd
        FloatingLyricsPlacement.RIGHT_OF_ORB -> Alignment.CenterStart
        FloatingLyricsPlacement.ABOVE_OR_BELOW_ORB -> Alignment.Center
    }
    val textAlign = when (anchor.placement) {
        FloatingLyricsPlacement.LEFT_OF_ORB -> TextAlign.Right
        FloatingLyricsPlacement.RIGHT_OF_ORB -> TextAlign.Left
        FloatingLyricsPlacement.ABOVE_OR_BELOW_ORB -> TextAlign.Center
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
                if (size.height > 0) onMeasuredHeightPx(size.height)
            }
            .padding(
                start = anchor.startPaddingDp.coerceAtLeast(12f).dp,
                end = anchor.endPaddingDp.coerceAtLeast(12f).dp,
                top = 8.dp,
                bottom = 8.dp
            ),
        contentAlignment = boxAlignment
    ) {
        AnimatedVisibility(
            visible = showContent,
            enter = fadeIn(tween(durationMillis = 320, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(320, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 280, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.96f, animationSpec = tween(260))
        ) {
            AnimatedContent(
                targetState = display,
                contentKey = { it?.key ?: "empty" },
                transitionSpec = {
                    val enter = fadeIn(tween(durationMillis = 380, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(durationMillis = 400, easing = FastOutSlowInEasing)) {
                            (it * 0.55f).roundToInt()
                        } +
                        scaleIn(
                            initialScale = 0.90f,
                            animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)
                        )
                    val exit = fadeOut(tween(durationMillis = 230, easing = FastOutSlowInEasing)) +
                        slideOutVertically(tween(durationMillis = 260, easing = FastOutSlowInEasing)) {
                            -(it * 0.35f).roundToInt()
                        } +
                        scaleOut(
                            targetScale = 0.95f,
                            animationSpec = tween(durationMillis = 250)
                        )
                    enter.togetherWith(exit).using(SizeTransform(clip = false))
                },
                label = "floating_lyric_line_transition"
            ) { current ->
                when {
                    current == null -> Unit
                    current.isInstrumental -> FloatingInstrumentalDots(accentColor = accentColor)
                    else -> FramelessLyricText(
                        text = current.text,
                        fontScale = if (current.isTrackWhisper) fontScale * 0.78f else fontScale,
                        accentColor = accentColor,
                        isSubtleWhisper = current.isTrackWhisper,
                        textAlign = textAlign,
                        boxAlignment = boxAlignment
                    )
                }
            }
        }
    }
}

@Composable
private fun FramelessLyricText(
    text: String,
    fontScale: Float,
    accentColor: Color,
    isSubtleWhisper: Boolean,
    textAlign: TextAlign,
    boxAlignment: Alignment
) {
    val baseSizeSp = (21f * fontScale).coerceIn(15f, 32f)
    val lineHeightSp = (baseSizeSp * 1.38f)
    val baseStyle = MaterialTheme.typography.titleLarge.copy(
        fontSize = baseSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        fontWeight = if (isSubtleWhisper) FontWeight.SemiBold else FontWeight.ExtraBold,
        textAlign = textAlign,
        textDirection = TextDirection.Content
    )

    // Warm luminous white blended subtly with track accent for organic glow without losing legibility.
    val foregroundColor = if (isSubtleWhisper) {
        Color(0xFFF6F2EC).copy(alpha = 0.90f)
    } else {
        Color(0xFFFFFDF9)
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = boxAlignment
    ) {
        // Soft atmospheric dark halo stroke behind text so white lyrics read clearly on bright pages
        // without drawing any box, pill, or rectangular background.
        Text(
            text = text,
            style = baseStyle.copy(
                color = Color.Black.copy(alpha = 0.62f),
                drawStyle = Stroke(width = 7.5f, join = StrokeJoin.Round),
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(0f, 3.5f),
                    blurRadius = 20f
                )
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        // Crisp luminous foreground text with a delicate accent aura.
        Text(
            text = text,
            style = baseStyle.copy(
                color = foregroundColor,
                shadow = Shadow(
                    color = accentColor.copy(alpha = 0.45f),
                    offset = Offset.Zero,
                    blurRadius = 14f
                )
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun FloatingInstrumentalDots(accentColor: Color) {
    val transition = rememberInfiniteTransition(label = "floating_instrumental_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "floating_dot_phase"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 8.dp)
    ) {
        repeat(3) { index ->
            val wave = ((sin(phase - index * 0.95f) + 1f) * 0.5f).coerceIn(0f, 1f)
            val scale = 0.78f + 0.36f * wave
            val alpha = 0.42f + 0.58f * wave
            Canvas(
                modifier = Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
            ) {
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f * alpha),
                    radius = size.minDimension * 0.62f
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.55f * alpha),
                    radius = size.minDimension * 0.50f
                )
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = size.minDimension * 0.36f
                )
            }
        }
    }
}
