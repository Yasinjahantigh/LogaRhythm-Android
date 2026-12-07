package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopRepeatMode
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun FullPlayerLeftPanel(
    container: DesktopAppContainer,
    strings: DesktopStrings,
    isRemoteConnect: Boolean,
    controlledRemotePeer: SyncDeviceSnapshot?,
    localTrack: Track?,
    localIsPlaying: Boolean,
    localPositionMs: Long,
    localDurationMs: Long,
    volume: Float,
    speed: Float,
    shuffleEnabled: Boolean,
    repeatMode: DesktopRepeatMode,
    favoriteIds: Set<String>,
    effectiveFavoriteTrack: Track?,
    settings: com.yasinjahantigh.logarhythm.desktop.data.DesktopSettings,
    activeTitle: String?,
    activeArtist: String?,
    activeAlbum: String?,
    activeArtworkUri: String?,
    activeIsPlaying: Boolean,
    activePositionMs: Long,
    activeDurationMs: Long,
    ambientColor: androidx.compose.ui.graphics.Color,
    isCoverLoading: Boolean,
    artworkBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    backdropBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayPrevious: () -> Unit,
    onPlayNext: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onToggleAmbientMode: () -> Unit,
    isAmbientMode: Boolean,
) {
    val scope = rememberCoroutineScope()

    // 1. Blurred Album Art Ambient Backdrop
    val bgImg = backdropBitmap
    if (bgImg != null) {
        androidx.compose.foundation.Image(
            bitmap = bgImg,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(90.dp)
                .graphicsLayer {
                    alpha = 0.52f
                    scaleX = 1.25f
                    scaleY = 1.25f
                }
        )
    }

    // 2. Ambient Scrim & Color Bloom
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        ambientColor.copy(alpha = 0.28f),
                        Color(0xFF0A0C0F).copy(alpha = 0.72f),
                        Color(0xFF08090B).copy(alpha = 0.90f)
                    )
                )
            )
    )

    // 3. Foreground Content
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 40.dp, vertical = 22.dp)
    ) {
        // Left: Artwork + Waveform + Transport
        Column(
            modifier = Modifier.weight(0.92f).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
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
                            shape = androidx.compose.material3.MaterialTheme.shapes.large,
                            ambientColor = ambientColor,
                            spotColor = ambientColor
                        )
                ) {
                    DesktopArtwork(
                        container = container,
                        uriOrPath = activeArtworkUri,
                        contentDescription = activeTitle,
                        modifier = Modifier.fillMaxSize(),
                        shape = androidx.compose.material3.MaterialTheme.shapes.large,
                        iconSize = 84.dp,
                        borderAlpha = 0.18f,
                        isLoading = isCoverLoading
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
                        style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            activeArtist?.takeIf { it.isNotBlank() },
                            activeAlbum?.takeIf { it.isNotBlank() }
                        ).joinToString(" • ").ifBlank { strings.unknownArtist },
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (effectiveFavoriteTrack != null) {
                    val isFav = effectiveFavoriteTrack.id in favoriteIds
                    IconButton(
                        onClick = { onToggleFavorite() },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFav) strings.unfavorite else strings.favorite,
                            tint = if (isFav) androidx.compose.material3.MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            DesktopWaveformTimeline(
                trackKey = activeTitle ?: "none",
                positionMs = activePositionMs,
                durationMs = activeDurationMs,
                onSeek = onSeek,
                enabled = activeTitle != null,
                barHeight = 46.dp,
                modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp)
            )

            Spacer(Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = { onToggleShuffle() },
                    enabled = !isRemoteConnect
                ) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = strings.shuffle,
                        tint = if (!isRemoteConnect && shuffleEnabled) androidx.compose.material3.MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
                    )
                }
                IconButton(
                    onClick = { onPlayPrevious() },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = strings.previous, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                if (settings.showPlayerSeekButtons) {
                    IconButton(
                        onClick = { onSeek((activePositionMs - 10_000L).coerceAtLeast(0L)) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = strings.rewind10, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                    }
                }
                FilledIconButton(
                    onClick = { onTogglePlayPause() },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isRemoteConnect) androidx.compose.material3.MaterialTheme.colorScheme.tertiary else androidx.compose.material3.MaterialTheme.colorScheme.primary,
                        contentColor = if (isRemoteConnect) androidx.compose.material3.MaterialTheme.colorScheme.onTertiary else androidx.compose.material3.MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.size(66.dp)
                ) {
                    Icon(
                        imageVector = if (activeIsPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (activeIsPlaying) strings.pause else strings.play,
                        modifier = Modifier.size(36.dp)
                    )
                }
                if (settings.showPlayerSeekButtons) {
                    IconButton(
                        onClick = { onSeek((activePositionMs + 10_000L).coerceAtMost(activeDurationMs)) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = strings.forward10, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                    }
                }
                IconButton(
                    onClick = { onPlayNext() },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Filled.SkipNext, contentDescription = strings.next, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                IconButton(
                    onClick = { onCycleRepeatMode() },
                    enabled = !isRemoteConnect
                ) {
                    Icon(
                        imageVector = if (repeatMode == DesktopRepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = strings.repeat,
                        tint = if (!isRemoteConnect && repeatMode != DesktopRepeatMode.OFF) androidx.compose.material3.MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (!isRemoteConnect) {
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.85f, 1.0f, 1.15f, 1.25f).forEach { sp ->
                            androidx.compose.material3.FilterChip(
                                selected = abs(speed - sp) < 0.02f,
                                onClick = { onSetPlaybackSpeed(sp) },
                                label = { Text("${sp}x") }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { onSetVolume(if (volume > 0.01f) 0f else 0.85f) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                if (volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = strings.volume,
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DesktopSlimSlider(
                            value = volume,
                            onValueChange = { onSetVolume(it) },
                            modifier = Modifier.width(108.dp)
                        )
                    }
                }
            }
        }
    }
}
