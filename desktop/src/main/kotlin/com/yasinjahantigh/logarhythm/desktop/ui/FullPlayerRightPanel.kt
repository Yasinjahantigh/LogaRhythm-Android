package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsState
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Right panel of FullPlayer: lyrics tab + queue tab. Extracted from DesktopComponents.kt. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RowScope.FullPlayerRightPanel(
    container: DesktopAppContainer,
    strings: DesktopStrings,
    scope: () -> kotlinx.coroutines.CoroutineScope,
    rightTab: FullPlayerRightTab,
    setRightTab: (FullPlayerRightTab) -> Unit,
    isRemoteConnect: Boolean,
    controlledRemotePeer: SyncDeviceSnapshot?,
    remotePeers: List<SyncDeviceSnapshot>,
    localTrack: Track?,
    localTracks: List<Track>,
    queue: List<Track>,
    currentIndex: Int,
    localIsPlaying: Boolean,
    localPositionMs: Long,
    localDurationMs: Long,
    lyricsState: DesktopLyricsState,
    settings: com.yasinjahantigh.logarhythm.desktop.data.DesktopSettings,
    syncState: com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncState,
    jamRole: SyncJamRole,
    activeJam: SyncJamSession?,
    isJamView: Boolean,
    isCoverLoading: Boolean,
    favoriteIds: Set<String>,
    translationEnabled: Boolean,
    setTranslationEnabled: (Boolean) -> Unit,
    translationTargetLang: String,
    setTranslationTargetLang: (String) -> Unit,
    translatedLines: List<String>?,
    setTranslatedLines: (List<String>?) -> Unit,
    isTranslating: Boolean,
    setIsTranslating: (Boolean) -> Unit,
    onSeek: (Long) -> Unit,
    onSendRemoteCommand: (deviceId: String, command: String, positionMs: Long, track: SyncJamTrack?) -> Unit,
    activeTitle: String?,
    activeArtist: String?,
    activeAlbum: String?,
    activeArtworkUri: String?,
    activePositionMs: Long,
    activeDurationMs: Long,
    ambientColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val localScope = scope()

    val remoteQueueList = if (isRemoteConnect) controlledRemotePeer?.listeningState?.queue.orEmpty() else emptyList()
    val isJamQueueView = !isRemoteConnect && activeJam != null && activeJam.queue.isNotEmpty()
    val displayQueueCount = when {
        isRemoteConnect -> remoteQueueList.size
        isJamQueueView -> activeJam!!.queue.size
        else -> queue.size
    }

    Surface(
        shape = androidx.compose.material3.MaterialTheme.shapes.large,
        color = Color.White.copy(alpha = 0.055f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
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
                    onSelect = { setRightTab(it) }
                )

                if (rightTab == FullPlayerRightTab.LYRICS) {
                    FilledTonalButton(
                        onClick = {
                            localScope.launch {
                                val ls = controlledRemotePeer?.listeningState
                                if (isRemoteConnect && ls != null) {
                                    container.lyricsManager.loadForRemoteMetadata(
                                        title = ls.title,
                                        artist = ls.artist,
                                        album = ls.album,
                                        durationMs = ls.durationMs,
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
                                            text = "${strings.lyricsOffset}: ${String.format(java.util.Locale.ROOT, "%+.1fs", lyr.offsetMs / 1000f)}",
                                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            androidx.compose.material3.TextButton(onClick = { localScope.launch { container.lyricsManager.adjustOffset(lyricsTargetId, -500L) } }) {
                                                Text("-0.5s")
                                            }
                                            IconButton(
                                                onClick = { localScope.launch { container.lyricsManager.adjustOffset(lyricsTargetId, -100L) } },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Filled.Remove, null, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { localScope.launch { container.lyricsManager.adjustOffset(lyricsTargetId, 100L) } },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                                            }
                                            androidx.compose.material3.TextButton(onClick = { localScope.launch { container.lyricsManager.adjustOffset(lyricsTargetId, 500L) } }) {
                                                Text("+0.5s")
                                            }
                                            if (lyr.offsetMs != 0L) {
                                                IconButton(
                                                    onClick = { localScope.launch { container.lyricsManager.resetOffset(lyricsTargetId) } },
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
                                androidx.compose.foundation.layout.FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    lyricsState.candidates.take(5).forEach { cand ->
                                        AssistChip(
                                            onClick = {
                                                localScope.launch { container.lyricsManager.selectCandidate(localTrack!!, cand) }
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
                                onClick = { setTranslationEnabled(!translationEnabled) },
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
                                        onClick = { setTranslationTargetLang(code) },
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
                                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            }
                        }
                    } else if (lyr.isSynced && lyr.lines.isNotEmpty()) {
                        val effectivePos = activePositionMs + lyr.offsetMs
                        val activeIdx by remember(effectivePos, lyr.lines) {
                            androidx.compose.runtime.derivedStateOf {
                                var found = -1
                                for (i in lyr.lines.indices) {
                                    if (lyr.lines[i].timestampMs <= effectivePos) found = i else break
                                }
                                found
                            }
                        }
                        val listState = rememberLazyListState()
                        var manualScrollUntilMs by remember { mutableLongStateOf(0L) }
                        androidx.compose.runtime.LaunchedEffect(listState.isScrollInProgress) {
                            if (listState.isScrollInProgress) {
                                manualScrollUntilMs = System.currentTimeMillis() + 2_500L
                            }
                        }
                        androidx.compose.runtime.LaunchedEffect(activeIdx) {
                            if (activeIdx >= 0 && System.currentTimeMillis() >= manualScrollUntilMs) {
                                val vpH = listState.layoutInfo.viewportSize.height
                                val centerOffset = if (vpH > 0) -(vpH / 3) else -120
                                runCatching {
                                    listState.animateScrollToItem(activeIdx, scrollOffset = centerOffset)
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            androidx.compose.foundation.lazy.LazyColumn(
                                state = listState,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 64.dp, bottom = 160.dp, start = 12.dp, end = 12.dp),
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
                                        animationSpec = androidx.compose.animation.core.tween(320)
                                    )
                                    val scale by animateFloatAsState(
                                        targetValue = if (isActive) 1.04f else 0.96f,
                                        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 280f)
                                    )
                                    val bg by animateColorAsState(
                                        targetValue = if (isActive) ambientColor.copy(alpha = 0.24f) else Color.Transparent,
                                        animationSpec = androidx.compose.animation.core.tween(280)
                                    )
                                    val textColor by animateColorAsState(
                                        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.85f),
                                        animationSpec = androidx.compose.animation.core.tween(280)
                                    )

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                scaleX = scale
                                                scaleY = scale
                                                this.alpha = alpha
                                            }
                                            .clip(androidx.compose.material3.MaterialTheme.shapes.medium)
                                            .background(bg)
                                            .clickable {
                                                manualScrollUntilMs = 0L
                                                onSeek((line.timestampMs - lyr.offsetMs).coerceAtLeast(0L))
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
                                        localScope.launch {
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
                                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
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
                        val curRIdx = controlledRemotePeer?.listeningState?.queueIndex ?: 0
                        if (remoteQueueList.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(strings.nothingPlaying, color = Color.White.copy(alpha = 0.7f))
                            }
                        } else {
                            androidx.compose.foundation.lazy.LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(
                                    remoteQueueList,
                                    key = { idx, qt -> "rq_${qt.title}_${qt.artist}" }
                                ) { idx, qTrack ->
                                    val isCur = idx == curRIdx
                                    val localMatch = localIdx.match(qTrack.artist, qTrack.title, qTrack.durationMs)
                                    Surface(
                                        shape = androidx.compose.material3.MaterialTheme.shapes.small,
                                        color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f) else Color.Transparent,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(androidx.compose.material3.MaterialTheme.shapes.small)
                                            .clickable {
                                                controlledRemotePeer?.let {
                                                    onSendRemoteCommand(it.deviceId, "play_queue_index", idx.toLong(), null)
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                                                color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.tertiary else Color.White.copy(alpha = 0.6f),
                                                modifier = Modifier.width(24.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    qTrack.title,
                                                    style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.tertiary else Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    qTrack.artist,
                                                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.68f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (!localMatch.isOwned) {
                                                IconButton(
                                                    onClick = { localScope.launch { container.syncManager.downloadMissingTrack(qTrack.toTrackRef()) } },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Filled.Download, contentDescription = strings.download, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            Text(formatDurationMs(qTrack.durationMs), style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                                        }
                                    }
                                }
                            }
                        }
                    } else if (isJamQueueView) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (jamRole != SyncJamRole.NONE) {
                                androidx.compose.material3.FilterChip(
                                    selected = syncState.autoDownloadJamQueue,
                                    onClick = { localScope.launch { container.syncManager.setAutoDownloadJamQueue(!syncState.autoDownloadJamQueue) } },
                                    label = { Text(strings.autoDownloadJamNext, style = androidx.compose.material3.MaterialTheme.typography.labelSmall) }
                                )
                            }
                            androidx.compose.foundation.lazy.LazyColumn(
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
                                        shape = androidx.compose.material3.MaterialTheme.shapes.small,
                                        color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f) else Color.Transparent,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = "${activeJam.queueOffset + idx + 1}",
                                                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                                                color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.tertiary else Color.White.copy(alpha = 0.6f),
                                                modifier = Modifier.width(24.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    qTrack.title,
                                                    style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.tertiary else Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${qTrack.artist} • ${if (localMatch.isOwned) strings.thisDevice else strings.notOnPeerBadge(settings.syncDeviceName.ifBlank { "PC" })}",
                                                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                                    color = if (localMatch.isOwned) androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.65f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (!localMatch.isOwned) {
                                                IconButton(
                                                    onClick = { localScope.launch { container.syncManager.downloadMissingTrack(qTrack.toTrackRef()) } },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Filled.Download, contentDescription = strings.download, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            Text(formatDurationMs(qTrack.durationMs), style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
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
                            if (jamRole != SyncJamRole.NONE) {
                                androidx.compose.material3.FilterChip(
                                    selected = syncState.autoDownloadJamQueue,
                                    onClick = { localScope.launch { container.syncManager.setAutoDownloadJamQueue(!syncState.autoDownloadJamQueue) } },
                                    label = { Text(strings.autoDownloadJamNext, style = androidx.compose.material3.MaterialTheme.typography.labelSmall) }
                                )
                            }
                            androidx.compose.foundation.lazy.LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(queue, key = { idx, t -> "lq_${idx}_${t.id}" }) { idx, qTrack ->
                                    val isCur = idx == currentIndex
                                    val missingPeerName = remember(qTrack.id, remotePeers) {
                                        remotePeers.firstOrNull { peer ->
                                            if (peer.listeningState == null) return@firstOrNull false
                                            val asLocal = peer.listeningState?.queue?.mapIndexed { i, ref ->
                                                Track(
                                                    id = "p_$i", title = ref.title, artist = ref.artist, album = ref.album,
                                                    durationMs = ref.durationMs, artworkUri = null, sourceType = SourceType.LOCAL, uri = ""
                                                )
                                            } ?: emptyList()
                                            SyncTrackMatcher.buildIndex(asLocal).match(qTrack.artist, qTrack.title, qTrack.durationMs).localTrackId == null
                                        }?.deviceName
                                    }
                                    Surface(
                                        shape = androidx.compose.material3.MaterialTheme.shapes.small,
                                        color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(androidx.compose.material3.MaterialTheme.shapes.small)
                                            .clickable { container.playbackController.play(queue, idx) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                                                color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                                                modifier = Modifier.width(24.dp)
                                            )
                                            DesktopArtwork(
                                                container = container,
                                                uriOrPath = qTrack.artworkUri,
                                                contentDescription = qTrack.title,
                                                modifier = Modifier.size(42.dp),
                                                shape = RoundedCornerShape(8.dp),
                                                iconSize = 18.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    qTrack.title,
                                                    style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isCur) androidx.compose.material3.MaterialTheme.colorScheme.primary else Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        qTrack.artist,
                                                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                                        color = Color.White.copy(alpha = 0.68f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (missingPeerName != null) {
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = androidx.compose.material3.MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                            ) {
                                                                Icon(Icons.Filled.WarningAmber, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                                                Text(
                                                                    strings.notOnPeerBadge(missingPeerName),
                                                                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                                                    color = Color.White
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            Text(formatDurationMs(qTrack.durationMs), style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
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

private fun SyncedTrackRef.toTrackRef(): com.yasinjahantigh.logarhythm.domain.model.Track =
    com.yasinjahantigh.logarhythm.domain.model.Track(
        id = title + artist,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = ""
    )
