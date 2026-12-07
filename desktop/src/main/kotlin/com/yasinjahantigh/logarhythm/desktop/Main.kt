package com.yasinjahantigh.logarhythm.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.yasinjahantigh.logarhythm.desktop.i18n.AppLanguage
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.desktop.i18n.stringsFor
import com.yasinjahantigh.logarhythm.desktop.theme.LogaRhythmDesktopTheme
import com.yasinjahantigh.logarhythm.desktop.ui.DesktopMiniPlayer
import com.yasinjahantigh.logarhythm.desktop.ui.DesktopStatsScreen
import com.yasinjahantigh.logarhythm.desktop.ui.DownloadScreen
import com.yasinjahantigh.logarhythm.desktop.ui.FloatingPlayerWindow
import com.yasinjahantigh.logarhythm.desktop.ui.FullPlayerOverlay
import com.yasinjahantigh.logarhythm.desktop.ui.FullPlayerRightTab
import com.yasinjahantigh.logarhythm.desktop.ui.HomeScreen
import com.yasinjahantigh.logarhythm.desktop.ui.LibraryScreen
import com.yasinjahantigh.logarhythm.desktop.ui.SettingsScreen
import com.yasinjahantigh.logarhythm.desktop.ui.SmartMixesScreen
import com.yasinjahantigh.logarhythm.desktop.ui.SyncJamScreen
import com.yasinjahantigh.logarhythm.desktop.windows.WindowsTaskbarMediaBridge
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import kotlinx.coroutines.launch
import java.awt.Dimension
import javax.imageio.ImageIO

private fun loadDesktopWindowIcon(): BitmapPainter? = runCatching {
    DesktopAppContainer::class.java.getResourceAsStream("/icons/logarhythm.png")?.use { stream ->
        ImageIO.read(stream)?.toComposeImageBitmap()?.let(::BitmapPainter)
    }
}.getOrNull()

