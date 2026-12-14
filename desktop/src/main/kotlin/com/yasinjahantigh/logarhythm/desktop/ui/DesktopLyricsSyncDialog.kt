package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncPrompt

@Composable
fun DesktopLyricsSyncDialog(
    strings: DesktopStrings,
    prompt: LyricsSyncPrompt,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onNeverShowAgain: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.AutoFixHigh, contentDescription = null) },
        title = { Text(strings.lyricsSyncPromptTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(prompt.trackTitle, style = MaterialTheme.typography.titleSmall)
                Text(strings.lyricsSyncPromptMessage)
                if (!prompt.isModelAvailable) {
                    Text(
                        strings.lyricsSyncPromptDownloadNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onNeverShowAgain,
                    modifier = Modifier.testTag("desktop_lyrics_sync_prompt_never")
                ) {
                    Text(strings.lyricsSyncPromptNever)
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.testTag("desktop_lyrics_sync_prompt_confirm")) {
                Text(
                    if (prompt.isModelAvailable) strings.lyricsSyncPromptConfirmSync
                    else strings.lyricsSyncPromptConfirmDownload
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.lyricsSyncPromptLater) }
        },
        modifier = Modifier.testTag("desktop_lyrics_sync_prompt_dialog")
    )
}
