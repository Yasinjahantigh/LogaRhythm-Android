package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncState
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopOverlayPalette
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopRadii
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FullPlayerHeader(
    container: DesktopAppContainer,
    strings: DesktopStrings,
    isRemoteConnect: Boolean,
    controlledRemotePeer: SyncDeviceSnapshot?,
    remotePeers: List<SyncDeviceSnapshot>,
    localTrack: Track?,
    syncState: DesktopSyncState,
    nextQueueMissingPeers: List<Pair<String, String>>,
    isPaired: Boolean,
    isAmbientMode: Boolean,
    onSelectRemotePeer: (String?) -> Unit,
    onHandoffFromPeer: (SyncDeviceSnapshot) -> Unit,
    onOpenSync: () -> Unit,
    onOpenTagEditor: () -> Unit,
    onToggleFloatingWindow: () -> Unit,
    onToggleAmbientMode: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val jamRole = syncState.jamRole
    val activeJam = syncState.activeJam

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
                color = DesktopOverlayPalette.textPrimary,
                modifier = Modifier.align(Alignment.CenterVertically)
            )

            if (remotePeers.isNotEmpty() || isRemoteConnect) {
                Surface(
                    shape = DesktopRadii.pill,
                    color = if (isRemoteConnect) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f) else DesktopOverlayPalette.controlFill,
                    border = BorderStroke(
                        1.dp,
                        if (isRemoteConnect) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.15f)
                    ),
                    modifier = Modifier.clip(DesktopRadii.pill).clickable {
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
                            text = if (isRemoteConnect) strings.backToThisPc else remotePeers.firstOrNull()?.let { "${strings.switchControlToDevice}: ${it.deviceName}" }.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            if (isRemoteConnect && controlledRemotePeer != null) {
                Surface(
                    shape = DesktopRadii.pill,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                    modifier = Modifier.clip(DesktopRadii.pill).clickable {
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
                    shape = DesktopRadii.pill,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.clip(DesktopRadii.pill).clickable(onClick = onOpenSync)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Radio, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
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
                    shape = DesktopRadii.pill,
                    color = if (jamRole != SyncJamRole.NONE) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(
                        1.dp,
                        if (jamRole != SyncJamRole.NONE) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.clip(DesktopRadii.pill).clickable {
                        scope.launch {
                            when (jamRole) {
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
                            tint = if (jamRole != SyncJamRole.NONE) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when (jamRole) {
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
                if (jamRole == SyncJamRole.LISTENER || (activeJam != null && jamRole == SyncJamRole.NONE)) {
                    Surface(
                        shape = DesktopRadii.pill,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier.clip(DesktopRadii.pill).clickable {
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

                if (jamRole == SyncJamRole.HOST && syncState.jamMissingOnPeers.isNotEmpty()) {
                    Surface(
                        shape = DesktopRadii.pill,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        modifier = Modifier.clip(DesktopRadii.pill).clickable {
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
                } else if (jamRole == SyncJamRole.HOST && syncState.jamNextMissingOnPeers.isNotEmpty()) {
                    Surface(
                        shape = DesktopRadii.pill,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        modifier = Modifier.clip(DesktopRadii.pill).clickable {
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
                        shape = DesktopRadii.pill,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = nextQueueMissingPeers.joinToString { "${it.second}: ${strings.notOnPeerBadge(it.first)}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                } else if (jamRole == SyncJamRole.LISTENER && syncState.jamMissingQueueTracks.isNotEmpty()) {
                    val nextMissing = syncState.jamMissingQueueTracks.first()
                    Surface(
                        shape = DesktopRadii.pill,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                        modifier = Modifier.clip(DesktopRadii.pill).clickable {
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
                DesktopTooltip(text = strings.editTagsTitle) {
                    IconButton(
                        onClick = onOpenTagEditor,
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(DesktopOverlayPalette.controlFill)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = strings.editTagsTitle, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
            DesktopTooltip(text = strings.floatingMiniPlayer) {
                IconButton(
                    onClick = onToggleFloatingWindow,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(DesktopOverlayPalette.controlFill)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureInPictureAlt,
                        contentDescription = strings.floatingMiniPlayer,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            DesktopTooltip(text = if (isAmbientMode) strings.exitAmbientMode else strings.ambientModeLabel) {
                IconButton(
                    onClick = onToggleAmbientMode,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(
                        if (isAmbientMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) else DesktopOverlayPalette.controlFill
                    )
                ) {
                    Icon(
                        imageVector = if (isAmbientMode) Icons.Filled.CloseFullscreen else Icons.Filled.AutoAwesome,
                        contentDescription = if (isAmbientMode) strings.exitAmbientMode else strings.ambientModeLabel,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            DesktopTooltip(text = "${strings.close} (Esc)") {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(DesktopOverlayPalette.controlFill)
                        .testTag("close_full_player_btn")
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = strings.close, tint = Color.White)
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))
}
