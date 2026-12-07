package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.i18n.AppLanguage
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopActivePlaybackTarget
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopTargetSource
import com.yasinjahantigh.logarhythm.desktop.theme.LogaRhythmDesktopTheme
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Spotify-style always-on-top compact floating mini-player window for Windows & Linux Desktop.
 * Mirrors and controls phone/peer playback when the laptop itself is idle.
 */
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
        syncState.room?.devices.orEmpty()
            .filter { it.deviceId != settings.syncDeviceId && it.listeningState != null }
            .sortedWith(
                compareByDescending<SyncDeviceSnapshot> { it.listeningState?.isPlaying == true }
                    .thenByDescending { it.listeningState?.updatedAtMs ?: 0L }
            )
    }
    val controlledRemotePeer = remember(remotePeers, controlledRemoteDeviceId) {
        controlledRemoteDeviceId?.let { targetId -> remotePeers.firstOrNull { it.deviceId == targetId } }
    }

    var clockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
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
            nowMs = clockMs
        )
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

    val startPos = if (settings.floatingWindowX >= 0f && settings.floatingWindowY >= 0f) {
        WindowPosition(settings.floatingWindowX.dp, settings.floatingWindowY.dp)
    } else {
        WindowPosition(Alignment.BottomEnd)
    }
    val winState = rememberWindowState(
        position = startPos,
        size = DpSize(356.dp, 132.dp)
    )

    Window(
        onCloseRequest = onClose,
        state = winState,
        title = "LogaRhythm Mini Player",
        undecorated = true,
        transparent = true,
        alwaysOnTop = true,
        resizable = false
    ) {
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
            val accentTint = if (target.isRemote) cs.tertiaryContainer else cs.primaryContainer
            val subText = buildString {
                append(target.artist?.takeIf { it.isNotBlank() } ?: "LogaRhythm")
                if (target.isRemote && !target.deviceName.isNullOrBlank()) {
                    append(" • ")
                    append(target.deviceName)
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cs.surfaceContainerHigh.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            ) {
                WindowDraggableArea(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        accentTint.copy(alpha = 0.28f),
                                        cs.surfaceContainerHigh
                                    )
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.size(56.dp)) {
                                DesktopArtwork(
                                    container = container,
                                    uriOrPath = displayArtwork,
                                    contentDescription = target.title,
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                if (target.isPlaying) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(3.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(cs.surface.copy(alpha = 0.8f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        DesktopEqualizerVisualizer(
                                            isPlaying = true,
                                            barCount = 3,
                                            barWidth = 2.dp,
                                            maxBarHeight = 10.dp,
                                            color = if (target.isRemote) cs.tertiary else cs.primary
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.title ?: strings.nothingPlaying,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    container.settingsStore.update {
                                        it.copy(
                                            floatingWindowX = winState.position.x.value,
                                            floatingWindowY = winState.position.y.value
                                        )
                                    }
                                    onExpandMain()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                            }
                            IconButton(
                                onClick = {
                                    container.settingsStore.update {
                                        it.copy(
                                            floatingWindowX = winState.position.x.value,
                                            floatingWindowY = winState.position.y.value
                                        )
                                    }
                                    onClose()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.close, modifier = Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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
                                    onClick = {
                                        val remoteId = target.deviceId
                                        if (target.isRemote && remoteId != null) {
                                            scope.launch {
                                                container.syncManager.sendDeviceCommand(
                                                    remoteId,
                                                    if (target.isPlaying) "pause" else "play"
                                                )
                                            }
                                        } else {
                                            container.playbackController.togglePlayPause()
                                        }
                                    },
                                    enabled = target.hasMedia,
                                    shape = CircleShape,
                                    color = if (target.isRemote) cs.tertiary else cs.primary,
                                    contentColor = if (target.isRemote) cs.onTertiary else cs.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp).size(34.dp)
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
                            LinearProgressIndicator(
                                progress = { progress },
                                color = if (target.isRemote) cs.tertiary else cs.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}
