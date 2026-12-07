package com.yasinjahantigh.logarhythm.feature.sync

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.sync.QrCodeUtils
import com.yasinjahantigh.logarhythm.domain.sync.SyncPairingPayload
import kotlinx.coroutines.delay

@Composable
fun SyncQrInviteDialog(
    pairCode: String?,
    expiresAtMs: Long,
    customBaseUrl: String?,
    isBusy: Boolean,
    onRefreshCode: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(expiresAtMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val remainingSec = ((expiresAtMs - nowMs) / 1_000L).coerceAtLeast(0L)
    val isExpired = pairCode.isNullOrBlank() || (expiresAtMs > 0L && remainingSec == 0L)
    val qrUri = remember(pairCode, customBaseUrl) {
        pairCode?.let { SyncPairingPayload.buildQrUri(it, customBaseUrl) }
    }
    val qrBitmap = remember(qrUri) {
        qrUri?.let { QrCodeUtils.generateQrBitmap(it, sizePx = 560) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.sync_qr_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.sync_qr_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    tonalElevation = 2.dp,
                    modifier = Modifier.size(220.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                        when {
                            isBusy -> CircularProgressIndicator()
                            !isExpired && qrBitmap != null -> {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.sync_qr_image_cd),
                                    modifier = Modifier.size(196.dp)
                                )
                            }
                            else -> {
                                Text(
                                    text = stringResource(R.string.sync_qr_expired),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.Black,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                if (!pairCode.isNullOrBlank() && !isExpired) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = SyncPairingPayload.formatCode(pairCode),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 2.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            val mins = remainingSec / 60
                            val secs = remainingSec % 60
                            Text(
                                text = stringResource(
                                    R.string.sync_qr_expires_in,
                                    String.format("%d:%02d", mins, secs)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("LogaRhythm Sync Code", SyncPairingPayload.formatCode(pairCode))
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_copy_code_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sync_copy_code))
                        }

                        FilledTonalButton(
                            onClick = {
                                val shareText = context.getString(
                                    R.string.sync_share_invite_message,
                                    SyncPairingPayload.formatCode(pairCode),
                                    qrUri.orEmpty()
                                )
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, context.getString(R.string.sync_share_invite)))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sync_share_invite_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sync_share_invite))
                        }
                    }
                } else {
                    Button(
                        onClick = onRefreshCode,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_regenerate_code_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.sync_generate_new_code))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("sync_qr_done_button")) {
                Text(stringResource(R.string.done))
            }
        },
        dismissButton = {
            if (!isExpired) {
                TextButton(
                    onClick = onRefreshCode,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("sync_qr_refresh_button")
                ) {
                    Text(stringResource(R.string.sync_generate_new_code))
                }
            }
        }
    )
}

@Composable
fun JoinSyncCodeDialog(
    initialValue: String = "",
    isBusy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember(initialValue) { mutableStateOf(initialValue) }
    val parsed = remember(input) { SyncPairingPayload.parse(input) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.sync_join_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.sync_join_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.sync_join_code_label)) },
                    placeholder = { Text("ABCD-1234") },
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_join_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(input) },
                enabled = parsed != null && !isBusy,
                modifier = Modifier.testTag("sync_join_confirm_button")
            ) {
                Text(stringResource(R.string.sync_join_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("sync_join_cancel_button")) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun ConfirmIncomingSyncLinkDialog(
    payload: SyncPairingPayload,
    isBusy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val label = payload.code ?: payload.roomId?.take(8)?.uppercase().orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.sync_incoming_link_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.sync_incoming_link_body, label),
                    style = MaterialTheme.typography.bodyMedium
                )
                val payloadBaseUrl = payload.baseUrl
                if (!payloadBaseUrl.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.sync_incoming_custom_server, payloadBaseUrl),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isBusy,
                modifier = Modifier.testTag("sync_incoming_join_button")
            ) {
                Text(stringResource(R.string.sync_join_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("sync_incoming_cancel_button")) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun LeaveSyncRoomDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.sync_leave_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = stringResource(R.string.sync_leave_dialog_body),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("sync_leave_confirm_button")
            ) {
                Text(stringResource(R.string.sync_leave_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("sync_leave_cancel_button")) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun CustomSyncServerDialog(
    currentUrl: String?,
    defaultUrl: String,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember(currentUrl) { mutableStateOf(currentUrl.orEmpty()) }
    val trimmed = value.trim().trimEnd('/')
    val isValid = trimmed.isEmpty() || (trimmed.startsWith("https://") && trimmed.length <= 200)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.sync_custom_server_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.sync_custom_server_hint, defaultUrl),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    isError = !isValid,
                    label = { Text(stringResource(R.string.sync_custom_server_label)) },
                    placeholder = { Text("https://your-worker.workers.dev") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_custom_server_input")
                )
                if (!isValid) {
                    Text(
                        text = stringResource(R.string.sync_custom_server_https_error),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(trimmed.ifBlank { null }) },
                enabled = isValid,
                modifier = Modifier.testTag("sync_custom_server_save_button")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            Row {
                if (!currentUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onSave(null) },
                        modifier = Modifier.testTag("sync_custom_server_reset_button")
                    ) {
                        Text(stringResource(R.string.sync_reset))
                    }
                    Spacer(Modifier.width(6.dp))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
