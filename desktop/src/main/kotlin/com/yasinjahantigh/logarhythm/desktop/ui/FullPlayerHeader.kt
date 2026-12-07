package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettings
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FullPlayerHeader(
    container: DesktopAppContainer,
    strings: DesktopStrings,
    scope: () -> CoroutineScope,
    isRemoteConnect: Boolean,
    controlledRemotePeer: SyncDeviceSnapshot?,
    remotePeers: List<SyncDeviceSnapshot>,
    localTrack: Track?,
    onSelectRemotePeer: (String?) -> Unit,
    onHandoffFromPeer: (SyncDeviceSnapshot) -> Unit,
    onOpenSync: () -> Unit,
    onDismiss: () -> Unit,
    showTagEditor: Boolean,
    setShowTagEditor: (Boolean) -> Unit,
    isAmbientMode: Boolean,
    setIsAmbientMode: (Boolean) -> Unit,
    settings: DesktopSettings,
    jamRole: SyncJamRole,
    jamMissingOnPeers: List<String>,
    activeJam: SyncJamSession?,
    queue: List<Track>,
    currentIndex: Int,
    peersList: List<SyncDeviceSnapshot>,
    nextQueueMissingPeers: List<Pair<String, String>>,
    isPaired: Boolean,
) {
    val localScope = scope()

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
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.align(Alignment.CenterVertically)
            )

            // Device Connect Quick Switcher Pill (This PC vs Remote Peer)
            if (remotePeers.isNotEmpty() || isRemoteConnect) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isRemoteConnect) androidx.compose.material3.MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.1f),
                    border = BorderStroke(
                        1.dp,
                        if (isRemoteConnect) androidx.compose.material3.MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.15f)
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
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            if (isRemoteConnect && controlledRemotePeer != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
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
                        Text(strings.continueHere, style = androidx.compose.material3.MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Color.White)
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
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (!isPaired) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.12f),
                    border = BorderStroke(
                        1.dp,
                        androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                        localScope.launch {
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
                            tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = strings.startLiveJam,
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }
            } else if (!isRemoteConnect) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (jamRole != SyncJamRole.NONE) {
                        androidx.compose.material3.MaterialTheme.colorScheme.tertiary.copy(alpha = 0.24f)
                    } else {
                        Color.White.copy(alpha = 0.08f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (jamRole != SyncJamRole.NONE) androidx.compose.material3.MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                        else Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                        localScope.launch {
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
                            tint = if (jamRole != SyncJamRole.NONE) androidx.compose.material3.MaterialTheme.colorScheme.tertiary else androidx.compose.material3.MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when (jamRole) {
                                SyncJamRole.HOST -> strings.stopLiveJam
                                SyncJamRole.LISTENER -> strings.takeDjControl
                                SyncJamRole.NONE -> strings.startLiveJam
                            },
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
                if (jamRole == SyncJamRole.LISTENER || (activeJam != null && jamRole == SyncJamRole.NONE)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                            localScope.launch { container.syncManager.stopLiveJam() }
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Stop, null, tint = androidx.compose.material3.MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                            Text(strings.stopLiveJam, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
                if (jamRole != SyncJamRole.NONE && jamMissingOnPeers.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                            localScope.launch { container.syncManager.skipJamToSharedTrack() }
                        }
                    ) {
                        Text(
                            text = "${strings.missingOnPeersWarning(jamMissingOnPeers.joinToString())} • ${strings.skipToSharedTrack}",
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                } else if (nextQueueMissingPeers.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = nextQueueMissingPeers.joinToString { "${it.second}: ${strings.notOnPeerBadge(it.first)}" },
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = Color.White,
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
                    onClick = { setShowTagEditor(true) },
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.09f))
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = strings.editTagsTitle, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            IconButton(
                onClick = { setIsAmbientMode(!isAmbientMode) },
                modifier = Modifier.size(40.dp).clip(CircleShape).background(
                    if (isAmbientMode) androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.09f)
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
}
