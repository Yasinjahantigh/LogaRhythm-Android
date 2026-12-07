package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEdit
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopRepeatMode
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopArtworkColorExtractor
import com.yasinjahantigh.logarhythm.domain.library.MoodVibePresets
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsInstrumentalDetector
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

enum class FullPlayerRightTab { LYRICS, QUEUE }

@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()

    val localTrack by container.playbackController.currentTrack.collectAsState()
    val localTracks by container.visibleTracks.collectAsState()
    val queue by container.playbackController.queue.collectAsState()
    val currentIndex by container.playbackController.currentIndex.collectAsState()
    val localIsPlaying by container.playbackController.isPlaying.collectAsState()
    val localPositionMs by container.playbackController.positionMs.collectAsState()
    val localDurationMs by container.playbackController.durationMs.collectAsState()
    val volume by container.playbackController.volume.collectAsState()
    val speed by container.playbackController.playbackSpeed.collectAsState()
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
    val isJamView = !isRemoteConnect && localTrack == null && activeJam != null

    // Live 250ms clock so Remote Connect / Live Jam lyrics & scrub timeline stay smoothly synchronized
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

    val matchedLocalForRemote = remember(remoteLs?.title, remoteLs?.artist, localTracks) {
        if (remoteLs == null) null
        else {
            val mid = SyncTrackMatcher.buildIndex(localTracks)
                .match(remoteLs.artist, remoteLs.title, remoteLs.durationMs)
                .localTrackId
            mid?.let { id -> localTracks.firstOrNull { it.id == id } }
        }
    }

    val jamMissingCoverLookup = isJamView && activeJam != null
    val coverLookupTitle = if (isRemoteConnect) remoteLs?.title else if (jamMissingCoverLookup) activeJam?.track?.title else null
    val coverLookupArtist = if (isRemoteConnect) remoteLs?.artist else if (jamMissingCoverLookup) activeJam?.track?.artist else null
    val coverLookupAlbum = if (isRemoteConnect) remoteLs?.album else if (jamMissingCoverLookup) activeJam?.track?.album else null
    val directRemoteArtwork = if (isRemoteConnect) remoteLs?.artworkUrl else if (jamMissingCoverLookup) activeJam?.track?.artworkUrl else null

    // Keyed lookup state so old track artwork NEVER leaks while a new remote/Jam track is loading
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
        if (isRemoteConnect && remoteLs != null) {
            container.lyricsManager.loadForRemoteMetadata(
                title = remoteLs.title,
                artist = remoteLs.artist,
                album = remoteLs.album,
                durationMs = remoteLs.durationMs,
                forceOnline = false
            )
        } else if (isJamView && activeJam != null) {
            container.lyricsManager.loadForRemoteMetadata(
                title = activeJam.track.title,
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
    val activePositionMs = when {
        isRemoteConnect -> remoteLs!!.estimatedPositionMs(remoteClockMs)
        isJamView -> activeJam!!.expectedPositionMs(remoteClockMs + syncState.jamClockOffsetMs)
        else -> localPositionMs
    }
    val activeDurationMs = when {
        isRemoteConnect -> remoteLs!!.durationMs.coerceAtLeast(1L)
        isJamView -> activeJam!!.track.durationMs.coerceAtLeast(1L)
        else -> (localDurationMs.takeIf { it > 0L } ?: localTrack?.durationMs ?: 0L).coerceAtLeast(1L)
    }
    val effectiveFavoriteTrack = if (isRemoteConnect) matchedLocalForRemote else localTrack

    val backdropState by produceState<Pair<String?, ImageBitmap?>>(initialValue = null to null, key1 = activeArtworkUri) {
        value = activeArtworkUri to container.loadArtworkBitmap(activeArtworkUri)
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
    val isPaired = (!settings.syncRoomId.isNullOrBlank() && !settings.syncRoomSecret.isNullOrBlank())
        || syncState.connectionState == com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState.CONNECTED
    val peersList = remember(syncState.room, settings.syncDeviceId) {
        syncState.room?.devices.orEmpty().filter { it.deviceId != settings.syncDeviceId }
    }

    // Helper: which peer devices do NOT own the upcoming next track?
    val nextQueueMissingPeers = remember(queue, currentIndex, peersList) {
        val nextT = queue.getOrNull(currentIndex + 1) ?: return@remember emptyList()
        if (peersList.isEmpty()) return@remember emptyList()
        peersList.filter { peer ->
            if (peer.tracks.isEmpty()) return@filter false
            val asLocal = peer.tracks.mapIndexed { idx, ref ->
                Track(
                    id = "p_$idx", title = ref.title, artist = ref.artist, album = ref.album,
                    durationMs = ref.durationMs, artworkUri = null, sourceType = SourceType.LOCAL, uri = ""
                )
            }
            SyncTrackMatcher.buildIndex(asLocal).match(nextT.artist, nextT.title, nextT.durationMs).localTrackId == null
        }.map { it.deviceName to nextT.title }
    }

    val seekToUnified: (Long) -> Unit = { ms ->
        if (isRemoteConnect && controlledRemotePeer != null) {
            onSendRemoteCommand(controlledRemotePeer.deviceId, "seek", ms.coerceAtLeast(0L), null)
        } else {
            container.playbackController.seekTo(ms.coerceAtLeast(0L))
        }
    }

    Surface(
        color = baseBg,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Blurred Album Art Ambient Backdrop
            val bgImg = backdropBitmap
            if (bgImg != null) {
                Image(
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
                // Top Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isRemoteConnect) strings.controllingRemote(controlledRemotePeer!!.deviceName) else strings.nowPlaying,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )

                        // Device Connect Quick Switcher Pill (This PC vs Remote Peer)
                        if (remotePeers.isNotEmpty() || isRemoteConnect) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isRemoteConnect) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.1f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isRemoteConnect) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.15f)
                                ),
                                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                    if (isRemoteConnect) onSelectRemotePeer(null)
                                    else remotePeers.firstOrNull()?.let { onSelectRemotePeer(it.deviceId) }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isRemoteConnect) Icons.Filled.Laptop else Icons.Filled.Smartphone,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isRemoteConnect) strings.backToThisPc else remotePeers.firstOrNull()?.let { strings.switchControlToDevice + ": " + it.deviceName }.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (isRemoteConnect && controlledRemotePeer != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                    onHandoffFromPeer(controlledRemotePeer)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.SwapHoriz, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text(strings.continueHere, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }

                        if (!isRemoteConnect) {
                            val extBadge = localTrack?.filePath?.let { File(it).extension.uppercase() }?.takeIf { it.isNotBlank() }
                            if (extBadge != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                                ) {
                                    Text(
                                        text = extBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        if (!isPaired) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.12f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                    scope.launch {
                                        onOpenSync()
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Radio,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = strings.startLiveJam,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        } else if (!isRemoteConnect) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (syncState.jamRole != SyncJamRole.NONE) {
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.24f)
                                } else {
                                    Color.White.copy(alpha = 0.08f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (syncState.jamRole != SyncJamRole.NONE) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                                    else Color.White.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                    scope.launch {
                                        when (syncState.jamRole) {
                                            SyncJamRole.HOST -> container.syncManager.stopLiveJam()
                                            SyncJamRole.LISTENER -> container.syncManager.takeOverJamHost()
                                            SyncJamRole.NONE -> onOpenSync()
                                        }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Radio,
                                        contentDescription = null,
                                        tint = if (syncState.jamRole != SyncJamRole.NONE) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = when (syncState.jamRole) {
                                            SyncJamRole.HOST -> strings.stopLiveJam
                                            SyncJamRole.LISTENER -> strings.takeDjControl
                                            SyncJamRole.NONE -> strings.startLiveJam
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                            if (syncState.jamRole == SyncJamRole.LISTENER || (activeJam != null && syncState.jamRole == SyncJamRole.NONE)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                        scope.launch { container.syncManager.stopLiveJam() }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.Stop, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                                        Text(strings.stopLiveJam, style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    }
                                }
                            }

                            if (syncState.jamRole == SyncJamRole.HOST && syncState.jamMissingOnPeers.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                        scope.launch { container.syncManager.skipJamToSharedTrack() }
                                    }
                                ) {
                                    Text(
                                        text = "${strings.missingOnPeersWarning(syncState.jamMissingOnPeers.joinToString())} • ${strings.skipToSharedTrack}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            } else if (syncState.jamRole == SyncJamRole.HOST && syncState.jamNextMissingOnPeers.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                        scope.launch { container.syncManager.skipJamToSharedTrack() }
                                    }
                                ) {
                                    Text(
                                        text = "${strings.missingOnPeersWarning(syncState.jamNextMissingOnPeers.joinToString())} (${syncState.jamNextMissingTitle.orEmpty()}) • ${strings.skipToSharedTrack}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            } else if (nextQueueMissingPeers.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                                ) {
                                    Text(
                                        text = nextQueueMissingPeers.joinToString { "${it.second}: ${strings.notOnPeerBadge(it.first)}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            } else if (syncState.jamRole == SyncJamRole.LISTENER && syncState.jamMissingQueueTracks.isNotEmpty()) {
                                val nextMissing = syncState.jamMissingQueueTracks.first()
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                        scope.launch { container.syncManager.downloadUpcomingJamTrack(nextMissing) }
                                    }
                                ) {
                                    Text(
                                        text = strings.jamNextMissingPrompt(nextMissing.title),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isRemoteConnect && localTrack != null) {
                            IconButton(
                                onClick = { showTagEditor = true },
                                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.09f))
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = strings.editTagsTitle, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(
                            onClick = { isAmbientMode = !isAmbientMode },
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(
                                if (isAmbientMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.09f)
                            )
                        ) {
                            Icon(
                                imageVector = if (isAmbientMode) Icons.Filled.CloseFullscreen else Icons.Filled.AutoAwesome,
                                contentDescription = if (isAmbientMode) strings.exitAmbientMode else strings.ambientModeLabel,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.1f))
                                .testTag("close_full_player_btn")
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = strings.close, tint = Color.White)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                if (isAmbientMode) {
                    // Karaoke / Ambient Stage: centered floating cover + oversized live synced lyrics + slim bar
                    AmbientKaraokeStage(
                        container = container,
                        artworkUri = activeArtworkUri,
                        title = activeTitle ?: strings.nothingPlaying,
                        artist = activeArtist.orEmpty(),
                        isPlaying = activeIsPlaying,
                        positionMs = activePositionMs,
                        durationMs = activeDurationMs,
                        ambientColor = ambientColor,
                        lyricsState = lyricsState,
                        onSeek = seekToUnified,
                        onTogglePlayPause = {
                            if (isRemoteConnect && controlledRemotePeer != null) {
                                onSendRemoteCommand(controlledRemotePeer.deviceId, if (activeIsPlaying) "pause" else "play", 0L, null)
                            } else {
                                container.playbackController.togglePlayPause()
                            }
                        },
                        onPrevious = {
                            if (isRemoteConnect && controlledRemotePeer != null) {
                                onSendRemoteCommand(controlledRemotePeer.deviceId, "previous", 0L, null)
                            } else container.playbackController.playPrevious()
                        },
                        onNext = {
                            if (isRemoteConnect && controlledRemotePeer != null) {
                                onSendRemoteCommand(controlledRemotePeer.deviceId, "next", 0L, null)
                            } else container.playbackController.playNext(false)
                        }
                    )
                } else {
                    // Standard Split Full-Player Stage
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(42.dp)
                    ) {
                        // Left: Artwork + Waveform + Transport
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
                                        style = MaterialTheme.typography.headlineSmall,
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
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (effectiveFavoriteTrack != null) {
                                    val isFav = effectiveFavoriteTrack.id in favoriteIds
                                    IconButton(
                                        onClick = { container.database.toggleFavorite(effectiveFavoriteTrack.id) },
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

                            Spacer(Modifier.height(16.dp))

                            DesktopWaveformTimeline(
                                trackKey = activeTitle ?: "none",
                                positionMs = activePositionMs,
                                durationMs = activeDurationMs,
                                onSeek = seekToUnified,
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
                                    onClick = { container.playbackController.toggleShuffle() },
                                    enabled = !isRemoteConnect
                                ) {
                                    Icon(
                                        Icons.Filled.Shuffle,
                                        contentDescription = strings.shuffle,
                                        tint = if (!isRemoteConnect && shuffleEnabled) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (isRemoteConnect && controlledRemotePeer != null) {
                                            onSendRemoteCommand(controlledRemotePeer.deviceId, "previous", 0L, null)
                                        } else {
                                            container.playbackController.playPrevious()
                                        }
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Filled.SkipPrevious, contentDescription = strings.previous, tint = Color.White, modifier = Modifier.size(30.dp))
                                }
                                if (settings.showPlayerSeekButtons) {
                                    IconButton(
                                        onClick = { seekToUnified((activePositionMs - 10_000L).coerceAtLeast(0L)) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Filled.Replay10, contentDescription = strings.rewind10, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                                    }
                                }
                                FilledIconButton(
                                    onClick = {
                                        if (isRemoteConnect && controlledRemotePeer != null) {
                                            onSendRemoteCommand(
                                                controlledRemotePeer.deviceId,
                                                if (activeIsPlaying) "pause" else "play",
                                                0L,
                                                null
                                            )
                                        } else {
                                            container.playbackController.togglePlayPause()
                                        }
                                    },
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
                                if (settings.showPlayerSeekButtons) {
                                    IconButton(
                                        onClick = { seekToUnified((activePositionMs + 10_000L).coerceAtMost(activeDurationMs)) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Filled.Forward10, contentDescription = strings.forward10, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (isRemoteConnect && controlledRemotePeer != null) {
                                            onSendRemoteCommand(controlledRemotePeer.deviceId, "next", 0L, null)
                                        } else {
                                            container.playbackController.playNext(false)
                                        }
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Filled.SkipNext, contentDescription = strings.next, tint = Color.White, modifier = Modifier.size(30.dp))
                                }
                                IconButton(
                                    onClick = { container.playbackController.cycleRepeatMode() },
                                    enabled = !isRemoteConnect
                                ) {
                                    Icon(
                                        imageVector = if (repeatMode == DesktopRepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                        contentDescription = strings.repeat,
                                        tint = if (!isRemoteConnect && repeatMode != DesktopRepeatMode.OFF) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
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
                                            FilterChip(
                                                selected = abs(speed - sp) < 0.02f,
                                                onClick = { container.playbackController.setPlaybackSpeed(sp) },
                                                label = { Text("${sp}x") }
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(
                                            onClick = { container.playbackController.setVolume(if (volume > 0.01f) 0f else 0.85f) },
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
                                            onValueChange = { container.playbackController.setVolume(it) },
                                            modifier = Modifier.width(108.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Right: Frosted Glass Lyrics & Shared Queue Panel
                        val remoteQueueList = if (isRemoteConnect) remoteLs!!.queue else emptyList()
                        val isJamQueueView = !isRemoteConnect && activeJam != null && activeJam.queue.isNotEmpty()
                        val displayQueueCount = when {
                            isRemoteConnect -> remoteQueueList.size
                            isJamQueueView -> activeJam!!.queue.size
                            else -> queue.size
                        }
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = Color.White.copy(alpha = 0.055f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                            modifier = Modifier.weight(1.12f).fillMaxHeight()
                        ) {
                            Column(modifier = Modifier.fillMaxSize().padding(22.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    DesktopSegmentedTabs(
                                        items = listOf(
                                            FullPlayerRightTab.LYRICS to strings.lyricsTab,
                                            FullPlayerRightTab.QUEUE to "${strings.queueTab} ($displayQueueCount)"
                                        ),
                                        selected = rightTab,
                                        onSelect = { rightTab = it }
                                    )

                                    if (rightTab == FullPlayerRightTab.LYRICS) {
                                        FilledTonalButton(
                                            onClick = {
                                                scope.launch {
                                                    if (isRemoteConnect && remoteLs != null) {
                                                        container.lyricsManager.loadForRemoteMetadata(
                                                            title = remoteLs.title,
                                                            artist = remoteLs.artist,
                                                            album = remoteLs.album,
                                                            durationMs = remoteLs.durationMs,
                                                            forceOnline = true
                                                        )
                                                    } else {
                                                        container.lyricsManager.loadForTrack(localTrack, forceOnline = true)
                                                    }
                                                }
                                            },
                                            enabled = activeTitle != null && !lyricsState.isLoading
                                        ) {
                                            if (lyricsState.isLoading) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Filled.Search, null, modifier = Modifier.size(18.dp))
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (lyricsState.isLoading) strings.searchingLyrics else strings.searchLyrics)
                                        }
                                    } else if (!isRemoteConnect && !isJamQueueView && queue.isNotEmpty()) {
                                        OutlinedButton(onClick = { container.playbackController.clearQueue() }) {
                                            Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.clearQueue)
                                        }
                                    }
                                }

                                Spacer(Modifier.height(14.dp))

                                when (rightTab) {
                                    FullPlayerRightTab.LYRICS -> {
                                        val lyr = lyricsState.lyrics
                                        val lyricsTargetId = lyricsState.trackId

                                        if (lyricsTargetId != null && ((lyr != null && lyr.isSynced) || lyricsState.candidates.size > 1)) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (lyr != null && lyr.isSynced) {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = Color.White.copy(alpha = 0.06f),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text(
                                                                text = "${strings.lyricsOffset}: ${String.format(Locale.ROOT, "%+.1fs", lyr.offsetMs / 1000f)}",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                color = Color.White.copy(alpha = 0.78f)
                                                            )
                                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                TextButton(onClick = { scope.launch { container.lyricsManager.adjustOffset(lyricsTargetId, -500L) } }) {
                                                                    Text("-0.5s")
                                                                }
                                                                IconButton(
                                                                    onClick = { scope.launch { container.lyricsManager.adjustOffset(lyricsTargetId, -100L) } },
                                                                    modifier = Modifier.size(32.dp)
                                                                ) {
                                                                    Icon(Icons.Filled.Remove, null, modifier = Modifier.size(16.dp))
                                                                }
                                                                IconButton(
                                                                    onClick = { scope.launch { container.lyricsManager.adjustOffset(lyricsTargetId, 100L) } },
                                                                    modifier = Modifier.size(32.dp)
                                                                ) {
                                                                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                                                                }
                                                                TextButton(onClick = { scope.launch { container.lyricsManager.adjustOffset(lyricsTargetId, 500L) } }) {
                                                                    Text("+0.5s")
                                                                }
                                                                if (lyr.offsetMs != 0L) {
                                                                    IconButton(
                                                                        onClick = { scope.launch { container.lyricsManager.resetOffset(lyricsTargetId) } },
                                                                        modifier = Modifier.size(32.dp)
                                                                    ) {
                                                                        Icon(Icons.Filled.RestartAlt, contentDescription = strings.resetOffset, modifier = Modifier.size(17.dp))
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                if (!isRemoteConnect && localTrack != null && lyricsState.candidates.size > 1) {
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        lyricsState.candidates.take(5).forEach { cand ->
                                                            AssistChip(
                                                                onClick = {
                                                                    scope.launch { container.lyricsManager.selectCandidate(localTrack!!, cand) }
                                                                },
                                                                label = {
                                                                    Text("${cand.sourceName}${if (cand.isSynced) " (LRC)" else ""}")
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(10.dp))
                                        }

                                        if (lyr != null && !lyr.isEmpty) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                FilterChip(
                                                    selected = translationEnabled,
                                                    onClick = { translationEnabled = !translationEnabled },
                                                    leadingIcon = { Icon(Icons.Filled.Translate, null, modifier = Modifier.size(16.dp)) },
                                                    label = { Text(if (isTranslating) "…" else strings.translateLyricsLabel) }
                                                )
                                                if (translationEnabled) {
                                                    listOf(
                                                        "fa" to "فارسی",
                                                        "en" to "English",
                                                        "es" to "Español",
                                                        "fr" to "Français",
                                                        "de" to "Deutsch",
                                                        "tr" to "Türkçe",
                                                        "ar" to "العربية",
                                                        "ru" to "Русский"
                                                    ).forEach { (code, label) ->
                                                        FilterChip(
                                                            selected = translationTargetLang == code,
                                                            onClick = { translationTargetLang = code },
                                                            label = { Text(label) }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (lyr == null || lyr.isEmpty) {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Lyrics,
                                                        null,
                                                        modifier = Modifier.size(56.dp),
                                                        tint = ambientColor.copy(alpha = 0.72f)
                                                    )
                                                    Text(
                                                        text = if (lyricsState.error != null) strings.lyricsNotFound else strings.searchLyrics,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = Color.White.copy(alpha = 0.75f)
                                                    )
                                                }
                                            }
                                        } else if (lyr.isSynced && lyr.lines.isNotEmpty()) {
                                            val effectivePos = activePositionMs + lyr.offsetMs
                                            val activeIdx by remember(effectivePos, lyr.lines) {
                                                derivedStateOf {
                                                    var found = -1
                                                    for (i in lyr.lines.indices) {
                                                        if (lyr.lines[i].timestampMs <= effectivePos) found = i else break
                                                    }
                                                    found
                                                }
                                            }
                                            val listState = rememberLazyListState()
                                            var manualScrollUntilMs by remember { mutableLongStateOf(0L) }
                                            LaunchedEffect(listState.isScrollInProgress) {
                                                if (listState.isScrollInProgress) {
                                                    manualScrollUntilMs = System.currentTimeMillis() + 2_500L
                                                }
                                            }
                                            LaunchedEffect(activeIdx) {
                                                if (activeIdx >= 0 && System.currentTimeMillis() >= manualScrollUntilMs) {
                                                    val vpH = listState.layoutInfo.viewportSize.height
                                                    val centerOffset = if (vpH > 0) -(vpH / 3) else -120
                                                    runCatching {
                                                        listState.animateScrollToItem(activeIdx, scrollOffset = centerOffset)
                                                    }
                                                }
                                            }
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                LazyColumn(
                                                    state = listState,
                                                    contentPadding = PaddingValues(top = 64.dp, bottom = 160.dp, start = 12.dp, end = 12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .verticalFadeMask()
                                                ) {
                                                    itemsIndexed(lyr.lines, key = { i, ln -> "${i}_${ln.timestampMs}" }) { idx, line ->
                                                        val isActive = idx == activeIdx
                                                        val dist = if (activeIdx < 0) 2 else abs(idx - activeIdx)
                                                        val targetAlpha = when {
                                                            isActive -> 1f
                                                            dist == 1 -> 0.58f
                                                            dist == 2 -> 0.36f
                                                            else -> 0.22f
                                                        }
                                                        val alpha by animateFloatAsState(
                                                            targetValue = targetAlpha,
                                                            animationSpec = tween(320)
                                                        )
                                                        val scale by animateFloatAsState(
                                                            targetValue = if (isActive) 1.04f else 0.96f,
                                                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 280f)
                                                        )
                                                        val bg by animateColorAsState(
                                                            targetValue = if (isActive) ambientColor.copy(alpha = 0.24f) else Color.Transparent,
                                                            animationSpec = tween(280)
                                                        )
                                                        val textColor by animateColorAsState(
                                                            targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.85f),
                                                            animationSpec = tween(280)
                                                        )

                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .graphicsLayer {
                                                                    scaleX = scale
                                                                    scaleY = scale
                                                                    this.alpha = alpha
                                                                }
                                                                .clip(MaterialTheme.shapes.medium)
                                                                .background(bg)
                                                                .clickable {
                                                                    manualScrollUntilMs = 0L
                                                                    seekToUnified((line.timestampMs - lyr.offsetMs).coerceAtLeast(0L))
                                                                }
                                                                .padding(horizontal = 18.dp, vertical = 12.dp),
                                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Text(
                                                                text = line.text.ifBlank { "♪" },
                                                                fontSize = if (isActive) 22.sp else 18.sp,
                                                                lineHeight = if (isActive) 33.sp else 27.sp,
                                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                                                color = textColor,
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                            val tr = if (translationEnabled) translatedLines?.getOrNull(idx) else null
                                                            if (!tr.isNullOrBlank()) {
                                                                Text(
                                                                    text = tr,
                                                                    fontSize = if (isActive) 16.sp else 14.sp,
                                                                    lineHeight = 22.sp,
                                                                    color = ambientColor.copy(alpha = if (isActive) 0.95f else 0.72f),
                                                                    modifier = Modifier.fillMaxWidth()
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                if (activeIdx >= 0) {
                                                    FilledTonalButton(
                                                        onClick = {
                                                            manualScrollUntilMs = 0L
                                                            scope.launch {
                                                                val vpH = listState.layoutInfo.viewportSize.height
                                                                listState.animateScrollToItem(activeIdx, scrollOffset = if (vpH > 0) -(vpH / 3) else -120)
                                                            }
                                                        },
                                                        modifier = Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .padding(8.dp)
                                                    ) {
                                                        Icon(Icons.Filled.GraphicEq, null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(strings.syncToCurrentLine)
                                                    }
                                                }
                                            }
                                        } else {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = Color.White.copy(alpha = 0.08f),
                                                    modifier = Modifier.padding(bottom = 8.dp)
                                                ) {
                                                    Text(
                                                        text = strings.unsyncedLyricsBadge,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White.copy(alpha = 0.72f),
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .verticalFadeMask()
                                                        .verticalScroll(rememberScrollState())
                                                        .padding(horizontal = 16.dp, vertical = 28.dp)
                                                ) {
                                                    Text(
                                                        text = lyr.plainText.orEmpty(),
                                                        fontSize = 20.sp,
                                                        lineHeight = 36.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        textAlign = TextAlign.Center,
                                                        color = Color.White.copy(alpha = 0.90f),
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                    Spacer(Modifier.height(64.dp))
                                                }
                                            }
                                        }
                                    }

                                    FullPlayerRightTab.QUEUE -> {
                                        val localIdx = remember(localTracks) { SyncTrackMatcher.buildIndex(localTracks) }
                                        if (isRemoteConnect) {
                                            val curRIdx = remoteLs!!.queueIndex
                                            val qOffset = remoteLs.queueOffset
                                            if (remoteQueueList.isEmpty()) {
                                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text(strings.nothingPlaying, color = Color.White.copy(alpha = 0.7f))
                                                }
                                            } else {
                                                LazyColumn(
                                                    modifier = Modifier.fillMaxSize(),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    itemsIndexed(
                                                        remoteQueueList,
                                                        key = { idx, qt -> "rq_${qOffset + idx}_${qt.title}_${qt.artist}" }
                                                    ) { idx, qTrack ->
                                                        val isCur = idx == curRIdx
                                                        val localMatch = localIdx.match(qTrack.artist, qTrack.title, qTrack.durationMs)
                                                        Surface(
                                                            shape = MaterialTheme.shapes.small,
                                                            color = if (isCur) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f) else Color.Transparent,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(MaterialTheme.shapes.small)
                                                                .clickable {
                                                                    controlledRemotePeer?.let {
                                                                        onSendRemoteCommand(it.deviceId, "play_queue_index", (qOffset + idx).toLong(), null)
                                                                    }
                                                                }
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                            ) {
                                                                Text(
                                                                    text = "${qOffset + idx + 1}",
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    color = if (isCur) MaterialTheme.colorScheme.tertiary else Color.White.copy(alpha = 0.6f),
                                                                    modifier = Modifier.width(24.dp)
                                                                )
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(
                                                                        qTrack.title,
                                                                        style = MaterialTheme.typography.titleSmall,
                                                                        fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                                                        color = if (isCur) MaterialTheme.colorScheme.tertiary else Color.White,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                    Text(
                                                                        qTrack.artist,
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = Color.White.copy(alpha = 0.68f),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                if (!localMatch.isOwned) {
                                                                    IconButton(
                                                                        onClick = { scope.launch { container.syncManager.downloadMissingTrack(qTrack.toTrackRef()) } },
                                                                        modifier = Modifier.size(32.dp)
                                                                    ) {
                                                                        Icon(Icons.Filled.Download, contentDescription = strings.download, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                                                                    }
                                                                }
                                                                Text(formatDurationMs(qTrack.durationMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else if (isJamQueueView) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (syncState.jamRole != SyncJamRole.NONE) {
                                                    FilterChip(
                                                        selected = syncState.autoDownloadJamQueue,
                                                        onClick = { container.syncManager.setAutoDownloadJamQueue(!syncState.autoDownloadJamQueue) },
                                                        label = { Text(strings.autoDownloadJamNext, style = MaterialTheme.typography.labelSmall) }
                                                    )
                                                }
                                                LazyColumn(
                                                    modifier = Modifier.fillMaxSize(),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    itemsIndexed(
                                                        activeJam!!.queue,
                                                        key = { i, qt -> "jq_${i}_${qt.title}_${qt.artist}" }
                                                    ) { idx, qTrack ->
                                                        val isCur = idx == activeJam.queueIndex
                                                        val localMatch = localIdx.match(qTrack.artist, qTrack.title, qTrack.durationMs)
                                                        Surface(
                                                            shape = MaterialTheme.shapes.small,
                                                            color = if (isCur) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f) else Color.Transparent,
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                            ) {
                                                                Text(
                                                                    text = "${activeJam.queueOffset + idx + 1}",
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    color = if (isCur) MaterialTheme.colorScheme.tertiary else Color.White.copy(alpha = 0.6f),
                                                                    modifier = Modifier.width(24.dp)
                                                                )
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(
                                                                        qTrack.title,
                                                                        style = MaterialTheme.typography.titleSmall,
                                                                        fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                                                        color = if (isCur) MaterialTheme.colorScheme.tertiary else Color.White,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                    Text(
                                                                        text = "${qTrack.artist} • ${if (localMatch.isOwned) strings.thisDevice else strings.notOnPeerBadge(settings.syncDeviceName.ifBlank { "PC" })}",
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = if (localMatch.isOwned) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.65f),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                if (!localMatch.isOwned) {
                                                                    IconButton(
                                                                        onClick = { scope.launch { container.syncManager.downloadMissingTrack(qTrack.toTrackRef()) } },
                                                                        modifier = Modifier.size(32.dp)
                                                                    ) {
                                                                        Icon(Icons.Filled.Download, contentDescription = strings.download, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                                                    }
                                                                }
                                                                Text(formatDurationMs(qTrack.durationMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else if (queue.isEmpty()) {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Text(strings.nothingPlaying, color = Color.White.copy(alpha = 0.7f))
                                            }
                                        } else {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (syncState.jamRole != SyncJamRole.NONE) {
                                                    FilterChip(
                                                        selected = syncState.autoDownloadJamQueue,
                                                        onClick = { container.syncManager.setAutoDownloadJamQueue(!syncState.autoDownloadJamQueue) },
                                                        label = { Text(strings.autoDownloadJamNext, style = MaterialTheme.typography.labelSmall) }
                                                    )
                                                }
                                                LazyColumn(
                                                    modifier = Modifier.fillMaxSize(),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    itemsIndexed(queue, key = { idx, t -> "lq_${idx}_${t.id}" }) { idx, qTrack ->
                                                        val isCur = idx == currentIndex
                                                        val missingPeerName = remember(qTrack.id, peersList) {
                                                            peersList.firstOrNull { peer ->
                                                                if (peer.tracks.isEmpty()) return@firstOrNull false
                                                                val asLocal = peer.tracks.mapIndexed { i, ref ->
                                                                    Track("p_$i", ref.title, ref.artist, ref.album, ref.durationMs, null, SourceType.LOCAL, "")
                                                                }
                                                                SyncTrackMatcher.buildIndex(asLocal).match(qTrack.artist, qTrack.title, qTrack.durationMs).localTrackId == null
                                                            }?.deviceName
                                                        }
                                                        Surface(
                                                            shape = MaterialTheme.shapes.small,
                                                            color = if (isCur) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(MaterialTheme.shapes.small)
                                                                .clickable { container.playbackController.play(queue, idx) }
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                            ) {
                                                                Text(
                                                                    text = "${idx + 1}",
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    color = if (isCur) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                                                                    modifier = Modifier.width(24.dp)
                                                                )
                                                                DesktopArtwork(
                                                                    container = container,
                                                                    uriOrPath = qTrack.artworkUri,
                                                                    contentDescription = qTrack.title,
                                                                    modifier = Modifier.size(42.dp),
                                                                    shape = MaterialTheme.shapes.extraSmall,
                                                                    iconSize = 18.dp
                                                                )
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(
                                                                        qTrack.title,
                                                                        style = MaterialTheme.typography.titleSmall,
                                                                        fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                                                        color = if (isCur) MaterialTheme.colorScheme.primary else Color.White,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                    Row(
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                                    ) {
                                                                        Text(
                                                                            qTrack.artist,
                                                                            style = MaterialTheme.typography.bodySmall,
                                                                            color = Color.White.copy(alpha = 0.68f),
                                                                            maxLines = 1,
                                                                            overflow = TextOverflow.Ellipsis
                                                                        )
                                                                        if (missingPeerName != null && isPaired) {
                                                                            Surface(
                                                                                shape = RoundedCornerShape(999.dp),
                                                                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
                                                                            ) {
                                                                                Row(
                                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                                                ) {
                                                                                    Icon(Icons.Filled.WarningAmber, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                                                                    Text(
                                                                                        strings.notOnPeerBadge(missingPeerName),
                                                                                        style = MaterialTheme.typography.labelSmall,
                                                                                        color = Color.White
                                                                                    )
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                                Text(formatDurationMs(qTrack.durationMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                                                IconButton(
                                                                    onClick = { container.playbackController.removeFromQueue(idx) },
                                                                    modifier = Modifier.size(34.dp)
                                                                ) {
                                                                    Icon(Icons.Filled.Close, contentDescription = strings.delete, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTagEditor && localTrack != null) {
        val currentLyricsText = lyricsState.lyrics?.plainText ?: ""
        TrackTagEditorDialog(
            track = localTrack!!,
            initialLyrics = currentLyricsText,
            onSave = { title, artist, album, mood, vibe, lyrText ->
                scope.launch {
                    val ok = container.editTrackTags(
                        localTrack!!,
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
                    showTagEditor = false
                }
            },
            onDismiss = { showTagEditor = false }
        )
    }
}

@Composable
private fun AmbientKaraokeStage(
    container: DesktopAppContainer,
    artworkUri: String?,
    title: String,
    artist: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    ambientColor: Color,
    lyricsState: com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsState,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    val lyr = lyricsState.lyrics
    Column(
        modifier = Modifier.fillMaxSize().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 1100.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp)
        ) {
            Column(
                modifier = Modifier.weight(0.7f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DesktopArtwork(
                    container = container,
                    uriOrPath = artworkUri,
                    contentDescription = title,
                    modifier = Modifier.size(290.dp).shadow(28.dp, MaterialTheme.shapes.large, ambientColor = ambientColor),
                    shape = MaterialTheme.shapes.large,
                    iconSize = 72.dp
                )
                Spacer(Modifier.height(18.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center, maxLines = 2)
                if (artist.isNotBlank()) {
                    Text(artist, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center, maxLines = 1)
                }
            }

            Box(modifier = Modifier.weight(1.25f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                if (lyr != null && lyr.isSynced && lyr.lines.isNotEmpty()) {
                    val effectivePos = positionMs + lyr.offsetMs
                    val activeIdx by remember(effectivePos, lyr.lines) {
                        derivedStateOf {
                            var found = -1
                            for (i in lyr.lines.indices) {
                                if (lyr.lines[i].timestampMs <= effectivePos) found = i else break
                            }
                            found
                        }
                    }
                    val listState = rememberLazyListState()
                    LaunchedEffect(activeIdx) {
                        if (activeIdx >= 0) {
                            val vpH = listState.layoutInfo.viewportSize.height
                            runCatching { listState.animateScrollToItem(activeIdx, scrollOffset = if (vpH > 0) -(vpH / 3) else -140) }
                        }
                    }
                    val activeGap = LyricsInstrumentalDetector.findActiveGap(
                        lines = lyr.lines,
                        activeIndex = activeIdx,
                        effectivePosMs = effectivePos,
                        trackDurationMs = durationMs.coerceAtLeast(1L)
                    )
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 120.dp, horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxSize().verticalFadeMask()
                    ) {
                        item(key = "amb_intro_break") {
                            InstrumentalBreakSlot(
                                visible = activeGap?.slotIndex == -1,
                                progress = activeGap?.progress ?: 0f,
                                contentDescription = strings.lyricsInstrumental
                            )
                        }
                        itemsIndexed(lyr.lines, key = { i, ln -> "amb_${i}_${ln.timestampMs}" }) { idx, line ->
                            val isActive = idx == activeIdx
                            val dist = if (activeIdx < 0) 2 else abs(idx - activeIdx)
                            val alpha by animateFloatAsState(
                                targetValue = when {
                                    isActive -> 1f
                                    dist == 1 -> 0.52f
                                    else -> 0.24f
                                },
                                animationSpec = tween(320)
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (isActive) 1.08f else 0.94f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f)
                            )
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = line.text.ifBlank { "♪" },
                                    fontSize = if (isActive) 34.sp else 23.sp,
                                    lineHeight = if (isActive) 46.sp else 34.sp,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                            this.alpha = alpha
                                        }
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { onSeek((line.timestampMs - lyr.offsetMs).coerceAtLeast(0L)) }
                                        .padding(vertical = 6.dp)
                                )
                                InstrumentalBreakSlot(
                                    visible = activeGap?.slotIndex == idx,
                                    progress = activeGap?.progress ?: 0f,
                                    contentDescription = strings.lyricsInstrumental
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = lyr?.plainText?.takeIf { it.isNotBlank() } ?: strings.lyricsNotFound,
                        fontSize = 24.sp,
                        lineHeight = 40.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.verticalFadeMask().verticalScroll(rememberScrollState()).padding(24.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Filled.SkipPrevious, null, tint = Color.White)
            }
            FilledIconButton(onClick = onTogglePlayPause) {
                Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Filled.SkipNext, null, tint = Color.White)
            }
            DesktopSlimSlider(
                value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { onSeek((it * durationMs).toLong()) },
                modifier = Modifier.weight(1f)
            )
            Text(
                "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackTagEditorDialog(
    track: Track,
    initialLyrics: String,
    onSave: (title: String, artist: String, album: String, mood: String, vibe: String, lyrics: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var mood by remember(track.id) { mutableStateOf(track.mood) }
    var vibe by remember(track.id) { mutableStateOf(track.vibe) }
    var lyricsText by remember(track.id) { mutableStateOf(initialLyrics) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.editTagsTitle) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.widthIn(min = 460.dp).verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.tagTitleLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text(strings.tagArtistLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text(strings.tagAlbumLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mood, onValueChange = { mood = it }, label = { Text(strings.tagMoodLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoodVibePresets.MOODS.take(8).forEach { chip ->
                        FilterChip(selected = mood.equals(chip, ignoreCase = true), onClick = { mood = if (mood == chip) "" else chip }, label = { Text(chip) })
                    }
                }
                OutlinedTextField(value = vibe, onValueChange = { vibe = it }, label = { Text(strings.tagVibeLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoodVibePresets.VIBES.take(8).forEach { chip ->
                        FilterChip(selected = vibe.equals(chip, ignoreCase = true), onClick = { vibe = if (vibe == chip) "" else chip }, label = { Text(chip) })
                    }
                }
                OutlinedTextField(
                    value = lyricsText,
                    onValueChange = { lyricsText = it },
                    label = { Text(strings.tagLyricsLabel) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), artist.trim(), album.trim(), mood.trim(), vibe.trim(), lyricsText.trim().takeIf { it.isNotBlank() }) },
                enabled = title.isNotBlank()
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
