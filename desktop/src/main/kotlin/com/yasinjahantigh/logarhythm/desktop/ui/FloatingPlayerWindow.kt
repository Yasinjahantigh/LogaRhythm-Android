package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettings
import com.yasinjahantigh.logarhythm.desktop.i18n.AppLanguage
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopActivePlaybackTarget
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopPlaybackTarget
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopTargetSource
import com.yasinjahantigh.logarhythm.desktop.theme.LogaRhythmDesktopTheme
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsInstrumentalDetector
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.awt.Cursor
import java.awt.Dimension

/**
 * Spotify-style always-on-top compact floating mini-player window for Windows & Linux Desktop.
 * Mirrors and controls phone/peer playback when the laptop itself is idle.
 */
@OptIn(FlowPreview::class)
@Composable
fun FloatingPlayerWindow(
    container: DesktopAppContainer,
    strings: DesktopStrings,
    controlledRemoteDeviceId: String? = null,
    onClose: () -> Unit,
    onExpandMain: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val settings by container.settingsStore.settings.collectAsState()
    val localTrack by container.playbackController.currentTrack.collectAsState()
    val localIsPlaying by container.playbackController.isPlaying.collectAsState()
    val localPositionMs by container.playbackController.positionMs.collectAsState()
    val localDurationMs by container.playbackController.durationMs.collectAsState()
    val localTracks by container.visibleTracks.collectAsState()
    val syncState by container.syncManager.state.collectAsState()
    val seedColor by container.seedArtworkColor.collectAsState()

    val remotePeers = remember(syncState.room, settings.syncDeviceId) {
        DesktopActivePlaybackTarget.filterAndSortRemotePeers(syncState.room?.devices, settings.syncDeviceId)
    }
    val controlledRemotePeer = remember(remotePeers, controlledRemoteDeviceId) {
        controlledRemoteDeviceId?.let { targetId -> remotePeers.firstOrNull { it.deviceId == targetId } }
    }

    var clockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showFloatingLyrics by remember { mutableStateOf(false) }
    val lyricsState by container.lyricsManager.state.collectAsState()
    val hasJamMissing = syncState.jamMissingTrack != null || syncState.jamFallbackDisplay != null
    val target = remember(
        localTrack,
        localIsPlaying,
        localPositionMs,
        localDurationMs,
        localTracks,
        remotePeers,
        controlledRemotePeer,
        syncState.activeJam,
        syncState.jamRole,
        syncState.jamClockOffsetMs,
        hasJamMissing,
        syncState.jamFallbackDisplay?.artworkUrl,
        clockMs
    ) {
        DesktopActivePlaybackTarget.select(
            localTrack = localTrack,
            localIsPlaying = localIsPlaying,
            localPositionMs = localPositionMs,
            localDurationMs = localDurationMs,
            localTracks = localTracks,
            remotePeers = remotePeers,
            controlledRemotePeer = controlledRemotePeer,
            activeJam = syncState.activeJam,
            jamRole = syncState.jamRole,
            jamClockOffsetMs = syncState.jamClockOffsetMs,
            nowMs = clockMs,
            hasJamMissingTrack = hasJamMissing,
            jamFallbackArtworkUrl = syncState.jamFallbackDisplay?.artworkUrl
        )
    }

    LaunchedEffect(target.source, target.title, target.artist, localTrack?.id) {
        if (target.source == DesktopTargetSource.LOCAL && localTrack != null) {
            container.lyricsManager.loadForTrack(localTrack, forceOnline = false)
        } else if (!target.title.isNullOrBlank()) {
            container.lyricsManager.loadForRemoteMetadata(
                title = target.title,
                artist = target.artist.orEmpty(),
                album = target.album.orEmpty(),
                durationMs = target.durationMs,
                forceOnline = false
            )
        }
    }

    LaunchedEffect(target.source, target.isPlaying, target.title) {
        if (target.source != DesktopTargetSource.LOCAL && target.isPlaying) {
            while (true) {
                clockMs = System.currentTimeMillis()
                delay(250L)
            }
        } else {
            clockMs = System.currentTimeMillis()
        }
    }

    val expectedCoverKey = "${target.source}|${target.artist}|${target.title}|${target.artworkHint}"
    val resolvedArtworkState by produceState<Pair<String, String?>>(
        initialValue = "" to null,
        key1 = expectedCoverKey
    ) {
        val url = when {
            !target.artworkHint.isNullOrBlank() -> target.artworkHint
            target.isRemote && !target.title.isNullOrBlank() -> container.fetchOnlineArtworkUrl(
                artist = target.artist.orEmpty(),
                title = target.title,
                album = target.album.orEmpty()
            )
            else -> null
        }
        value = expectedCoverKey to url
    }
    val displayArtwork = if (resolvedArtworkState.first == expectedCoverKey) {
        resolvedArtworkState.second ?: target.artworkHint
    } else {
        target.artworkHint
    }

    val initialFloating = remember { container.settingsStore.current }
    val startPos = if (initialFloating.floatingWindowX >= 0f && initialFloating.floatingWindowY >= 0f) {
        WindowPosition(initialFloating.floatingWindowX.dp, initialFloating.floatingWindowY.dp)
    } else {
        WindowPosition(Alignment.BottomEnd)
    }
    val winState = rememberWindowState(
        position = startPos,
        size = DpSize(
            initialFloating.floatingWindowWidth.coerceIn(260f, 780f).dp,
            initialFloating.floatingWindowHeight.coerceIn(86f, 440f).dp
        )
    )

    LaunchedEffect(winState) {
        snapshotFlow { winState.position to winState.size }
            .debounce(450L)
            .collect { (pos, size) ->
                container.updateSettings {
                    it.copy(
                        floatingWindowX = if (pos is WindowPosition.Absolute) pos.x.value else it.floatingWindowX,
                        floatingWindowY = if (pos is WindowPosition.Absolute) pos.y.value else it.floatingWindowY,
                        floatingWindowWidth = size.width.value.coerceIn(260f, 780f),
                        floatingWindowHeight = size.height.value.coerceIn(86f, 440f)
                    )
                }
            }
    }

    Window(
        onCloseRequest = onClose,
        state = winState,
        title = "LogaRhythm Mini Player",
        undecorated = true,
        transparent = true,
        alwaysOnTop = true,
        resizable = true
    ) {
        window.minimumSize = Dimension(260, 86)
        window.maximumSize = Dimension(780, 440)
        val density = LocalDensity.current
        LogaRhythmDesktopTheme(
            themeMode = settings.themeMode,
            themeStyle = settings.themeStyle,
            themePresetId = settings.themePresetId,
            cornerRoundness = settings.cornerRoundness,
            appFont = settings.appFont,
            isRtl = AppLanguage.fromCode(settings.language).isRtl,
            seedArtworkColor = seedColor,
            customAccentColor = Color(settings.customAccentHex)
        ) {
            val cs = MaterialTheme.colorScheme
            val progress = if (target.durationMs > 0L) {
                (target.positionMs.toFloat() / target.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val accentColor = if (target.isRemote) cs.tertiary else cs.primary
            val onAccentColor = if (target.isRemote) cs.onTertiary else cs.onPrimary
            val accentTint = if (target.isRemote) cs.tertiaryContainer else cs.primaryContainer
            val subText = buildString {
                append(target.artist?.takeIf { it.isNotBlank() } ?: "LogaRhythm")
                if (target.isRemote && !target.deviceName.isNullOrBlank()) {
                    append(" • ")
                    append(target.deviceName)
                }
            }

            val activeLyrics = lyricsState.lyrics ?: syncState.jamFallbackDisplay?.lyrics
            val activeLyricState = remember(activeLyrics, target.positionMs) {
                resolveFloatingLyricState(activeLyrics, target.positionMs)
            }

            val persistWindowBounds = {
                container.settingsStore.update {
                    it.copy(
                        floatingWindowX = winState.position.x.value,
                        floatingWindowY = winState.position.y.value,
                        floatingWindowWidth = winState.size.width.value.coerceIn(260f, 780f),
                        floatingWindowHeight = winState.size.height.value.coerceIn(86f, 440f)
                    )
                }
            }

            val togglePlayPause = {
                val remoteId = target.deviceId
                if (target.isRemote && remoteId != null) {
                    scope.launch {
                        container.syncManager.sendDeviceCommand(
                            remoteId,
                            if (target.isPlaying) "pause" else "play"
                        )
                    }
                    Unit
                } else {
                    container.playbackController.togglePlayPause()
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cs.surfaceContainerHigh.copy(alpha = 0.96f),
                border = BorderStroke(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            accentColor.copy(alpha = 0.30f),
                            cs.outlineVariant.copy(alpha = 0.45f)
                        )
                    )
                ),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    WindowDraggableArea(modifier = Modifier.fillMaxSize()) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            accentTint.copy(alpha = 0.34f),
                                            cs.surfaceContainerHigh.copy(alpha = 0.96f),
                                            cs.surfaceContainer.copy(alpha = 0.98f)
                                        )
                                    )
                                )
                                .padding(horizontal = 13.dp, vertical = 10.dp)
                        ) {
                            val isCompactStrip = maxHeight < 114.dp || maxWidth < 295.dp
                            val isTallExpanded = maxHeight >= 164.dp

                            if (isCompactStrip) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                                        modifier = Modifier.fillMaxWidth().weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .border(1.dp, cs.onSurface.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                                        ) {
                                            DesktopArtwork(
                                                container = container,
                                                uriOrPath = displayArtwork,
                                                contentDescription = target.title,
                                                modifier = Modifier.fillMaxSize(),
                                                shape = RoundedCornerShape(10.dp),
                                                maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = target.title ?: strings.nothingPlaying,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = subText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Surface(
                                            onClick = togglePlayPause,
                                            enabled = target.hasMedia,
                                            shape = CircleShape,
                                            color = accentColor,
                                            contentColor = onAccentColor,
                                            shadowElevation = 3.dp,
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (target.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (target.isPlaying) strings.pause else strings.play,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        FloatingWindowActionPill(
                                            compact = true,
                                            showLyricsActive = showFloatingLyrics,
                                            accentColor = accentColor,
                                            surfaceColor = cs.surface,
                                            iconTint = cs.onSurfaceVariant,
                                            strings = strings,
                                            onToggleLyrics = { showFloatingLyrics = !showFloatingLyrics },
                                            onExpand = {
                                                persistWindowBounds()
                                                onExpandMain()
                                            },
                                            onClose = {
                                                persistWindowBounds()
                                                onClose()
                                            }
                                        )
                                    }
                                    FloatingProgressBar(
                                        progress = progress,
                                        accentColor = accentColor,
                                        trackColor = cs.onSurface.copy(alpha = 0.10f),
                                        height = 3.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val artSize = if (isTallExpanded) 62.dp else 52.dp
                                        Box(
                                            modifier = Modifier
                                                .size(artSize)
                                                .border(1.dp, cs.onSurface.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                        ) {
                                            DesktopArtwork(
                                                container = container,
                                                uriOrPath = displayArtwork,
                                                contentDescription = target.title,
                                                modifier = Modifier.fillMaxSize(),
                                                shape = RoundedCornerShape(12.dp),
                                                maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
                                            )
                                            if (target.isPlaying) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(3.dp)
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(cs.surface.copy(alpha = 0.85f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    DesktopEqualizerVisualizer(
                                                        isPlaying = true,
                                                        barCount = 3,
                                                        barWidth = 2.dp,
                                                        maxBarHeight = 10.dp,
                                                        color = accentColor
                                                    )
                                                }
                                            }
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = target.title ?: strings.nothingPlaying,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (target.isRemote) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(cs.tertiary)
                                                    )
                                                }
                                                Text(
                                                    text = subText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = cs.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        FloatingWindowActionPill(
                                            compact = false,
                                            showLyricsActive = showFloatingLyrics,
                                            accentColor = accentColor,
                                            surfaceColor = cs.surface,
                                            iconTint = cs.onSurfaceVariant,
                                            strings = strings,
                                            onToggleLyrics = { showFloatingLyrics = !showFloatingLyrics },
                                            onExpand = {
                                                persistWindowBounds()
                                                onExpandMain()
                                            },
                                            onClose = {
                                                persistWindowBounds()
                                                onClose()
                                            }
                                        )
                                    }

                                    if (isTallExpanded && (activeLyricState.currentLine != null || activeLyricState.isInstrumental)) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = cs.surface.copy(alpha = 0.44f),
                                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.16f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                if (activeLyricState.isInstrumental) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.MusicNote,
                                                            contentDescription = strings.lyricsInstrumental,
                                                            tint = accentColor,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                        Text(
                                                            text = strings.lyricsInstrumental,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = accentColor,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                } else {
                                                    AnimatedContent(
                                                        targetState = activeLyricState.currentLine.orEmpty(),
                                                        transitionSpec = {
                                                            (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 })
                                                                .togetherWith(fadeOut(tween(160)))
                                                        },
                                                        label = "mini_lyric_line"
                                                    ) { lineText ->
                                                        Text(
                                                            text = lineText,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = accentColor,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                activeLyricState.nextLine?.let { nextLine ->
                                                    Text(
                                                        text = nextLine,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = cs.onSurfaceVariant.copy(alpha = 0.8f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = formatDurationMs(target.positionMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                                                modifier = Modifier.width(42.dp)
                                            )
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        val remoteId = target.deviceId
                                                        if (target.isRemote && remoteId != null) {
                                                            scope.launch { container.syncManager.sendDeviceCommand(remoteId, "previous") }
                                                        } else {
                                                            container.playbackController.playPrevious()
                                                        }
                                                    },
                                                    enabled = target.hasMedia,
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Rounded.SkipPrevious, contentDescription = strings.previous, modifier = Modifier.size(20.dp))
                                                }
                                                Surface(
                                                    onClick = togglePlayPause,
                                                    enabled = target.hasMedia,
                                                    shape = CircleShape,
                                                    color = accentColor,
                                                    contentColor = onAccentColor,
                                                    shadowElevation = 4.dp,
                                                    modifier = Modifier.padding(horizontal = 10.dp).size(36.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = if (target.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                            contentDescription = if (target.isPlaying) strings.pause else strings.play,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        val remoteId = target.deviceId
                                                        if (target.isRemote && remoteId != null) {
                                                            scope.launch { container.syncManager.sendDeviceCommand(remoteId, "next") }
                                                        } else {
                                                            container.playbackController.playNext(false)
                                                        }
                                                    },
                                                    enabled = target.hasMedia,
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Rounded.SkipNext, contentDescription = strings.next, modifier = Modifier.size(20.dp))
                                                }
                                            }
                                            Text(
                                                text = formatDurationMs(target.durationMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                                                textAlign = TextAlign.End,
                                                modifier = Modifier.width(42.dp)
                                            )
                                        }
                                        FloatingProgressBar(
                                            progress = progress,
                                            accentColor = accentColor,
                                            trackColor = cs.onSurface.copy(alpha = 0.10f),
                                            height = 3.5.dp,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FloatingResizeHandle(
                        modifier = Modifier.align(Alignment.BottomEnd),
                        tint = cs.onSurfaceVariant.copy(alpha = 0.45f),
                        onDrag = { dxPx, dyPx ->
                            val dx = with(density) { dxPx.toDp() }
                            val dy = with(density) { dyPx.toDp() }
                            winState.size = DpSize(
                                width = (winState.size.width + dx).coerceIn(260.dp, 780.dp),
                                height = (winState.size.height + dy).coerceIn(86.dp, 440.dp)
                            )
                        }
                    )
                }
            }
        }
    }

    if (showFloatingLyrics) {
        DesktopFloatingLyricsWindow(
            settings = settings,
            seedColor = seedColor,
            strings = strings,
            target = target,
            lyrics = lyricsState.lyrics ?: syncState.jamFallbackDisplay?.lyrics,
            onClose = { showFloatingLyrics = false }
        )
    }
}

private data class FloatingLyricState(
    val currentLine: String?,
    val nextLine: String?,
    val isInstrumental: Boolean
)

private fun resolveFloatingLyricState(lyrics: Lyrics?, positionMs: Long): FloatingLyricState {
    if (lyrics == null || lyrics.isEmpty) return FloatingLyricState(null, null, false)
    val synced = lyrics.lines
    if (synced.isNotEmpty()) {
        val adjPos = positionMs + lyrics.offsetMs
        val idx = synced.indexOfLast { it.timestampMs <= adjPos }
        if (idx < 0) {
            val firstText = synced.firstOrNull()?.text?.takeIf { !LyricsInstrumentalDetector.isInstrumentalMarker(it) }
            val secondText = synced.getOrNull(1)?.text?.takeIf { !LyricsInstrumentalDetector.isInstrumentalMarker(it) }
            return FloatingLyricState(firstText, secondText, firstText == null)
        }
        val rawCur = synced.getOrNull(idx)?.text.orEmpty()
        val isInstrumental = LyricsInstrumentalDetector.isInstrumentalMarker(rawCur)
        val cur = if (isInstrumental) null else rawCur.trim()
        val next = synced.drop(idx + 1)
            .firstOrNull { !LyricsInstrumentalDetector.isInstrumentalMarker(it.text) }
            ?.text
            ?.trim()
        return FloatingLyricState(cur, next, isInstrumental)
    }
    val plain = lyrics.plainText?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    return FloatingLyricState(plain.firstOrNull(), plain.getOrNull(1), false)
}

@Composable
private fun FloatingWindowActionPill(
    compact: Boolean,
    showLyricsActive: Boolean,
    accentColor: Color,
    surfaceColor: Color,
    iconTint: Color,
    strings: DesktopStrings,
    onToggleLyrics: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit
) {
    val btnSize = if (compact) 25.dp else 27.dp
    val iconSize = if (compact) 14.dp else 15.dp
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = surfaceColor.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, iconTint.copy(alpha = 0.14f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
        ) {
            DesktopTooltip(text = strings.floatingLyrics) {
                Box(
                    modifier = Modifier
                        .size(btnSize)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (showLyricsActive) accentColor.copy(alpha = 0.18f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = onToggleLyrics, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = strings.floatingLyrics,
                            modifier = Modifier.size(iconSize),
                            tint = if (showLyricsActive) accentColor else iconTint
                        )
                    }
                }
            }
            DesktopTooltip(text = strings.openPlayer) {
                IconButton(onClick = onExpand, modifier = Modifier.size(btnSize)) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = strings.openPlayer, modifier = Modifier.size(iconSize), tint = iconTint)
                }
            }
            DesktopTooltip(text = strings.close) {
                IconButton(onClick = onClose, modifier = Modifier.size(btnSize)) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.close, modifier = Modifier.size(iconSize), tint = iconTint)
                }
            }
        }
    }
}

