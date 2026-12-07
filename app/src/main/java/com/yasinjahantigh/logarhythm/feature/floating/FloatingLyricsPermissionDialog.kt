package com.yasinjahantigh.logarhythm.feature.floating

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.yasinjahantigh.logarhythm.R

/**
 * Reusable Compose controller for toggling Floating Orb & Frameless Lyrics mode.
 * Handles checking SYSTEM_ALERT_WINDOW, displaying a friendly permission dialog when missing,
 * launching Android's overlay settings, and automatically starting the overlay upon return.
 */
@Composable
fun rememberFloatingModeController(
    isFloatingActive: Boolean,
    onToggleFloating: () -> Boolean,
    onStartFloating: () -> Boolean
): () -> Unit {
    val context = LocalContext.current
    var showPermissionDialog by remember { mutableStateOf(false) }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(context)) {
            if (onStartFloating()) {
                Toast.makeText(
                    context,
                    context.getString(R.string.floating_lyrics_started_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    if (showPermissionDialog) {
        FloatingOverlayPermissionDialog(
            onOpenSettings = {
                showPermissionDialog = false
                launchOverlayPermissionSettings(context, overlayPermissionLauncher)
            },
            onDismiss = { showPermissionDialog = false }
        )
    }

    return {
        if (isFloatingActive) {
            onToggleFloating()
            Toast.makeText(
                context,
                context.getString(R.string.floating_lyrics_stopped_toast),
                Toast.LENGTH_SHORT
            ).show()
        } else if (Settings.canDrawOverlays(context)) {
            if (onStartFloating()) {
                Toast.makeText(
                    context,
                    context.getString(R.string.floating_lyrics_started_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            showPermissionDialog = true
        }
    }
}

@Composable
fun FloatingOverlayPermissionDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Lyrics,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.floating_lyrics_permission_title)) },
        text = { Text(stringResource(R.string.floating_lyrics_permission_desc)) },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("floating_permission_grant_button")
            ) {
                Text(stringResource(R.string.floating_lyrics_permission_grant))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("floating_permission_cancel_button")
            ) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}

private fun launchOverlayPermissionSettings(
    context: Context,
    launcher: ManagedActivityResultLauncher<Intent, ActivityResult>
) {
    val candidates = listOf(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )
    for (intent in candidates) {
        val launched = runCatching {
            launcher.launch(intent)
            true
        }.getOrDefault(false)
        if (launched) return
    }
    Toast.makeText(
        context,
        context.getString(R.string.floating_lyrics_permission_title),
        Toast.LENGTH_SHORT
    ).show()
}
