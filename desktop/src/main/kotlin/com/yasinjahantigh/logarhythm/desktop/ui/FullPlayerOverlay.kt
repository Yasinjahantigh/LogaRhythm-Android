package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEdit
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsManager
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncHelpers
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopArtworkColorExtractor
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopOverlayPalette
import com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FullPlayerRightTab { LYRICS, QUEUE }

@Composable
fun FullPlayerOverlay(
    container: DesktopAppContainer,
    initialTab: FullPlayerRightTab = FullPlayerRightTab.LYRICS,
    controlledRemotePeer: SyncDeviceSnapshot? = null,
    remotePeers: List<SyncDeviceSnapshot> = emptyList(),
    onSelectRemotePeer: (String?) -> Unit = {},
    onSendRemoteCommand: (deviceId: String, command: String, positionMs: Long, track: SyncJamTrack?) -> Unit = { _, _, _, _ -> },
    onHandoffFromPeer: (SyncDeviceSnapshot) -> Unit = {},
    onDismiss: () -> Unit,
    onOpenSync: () -> Unit = {},
    onToggleFloatingWindow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()

    val localTrack by container.playbackController.currentTrack.collectAsState()
    val localTracks by container.visibleTracks.collectAsState()
    val queue by container.playbackController.queue.collectAsState()
    val currentIndex by container.playbackController.currentIndex.collectAsState()
    val localIsPlaying by container.playbackController.isPlaying.collectAsState()
    val localDurationMs by container.playbackController.durationMs.collectAsState()
    val volume by container.playbackController.volume.collectAsState()
    val speed by container.playbackController.playbackSpeed.collectAsState()
    val supportsSpeedControl by container.playbackController.supportsSpeedControl.collectAsState()
    val shuffleEnabled by container.playbackController.shuffleEnabled.collectAsState()
    val repeatMode by container.playbackController.repeatMode.collectAsState()
    val favoriteIds by container.database.favoriteIds.collectAsState()
    val lyricsState by container.lyricsManager.state.collectAsState()
    val seedColor by container.seedArtworkColor.collectAsState()
    val syncState by container.syncManager.state.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()

    var rightTab by remember(initialTab) { mutableStateOf(initialTab) }
    var isAmbientMode by remember { mutableStateOf(false) }
    var showTagEditor by remember { mutableStateOf(false) }
    var translationEnabled by remember { mutableStateOf(false) }
    var translationTargetLang by remember { mutableStateOf(if (settings.language == "fa") "en" else "fa") }
    var translatedLines by remember { mutableStateOf<List<String>?>(null) }
    var isTranslating by remember { mutableStateOf(false) }

    val remoteLs = controlledRemotePeer?.listeningState
    val isRemoteConnect = controlledRemotePeer != null && remoteLs != null
    val activeJam = syncState.activeJam
    val isJamView = !isRemoteConnect && activeJam != null &&
        (localTrack == null || syncState.jamMissingTrack != null || syncState.jamFallbackDisplay != null)
    val isJamListenerWithoutControl = !isRemoteConnect && activeJam != null && syncState.jamRole == SyncJamRole.LISTENER
    var showTakeJamControlDialog by remember { mutableStateOf(false) }

    val matchedLocalForRemote = remember(remoteLs?.title, remoteLs?.artist, localTracks) {
        if (remoteLs == null) null
        else {
            val mid = SyncTrackMatcher.buildIndex(localTracks)
                .match(remoteLs.artist, remoteLs.title, remoteLs.durationMs)
                .localTrackId
            mid?.let { id -> localTracks.firstOrNull { it.id == id } }
        }
    }

    val jamMissingCoverLookup = isJamView
    val coverLookupTitle = if (isRemoteConnect) remoteLs?.title else if (jamMissingCoverLookup) activeJam?.track?.title else null
    val coverLookupArtist = if (isRemoteConnect) remoteLs?.artist else if (jamMissingCoverLookup) activeJam?.track?.artist else null
    val coverLookupAlbum = if (isRemoteConnect) remoteLs?.album else if (jamMissingCoverLookup) activeJam?.track?.album else null
    val directRemoteArtwork = if (isRemoteConnect) remoteLs?.artworkUrl else if (jamMissingCoverLookup) activeJam?.track?.artworkUrl else null

    val expectedCoverKey = "$isRemoteConnect|$jamMissingCoverLookup|$coverLookupArtist|$coverLookupTitle|${matchedLocalForRemote?.artworkUri}"
    val remoteOnlineArtworkState by produceState<Pair<String, String?>>(
        initialValue = "" to null,
        key1 = expectedCoverKey
    ) {
        val resolved = when {
            !isRemoteConnect && !jamMissingCoverLookup -> null
            !matchedLocalForRemote?.artworkUri.isNullOrBlank() -> matchedLocalForRemote?.artworkUri
            !directRemoteArtwork.isNullOrBlank() && directRemoteArtwork.startsWith("https://") -> directRemoteArtwork
            !coverLookupTitle.isNullOrBlank() -> container.fetchOnlineArtworkUrl(
                artist = coverLookupArtist.orEmpty(),
                title = coverLookupTitle,
                album = coverLookupAlbum.orEmpty()
            )
            else -> null
        }
        value = expectedCoverKey to resolved
    }
    val isCoverLoading = (isRemoteConnect || jamMissingCoverLookup) &&
        matchedLocalForRemote?.artworkUri.isNullOrBlank() &&
        directRemoteArtwork?.startsWith("https://") != true &&
        remoteOnlineArtworkState.first != expectedCoverKey
    val remoteOnlineArtwork = if (remoteOnlineArtworkState.first == expectedCoverKey) remoteOnlineArtworkState.second else null

    LaunchedEffect(isRemoteConnect, remoteLs?.title, remoteLs?.artist, isJamView, activeJam?.track?.title) {
        if (isRemoteConnect) {
            container.lyricsManager.loadForRemoteMetadata(
                title = remoteLs!!.title,
                artist = remoteLs.artist,
                album = remoteLs.album,
                durationMs = remoteLs.durationMs,
                forceOnline = false
            )
        } else if (isJamView) {
            container.lyricsManager.loadForRemoteMetadata(
                title = activeJam!!.track.title,
                artist = activeJam.track.artist,
                album = activeJam.track.album,
                durationMs = activeJam.track.durationMs,
                forceOnline = false
            )
        } else {
            container.lyricsManager.loadForTrack(localTrack, forceOnline = false)
        }
    }

    LaunchedEffect(translationEnabled, translationTargetLang, lyricsState.trackId, lyricsState.lyrics) {
        val curLyr = lyricsState.lyrics
        if (!translationEnabled || curLyr == null || curLyr.isEmpty) {
            translatedLines = null
            isTranslating = false
            return@LaunchedEffect
        }
        isTranslating = true
        val tid = lyricsState.trackId ?: "${localTrack?.title}_${localTrack?.artist}"
        translatedLines = runCatching {
            container.lyricsTranslationService.translateLyrics(tid, curLyr, translationTargetLang)
        }.getOrNull()
        isTranslating = false
    }

    val activeTitle = when {
        isRemoteConnect -> remoteLs!!.title
        isJamView -> activeJam!!.track.title
        else -> localTrack?.title
    }
    val activeArtist = when {
        isRemoteConnect -> remoteLs!!.artist
        isJamView -> activeJam!!.track.artist
        else -> localTrack?.artist
    }
    val activeAlbum = when {
        isRemoteConnect -> remoteLs!!.album
        isJamView -> activeJam!!.track.album
        else -> localTrack?.album
    }
    val activeArtworkUri = when {
        isRemoteConnect -> matchedLocalForRemote?.artworkUri ?: remoteOnlineArtwork
        isJamView -> syncState.jamFallbackDisplay?.artworkUrl ?: remoteOnlineArtwork
        else -> localTrack?.artworkUri
    }
    val activeIsPlaying = when {
        isRemoteConnect -> remoteLs!!.isPlaying
        isJamView -> activeJam!!.isPlaying
        else -> localIsPlaying
    }
    val activeDurationMs = when {
        isRemoteConnect -> remoteLs!!.durationMs.coerceAtLeast(1L)
        isJamView -> activeJam!!.track.durationMs.coerceAtLeast(1L)
        else -> (localDurationMs.takeIf { it > 0L } ?: localTrack?.durationMs ?: 0L).coerceAtLeast(1L)
    }
    val effectiveFavoriteTrack = if (isRemoteConnect) matchedLocalForRemote else localTrack

    val backdropState by produceState<Pair<String?, ImageBitmap?>>(initialValue = null to null, key1 = activeArtworkUri) {
        value = activeArtworkUri to container.loadArtworkBitmap(activeArtworkUri, DesktopArtworkLoader.SizeBucket.LARGE.maxDimPx)
    }
    val backdropBitmap = if (backdropState.first == activeArtworkUri) backdropState.second else null
    val remoteSeedColor by produceState<Color?>(initialValue = null, key1 = activeArtworkUri, key2 = isRemoteConnect) {
        value = if (isRemoteConnect && !activeArtworkUri.isNullOrBlank()) {
            withContext(Dispatchers.IO) { DesktopArtworkColorExtractor.extractFromUriOrPath(activeArtworkUri) }
        } else null
    }

    val targetAmbient = (if (isRemoteConnect) remoteSeedColor else seedColor) ?: MaterialTheme.colorScheme.primary
    val ambientColor by animateColorAsState(
        targetValue = targetAmbient,
        animationSpec = tween(durationMillis = 650)
    )
    val baseBg = MaterialTheme.colorScheme.background
    val isPaired = (!settings.syncRoomId.isNullOrBlank() && !settings.syncRoomSecret.isNullOrBlank()) ||
        syncState.connectionState == SyncConnectionState.CONNECTED
    val peersList = remember(syncState.room, settings.syncDeviceId) {
        syncState.room?.devices.orEmpty().filter { it.deviceId != settings.syncDeviceId }
    }

    val nextQueueMissingPeers = remember(queue, currentIndex, peersList) {
        val nextT = queue.getOrNull(currentIndex + 1) ?: return@remember emptyList()
        if (peersList.isEmpty()) return@remember emptyList()
        peersList.filter { peer ->
            peer.tracks.isNotEmpty() && !DesktopSyncHelpers.peerOwnsTrack(peer.tracks, nextT.artist, nextT.title, nextT.durationMs)
        }.map { it.deviceName to nextT.title }
    }

    val seekToUnified: (Long) -> Unit = { ms ->
        if (isRemoteConnect) {
            onSendRemoteCommand(controlledRemotePeer!!.deviceId, "seek", ms.coerceAtLeast(0L), null)
        } else if (isJamListenerWithoutControl) {
            showTakeJamControlDialog = true
        } else {
            container.playbackController.seekTo(ms.coerceAtLeast(0L))
        }
    }
    val togglePlayPauseUnified: () -> Unit = {
        if (isRemoteConnect) {
            onSendRemoteCommand(controlledRemotePeer!!.deviceId, if (activeIsPlaying) "pause" else "play", 0L, null)
        } else if (isJamListenerWithoutControl) {
            showTakeJamControlDialog = true
        } else {
            container.playbackController.togglePlayPause()
        }
    }
    val previousUnified: () -> Unit = {
        if (isRemoteConnect) {
            onSendRemoteCommand(controlledRemotePeer!!.deviceId, "previous", 0L, null)
        } else if (isJamListenerWithoutControl) {
            showTakeJamControlDialog = true
        } else {
            container.playbackController.playPrevious()
        }
    }
    val nextUnified: () -> Unit = {
        if (isRemoteConnect) {
            onSendRemoteCommand(controlledRemotePeer!!.deviceId, "next", 0L, null)
        } else if (isJamListenerWithoutControl) {
            showTakeJamControlDialog = true
        } else {
            container.playbackController.playNext(false)
        }
    }

    Surface(
        color = baseBg,
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                    if (isAmbientMode) {
                        isAmbientMode = false
                    } else {
                        onDismiss()
                    }
                    true
                } else false
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (backdropBitmap != null) {
                Image(
                    bitmap = backdropBitmap,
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

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                ambientColor.copy(alpha = 0.28f),
                                DesktopOverlayPalette.scrimMid,
                                DesktopOverlayPalette.scrimBottom
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 40.dp, vertical = 22.dp)
            ) {
                FullPlayerHeader(
                    container = container,
                    strings = strings,
                    isRemoteConnect = isRemoteConnect,
                    controlledRemotePeer = controlledRemotePeer,
                    remotePeers = remotePeers,
                    localTrack = localTrack,
                    syncState = syncState,
                    nextQueueMissingPeers = nextQueueMissingPeers,
                    isPaired = isPaired,
                    isAmbientMode = isAmbientMode,
                    onSelectRemotePeer = onSelectRemotePeer,
                    onHandoffFromPeer = onHandoffFromPeer,
                    onOpenSync = onOpenSync,
                    onOpenTagEditor = { showTagEditor = true },
                    onToggleFloatingWindow = onToggleFloatingWindow,
                    onToggleAmbientMode = { isAmbientMode = !isAmbientMode },
                    onDismiss = onDismiss
                )

                // Position clock lives in its own lightweight scope so Header/Backdrop/Queue don't recompose every 160ms.
                FullPlayerPositionHost(
                    container = container,
                    isRemoteConnect = isRemoteConnect,
                    remoteLs = remoteLs,
                    isJamView = isJamView,
                    activeJam = activeJam,
                    jamClockOffsetMs = syncState.jamClockOffsetMs
                ) { positionProvider ->
                    if (isAmbientMode) {
                        AmbientKaraokeStage(
                            container = container,
                            artworkUri = activeArtworkUri,
                            title = activeTitle ?: strings.nothingPlaying,
                            artist = activeArtist.orEmpty(),
                            isPlaying = activeIsPlaying,
                            positionProvider = positionProvider,
                            durationMs = activeDurationMs,
                            ambientColor = ambientColor,
                            lyricsState = lyricsState,
                            onSeek = seekToUnified,
                            onTogglePlayPause = togglePlayPauseUnified,
                            onPrevious = previousUnified,
                            onNext = nextUnified,
                            strings = strings
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(42.dp)
                        ) {
                            FullPlayerLeftPanel(
                                container = container,
                                strings = strings,
                                isRemoteConnect = isRemoteConnect,
                                volume = volume,
                                speed = speed,
                                supportsSpeedControl = supportsSpeedControl,
                                shuffleEnabled = shuffleEnabled,
                                repeatMode = repeatMode,
                                favoriteIds = favoriteIds,
                                effectiveFavoriteTrack = effectiveFavoriteTrack,
                                settings = settings,
                                activeTitle = activeTitle,
                                activeArtist = activeArtist,
                                activeAlbum = activeAlbum,
                                activeArtworkUri = activeArtworkUri,
                                activeIsPlaying = activeIsPlaying,
                                positionProvider = positionProvider,
                                activeDurationMs = activeDurationMs,
                                ambientColor = ambientColor,
                                isCoverLoading = isCoverLoading,
                                onSeek = seekToUnified,
                                onTogglePlayPause = togglePlayPauseUnified,
                                onPlayPrevious = previousUnified,
                                onPlayNext = nextUnified,
                                onCycleRepeatMode = { container.playbackController.cycleRepeatMode() },
                                onToggleShuffle = { container.playbackController.toggleShuffle() },
                                onToggleFavorite = {
                                    effectiveFavoriteTrack?.let { container.database.toggleFavorite(it.id) }
                                },
                                onSetVolume = { container.playbackController.setVolume(it) },
                                onToggleMute = { container.playbackController.toggleMute() },
                                onSetPlaybackSpeed = { container.playbackController.setPlaybackSpeed(it) }
                            )

                            FullPlayerRightPanel(
                                container = container,
                                strings = strings,
                                rightTab = rightTab,
                                onSelectTab = { rightTab = it },
                                isRemoteConnect = isRemoteConnect,
                                controlledRemotePeer = controlledRemotePeer,
                                peersList = peersList,
                                localTrack = localTrack,
                                localTracks = localTracks,
                                queue = queue,
                                currentIndex = currentIndex,
                                lyricsState = lyricsState,
                                settings = settings,
                                syncState = syncState,
                                isPaired = isPaired,
                                translationEnabled = translationEnabled,
                                onToggleTranslation = { translationEnabled = !translationEnabled },
                                translationTargetLang = translationTargetLang,
                                onSelectTranslationLang = { translationTargetLang = it },
                                translatedLines = translatedLines,
                                isTranslating = isTranslating,
                                onSeek = seekToUnified,
                                onSendRemoteCommand = onSendRemoteCommand,
                                activeTitle = activeTitle,
                                positionProvider = positionProvider,
                                ambientColor = ambientColor
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTakeJamControlDialog) {
        AlertDialog(
            onDismissRequest = { showTakeJamControlDialog = false },
            title = { Text(strings.jamTakeControlPromptTitle) },
            text = {
                Text(
                    strings.jamTakeControlPromptBody(
                        activeJam?.hostDeviceName.orEmpty().ifBlank { "Host" }
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTakeJamControlDialog = false
                        scope.launch { container.syncManager.takeOverJamHost() }
                    }
                ) {
                    Text(strings.jamTakeControlConfirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTakeJamControlDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showTagEditor && localTrack != null) {
        val target = localTrack!!
        val initialLrc = remember(target.id, lyricsState.lyrics) {
            DesktopLyricsManager.toEditableText(lyricsState.lyrics)
        }
        TrackTagEditorDialog(
            strings = strings,
            track = target,
            initialLyrics = initialLrc,
            onSave = { title, artist, album, mood, vibe, lyrText ->
                val ok = container.editTrackTags(
                    target,
                    TagEdit(
                        title = title,
                        artist = artist,
                        album = album,
                        mood = mood,
                        vibe = vibe,
                        lyrics = lyrText
                    )
                )
                container.showSnack(if (ok) strings.tagsSavedMessage else strings.failed)
                if (ok) showTagEditor = false
            },
            onDismiss = { showTagEditor = false }
        )
    }
}

@Composable
private fun FullPlayerPositionHost(
    container: DesktopAppContainer,
    isRemoteConnect: Boolean,
    remoteLs: com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState?,
    isJamView: Boolean,
    activeJam: com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession?,
    jamClockOffsetMs: Long,
    content: @Composable (positionProvider: () -> Long) -> Unit
) {
    val localPositionMs by container.playbackController.positionMs.collectAsState()
    var remoteClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isRemoteConnect, isJamView, remoteLs?.isPlaying, remoteLs?.updatedAtMs, activeJam?.isPlaying, activeJam?.rev) {
        if ((isRemoteConnect && remoteLs?.isPlaying == true) || (isJamView && activeJam?.isPlaying == true)) {
            while (true) {
                remoteClockMs = System.currentTimeMillis()
                delay(250L)
            }
        } else {
            remoteClockMs = System.currentTimeMillis()
        }
    }

    val activePositionMs = when {
        isRemoteConnect && remoteLs != null -> remoteLs.estimatedPositionMs(remoteClockMs)
        isJamView && activeJam != null -> activeJam.expectedPositionMs(remoteClockMs + jamClockOffsetMs)
        else -> localPositionMs
    }
    content { activePositionMs }
}
