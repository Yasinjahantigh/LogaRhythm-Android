package com.yasinjahantigh.logarhythm.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.outlined.Devices
import com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.yasinjahantigh.logarhythm.playback.AudioOutputDevice
import com.yasinjahantigh.logarhythm.playback.AudioOutputKind
import com.yasinjahantigh.logarhythm.playback.AudioOutputState

internal fun AudioOutputKind.icon(): ImageVector = when (this) {
    AudioOutputKind.BLUETOOTH -> Icons.Filled.BluetoothAudio
    AudioOutputKind.WIRED -> Icons.Filled.Headphones
    AudioOutputKind.USB -> Icons.Filled.Usb
    AudioOutputKind.SPEAKER -> Icons.Filled.PhoneAndroid
}

@Composable
internal fun AudioOutputDevice.displayName(): String =
    name.takeIf { it.isNotBlank() } ?: when (kind) {
        AudioOutputKind.SPEAKER -> stringResource(R.string.audio_output_speaker)
        AudioOutputKind.WIRED -> stringResource(R.string.audio_output_wired)
        AudioOutputKind.USB -> stringResource(R.string.audio_output_usb)
        AudioOutputKind.BLUETOOTH -> stringResource(R.string.audio_output_bluetooth)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioOutputPickerSheet(
    state: AudioOutputState,
    onRefresh: () -> Unit,
    onSelectDevice: (AudioOutputDevice) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenSystemSwitcher: () -> Unit,
    onDismiss: () -> Unit,
    roomDevices: List<SyncDeviceSnapshot> = emptyList(),
    selfDeviceId: String = "",
    isPaired: Boolean = false,
    connectionState: SyncConnectionState = SyncConnectionState.UNPAIRED,
    controlledRemoteDeviceId: String? = null,
    onSelectRemoteDevice: (String?) -> Unit = {},
    onManageDevices: (() -> Unit)? = null
) {
    LaunchedEffect(Unit) { onRefresh() }

    var localVolume by remember(state.volumeFraction) { mutableFloatStateOf(state.volumeFraction) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("audio_output_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = state.activeKind.icon(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.audio_output_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.audio_output_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            state.devices.forEach { device ->
                val containerColor = if (device.isActive) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val contentColor = if (device.isActive) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = containerColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectDevice(device) }
                        .testTag("audio_output_device_${device.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = device.kind.icon(),
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.displayName(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val kindLabel = when (device.kind) {
                                AudioOutputKind.SPEAKER -> stringResource(R.string.audio_output_speaker)
                                AudioOutputKind.WIRED -> stringResource(R.string.audio_output_wired)
                                AudioOutputKind.USB -> stringResource(R.string.audio_output_usb)
                                AudioOutputKind.BLUETOOTH -> stringResource(R.string.audio_output_bluetooth)
                            }
                            if (device.name.isNotBlank() && !device.name.equals(kindLabel, ignoreCase = true)) {
                                Text(
                                    text = kindLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = contentColor.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (device.isActive) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.audio_output_active_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Quick media volume control
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = stringResource(R.string.audio_output_volume_label),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Slider(
                    value = localVolume,
                    onValueChange = {
                        localVolume = it
                        onVolumeChange(it)
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audio_output_volume_slider")
                )
            }

            // Native Android System Output Switcher button (reliable for A2DP/Bluetooth/Speaker switching)
            FilledTonalButton(
                onClick = onOpenSystemSwitcher,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .testTag("audio_output_system_switcher_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SpeakerGroup,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.audio_output_system_switcher))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.sync_tab_devices),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                ConnectionPill(connectionState)
            }

            if (!isPaired) {
                Text(
                    text = stringResource(R.string.player_devices_not_paired),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                if (roomDevices.none { it.deviceId != selfDeviceId }) {
                    Text(
                        text = stringResource(R.string.player_devices_no_peers),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (controlledRemoteDeviceId != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectRemoteDevice(null)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.sync_back_to_this_phone), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                roomDevices.forEach { device ->
                    val isSelf = device.deviceId == selfDeviceId
                    SyncDeviceRow(
                        device = device,
                        isSelf = isSelf,
                        isSelected = !isSelf && controlledRemoteDeviceId == device.deviceId,
                        onClick = if (isSelf || device.listeningState == null) null else {
                            {
                                onSelectRemoteDevice(device.deviceId)
                                onDismiss()
                            }
                        }
                    )
                }
            }

            if (onManageDevices != null) {
                FilledTonalButton(
                    onClick = onManageDevices,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_output_manage_devices_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Devices,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.player_devices_manage))
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ConnectionPill(state: SyncConnectionState) {
    val labelRes = when (state) {
        SyncConnectionState.CONNECTED -> R.string.sync_conn_connected
        SyncConnectionState.CONNECTING -> R.string.sync_conn_connecting
        SyncConnectionState.DEGRADED -> R.string.sync_conn_degraded
        SyncConnectionState.DISCONNECTED -> R.string.sync_conn_disconnected
        SyncConnectionState.UNPAIRED -> R.string.sync_conn_unpaired
    }
    val tint = when (state) {
        SyncConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary
        SyncConnectionState.CONNECTING, SyncConnectionState.DEGRADED -> MaterialTheme.colorScheme.tertiary
        SyncConnectionState.DISCONNECTED, SyncConnectionState.UNPAIRED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(shape = CircleShape, color = tint.copy(alpha = 0.12f)) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(tint, CircleShape)
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}

@Composable
private fun SyncDeviceRow(
    device: SyncDeviceSnapshot,
    isSelf: Boolean,
    isSelected: Boolean,
    onClick: (() -> Unit)?
) {
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        isSelf -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val name = if (isSelf) {
        stringResource(R.string.sync_device_you_suffix, device.deviceName)
    } else {
        device.deviceName
    }
    val clickModifier = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .then(clickModifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (device.platform.isDesktop) Icons.Filled.Laptop else Icons.Filled.PhoneAndroid,
                contentDescription = null,
                tint = when {
                    isSelected -> MaterialTheme.colorScheme.tertiary
                    isSelf -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                device.listeningState?.let { ls ->
                    Text(
                        text = "${ls.title} · ${ls.artist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
