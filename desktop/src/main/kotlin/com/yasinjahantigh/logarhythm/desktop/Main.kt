package com.yasinjahantigh.logarhythm.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberDialogState
import androidx.compose.ui.window.rememberWindowState
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.i18n.AppLanguage
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.desktop.i18n.stringsFor
import com.yasinjahantigh.logarhythm.desktop.openwith.DesktopIncomingAudio
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopActivePlaybackTarget
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopRadii
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopSpacing
import com.yasinjahantigh.logarhythm.desktop.theme.LogaRhythmDesktopTheme
import com.yasinjahantigh.logarhythm.desktop.ui.DesktopCommandPaletteOverlay
import com.yasinjahantigh.logarhythm.desktop.ui.DesktopMiniPlayer
import com.yasinjahantigh.logarhythm.desktop.ui.attachDesktopFileDropTarget
import com.yasinjahantigh.logarhythm.desktop.library.DesktopAudioScanner
import com.yasinjahantigh.logarhythm.desktop.ui.DesktopStatsScreen
import com.yasinjahantigh.logarhythm.desktop.ui.DesktopTooltip
import com.yasinjahantigh.logarhythm.desktop.ui.DesktopUpdateDialogHost
import com.yasinjahantigh.logarhythm.desktop.update.DesktopUpdateNotice
import com.yasinjahantigh.logarhythm.desktop.ui.DownloadScreen
import com.yasinjahantigh.logarhythm.desktop.ui.FloatingPlayerWindow
import com.yasinjahantigh.logarhythm.desktop.ui.FullPlayerOverlay
import com.yasinjahantigh.logarhythm.desktop.ui.FullPlayerRightTab
import com.yasinjahantigh.logarhythm.desktop.ui.HomeScreen
import com.yasinjahantigh.logarhythm.desktop.ui.LibraryScreen
import com.yasinjahantigh.logarhythm.desktop.ui.OpenWithDialogContent
import com.yasinjahantigh.logarhythm.desktop.ui.SettingsScreen
import com.yasinjahantigh.logarhythm.desktop.ui.SmartMixesScreen
import com.yasinjahantigh.logarhythm.desktop.ui.SyncJamScreen
import com.yasinjahantigh.logarhythm.desktop.windows.WindowsFileAssociations
import com.yasinjahantigh.logarhythm.desktop.windows.WindowsTaskbarMediaBridge
import com.yasinjahantigh.logarhythm.desktop.windows.WindowsTitleBarTheming
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Dimension
import java.io.File
import javax.imageio.ImageIO

private fun loadDesktopWindowIcon(): BitmapPainter? = runCatching {
    DesktopAppContainer::class.java.getResourceAsStream("/icons/logarhythm.png")?.use { stream ->
        ImageIO.read(stream)?.toComposeImageBitmap()?.let(::BitmapPainter)
    }
}.getOrNull()

fun main(args: Array<String>) {
    val initialFile = args.asSequence().map(::File).firstOrNull { it.isFile }
    val instance = DesktopSingleInstance(DesktopPaths.defaultDataDir())
    if (!instance.acquire()) {
        // Another LogaRhythm is already running: hand the file over and step aside.
        instance.sendToRunningInstance(initialFile)
        return
    }
    runApp(initialFile, instance)
}

