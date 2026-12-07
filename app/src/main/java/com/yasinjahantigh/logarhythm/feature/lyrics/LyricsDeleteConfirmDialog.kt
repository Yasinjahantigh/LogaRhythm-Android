package com.yasinjahantigh.logarhythm.feature.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEdit
import com.yasinjahantigh.logarhythm.domain.model.Track

/**
 * Delete lyrics confirmation dialog extracted from LyricsView.kt.
 */
@Composable
fun LyricsDeleteConfirmDialog(
    viewModel: com.yasinjahantigh.logarhythm.feature.lyrics.LyricsViewModel,
    showDeleteConfirmDialog: Boolean,
    setShowDeleteConfirmDialog: (Boolean) -> Unit,
    trackForLyricsDeletion: Track?,
    setTrackForLyricsDeletion: (Track?) -> Unit,
    mediaStoreConsentWrite: (Track, () -> Unit, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!showDeleteConfirmDialog || trackForLyricsDeletion == null) return

    val doomed = trackForLyricsDeletion!!
    AlertDialog(
        onDismissRequest = {
            setShowDeleteConfirmDialog(false)
            setTrackForLyricsDeletion(null)
        },
        title = { Text(text = stringResource(R.string.dialog_delete_lyrics_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.dialog_delete_lyrics_confirm, doomed.title),
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = {
                        setShowDeleteConfirmDialog(false)
                        setTrackForLyricsDeletion(null)
                        viewModel.deleteLyrics(doomed, removeFromFile = false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().testTag("lyrics_delete_in_app_button")
                ) {
                    Text(text = stringResource(R.string.lyrics_remove_in_app))
                }
                Text(
                    text = stringResource(R.string.lyrics_remove_in_app_hint),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        setShowDeleteConfirmDialog(false)
                        setTrackForLyricsDeletion(null)
                        mediaStoreConsentWrite(
                            doomed,
                            { viewModel.deleteLyrics(doomed, removeFromFile = true) },
                            { viewModel.deleteLyrics(doomed, removeFromFile = false) }
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("lyrics_delete_everywhere_button")
                ) {
                    Text(text = stringResource(R.string.lyrics_remove_everywhere))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = {
                    setShowDeleteConfirmDialog(false)
                    setTrackForLyricsDeletion(null)
                }
            ) {
                Text(text = stringResource(R.string.btn_cancel))
            }
        }
    )
}
