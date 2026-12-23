package com.yasinjahantigh.logarhythm.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yasinjahantigh.logarhythm.feature.player.FullPlayerScreen
import com.yasinjahantigh.logarhythm.feature.player.MiniPlayer
import com.yasinjahantigh.logarhythm.feature.player.MiniPlayerContent
import com.yasinjahantigh.logarhythm.feature.player.PlayerViewModel
import com.yasinjahantigh.logarhythm.ui.designsystem.AppMotion
import com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding
import com.yasinjahantigh.logarhythm.ui.navigation.MusicDock
import com.yasinjahantigh.logarhythm.ui.navigation.MusicNavGraph
import com.yasinjahantigh.logarhythm.ui.navigation.MusicNavRail
import com.yasinjahantigh.logarhythm.ui.navigation.NavDestination

private fun NavHostController.navigateTopLevel(destination: NavDestination, currentRoute: String?) {
    if (currentRoute != destination.route) {
        navigate(destination.route) {
            popUpTo(graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
}

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    /** Artwork-derived tint (decoded once in MainActivity, cached). Tints player chrome only. */
    seedTint: androidx.compose.ui.graphics.Color? = null,
    shareEventSeq: Int = 0,
    syncEventSeq: Int = 0
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(shareEventSeq) {
        if (shareEventSeq > 0) {
            navController.navigate(NavDestination.ROUTE_DOWNLOAD) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(syncEventSeq) {
        if (syncEventSeq > 0) {
            navController.navigate(NavDestination.ROUTE_SYNC) {
                launchSingleTop = true
            }
        }
    }

    val currentTrack by playerViewModel.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by playerViewModel.isPlaying.collectAsStateWithLifecycle()
    val controlledRemoteId by playerViewModel.controlledRemoteDeviceId.collectAsStateWithLifecycle()
    val remotePeers by playerViewModel.remotePeers.collectAsStateWithLifecycle()
    val controlledRemotePeer = remember(remotePeers, controlledRemoteId) {
        controlledRemoteId?.let { id -> remotePeers.firstOrNull { it.deviceId == id } }
    }
    val passiveRemotePeer = if (currentTrack == null && controlledRemotePeer == null) {
        remotePeers.firstOrNull { it.listeningState?.isPlaying == true }
    } else null
    val activeMiniPeer = controlledRemotePeer ?: passiveRemotePeer
    val miniDisplayTrack = currentTrack ?: activeMiniPeer?.listeningState?.let { ls ->
        com.yasinjahantigh.logarhythm.domain.model.Track(
            id = "remote_mini_${activeMiniPeer.deviceId}",
            title = ls.title,
            artist = ls.artist,
            album = ls.album,
            durationMs = ls.durationMs,
            artworkUri = ls.artworkUrl.takeIf { it.startsWith("https://") },
            sourceType = com.yasinjahantigh.logarhythm.domain.model.SourceType.WEB,
            uri = ""
        )
    }
    val miniDisplayPlaying = if (currentTrack != null && controlledRemotePeer == null) {
        isPlaying
    } else {
        activeMiniPeer?.listeningState?.isPlaying ?: isPlaying
    }
    // Kept as State objects (never read here) so the 500 ms position ticks only invalidate the
    // mini player's progress ring instead of recomposing the whole app shell.
    val positionState = playerViewModel.position.collectAsStateWithLifecycle()
    val durationState = playerViewModel.duration.collectAsStateWithLifecycle()
    val miniProgress: () -> Float = remember(positionState, durationState, activeMiniPeer, currentTrack, controlledRemotePeer) {
        {
            if (currentTrack != null && controlledRemotePeer == null) {
                val d = durationState.value
                if (d > 0L) (positionState.value.toFloat() / d.toFloat()).coerceIn(0f, 1f) else 0f
            } else {
                val ls = activeMiniPeer?.listeningState
                if (ls != null && ls.durationMs > 0L) {
                    (ls.estimatedPositionMs().toFloat() / ls.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
            }
        }
    }
    val isExpanded by playerViewModel.isExpanded.collectAsStateWithLifecycle()
    val isQueueOpen by playerViewModel.isQueueOpen.collectAsStateWithLifecycle()
    val isCompact by playerViewModel.isCompactMiniPlayer.collectAsStateWithLifecycle()
    val isDismissed by playerViewModel.isDismissed.collectAsStateWithLifecycle()
    val hideDesktopPromo by playerViewModel.hideDesktopPromoDialog.collectAsStateWithLifecycle()
    var dismissedDesktopPromoThisSession by remember { androidx.compose.runtime.mutableStateOf(false) }

    LaunchedEffect(controlledRemoteId) {
        if (controlledRemoteId != null) {
            playerViewModel.expand()
        }
    }

    LaunchedEffect(currentRoute) {
        com.yasinjahantigh.logarhythm.data.analytics.AppDiagnosticContext.onRouteChanged(currentRoute)
    }
    LaunchedEffect(isExpanded, isQueueOpen) {
        com.yasinjahantigh.logarhythm.data.analytics.AppDiagnosticContext.onPlayerUiChanged(isExpanded, isQueueOpen)
    }

    val configuration = LocalConfiguration.current
    val useNavigationRail = configuration.screenWidthDp >= 700 || configuration.screenHeightDp < configuration.screenWidthDp

    val topLevelRoutes = NavDestination.bottomNavDestinations.map { it.route }
    val isTopLevelRoute = currentRoute in topLevelRoutes
    val isImmersiveRoute = currentRoute?.startsWith("wrapped") == true ||
        currentRoute?.startsWith("onboarding") == true

    val showMiniPlayer = miniDisplayTrack != null && !isExpanded && !isDismissed && !isImmersiveRoute
    val showDock = isTopLevelRoute && !useNavigationRail

    // Heights the floating chrome occupies, so every list can scroll clear of it.
    val navInset: Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockNavHeight = 66.dp
    val miniHeight = if (isCompact) 52.dp else 64.dp
    val chromeHeight = when {
        showDock -> dockNavHeight + (if (showMiniPlayer) miniHeight else 0.dp) + 10.dp + navInset
        showMiniPlayer -> miniHeight + 12.dp + navInset
        else -> 0.dp
    }
    val totalBottomPadding = if (chromeHeight > 0.dp) chromeHeight + 8.dp else 0.dp

    val onMiniTogglePlayPause: () -> Unit = {
        val remotePeer = activeMiniPeer
        if (currentTrack != null && controlledRemotePeer == null) {
            playerViewModel.togglePlayPause()
        } else if (remotePeer?.listeningState != null) {
            playerViewModel.sendRemoteCommand(
                remotePeer.deviceId,
                if (remotePeer.listeningState!!.isPlaying) "pause" else "play"
            )
        }
    }
    val onMiniNext: () -> Unit = {
        val remotePeer = activeMiniPeer
        if (currentTrack != null && controlledRemotePeer == null) {
            playerViewModel.next()
        } else if (remotePeer != null) {
            playerViewModel.sendRemoteCommand(remotePeer.deviceId, "next")
        }
    }
    val onMiniPrevious: () -> Unit = {
        val remotePeer = activeMiniPeer
        if (currentTrack != null && controlledRemotePeer == null) {
            playerViewModel.previous()
        } else if (remotePeer != null) {
            playerViewModel.sendRemoteCommand(remotePeer.deviceId, "previous")
        }
    }
    val onMiniExpand: () -> Unit = {
        val remotePeer = activeMiniPeer
        if (currentTrack == null && remotePeer != null) {
            playerViewModel.selectRemoteDevice(remotePeer.deviceId)
        } else {
            playerViewModel.expand()
        }
    }

    CompositionLocalProvider(LocalPlaybackBottomPadding provides totalBottomPadding) {
        Box(modifier = modifier.fillMaxSize()) {
            if (useNavigationRail && isTopLevelRoute) {
                Row(modifier = Modifier.fillMaxSize()) {
                    MusicNavRail(
                        currentDestination = currentRoute,
                        onNavigateToDestination = { navController.navigateTopLevel(it, currentRoute) }
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        MusicNavGraph(navController = navController, modifier = Modifier.fillMaxSize())
                        Column(
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AnimatedVisibility(
                                visible = showMiniPlayer,
                                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                            ) {
                                miniDisplayTrack?.let { track ->
                                    MiniPlayer(
                                        track = track, isPlaying = miniDisplayPlaying, progress = miniProgress,
                                        onTogglePlayPause = onMiniTogglePlayPause,
                                        onNext = onMiniNext, onPrevious = onMiniPrevious,
                                        onExpand = onMiniExpand,
                                        isCompact = isCompact, onDismiss = playerViewModel::dismissMiniPlayer,
                                        modifier = Modifier.widthIn(max = 560.dp).navigationBarsPadding(),
                                        tint = seedTint
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                MusicNavGraph(navController = navController, modifier = Modifier.fillMaxSize())
                Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    if (showDock) {
                        // One surface: mini player on top, navigation pills below.
                        MusicDock(
                            currentDestination = currentRoute,
                            onNavigateToDestination = { navController.navigateTopLevel(it, currentRoute) },
                            modifier = Modifier.padding(bottom = 10.dp).navigationBarsPadding(),
                            miniPlayer = if (showMiniPlayer && miniDisplayTrack != null) {
                                {
                                    miniDisplayTrack.let { track ->
                                        MiniPlayerContent(
                                            track = track, isPlaying = miniDisplayPlaying, progress = miniProgress,
                                            onTogglePlayPause = onMiniTogglePlayPause,
                                            onNext = onMiniNext, onPrevious = onMiniPrevious,
                                            onExpand = onMiniExpand,
                                            isCompact = isCompact, onDismiss = playerViewModel::dismissMiniPlayer,
                                            tint = seedTint
                                        )
                                    }
                                }
                            } else null
                        )
                    } else {
                        AnimatedVisibility(
                            visible = showMiniPlayer,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                        ) {
                            miniDisplayTrack?.let { track ->
                                MiniPlayer(
                                    track = track, isPlaying = miniDisplayPlaying, progress = miniProgress,
                                    onTogglePlayPause = onMiniTogglePlayPause,
                                    onNext = onMiniNext, onPrevious = onMiniPrevious,
                                    onExpand = onMiniExpand,
                                    isCompact = isCompact, onDismiss = playerViewModel::dismissMiniPlayer,
                                    modifier = Modifier.navigationBarsPadding(),
                                    tint = seedTint
                                )
                            }
                        }
                    }
                }
            }

            // Full-screen player overlay (covers everything when expanded)
            AnimatedVisibility(
                visible = isExpanded && (currentTrack != null || controlledRemotePeer != null),
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(durationMillis = AppMotion.durationSlow, easing = AppMotion.fastOutSlowEasing)
                ) + fadeIn(),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(durationMillis = AppMotion.durationNormal, easing = FastOutLinearInEasing)
                ) + fadeOut()
            ) {
                FullPlayerScreen(
                    viewModel = playerViewModel,
                    onCollapse = playerViewModel::collapse,
                    onNavigateToTagEditor = { trackId ->
                        playerViewModel.collapse()
                        navController.navigate(NavDestination.createTagEditorRoute(trackId))
                    },
                    onNavigateToArtist = { artistName ->
                        playerViewModel.collapse()
                        navController.navigate(NavDestination.createArtistDetailRoute(artistName))
                    },
                    onNavigateToSync = {
                        playerViewModel.collapse()
                        navController.navigate(NavDestination.ROUTE_SYNC) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            if (hideDesktopPromo == false && !dismissedDesktopPromoThisSession) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { dismissedDesktopPromoThisSession = true },
                    icon = {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Filled.Laptop,
                            contentDescription = null
                        )
                    },
                    title = {
                        androidx.compose.material3.Text(
                            androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.desktop_promo_title)
                        )
                    },
                    text = {
                        androidx.compose.material3.Text(
                            androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.desktop_promo_body)
                        )
                    },
                    confirmButton = {
                        androidx.compose.material3.Button(
                            onClick = {
                                dismissedDesktopPromoThisSession = true
                                runCatching {
                                    ctx.startActivity(
                                        android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse("https://github.com/Yasinjahantigh/LogaRhythm-Android/releases/latest")
                                        )
                                    )
                                }
                            }
                        ) {
                            androidx.compose.material3.Text(
                                androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.desktop_promo_open_github)
                            )
                        }
                    },
                    dismissButton = {
                        Row {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    dismissedDesktopPromoThisSession = true
                                    playerViewModel.setHideDesktopPromoDialog(true)
                                }
                            ) {
                                androidx.compose.material3.Text(
                                    androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.desktop_promo_dont_show)
                                )
                            }
                            androidx.compose.material3.TextButton(
                                onClick = { dismissedDesktopPromoThisSession = true }
                            ) {
                                androidx.compose.material3.Text(
                                    androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.desktop_promo_later)
                                )
                            }
                        }
                    }
                )
            }
        }
    }
}
