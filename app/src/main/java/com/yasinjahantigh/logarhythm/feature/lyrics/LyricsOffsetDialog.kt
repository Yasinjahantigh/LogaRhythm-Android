package com.yasinjahantigh.logarhythm.feature.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R

/**
 * Lyrics offset adjustment dialog extracted from LyricsView.kt.
 */
@Composable
fun LyricsOffsetDialog(
    viewModel: com.yasinjahantigh.logarhythm.feature.lyrics.LyricsViewModel,
    offsetMs: Long,
    showOffsetDialog: Boolean,
    setShowOffsetDialog: (Boolean) -> Unit,
    isTapToSyncMode: Boolean,
    setIsTapToSyncMode: (Boolean) -> Unit,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier
) {
    if (!showOffsetDialog) return

    AlertDialog(
        onDismissRequest = { setShowOffsetDialog(false) },
        title = { Text(stringResource(R.string.lyrics_offset_title)) },
        text = {
            Column(
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = java.lang.String.format(java.util.Locale.ROOT, "%+.2f s", offsetMs / 1000f),
                    style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.lyrics_offset_hint),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.nudgeOffset(-100L) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.lyrics_offset_fine_back))
                    }
                    FilledTonalButton(
                        onClick = { viewModel.nudgeOffset(100L) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.lyrics_offset_fine))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.nudgeOffset(-500L) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.lyrics_offset_later))
                    }
                    FilledTonalButton(
                        onClick = { viewModel.nudgeOffset(500L) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.lyrics_offset_earlier))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.nudgeOffset(-1000L) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.lyrics_offset_1s_back))
                    }
                    FilledTonalButton(
                        onClick = { viewModel.nudgeOffset(1000L) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.lyrics_offset_1s))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        setShowOffsetDialog(false)
                        setIsTapToSyncMode(true)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.lyrics_tap_to_sync))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { setShowOffsetDialog(false) }) {
                Text(stringResource(R.string.btn_close))
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.resetOffset() }) {
                Text(stringResource(R.string.lyrics_offset_reset))
            }
        }
    )
}