fun main() = application {
    val container = remember { DesktopAppContainer() }
    DisposableEffect(Unit) {
        onDispose { container.close() }
    }

    val settings by container.settingsStore.settings.collectAsState()
    val seedArtworkColor by container.seedArtworkColor.collectAsState()
    val appLanguage = AppLanguage.fromCode(settings.language)
    val strings = remember(appLanguage) { stringsFor(appLanguage) }
    var showFullPlayer by remember { mutableStateOf(false) }
    var isWindowVisible by remember { mutableStateOf(true) }
    var showFloatingWindow by remember { mutableStateOf(false) }
    var controlledRemoteDeviceId by remember { mutableStateOf<String?>(null) }

    val appScope = rememberCoroutineScope()
    val tbTrack by container.playbackController.currentTrack.collectAsState()
    val tbPlaying by container.playbackController.isPlaying.collectAsState()
    val tbPos by container.playbackController.positionMs.collectAsState()
    val tbDur by container.playbackController.durationMs.collectAsState()
    val tbLocalTracks by container.visibleTracks.collectAsState()
    val tbSyncState by container.syncManager.state.collectAsState()
    val tbPeers = remember(tbSyncState.room, settings.syncDeviceId) {
        tbSyncState.room?.devices.orEmpty()
            .filter { it.deviceId != settings.syncDeviceId && it.listeningState != null }
            .sortedWith(
                compareByDescending<com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot> { it.listeningState?.isPlaying == true }
                    .thenByDescending { it.listeningState?.updatedAtMs ?: 0L }
            )
    }
    val tbControlledPeer = remember(tbPeers, controlledRemoteDeviceId) {
        controlledRemoteDeviceId?.let { id -> tbPeers.firstOrNull { it.deviceId == id } }
    }
    val activeTarget = remember(
        tbTrack,
        tbPlaying,
        tbPos,
        tbDur,
        tbLocalTracks,
        tbPeers,
        tbControlledPeer,
        tbSyncState.activeJam,
        tbSyncState.jamRole,
        tbSyncState.jamClockOffsetMs
    ) {
        com.yasinjahantigh.logarhythm.desktop.playback.DesktopActivePlaybackTarget.select(
            localTrack = tbTrack,
            localIsPlaying = tbPlaying,
            localPositionMs = tbPos,
            localDurationMs = tbDur,
            localTracks = tbLocalTracks,
            remotePeers = tbPeers,
            controlledRemotePeer = tbControlledPeer,
            activeJam = tbSyncState.activeJam,
            jamRole = tbSyncState.jamRole,
            jamClockOffsetMs = tbSyncState.jamClockOffsetMs
        )
    }
    val dispatchTargetCommand: (String) -> Unit = { cmd ->
        val remoteId = activeTarget.deviceId
        if (activeTarget.isRemote && remoteId != null) {
            val resolvedCmd = when (cmd) {
                "toggle" -> if (activeTarget.isPlaying) "pause" else "play"
                else -> cmd
            }
            appScope.launch { container.syncManager.sendDeviceCommand(remoteId, resolvedCmd) }
        } else {
            when (cmd) {
                "toggle" -> container.playbackController.togglePlayPause()
                "next" -> container.playbackController.playNext(false)
                "previous" -> container.playbackController.playPrevious()
            }
        }
    }

    val windowState = rememberWindowState(
        size = DpSize(1280.dp, 840.dp),
        position = WindowPosition(Alignment.Center)
    )

    val windowIcon = remember { loadDesktopWindowIcon() }
    val traySupported = remember {
        runCatching { java.awt.SystemTray.isSupported() && windowIcon != null }.getOrDefault(false)
    }

    if (traySupported && windowIcon != null) {
        Tray(
            icon = windowIcon,
            tooltip = strings.appName,
            onAction = { isWindowVisible = true },
            menu = {
                Item(strings.appName) { isWindowVisible = true }
                Separator()
                Item("${strings.play} / ${strings.pause}") { dispatchTargetCommand("toggle") }
                Item(strings.next) { dispatchTargetCommand("next") }
                Item(strings.previous) { dispatchTargetCommand("previous") }
                Separator()
                Item(strings.close) {
                    container.close()
                    exitApplication()
                }
            }
        )
    }

    Window(
        visible = isWindowVisible,
        onCloseRequest = {
            if (settings.minimizeToTray && traySupported) {
                isWindowVisible = false
            } else {
                container.close()
                exitApplication()
            }
        },
        state = windowState,
        title = strings.appName,
        icon = windowIcon,
        onPreviewKeyEvent = { ev ->
            if (ev.type != KeyEventType.KeyDown) return@Window false
            when {
                ev.key == Key.Escape && showFullPlayer -> {
                    showFullPlayer = false
                    true
                }
                ev.isCtrlPressed && ev.key == Key.P -> {
                    container.playbackController.togglePlayPause()
                    true
                }
                ev.isCtrlPressed && ev.key == Key.DirectionRight -> {
                    container.playbackController.playNext(false)
                    true
                }
                ev.isCtrlPressed && ev.key == Key.DirectionLeft -> {
                    container.playbackController.playPrevious()
                    true
                }
                else -> false
            }
        }
    ) {
        window.minimumSize = Dimension(1000, 660)

        val taskbarBridge = remember(window) {
            WindowsTaskbarMediaBridge(
                awtWindow = window,
                onPrevious = { dispatchTargetCommand("previous") },
                onTogglePlayPause = { dispatchTargetCommand("toggle") },
                onNext = { dispatchTargetCommand("next") }
            )
        }
        DisposableEffect(taskbarBridge) {
            taskbarBridge.attach()
            onDispose { taskbarBridge.dispose() }
        }
        LaunchedEffect(activeTarget.title, activeTarget.isPlaying, activeTarget.positionMs, activeTarget.durationMs) {
            val frac = if (activeTarget.durationMs > 0L) {
                (activeTarget.positionMs.toFloat() / activeTarget.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            taskbarBridge.updatePlaybackState(
                isPlaying = activeTarget.isPlaying,
                progressFraction = frac,
                hasTrack = activeTarget.hasMedia
            )
        }

        CompositionLocalProvider(LocalDesktopStrings provides strings) {
            LogaRhythmDesktopTheme(
                themeMode = settings.themeMode,
                themeStyle = settings.themeStyle,
                themePresetId = settings.themePresetId,
                cornerRoundness = settings.cornerRoundness,
                appFont = settings.appFont,
                isRtl = appLanguage.isRtl,
                seedArtworkColor = seedArtworkColor,
                customAccentColor = Color(settings.customAccentHex)
            ) {
                DesktopAppShell(
                    container = container,
                    showFullPlayer = showFullPlayer,
                    controlledRemoteDeviceId = controlledRemoteDeviceId,
                    onControlledRemoteDeviceIdChange = { controlledRemoteDeviceId = it },
                    onShowFullPlayerChange = { showFullPlayer = it },
                    onToggleFloatingWindow = { showFloatingWindow = !showFloatingWindow }
                )
            }
        }
    }

    if (showFloatingWindow) {
        FloatingPlayerWindow(
            container = container,
            strings = strings,
            controlledRemoteDeviceId = controlledRemoteDeviceId,
            onClose = { showFloatingWindow = false },
            onExpandMain = {
                isWindowVisible = true
                showFloatingWindow = false
            }
        )
    }
}

@Composable
private fun DesktopAppShell(
    container: DesktopAppContainer,
    showFullPlayer: Boolean,
    controlledRemoteDeviceId: String?,
    onControlledRemoteDeviceIdChange: (String?) -> Unit,
    onShowFullPlayerChange: (Boolean) -> Unit,
    onToggleFloatingWindow: () -> Unit = {}
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()
    var destination by remember { mutableStateOf(DesktopNavDestination.HOME) }
    var fullPlayerInitialTab by remember { mutableStateOf(FullPlayerRightTab.LYRICS) }
    var pendingPlaylistId by remember { mutableStateOf<Long?>(null) }
    val snackHostState = remember { SnackbarHostState() }

    val currentTrack by container.playbackController.currentTrack.collectAsState()
    val isPlaying by container.playbackController.isPlaying.collectAsState()
    val positionMs by container.playbackController.positionMs.collectAsState()
    val durationMs by container.playbackController.durationMs.collectAsState()
    val volume by container.playbackController.volume.collectAsState()
    val shuffleEnabled by container.playbackController.shuffleEnabled.collectAsState()
    val repeatMode by container.playbackController.repeatMode.collectAsState()
    val snackMessage by container.snackMessage.collectAsState()
    val seedColor by container.seedArtworkColor.collectAsState()
    val playlists by container.database.playlists.collectAsState()
    val localTracks by container.visibleTracks.collectAsState()
    val syncState by container.syncManager.state.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()

    val isPaired = !settings.syncRoomId.isNullOrBlank() && !settings.syncRoomSecret.isNullOrBlank()
    val isJamActive = syncState.activeJam != null

    val remotePeers = remember(syncState.room, settings.syncDeviceId) {
        syncState.room?.devices.orEmpty()
            .filter { it.deviceId != settings.syncDeviceId && it.listeningState != null }
            .sortedWith(
                compareByDescending<com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot> { it.listeningState?.isPlaying == true }
                    .thenByDescending { it.listeningState?.updatedAtMs ?: 0L }
            )
    }
    val controlledRemotePeer = remember(remotePeers, controlledRemoteDeviceId) {
        controlledRemoteDeviceId?.let { targetId -> remotePeers.firstOrNull { it.deviceId == targetId } }
    }

    LaunchedEffect(snackMessage) {
        val msg = snackMessage ?: return@LaunchedEffect
        snackHostState.showSnackbar(msg)
        container.clearSnack()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackHostState) },
            bottomBar = {
                DesktopMiniPlayer(
                    container = container,
                    track = currentTrack,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    volume = volume,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    seedColor = seedColor,
                    isJamActive = isJamActive,
                    showSeekButtons = settings.showPlayerSeekButtons,
                    remotePeers = remotePeers,
                    controlledRemotePeer = controlledRemotePeer,
                    localTracks = localTracks,
                    onSelectRemotePeer = onControlledRemoteDeviceIdChange,
                    onSendRemoteCommand = { targetId, command, posMs ->
                        scope.launch {
                            container.syncManager.sendDeviceCommand(
                                targetDeviceId = targetId,
                                command = command,
                                positionMs = posMs
                            )
                        }
                    },
                    onHandoffFromPeer = { peer ->
                        val ls = peer.listeningState ?: return@DesktopMiniPlayer
                        scope.launch {
                            val matchId = SyncTrackMatcher.buildIndex(localTracks)
                                .match(ls.artist, ls.title, ls.durationMs).localTrackId
                            container.syncManager.handoffFromPeer(peer.deviceId, ls, matchId)
                            onControlledRemoteDeviceIdChange(null)
                        }
                    },
                    onTogglePlayPause = { container.playbackController.togglePlayPause() },
                    onNext = { container.playbackController.playNext(false) },
                    onPrevious = { container.playbackController.playPrevious() },
                    onSeek = { container.playbackController.seekTo(it) },
                    onSeekRelative = { container.playbackController.seekRelative(it) },
                    onVolumeChange = { container.playbackController.setVolume(it) },
                    onToggleShuffle = { container.playbackController.toggleShuffle() },
                    onCycleRepeat = { container.playbackController.cycleRepeatMode() },
                    onOpenFullPlayer = {
                        if (currentTrack != null || controlledRemotePeer != null || isJamActive) {
                            fullPlayerInitialTab = FullPlayerRightTab.LYRICS
                            onShowFullPlayerChange(true)
                        }
                    },
                    onOpenLyrics = {
                        if (currentTrack != null || controlledRemotePeer != null || isJamActive) {
                            fullPlayerInitialTab = FullPlayerRightTab.LYRICS
                            onShowFullPlayerChange(true)
                        }
                    },
                    onOpenSync = {
                        onShowFullPlayerChange(false)
                        destination = DesktopNavDestination.SYNC
                    },
                    onToggleFloatingWindow = onToggleFloatingWindow
                )
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                Row(modifier = Modifier.fillMaxSize()) {
                // Sleek Desktop Sidebar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.width(248.dp).fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 18.dp)
                    ) {
                        // Brand header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.tertiary
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = strings.appName,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "v${DesktopAppContainer.APP_VERSION}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        val navItems = listOf(
                            Triple(DesktopNavDestination.HOME, Icons.Filled.Home, strings.navHome),
                            Triple(DesktopNavDestination.LIBRARY, Icons.Filled.LibraryMusic, strings.navLibrary),
                            Triple(DesktopNavDestination.SMART_MIXES, Icons.Filled.AutoAwesome, strings.navSmartMixes),
                            Triple(DesktopNavDestination.STATS, Icons.Filled.BarChart, strings.navStats),
                            Triple(DesktopNavDestination.DOWNLOADS, Icons.Filled.CloudDownload, strings.navDownloads),
                            Triple(DesktopNavDestination.SYNC, Icons.Filled.Sync, strings.navSync),
                            Triple(DesktopNavDestination.SETTINGS, Icons.Filled.Settings, strings.navSettings)
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            navItems.forEach { (dest, icon, label) ->
                                val selected = destination == dest && !showFullPlayer
                                SidebarNavItem(
                                    icon = icon,
                                    label = label,
                                    selected = selected,
                                    showLiveBadge = dest == DesktopNavDestination.SYNC && (isJamActive || isPaired),
                                    badgeColor = if (isJamActive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                    onClick = {
                                        onShowFullPlayerChange(false)
                                        if (dest != DesktopNavDestination.LIBRARY) {
                                            pendingPlaylistId = null
                                        }
                                        destination = dest
                                    },
                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                )
                            }
                        }

                        // Live Jam sidebar pill when active
                        val activeJam = syncState.activeJam
                        if (activeJam != null) {
                            Spacer(Modifier.height(14.dp))
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        if (syncState.jamRole == SyncJamRole.NONE) {
                                            scope.launch { container.syncManager.joinLiveJam() }
                                        } else {
                                            onShowFullPlayerChange(false)
                                            destination = DesktopNavDestination.SYNC
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Radio,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when (syncState.jamRole) {
                                                SyncJamRole.HOST -> strings.liveJamBannerActive
                                                SyncJamRole.LISTENER -> strings.jamListenerLabel
                                                SyncJamRole.NONE -> strings.joinLiveJam
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = activeJam.track.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        Spacer(Modifier.height(12.dp))

                        // Playlists section in sidebar
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.sidebarPlaylists,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    onShowFullPlayerChange(false)
                                    pendingPlaylistId = -1L
                                    destination = DesktopNavDestination.LIBRARY
                                },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = strings.newPlaylist,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            items(playlists, key = { it.id }) { pl ->
                                val interaction = remember { MutableInteractionSource() }
                                val hovered by interaction.collectIsHoveredAsState()
                                val isActivePl = destination == DesktopNavDestination.LIBRARY && pendingPlaylistId == pl.id && !showFullPlayer
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                isActivePl -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
                                                else -> Color.Transparent
                                            }
                                        )
                                        .hoverable(interaction)
                                        .clickable {
                                            onShowFullPlayerChange(false)
                                            pendingPlaylistId = pl.id
                                            destination = DesktopNavDestination.LIBRARY
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.QueueMusic,
                                        contentDescription = null,
                                        tint = if (isActivePl) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isActivePl) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isActivePl) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    when (destination) {
                        DesktopNavDestination.HOME -> HomeScreen(
                            container = container,
                            onNavigate = { destination = it },
                            onOpenPlaylist = { pid ->
                                pendingPlaylistId = pid
                                destination = DesktopNavDestination.LIBRARY
                            },
                            onOpenSmartMixes = { destination = DesktopNavDestination.SMART_MIXES }
                        )
                        DesktopNavDestination.LIBRARY -> LibraryScreen(
                            container = container,
                            requestedPlaylistId = pendingPlaylistId,
                            onClearRequestedPlaylist = { pendingPlaylistId = null }
                        )
                        DesktopNavDestination.SMART_MIXES -> SmartMixesScreen(container)
                        DesktopNavDestination.STATS -> DesktopStatsScreen(container)
                        DesktopNavDestination.DOWNLOADS -> DownloadScreen(container)
                        DesktopNavDestination.SYNC -> SyncJamScreen(container)
                        DesktopNavDestination.SETTINGS -> SettingsScreen(container)
                    }
                }
            }
        }
        }

        AnimatedVisibility(
            visible = showFullPlayer,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut()
        ) {
            FullPlayerOverlay(
                container = container,
                initialTab = fullPlayerInitialTab,
                controlledRemotePeer = controlledRemotePeer,
                remotePeers = remotePeers,
                onSelectRemotePeer = onControlledRemoteDeviceIdChange,
                onSendRemoteCommand = { targetId, command, posMs, track ->
                    scope.launch {
                        container.syncManager.sendDeviceCommand(
                            targetDeviceId = targetId,
                            command = command,
                            positionMs = posMs,
                            track = track
                        )
                    }
                },
                onHandoffFromPeer = { peer ->
                    val ls = peer.listeningState ?: return@FullPlayerOverlay
                    scope.launch {
                        val matchId = SyncTrackMatcher.buildIndex(localTracks)
                            .match(ls.artist, ls.title, ls.durationMs).localTrackId
                        container.syncManager.handoffFromPeer(peer.deviceId, ls, matchId)
                        onControlledRemoteDeviceIdChange(null)
                    }
                },
                onOpenSync = {
                    onShowFullPlayerChange(false)
                    destination = DesktopNavDestination.SYNC
                },
                onDismiss = { onShowFullPlayerChange(false) }
            )
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    showLiveBadge: Boolean,
    badgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val bg by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> Color.Transparent
        }
    )
    val contentColor by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showLiveBadge) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
        }
    }
}
