package com.yasinjahantigh.logarhythm.feature.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.ui.draw.blur
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage
import com.yasinjahantigh.logarhythm.ui.components.cleanMetaOrNull
import java.util.Locale
import kotlin.math.abs
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.core.utils.ArtworkColorExtractor
import com.yasinjahantigh.logarhythm.core.utils.FileUtils
import com.yasinjahantigh.logarhythm.core.utils.TimeUtils
import com.yasinjahantigh.logarhythm.core.utils.rememberMediaStoreConsent
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.feature.equalizer.EqualizerScreen
import com.yasinjahantigh.logarhythm.feature.lyrics.LyricsView
import com.yasinjahantigh.logarhythm.feature.lyrics.LyricsViewModel
import com.yasinjahantigh.logarhythm.feature.playlist.AddToPlaylistDialog
import com.yasinjahantigh.logarhythm.feature.playlist.PlaylistViewModel
import com.yasinjahantigh.logarhythm.feature.queue.QueueScreen
import kotlinx.coroutines.launch
import java.io.File
import java.net.URLEncoder
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayerScreen(
    viewModel: PlayerViewModel,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToTagEditor: (String) -> Unit = {},
    onNavigateToArtist: ((String) -> Unit)? = null,
    onNavigateToSync: () -> Unit = {},
    lyricsViewModel: LyricsViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    artistSplitViewModel: com.yasinjahantigh.logarhythm.feature.artist.ArtistSplitViewModel = hiltViewModel()
) {
    val isQueueOpen by viewModel.isQueueOpen.collectAsStateWithLifecycle()

    BackHandler {
        if (isQueueOpen) viewModel.closeQueue() else onCollapse()
    }

    androidx.compose.animation.AnimatedContent(
        targetState = isQueueOpen,
        transitionSpec = {
            if (targetState) {
                (androidx.compose.animation.slideInVertically(
                    initialOffsetY = { it / 6 },
                    animationSpec = tween(240, easing = FastOutSlowInEasing)
                ) + androidx.compose.animation.fadeIn(tween(220)))
                    .togetherWith(androidx.compose.animation.fadeOut(tween(160)))
            } else {
                androidx.compose.animation.fadeIn(tween(220))
                    .togetherWith(
                        androidx.compose.animation.slideOutVertically(
                            targetOffsetY = { it / 6 },
                            animationSpec = tween(200)
                        ) + androidx.compose.animation.fadeOut(tween(180))
                    )
            }
        },
        label = "player_queue_switch"
    ) { queueOpen ->
        if (queueOpen) {
            QueueScreen(
                viewModel = viewModel,
                onNavigateBack = viewModel::closeQueue,
                modifier = modifier,
                playlistViewModel = playlistViewModel
            )
        } else {
            FullPlayerBody(
                viewModel = viewModel,
                onCollapse = onCollapse,
                modifier = modifier,
                onNavigateToTagEditor = onNavigateToTagEditor,
                onNavigateToArtist = onNavigateToArtist,
                onNavigateToSync = onNavigateToSync,
                lyricsViewModel = lyricsViewModel,
                playlistViewModel = playlistViewModel,
                artistSplitViewModel = artistSplitViewModel
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullPlayerBody(
    viewModel: PlayerViewModel,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToTagEditor: (String) -> Unit = {},
    onNavigateToArtist: ((String) -> Unit)? = null,
    onNavigateToSync: () -> Unit = {},
    lyricsViewModel: LyricsViewModel,
    playlistViewModel: PlaylistViewModel,
    artistSplitViewModel: com.yasinjahantigh.logarhythm.feature.artist.ArtistSplitViewModel
) {

    val localTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val localQueue by viewModel.queue.collectAsStateWithLifecycle()
    val localQueueIndex by viewModel.queueIndex.collectAsStateWithLifecycle()
    val localIsPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    // Deliberately NOT read here: position ticks twice a second and would recompose this whole screen.
    val localPositionState = viewModel.position.collectAsStateWithLifecycle()
    val localDurationMs by viewModel.duration.collectAsStateWithLifecycle()
    val controlledRemoteDeviceId by viewModel.controlledRemoteDeviceId.collectAsStateWithLifecycle()
    val remotePeers by viewModel.remotePeers.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val isSyncPaired by viewModel.isSyncPaired.collectAsStateWithLifecycle()
    val allLocalTracks by viewModel.allLocalTracks.collectAsStateWithLifecycle()
    val activeRemotePeer = remember(controlledRemoteDeviceId, remotePeers) {
        controlledRemoteDeviceId?.let { id -> remotePeers.firstOrNull { it.deviceId == id } }
    }
    val activeRemoteState = activeRemotePeer?.listeningState
    val isRemoteControlling = activeRemotePeer != null && activeRemoteState != null
    val shuffle by viewModel.shuffle.collectAsStateWithLifecycle()
    val repeatMode by viewModel.repeatMode.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val playbackPitch by viewModel.playbackPitch.collectAsStateWithLifecycle()
    val slowedReverb by viewModel.slowedReverb.collectAsStateWithLifecycle()
    val abLoopStartMs by viewModel.abLoopStartMs.collectAsStateWithLifecycle()
    val abLoopEndMs by viewModel.abLoopEndMs.collectAsStateWithLifecycle()
    val doubleTapSeekEnabled by viewModel.doubleTapSeekEnabled.collectAsStateWithLifecycle()
    val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()
    val sleepTimerRemainingTracks by viewModel.sleepTimerRemainingTracks.collectAsStateWithLifecycle()
    val isSleepTimerEndOfTrack by viewModel.isSleepTimerEndOfTrack.collectAsStateWithLifecycle()
    val sleepTimerSmartFadeEnabled by viewModel.sleepTimerSmartFadeEnabled.collectAsStateWithLifecycle()
    val currentTrackMoments by viewModel.currentTrackMoments.collectAsStateWithLifecycle()
    val momentTimestampsMs = remember(currentTrackMoments) { currentTrackMoments.map { it.timestampMs } }
    val playlists by playlistViewModel.playlists.collectAsStateWithLifecycle()
    val artistSplitConfig by artistSplitViewModel.config.collectAsStateWithLifecycle()

    val isVinylMode by viewModel.isVinylMode.collectAsStateWithLifecycle()
    val audioOutputState by viewModel.audioOutputState.collectAsStateWithLifecycle()
    val artistInfo by viewModel.currentArtistInfo.collectAsStateWithLifecycle()
    val artistsInfo by viewModel.currentArtistsInfo.collectAsStateWithLifecycle()
    val uiVisibility by viewModel.uiVisibility.collectAsStateWithLifecycle()
    val isInstrumentalSilence by lyricsViewModel.isInstrumentalSilence.collectAsStateWithLifecycle()
    val isFloatingModeActive by viewModel.isFloatingModeActive.collectAsStateWithLifecycle()
    val onToggleFloatingMode = com.yasinjahantigh.logarhythm.feature.floating.rememberFloatingModeController(
        isFloatingActive = isFloatingModeActive,
        onToggleFloating = viewModel::toggleFloatingMode,
        onStartFloating = viewModel::startFloatingMode
    )

    val showLyrics by viewModel.showLyrics.collectAsStateWithLifecycle()
    LaunchedEffect(showLyrics) {
        com.yasinjahantigh.logarhythm.data.analytics.AppDiagnosticContext.onLyricsOpenChanged(showLyrics)
    }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var showFullArtworkDialog by remember { mutableStateOf(false) }
    val showSongShareSheet by viewModel.showShareCardStudio.collectAsStateWithLifecycle()
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showAboutArtistSheet by remember { mutableStateOf(false) }
    var showSongMomentsSheet by remember { mutableStateOf(false) }
    var showTakeJamControlDialog by remember { mutableStateOf(false) }
    var previewedMoment by remember { mutableStateOf<com.yasinjahantigh.logarhythm.data.room.SongMomentEntity?>(null) }
    var isCarMode by remember { mutableStateOf(false) }

    val resolvedRemoteArtworkUrl by produceState<String?>(
        initialValue = activeRemoteState?.artworkUrl?.takeIf { it.isNotBlank() },
        activeRemoteState?.artist,
        activeRemoteState?.title,
        activeRemoteState?.artworkUrl
    ) {
        val direct = activeRemoteState?.artworkUrl?.takeIf { it.isNotBlank() }
        value = if (direct != null) {
            direct
        } else if (activeRemoteState != null) {
            viewModel.resolveRemoteArtworkUrl(activeRemoteState.artist, activeRemoteState.title)
        } else {
            null
        }
    }
    val remoteSyntheticTrack = remember(activeRemotePeer?.deviceId, activeRemoteState, allLocalTracks, resolvedRemoteArtworkUrl) {
        val ls = activeRemoteState ?: return@remember null
        val matchId = SyncTrackMatcher.buildIndex(allLocalTracks)
            .match(ls.artist, ls.title, ls.durationMs).localTrackId
        val matched = matchId?.let { id -> allLocalTracks.firstOrNull { it.id == id } }
        matched?.copy(artworkUri = matched.artworkUri ?: resolvedRemoteArtworkUrl)
            ?: Track(
                id = "remote_${activeRemotePeer?.deviceId.orEmpty()}_${ls.artist}_${ls.title}",
                title = ls.title,
                artist = ls.artist,
                album = ls.album,
                durationMs = ls.durationMs.coerceAtLeast(1L),
                artworkUri = resolvedRemoteArtworkUrl,
                sourceType = SourceType.WEB,
                uri = ""
            )
    }
    val remotePositionState = produceState(
        initialValue = activeRemoteState?.estimatedPositionMs() ?: 0L,
        isRemoteControlling,
        activeRemoteState?.positionMs,
        activeRemoteState?.isPlaying,
        activeRemoteState?.updatedAtMs,
        activeRemoteState?.title
    ) {
        val ls = activeRemoteState
        if (ls == null || !isRemoteControlling) {
            value = 0L
            return@produceState
        }
        value = ls.estimatedPositionMs()
        while (ls.isPlaying) {
            kotlinx.coroutines.delay(250L)
            value = ls.estimatedPositionMs()
        }
    }
    val jamFallback = syncState.jamFallbackDisplay
    val isJamCoverLyricsMode = !isRemoteControlling &&
        syncState.jamRole == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.LISTENER &&
        jamFallback != null
    val jamFallbackTrack = remember(jamFallback) {
        jamFallback?.let { fb ->
            Track(
                id = "jam_fb_${fb.track.artist}_${fb.track.title}",
                title = fb.track.title,
                artist = fb.track.artist,
                album = fb.track.album,
                durationMs = fb.track.durationMs.coerceAtLeast(1L),
                artworkUri = fb.artworkUrl,
                sourceType = SourceType.WEB,
                uri = ""
            )
        }
    }
    val jamPositionState = produceState(
        initialValue = syncState.activeJam?.expectedPositionMs(System.currentTimeMillis() + syncState.jamClockOffsetMs) ?: 0L,
        isJamCoverLyricsMode,
        syncState.activeJam?.rev,
        syncState.activeJam?.isPlaying,
        syncState.activeJam?.positionMs,
        syncState.jamClockOffsetMs
    ) {
        val jam = syncState.activeJam
        if (!isJamCoverLyricsMode || jam == null) {
            value = 0L
            return@produceState
        }
        value = jam.expectedPositionMs(System.currentTimeMillis() + syncState.jamClockOffsetMs)
        while (jam.isPlaying) {
            kotlinx.coroutines.delay(250L)
            value = jam.expectedPositionMs(System.currentTimeMillis() + syncState.jamClockOffsetMs)
        }
    }
    val track = when {
        isRemoteControlling -> remoteSyntheticTrack
        isJamCoverLyricsMode -> jamFallbackTrack
        else -> localTrack
    }
    val remoteQueue = remember(activeRemoteState?.queue, allLocalTracks) {
        val ls = activeRemoteState ?: return@remember emptyList()
        val idx = SyncTrackMatcher.buildIndex(allLocalTracks)
        ls.queue.mapIndexed { qIdx, qt ->
            val mId = idx.match(qt.artist, qt.title, qt.durationMs).localTrackId
            mId?.let { id -> allLocalTracks.firstOrNull { it.id == id } }
                ?: Track(
                    id = "remote_q_${qIdx}_${qt.artist}_${qt.title}",
                    title = qt.title,
                    artist = qt.artist,
                    album = qt.album,
                    durationMs = qt.durationMs,
                    artworkUri = qt.artworkUrl.ifBlank { null },
                    sourceType = SourceType.WEB,
                    uri = ""
                )
        }
    }
    val queue = if (isRemoteControlling && remoteQueue.isNotEmpty()) remoteQueue else localQueue
    val queueIndex = if (isRemoteControlling && remoteQueue.isNotEmpty()) {
        (activeRemoteState?.queueIndex ?: 0).coerceIn(0, (remoteQueue.size - 1).coerceAtLeast(0))
    } else localQueueIndex
    val isPlaying = when {
        isRemoteControlling -> activeRemoteState?.isPlaying == true
        isJamCoverLyricsMode -> syncState.activeJam?.isPlaying == true
        else -> localIsPlaying
    }
    val positionState = when {
        isRemoteControlling -> remotePositionState
        isJamCoverLyricsMode -> jamPositionState
        else -> localPositionState
    }
    val durationMs = when {
        isRemoteControlling -> activeRemoteState?.durationMs ?: 0L
        isJamCoverLyricsMode -> jamFallback?.track?.durationMs ?: 0L
        else -> localDurationMs
    }
    val isJamListenerWithoutControl = !isRemoteControlling &&
        syncState.activeJam != null &&
        syncState.jamRole == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.LISTENER
    val onPlayerSeek: (Long) -> Unit = { pos ->
        val peerId = activeRemotePeer?.deviceId
        if (isRemoteControlling && peerId != null) {
            viewModel.sendRemoteCommand(peerId, "seek", pos)
        } else if (isJamListenerWithoutControl) {
            showTakeJamControlDialog = true
        } else {
            viewModel.seekTo(pos)
        }
    }
    val onPlayerTogglePlayPause: () -> Unit = {
        val peerId = activeRemotePeer?.deviceId
        if (isRemoteControlling && peerId != null) {
            viewModel.sendRemoteCommand(peerId, if (isPlaying) "pause" else "play")
        } else if (isJamListenerWithoutControl) {
            showTakeJamControlDialog = true
        } else {
            viewModel.togglePlayPause()
        }
    }
    val onPlayerNext: () -> Unit = {
        val peerId = activeRemotePeer?.deviceId
        if (isRemoteControlling && peerId != null) {
            viewModel.sendRemoteCommand(peerId, "next")
        } else if (isJamListenerWithoutControl) {
            showTakeJamControlDialog = true
        } else {
            viewModel.next()
        }
    }
    val onPlayerPrevious: () -> Unit = {
        val peerId = activeRemotePeer?.deviceId
        if (isRemoteControlling && peerId != null) {
            viewModel.sendRemoteCommand(peerId, "previous")
        } else if (isJamListenerWithoutControl) {
            showTakeJamControlDialog = true
        } else {
            viewModel.previous()
        }
    }
    val nextTrack = remember(queue, queueIndex) { queue.getOrNull(queueIndex + 1) }
    val silencePulseActive = isPlaying && isInstrumentalSilence
    val context = LocalContext.current
    val mediaStoreConsent = rememberMediaStoreConsent()

    val coroutineScope = rememberCoroutineScope()
    val collapseOffsetY = remember { Animatable(0f) }
    val collapseDragState = rememberDraggableState { delta ->
        val next = (collapseOffsetY.value + delta).coerceAtLeast(0f)
        coroutineScope.launch { collapseOffsetY.snapTo(next) }
    }
    val onCollapseDragStopped: suspend kotlinx.coroutines.CoroutineScope.(Float) -> Unit = { velocity ->
        coroutineScope.launch {
            if (collapseOffsetY.value > 180f || velocity > 900f) {
                collapseOffsetY.animateTo(1200f, tween(170))
                onCollapse()
                collapseOffsetY.snapTo(0f)
            } else {
                collapseOffsetY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 420f))
            }
        }
    }

    if (showAudioOutputSheet) {
        AudioOutputPickerSheet(
            state = audioOutputState,
            onRefresh = viewModel::refreshAudioOutputs,
            onSelectDevice = { device ->
                val switched = viewModel.selectAudioOutput(device)
                if (!switched) {
                    showAudioOutputSheet = false
                    viewModel.openSystemAudioOutputSwitcher(context)
                }
            },
            onVolumeChange = viewModel::setMediaVolume,
            onOpenSystemSwitcher = {
                showAudioOutputSheet = false
                viewModel.openSystemAudioOutputSwitcher(context)
            },
            roomDevices = syncState.room?.devices.orEmpty(),
            selfDeviceId = viewModel.syncDeviceId,
            isPaired = isSyncPaired,
            connectionState = syncState.connectionState,
            controlledRemoteDeviceId = controlledRemoteDeviceId,
            onSelectRemoteDevice = { deviceId ->
                viewModel.selectRemoteDevice(deviceId)
            },
            onManageDevices = {
                showAudioOutputSheet = false
                onNavigateToSync()
            },
            onDismiss = { showAudioOutputSheet = false }
        )
    }

    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            currentSpeed = playbackSpeed,
            onSpeedSelected = viewModel::setPlaybackSpeed,
            currentPitch = playbackPitch,
            onPitchSelected = viewModel::setPlaybackPitch,
            slowedReverbEnabled = slowedReverb,
            onToggleSlowedReverb = viewModel::setSlowedReverb,
            onReset = viewModel::resetPlaybackSpeedAndPitch,
            onDismiss = { showSpeedDialog = false }
        )
    }

    if (isCarMode) {
        CarModeOverlay(
            track = track,
            isPlaying = isPlaying,
            isFavorite = isFavorite,
            onTogglePlayPause = onPlayerTogglePlayPause,
            onPrevious = onPlayerPrevious,
            onNext = onPlayerNext,
            onToggleFavorite = viewModel::toggleFavorite,
            onExit = { isCarMode = false }
        )
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            remainingMs = sleepTimerRemainingMs,
            remainingTracks = sleepTimerRemainingTracks,
            isEndOfTrack = isSleepTimerEndOfTrack,
            onSetTimerMinutes = viewModel::setSleepTimer,
            onSetTimerTracks = viewModel::setSleepTimerTracks,
            onSetEndOfTrack = viewModel::setSleepTimerEndOfTrack,
            onCancelTimer = viewModel::cancelSleepTimer,
            smartFadeEnabled = sleepTimerSmartFadeEnabled,
            onToggleSmartFade = viewModel::setSleepTimerSmartFadeEnabled,
            onDismiss = { showSleepTimerDialog = false }
        )
    }

    if (showSongMomentsSheet && track != null) {
        SongMomentsSheet(
            track = track,
            currentPositionMs = positionState.value,
            moments = currentTrackMoments,
            onAddMoment = { ts, note, photoUri ->
                viewModel.addSongMoment(track.id, ts, note, photoUri)
            },
            onJumpToMoment = viewModel::seekTo,
            onDeleteMoment = viewModel::deleteSongMoment,
            onDismiss = { showSongMomentsSheet = false }
        )
    }

    previewedMoment?.let { moment ->
        AlertDialog(
            onDismissRequest = { previewedMoment = null },
            title = {
                Text("${stringResource(R.string.song_moment_popup_label)} · ${TimeUtils.formatDuration(moment.timestampMs)}")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!moment.photoPath.isNullOrBlank()) {
                        AsyncImage(
                            model = File(moment.photoPath),
                            contentDescription = stringResource(R.string.song_moments_photo_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    if (moment.note.isNotBlank()) {
                        Text(
                            text = moment.note,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPlayerSeek(moment.timestampMs)
                        previewedMoment = null
                    }
                ) {
                    Text(TimeUtils.formatDuration(moment.timestampMs))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            previewedMoment = null
                            showSongMomentsSheet = true
                        }
                    ) {
                        Text(stringResource(R.string.song_moments_title))
                    }
                    TextButton(onClick = { previewedMoment = null }) {
                        Text(stringResource(R.string.btn_close))
                    }
                }
            }
        )
    }

    if (showEqualizerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showEqualizerSheet = false }
        ) {
            EqualizerScreen(
                onNavigateBack = { showEqualizerSheet = false }
            )
        }
    }

    if (showAddToPlaylistDialog && track != null) {
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { showAddToPlaylistDialog = false },
            onSelectPlaylist = { playlist ->
                playlistViewModel.addTrackToPlaylist(playlist.id, track.id)
                showAddToPlaylistDialog = false
                Toast.makeText(context, context.getString(R.string.added_to_playlist, playlist.name), Toast.LENGTH_SHORT).show()
            },
            onCreatePlaylist = { name ->
                playlistViewModel.createPlaylist(name)
            }
        )
    }

    if (showDetailsDialog && track != null) {
        FullPlayerSongDetailsDialog(
            track = track,
            onDismiss = { showDetailsDialog = false }
        )
    }

    if (showFullArtworkDialog && track != null) {
        FullArtworkDialog(
            track = track,
            onDismiss = { showFullArtworkDialog = false }
        )
    }

    if (showDeleteConfirmDialog && track != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text(stringResource(R.string.dialog_delete_song_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.dialog_delete_song_confirm,
                        track.title.cleanMetaOrNull() ?: track.title
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetTrack = track
                        showDeleteConfirmDialog = false
                        mediaStoreConsent.delete(
                            track = targetTrack,
                            onApproved = { approvedTrack ->
                                viewModel.deleteCurrentTrack(approvedTrack) { deleted ->
                                    Toast.makeText(
                                        context,
                                        context.getString(if (deleted) R.string.song_deleted else R.string.track_delete_failed),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onCancelled = {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.track_delete_failed),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("player_delete_confirm_button")
                ) {
                    Text(stringResource(R.string.btn_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                    modifier = Modifier.testTag("player_delete_cancel_button")
                ) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    if (showTakeJamControlDialog) {
        AlertDialog(
            onDismissRequest = { showTakeJamControlDialog = false },
            title = { Text(stringResource(R.string.jam_take_control_prompt_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.jam_take_control_prompt_body,
                        syncState.activeJam?.hostDeviceName.orEmpty().ifBlank { "Host" }
                    )
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        showTakeJamControlDialog = false
                        viewModel.takeOverJamHost()
                    }
                ) {
                    Text(stringResource(R.string.jam_take_control_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTakeJamControlDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    if (showAboutArtistSheet && track != null) {
        AboutArtistSheet(
            track = track,
            artistsInfo = artistsInfo.ifEmpty { listOfNotNull(artistInfo) },
            onPlayTrack = { t -> viewModel.play(listOf(t), 0) },
            onOpenArtistPage = onNavigateToArtist,
            onDismiss = { showAboutArtistSheet = false }
        )
    }

    val scheme = MaterialTheme.colorScheme
    val surfaceColor = scheme.surface
    var dynamicArtworkColor by remember { mutableStateOf(surfaceColor) }

    LaunchedEffect(track?.artworkUri) {
        if (track?.artworkUri != null) {
            val extracted = ArtworkColorExtractor.extractDominantColor(context, track.artworkUri, surfaceColor)
            dynamicArtworkColor = extracted
        } else {
            dynamicArtworkColor = surfaceColor
        }
    }

    val animatedBgColorState = animateColorAsState(
        targetValue = dynamicArtworkColor,
        animationSpec = tween(durationMillis = 700),
        label = "player_bg_color"
    )

    if (showSongShareSheet && track != null) {
        com.yasinjahantigh.logarhythm.ui.components.SongShareStudioSheet(
            track = track,
            defaultAccentColor = animatedBgColorState.value.toArgb(),
            onShareAudioFile = { shareTrack(context, track) },
            onDismiss = { viewModel.setShowShareCardStudio(false) }
        )
    }

    val albumText = track?.album.cleanMetaOrNull()
    val timerLabel: String? = when {
        sleepTimerRemainingTracks != null -> {
            val count = sleepTimerRemainingTracks ?: 0
            if (count == 1) {
                stringResource(R.string.sleep_timer_end_of_track)
            } else {
                stringResource(R.string.sleep_timer_tracks_remaining, count)
            }
        }
        sleepTimerRemainingMs == null -> null
        isSleepTimerEndOfTrack -> stringResource(R.string.sleep_timer_end_of_track)
        else -> TimeUtils.formatDuration(sleepTimerRemainingMs ?: 0L)
    }
    val speedLabel: String? = if (abs(playbackSpeed - 1.0f) > 0.01f || abs(playbackPitch - 1.0f) > 0.01f || slowedReverb) {
        String.format(Locale.US, "%.1fx", playbackSpeed)
    } else null

    val abLoopStatusText: String? = when {
        abLoopStartMs != null && abLoopEndMs != null ->
            "${TimeUtils.formatDuration(abLoopStartMs!!)} – ${TimeUtils.formatDuration(abLoopEndMs!!)}"
        abLoopStartMs != null ->
            "A: ${TimeUtils.formatDuration(abLoopStartMs!!)} → B?"
        else -> null
    }
    val abLoopMenuLabel: String? = when {
        abLoopStartMs == null -> null
        abLoopEndMs == null -> stringResource(R.string.player_ab_loop_set_b)
        else -> stringResource(R.string.player_ab_loop_clear)
    }

    val onRewind10 = { onPlayerSeek((positionState.value - 10_000L).coerceAtLeast(0L)) }
    val onForward10 = { onPlayerSeek((positionState.value + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))) }

    val primaryArtistPhotoUri = artistsInfo.firstOrNull()?.photoUri
    val isExternalAudioOutput = isRemoteControlling || audioOutputState.activeKind != com.yasinjahantigh.logarhythm.playback.AudioOutputKind.SPEAKER
    val outputActionIcon = if (isRemoteControlling) Icons.Default.Devices else audioOutputState.activeKind.icon()
    val outputActionLabel = when {
        isRemoteControlling -> activeRemotePeer.deviceName
        isExternalAudioOutput && audioOutputState.activeName.isNotBlank() -> audioOutputState.activeName
        else -> stringResource(R.string.player_action_devices)
    }
    val showFallbackOutputButton = uiVisibility.playerShowOutputButton && !uiVisibility.playerShowQuickActions

    // The middle of the screen: big artwork, or lyrics (with a compact song row in portrait).
    val stage: @Composable (Modifier, Boolean, Boolean) -> Unit = { stageModifier, compactIdentity, compactHeight ->
        Box(modifier = stageModifier) {
            androidx.compose.animation.AnimatedContent(
                targetState = showLyrics,
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260)) +
                        androidx.compose.animation.scaleIn(initialScale = 0.94f, animationSpec = androidx.compose.animation.core.tween(260)))
                        .togetherWith(
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)) +
                                androidx.compose.animation.scaleOut(targetScale = 0.96f, animationSpec = androidx.compose.animation.core.tween(180))
                        )
                },
                label = "player_stage"
            ) { lyricsOn ->
                if (lyricsOn) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (compactIdentity) {
                            CompactTrackRow(
                                track = track,
                                isFavorite = isFavorite,
                                onToggleFavorite = viewModel::toggleFavorite,
                                audioOutputState = audioOutputState,
                                onOpenAudioOutput = if (showFallbackOutputButton) {
                                    { showAudioOutputSheet = true }
                                } else null,
                                artistPhotoUri = primaryArtistPhotoUri,
                                showArtistBadge = uiVisibility.showArtistPortraitBadges,
                                onOpenAboutArtist = { showAboutArtistSheet = true },
                                compact = compactHeight
                            )
                        }
                        if (isJamCoverLyricsMode) {
                            JamFallbackLyricsPanel(
                                lyrics = jamFallback?.lyrics,
                                isLoading = jamFallback?.isLoading == true,
                                positionState = jamPositionState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(top = 4.dp, bottom = if (compactHeight) 2.dp else 8.dp)
                            )
                        } else {
                            LyricsView(
                                viewModel = lyricsViewModel,
                                onNext = onPlayerNext,
                                onPrevious = onPlayerPrevious,
                                isFloatingModeActive = isFloatingModeActive,
                                onToggleFloatingMode = onToggleFloatingMode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(top = 4.dp, bottom = if (compactHeight) 2.dp else 8.dp)
                            )
                        }
                    }
                } else {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        val artworkSize = minOf(
                            maxWidth,
                            maxHeight - 8.dp,
                            if (maxWidth >= 520.dp) 460.dp else 430.dp
                        ).coerceAtLeast(132.dp)
                        PlayerArtwork(
                            track = track,
                            isPlaying = isPlaying,
                            isVinylMode = isVinylMode,
                            silencePulseActive = silencePulseActive,
                            glowColorState = animatedBgColorState,
                            queue = queue,
                            currentIndex = queueIndex,
                            doubleTapSeekEnabled = doubleTapSeekEnabled,
                            positionProvider = { positionState.value },
                            durationMs = durationMs,
                            onSeek = onPlayerSeek,
                            onRewind10 = onRewind10,
                            onForward10 = onForward10,
                            onCommit = { delta, targetIndex ->
                                if (isJamListenerWithoutControl) showTakeJamControlDialog = true
                                else viewModel.commitCoverPeek(delta, targetIndex)
                            },
                            onArtworkClick = { showFullArtworkDialog = true },
                            modifier = Modifier.size(artworkSize)
                        )
                    }
                }
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val dy = collapseOffsetY.value
                translationY = dy
                if (dy > 0f) {
                    val frac = (dy / 900f).coerceIn(0f, 1f)
                    val s = 1f - frac * 0.04f
                    scaleX = s
                    scaleY = s
                    alpha = 1f - frac * 0.22f
                }
            }
            .draggable(
                orientation = Orientation.Vertical,
                enabled = !showLyrics,
                state = collapseDragState,
                onDragStopped = onCollapseDragStopped
            )
            .testTag("full_player_screen"),
        color = surfaceColor,
        contentColor = scheme.onSurface
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PlayerBackdrop(
                tintState = animatedBgColorState,
                glow = scheme.tertiary,
                silencePulseActive = silencePulseActive
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // Only use side-by-side layout when actually landscape; portrait tablets stay single-column.
                val isLandscapeLayout = maxWidth > maxHeight && maxWidth >= 540.dp
                val isCompactWidth = maxWidth < 380.dp
                val isCompactHeight = maxHeight < 760.dp || (showLyrics && maxHeight < 860.dp)
                val isCompactLayout = isCompactWidth || isCompactHeight

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1120.dp)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = if (isLandscapeLayout) 32.dp else if (isCompactWidth) 16.dp else 22.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .draggable(
                                orientation = Orientation.Vertical,
                                enabled = true,
                                state = collapseDragState,
                                onDragStopped = onCollapseDragStopped
                            )
                    ) {
                        FullPlayerHeader(
                        isPlaying = isPlaying,
                        subtitle = albumText?.takeUnless {
                            it.equals(track?.artist.cleanMetaOrNull(), ignoreCase = true)
                        },
                        isVinylMode = isVinylMode,
                        onCollapse = onCollapse,
                        onToggleVinyl = { viewModel.setVinylMode(!isVinylMode) },
                        onStartRadio = {
                            viewModel.startTrackRadio { count ->
                                val message = if (count > 0) {
                                    context.getString(R.string.player_radio_started, count)
                                } else {
                                    context.getString(R.string.player_radio_empty)
                                }
                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenEqualizer = { showEqualizerSheet = true },
                        onAddToPlaylist = { showAddToPlaylistDialog = true },
                        onSearchGoogleLyrics = {
                            if (track != null) {
                                val query = "${track.title} ${track.artist} lyrics"
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${URLEncoder.encode(query, "UTF-8")}"))
                                runCatching { context.startActivity(intent) }.onFailure {
                                    Toast.makeText(context, context.getString(R.string.no_browser_available), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onOpenSongDetails = { showDetailsDialog = true },
                        onShareSong = {
                            if (track != null) {
                                viewModel.setShowShareCardStudio(true)
                            }
                        },
                        onEditSongDetails = { track?.let { onNavigateToTagEditor(it.id) } },
                        speedLabel = speedLabel,
                        onOpenSpeed = { showSpeedDialog = true },
                        abLoopLabel = abLoopMenuLabel,
                        onToggleAbLoop = viewModel::toggleAbLoopMarker,
                        onOpenCarMode = { isCarMode = true },
                        onHideSong = {
                            viewModel.hideCurrentTrack { hidden ->
                                Toast.makeText(context, context.getString(R.string.track_hidden_toast, hidden.title), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDeleteSong = if (track != null) {
                            { showDeleteConfirmDialog = true }
                        } else null,
                        nextTrackTitle = nextTrack?.title.cleanMetaOrNull(),
                        nextTrackArtworkUri = nextTrack?.artworkUri,
                        showNextInHeader = uiVisibility.playerShowUpNextHeader,
                        onOpenQueue = viewModel::openQueue,
                        isFloatingModeActive = isFloatingModeActive,
                        onToggleFloatingMode = onToggleFloatingMode,
                        momentsCount = currentTrackMoments.size,
                        onOpenSongMoments = if (track != null && !isRemoteControlling && !isJamCoverLyricsMode) {
                            { showSongMomentsSheet = true }
                        } else null
                    )
                    }

                    JamPlayerLookaheadBanner(
                        syncState = syncState,
                        isJamCoverLyricsMode = isJamCoverLyricsMode,
                        onDownloadCurrent = viewModel::downloadCurrentJamTrack,
                        onDownloadUpcoming = viewModel::downloadUpcomingJamTrack,
                        onSkipToShared = viewModel::skipJamToSharedTrack,
                        onTakeControl = { showTakeJamControlDialog = true }
                    )

                    if (isRemoteControlling) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Devices,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.sync_controlling_remote, activeRemotePeer.deviceName),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { viewModel.handoffFromPeer(activeRemotePeer) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.sync_handoff_continue_here),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.selectRemoteDevice(null) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.sync_back_to_this_phone),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }

                    if (!showLyrics) {
                        com.yasinjahantigh.logarhythm.ui.components.FeatureMicroTip(
                            hintId = if (isVinylMode) {
                                com.yasinjahantigh.logarhythm.ui.components.FeatureHintIds.PLAYER_VINYL
                            } else {
                                com.yasinjahantigh.logarhythm.ui.components.FeatureHintIds.PLAYER_COVER
                            },
                            text = stringResource(
                                if (isVinylMode) R.string.tip_player_vinyl else R.string.tip_player_cover
                            ),
                            icon = if (isVinylMode) Icons.Filled.Album else Icons.Filled.TouchApp,
                            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                        )
                    }

                    if (isLandscapeLayout) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(28.dp)
                        ) {
                            stage(Modifier.weight(0.95f).fillMaxHeight(), false, true)

                            Column(
                                modifier = Modifier
                                    .weight(1.05f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.Center
                            ) {
                                TrackIdentityAndActions(
                                    track = track,
                                    isFavorite = isFavorite,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    audioOutputState = audioOutputState,
                                    onOpenAudioOutput = if (showFallbackOutputButton) {
                                        { showAudioOutputSheet = true }
                                    } else null,
                                    showFormatBadge = uiVisibility.playerShowFormatBadge,
                                    showArtistBadge = uiVisibility.showArtistPortraitBadges,
                                    artistPhotoUri = primaryArtistPhotoUri,
                                    onOpenAboutArtist = { showAboutArtistSheet = true }
                                )
                                PlaybackTimeline(
                                    positionState = positionState,
                                    durationMs = durationMs,
                                    trackKey = track?.id.orEmpty(),
                                    showRemainingTime = showRemainingTime,
                                    onRemainingTimeClick = { showRemainingTime = !showRemainingTime },
                                    onSeek = onPlayerSeek,
                                    onRewind10 = onRewind10,
                                    onForward10 = onForward10,
                                    showSeekButtons = uiVisibility.playerShowSeekButtons,
                                    useWaveform = uiVisibility.playerWaveformSeekbar,
                                    momentTimestampsMs = momentTimestampsMs,
                                    onMomentPinClick = { ts ->
                                        previewedMoment = currentTrackMoments.minByOrNull { abs(it.timestampMs - ts) }
                                    },
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                                FullPlayerControls(
                                    isPlaying = isPlaying,
                                    shuffle = shuffle,
                                    repeatMode = repeatMode,
                                    onTogglePlayPause = onPlayerTogglePlayPause,
                                    onPrevious = onPlayerPrevious,
                                    onNext = onPlayerNext,
                                    onToggleShuffle = viewModel::toggleShuffle,
                                    onCycleRepeat = viewModel::cycleRepeat,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    compact = true
                                )
                                if (uiVisibility.playerShowQuickActions) {
                                    PlayerQuickActions(
                                        showLyrics = showLyrics,
                                        onToggleLyrics = { viewModel.setShowLyrics(!showLyrics) },
                                        timerLabel = timerLabel,
                                        onOpenTimer = { showSleepTimerDialog = true },
                                        outputIcon = outputActionIcon,
                                        outputLabel = outputActionLabel,
                                        outputActive = isExternalAudioOutput,
                                        onOpenAudioOutput = { showAudioOutputSheet = true },
                                        onOpenQueue = viewModel::openQueue,
                                        showOutputAction = uiVisibility.playerShowOutputButton
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .widthIn(max = 580.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                        stage(Modifier.fillMaxWidth().weight(1f), true, isCompactHeight)

                        if (!showLyrics) {
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 14.dp))
                            TrackIdentityAndActions(
                                track = track,
                                isFavorite = isFavorite,
                                onToggleFavorite = viewModel::toggleFavorite,
                                audioOutputState = audioOutputState,
                                onOpenAudioOutput = if (showFallbackOutputButton) {
                                    { showAudioOutputSheet = true }
                                } else null,
                                showFormatBadge = uiVisibility.playerShowFormatBadge,
                                showArtistBadge = uiVisibility.showArtistPortraitBadges,
                                artistPhotoUri = primaryArtistPhotoUri,
                                onOpenAboutArtist = { showAboutArtistSheet = true }
                            )
                        }

                        if (abLoopStatusText != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                onClick = viewModel::toggleAbLoopMarker,
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "A–B · $abLoopStatusText",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.player_ab_loop_clear),
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable { viewModel.clearAbLoop() },
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        LiveMomentPopupBanner(
                            moments = currentTrackMoments,
                            positionState = positionState,
                            onMomentClick = { previewedMoment = it }
                        )

                        PlaybackTimeline(
                            positionState = positionState,
                            durationMs = durationMs,
                            trackKey = track?.id.orEmpty(),
                            showRemainingTime = showRemainingTime,
                            onRemainingTimeClick = { showRemainingTime = !showRemainingTime },
                            onSeek = onPlayerSeek,
                            onRewind10 = onRewind10,
                            onForward10 = onForward10,
                            showSeekButtons = uiVisibility.playerShowSeekButtons,
                            useWaveform = uiVisibility.playerWaveformSeekbar,
                            momentTimestampsMs = momentTimestampsMs,
                            onMomentPinClick = { ts ->
                                previewedMoment = currentTrackMoments.minByOrNull { abs(it.timestampMs - ts) }
                            },
                            compact = isCompactHeight,
                            modifier = Modifier.padding(top = if (isCompactHeight) 2.dp else 8.dp)
                        )

                        FullPlayerControls(
                            isPlaying = isPlaying,
                            shuffle = shuffle,
                            repeatMode = repeatMode,
                            onTogglePlayPause = onPlayerTogglePlayPause,
                            onPrevious = onPlayerPrevious,
                            onNext = onPlayerNext,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeat,
                            compact = isCompactLayout,
                            modifier = Modifier.padding(
                                top = if (isCompactHeight) 2.dp else 6.dp,
                                bottom = if (isCompactHeight) 6.dp else 14.dp
                            )
                        )

                        if (uiVisibility.playerShowQuickActions) {
                            PlayerQuickActions(
                                showLyrics = showLyrics,
                                onToggleLyrics = { viewModel.setShowLyrics(!showLyrics) },
                                timerLabel = timerLabel,
                                onOpenTimer = { showSleepTimerDialog = true },
                                outputIcon = outputActionIcon,
                                outputLabel = outputActionLabel,
                                outputActive = isExternalAudioOutput,
                                onOpenAudioOutput = { showAudioOutputSheet = true },
                                onOpenQueue = viewModel::openQueue,
                                showOutputAction = uiVisibility.playerShowOutputButton,
                                compact = isCompactHeight,
                                modifier = Modifier.padding(bottom = if (isCompactHeight) 2.dp else 6.dp)
                            )
                        }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Backdrop: the artwork's colour pools at the top and a second theme-tinted glow sits at the
 * bottom, then a scrim fades it into the surface so text always stays readable.
 */
@Composable
private fun LiveMomentPopupBanner(
    moments: List<com.yasinjahantigh.logarhythm.data.room.SongMomentEntity>,
    positionState: State<Long>,
    onMomentClick: (com.yasinjahantigh.logarhythm.data.room.SongMomentEntity) -> Unit
) {
    if (moments.isEmpty()) return
    val pos = positionState.value
    val activeMoment = moments.firstOrNull { pos in (it.timestampMs - 400L)..(it.timestampMs + 3_500L) }
    androidx.compose.animation.AnimatedVisibility(visible = activeMoment != null) {
        val m = activeMoment ?: return@AnimatedVisibility
        Surface(
            onClick = { onMomentClick(m) },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!m.photoPath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(m.photoPath),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${stringResource(R.string.song_moment_popup_label)} · ${TimeUtils.formatDuration(m.timestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    if (m.note.isNotBlank()) {
                        Text(
                            text = m.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberConditionalPulseWave(
    active: Boolean,
    durationMs: Int,
    label: String
): State<Float> {
    return if (active) {
        val transition = rememberInfiniteTransition(label = label)
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "${label}_wave"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
}

@Composable
private fun PlayerBackdrop(
    tintState: State<Color>,
    glow: Color,
    silencePulseActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val surface = MaterialTheme.colorScheme.surface
    val pulseMixState = animateFloatAsState(
        targetValue = if (silencePulseActive) 1f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "backdrop_silence_mix"
    )
    val shouldAnimatePulse = silencePulseActive || pulseMixState.value > 0.01f
    val breathWaveState = rememberConditionalPulseWave(
        active = shouldAnimatePulse,
        durationMs = 1900,
        label = "backdrop_silence_breath"
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val glowBrush = Brush.radialGradient(
                    colors = listOf(glow.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.82f),
                    radius = size.maxDimension * 0.65f
                )
                val surfaceScrim = Brush.verticalGradient(
                    0f to surface.copy(alpha = 0.20f),
                    0.48f to surface.copy(alpha = 0.68f),
                    0.78f to surface.copy(alpha = 0.94f),
                    1f to surface
                )
                var cachedTint: Color? = null
                var cachedSurfaceTint: Color = surface
                var cachedTintBrush: Brush? = null
                var cachedSilenceHalo: Brush? = null

                onDrawBehind {
                    val tint = tintState.value
                    if (cachedTint != tint) {
                        cachedTint = tint
                        cachedSurfaceTint = Color(
                            androidx.core.graphics.ColorUtils.blendARGB(
                                surface.toArgb(),
                                tint.toArgb(),
                                0.14f
                            )
                        )
                        cachedTintBrush = Brush.radialGradient(
                            colors = listOf(tint.copy(alpha = 0.48f), tint.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.22f),
                            radius = size.maxDimension * 0.78f
                        )
                        cachedSilenceHalo = Brush.radialGradient(
                            colors = listOf(tint.copy(alpha = 0.42f), glow.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.36f),
                            radius = size.maxDimension * 0.72f
                        )
                    }
                    drawRect(color = cachedSurfaceTint)
                    cachedTintBrush?.let { drawRect(brush = it) }
                    drawRect(brush = glowBrush)
                    val pulseMix = pulseMixState.value
                    if (pulseMix > 0.01f) {
                        cachedSilenceHalo?.let { halo ->
                            drawRect(
                                brush = halo,
                                alpha = (pulseMix * (0.35f + 0.65f * breathWaveState.value)).coerceIn(0f, 1f)
                            )
                        }
                    }
                    drawRect(brush = surfaceScrim)
                }
            }
    )
}

/**
 * The hero artwork. It breathes with playback (full size while playing, gently receded while
 * paused), casts a soft shadow tinted by its own colours, and can be swiped sideways to skip.
 * Vinyl mode (from the menu) keeps the same footprint and gestures.
 */
@Composable
private fun PlayerArtwork(
    track: Track?,
    isPlaying: Boolean,
    isVinylMode: Boolean,
    silencePulseActive: Boolean,
    glowColorState: State<Color>,
    queue: List<Track>,
    currentIndex: Int,
    doubleTapSeekEnabled: Boolean,
    positionProvider: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onRewind10: () -> Unit,
    onForward10: () -> Unit,
    onCommit: (Int, Int) -> Unit,
    onArtworkClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isVinylMode) {
        VinylSleeveStage(
            track = track,
            isPlaying = isPlaying,
            queue = queue,
            currentIndex = currentIndex,
            positionProvider = positionProvider,
            durationMs = durationMs,
            onSeek = onSeek,
            onCommit = onCommit,
            onArtworkClick = onArtworkClick,
            modifier = modifier
        )
        return
    }

    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestQueue by rememberUpdatedState(queue)
    val latestOnCommit by rememberUpdatedState(onCommit)
    val dragX = remember(currentIndex, queue.size, track?.id) { Animatable(0f) }
    var coverWidth by remember { mutableFloatStateOf(0f) }
    val scaleState = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 200f),
        label = "artwork_breathing"
    )
    val shape = MaterialTheme.shapes.extraLarge
    val title = track?.title.cleanMetaOrNull() ?: stringResource(R.string.unknown_title)

    Box(
        modifier = modifier
            .onSizeChanged { coverWidth = it.width.toFloat() }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { amount ->
                    val proposed = (dragX.value + amount).coerceIn(-coverWidth, coverWidth)
                    val target = coverPeekTarget(proposed, coverWidth, currentIndex, latestQueue.size, false)
                    val clamped = if (target != null) proposed else 0f
                    scope.launch { dragX.snapTo(clamped) }
                },
                onDragStopped = { velocity ->
                    scope.launch {
                        val distance = dragX.value
                        val target = coverPeekTarget(distance, coverWidth, currentIndex, latestQueue.size, true, velocity)
                        if (target != null) {
                            dragX.animateTo(if (distance > 0) coverWidth else -coverWidth, tween(170))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnCommit(currentIndex, target)
                            kotlinx.coroutines.delay(240L)
                            dragX.snapTo(0f)
                        } else {
                            dragX.animateTo(0f, spring())
                        }
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val haloMixState = animateFloatAsState(
            targetValue = if (silencePulseActive) 1f else 0f,
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            label = "artwork_silence_mix"
        )
        val haloWaveState = rememberConditionalPulseWave(
            active = silencePulseActive || haloMixState.value > 0.01f,
            durationMs = 1650,
            label = "artwork_silence_halo"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val mix = haloMixState.value
                    val pulseScale = if (mix > 0.01f) {
                        1f + mix * (0.04f + 0.08f * haloWaveState.value)
                    } else 1f
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
                .drawWithCache {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    var cachedGlow: Color? = null
                    var cachedPlaying: Boolean? = null
                    var baseBrush: Brush? = null
                    var haloBrush: Brush? = null
                    onDrawBehind {
                        val glowColor = glowColorState.value
                        if (cachedGlow != glowColor || cachedPlaying != isPlaying) {
                            cachedGlow = glowColor
                            cachedPlaying = isPlaying
                            baseBrush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = if (isPlaying) 0.34f else 0.16f),
                                    glowColor.copy(alpha = if (isPlaying) 0.12f else 0.04f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = size.maxDimension * 0.62f
                            )
                            haloBrush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = 0.45f),
                                    glowColor.copy(alpha = 0.18f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = size.maxDimension * 0.68f
                            )
                        }
                        baseBrush?.let { drawCircle(brush = it) }
                        val haloMix = haloMixState.value
                        if (haloMix > 0.01f) {
                            haloBrush?.let {
                                drawCircle(
                                    brush = it,
                                    alpha = (haloMix * (0.35f + 0.65f * haloWaveState.value)).coerceIn(0f, 1f)
                                )
                            }
                        }
                    }
                }
        )

        val peekIndex by remember(currentIndex, queue.size, coverWidth) {
            derivedStateOf {
                coverPeekTarget(dragX.value, coverWidth, currentIndex, queue.size, false)
            }
        }
        if (peekIndex != null) {
            val neighbour = queue[peekIndex!!]
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                    .graphicsLayer {
                        translationX = dragX.value + if (dragX.value > 0) -coverWidth else coverWidth
                        val s = scaleState.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(shape)
            ) {
                ArtworkImage(
                    uri = neighbour.artworkUri,
                    fallbackKey = neighbour.title,
                    shape = shape,
                    glyphSize = 96.sp,
                    contentDescription = stringResource(R.string.cd_artwork, neighbour.title),
                    modifier = Modifier.fillMaxSize()
                )
                Text(
                    text = neighbour.title,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(16.dp)
                )
            }
        }

        var seekBadge by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(seekBadge) {
            if (seekBadge != null) {
                kotlinx.coroutines.delay(550)
                seekBadge = null
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .graphicsLayer {
                    translationX = dragX.value
                    val s = scaleState.value
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = shape,
                shadowElevation = if (isPlaying) 14.dp else 6.dp,
                color = Color.Transparent,
                modifier = Modifier.fillMaxSize()
            ) {
                ArtworkImage(
                    uri = track?.artworkUri,
                    fallbackKey = title,
                    shape = shape,
                    glyphSize = 96.sp,
                    contentDescription = stringResource(R.string.cd_artwork, title),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(doubleTapSeekEnabled, onArtworkClick, onRewind10, onForward10) {
                            detectTapGestures(
                                onTap = { onArtworkClick() },
                                onDoubleTap = if (doubleTapSeekEnabled) { offset ->
                                    if (offset.x < size.width / 2f) {
                                        onRewind10()
                                        seekBadge = "−10s"
                                    } else {
                                        onForward10()
                                        seekBadge = "+10s"
                                    }
                                } else null
                            )
                        }
                )
            }
            seekBadge?.let { label ->
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FullPlayerSongDetailsDialog(
    track: Track,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val filePath = remember(track) { FileUtils.resolveTrackPath(context, track) }
    val fileSizeMb = remember(filePath) {
        if (filePath != null) {
            val f = File(filePath)
            if (f.exists()) String.format(Locale.US, "%.2f MB", f.length().toDouble() / (1024 * 1024)) else null
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.dialog_song_details_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val cleanTitle = track.title.cleanMetaOrNull() ?: stringResource(R.string.unknown_title)
                val cleanArtist = track.artist.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)
                val cleanAlbum = track.album.cleanMetaOrNull() ?: stringResource(R.string.unknown_album)
                DetailRow(label = stringResource(R.string.detail_title), value = cleanTitle)
                DetailRow(label = stringResource(R.string.detail_artist), value = cleanArtist)
                DetailRow(label = stringResource(R.string.detail_album), value = cleanAlbum)
                DetailRow(label = stringResource(R.string.detail_duration), value = TimeUtils.formatDuration(track.durationMs))
                DetailRow(label = stringResource(R.string.detail_source), value = track.sourceType.name)
                if (fileSizeMb != null) {
                    DetailRow(label = stringResource(R.string.detail_file_size), value = fileSizeMb)
                }
                if (filePath != null) {
                    DetailRow(label = stringResource(R.string.detail_file_path), value = filePath)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(text = stringResource(R.string.btn_close))
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun shareTrack(context: Context, track: Track) {
    try {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            if (track.uri.startsWith("content://")) {
                putExtra(Intent.EXTRA_STREAM, Uri.parse(track.uri))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                putExtra(Intent.EXTRA_TEXT, "${track.title} - ${track.artist}")
            }
        }
        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.action_share_song)))
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.cannot_share_file), Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun FullArtworkDialog(
    track: Track?,
    onDismiss: () -> Unit
) {
    if (track == null) return
    val title = track.title.cleanMetaOrNull() ?: stringResource(R.string.unknown_title)
    val artist = track.artist.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)
    val album = track.album.cleanMetaOrNull()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 480.dp)
                        .aspectRatio(1f)
                        .shadow(32.dp, RoundedCornerShape(28.dp), spotColor = Color.White.copy(alpha = 0.25f))
                        .clip(RoundedCornerShape(28.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    ArtworkImage(
                        uri = track.artworkUri,
                        fallbackKey = title,
                        shape = RoundedCornerShape(28.dp),
                        glyphSize = 120.sp,
                        contentDescription = stringResource(R.string.cd_artwork, title),
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (!album.isNullOrBlank()) "$artist · $album" else artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.White.copy(alpha = 0.16f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = Color.White
                    )
                }
            }
        }
    }
}


@Composable
private fun JamPlayerLookaheadBanner(
    syncState: com.yasinjahantigh.logarhythm.data.sync.SyncRuntimeState,
    isJamCoverLyricsMode: Boolean,
    onDownloadCurrent: () -> Unit,
    onDownloadUpcoming: (com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack) -> Unit,
    onSkipToShared: () -> Unit,
    onTakeControl: () -> Unit
) {
    val role = syncState.jamRole
    val activeJam = syncState.activeJam
    if (role == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.NONE || activeJam == null) return

    var dismissedUpcomingKey by remember { mutableStateOf<String?>(null) }
    var dismissedHostKey by remember { mutableStateOf<String?>(null) }

    val nextMissing = if (role == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.LISTENER) {
        syncState.jamMissingQueueTracks.firstOrNull()
    } else null
    val nextMissingKey = nextMissing?.let { "${it.artist}|${it.title}" }

    val hostCurrentMissing = if (role == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.HOST) {
        syncState.jamMissingOnPeers
    } else emptyList()
    val hostNextMissing = if (role == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.HOST) {
        syncState.jamNextMissingOnPeers
    } else emptyList()
    val hostBannerKey = when {
        hostCurrentMissing.isNotEmpty() -> "cur_${syncState.activeJam?.track?.title}_${hostCurrentMissing.joinToString()}"
        hostNextMissing.isNotEmpty() -> "next_${syncState.jamNextMissingTitle}_${hostNextMissing.joinToString()}"
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (role == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.HOST) {
                        stringResource(R.string.sync_jam_banner_hosting)
                    } else {
                        stringResource(R.string.sync_jam_banner_synced, activeJam.hostDeviceName)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (role == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.LISTENER) {
                    TextButton(
                        onClick = onTakeControl,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.jam_take_control_confirm),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (isJamCoverLyricsMode) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.jam_cover_lyrics_mode),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.FilledTonalButton(
                        onClick = onDownloadCurrent,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(stringResource(R.string.jam_next_missing_download), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (nextMissing != null && nextMissingKey != dismissedUpcomingKey) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.jam_next_missing_prompt, nextMissing.title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.FilledTonalButton(
                        onClick = { onDownloadUpcoming(nextMissing) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(stringResource(R.string.jam_next_missing_download), style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(
                        onClick = { dismissedUpcomingKey = nextMissingKey },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (hostBannerKey != null && hostBannerKey != dismissedHostKey) {
            val msg = if (hostCurrentMissing.isNotEmpty()) {
                stringResource(
                    R.string.jam_host_peer_missing_current,
                    hostCurrentMissing.joinToString(", "),
                    syncState.activeJam?.track?.title.orEmpty()
                )
            } else {
                stringResource(
                    R.string.jam_host_peer_missing_next,
                    hostNextMissing.joinToString(", "),
                    syncState.jamNextMissingTitle.orEmpty()
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.FilledTonalButton(
                        onClick = onSkipToShared,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(stringResource(R.string.jam_host_skip_shared), style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(
                        onClick = { dismissedHostKey = hostBannerKey },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JamFallbackLyricsPanel(
    lyrics: com.yasinjahantigh.logarhythm.domain.model.Lyrics?,
    isLoading: Boolean,
    positionState: State<Long>,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when {
            isLoading -> androidx.compose.material3.CircularProgressIndicator()
            lyrics != null && lyrics.isSynced && lyrics.lines.isNotEmpty() -> {
                val activeIdx by remember(lyrics) {
                    derivedStateOf {
                        val effectivePos = positionState.value + lyrics.offsetMs
                        var found = -1
                        for (i in lyrics.lines.indices) {
                            if (lyrics.lines[i].timestampMs <= effectivePos) found = i else break
                        }
                        found
                    }
                }
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(activeIdx) {
                    if (activeIdx >= 0) {
                        runCatching { listState.animateScrollToItem(activeIdx, scrollOffset = -120) }
                    }
                }
                androidx.compose.foundation.lazy.LazyColumn(
                    state = listState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 48.dp, horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        count = lyrics.lines.size,
                        key = { idx -> "${lyrics.lines[idx].timestampMs}_$idx" },
                        contentType = { "jam_lyric_line" }
                    ) { idx ->
                        val line = lyrics.lines[idx]
                        val isActive = idx == activeIdx
                        Text(
                            text = line.text.ifBlank { "♪" },
                            style = if (isActive) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isActive) 1f else 0.45f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            !lyrics?.plainText.isNullOrBlank() -> {
                Text(
                    text = lyrics?.plainText.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                )
            }
            else -> {
                Text(
                    text = stringResource(R.string.lyrics_empty_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
