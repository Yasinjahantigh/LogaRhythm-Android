package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettings
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsState
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncHelpers
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncState
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopOverlayPalette
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopRadii
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsInstrumentalDetector
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncPrompt
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncPromptPolicy
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/** Right panel of FullPlayer: lyrics tab + shared queue tab. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RowScope.FullPlayerRightPanel(
    container: DesktopAppContainer,
    strings: DesktopStrings,
    rightTab: FullPlayerRightTab,
    onSelectTab: (FullPlayerRightTab) -> Unit,
    isRemoteConnect: Boolean,
    controlledRemotePeer: SyncDeviceSnapshot?,
    peersList: List<SyncDeviceSnapshot>,
    localTrack: Track?,
    localTracks: List<Track>,
    queue: List<Track>,
    currentIndex: Int,
    lyricsState: DesktopLyricsState,
    settings: DesktopSettings,
    syncState: DesktopSyncState,
    isPaired: Boolean,
    translationEnabled: Boolean,
    onToggleTranslation: () -> Unit,
    translationTargetLang: String,
    onSelectTranslationLang: (String) -> Unit,
    translatedLines: List<String>?,
    isTranslating: Boolean,
    onSeek: (Long) -> Unit,
    onSendRemoteCommand: (deviceId: String, command: String, positionMs: Long, track: SyncJamTrack?) -> Unit,
    activeTitle: String?,
    positionProvider: () -> Long,
    ambientColor: Color
) {
    val scope = rememberCoroutineScope()
    var showClearQueueConfirm by remember { mutableStateOf(false) }
    var showLrcEditorDialog by remember { mutableStateOf(false) }
    var lyricsSyncPrompt by remember { mutableStateOf<LyricsSyncPrompt?>(null) }
    val lyricsSyncPromptPolicy = remember { LyricsSyncPromptPolicy() }

    val activeJam = syncState.activeJam
    val remoteLs = controlledRemotePeer?.listeningState
    val remoteQueueList = if (isRemoteConnect && remoteLs != null) remoteLs.queue else emptyList()
    val isJamQueueView = !isRemoteConnect && activeJam != null && activeJam.queue.isNotEmpty()
    val displayQueueCount = when {
        isRemoteConnect -> remoteQueueList.size
        isJamQueueView -> activeJam!!.queue.size
        else -> queue.size
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = DesktopOverlayPalette.glassSurface,
        border = BorderStroke(1.dp, DesktopOverlayPalette.glassBorder),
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
                    onSelect = onSelectTab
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
                    OutlinedButton(onClick = { showClearQueueConfirm = true }) {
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
                    val syncState2 = container.lyricsSyncController.state.collectAsState().value
                    val hasUnsyncedLyrics = !isRemoteConnect &&
                        localTrack?.sourceType == SourceType.LOCAL && localTrack.uri.isNotBlank() &&
                        lyricsTargetId == localTrack.id && lyr != null && !lyr.isEmpty && !lyr.isSynced

                    LaunchedEffect(localTrack?.id) {
                        container.lyricsSyncController.consumeMessage()
                    }

                    LaunchedEffect(
                        localTrack?.id,
                        hasUnsyncedLyrics,
                        lyricsState.isLoading,
                        syncState2.isRunning,
                        settings.lyricsSyncPromptEnabled
                    ) {
                        if (lyricsSyncPrompt?.trackId != localTrack?.id || !hasUnsyncedLyrics) {
                            lyricsSyncPrompt = null
                        }
                        val track = localTrack
                        if (track != null && lyricsSyncPromptPolicy.shouldOffer(
                                trackId = track.id,
                                hasUnsyncedLyrics = hasUnsyncedLyrics,
                                promptsEnabled = settings.lyricsSyncPromptEnabled,
                                isBusy = lyricsState.isLoading || syncState2.isRunning
                            )
                        ) {
                            lyricsSyncPrompt = LyricsSyncPrompt(
                                track.id,
                                track.title,
                                syncState2.isModelAvailable
                            )
                        }
                    }

                    lyricsSyncPrompt?.let { prompt ->
                        DesktopLyricsSyncDialog(
                            strings = strings,
                            prompt = prompt,
                            onConfirm = {
                                val track = localTrack?.takeIf { it.id == prompt.trackId }
                                lyricsSyncPrompt = null
                                if (track != null) {
                                    scope.launch { container.lyricsSyncController.downloadModelAndSync(track) }
                                }
                            },
                            onDismiss = { lyricsSyncPrompt = null },
                            onNeverShowAgain = {
                                lyricsSyncPrompt = null
                                container.settingsStore.update { it.copy(lyricsSyncPromptEnabled = false) }
                            }
                        )
                    }

                    if (!isRemoteConnect && localTrack != null) {
                        DesktopLyricsSyncRow(
                            strings = strings,
                            state = syncState2,
                            hasPlainLyrics = hasUnsyncedLyrics,
                            hasLyrics = lyricsTargetId == localTrack.id && lyr != null && !lyr.isEmpty,
                            enabled = syncState2.isNativeEngineAvailable,
                            onSync = {
                                if (hasUnsyncedLyrics) {
                                    lyricsSyncPrompt = LyricsSyncPrompt(
                                        localTrack.id,
                                        localTrack.title,
                                        syncState2.isModelAvailable
                                    )
                                }
                            },
                            onGenerate = {
                                scope.launch { container.lyricsSyncController.generateLyricsFromAudio(localTrack) }
                            }
                        )
                        if (!syncState2.isRunning && !syncState2.message.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = lyricsSyncMessageText(strings, syncState2.message),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.82f),
                                modifier = Modifier.testTag("desktop_lyrics_sync_message")
                            )
                        }
                        if (lyricsTargetId == localTrack.id && lyr != null && !lyr.isEmpty) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { showLrcEditorDialog = true },
                                modifier = Modifier.testTag("desktop_lyrics_edit_timings_button")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.lyricsEditTimings)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    if (showLrcEditorDialog && !isRemoteConnect && localTrack != null && lyricsTargetId == localTrack.id && lyr != null && !lyr.isEmpty) {
                        DesktopLrcEditorDialog(
                            strings = strings,
                            lyrics = lyr,
                            positionMsFlow = container.playbackController.positionMs,
                            durationMsFlow = container.playbackController.durationMs,
                            isPlayingFlow = container.playbackController.isPlaying,
                            playbackSpeedFlow = container.playbackController.playbackSpeed,
                            onTogglePlayPause = { container.playbackController.togglePlayPause() },
                            onSeekTo = { container.playbackController.seekTo(it) },
                            onSetPlaybackSpeed = { container.playbackController.setPlaybackSpeed(it) },
                            onSaveLines = { edited ->
                                scope.launch {
                                    container.lyricsManager.saveTimestampedLines(localTrack, edited)
                                }
                            },
                            onDismiss = { showLrcEditorDialog = false }
                        )
                    }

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
                                                DesktopTooltip(text = strings.resetOffset) {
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
                            }
                            if (!isRemoteConnect && localTrack != null && lyricsState.candidates.size > 1) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    lyricsState.candidates.take(5).forEach { cand ->
                                        AssistChip(
                                            onClick = {
                                                scope.launch { container.lyricsManager.selectCandidate(localTrack, cand) }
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
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = translationEnabled,
                                onClick = onToggleTranslation,
                                leadingIcon = { Icon(Icons.Filled.Translate, null, modifier = Modifier.size(16.dp)) },
                                label = { Text(if (isTranslating) "…" else strings.translateLyricsLabel) }
                            )
                            if (translationEnabled) {
                                TRANSLATION_LANGUAGES.forEach { (code, label) ->
                                    FilterChip(
                                        selected = translationTargetLang == code,
                                        onClick = { onSelectTranslationLang(code) },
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
                                val reqTrack = localTrack
                                val deskSettings by container.settingsStore.settings.collectAsState()
                                if (reqTrack != null && deskSettings.lyricsCrowdsourceEnabled) {
                                    val reqKey = com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer.titleKey(reqTrack.artist, reqTrack.title)
                                    val alreadyReq = reqKey in deskSettings.lyricsRequestedKeys
                                    var reqSent by remember(reqKey, alreadyReq) { mutableStateOf(alreadyReq) }
                                    var reqLoading by remember(reqKey) { mutableStateOf(false) }
                                    val reqScope = rememberCoroutineScope()
                                    if (reqSent) {
                                        Text(
                                            text = strings.requestLyricsSent,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ambientColor
                                        )
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                if (reqLoading) return@OutlinedButton
                                                reqLoading = true
                                                reqScope.launch {
                                                    val res = container.lyricsManager.requestLyrics(reqTrack)
                                                    reqLoading = false
                                                    if (res.isSuccess) reqSent = true
                                                }
                                            },
                                            enabled = !reqLoading
                                        ) {
                                            Text(strings.requestLyricsBtn)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (lyr.isSynced && lyr.lines.isNotEmpty()) {
                        val trackDurationMs = when {
                            isRemoteConnect && controlledRemotePeer != null -> controlledRemotePeer.listeningState?.durationMs ?: 0L
                            syncState.activeJam != null -> syncState.activeJam.track.durationMs
                            else -> localTrack?.durationMs ?: 0L
                        }
                        SyncedLyricsBody(
                            lyr = lyr,
                            positionProvider = positionProvider,
                            durationMs = trackDurationMs,
                            translationEnabled = translationEnabled,
                            translatedLines = translatedLines,
                            ambientColor = ambientColor,
                            syncToCurrentLabel = strings.syncToCurrentLine,
                            instrumentalLabel = strings.lyricsInstrumental,
                            onSeek = onSeek
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Surface(
                                shape = DesktopRadii.pill,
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
                    val peerKeySets = remember(peersList) {
                        peersList.mapNotNull { peer ->
                            if (peer.tracks.isEmpty()) null
                            else peer.deviceName to DesktopSyncHelpers.buildPeerTrackKeys(peer.tracks)
                        }
                    }
                    if (isRemoteConnect && remoteLs != null) {
                        val curRIdx = remoteLs.queueIndex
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
                            val density = LocalDensity.current
                            val estRowPx = remember(density) { with(density) { 62.dp.toPx() } }
                            var draggingFromIdx by remember { mutableIntStateOf(-1) }
                            var draggingTargetIdx by remember { mutableIntStateOf(-1) }
                            var draggingOffsetY by remember { mutableFloatStateOf(0f) }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(queue, key = { idx, t -> "lq_${idx}_${t.id}" }) { idx, qTrack ->
                                    val isCur = idx == currentIndex
                                    val isDraggingThis = draggingFromIdx == idx
                                    val rowInteraction = remember { MutableInteractionSource() }
                                    val isRowHovered by rowInteraction.collectIsHoveredAsState()
                                    var rowMenuExpanded by remember { mutableStateOf(false) }
                                    var rowMenuOffset by remember { mutableStateOf(DpOffset.Zero) }
                                    var rowSize by remember { mutableStateOf(IntSize.Zero) }
                                    val latestIdx by rememberUpdatedState(idx)
                                    val latestQueueSize by rememberUpdatedState(queue.size)
                                    val missingPeerName = remember(qTrack.id, peerKeySets) {
                                        if (!isPaired || peerKeySets.isEmpty()) null
                                        else {
                                            val key = SyncTrackMatcher.trackKey(qTrack.artist, qTrack.title)
                                            peerKeySets.firstOrNull { (_, keys) -> key !in keys }?.first
                                        }
                                    }
                                    val rowBg by animateColorAsState(
                                        when {
                                            isDraggingThis -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                            isCur -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                            isRowHovered -> Color.White.copy(alpha = 0.08f)
                                            else -> Color.Transparent
                                        }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .zIndex(if (isDraggingThis) 1f else 0f)
                                            .graphicsLayer {
                                                translationY = if (isDraggingThis) draggingOffsetY else 0f
                                            }
                                    ) {
                                        if (draggingFromIdx >= 0 && draggingTargetIdx == idx && draggingTargetIdx < draggingFromIdx) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(2.dp)
                                                    .align(Alignment.TopCenter)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = rowBg,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onSizeChanged { rowSize = it }
                                                .clip(MaterialTheme.shapes.small)
                                                .hoverable(rowInteraction)
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .pointerInput(qTrack.id, idx) {
                                                    awaitPointerEventScope {
                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                                                val pos = event.changes.firstOrNull()?.position
                                                                event.changes.forEach { it.consume() }
                                                                rowMenuOffset = if (pos != null && rowSize.height > 0) {
                                                                    with(density) {
                                                                        DpOffset(pos.x.toDp(), (pos.y - rowSize.height).toDp())
                                                                    }
                                                                } else DpOffset.Zero
                                                                rowMenuExpanded = true
                                                            }
                                                        }
                                                    }
                                                }
                                                .clickable { container.playbackController.play(queue, idx) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DragIndicator,
                                                    contentDescription = null,
                                                    tint = if (isDraggingThis || isRowHovered) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f),
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .pointerHoverIcon(PointerIcon.Hand)
                                                        .pointerInput(Unit) {
                                                            detectVerticalDragGestures(
                                                                onDragStart = {
                                                                    draggingFromIdx = latestIdx
                                                                    draggingTargetIdx = latestIdx
                                                                    draggingOffsetY = 0f
                                                                },
                                                                onDragEnd = {
                                                                    val from = draggingFromIdx
                                                                    val target = draggingTargetIdx
                                                                    draggingFromIdx = -1
                                                                    draggingTargetIdx = -1
                                                                    draggingOffsetY = 0f
                                                                    if (from >= 0 && target >= 0 && from != target) {
                                                                        container.playbackController.moveQueueItem(from, target)
                                                                    }
                                                                },
                                                                onDragCancel = {
                                                                    draggingFromIdx = -1
                                                                    draggingTargetIdx = -1
                                                                    draggingOffsetY = 0f
                                                                },
                                                                onVerticalDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    draggingOffsetY += dragAmount
                                                                    val maxIdx = (latestQueueSize - 1).coerceAtLeast(0)
                                                                    draggingTargetIdx = (draggingFromIdx + (draggingOffsetY / estRowPx).roundToInt())
                                                                        .coerceIn(0, maxIdx)
                                                                }
                                                            )
                                                        }
                                                )
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (isCur) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                                                    modifier = Modifier.width(22.dp)
                                                )
                                                DesktopArtwork(
                                                    container = container,
                                                    uriOrPath = qTrack.artworkUri,
                                                    contentDescription = qTrack.title,
                                                    modifier = Modifier.size(42.dp),
                                                    shape = MaterialTheme.shapes.extraSmall,
                                                    iconSize = 18.dp,
                                                    maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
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
                                                        if (missingPeerName != null) {
                                                            Surface(
                                                                shape = DesktopRadii.pill,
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
                                                DesktopTooltip(text = strings.delete) {
                                                    IconButton(
                                                        onClick = { container.playbackController.removeFromQueue(idx) },
                                                        modifier = Modifier.size(34.dp)
                                                    ) {
                                                        Icon(Icons.Filled.Close, contentDescription = strings.delete, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                                                    }
                                                }
                                            }
                                        }
                                        if (draggingFromIdx >= 0 && draggingTargetIdx == idx && draggingTargetIdx > draggingFromIdx) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(2.dp)
                                                    .align(Alignment.BottomCenter)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        if (rowMenuExpanded) {
                                            DropdownMenu(
                                                expanded = true,
                                                offset = rowMenuOffset,
                                                onDismissRequest = { rowMenuExpanded = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text(strings.play) },
                                                    leadingIcon = { Icon(Icons.Filled.PlayArrow, null) },
                                                    onClick = {
                                                        rowMenuExpanded = false
                                                        container.playbackController.play(queue, idx)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(strings.playNextInQueue) },
                                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null) },
                                                    onClick = {
                                                        rowMenuExpanded = false
                                                        container.playbackController.playNextInQueue(qTrack)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(strings.delete) },
                                                    leadingIcon = { Icon(Icons.Filled.Close, null) },
                                                    onClick = {
                                                        rowMenuExpanded = false
                                                        container.playbackController.removeFromQueue(idx)
                                                    }
                                                )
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

    if (showClearQueueConfirm) {
        DesktopConfirmDialog(
            title = strings.confirmClearQueueTitle,
            message = strings.confirmClearQueueBody,
            confirmLabel = strings.clearQueue,
            cancelLabel = strings.cancel,
            onConfirm = { container.playbackController.clearQueue() },
            onDismiss = { showClearQueueConfirm = false }
        )
    }
}

@Composable
private fun SyncedLyricsBody(
    lyr: com.yasinjahantigh.logarhythm.domain.model.Lyrics,
    positionProvider: () -> Long,
    durationMs: Long,
    translationEnabled: Boolean,
    translatedLines: List<String>?,
    ambientColor: Color,
    syncToCurrentLabel: String,
    instrumentalLabel: String,
    onSeek: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val effectivePos = positionProvider() + lyr.offsetMs
    val activeIdx by remember(effectivePos, lyr.lines) {
        derivedStateOf {
            var found = -1
            for (i in lyr.lines.indices) {
                if (lyr.lines[i].timestampMs <= effectivePos) found = i else break
            }
            found
        }
    }
    val activeGap = LyricsInstrumentalDetector.findActiveGap(
        lines = lyr.lines,
        activeIndex = activeIdx,
        effectivePosMs = effectivePos,
        trackDurationMs = durationMs.coerceAtLeast(0L)
    )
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
            item(key = "full_intro_break") {
                InstrumentalBreakSlot(
                    visible = activeGap?.slotIndex == -1,
                    progress = activeGap?.progress ?: 0f,
                    contentDescription = instrumentalLabel
                )
            }
            itemsIndexed(lyr.lines, key = { i, ln -> "${i}_${ln.timestampMs}" }) { idx, line ->
                val isExplicitInstrumental = LyricsInstrumentalDetector.isInstrumentalMarker(line.text)
                if (isExplicitInstrumental) {
                    InstrumentalBreakSlot(
                        visible = activeGap?.slotIndex == idx,
                        progress = activeGap?.progress ?: 0f,
                        contentDescription = instrumentalLabel
                    )
                } else {
                    val isActive = idx == activeIdx
                    val isDuringBreakAfterThis = activeGap?.slotIndex == idx
                    val dist = if (activeIdx < 0) 2 else abs(idx - activeIdx)
                    val targetAlpha = when {
                        isActive && isDuringBreakAfterThis -> 0.48f
                        isActive -> 1f
                        dist == 1 -> 0.58f
                        dist == 2 -> 0.36f
                        else -> 0.22f
                    }
                    val alpha by animateFloatAsState(targetValue = targetAlpha, animationSpec = tween(320))
                    val scale by animateFloatAsState(
                        targetValue = if (isActive && !isDuringBreakAfterThis) 1.04f else 0.96f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 280f)
                    )
                    val bg by animateColorAsState(
                        targetValue = if (isActive && !isDuringBreakAfterThis) ambientColor.copy(alpha = 0.24f) else Color.Transparent,
                        animationSpec = tween(280)
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.85f),
                        animationSpec = tween(280)
                    )

                    Column(modifier = Modifier.fillMaxWidth()) {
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
                                    onSeek((line.timestampMs - lyr.offsetMs).coerceAtLeast(0L))
                                }
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = line.text,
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
                        InstrumentalBreakSlot(
                            visible = isDuringBreakAfterThis,
                            progress = activeGap?.progress ?: 0f,
                            contentDescription = instrumentalLabel
                        )
                    }
                }
            }
            item(key = "full_outro_break") {
                InstrumentalBreakSlot(
                    visible = activeGap?.slotIndex == -2,
                    progress = activeGap?.progress ?: 0f,
                    contentDescription = instrumentalLabel
                )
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
                Text(syncToCurrentLabel)
            }
        }
    }
}

private val TRANSLATION_LANGUAGES = listOf(
    "fa" to "فارسی",
    "en" to "English",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "tr" to "Türkçe",
    "ar" to "العربية",
    "ru" to "Русский"
)

private fun SyncedTrackRef.toTrackRef(): Track = Track(
    id = title + artist,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    artworkUri = null,
    sourceType = SourceType.LOCAL,
    uri = ""
)
