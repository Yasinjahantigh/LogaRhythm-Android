package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

/** Desktop waveform timeline extracted from DesktopComponents.kt. */
@Composable
fun DesktopWaveformTimeline(
    trackKey: String,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    enabled: Boolean = true,
    barHeight: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val safeDur = durationMs.coerceAtLeast(1L)
        var dragFraction by remember(trackKey) { mutableStateOf<Float?>(null) }
        val interactionSource = remember { MutableInteractionSource() }
        val isHovered by interactionSource.collectIsHoveredAsState()
        val swell by animateFloatAsState(
            targetValue = when {
                dragFraction != null -> 1f
                isHovered -> 0.55f
                else -> 0f
            },
            animationSpec = spring()
        )
        val amplitudes = remember(trackKey) { desktopWaveformFingerprint(trackKey.hashCode()) }
        val activeColor = androidx.compose.material3.MaterialTheme.colorScheme.primary
        val idleColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
        val playheadColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
        val latestOnSeek by rememberUpdatedState(onSeek)

        val shownMs = dragFraction?.let { (it * safeDur).toLong() } ?: positionMs.coerceIn(0L, safeDur)

        Column(modifier = modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .hoverable(interactionSource)
                    .then(
                        if (enabled) {
                            Modifier
                                .pointerInput(safeDur) {
                                    detectTapGestures { offset ->
                                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        latestOnSeek((frac * safeDur).toLong())
                                    }
                                }
                                .pointerInput(safeDur) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { offset ->
                                            dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        },
                                        onDragEnd = {
                                            dragFraction?.let { latestOnSeek((it * safeDur).toLong()) }
                                            dragFraction = null
                                        },
                                        onDragCancel = { dragFraction = null },
                                        onHorizontalDrag = { change, _ ->
                                            change.consume()
                                            dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        }
                                    )
                                }
                        } else Modifier
                    )
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val fraction = dragFraction ?: (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                    val barW = 3.dp.toPx()
                    val slot = 6.dp.toPx()
                    val bars = (size.width / slot).toInt().coerceAtLeast(12)
                    val step = size.width / bars
                    val cy = size.height / 2f
                    val maxH = size.height * 0.86f
                    val playX = size.width * fraction

                    for (i in 0 until bars) {
                        val x = step * i + step / 2f
                        val amp = amplitudes[(i * amplitudes.size / bars).coerceIn(0, amplitudes.size - 1)]
                        val near = 1f - (abs(x - playX) / (size.width * 0.14f)).coerceIn(0f, 1f)
                        val h = (maxH * amp * (1f + 0.18f * swell * near)).coerceAtMost(size.height)
                        drawRoundRect(
                            color = if (x <= playX) activeColor else idleColor,
                            topLeft = Offset(x - barW / 2f, cy - h / 2f),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }

                    // Crisp playhead marker
                    drawRoundRect(
                        color = playheadColor.copy(alpha = 0.92f),
                        topLeft = Offset((playX - 1.5.dp.toPx()).coerceIn(0f, size.width - 3.dp.toPx()), cy - size.height * 0.46f),
                        size = Size(3.dp.toPx(), size.height * 0.92f),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDurationMs(shownMs),
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatDurationMs(durationMs),
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private const val DESKTOP_WAVE_SAMPLES = 120

private fun desktopWaveformFingerprint(seed: Int): FloatArray {
    val rnd = Random(seed)
    val raw = FloatArray(DESKTOP_WAVE_SAMPLES + 2) { rnd.nextFloat() }
    return FloatArray(DESKTOP_WAVE_SAMPLES) { i ->
        val smooth = (raw[i] + 2f * raw[i + 1] + raw[i + 2]) / 4f
        (0.18f + 0.82f * smooth).coerceIn(0.18f, 1f)
    }
}
