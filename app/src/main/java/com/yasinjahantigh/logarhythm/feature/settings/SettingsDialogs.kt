package com.yasinjahantigh.logarhythm.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R

@Composable
fun SingleChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelectKey: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                options.forEach { (key, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectKey(key)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = (key == selectedKey),
                            onClick = {
                                onSelectKey(key)
                                onDismiss()
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}

@Composable
fun ExcludedFoldersDialog(
    allFolders: List<String>,
    excludedFolders: Set<String>,
    onToggleFolder: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    whitelistMode: Boolean = false,
    whitelistedFolders: Set<String> = emptySet(),
    onSetWhitelistMode: (Boolean) -> Unit = {},
    onToggleWhitelistFolder: (String) -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.settings_excluded_folders_dialog_title), style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (whitelistMode) {
                        stringResource(R.string.settings_whitelist_folders_desc, whitelistedFolders.size)
                    } else {
                        stringResource(R.string.settings_excluded_folders_desc, excludedFolders.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_folder_whitelist_mode),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.Switch(
                        checked = whitelistMode,
                        onCheckedChange = onSetWhitelistMode
                    )
                }
                if (!whitelistMode) {
                    var showClearExcludedConfirm by remember { mutableStateOf(false) }
                    if (showClearExcludedConfirm) {
                        AlertDialog(
                            onDismissRequest = { showClearExcludedConfirm = false },
                            title = { Text(stringResource(R.string.settings_clear_excluded_confirm_title)) },
                            text = { Text(stringResource(R.string.settings_clear_excluded_confirm_msg)) },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showClearExcludedConfirm = false
                                        onClearAll()
                                    }
                                ) { Text(stringResource(R.string.settings_clear_all_exclusions)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { showClearExcludedConfirm = false }) {
                                    Text(stringResource(R.string.cancel))
                                }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onResetDefaults) {
                            Text(stringResource(R.string.settings_reset_excluded_folders), style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(onClick = { showClearExcludedConfirm = true }) {
                            Text(stringResource(R.string.settings_clear_all_exclusions), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (allFolders.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_no_folders_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                        items(allFolders, key = { it }) { folder ->
                            val isChecked = if (whitelistMode) whitelistedFolders.contains(folder) else excludedFolders.contains(folder)
                            val toggleAction = {
                                if (whitelistMode) onToggleWhitelistFolder(folder) else onToggleFolder(folder)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = toggleAction)
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(
                                            when {
                                                whitelistMode && isChecked -> R.string.settings_folder_included_badge
                                                whitelistMode -> R.string.settings_folder_excluded_badge
                                                isChecked -> R.string.settings_folder_excluded_badge
                                                else -> R.string.settings_folder_visible_badge
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            whitelistMode && isChecked -> MaterialTheme.colorScheme.primary
                                            !whitelistMode && !isChecked -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.error
                                        }
                                    )
                                }
                                androidx.compose.material3.OutlinedButton(onClick = toggleAction) {
                                    Text(
                                        text = stringResource(
                                            when {
                                                whitelistMode && isChecked -> R.string.settings_folder_action_hide
                                                whitelistMode -> R.string.settings_folder_action_show
                                                isChecked -> R.string.settings_folder_action_show
                                                else -> R.string.settings_folder_action_hide
                                            }
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_close))
            }
        }
    )
}

@androidx.compose.runtime.Composable
fun SeparatorsDialog(
    current: List<String>,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(com.yasinjahantigh.logarhythm.domain.library.ArtistSplitter.serializeSeparators(current))
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.settings_separators_title)) },
        text = {
            androidx.compose.foundation.layout.Column {
                androidx.compose.material3.Text(
                    androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.settings_separators_hint),
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
                androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(8.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 4,
                    maxLines = 8,
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onSave(text); onDismiss() }) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.btn_save))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { onReset(); onDismiss() }) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.settings_reset_default))
            }
        }
    )
}

