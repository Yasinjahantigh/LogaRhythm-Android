package com.yasinjahantigh.logarhythm.feature.sync

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession

/**
 * Compact live banner shown on HomeScreen when a paired partner or second device
 * is actively listening to a track or hosting a Live Jam session.
 */
@Composable
fun PartnerListeningBanner(
    peer: PeerListeningItem?,
    activeJam: SyncJamSession? = null,
    jamRole: SyncJamRole = SyncJamRole.NONE,
    onListenAlong: () -> Unit,
    onHandoff: () -> Unit = onListenAlong,
    onRemoteCommand: (String) -> Unit = {},
    onOpenRemotePlayer: (() -> Unit)? = null,
    onJoinJam: () -> Unit = {},
    onOpenSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isJam = activeJam != null
    val title = activeJam?.track?.title ?: peer?.listening?.title ?: return
    val artist = activeJam?.track?.artist ?: peer?.listening?.artist.orEmpty()
    val accent = if (isJam) cs.tertiary else cs.primary
    val container = if (isJam) cs.tertiaryContainer.copy(alpha = 0.45f) else cs.primaryContainer.copy(alpha = 0.45f)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                if (!isJam && peer != null) (onOpenRemotePlayer ?: onOpenSync)() else onOpenSync()
            }
            .testTag("home_partner_listening_banner")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isJam -> Icons.Rounded.GraphicEq
                            peer?.platform?.isDesktop == true -> Icons.Rounded.Laptop
                            else -> Icons.Rounded.Smartphone
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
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
                                .background(
                                    if (activeJam?.isPlaying == true || peer?.listening?.isPlaying == true) accent else cs.outline
                                )
                        )
                        Text(
                            text = when {
                                isJam && jamRole == SyncJamRole.HOST -> stringResource(R.string.sync_jam_banner_hosting)
                                isJam && jamRole == SyncJamRole.LISTENER ->
                                    stringResource(R.string.sync_jam_banner_synced, activeJam!!.hostDeviceName)
                                isJam -> stringResource(R.string.sync_jam_partner_live, activeJam!!.hostDeviceName)
                                peer?.listening?.isPlaying == true ->
                                    stringResource(R.string.sync_peer_listening_now, peer.deviceName)
                                else -> stringResource(R.string.sync_peer_paused, peer?.deviceName.orEmpty())
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (artist.isNotBlank()) {
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FilledTonalButton(
                    onClick = when {
                        isJam && jamRole == SyncJamRole.NONE -> onJoinJam
                        isJam -> onOpenSync
                        peer?.matchedLocalTrackId != null -> onHandoff
                        else -> onOpenSync
                    },
                    modifier = Modifier.testTag("home_partner_listen_along_button")
                ) {
                    Icon(
                        imageVector = when {
                            isJam && jamRole == SyncJamRole.NONE -> Icons.Rounded.GraphicEq
                            !isJam && peer?.matchedLocalTrackId != null -> Icons.Rounded.SwapHoriz
                            else -> Icons.Rounded.Headphones
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(
                            when {
                                isJam && jamRole == SyncJamRole.NONE -> R.string.sync_jam_join
                                isJam -> R.string.sync_open_short
                                peer?.matchedLocalTrackId != null -> R.string.sync_handoff_continue_here
                                else -> R.string.sync_open_short
                            }
                        ),
                        maxLines = 1
                    )
                }
            }

            if (!isJam && peer != null) {
                HorizontalDivider(color = accent.copy(alpha = 0.14f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    IconButton(onClick = { onRemoteCommand("previous") }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = accent)
                    }
                    IconButton(
                        onClick = { onRemoteCommand(if (peer.listening.isPlaying) "pause" else "play") }
                    ) {
                        Icon(
                            imageVector = if (peer.listening.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = accent
                        )
                    }
                    IconButton(onClick = { onRemoteCommand("next") }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = accent)
                    }
                    Spacer(Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = onOpenRemotePlayer ?: onOpenSync) {
                        Text(stringResource(R.string.sync_open_remote_player), maxLines = 1)
                    }
                }
            }
        }
    }
}
