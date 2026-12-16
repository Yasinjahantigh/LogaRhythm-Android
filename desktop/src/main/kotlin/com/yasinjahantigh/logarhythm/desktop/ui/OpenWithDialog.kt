package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings

/**
 * Small confirmation shown when Windows hands a file to LogaRhythm, so the whole library window
 * does not jump in front of whatever the user was doing before they pick an action.
 */
@Composable
fun OpenWithDialogContent(
    fileName: String,
    trackTitle: String?,
    trackArtist: String?,
    isLoading: Boolean,
    failed: Boolean,
    canAddToLibrary: Boolean,
    onPlay: () -> Unit,
    onAddToLibrary: () -> Unit,
    onCancel: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Text(
                text = strings.openWithTitle,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))

            when {
                failed -> Text(
                    text = strings.cannotPlayFile,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )

                isLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp))
                    Text(
                        text = strings.preparingFile,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }

                else -> Column {
                    Text(
                        text = trackTitle ?: fileName,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!trackArtist.isNullOrBlank()) {
                        Text(
                            text = trackArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.openWithHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCancel) {
                    Text(strings.cancel)
                }
                if (!failed && !isLoading && canAddToLibrary) {
                    TextButton(onClick = onAddToLibrary) {
                        Text(strings.addToLibrary)
                    }
                }
                if (!failed && !isLoading) {
                    Button(onClick = onPlay, modifier = Modifier.padding(start = 6.dp)) {
                        Text(strings.play)
                    }
                }
            }
        }
    }
}