@Composable
private fun FloatingProgressBar(
    progress: Float,
    accentColor: Color,
    trackColor: Color,
    height: Dp,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "floating_progress"
    )
    Box(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animatedProgress)
                .clip(CircleShape)
                .background(accentColor)
        )
    }
}

@Composable
private fun FloatingResizeHandle(
    modifier: Modifier = Modifier,
    tint: Color,
    onDrag: (dxPx: Float, dyPx: Float) -> Unit
) {
    Box(
        modifier = modifier
            .size(16.dp)
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR)))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .drawBehind {
                val stroke = 1.4.dp.toPx()
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.42f, size.height * 0.82f),
                    end = Offset(size.width * 0.82f, size.height * 0.42f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.66f, size.height * 0.82f),
                    end = Offset(size.width * 0.82f, size.height * 0.66f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
    )
}

@Composable
private fun DesktopFloatingLyricsWindow(
    settings: DesktopSettings,
    seedColor: Color?,
    strings: DesktopStrings,
    target: DesktopPlaybackTarget,
    lyrics: Lyrics?,
    onClose: () -> Unit
) {
    val winState = rememberWindowState(
        position = WindowPosition(Alignment.BottomCenter),
        size = DpSize(480.dp, 128.dp)
    )
    val lyricState = remember(lyrics, target.positionMs) {
        resolveFloatingLyricState(lyrics, target.positionMs)
    }

    Window(
        onCloseRequest = onClose,
        state = winState,
        title = strings.floatingLyrics,
        undecorated = true,
        transparent = true,
        alwaysOnTop = true,
        resizable = true
    ) {
        window.minimumSize = Dimension(300, 86)
        window.maximumSize = Dimension(820, 240)
        val density = LocalDensity.current
        LogaRhythmDesktopTheme(
            themeMode = settings.themeMode,
            themeStyle = settings.themeStyle,
            themePresetId = settings.themePresetId,
            cornerRoundness = settings.cornerRoundness,
            appFont = settings.appFont,
            isRtl = AppLanguage.fromCode(settings.language).isRtl,
            seedArtworkColor = seedColor,
            customAccentColor = Color(settings.customAccentHex)
        ) {
            val cs = MaterialTheme.colorScheme
            val accentColor = if (target.isRemote) cs.tertiary else cs.primary
            val progress = if (target.durationMs > 0L) {
                (target.positionMs.toFloat() / target.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cs.surfaceContainerHigh.copy(alpha = 0.94f),
                border = BorderStroke(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            accentColor.copy(alpha = 0.35f),
                            cs.outlineVariant.copy(alpha = 0.45f)
                        )
                    )
                ),
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    WindowDraggableArea(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            accentColor.copy(alpha = 0.14f),
                                            cs.surfaceContainerHigh.copy(alpha = 0.96f)
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = cs.surface.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.25f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (target.isPlaying) {
                                            DesktopEqualizerVisualizer(
                                                isPlaying = true,
                                                barCount = 3,
                                                barWidth = 2.dp,
                                                maxBarHeight = 9.dp,
                                                color = accentColor
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.MusicNote,
                                                contentDescription = null,
                                                tint = accentColor,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        Text(
                                            text = listOfNotNull(
                                                target.title?.takeIf { it.isNotBlank() },
                                                target.artist?.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ").ifBlank { strings.floatingLyrics },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                DesktopTooltip(text = strings.close) {
                                    IconButton(
                                        onClick = onClose,
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.close,
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (lyricState.isInstrumental) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = strings.lyricsInstrumental,
                                            tint = accentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = strings.lyricsInstrumental,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor
                                        )
                                    }
                                } else {
                                    val primaryText = lyricState.currentLine ?: (target.title ?: strings.nothingPlaying)
                                    AnimatedContent(
                                        targetState = primaryText,
                                        transitionSpec = {
                                            (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 })
                                                .togetherWith(fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 4 })
                                        },
                                        label = "floating_lyric_primary"
                                    ) { text ->
                                        Text(
                                            text = text,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 17.sp,
                                                lineHeight = 24.sp
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = cs.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                lyricState.nextLine?.let { nextLine ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = nextLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            FloatingProgressBar(
                                progress = progress,
                                accentColor = accentColor,
                                trackColor = cs.onSurface.copy(alpha = 0.10f),
                                height = 2.5.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    FloatingResizeHandle(
                        modifier = Modifier.align(Alignment.BottomEnd),
                        tint = cs.onSurfaceVariant.copy(alpha = 0.45f),
                        onDrag = { dxPx, dyPx ->
                            val dx = with(density) { dxPx.toDp() }
                            val dy = with(density) { dyPx.toDp() }
                            winState.size = DpSize(
                                width = (winState.size.width + dx).coerceIn(300.dp, 820.dp),
                                height = (winState.size.height + dy).coerceIn(86.dp, 240.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}