@androidx.compose.runtime.Composable
fun NeverSplitDialog(
    current: Set<String>,
    onSave: (Set<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(current.sorted().joinToString("\n"))
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.settings_never_split_title)) },
        text = {
            androidx.compose.foundation.layout.Column {
                androidx.compose.material3.Text(
                    androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.settings_never_split_hint),
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
                androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(8.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 3,
                    maxLines = 8,
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                onSave(
                    text.split('\n')
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .toSet()
                )
                onDismiss()
            }) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.btn_save))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { onReset(); onDismiss() }) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.settings_reset_default))
            }
        }
    )
}

@androidx.compose.runtime.Composable
fun HiddenLyricsDialog(
    tracks: List<com.yasinjahantigh.logarhythm.domain.model.Track>,
    onRestore: (String) -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.settings_hidden_lyrics_title)) },
        text = {
            if (tracks.isEmpty()) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.settings_hidden_lyrics_empty))
            } else {
                androidx.compose.foundation.lazy.LazyColumn(modifier = androidx.compose.ui.Modifier.heightIn(max = 360.dp)) {
                    items(tracks, key = { it.id }) { track ->
                        androidx.compose.foundation.layout.Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                        ) {
                            androidx.compose.foundation.layout.Column(modifier = androidx.compose.ui.Modifier.weight(1f)) {
                                androidx.compose.material3.Text(track.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                androidx.compose.material3.Text(
                                    track.artist,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            androidx.compose.material3.TextButton(onClick = { onRestore(track.id) }) {
                                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.lyrics_restore))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.yasinjahantigh.logarhythm.R.string.btn_close))
            }
        }
    )
}

@Composable
fun HiddenTracksDialog(
    tracks: List<com.yasinjahantigh.logarhythm.domain.model.Track>,
    onRestore: (String) -> Unit,
    onRestoreAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.settings_hidden_tracks_title), style = MaterialTheme.typography.titleLarge)
                if (tracks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_hidden_tracks_desc, tracks.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            if (tracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_hidden_tracks_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onRestoreAll) {
                            Text(stringResource(R.string.btn_restore_all))
                        }
                    }
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                        items(tracks, key = { it.id }) { track ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = "${track.artist} • ${com.yasinjahantigh.logarhythm.core.utils.TimeUtils.formatDuration(track.durationMs)}",
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onRestore(track.id) }) {
                                    Text(stringResource(R.string.btn_restore))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_close))
            }
        }
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initialValue: String,
    label: String,
    placeholder: String,
    isValid: (String) -> Boolean,
    invalidMessage: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    val valid = value.isBlank() || isValid(value)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                isError = !valid,
                label = { Text(label) },
                placeholder = { Text(placeholder) },
                supportingText = if (!valid) {
                    { Text(invalidMessage) }
                } else null,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(value.trim()) }) {
                Text(stringResource(R.string.btn_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) }
        }
    )
}

@Composable
fun LyricsTestDialog(
    results: List<com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceTestResult>,
    isTesting: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lyrics_test_results_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            when {
                isTesting -> Text(
                    text = stringResource(R.string.lyrics_test_running),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                results.isEmpty() -> Text(
                    text = stringResource(R.string.lyrics_test_no_sources),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    results.forEach { result ->
                        val status = when (result.status) {
                            com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus.OK -> stringResource(R.string.lyrics_test_ok)
                            com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus.EMPTY -> stringResource(R.string.lyrics_test_empty)
                            com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus.BLOCKED -> stringResource(R.string.lyrics_test_blocked)
                            com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus.TIMEOUT -> stringResource(R.string.lyrics_test_timeout)
                            com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus.ERROR -> stringResource(R.string.lyrics_test_error)
                        }
                        val color = when (result.status) {
                            com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus.OK -> MaterialTheme.colorScheme.primary
                            com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus.EMPTY -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.error
                        }
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(result.displayName, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = stringResource(
                                        R.string.lyrics_test_latency,
                                        result.latencyMs.toInt(),
                                        result.candidateCount
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(status, color = color, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.lyrics_test_close))
            }
        }
    )
}
