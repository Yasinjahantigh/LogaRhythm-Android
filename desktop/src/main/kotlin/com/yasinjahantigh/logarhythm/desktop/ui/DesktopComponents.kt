package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithCache
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPlatformUtils
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopRepeatMode
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

internal fun equalizerBarFactors(isPlaying: Boolean, phase: Float, barCount: Int): List<Float> {
    if (barCount <= 0) return emptyList()
    return List(barCount) { i ->
        if (isPlaying) {
            val wave = sin(phase.toDouble() * (1.0 + i * 0.4) + i * 1.2).toFloat()
            ((wave + 1f) / 2f).coerceIn(0.18f, 1.0f)
        } else {
            0.22f + (i % 2) * 0.08f
        }
    }
}

/** Smooth sinusoidal equalizer bars matching Android's EqualizerVisualizer (zero per-frame recomposition). */
@Composable
fun DesktopEqualizerVisualizer(
    isPlaying: Boolean,
    barCount: Int = 3,
    barWidth: Dp = 3.dp,
    maxBarHeight: Dp = 16.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val phaseState = if (isPlaying) {
        val infiniteTransition = rememberInfiniteTransition(label = "desktop_eq")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 6.283185f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "desktop_eq_phase"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val spacingDp = 2.5.dp
    val totalWidth = (barWidth * barCount) + (spacingDp * (barCount - 1).coerceAtLeast(0))

    Box(
        modifier = modifier
            .size(width = totalWidth, height = maxBarHeight)
            .drawWithCache {
                val barWidthPx = barWidth.toPx()
                val spacingPx = spacingDp.toPx()
                val stepPx = barWidthPx + spacingPx
                val maxHPx = size.height
                val minHPx = 2.5.dp.toPx()
                val cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
                val barBrush = Brush.verticalGradient(
                    colors = listOf(color, tertiaryColor),
                    startY = 0f,
                    endY = maxHPx
                )
                onDrawBehind {
                    val factors = equalizerBarFactors(isPlaying, phaseState.value, barCount)
                    for (i in 0 until barCount) {
                        val barHeight = (maxHPx * factors[i]).coerceAtLeast(minHPx)
                        val left = i * stepPx
                        val top = maxHPx - barHeight
                        drawRoundRect(
                            brush = barBrush,
                            topLeft = Offset(left, top),
                            size = Size(barWidthPx, barHeight),
                            cornerRadius = cornerRadius
                        )
                    }
                }
            }
    )
}

@Composable
fun DesktopArtwork(
    container: DesktopAppContainer,
    uriOrPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    iconSize: Dp = 24.dp,
    borderAlpha: Float = 0.08f,
    isLoading: Boolean = false,
    maxDimPx: Int = DesktopArtworkLoader.SizeBucket.CARD.maxDimPx
) {
    val bucketPx = DesktopArtworkLoader.normalizeBucket(maxDimPx)
    val loadedPair: Pair<String?, ImageBitmap?> by produceState<Pair<String?, ImageBitmap?>>(
        initialValue = Pair(null, null),
        key1 = uriOrPath,
        key2 = bucketPx
    ) {
        value = Pair(uriOrPath, container.loadArtworkBitmap(uriOrPath, bucketPx))
    }
    val bmp = if (loadedPair.first == uriOrPath) loadedPair.second else null
    val pendingBitmapLoad = uriOrPath != null && loadedPair.first != uriOrPath
    val showSpinner = isLoading || pendingBitmapLoad
    val primary = MaterialTheme.colorScheme.primary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        primary.copy(alpha = 0.22f),
                        surfaceHigh
                    )
                )
            )
            .then(
                if (borderAlpha > 0f) {
                    Modifier.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = borderAlpha),
                        shape = shape
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (showSpinner) {
            CircularProgressIndicator(
                color = primary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size((iconSize * 0.72f).coerceIn(16.dp, 36.dp))
            )
        } else {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = contentDescription,
                tint = primary.copy(alpha = 0.8f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun DesktopMixCollage(
    container: DesktopAppContainer,
    artworkUris: List<String>,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium
) {
    if (artworkUris.size < 4) {
        DesktopArtwork(
            container = container,
            uriOrPath = artworkUris.firstOrNull(),
            contentDescription = null,
            modifier = modifier,
            shape = shape,
            iconSize = 34.dp,
            maxDimPx = DesktopArtworkLoader.SizeBucket.CARD.maxDimPx
        )
        return
    }
    val thumbPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
    Column(
        modifier = modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), shape)
    ) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            DesktopArtwork(container, artworkUris[0], null, Modifier.weight(1f).fillMaxSize(), RoundedCornerShape(0.dp), 18.dp, 0f, maxDimPx = thumbPx)
            DesktopArtwork(container, artworkUris[1], null, Modifier.weight(1f).fillMaxSize(), RoundedCornerShape(0.dp), 18.dp, 0f, maxDimPx = thumbPx)
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            DesktopArtwork(container, artworkUris[2], null, Modifier.weight(1f).fillMaxSize(), RoundedCornerShape(0.dp), 18.dp, 0f, maxDimPx = thumbPx)
            DesktopArtwork(container, artworkUris[3], null, Modifier.weight(1f).fillMaxSize(), RoundedCornerShape(0.dp), 18.dp, 0f, maxDimPx = thumbPx)
        }
    }
}

