package com.yasinjahantigh.logarhythm.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage
import com.yasinjahantigh.logarhythm.ui.components.cleanMetaOrNull
import com.yasinjahantigh.logarhythm.ui.theme.LogaRhythmTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The mini player's row: cover, title/artist, a play button wrapped in a progress ring, and next.
 *
 * Swipe sideways for next/previous, swipe down to dismiss. It carries no background of its own,
 * so it can sit inside the navigation dock or in a standalone [MiniPlayer] card.
 */
@Composable
fun MiniPlayerContent(
    track: Track,
    isPlaying: Boolean,
    progress: () -> Float,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    /** Artwork-derived tint; when null the player falls back to the theme's primary. */
    tint: Color? = null
) {
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scheme = MaterialTheme.colorScheme
    val accent = tint ?: scheme.primary

    val artSize = if (isCompact) 38.dp else 46.dp
    val ringSize = if (isCompact) 42.dp else 48.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = dragOffsetX.value
                translationY = dragOffsetY.value
                val dy = dragOffsetY.value
                if (dy > 0f) {
                    alpha = (1f - dy / 140f).coerceIn(0.45f, 1f)
                }
            }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    scope.launch {
                        dragOffsetX.snapTo((dragOffsetX.value + delta).coerceIn(-180f, 180f))
                    }
                },
                onDragStopped = { velocity ->
                    val current = dragOffsetX.value
                    val triggered = abs(current) > 100f || abs(velocity) > 650f
                    if (triggered) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val dir = if (abs(current) > 12f) current else velocity
                        val goNext = if (isRtl) dir > 0 else dir < 0
                        if (goNext) onNext() else onPrevious()
                    }
                    scope.launch {
                        dragOffsetX.animateTo(0f, spring())
                    }
                }
            )
            .draggable(
                orientation = Orientation.Vertical,
                enabled = true,
                state = rememberDraggableState { delta ->
                    val maxY = if (onDismiss != null) 120f else 0f
                    scope.launch {
                        dragOffsetY.snapTo((dragOffsetY.value + delta).coerceIn(-96f, maxY))
                    }
                },
                onDragStopped = { velocity ->
                    val current = dragOffsetY.value
                    when {
                        current < -42f || velocity < -600f -> {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExpand()
                        }
                        onDismiss != null && (current > 70f || velocity > 650f) -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDismiss.invoke()
                        }
                    }
                    scope.launch {
                        dragOffsetY.animateTo(0f, spring())
                    }
                }
            )
            .clickable(onClick = onExpand)
            .padding(start = 12.dp, end = 6.dp, top = if (isCompact) 6.dp else 8.dp, bottom = if (isCompact) 6.dp else 8.dp)
            .testTag("mini_player"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = track,
            contentKey = { it.id },
            transitionSpec = {
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220))
                    .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)))
            },
            modifier = Modifier.weight(1f),
            label = "mini_player_track"
        ) { targetTrack ->
            val targetTitle = targetTrack.title.cleanMetaOrNull() ?: stringResource(R.string.unknown_title)
            val targetArtist = targetTrack.artist.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(
                    uri = targetTrack.artworkUri,
                    fallbackKey = targetTitle,
                    modifier = Modifier.size(artSize),
                    shape = RoundedCornerShape(if (isCompact) 10.dp else 14.dp),
                    contentDescription = stringResource(R.string.cd_artwork, targetTitle)
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                    Text(
                        text = targetTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1500,
                            spacing = MarqueeSpacing(24.dp)
                        )
                    )
                    Text(
                        text = targetArtist,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Transport keeps a fixed left-to-right order in every language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val ringTrack = scheme.onSurface.copy(alpha = 0.12f)
                val ringColor = accent
                Box(modifier = Modifier.size(ringSize), contentAlignment = Alignment.Center) {
                    // progress() is read in the draw phase only: playback ticks never recompose this.
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 2.5.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        val topLeft = Offset(inset, inset)
                        drawArc(
                            color = ringTrack,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke)
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress().coerceIn(0f, 1f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlayPause()
                        },
                        shape = CircleShape,
                        color = accent,
                        contentColor = scheme.onPrimary,
                        modifier = Modifier
                            .size(ringSize - 9.dp)
                            .testTag("mini_player_play_pause")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.animation.AnimatedContent(
                                targetState = isPlaying,
                                contentAlignment = Alignment.Center,
                                transitionSpec = {
                                    (androidx.compose.animation.scaleIn(initialScale = 0.72f) +
                                        androidx.compose.animation.fadeIn())
                                        .togetherWith(
                                            androidx.compose.animation.scaleOut(targetScale = 0.72f) +
                                                androidx.compose.animation.fadeOut()
                                        )
                                },
                                label = "mini_play_pause_icon"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = stringResource(if (playing) R.string.cd_pause else R.string.cd_play),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    },
                    modifier = Modifier.size(48.dp).testTag("mini_player_next")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = stringResource(R.string.cd_skip_next),
                        tint = scheme.onSurface,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

/** Standalone floating mini player, used where the navigation dock is not shown. */
@Composable
fun MiniPlayer(
    track: Track,
    isPlaying: Boolean,
    progress: () -> Float,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    /** Artwork-derived tint; tints the card border/glow and the play button. */
    tint: Color? = null
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val accent = tint ?: scheme.primary
    val cardColor = if (tint != null) {
        // Blend the artwork color into the surface so text stays readable on any cover.
        val blended = androidx.core.graphics.ColorUtils.blendARGB(
            scheme.surfaceContainerHigh.toArgb(),
            tint.toArgb(),
            0.22f
        )
        Color(blended)
    } else {
        scheme.surfaceContainerHigh
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .shadow(10.dp, shape, ambientColor = accent.copy(alpha = 0.25f), spotColor = accent.copy(alpha = 0.35f)),
        color = cardColor,
        shape = shape,
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f))
    ) {
        MiniPlayerContent(
            track = track,
            isPlaying = isPlaying,
            progress = progress,
            onTogglePlayPause = onTogglePlayPause,
            onNext = onNext,
            onPrevious = onPrevious,
            onExpand = onExpand,
            isCompact = isCompact,
            onDismiss = onDismiss,
            tint = tint
        )
    }
}

@Preview(showBackground = true, name = "MiniPlayer")
@Composable
private fun MiniPlayerPreview() {
    LogaRhythmTheme {
        MiniPlayer(
            track = Track(
                id = "local:1",
                title = "Beham Miad",
                artist = "Alireza JJ",
                album = "Yadegari",
                durationMs = 210_000L,
                artworkUri = null,
                sourceType = SourceType.LOCAL,
                uri = "uri"
            ),
            isPlaying = true,
            progress = { 0.33f },
            onTogglePlayPause = {},
            onNext = {},
            onPrevious = {},
            onExpand = {}
        )
    }
}
