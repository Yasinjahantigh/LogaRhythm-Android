package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPlatformUtils
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DesktopSyncCategory {
    DEVICES,
    JAM,
    LIBRARY,
    SETTINGS
}

@Composable
fun SyncJamScreen(
    container: DesktopAppContainer,
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()

    val syncState by container.syncManager.state.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()
    val tracks by container.database.tracks.collectAsState()
    val currentTrack by container.playbackController.currentTrack.collectAsState()

    var joinInput by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(DesktopSyncCategory.DEVICES) }
    var deviceNameDraft by remember(settings.syncDeviceName) { mutableStateOf(settings.syncDeviceName) }
    var customSyncUrlDraft by remember(settings.syncCustomServerBaseUrl) { mutableStateOf(settings.syncCustomServerBaseUrl.orEmpty()) }
    var showLeaveRoomConfirm by remember { mutableStateOf(false) }

    val isPaired = !settings.syncRoomId.isNullOrBlank() && !settings.syncRoomSecret.isNullOrBlank()
    val tracksById = remember(tracks) { tracks.associateBy { it.id } }
    val matcher = remember(tracks) { SyncTrackMatcher.buildIndex(tracks) }

    val availableCategories = remember(isPaired) {
        if (isPaired) {
            listOf(
                DesktopSyncCategory.DEVICES to strings.syncTabDevices,
                DesktopSyncCategory.JAM to strings.syncTabJam,
                DesktopSyncCategory.LIBRARY to strings.syncTabLibrary,
                DesktopSyncCategory.SETTINGS to strings.syncTabSettings
            )
        } else {
            listOf(
                DesktopSyncCategory.DEVICES to strings.syncTabDevices,
                DesktopSyncCategory.SETTINGS to strings.syncTabSettings
            )
        }
    }
    val activeCategory = if (availableCategories.any { it.first == category }) category else DesktopSyncCategory.DEVICES

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Compact Header + Connection Badge + Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.syncTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    if (isPaired) {
                        val (connLabel, connColor) = when (syncState.connectionState) {
                            com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState.CONNECTED -> strings.connConnected to MaterialTheme.colorScheme.primary
                            com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState.DISCONNECTED -> strings.connDisconnected to MaterialTheme.colorScheme.error
                            else -> strings.connReconnecting to MaterialTheme.colorScheme.tertiary
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = connColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = connLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = connColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Text(strings.syncSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (isPaired) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { scope.launch { container.syncManager.syncNow(includeLibrary = true) } },
                        enabled = !syncState.isSyncingNow,
                        modifier = Modifier.testTag("sync_now_btn")
                    ) {
                        if (syncState.isSyncingNow) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Sync, null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(strings.syncNow)
                    }
                    OutlinedButton(
                        onClick = { showLeaveRoomConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(strings.leaveRoom)
                    }
                }
            }
        }

        val errDetail = syncState.lastErrorDetail ?: syncState.lastError?.name
        if (errDetail != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = errDetail,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp).fillMaxWidth()
                )
            }
        }

        // Categorized Navigation + Active Jam Quick Jump
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            DesktopSegmentedTabs(
                items = availableCategories,
                selected = activeCategory,
                onSelect = { category = it }
            )
            val jam = syncState.activeJam
            if (isPaired && jam != null && activeCategory != DesktopSyncCategory.JAM) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { category = DesktopSyncCategory.JAM }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Radio, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "${strings.liveJamBannerActive}: ${jam.track.title}",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (activeCategory) {
                DesktopSyncCategory.DEVICES -> {
                    if (!isPaired) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text(strings.syncNotPairedHint, style = MaterialTheme.typography.bodyLarge)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Button(
                                            onClick = { scope.launch { container.syncManager.createRoom() } },
                                            enabled = !syncState.isBusy,
                                            modifier = Modifier.height(52.dp).testTag("sync_create_room_btn")
                                        ) {
                                            Icon(Icons.Filled.QrCode2, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(strings.createRoom)
                                        }
                                        OutlinedTextField(
                                            value = joinInput,
                                            onValueChange = { joinInput = it },
                                            placeholder = { Text(strings.pairCodeHint) },
                                            leadingIcon = { Icon(Icons.Filled.Link, null) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("sync_join_input")
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                scope.launch {
                                                    if (container.syncManager.joinRoom(joinInput)) joinInput = ""
                                                }
                                            },
                                            enabled = joinInput.isNotBlank() && !syncState.isBusy,
                                            modifier = Modifier.height(52.dp).testTag("sync_join_btn")
                                        ) {
                                            Text(strings.joinRoom)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val room = syncState.room
                        if (room != null) {
                            item {
                                val peers = room.devices.filter { it.deviceId != settings.syncDeviceId }
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Filled.Devices, null, tint = MaterialTheme.colorScheme.primary)
                                            Text("${strings.myDevicesTitle} (${room.devices.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }

                                        room.devices.forEach { dev ->
                                            val isSelf = dev.deviceId == settings.syncDeviceId
                                            val ls = dev.listeningState
                                            val matchedId = ls?.let { matcher.match(it.artist, it.title, it.durationMs).localTrackId }
                                            val coverUri = matchedId?.let { tracksById[it]?.artworkUri }
                                                ?: ls?.artworkUrl?.takeIf { it.isNotBlank() }

                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    if (coverUri != null) {
                                                        DesktopArtwork(
                                                            container = container,
                                                            uriOrPath = coverUri,
                                                            contentDescription = ls?.title,
                                                            modifier = Modifier.size(48.dp),
                                                            shape = MaterialTheme.shapes.extraSmall,
                                                            iconSize = 20.dp
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = if (dev.platform == SyncPlatform.ANDROID) Icons.Filled.PhoneAndroid else Icons.Filled.Computer,
                                                            contentDescription = dev.platform.raw,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(30.dp)
                                                        )
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            Text(
                                                                text = dev.deviceName + if (isSelf) " (You)" else "",
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                            AssistChip(onClick = {}, label = { Text(dev.platform.raw.uppercase()) })
                                                        }
                                                        if (ls != null && ls.isRecent()) {
                                                            Text(
                                                                text = "${if (ls.isPlaying) "▶" else "⏸"} ${ls.title} — ${ls.artist} (${formatDurationMs(ls.estimatedPositionMs())})",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                    if (!isSelf) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            IconButton(
                                                                onClick = { scope.launch { container.syncManager.sendDeviceCommand(dev.deviceId, "previous") } },
                                                                modifier = Modifier.size(34.dp)
                                                            ) {
                                                                Icon(Icons.Filled.SkipPrevious, null, modifier = Modifier.size(18.dp))
                                                            }
                                                            IconButton(
                                                                onClick = {
                                                                    val cmd = if (ls?.isPlaying == true) "pause" else "play"
                                                                    scope.launch { container.syncManager.sendDeviceCommand(dev.deviceId, cmd) }
                                                                },
                                                                modifier = Modifier.size(36.dp)
                                                            ) {
                                                                Icon(
                                                                    if (ls?.isPlaying == true) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                                    null,
                                                                    modifier = Modifier.size(20.dp)
                                                                )
                                                            }
                                                            IconButton(
                                                                onClick = { scope.launch { container.syncManager.sendDeviceCommand(dev.deviceId, "next") } },
                                                                modifier = Modifier.size(34.dp)
                                                            ) {
                                                                Icon(Icons.Filled.SkipNext, null, modifier = Modifier.size(18.dp))
                                                            }
                                                            if (ls != null && ls.isRecent() && matchedId != null) {
                                                                FilledTonalButton(
                                                                    onClick = {
                                                                        scope.launch { container.syncManager.handoffFromPeer(dev.deviceId, ls, matchedId) }
                                                                    }
                                                                ) {
                                                                    Icon(Icons.Filled.SwapHoriz, null, modifier = Modifier.size(16.dp))
                                                                    Spacer(Modifier.width(4.dp))
                                                                    Text(strings.continueHere)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (peers.isEmpty()) {
                                            Text(
                                                text = strings.syncNotPairedHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Invite Code & QR Card
                        item {
                            val pairCode = syncState.activePairCode
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    if (pairCode != null) {
                                        val qr = remember(pairCode, settings.syncCustomServerBaseUrl) {
                                            container.syncManager.buildQrBitmap(pairCode, 200)
                                        }
                                        if (qr != null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(124.dp)
                                                    .clip(MaterialTheme.shapes.small)
                                                    .background(Color.White)
                                                    .padding(6.dp)
                                            ) {
                                                Image(bitmap = qr, contentDescription = pairCode, modifier = Modifier.fillMaxSize())
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(strings.scanQrFromPhone, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    text = pairCode,
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                DesktopTooltip(text = strings.copyInviteCode) {
                                                    IconButton(
                                                        onClick = {
                                                            if (DesktopPlatformUtils.copyToClipboard(pairCode)) {
                                                                container.showSnack(strings.copiedToClipboard)
                                                            }
                                                        },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(Icons.Filled.ContentCopy, contentDescription = strings.copyInviteCode, modifier = Modifier.size(17.dp))
                                                    }
                                                }
                                            }
                                            Text(strings.pairCodeExpiresNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    } else {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("${strings.syncedStatusOk} • ${settings.syncDeviceName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text("Room: ${settings.syncRoomId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { scope.launch { container.syncManager.requestNewInviteCode() } },
                                        enabled = !syncState.isBusy
                                    ) {
                                        Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.generateNewCode)
                                    }
                                }
                            }
                        }

                        if (syncState.peerHistory.isNotEmpty()) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.primary)
                                    Text(strings.recentHistoryTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                            items(syncState.peerHistory.take(8), key = { "${it.key}_${it.entry.playedAtMs}" }) { item ->
                                val matchedArt = item.matchedLocalTrackId?.let { tracksById[it]?.artworkUri }
                                    ?: item.entry.artworkUrl.takeIf { it.isNotBlank() }
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        DesktopArtwork(
                                            container = container,
                                            uriOrPath = matchedArt,
                                            contentDescription = item.entry.title,
                                            modifier = Modifier.size(42.dp),
                                            shape = MaterialTheme.shapes.extraSmall,
                                            iconSize = 18.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${item.entry.artist} • ${item.fromDeviceName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (item.matchedLocalTrackId != null) {
                                            FilledTonalButton(
                                                onClick = {
                                                    scope.launch {
                                                        container.syncManager.listenAlong(
                                                            SyncListeningState(
                                                                title = item.entry.title,
                                                                artist = item.entry.artist,
                                                                album = item.entry.album,
                                                                durationMs = item.entry.durationMs,
                                                                positionMs = 0L,
                                                                isPlaying = true
                                                            ),
                                                            matchedLocalTrackId = item.matchedLocalTrackId
                                                        )
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(strings.play)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        container.syncManager.downloadMissingTrack(
                                                            SyncedTrackRef(
                                                                title = item.entry.title,
                                                                artist = item.entry.artist,
                                                                album = item.entry.album,
                                                                durationMs = item.entry.durationMs
                                                            )
                                                        )
                                                    }
                                                },
                                                enabled = !item.isDownloading
                                            ) {
                                                Icon(Icons.Filled.Download, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(strings.download)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                DesktopSyncCategory.JAM -> {
                    item {
                        val activeJam = syncState.activeJam
                        val missingJam = syncState.jamMissingTrack
                        var jamTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
                        LaunchedEffect(activeJam?.rev, activeJam?.isPlaying) {
                            while (activeJam != null && activeJam.isPlaying) {
                                jamTickMs = System.currentTimeMillis()
                                delay(500L)
                            }
                            jamTickMs = System.currentTimeMillis()
                        }

                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (activeJam != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = if (activeJam != null) 0.16f else 0.06f),
                                                MaterialTheme.colorScheme.tertiary.copy(alpha = if (activeJam != null) 0.1f else 0.02f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                                    .padding(20.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Filled.Radio, null, tint = MaterialTheme.colorScheme.primary)
                                            }
                                            Column {
                                                Text(strings.liveJamTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                                if (activeJam != null) {
                                                    Text(
                                                        text = strings.jamHostLabel(activeJam.hostDeviceName),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            when (syncState.jamRole) {
                                                SyncJamRole.HOST -> {
                                                    Button(
                                                        onClick = { scope.launch { container.syncManager.stopLiveJam() } },
                                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                                    ) {
                                                        Icon(Icons.Filled.Stop, null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(strings.stopLiveJam)
                                                    }
                                                }
                                                SyncJamRole.LISTENER -> {
                                                    FilledTonalButton(
                                                        onClick = { scope.launch { container.syncManager.takeOverJamHost() } },
                                                        enabled = !syncState.isJamBusy && currentTrack != null
                                                    ) {
                                                        Icon(Icons.Filled.Radio, null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(strings.takeDjControl)
                                                    }
                                                    OutlinedButton(
                                                        onClick = { scope.launch { container.syncManager.stopLiveJam() } },
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                                    ) {
                                                        Icon(Icons.Filled.Stop, null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(strings.stopLiveJam)
                                                    }
                                                }
                                                SyncJamRole.NONE -> {
                                                    Button(
                                                        onClick = { scope.launch { container.syncManager.startLiveJam() } },
                                                        enabled = !syncState.isJamBusy && currentTrack != null,
                                                        modifier = Modifier.testTag("start_live_jam_btn")
                                                    ) {
                                                        Icon(Icons.Filled.Radio, null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(strings.startLiveJam)
                                                    }
                                                    if (activeJam != null) {
                                                        FilledTonalButton(
                                                            onClick = { scope.launch { container.syncManager.joinLiveJam() } },
                                                            enabled = !syncState.isJamBusy,
                                                            modifier = Modifier.testTag("join_live_jam_btn")
                                                        ) {
                                                            Icon(Icons.Filled.Headphones, null, modifier = Modifier.size(18.dp))
                                                            Spacer(Modifier.width(6.dp))
                                                            Text(strings.joinLiveJam)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (activeJam != null) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                        val jamTrack = activeJam.track
                                        val matchedId = matcher.match(jamTrack.artist, jamTrack.title, jamTrack.durationMs).localTrackId
                                        val matchedArt = matchedId?.let { tracksById[it]?.artworkUri }
                                            ?: jamTrack.artworkUrl.takeIf { it.isNotBlank() }

                                        val estPos = activeJam.expectedPositionMs(jamTickMs + syncState.jamClockOffsetMs)
                                        val dur = jamTrack.durationMs.coerceAtLeast(1L)
                                        val frac = (estPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            DesktopArtwork(
                                                container = container,
                                                uriOrPath = matchedArt,
                                                contentDescription = jamTrack.title,
                                                modifier = Modifier.size(62.dp),
                                                shape = MaterialTheme.shapes.small,
                                                iconSize = 26.dp
                                            )
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = jamTrack.title,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = jamTrack.artist,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    AssistChip(
                                                        onClick = {},
                                                        label = {
                                                            Text(
                                                                when (syncState.jamRole) {
                                                                    SyncJamRole.HOST -> if (activeJam.isPlaying) "HOST • LIVE" else "HOST • PAUSED"
                                                                    SyncJamRole.LISTENER -> if (activeJam.isPlaying) "${strings.jamListenerLabel} • LIVE" else "PAUSED"
                                                                    SyncJamRole.NONE -> activeJam.hostPlatform.raw.uppercase()
                                                                }
                                                            )
                                                        }
                                                    )
                                                }
                                                LinearProgressIndicator(
                                                    progress = { frac },
                                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(formatDurationMs(estPos), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(formatDurationMs(jamTrack.durationMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }

                                        if (syncState.jamMissingOnPeers.isNotEmpty()) {
                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = strings.missingOnPeersWarning(syncState.jamMissingOnPeers.joinToString(", ")),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    FilledTonalButton(onClick = { scope.launch { container.syncManager.skipJamToSharedTrack() } }) {
                                                        Icon(Icons.Filled.SkipNext, null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(strings.skipToSharedTrack)
                                                    }
                                                }
                                            }
                                        }

                                        if (missingJam != null) {
                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Text(
                                                        text = if (syncState.jamPendingAutoPlay) strings.waitingDownloadAutoPlay else strings.jamMissingTrackNote,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Button(
                                                        onClick = { scope.launch { container.syncManager.downloadJamTrack(autoPlayWhenReady = true) } },
                                                        enabled = !syncState.jamPendingAutoPlay
                                                    ) {
                                                        Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(strings.downloadAndAutoPlay)
                                                    }
                                                    OutlinedButton(onClick = { scope.launch { container.syncManager.skipJamToSharedTrack() } }) {
                                                        Text(strings.skipToSharedTrack)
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

                DesktopSyncCategory.LIBRARY -> {
                    if (syncState.peerPlaylists.isNotEmpty()) {
                        item {
                            Text(strings.syncedPlaylists, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        items(syncState.peerPlaylists, key = { it.name }) { pl ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pl.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(strings.tracksCount(pl.tracks.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            val added = container.syncManager.importPeerPlaylist(pl)
                                            container.showSnack("${pl.name}: ${strings.tracksCount(added)}")
                                        }
                                    ) {
                                        Text(strings.importPeerPlaylist)
                                    }
                                }
                            }
                        }
                    }

                    val missingDiff = syncState.diffTracks.filter { !it.isOwnedLocally }
                    if (missingDiff.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(strings.missingFromPeers, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(strings.missingCount(missingDiff.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(onClick = { scope.launch { container.syncManager.downloadAllMissing() } }) {
                                    Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.downloadMissingAll)
                                }
                            }
                        }
                        items(missingDiff, key = { it.key }) { item ->
                            val isDl = item.key in syncState.downloadingKeys
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${item.track.artist} • ${item.fromDeviceName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { scope.launch { container.syncManager.downloadMissingTrack(item.track) } },
                                        enabled = !isDl
                                    ) {
                                        Icon(Icons.Filled.Download, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.download)
                                    }
                                }
                            }
                        }
                    } else if (syncState.peerPlaylists.isEmpty()) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.syncedStatusOk,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    }
                }

                DesktopSyncCategory.SETTINGS -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Sync, null, tint = MaterialTheme.colorScheme.primary)
                                    Text(strings.syncSettingsSection, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = deviceNameDraft,
                                        onValueChange = { deviceNameDraft = it },
                                        label = { Text(strings.deviceNameLabel) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = customSyncUrlDraft,
                                        onValueChange = { customSyncUrlDraft = it },
                                        label = { Text(strings.customSyncUrlLabel) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.3f)
                                    )
                                    Button(
                                        onClick = {
                                            container.updateSettings {
                                                it.copy(
                                                    syncDeviceName = deviceNameDraft.trim().ifBlank { it.syncDeviceName },
                                                    syncCustomServerBaseUrl = customSyncUrlDraft.trim().takeIf { u -> u.startsWith("https://") }
                                                )
                                            }
                                        }
                                    ) {
                                        Text(strings.save)
                                    }
                                }
                                HorizontalDivider()
                                SyncSettingToggleRow(
                                    label = strings.syncListeningToggle,
                                    checked = settings.syncListeningState,
                                    onCheckedChange = { v -> container.updateSettings { it.copy(syncListeningState = v) } }
                                )
                                SyncSettingToggleRow(
                                    label = strings.syncLibraryToggle,
                                    checked = settings.syncLibraryTracks,
                                    onCheckedChange = { v -> container.updateSettings { it.copy(syncLibraryTracks = v) } }
                                )
                                SyncSettingToggleRow(
                                    label = strings.syncPlaylistsToggle,
                                    checked = settings.syncPlaylists,
                                    onCheckedChange = { v -> container.updateSettings { it.copy(syncPlaylists = v) } }
                                )
                                SyncSettingToggleRow(
                                    label = strings.autoSyncToggle,
                                    checked = settings.autoSyncForeground,
                                    onCheckedChange = { v -> container.updateSettings { it.copy(autoSyncForeground = v) } }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLeaveRoomConfirm) {
        DesktopConfirmDialog(
            title = strings.confirmLeaveRoomTitle,
            message = strings.confirmLeaveRoomBody,
            confirmLabel = strings.leaveRoom,
            cancelLabel = strings.cancel,
            onConfirm = { scope.launch { container.syncManager.leaveRoom() } },
            onDismiss = { showLeaveRoomConfirm = false }
        )
    }
}