@Composable
fun <T> DesktopSegmentedTabs(
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { (item, label) ->
                val isSelected = item == selected
                val bg by animateColorAsState(
                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    else Color.Transparent
                )
                val fg by animateColorAsState(
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .clickable { onSelect(item) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun DesktopSlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
    hoverPreviewLabel: ((Float) -> String)? = null,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val interaction = remember { MutableInteractionSource() }
        val isHovered by interaction.collectIsHoveredAsState()
        var isDragging by remember { mutableStateOf(false) }
        var hoverFrac by remember { mutableFloatStateOf(-1f) }
        var sliderWidthPx by remember { mutableFloatStateOf(1f) }
        val thumbRadiusDp by animateFloatAsState(
            targetValue = when {
                !enabled -> 0f
                isDragging -> 7.dp.value
                isHovered -> 6.dp.value
                else -> 4.5.dp.value
            },
            animationSpec = spring()
        )
        val latestOnChange by rememberUpdatedState(onValueChange)
        val latestOnFinished by rememberUpdatedState(onValueChangeFinished)

        Box(
            modifier = modifier
                .height(22.dp)
                .onSizeChanged { sliderWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .hoverable(interaction)
                .then(
                    if (enabled) {
                        Modifier
                            .pointerInput(hoverPreviewLabel != null) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        when (ev.type) {
                                            PointerEventType.Move, PointerEventType.Enter -> {
                                                val x = ev.changes.firstOrNull()?.position?.x
                                                if (x != null && size.width > 0) {
                                                    hoverFrac = (x / size.width.toFloat()).coerceIn(0f, 1f)
                                                }
                                            }
                                            PointerEventType.Exit -> hoverFrac = -1f
                                        }
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    latestOnChange(f)
                                    latestOnFinished?.invoke()
                                }
                            }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        isDragging = true
                                        val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        hoverFrac = f
                                        latestOnChange(f)
                                    },
                                    onDragEnd = {
                                        isDragging = false
                                        latestOnFinished?.invoke()
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        latestOnFinished?.invoke()
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        hoverFrac = f
                                        latestOnChange(f)
                                    }
                                )
                            }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            val previewText = if (enabled && hoverPreviewLabel != null && (isDragging || (isHovered && hoverFrac >= 0f))) {
                hoverPreviewLabel(if (isDragging) value.coerceIn(0f, 1f) else hoverFrac.coerceIn(0f, 1f))
            } else null
            if (previewText != null) {
                val previewFrac = if (isDragging) value.coerceIn(0f, 1f) else hoverFrac.coerceIn(0f, 1f)
                val xPx = (previewFrac * sliderWidthPx).roundToInt()
                Popup(
                    alignment = Alignment.TopStart,
                    offset = IntOffset((xPx - 24).coerceAtLeast(0), -30)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val frac = value.coerceIn(0f, 1f)
                val trackH = if (isHovered || isDragging) 4.5.dp.toPx() else 3.5.dp.toPx()
                val cy = size.height / 2f
                val activeW = size.width * frac

                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
                if (activeW > 0f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(activeW, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                }
                if (thumbRadiusDp > 0f) {
                    drawCircle(
                        color = Color.White,
                        radius = thumbRadiusDp.dp.toPx(),
                        center = Offset(activeW.coerceIn(0f, size.width), cy)
                    )
                }
            }
        }
    }
}

@Composable
fun DesktopTrackRow(
    container: DesktopAppContainer,
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    indexLabel: String? = null,
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null,
    onEditTags: (() -> Unit)? = null
) {
    val strings = LocalDesktopStrings.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var menuExpanded by remember { mutableStateOf(false) }
    var menuOffset by remember { mutableStateOf(DpOffset.Zero) }
    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    val rowBg by animateColorAsState(
        when {
            isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
            isHovered -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> Color.Transparent
        }
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { rowSize = it }
            .clip(MaterialTheme.shapes.small)
            .background(rowBg)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(track.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            val pos = event.changes.firstOrNull()?.position
                            event.changes.forEach { it.consume() }
                            menuOffset = if (pos != null && rowSize.width > 0) {
                                with(density) {
                                    val anchorLeftPx = rowSize.width - 48.dp.toPx()
                                    DpOffset((pos.x - anchorLeftPx).toDp(), (pos.y - rowSize.height).toDp())
                                }
                            } else {
                                DpOffset.Zero
                            }
                            menuExpanded = true
                        }
                    }
                }
            }
            .clickable(onClick = onPlay)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag("track_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (indexLabel != null) {
            Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                when {
                    isCurrent && isPlaying -> DesktopEqualizerVisualizer(
                        isPlaying = true,
                        barCount = 3,
                        barWidth = 3.dp,
                        maxBarHeight = 15.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    isHovered -> Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = strings.play,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    else -> Text(
                        text = indexLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Box(modifier = Modifier.size(44.dp)) {
            DesktopArtwork(
                container = container,
                uriOrPath = track.artworkUri,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize(),
                shape = MaterialTheme.shapes.extraSmall,
                iconSize = 20.dp,
                maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
            )
            if (isHovered) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCurrent && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1.4f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist.ifBlank { strings.unknownArtist },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = track.album.ifBlank { strings.unknownAlbum },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.9f)
        )

        Text(
            text = formatDurationMs(track.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp)
        )

        DesktopTooltip(text = if (isFavorite) strings.unfavorite else strings.favorite) {
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(36.dp).testTag("favorite_btn_${track.id}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isFavorite) strings.unfavorite else strings.favorite,
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Box {
            IconButton(
                onClick = {
                    menuOffset = DpOffset.Zero
                    menuExpanded = true
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (menuExpanded) {
                val rowScope = rememberCoroutineScope()
                val syncSnap by container.syncManager.state.collectAsState()
                val settingsSnap by container.settingsStore.settings.collectAsState()
                val remoteTarget = remember(syncSnap.room, settingsSnap.syncDeviceId) {
                    syncSnap.room?.devices.orEmpty().firstOrNull { it.deviceId != settingsSnap.syncDeviceId }
                }
                DropdownMenu(
                    expanded = true,
                    offset = menuOffset,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(strings.playNextInQueue) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null) },
                        onClick = {
                            menuExpanded = false
                            container.playbackController.playNextInQueue(track)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.addToQueue) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(strings.addToPlaylist) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        }
                    )
                    if (onEditTags != null) {
                        DropdownMenuItem(
                            text = { Text(strings.editTagsAction) },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = {
                                menuExpanded = false
                                onEditTags()
                            }
                        )
                    }
                    if (track.filePath.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text(strings.openContainingFolder) },
                            leadingIcon = { Icon(Icons.Filled.FolderOpen, null) },
                            onClick = {
                                menuExpanded = false
                                DesktopPlatformUtils.revealFileInFileManager(File(track.filePath))
                            }
                        )
                    }
                    if (remoteTarget != null) {
                        val jamT = SyncJamTrack(track.title, track.artist, track.album, track.durationMs)
                        DropdownMenuItem(
                            text = { Text(strings.playOnDevice(remoteTarget.deviceName)) },
                            leadingIcon = {
                                Icon(if (remoteTarget.platform.isDesktop) Icons.Filled.Laptop else Icons.Filled.Smartphone, null)
                            },
                            onClick = {
                                menuExpanded = false
                                rowScope.launch {
                                    container.syncManager.sendDeviceCommand(remoteTarget.deviceId, "play_track", 0L, jamT)
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.addToRemoteQueue(remoteTarget.deviceName)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                            onClick = {
                                menuExpanded = false
                                rowScope.launch {
                                    container.syncManager.sendDeviceCommand(remoteTarget.deviceId, "add_to_queue", 0L, jamT)
                                }
                            }
                        )
                    }
                    if (extraActionLabel != null && onExtraAction != null) {
                        DropdownMenuItem(
                            text = { Text(extraActionLabel) },
                            onClick = {
                                menuExpanded = false
                                onExtraAction()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(strings.hideTrack) },
                        leadingIcon = { Icon(Icons.Filled.VisibilityOff, null) },
                        onClick = {
                            menuExpanded = false
                            container.hideTrack(track.id)
                            container.showSnack(
                                message = strings.trackHiddenMessage(track.title),
                                actionLabel = strings.undoAction,
                                onAction = { container.unhideTrack(track.id) }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DesktopMiniPlayer(
    container: DesktopAppContainer,
    track: Track?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    volume: Float,
    shuffleEnabled: Boolean,
    repeatMode: DesktopRepeatMode,
    seedColor: Color? = null,
    isJamActive: Boolean = false,
    showSeekButtons: Boolean = true,
    remotePeers: List<SyncDeviceSnapshot> = emptyList(),
    controlledRemotePeer: SyncDeviceSnapshot? = null,
    localTracks: List<Track> = emptyList(),
    onSelectRemotePeer: (String?) -> Unit = {},
    onSendRemoteCommand: (deviceId: String, command: String, positionMs: Long) -> Unit = { _, _, _ -> },
    onHandoffFromPeer: (SyncDeviceSnapshot) -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekRelative: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: (() -> Unit)? = null,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onOpenLyrics: () -> Unit = onOpenFullPlayer,
    onOpenSync: () -> Unit = {},
    onToggleFloatingWindow: () -> Unit = {}
) {
    val strings = LocalDesktopStrings.current
    var connectMenuExpanded by remember { mutableStateOf(false) }
    val syncState by container.syncManager.state.collectAsState()

    // Live 250ms clock while a peer device is playing so Connect scrubber/timestamp ticks smoothly.
    var remoteClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val anyPeerPlaying = remotePeers.any { it.listeningState?.isPlaying == true } || syncState.activeJam?.isPlaying == true
    LaunchedEffect(anyPeerPlaying, remotePeers, syncState.activeJam?.rev) {
        if (anyPeerPlaying) {
            while (true) {
                remoteClockMs = System.currentTimeMillis()
                delay(300L)
            }
        } else {
            remoteClockMs = System.currentTimeMillis()
        }
    }

    val remoteLs = controlledRemotePeer?.listeningState
    val isControllingRemote = controlledRemotePeer != null && remoteLs != null

    val matchedLocalForRemote = remember(remoteLs?.title, remoteLs?.artist, localTracks) {
        if (remoteLs == null) null
        else {
            val mid = SyncTrackMatcher.buildIndex(localTracks)
                .match(remoteLs.artist, remoteLs.title, remoteLs.durationMs)
                .localTrackId
            mid?.let { id -> localTracks.firstOrNull { it.id == id } }
        }
    }

    val remoteOnlineArtworkState by produceState<Pair<String, String?>>(
        initialValue = "" to null,
        key1 = isControllingRemote,
        key2 = remoteLs?.title,
        key3 = matchedLocalForRemote?.artworkUri
    ) {
        val key = "${isControllingRemote}|${remoteLs?.artist}|${remoteLs?.title}|${matchedLocalForRemote?.artworkUri}"
        val resolved = when {
            !isControllingRemote -> null
            !matchedLocalForRemote?.artworkUri.isNullOrBlank() -> matchedLocalForRemote?.artworkUri
            remoteLs!!.artworkUrl.startsWith("https://") -> remoteLs.artworkUrl
            else -> container.fetchOnlineArtworkUrl(remoteLs.artist, remoteLs.title, remoteLs.album)
        }
        value = key to resolved
    }
    val expectedCoverKey = "${isControllingRemote}|${remoteLs?.artist}|${remoteLs?.title}|${matchedLocalForRemote?.artworkUri}"
    val remoteOnlineArtwork = if (remoteOnlineArtworkState.first == expectedCoverKey) remoteOnlineArtworkState.second else null
    val isRemoteArtworkLoading = isControllingRemote &&
        matchedLocalForRemote?.artworkUri.isNullOrBlank() &&
        remoteLs?.artworkUrl?.startsWith("https://") != true &&
        remoteOnlineArtworkState.first != expectedCoverKey

    val activeJam = syncState.activeJam
    val isJamView = !isControllingRemote && activeJam != null &&
        (track == null || syncState.jamMissingTrack != null || syncState.jamFallbackDisplay != null)

    val activeTitle = when {
        isControllingRemote -> remoteLs!!.title
        isJamView -> activeJam!!.track.title
        else -> track?.title
    }
    val activeArtist = when {
        isControllingRemote -> remoteLs!!.artist
        isJamView -> activeJam!!.track.artist
        else -> track?.artist
    }
    val activeArtwork = when {
        isControllingRemote -> matchedLocalForRemote?.artworkUri ?: remoteOnlineArtwork
        isJamView -> syncState.jamFallbackDisplay?.artworkUrl ?: activeJam!!.track.artworkUrl.ifBlank { null }
        else -> track?.artworkUri
    }
    val activeIsPlaying = when {
        isControllingRemote -> remoteLs!!.isPlaying
        isJamView -> activeJam!!.isPlaying
        else -> isPlaying
    }
    val effectiveDur = when {
        isControllingRemote -> remoteLs!!.durationMs.coerceAtLeast(1L)
        isJamView -> activeJam!!.track.durationMs.coerceAtLeast(1L)
        else -> (durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L).coerceAtLeast(1L)
    }
    val rawPos = when {
        isControllingRemote -> remoteLs!!.estimatedPositionMs(remoteClockMs)
        isJamView -> activeJam!!.expectedPositionMs(remoteClockMs + syncState.jamClockOffsetMs)
        else -> positionMs
    }

    var isScrubbing by remember(activeTitle, isControllingRemote) { mutableStateOf(false) }
    var scrubMs by remember(activeTitle, isControllingRemote) { mutableStateOf(rawPos) }
    val displayPos = if (isScrubbing) scrubMs else rawPos.coerceIn(0L, effectiveDur)
    val hasActiveMedia = isControllingRemote || track != null || isJamActive

    val passiveConnectPeer = if (!isControllingRemote && !isJamActive) {
        remotePeers.firstOrNull { it.listeningState?.isPlaying == true }
            ?: if (track == null) remotePeers.firstOrNull() else null
    } else null

    val tintColor by animateColorAsState(
        when {
            isControllingRemote -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
            track != null -> (seedColor ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.11f)
            else -> Color.Transparent
        }
    )

    Surface(
        tonalElevation = 4.dp,
        shadowElevation = 12.dp,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(tintColor, Color.Transparent, tintColor.copy(alpha = 0.05f))))
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Spotify-Connect status strip: visible when controlling a peer OR another device is playing.
            if (isControllingRemote) {
                val peer = controlledRemotePeer!!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f))
                        .padding(horizontal = 18.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (peer.platform.isDesktop) Icons.Filled.Laptop else Icons.Filled.Smartphone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.controllingRemote(peer.deviceName),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { onHandoffFromPeer(peer) },
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(strings.continueHere, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onSelectRemotePeer(null) },
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(strings.backToThisPc, style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else if (passiveConnectPeer?.listeningState != null) {
                val peer = passiveConnectPeer
                val pls = peer.listeningState!!
                val peerPos = pls.estimatedPositionMs(remoteClockMs)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.11f))
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (peer.platform.isDesktop) Icons.Filled.Laptop else Icons.Filled.Smartphone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${if (pls.isPlaying) strings.playingOnDevice(peer.deviceName) else strings.pausedOnDevice(peer.deviceName)} • ${pls.title} — ${pls.artist}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (pls.durationMs > 0L) {
                        Text(
                            text = "${formatDurationMs(peerPos)} / ${formatDurationMs(pls.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onSendRemoteCommand(peer.deviceId, "previous", 0L) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = strings.previous, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { onSendRemoteCommand(peer.deviceId, if (pls.isPlaying) "pause" else "play", 0L) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            if (pls.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (pls.isPlaying) strings.pause else strings.play,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onSendRemoteCommand(peer.deviceId, "next", 0L) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Filled.SkipNext, contentDescription = strings.next, modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            onSelectRemotePeer(peer.deviceId)
                            onOpenFullPlayer()
                        },
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(strings.switchControlToDevice, style = MaterialTheme.typography.labelSmall)
                    }
                    FilledTonalButton(
                        onClick = { onHandoffFromPeer(peer) },
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(strings.continueHere, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left: Track info & cover
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = hasActiveMedia, onClick = onOpenFullPlayer)
                        .padding(4.dp)
                        .testTag("mini_player_track_info"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DesktopArtwork(
                        container = container,
                        uriOrPath = activeArtwork,
                        contentDescription = activeTitle,
                        modifier = Modifier.size(54.dp),
                        shape = MaterialTheme.shapes.small,
                        iconSize = 24.dp,
                        isLoading = isRemoteArtworkLoading,
                        maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeTitle ?: strings.nothingPlaying,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeArtist?.ifBlank { strings.unknownArtist } ?: strings.appName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Center: Controls & expressive scrubber (drives local OR controlled remote device!)
                Column(
                    modifier = Modifier.weight(1.65f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DesktopTooltip(text = strings.shuffle) {
                            IconButton(
                                onClick = onToggleShuffle,
                                enabled = !isControllingRemote,
                                modifier = Modifier.size(36.dp).testTag("mini_shuffle_btn")
                            ) {
                                Icon(
                                    Icons.Filled.Shuffle,
                                    contentDescription = strings.shuffle,
                                    tint = if (!isControllingRemote && shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        DesktopTooltip(text = strings.previous) {
                            IconButton(
                                onClick = {
                                    if (isControllingRemote) onSendRemoteCommand(controlledRemotePeer!!.deviceId, "previous", 0L)
                                    else onPrevious()
                                },
                                enabled = hasActiveMedia,
                                modifier = Modifier.size(38.dp).testTag("mini_prev_btn")
                            ) {
                                Icon(Icons.Filled.SkipPrevious, contentDescription = strings.previous)
                            }
                        }
                        if (showSeekButtons) {
                            DesktopTooltip(text = strings.rewind10) {
                                IconButton(
                                    onClick = {
                                        if (isControllingRemote) {
                                            val target = (displayPos - 10_000L).coerceAtLeast(0L)
                                            onSendRemoteCommand(controlledRemotePeer!!.deviceId, "seek", target)
                                        } else {
                                            onSeekRelative(-10_000L)
                                        }
                                    },
                                    enabled = hasActiveMedia,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Replay10,
                                        contentDescription = strings.rewind10,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                        DesktopTooltip(text = if (activeIsPlaying) "${strings.pause} (Space)" else "${strings.play} (Space)") {
                            val btnColor = if (isControllingRemote) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                            val iconTint = if (isControllingRemote) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary
                            Surface(
                                onClick = {
                                    if (isControllingRemote) {
                                        onSendRemoteCommand(
                                            controlledRemotePeer!!.deviceId,
                                            if (activeIsPlaying) "pause" else "play",
                                            0L
                                        )
                                    } else {
                                        onTogglePlayPause()
                                    }
                                },
                                enabled = hasActiveMedia,
                                shape = CircleShape,
                                color = if (hasActiveMedia) btnColor else btnColor.copy(alpha = 0.38f),
                                contentColor = if (hasActiveMedia) iconTint else iconTint.copy(alpha = 0.6f),
                                modifier = Modifier.size(44.dp).testTag("mini_play_pause_btn")
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (activeIsPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (activeIsPlaying) strings.pause else strings.play,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .offset(x = if (activeIsPlaying) 0.dp else 1.dp)
                                    )
                                }
                            }
                        }
                        if (showSeekButtons) {
                            DesktopTooltip(text = strings.forward10) {
                                IconButton(
                                    onClick = {
                                        if (isControllingRemote) {
                                            val target = (displayPos + 10_000L).coerceAtMost(effectiveDur)
                                            onSendRemoteCommand(controlledRemotePeer!!.deviceId, "seek", target)
                                        } else {
                                            onSeekRelative(10_000L)
                                        }
                                    },
                                    enabled = hasActiveMedia,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Forward10,
                                        contentDescription = strings.forward10,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                        DesktopTooltip(text = strings.next) {
                            IconButton(
                                onClick = {
                                    if (isControllingRemote) onSendRemoteCommand(controlledRemotePeer!!.deviceId, "next", 0L)
                                    else onNext()
                                },
                                enabled = hasActiveMedia,
                                modifier = Modifier.size(38.dp).testTag("mini_next_btn")
                            ) {
                                Icon(Icons.Filled.SkipNext, contentDescription = strings.next)
                            }
                        }
                        DesktopTooltip(text = strings.repeat) {
                            IconButton(
                                onClick = onCycleRepeat,
                                enabled = !isControllingRemote,
                                modifier = Modifier.size(36.dp).testTag("mini_repeat_btn")
                            ) {
                                Icon(
                                    imageVector = if (repeatMode == DesktopRepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                    contentDescription = strings.repeat,
                                    tint = if (!isControllingRemote && repeatMode != DesktopRepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formatDurationMs(displayPos),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(42.dp)
                            )
                            DesktopSlimSlider(
                                value = (displayPos.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f),
                                onValueChange = { frac ->
                                    isScrubbing = true
                                    scrubMs = (frac * effectiveDur.toFloat()).toLong()
                                },
                                onValueChangeFinished = {
                                    if (isControllingRemote) {
                                        onSendRemoteCommand(controlledRemotePeer!!.deviceId, "seek", scrubMs)
                                    } else {
                                        onSeek(scrubMs)
                                    }
                                    isScrubbing = false
                                },
                                enabled = hasActiveMedia,
                                activeColor = if (isControllingRemote) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                hoverPreviewLabel = { frac -> formatDurationMs((frac * effectiveDur.toFloat()).toLong()) },
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatDurationMs(if (isControllingRemote) remoteLs!!.durationMs else (durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(42.dp)
                            )
                        }
                    }
                }

                // Right: Devices Connect switcher + Live Jam + Lyrics + Volume + Expand
                Row(
                    modifier = Modifier.weight(0.95f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    if (remotePeers.isNotEmpty() || isControllingRemote) {
                        Box {
                            IconButton(
                                onClick = { connectMenuExpanded = true },
                                modifier = Modifier.size(36.dp).testTag("mini_connect_devices_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Devices,
                                    contentDescription = strings.connectDevices,
                                    tint = when {
                                        isControllingRemote -> MaterialTheme.colorScheme.tertiary
                                        anyPeerPlaying -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = connectMenuExpanded,
                                onDismissRequest = { connectMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.thisDevice, fontWeight = if (!isControllingRemote) FontWeight.Bold else FontWeight.Normal) },
                                    leadingIcon = { Icon(Icons.Filled.Laptop, null) },
                                    trailingIcon = if (!isControllingRemote) {
                                        { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                    } else null,
                                    onClick = {
                                        connectMenuExpanded = false
                                        onSelectRemotePeer(null)
                                    }
                                )
                                remotePeers.forEach { peer ->
                                    val isSelected = controlledRemotePeer?.deviceId == peer.deviceId
                                    val pls = peer.listeningState
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(peer.deviceName, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
                                                if (pls != null) {
                                                    Text(
                                                        text = "${pls.title} • ${pls.artist}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                if (peer.platform.isDesktop) Icons.Filled.Laptop else Icons.Filled.Smartphone,
                                                null,
                                                tint = if (pls?.isPlaying == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        trailingIcon = if (isSelected) {
                                            { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.tertiary) }
                                        } else null,
                                        onClick = {
                                            connectMenuExpanded = false
                                            onSelectRemotePeer(peer.deviceId)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (isJamActive) {
                        DesktopTooltip(text = strings.liveJamTitle) {
                            IconButton(onClick = onOpenSync, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Filled.Radio,
                                    contentDescription = strings.liveJamTitle,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    DesktopTooltip(text = strings.lyricsTab) {
                        IconButton(
                            onClick = onOpenLyrics,
                            enabled = hasActiveMedia,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Lyrics,
                                contentDescription = strings.lyricsTab,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    val latestVol by rememberUpdatedState(volume)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    if (ev.type == PointerEventType.Scroll) {
                                        val deltaY = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                        if (deltaY != 0f) {
                                            val step = if (deltaY < 0f) 0.05f else -0.05f
                                            onVolumeChange((latestVol + step).coerceIn(0f, 1f))
                                        }
                                    }
                                }
                            }
                        }
                    ) {
                        DesktopTooltip(text = "${strings.volume}: ${(volume * 100f).roundToInt()}% (Ctrl+M)") {
                            IconButton(
                                onClick = {
                                    if (onToggleMute != null) onToggleMute()
                                    else onVolumeChange(if (volume > 0.01f) 0f else 0.85f)
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = strings.volume,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        DesktopSlimSlider(
                            value = volume,
                            onValueChange = onVolumeChange,
                            hoverPreviewLabel = { frac -> "${(frac * 100f).roundToInt()}%" },
                            modifier = Modifier.width(96.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    DesktopTooltip(text = strings.floatingWindowLabel) {
                        IconButton(
                            onClick = onToggleFloatingWindow,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.PictureInPictureAlt,
                                contentDescription = strings.floatingWindowLabel,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    DesktopTooltip(text = "${strings.openPlayer} (Ctrl+L)") {
                        IconButton(
                            onClick = onOpenFullPlayer,
                            enabled = hasActiveMedia,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = if (hasActiveMedia) 0.14f else 0f))
                                .testTag("open_full_player_btn")
                        ) {
                            Icon(
                                Icons.Filled.OpenInFull,
                                contentDescription = strings.openPlayer,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    track: Track,
    onAddToPlaylist: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.addToPlaylist}: ${track.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(strings.playlistNameHint) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val clean = newName.trim()
                            if (clean.isNotBlank()) {
                                onCreateAndAdd(clean)
                                onDismiss()
                            }
                        },
                        enabled = newName.isNotBlank()
                    ) {
                        Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.create)
                    }
                }

                if (playlists.isNotEmpty()) {
                    HorizontalDivider()
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(playlists, key = { it.id }) { pl ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddToPlaylist(pl.id)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(pl.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        strings.tracksCount(pl.trackCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}
