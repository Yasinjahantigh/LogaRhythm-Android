package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettings
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopRepeatMode
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopOverlayPalette
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Left panel of FullPlayer: cover art, metadata, waveform scrubber, and transport controls.
 * Reads [positionProvider] only inside the waveform/seek host to avoid recomposing artwork on 160ms ticks.
 */
@Composable
fun RowScope.FullPlayerLeftPanel(
    container: DesktopAppContainer,
    strings: DesktopStrings,
    isRemoteConnect: Boolean,
    volume: Float,
    speed: Float,
    supportsSpeedControl: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: DesktopRepeatMode,
    favoriteIds: Set<String>,
    effectiveFavoriteTrack: Track?,
    settings: DesktopSettings,
    activeTitle: String?,
    activeArtist: String?,
    activeAlbum: String?,
    activeArtworkUri: String?,
    activeIsPlaying: Boolean,
    positionProvider: () -> Long,
    activeDurationMs: Long,
    ambientColor: Color,
    isCoverLoading: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayPrevious: () -> Unit,
    onPlayNext: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onToggleMute: (() -> Unit)? = null,
    onSetPlaybackSpeed: (Float) -> Unit
) {
    Column(
        modifier = Modifier.weight(0.92f).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val artScale by animateFloatAsState(
            targetValue = if (activeIsPlaying) 1f else 0.93f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .widthIn(max = 370.dp)
                .fillMaxWidth(0.82f)
                .aspectRatio(1f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize(1.06f)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                ambientColor.copy(alpha = if (activeIsPlaying) 0.42f else 0.2f),
                                Color.Transparent
                            )
                        ),
                        CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                    }
                    .shadow(
                        elevation = if (activeIsPlaying) 32.dp else 12.dp,
                        shape = MaterialTheme.shapes.large,
                        ambientColor = ambientColor,
                        spotColor = ambientColor
                    )
            ) {
                DesktopArtwork(
                    container = container,
                    uriOrPath = activeArtworkUri,
                    contentDescription = activeTitle,
                    modifier = Modifier.fillMaxSize(),
                    shape = MaterialTheme.shapes.large,
                    iconSize = 84.dp,
                    borderAlpha = 0.18f,
                    isLoading = isCoverLoading,
                    maxDimPx = DesktopArtworkLoader.SizeBucket.LARGE.maxDimPx
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeTitle ?: strings.nothingPlaying,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = DesktopOverlayPalette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        activeArtist?.takeIf { it.isNotBlank() },
                        activeAlbum?.takeIf { it.isNotBlank() }
                    ).joinToString(" • ").ifBlank { strings.unknownArtist },
                    style = MaterialTheme.typography.bodyMedium,
                    color = DesktopOverlayPalette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (effectiveFavoriteTrack != null) {
                val isFav = effectiveFavoriteTrack.id in favoriteIds
                DesktopTooltip(text = if (isFav) strings.unfavorite else strings.favorite) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFav) strings.unfavorite else strings.favorite,
                            tint = if (isFav) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        WaveformPositionHost(
            trackKey = activeTitle ?: "none",
            filePath = if (!isRemoteConnect) effectiveFavoriteTrack?.filePath else null,
            waveformCacheDir = java.io.File(container.paths.dataDir, "waveforms"),
            positionProvider = positionProvider,
            durationMs = activeDurationMs,
            enabled = activeTitle != null,
            onSeek = onSeek
        )

        Spacer(Modifier.height(14.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DesktopTooltip(text = strings.shuffle) {
                IconButton(
                    onClick = onToggleShuffle,
                    enabled = !isRemoteConnect
                ) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = strings.shuffle,
                        tint = if (!isRemoteConnect && shuffleEnabled) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
                    )
                }
            }
            DesktopTooltip(text = strings.previous) {
                IconButton(
                    onClick = onPlayPrevious,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = strings.previous, tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            if (settings.showPlayerSeekButtons) {
                DesktopTooltip(text = strings.rewind10) {
                    IconButton(
                        onClick = { onSeek((positionProvider() - 10_000L).coerceAtLeast(0L)) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = strings.rewind10, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                    }
                }
            }
            DesktopTooltip(text = if (activeIsPlaying) "${strings.pause} (Space)" else "${strings.play} (Space)") {
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isRemoteConnect) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        contentColor = if (isRemoteConnect) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.size(66.dp)
                ) {
                    Icon(
                        imageVector = if (activeIsPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (activeIsPlaying) strings.pause else strings.play,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            if (settings.showPlayerSeekButtons) {
                DesktopTooltip(text = strings.forward10) {
                    IconButton(
                        onClick = { onSeek((positionProvider() + 10_000L).coerceAtMost(activeDurationMs)) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = strings.forward10, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                    }
                }
            }
            DesktopTooltip(text = strings.next) {
                IconButton(
                    onClick = onPlayNext,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Filled.SkipNext, contentDescription = strings.next, tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            DesktopTooltip(text = strings.repeat) {
                IconButton(
                    onClick = onCycleRepeatMode,
                    enabled = !isRemoteConnect
                ) {
                    Icon(
                        imageVector = if (repeatMode == DesktopRepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = strings.repeat,
                        tint = if (!isRemoteConnect && repeatMode != DesktopRepeatMode.OFF) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (!isRemoteConnect) {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val speedRow: @Composable () -> Unit = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.85f, 1.0f, 1.15f, 1.25f).forEach { sp ->
                            FilterChip(
                                selected = abs(speed - sp) < 0.02f,
                                enabled = supportsSpeedControl,
                                onClick = { onSetPlaybackSpeed(sp) },
                                label = { Text("${sp}x") }
                            )
                        }
                    }
                }
                if (supportsSpeedControl) {
                    speedRow()
                } else {
                    DesktopTooltip(text = strings.speedControlUnavailableHint) {
                        speedRow()
                    }
                }

                val latestVol by rememberUpdatedState(volume)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.type == PointerEventType.Scroll) {
                                    val deltaY = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (deltaY != 0f) {
                                        val step = if (deltaY < 0f) 0.05f else -0.05f
                                        onSetVolume((latestVol + step).coerceIn(0f, 1f))
                                    }
                                }
                            }
                        }
                    }
                ) {
                    DesktopTooltip(text = "${strings.volume}: ${(volume * 100f).roundToInt()}%") {
                        IconButton(
                            onClick = {
                                if (onToggleMute != null) onToggleMute()
                                else onSetVolume(if (volume > 0.01f) 0f else 0.85f)
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                if (volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = strings.volume,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    DesktopSlimSlider(
                        value = volume,
                        onValueChange = onSetVolume,
                        hoverPreviewLabel = { frac -> "${(frac * 100f).roundToInt()}%" },
                        modifier = Modifier.width(108.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WaveformPositionHost(
    trackKey: String,
    filePath: String?,
    waveformCacheDir: java.io.File,
    positionProvider: () -> Long,
    durationMs: Long,
    enabled: Boolean,
    onSeek: (Long) -> Unit
) {
    DesktopWaveformTimeline(
        trackKey = trackKey,
        positionMs = positionProvider(),
        durationMs = durationMs,
        onSeek = onSeek,
        enabled = enabled,
        barHeight = 46.dp,
        filePath = filePath,
        waveformCacheDir = waveformCacheDir,
        modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp)
    )
}