@OptIn(FlowPreview::class)
private fun runApp(initialFile: File?, instance: DesktopSingleInstance) = application {
    val container = remember { DesktopAppContainer() }
    DisposableEffect(Unit) {
        onDispose {
            container.close()
            instance.close()
        }
    }
    LaunchedEffect(Unit) {
        WindowsFileAssociations.register(container.paths.dataDir)
    }

    // "Open with LogaRhythm" hands the file over as a command-line argument (or through the
    // request folder when the app is already running).
    var pendingFile by remember { mutableStateOf(initialFile) }
    var launchedForFile by remember { mutableStateOf(initialFile != null) }
    val openRequests = remember { MutableSharedFlow<File?>(extraBufferCapacity = 8) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            instance.watch { requested -> openRequests.tryEmit(requested) }
        }
    }

    val settings by container.settingsStore.settings.collectAsState()
    val seedArtworkColor by container.seedArtworkColor.collectAsState()
    val appLanguage = AppLanguage.fromCode(settings.language)
    val strings = remember(appLanguage) { stringsFor(appLanguage) }
    var showFullPlayer by remember { mutableStateOf(false) }
    // When a file is opened from Explorer only the small dialog appears; the library window stays
    // hidden until the user picks "Play" or "Add to library".
    var isWindowVisible by remember { mutableStateOf(initialFile == null) }

    LaunchedEffect(Unit) {
        openRequests.collect { requested ->
            if (requested != null) {
                launchedForFile = false
                pendingFile = requested
            } else {
                // A plain second launch (no file) just brings the running window back.
                isWindowVisible = true
            }
        }
    }
    var showFloatingWindow by remember { mutableStateOf(false) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var controlledRemoteDeviceId by remember { mutableStateOf<String?>(null) }
    var destination by remember { mutableStateOf(DesktopNavDestination.HOME) }
    var librarySearchFocusTick by remember { mutableIntStateOf(0) }

    val appScope = rememberCoroutineScope()
    val currentTrack by container.playbackController.currentTrack.collectAsState()
    val syncState by container.syncManager.state.collectAsState()

    val dispatchCommand: (String) -> Unit = remember(container, appScope) {
        { cmd ->
            val st = container.settingsStore.current
            val room = container.syncManager.state.value.room
            val peers = DesktopActivePlaybackTarget.filterAndSortRemotePeers(room?.devices, st.syncDeviceId)
            val controlledPeer = controlledRemoteDeviceId?.let { id -> peers.firstOrNull { it.deviceId == id } }
            val target = DesktopActivePlaybackTarget.select(
                localTrack = container.playbackController.currentTrack.value,
                localIsPlaying = container.playbackController.isPlaying.value,
                localPositionMs = container.playbackController.positionMs.value,
                localDurationMs = container.playbackController.durationMs.value,
                localTracks = container.visibleTracks.value,
                remotePeers = peers,
                controlledRemotePeer = controlledPeer,
                activeJam = container.syncManager.state.value.activeJam,
                jamRole = container.syncManager.state.value.jamRole,
                jamClockOffsetMs = container.syncManager.state.value.jamClockOffsetMs
            )
            val remoteId = target.deviceId
            if (target.isRemote && remoteId != null) {
                val resolvedCmd = when (cmd) {
                    "toggle" -> if (target.isPlaying) "pause" else "play"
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
    }

    val initialSettings = remember { container.settingsStore.current }
    val initialPos = remember(initialSettings) {
        if (initialSettings.windowX >= 0f && initialSettings.windowY >= 0f) {
            WindowPosition(initialSettings.windowX.dp, initialSettings.windowY.dp)
        } else {
            WindowPosition(Alignment.Center)
        }
    }
    val windowState = rememberWindowState(
        placement = if (initialSettings.windowMaximized) WindowPlacement.Maximized else WindowPlacement.Floating,
        size = DpSize(
            initialSettings.windowWidth.coerceAtLeast(1000f).dp,
            initialSettings.windowHeight.coerceAtLeast(660f).dp
        ),
        position = initialPos
    )

    // Persist window size/position cleanly without spamming disk on every drag pixel.
    LaunchedEffect(windowState) {
        snapshotFlow {
            Triple(
                windowState.placement == WindowPlacement.Maximized,
                windowState.size,
                windowState.position
            )
        }
            .debounce(600L)
            .collect { (maximized, size, pos) ->
                container.updateSettings { st ->
                    if (maximized) {
                        st.copy(windowMaximized = true)
                    } else {
                        st.copy(
                            windowMaximized = false,
                            windowWidth = size.width.value.coerceIn(1000f, 3840f),
                            windowHeight = size.height.value.coerceIn(660f, 2160f),
                            windowX = if (pos is WindowPosition.Absolute) pos.x.value else st.windowX,
                            windowY = if (pos is WindowPosition.Absolute) pos.y.value else st.windowY
                        )
                    }
                }
            }
    }

    val windowIcon = remember { loadDesktopWindowIcon() }
    val traySupported = remember {
        runCatching { java.awt.SystemTray.isSupported() && windowIcon != null }.getOrDefault(false)
    }

    if (traySupported && windowIcon != null) {
        val trayTooltip = currentTrack?.let { "${strings.appName} — ${it.title}" } ?: strings.appName
        Tray(
            icon = windowIcon,
            tooltip = trayTooltip,
            onAction = { isWindowVisible = true },
            menu = {
                Item(strings.appName) { isWindowVisible = true }
                Separator()
                Item("${strings.play} / ${strings.pause}") { dispatchCommand("toggle") }
                Item(strings.next) { dispatchCommand("next") }
                Item(strings.previous) { dispatchCommand("previous") }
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
        title = currentTrack?.let { "${it.title} — ${strings.appName}" } ?: strings.appName,
        icon = windowIcon,
        onPreviewKeyEvent = { ev ->
            if (ev.type != KeyEventType.KeyDown) return@Window false
            when {
                ev.key == Key.Escape && showCommandPalette -> {
                    showCommandPalette = false
                    true
                }
                ev.isCtrlPressed && ev.key == Key.K -> {
                    showCommandPalette = !showCommandPalette
                    true
                }
                ev.key == Key.Escape && showFullPlayer -> {
                    showFullPlayer = false
                    true
                }
                ev.isCtrlPressed && ev.key == Key.P -> {
                    dispatchCommand("toggle")
                    true
                }
                ev.isCtrlPressed && ev.key == Key.DirectionRight -> {
                    dispatchCommand("next")
                    true
                }
                ev.isCtrlPressed && ev.key == Key.DirectionLeft -> {
                    dispatchCommand("previous")
                    true
                }
                ev.isCtrlPressed && ev.key == Key.DirectionUp -> {
                    container.playbackController.setVolume((container.playbackController.volume.value + 0.05f).coerceIn(0f, 1f))
                    true
                }
                ev.isCtrlPressed && ev.key == Key.DirectionDown -> {
                    container.playbackController.setVolume((container.playbackController.volume.value - 0.05f).coerceIn(0f, 1f))
                    true
                }
                ev.isCtrlPressed && ev.key == Key.M -> {
                    container.playbackController.toggleMute()
                    true
                }
                ev.isCtrlPressed && ev.key == Key.B -> {
                    container.updateSettings { it.copy(sidebarCollapsed = !it.sidebarCollapsed) }
                    true
                }
                ev.isCtrlPressed && ev.key == Key.L -> {
                    if (currentTrack != null || controlledRemoteDeviceId != null || syncState.activeJam != null) {
                        showFullPlayer = !showFullPlayer
                    }
                    true
                }
                ev.isCtrlPressed && ev.key == Key.F -> {
                    showFullPlayer = false
                    destination = DesktopNavDestination.LIBRARY
                    librarySearchFocusTick++
                    true
                }
                ev.isCtrlPressed && ev.key == Key.One -> { showFullPlayer = false; destination = DesktopNavDestination.HOME; true }
                ev.isCtrlPressed && ev.key == Key.Two -> { showFullPlayer = false; destination = DesktopNavDestination.LIBRARY; true }
                ev.isCtrlPressed && ev.key == Key.Three -> { showFullPlayer = false; destination = DesktopNavDestination.SMART_MIXES; true }
                ev.isCtrlPressed && ev.key == Key.Four -> { showFullPlayer = false; destination = DesktopNavDestination.STATS; true }
                ev.isCtrlPressed && ev.key == Key.Five -> { showFullPlayer = false; destination = DesktopNavDestination.DOWNLOADS; true }
                ev.isCtrlPressed && ev.key == Key.Six -> { showFullPlayer = false; destination = DesktopNavDestination.SYNC; true }
                ev.isCtrlPressed && ev.key == Key.Seven -> { showFullPlayer = false; destination = DesktopNavDestination.SETTINGS; true }
                else -> false
            }
        },
        onKeyEvent = { ev ->
            // Handled in bubbling phase so focused text fields consume Space before global play/pause fires.
            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Spacebar && !ev.isCtrlPressed) {
                dispatchCommand("toggle")
                true
            } else {
                false
            }
        }
    ) {
        window.minimumSize = Dimension(1000, 660)

        TaskbarMediaObserver(
            awtWindow = window,
            container = container,
            controlledRemoteDeviceId = controlledRemoteDeviceId,
            onDispatchCommand = dispatchCommand
        )

        DisposableEffect(window, container, strings) {
            val detach = attachDesktopFileDropTarget(window) { dropped ->
                val dirs = dropped.filter { it.isDirectory }
                val audioFiles = dropped.filter {
                    it.isFile && it.extension.lowercase() in DesktopAudioScanner.SUPPORTED_EXTENSIONS
                }
                dirs.forEach { dir ->
                    container.addMusicFolder(dir.absolutePath) { count -> strings.scanCompleteMessage(count) }
                }
                if (audioFiles.isNotEmpty()) {
                    appScope.launch {
                        val resolvedTracks = withContext(Dispatchers.IO) {
                            val ignoreCase = DesktopPaths.isWindows()
                            val existingByPath = container.database.tracks.value.associateBy { tr ->
                                val raw = tr.filePath.ifBlank { return@associateBy "" }
                                val canon = runCatching { File(raw).canonicalPath }.getOrElse { raw }
                                if (ignoreCase) canon.lowercase() else canon
                            }
                            audioFiles.mapNotNull { file ->
                                val canon = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
                                val key = if (ignoreCase) canon.lowercase() else canon
                                existingByPath[key] ?: runCatching { container.scanner.scanSingleFile(file).track }.getOrNull()
                            }
                        }
                        if (resolvedTracks.isNotEmpty()) {
                            isWindowVisible = true
                            container.playbackController.play(resolvedTracks, 0)
                        }
                    }
                }
            }
            onDispose { detach() }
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
                val isDarkTitleBar = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                LaunchedEffect(window, isDarkTitleBar, isWindowVisible) {
                    if (isWindowVisible) {
                        WindowsTitleBarTheming.applyDarkTitleBar(window, isDarkTitleBar)
                    }
                }
                DesktopAppShell(
                    container = container,
                    destination = destination,
                    onDestinationChange = { destination = it },
                    librarySearchFocusTick = librarySearchFocusTick,
                    showFullPlayer = showFullPlayer,
                    controlledRemoteDeviceId = controlledRemoteDeviceId,
                    onControlledRemoteDeviceIdChange = { controlledRemoteDeviceId = it },
                    onShowFullPlayerChange = { showFullPlayer = it },
                    onToggleFloatingWindow = { showFloatingWindow = !showFloatingWindow }
                )
                if (showCommandPalette) {
                    DesktopCommandPaletteOverlay(
                        container = container,
                        onDismiss = { showCommandPalette = false },
                        onNavigate = { target ->
                            showFullPlayer = false
                            destination = target
                        },
                        onOpenFullPlayer = {
                            if (currentTrack != null || controlledRemoteDeviceId != null || syncState.activeJam != null) {
                                showFullPlayer = true
                            }
                        },
                        onToggleFloatingWindow = { showFloatingWindow = !showFloatingWindow }
                    )
                }
            }
        }
    }

    val openWithFile = pendingFile
    if (openWithFile != null) {
        key(openWithFile) {
            var openedFile by remember { mutableStateOf<DesktopIncomingAudio.Opened?>(null) }
            var openWithFailed by remember { mutableStateOf(false) }
            val incomingAudio = remember(appLanguage) {
                DesktopIncomingAudio(
                    paths = container.paths,
                    scanner = container.scanner,
                    trackerArtistLabel = strings.trackerArtistLabel
                )
            }

            LaunchedEffect(openWithFile) {
                openedFile = null
                openWithFailed = false
                val inspected = incomingAudio.inspect(openWithFile)
                if (inspected == null) openWithFailed = true else openedFile = inspected
            }

            val dismissDialog: (Boolean) -> Unit = { showWindow ->
                pendingFile = null
                if (showWindow) {
                    launchedForFile = false
                    isWindowVisible = true
                } else if (launchedForFile && !isWindowVisible) {
                    exitApplication()
                } else {
                    launchedForFile = false
                }
            }

            DialogWindow(
                onCloseRequest = { dismissDialog(false) },
                state = rememberDialogState(size = DpSize(470.dp, 260.dp)),
                title = strings.openWithTitle,
                resizable = false
            ) {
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
                        OpenWithDialogContent(
                            fileName = openWithFile.name,
                            trackTitle = openedFile?.track?.title,
                            trackArtist = openedFile?.track?.artist,
                            isLoading = openedFile == null && !openWithFailed,
                            failed = openWithFailed,
                            canAddToLibrary = openedFile?.canAddToLibrary == true,
                            onPlay = {
                                openedFile?.let { container.playbackController.play(listOf(it.track)) }
                                dismissDialog(true)
                            },
                            onAddToLibrary = {
                                val opened = openedFile
                                if (opened != null) {
                                    appScope.launch {
                                        val copied = incomingAudio.importToLibrary(opened)
                                        if (copied != null) {
                                            container.addMusicFolder(copied.parentFile?.absolutePath.orEmpty())
                                            container.showSnack(strings.addedToLibrary)
                                        } else {
                                            container.showSnack(strings.cannotPlayFile)
                                        }
                                    }
                                    dismissDialog(true)
                                }
                            },
                            onCancel = { dismissDialog(false) }
                        )
                    }
                }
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

/**
 * Isolated observer for Windows taskbar buttons/progress so 160ms position ticks
 * never trigger recomposition in the main window tree.
 */
@Composable
private fun TaskbarMediaObserver(
    awtWindow: java.awt.Window,
    container: DesktopAppContainer,
    controlledRemoteDeviceId: String?,
    onDispatchCommand: (String) -> Unit
) {
    val tbTrack by container.playbackController.currentTrack.collectAsState()
    val tbPlaying by container.playbackController.isPlaying.collectAsState()
    val tbPos by container.playbackController.positionMs.collectAsState()
    val tbDur by container.playbackController.durationMs.collectAsState()
    val tbLocalTracks by container.visibleTracks.collectAsState()
    val tbSyncState by container.syncManager.state.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()

    val tbPeers = remember(tbSyncState.room, settings.syncDeviceId) {
        DesktopActivePlaybackTarget.filterAndSortRemotePeers(tbSyncState.room?.devices, settings.syncDeviceId)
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
        DesktopActivePlaybackTarget.select(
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

    val taskbarBridge = remember(awtWindow) {
        WindowsTaskbarMediaBridge(
            awtWindow = awtWindow,
            onPrevious = { onDispatchCommand("previous") },
            onTogglePlayPause = { onDispatchCommand("toggle") },
            onNext = { onDispatchCommand("next") }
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
}

@Composable
private fun DesktopAppShell(
    container: DesktopAppContainer,
    destination: DesktopNavDestination,
    onDestinationChange: (DesktopNavDestination) -> Unit,
    librarySearchFocusTick: Int,
    showFullPlayer: Boolean,
    controlledRemoteDeviceId: String?,
    onControlledRemoteDeviceIdChange: (String?) -> Unit,
    onShowFullPlayerChange: (Boolean) -> Unit,
    onToggleFloatingWindow: () -> Unit = {}
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()
    var fullPlayerInitialTab by remember { mutableStateOf(FullPlayerRightTab.LYRICS) }
    var pendingPlaylistId by remember { mutableStateOf<Long?>(null) }
    val snackHostState = remember { SnackbarHostState() }

    val currentTrack by container.playbackController.currentTrack.collectAsState()
    val playbackError by container.playbackController.lastError.collectAsState()
    val snackEvent by container.snackEvent.collectAsState()
    val playlists by container.database.playlists.collectAsState()
    val localTracks by container.visibleTracks.collectAsState()
    val syncState by container.syncManager.state.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()

    val isPaired = !settings.syncRoomId.isNullOrBlank() && !settings.syncRoomSecret.isNullOrBlank()
    val isJamActive = syncState.activeJam != null

    val remotePeers = remember(syncState.room, settings.syncDeviceId) {
        DesktopActivePlaybackTarget.filterAndSortRemotePeers(syncState.room?.devices, settings.syncDeviceId)
    }
    val controlledRemotePeer = remember(remotePeers, controlledRemoteDeviceId) {
        controlledRemoteDeviceId?.let { targetId -> remotePeers.firstOrNull { it.deviceId == targetId } }
    }

    LaunchedEffect(playbackError) {
        val err = playbackError ?: return@LaunchedEffect
        container.showSnack(err)
        container.playbackController.clearError()
    }

    LaunchedEffect(snackEvent?.id) {
        val ev = snackEvent ?: return@LaunchedEffect
        val res = snackHostState.showSnackbar(
            message = ev.message,
            actionLabel = ev.actionLabel,
            withDismissAction = ev.actionLabel != null,
            duration = SnackbarDuration.Short
        )
        if (res == SnackbarResult.ActionPerformed) {
            ev.onAction?.invoke()
        }
        container.clearSnack()
    }

    val updateState by container.updateManager.state.collectAsState()

    LaunchedEffect(Unit) {
        delay(3_000L)
        container.updateManager.autoCheck()
    }

    LaunchedEffect(Unit) {
        container.updateManager.messages.collect { notice ->
            val message = when (notice) {
                DesktopUpdateNotice.CheckFailed -> strings.updateCheckFailed
                DesktopUpdateNotice.UpToDate -> strings.updateUpToDate
                DesktopUpdateNotice.InstallerStarted -> strings.updateInstallerStarted
                DesktopUpdateNotice.InstallFailed -> strings.updateInstallFailed
            }
            container.showSnack(message)
        }
    }

    val sidebarWidth by animateDpAsState(
        targetValue = if (settings.sidebarCollapsed) DesktopSpacing.sidebarCollapsedWidth else DesktopSpacing.sidebarExpandedWidth,
        animationSpec = tween(durationMillis = 200)
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                MiniPlayerHost(
                    container = container,
                    remotePeers = remotePeers,
                    controlledRemotePeer = controlledRemotePeer,
                    localTracks = localTracks,
                    isJamActive = isJamActive,
                    showSeekButtons = settings.showPlayerSeekButtons,
                    onSelectRemotePeer = onControlledRemoteDeviceIdChange,
                    onOpenFullPlayer = { tab ->
                        if (currentTrack != null || controlledRemotePeer != null || isJamActive) {
                            fullPlayerInitialTab = tab
                            onShowFullPlayerChange(true)
                        }
                    },
                    onOpenSync = {
                        onShowFullPlayerChange(false)
                        onDestinationChange(DesktopNavDestination.SYNC)
                    },
                    onToggleFloatingWindow = onToggleFloatingWindow
                )
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.width(sidebarWidth).fillMaxHeight()
                ) {
                    DesktopSidebar(
                        container = container,
                        collapsed = settings.sidebarCollapsed,
                        destination = destination,
                        showFullPlayer = showFullPlayer,
                        pendingPlaylistId = pendingPlaylistId,
                        playlists = playlists,
                        isPaired = isPaired,
                        activeJam = syncState.activeJam,
                        jamRole = syncState.jamRole,
                        onSelectDestination = { dest ->
                            onShowFullPlayerChange(false)
                            if (dest != DesktopNavDestination.LIBRARY) {
                                pendingPlaylistId = null
                            }
                            onDestinationChange(dest)
                        },
                        onSelectPlaylist = { pid ->
                            onShowFullPlayerChange(false)
                            pendingPlaylistId = pid
                            onDestinationChange(DesktopNavDestination.LIBRARY)
                        },
                        onJoinJam = { scope.launch { container.syncManager.joinLiveJam() } },
                        onToggleCollapsed = {
                            container.updateSettings { it.copy(sidebarCollapsed = !it.sidebarCollapsed) }
                        }
                    )
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    Crossfade(
                        targetState = destination,
                        animationSpec = tween(durationMillis = 150)
                    ) { activeDest ->
                        when (activeDest) {
                            DesktopNavDestination.HOME -> HomeScreen(
                                container = container,
                                onNavigate = onDestinationChange,
                                onOpenPlaylist = { pid ->
                                    pendingPlaylistId = pid
                                    onDestinationChange(DesktopNavDestination.LIBRARY)
                                },
                                onOpenSmartMixes = { onDestinationChange(DesktopNavDestination.SMART_MIXES) }
                            )
                            DesktopNavDestination.LIBRARY -> LibraryScreen(
                                container = container,
                                requestedPlaylistId = pendingPlaylistId,
                                onClearRequestedPlaylist = { pendingPlaylistId = null },
                                searchFocusTick = librarySearchFocusTick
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
                    onDestinationChange(DesktopNavDestination.SYNC)
                },
                onToggleFloatingWindow = onToggleFloatingWindow,
                onDismiss = { onShowFullPlayerChange(false) }
            )
        }

        // Top-level update dialog (available / downloading / failed) sits above the scaffold and snackbar.
        DesktopUpdateDialogHost(
            state = updateState,
            installedVersion = container.updateManager.installedVersion,
            isPersian = settings.language == "fa",
            onDownload = { container.updateManager.download() },
            onDismiss = { container.updateManager.dismiss() }
        )

        // Top-level SnackbarHost sits above both Scaffold and FullPlayerOverlay so feedback is always visible.
        SnackbarHost(
            hostState = snackHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (showFullPlayer) 24.dp else 96.dp, start = 24.dp, end = 24.dp)
        )
    }
}

/**
 * Isolated MiniPlayer subscriber so high-frequency [positionMs] updates only recompose the bottom bar.
 */
@Composable
private fun MiniPlayerHost(
    container: DesktopAppContainer,
    remotePeers: List<SyncDeviceSnapshot>,
    controlledRemotePeer: SyncDeviceSnapshot?,
    localTracks: List<com.yasinjahantigh.logarhythm.domain.model.Track>,
    isJamActive: Boolean,
    showSeekButtons: Boolean,
    onSelectRemotePeer: (String?) -> Unit,
    onOpenFullPlayer: (FullPlayerRightTab) -> Unit,
    onOpenSync: () -> Unit,
    onToggleFloatingWindow: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentTrack by container.playbackController.currentTrack.collectAsState()
    val isPlaying by container.playbackController.isPlaying.collectAsState()
    val positionMs by container.playbackController.positionMs.collectAsState()
    val durationMs by container.playbackController.durationMs.collectAsState()
    val volume by container.playbackController.volume.collectAsState()
    val shuffleEnabled by container.playbackController.shuffleEnabled.collectAsState()
    val repeatMode by container.playbackController.repeatMode.collectAsState()
    val seedColor by container.seedArtworkColor.collectAsState()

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
        showSeekButtons = showSeekButtons,
        remotePeers = remotePeers,
        controlledRemotePeer = controlledRemotePeer,
        localTracks = localTracks,
        onSelectRemotePeer = onSelectRemotePeer,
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
                onSelectRemotePeer(null)
            }
        },
        onTogglePlayPause = { container.playbackController.togglePlayPause() },
        onNext = { container.playbackController.playNext(false) },
        onPrevious = { container.playbackController.playPrevious() },
        onSeek = { container.playbackController.seekTo(it) },
        onSeekRelative = { container.playbackController.seekRelative(it) },
        onVolumeChange = { container.playbackController.setVolume(it) },
        onToggleMute = { container.playbackController.toggleMute() },
        onToggleShuffle = { container.playbackController.toggleShuffle() },
        onCycleRepeat = { container.playbackController.cycleRepeatMode() },
        onOpenFullPlayer = { onOpenFullPlayer(FullPlayerRightTab.LYRICS) },
        onOpenLyrics = { onOpenFullPlayer(FullPlayerRightTab.LYRICS) },
        onOpenSync = onOpenSync,
        onToggleFloatingWindow = onToggleFloatingWindow
    )
}

@Composable
private fun DesktopSidebar(
    container: DesktopAppContainer,
    collapsed: Boolean,
    destination: DesktopNavDestination,
    showFullPlayer: Boolean,
    pendingPlaylistId: Long?,
    playlists: List<com.yasinjahantigh.logarhythm.domain.model.Playlist>,
    isPaired: Boolean,
    activeJam: com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession?,
    jamRole: SyncJamRole,
    onSelectDestination: (DesktopNavDestination) -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onJoinJam: () -> Unit,
    onToggleCollapsed: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (collapsed) 10.dp else 14.dp, vertical = 16.dp),
        horizontalAlignment = if (collapsed) Alignment.CenterHorizontally else Alignment.Start
    ) {
        // Brand header + Collapse toggle
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (collapsed) 0.dp else 6.dp, vertical = 4.dp)
        ) {
            if (!collapsed) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(DesktopRadii.control)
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
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
            DesktopTooltip(text = if (collapsed) strings.expandSidebar else strings.collapseSidebar) {
                IconButton(
                    onClick = onToggleCollapsed,
                    modifier = Modifier.size(32.dp).testTag("sidebar_collapse_btn")
                ) {
                    Icon(
                        imageVector = if (collapsed) Icons.Filled.Menu else Icons.AutoMirrored.Filled.MenuOpen,
                        contentDescription = if (collapsed) strings.expandSidebar else strings.collapseSidebar,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val primaryNavItems = remember(strings) {
            listOf(
                Triple(DesktopNavDestination.HOME, Icons.Filled.Home, strings.navHome) to "Ctrl+1",
                Triple(DesktopNavDestination.LIBRARY, Icons.Filled.LibraryMusic, strings.navLibrary) to "Ctrl+2",
                Triple(DesktopNavDestination.SMART_MIXES, Icons.Filled.AutoAwesome, strings.navSmartMixes) to "Ctrl+3",
                Triple(DesktopNavDestination.DOWNLOADS, Icons.Filled.CloudDownload, strings.navDownloads) to "Ctrl+5"
            )
        }
        val secondaryNavItems = remember(strings) {
            listOf(
                Triple(DesktopNavDestination.STATS, Icons.Filled.BarChart, strings.navStats) to "Ctrl+4",
                Triple(DesktopNavDestination.SYNC, Icons.Filled.Sync, strings.navSync) to "Ctrl+6"
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            primaryNavItems.forEach { (item, hint) ->
                val (dest, icon, label) = item
                SidebarNavItem(
                    icon = icon,
                    label = label,
                    shortcutHint = hint,
                    collapsed = collapsed,
                    selected = destination == dest && !showFullPlayer,
                    showLiveBadge = false,
                    badgeColor = MaterialTheme.colorScheme.primary,
                    onClick = { onSelectDestination(dest) },
                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            secondaryNavItems.forEach { (item, hint) ->
                val (dest, icon, label) = item
                SidebarNavItem(
                    icon = icon,
                    label = label,
                    shortcutHint = hint,
                    collapsed = collapsed,
                    selected = destination == dest && !showFullPlayer,
                    showLiveBadge = dest == DesktopNavDestination.SYNC && (activeJam != null || isPaired),
                    badgeColor = if (activeJam != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    onClick = { onSelectDestination(dest) },
                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                )
            }
        }

        if (activeJam != null) {
            Spacer(Modifier.height(14.dp))
            DesktopTooltip(text = "${strings.liveJamTitle}: ${activeJam.track.title}") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable {
                            if (jamRole == SyncJamRole.NONE) onJoinJam()
                            else onSelectDestination(DesktopNavDestination.SYNC)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Radio,
                            contentDescription = strings.liveJamTitle,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (!collapsed) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (jamRole) {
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
            }
        }

        if (!collapsed) {
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            Spacer(Modifier.height(12.dp))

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
                DesktopTooltip(text = strings.newPlaylist) {
                    IconButton(
                        onClick = { onSelectPlaylist(-1L) },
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
                            .clip(DesktopRadii.row)
                            .background(
                                when {
                                    isActivePl -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    else -> Color.Transparent
                                }
                            )
                            .hoverable(interaction)
                            .clickable { onSelectPlaylist(pl.id) }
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
        } else {
            Spacer(Modifier.weight(1f))
        }

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
        Spacer(Modifier.height(8.dp))
        SidebarNavItem(
            icon = Icons.Filled.Settings,
            label = strings.navSettings,
            shortcutHint = "Ctrl+7",
            collapsed = collapsed,
            selected = destination == DesktopNavDestination.SETTINGS && !showFullPlayer,
            showLiveBadge = false,
            badgeColor = MaterialTheme.colorScheme.primary,
            onClick = { onSelectDestination(DesktopNavDestination.SETTINGS) },
            modifier = Modifier.testTag("nav_settings")
        )
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    shortcutHint: String,
    collapsed: Boolean,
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

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .hoverable(interaction)
                .clickable(onClick = onClick)
                .padding(horizontal = if (collapsed) 0.dp else 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(12.dp)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                if (collapsed && showLiveBadge) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                }
            }
            if (!collapsed) {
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
    }

    if (collapsed) {
        DesktopTooltip(text = "$label ($shortcutHint)") {
            rowContent()
        }
    } else {
        rowContent()
    }
}
