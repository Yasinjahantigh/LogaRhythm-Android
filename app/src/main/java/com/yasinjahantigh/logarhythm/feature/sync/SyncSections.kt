package com.yasinjahantigh.logarhythm.feature.sync

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.sync.ExistingMusicFolder
import com.yasinjahantigh.logarhythm.domain.sync.SyncCatalogSource
import com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncErrorKind
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackDiffItem
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef

@Composable
internal fun SyncErrorBanner(
    error: SyncErrorKind,
    detail: String?,
    onDismiss: () -> Unit
) {
    val message = when (error) {
        SyncErrorKind.NETWORK -> stringResource(R.string.sync_error_network)
        SyncErrorKind.ENDPOINT_NOT_DEPLOYED -> stringResource(R.string.sync_error_not_deployed)
        SyncErrorKind.INVALID_CODE -> stringResource(R.string.sync_error_invalid_code)
        SyncErrorKind.UNAUTHORIZED -> stringResource(R.string.sync_error_unauthorized)
        SyncErrorKind.ROOM_FULL -> stringResource(R.string.sync_error_room_full)
        SyncErrorKind.INVALID_INPUT -> stringResource(R.string.sync_error_invalid_input)
        SyncErrorKind.REVISION_CONFLICT -> stringResource(R.string.sync_error_revision_conflict)
        SyncErrorKind.ENTITY_DELETED -> stringResource(R.string.sync_error_entity_deleted)
        SyncErrorKind.SERVER_ERROR -> stringResource(R.string.sync_error_server)
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sync_error_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                if (!detail.isNullOrBlank() && error == SyncErrorKind.SERVER_ERROR) {
                    Text(
                        text = detail.take(100),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("sync_error_dismiss")) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
internal fun SyncUnpairedHeroCard(
    deviceName: String,
    isBusy: Boolean,
    onDeviceNameChange: (String) -> Unit,
    onCreateRoom: () -> Unit,
    onScanQr: () -> Unit,
    onPickQrImage: () -> Unit,
    onEnterCode: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var nameDraft by remember(deviceName) { mutableStateOf(deviceName) }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(cs.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Devices,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sync_hero_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.sync_hero_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = nameDraft,
                onValueChange = {
                    nameDraft = it.take(40)
                    onDeviceNameChange(nameDraft)
                },
                singleLine = true,
                label = { Text(stringResource(R.string.sync_device_name_label)) },
                leadingIcon = { Icon(Icons.Rounded.Smartphone, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sync_device_name_input")
            )

            Button(
                onClick = onCreateRoom,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .testTag("sync_create_room_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = cs.onPrimary
                    )
                } else {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.sync_create_room_action))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onScanQr,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sync_scan_qr_button")
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sync_scan_qr_action), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onEnterCode,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sync_enter_code_button")
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sync_enter_code_action), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            TextButton(
                onClick = onPickQrImage,
                enabled = !isBusy,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("sync_pick_qr_image_button")
            ) {
                Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.sync_pick_qr_image_action))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SyncPairedHeaderCard(
    roomId: String,
    devices: List<SyncDeviceSnapshot>,
    selfDeviceId: String,
    connectionState: SyncConnectionState,
    isSyncing: Boolean,
    isBusy: Boolean,
    onSyncNow: () -> Unit,
    onShowQr: () -> Unit,
    onLeave: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = cs.primaryContainer.copy(alpha = 0.36f),
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = cs.primary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sync_connected_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.sync_room_short_id, roomId.take(8).uppercase()),
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                        val (connLabelRes, connTint) = when (connectionState) {
                            SyncConnectionState.CONNECTED -> R.string.sync_conn_connected to cs.primary
                            SyncConnectionState.DEGRADED -> R.string.sync_conn_degraded to cs.tertiary
                            SyncConnectionState.DISCONNECTED -> R.string.sync_conn_disconnected to cs.error
                            else -> R.string.sync_conn_degraded to cs.onSurfaceVariant
                        }
                        Text(
                            text = "• " + stringResource(connLabelRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = connTint,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                IconButton(
                    onClick = onLeave,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("sync_leave_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Logout,
                        contentDescription = stringResource(R.string.sync_leave_action),
                        tint = cs.error
                    )
                }
            }

            if (devices.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    devices.forEach { dev ->
                        val isSelf = dev.deviceId == selfDeviceId
                        AssistChip(
                            onClick = {},
                            enabled = false,
                            label = {
                                Text(
                                    text = if (isSelf) {
                                        stringResource(R.string.sync_device_you_suffix, dev.deviceName)
                                    } else {
                                        dev.deviceName
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = platformIcon(dev.platform),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = !isSyncing && !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sync_now_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = cs.onPrimary
                        )
                    } else {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sync_now_action), maxLines = 1)
                }

                FilledTonalButton(
                    onClick = onShowQr,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sync_show_qr_button")
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sync_invite_qr_action), maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun PeerListeningCard(
    item: PeerListeningItem,
    onListenAlong: () -> Unit,
    onHandoffContinueHere: () -> Unit = onListenAlong,
    onRemoteCommand: (String) -> Unit = {},
    onDownloadTrack: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.primary.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = platformIcon(item.platform),
                        contentDescription = null,
                        tint = cs.primary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (item.listening.isPlaying) cs.primary else cs.outline)
                        )
                        Text(
                            text = if (item.listening.isPlaying) {
                                stringResource(R.string.sync_peer_listening_now, item.deviceName)
                            } else {
                                stringResource(R.string.sync_peer_paused, item.deviceName)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = item.listening.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.listening.artist.isNotBlank()) {
                        Text(
                            text = item.listening.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when {
                    item.matchedLocalTrackId != null -> {
                        FilledTonalButton(
                            onClick = onHandoffContinueHere,
                            modifier = Modifier.testTag("sync_peer_listen_along_${item.deviceId}")
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.sync_handoff_continue_here))
                        }
                    }
                    item.isDownloading -> {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                    else -> {
                        FilledTonalButton(
                            onClick = onDownloadTrack,
                            modifier = Modifier.testTag("sync_peer_download_listening_${item.deviceId}")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.sync_download))
                        }
                    }
                }
            }

            // Remote playback controls (Spotify Connect style)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (item.matchedLocalTrackId != null) {
                    TextButton(onClick = onListenAlong) {
                        Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.sync_listen_along))
                    }
                } else {
                    Spacer(Modifier.width(4.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = { onRemoteCommand("previous") }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                    FilledTonalButton(
                        onClick = { onRemoteCommand(if (item.listening.isPlaying) "pause" else "play") },
                        modifier = Modifier.defaultMinSize(minHeight = 38.dp)
                    ) {
                        Icon(
                            imageVector = if (item.listening.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { onRemoteCommand("next") }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PeerHistoryCard(
    history: List<PeerHistoryItem>,
    onActionClick: (PeerHistoryItem) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            history.take(8).forEachIndexed { idx, item ->
                if (idx > 0) HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.28f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.entry.artist} • ${item.fromDeviceName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.matchedLocalTrackId != null) {
                        FilledTonalButton(onClick = { onActionClick(item) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.sync_history_play))
                        }
                    } else if (item.isDownloading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        OutlinedButton(onClick = { onActionClick(item) }) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.sync_download))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectiveSyncSettingsCard(
    syncListening: Boolean,
    syncLibrary: Boolean,
    syncPlaylists: Boolean,
    autoForeground: Boolean,
    backgroundKeepAlive: Boolean,
    preferredCatalog: SyncCatalogSource,
    onToggleListening: (Boolean) -> Unit,
    onToggleLibrary: (Boolean) -> Unit,
    onTogglePlaylists: (Boolean) -> Unit,
    onToggleAutoForeground: (Boolean) -> Unit,
    onToggleBackgroundKeepAlive: (Boolean) -> Unit,
    onSelectCatalog: (SyncCatalogSource) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            SyncToggleRow(
                title = stringResource(R.string.sync_toggle_listening_title),
                subtitle = stringResource(R.string.sync_toggle_listening_subtitle),
                checked = syncListening,
                onCheckedChange = onToggleListening,
                testTag = "sync_toggle_listening"
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = cs.outlineVariant.copy(alpha = 0.35f))
            SyncToggleRow(
                title = stringResource(R.string.sync_toggle_library_title),
                subtitle = stringResource(R.string.sync_toggle_library_subtitle),
                checked = syncLibrary,
                onCheckedChange = onToggleLibrary,
                testTag = "sync_toggle_library"
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = cs.outlineVariant.copy(alpha = 0.35f))
            SyncToggleRow(
                title = stringResource(R.string.sync_toggle_playlists_title),
                subtitle = stringResource(R.string.sync_toggle_playlists_subtitle),
                checked = syncPlaylists,
                onCheckedChange = onTogglePlaylists,
                testTag = "sync_toggle_playlists"
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = cs.outlineVariant.copy(alpha = 0.35f))
            SyncToggleRow(
                title = stringResource(R.string.sync_toggle_live_title),
                subtitle = stringResource(R.string.sync_toggle_live_subtitle),
                checked = autoForeground,
                onCheckedChange = onToggleAutoForeground,
                testTag = "sync_toggle_live"
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = cs.outlineVariant.copy(alpha = 0.35f))
            SyncToggleRow(
                title = stringResource(R.string.sync_toggle_keepalive_title),
                subtitle = stringResource(R.string.sync_toggle_keepalive_subtitle),
                checked = backgroundKeepAlive,
                onCheckedChange = onToggleBackgroundKeepAlive,
                testTag = "sync_toggle_keepalive"
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = cs.outlineVariant.copy(alpha = 0.35f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.sync_catalog_source_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.sync_catalog_source_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = preferredCatalog == SyncCatalogSource.AUTO_ITUNES_FIRST,
                        onClick = { onSelectCatalog(SyncCatalogSource.AUTO_ITUNES_FIRST) },
                        label = { Text(stringResource(R.string.sync_catalog_auto)) },
                        modifier = Modifier.testTag("sync_catalog_auto_chip")
                    )
                    FilterChip(
                        selected = preferredCatalog == SyncCatalogSource.ITUNES,
                        onClick = { onSelectCatalog(SyncCatalogSource.ITUNES) },
                        label = { Text(stringResource(R.string.sync_catalog_itunes)) },
                        modifier = Modifier.testTag("sync_catalog_itunes_chip")
                    )
                    FilterChip(
                        selected = preferredCatalog == SyncCatalogSource.DEEZER,
                        onClick = { onSelectCatalog(SyncCatalogSource.DEEZER) },
                        label = { Text(stringResource(R.string.sync_catalog_deezer)) },
                        modifier = Modifier.testTag("sync_catalog_deezer_chip")
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
internal fun SyncedLibraryDiffCard(
    missingTracks: List<SyncTrackDiffItem>,
    ownedTracks: List<SyncTrackDiffItem>,
    peerPlaylistsCount: Int,
    isDownloadingBatch: Boolean,
    onDownloadTrack: (SyncedTrackRef) -> Unit,
    onDownloadAllMissing: () -> Unit,
    onImportPlaylists: () -> Unit,
    onPlayLocalTrack: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var showOwned by remember { mutableStateOf(false) }
    var showAllRows by remember { mutableStateOf(false) }
    val activeList = if (showOwned) ownedTracks else missingTracks
    val visibleItems = if (showAllRows) activeList else activeList.take(20)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = cs.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sync_library_diff_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.sync_library_diff_summary, missingTracks.size, ownedTracks.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showOwned,
                    onClick = { showOwned = false },
                    label = { Text(stringResource(R.string.sync_tab_missing, missingTracks.size)) },
                    modifier = Modifier.testTag("sync_tab_missing")
                )
                FilterChip(
                    selected = showOwned,
                    onClick = { showOwned = true },
                    label = { Text(stringResource(R.string.sync_tab_on_device, ownedTracks.size)) },
                    modifier = Modifier.testTag("sync_tab_on_device")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (missingTracks.isNotEmpty()) {
                    Button(
                        onClick = onDownloadAllMissing,
                        enabled = !isDownloadingBatch,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("sync_download_all_missing_button")
                    ) {
                        if (isDownloadingBatch) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = cs.onPrimary)
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sync_download_all_missing, missingTracks.size),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (peerPlaylistsCount > 0 || ownedTracks.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = onImportPlaylists,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("sync_import_playlists_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.sync_import_playlists_action), maxLines = 1)
                    }
                }
            }

            if (activeList.isEmpty()) {
                Text(
                    text = stringResource(
                        if (showOwned) R.string.sync_no_owned_peer_tracks else R.string.sync_all_caught_up
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    visibleItems.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cs.surfaceContainer.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildString {
                                    if (item.track.artist.isNotBlank()) append(item.track.artist)
                                    if (item.matchedFolderName != null) {
                                        if (isNotEmpty()) append(" • ")
                                        append(item.matchedFolderName)
                                    } else {
                                        if (isNotEmpty()) append(" • ")
                                        append(item.fromDeviceName)
                                    }
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            when {
                                item.isDownloading -> {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                }
                                !item.isOwnedLocally -> {
                                    IconButton(
                                        onClick = { onDownloadTrack(item.track) },
                                        modifier = Modifier.testTag("sync_download_track_${item.key.hashCode()}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = stringResource(R.string.sync_download),
                                            tint = cs.primary
                                        )
                                    }
                                }
                                item.matchedLocalTrackId != null -> {
                                    val localTrackId = item.matchedLocalTrackId.orEmpty()
                                    IconButton(
                                        onClick = { onPlayLocalTrack(localTrackId) },
                                        modifier = Modifier.testTag("sync_play_track_$localTrackId")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(R.string.sync_play),
                                            tint = cs.primary
                                        )
                                    }
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = stringResource(R.string.sync_already_on_device),
                                        tint = cs.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (activeList.size > 20) {
                        TextButton(
                            onClick = { showAllRows = !showAllRows },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = if (showAllRows) {
                                    stringResource(R.string.sync_show_less)
                                } else {
                                    stringResource(R.string.sync_show_all_tracks, activeList.size)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExistingMusicFoldersCard(
    folders: List<ExistingMusicFolder>,
    scannedFileCount: Int,
    isScanning: Boolean,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onRescan: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = cs.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sync_existing_folders_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.sync_existing_folders_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                if (folders.isNotEmpty()) {
                    IconButton(
                        onClick = onRescan,
                        enabled = !isScanning,
                        modifier = Modifier.testTag("sync_rescan_folders_button")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.sync_rescan_folders)
                            )
                        }
                    }
                }
            }

            if (folders.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    folders.forEach { folder ->
                        InputChip(
                            selected = true,
                            onClick = { onRemoveFolder(folder.uri) },
                            label = { Text(folder.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.sync_remove),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.sync_existing_folders_detected, scannedFileCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary
                )
            }

            OutlinedButton(
                onClick = onAddFolder,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("sync_add_existing_folder_button")
            ) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.sync_add_existing_folder_action))
            }
        }
    }
}

@Composable
fun OfflineFirstAccountCard(
    accountId: String?,
    recoveryPreview: String?,
    revealedRecoveryCode: String?,
    accountEmail: String?,
    isBusy: Boolean,
    isSyncing: Boolean,
    onCreateAccount: (String) -> Unit,
    onRecoverAccount: (String) -> Unit,
    onCopyRecoveryCode: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    var emailInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var isRecoverMode by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text(stringResource(R.string.sync_account_sign_out_title)) },
            text = { Text(stringResource(R.string.sync_account_sign_out_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    }
                ) {
                    Text(stringResource(R.string.sync_account_sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sync_account_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = cs.primary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sync_account_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.sync_account_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                if (!accountId.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = cs.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = cs.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.sync_account_status_active),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (accountId.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isRecoverMode,
                        onClick = { isRecoverMode = false },
                        label = { Text(stringResource(R.string.sync_account_tab_create)) },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isRecoverMode,
                        onClick = { isRecoverMode = true },
                        label = { Text(stringResource(R.string.sync_account_tab_recover)) },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!isRecoverMode) {
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text(stringResource(R.string.sync_account_email_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onCreateAccount(emailInput) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp)
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text(stringResource(R.string.sync_account_create_btn))
                    }
                } else {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text(stringResource(R.string.sync_account_recover_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                        as? android.content.ClipboardManager
                                    val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                    if (!pasted.isNullOrBlank()) codeInput = pasted
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.ContentPaste,
                                    contentDescription = stringResource(R.string.sync_account_paste_code),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onRecoverAccount(codeInput) },
                        enabled = !isBusy && codeInput.trim().length >= 10,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp)
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text(stringResource(R.string.sync_account_recover_btn))
                    }
                }
            } else {
                if (!accountEmail.isNullOrBlank()) {
                    Text(
                        text = accountEmail,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = cs.onSurface
                    )
                }
                val shownCode = revealedRecoveryCode ?: recoveryPreview.orEmpty()
                if (shownCode.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.primaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = shownCode,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = onCopyRecoveryCode,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.sync_account_copy_code))
                                }
                            }
                            Text(
                                text = stringResource(R.string.sync_account_recovery_warning),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isSyncing) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sync_account_sync_now))
                        }
                    }
                    OutlinedButton(
                        onClick = { showSignOutConfirm = true },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.sync_account_sign_out))
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeviceJamQuickCard(
    activeJam: com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession?,
    jamRole: com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole,
    isBusy: Boolean,
    hasCurrentLocalTrack: Boolean,
    onStartJam: () -> Unit,
    onJoinJam: () -> Unit,
    onLeaveJam: () -> Unit,
    onStopJam: () -> Unit,
    onOpenJamTab: () -> Unit,
    deviceName: String = "",
    syncListening: Boolean = true,
    autoForeground: Boolean = true,
    onToggleListening: ((Boolean) -> Unit)? = null,
    onToggleAutoForeground: ((Boolean) -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val isLive = activeJam != null
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isLive) cs.tertiaryContainer.copy(alpha = 0.45f) else cs.surfaceContainerHigh,
        border = BorderStroke(
            0.8.dp,
            if (isLive) cs.tertiary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_jam_quick_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isLive) cs.tertiary.copy(alpha = 0.18f) else cs.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (isLive) cs.tertiary else cs.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sync_jam_quick_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            jamRole == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.HOST && activeJam != null ->
                                "${stringResource(R.string.sync_jam_banner_hosting)} • ${activeJam.track.title}"
                            activeJam != null ->
                                "${stringResource(R.string.sync_jam_banner_synced, activeJam.hostDeviceName)} • ${activeJam.track.title}"
                            else -> stringResource(R.string.sync_jam_quick_ready)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    jamRole == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.HOST -> {
                        OutlinedButton(
                            onClick = onStopJam,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sync_jam_end_session))
                        }
                    }
                    jamRole == com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole.LISTENER -> {
                        OutlinedButton(
                            onClick = onLeaveJam,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.sync_jam_leave))
                        }
                    }
                    activeJam != null -> {
                        Button(
                            onClick = onJoinJam,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sync_jam_join))
                        }
                    }
                    else -> {
                        Button(
                            onClick = onStartJam,
                            enabled = !isBusy && hasCurrentLocalTrack,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.player_action_jam))
                        }
                    }
                }
                FilledTonalButton(
                    onClick = onOpenJamTab,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("device_jam_settings_btn")
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sync_jam_settings_btn))
                }
            }

            if (onToggleListening != null || onToggleAutoForeground != null) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.sync_jam_quick_settings_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant
                        )
                        if (deviceName.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cs.surfaceContainerHighest
                            ) {
                                Text(
                                    text = deviceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onToggleListening != null) {
                            Surface(
                                onClick = { onToggleListening(!syncListening) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (syncListening) cs.primaryContainer.copy(alpha = 0.7f) else cs.surfaceContainer,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (syncListening) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (syncListening) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = if (syncListening) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.sync_toggle_listening_title),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (onToggleAutoForeground != null) {
                            Surface(
                                onClick = { onToggleAutoForeground(!autoForeground) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (autoForeground) cs.primaryContainer.copy(alpha = 0.7f) else cs.surfaceContainer,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (autoForeground) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (autoForeground) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = if (autoForeground) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.sync_toggle_live_title),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JamSettingsCard(
    deviceName: String,
    syncListening: Boolean,
    autoForeground: Boolean,
    backgroundKeepAlive: Boolean,
    preferredCatalog: SyncCatalogSource,
    onDeviceNameSave: (String) -> Unit,
    onToggleListening: (Boolean) -> Unit,
    onToggleAutoForeground: (Boolean) -> Unit,
    onToggleBackgroundKeepAlive: (Boolean) -> Unit,
    onSelectCatalog: (SyncCatalogSource) -> Unit,
    onOpenServerSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var nameDraft by remember(deviceName) { mutableStateOf(deviceName) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("jam_settings_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = cs.primary)
                Text(
                    text = stringResource(R.string.sync_jam_settings_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text(stringResource(R.string.sync_jam_device_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { onDeviceNameSave(nameDraft.trim()) },
                    enabled = nameDraft.isNotBlank() && nameDraft.trim() != deviceName,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.sync_jam_save_name))
                }
            }

            SyncToggleRow(
                title = stringResource(R.string.sync_toggle_listening_title),
                subtitle = stringResource(R.string.sync_toggle_listening_subtitle),
                checked = syncListening,
                onCheckedChange = onToggleListening,
                testTag = "jam_toggle_listening"
            )
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.3f))
            SyncToggleRow(
                title = stringResource(R.string.sync_toggle_live_title),
                subtitle = stringResource(R.string.sync_toggle_live_subtitle),
                checked = autoForeground,
                onCheckedChange = onToggleAutoForeground,
                testTag = "jam_toggle_live"
            )
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.3f))
            SyncToggleRow(
                title = stringResource(R.string.sync_toggle_keepalive_title),
                subtitle = stringResource(R.string.sync_toggle_keepalive_subtitle),
                checked = backgroundKeepAlive,
                onCheckedChange = onToggleBackgroundKeepAlive,
                testTag = "jam_toggle_keepalive"
            )
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.3f))

            Text(
                text = stringResource(R.string.sync_catalog_source_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SyncCatalogSource.entries.forEach { source ->
                    FilterChip(
                        selected = source == preferredCatalog,
                        onClick = { onSelectCatalog(source) },
                        label = {
                            Text(
                                when (source) {
                                    SyncCatalogSource.AUTO_ITUNES_FIRST -> stringResource(R.string.sync_catalog_auto)
                                    SyncCatalogSource.ITUNES -> stringResource(R.string.sync_catalog_itunes)
                                    SyncCatalogSource.DEEZER -> stringResource(R.string.sync_catalog_deezer)
                                }
                            )
                        },
                        shape = CircleShape
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenServerSettings,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.sync_jam_server_settings))
            }
        }
    }
}

internal fun platformIcon(platform: SyncPlatform): ImageVector =
    if (platform.isDesktop) Icons.Rounded.Laptop else Icons.Rounded.Smartphone
