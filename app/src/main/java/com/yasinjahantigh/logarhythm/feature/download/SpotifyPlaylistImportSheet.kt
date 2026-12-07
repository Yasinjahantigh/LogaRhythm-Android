package com.yasinjahantigh.logarhythm.feature.download

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.core.utils.TimeUtils
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyImportErrorKind
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage

/**
 * Bottom sheet for importing a public Spotify playlist or album link,
 * detecting tracks already on the device, letting the user select all or specific tracks,
 * and optionally creating a matching local LogaRhythm playlist automatically.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyPlaylistImportSheet(
    state: DownloadViewModel.SpotifyImportUiState,
    onLinkChange: (String) -> Unit,
    onLoad: () -> Unit,
    onConfirmDownload: (Set<Int>, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current

    val playlist = state.playlist
    var selectedIndices by remember(playlist?.id) {
        mutableStateOf(
            if (playlist == null) emptySet()
            else playlist.tracks.indices.filterNot { idx ->
                state.ownedTrackIds.containsKey(playlist.tracks[idx].id)
            }.toSet()
        )
    }
    var createLocalPlaylist by remember(playlist?.id) { mutableStateOf(true) }

    LaunchedEffect(playlist?.id, state.ownedTrackIds) {
        if (playlist != null) {
            selectedIndices = playlist.tracks.indices.filterNot { idx ->
                state.ownedTrackIds.containsKey(playlist.tracks[idx].id)
            }.toSet()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("spotify_import_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(8.dp).size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.spotify_import_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.spotify_import_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Link input + Paste + Load
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.linkInput,
                    onValueChange = onLinkChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("spotify_link_input"),
                    placeholder = { Text(stringResource(R.string.spotify_import_link_hint), maxLines = 1) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotBlank()) {
                                    onLinkChange(pasted)
                                }
                            },
                            modifier = Modifier.testTag("spotify_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = stringResource(R.string.spotify_import_paste)
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = { focusManager.clearFocus(); onLoad() }
                    )
                )
                Button(
                    onClick = { focusManager.clearFocus(); onLoad() },
                    enabled = !state.loading && state.linkInput.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("spotify_load_button")
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(stringResource(R.string.spotify_import_load))
                    }
                }
            }

            // Error banner
            state.error?.let { err ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = stringResource(
                                when (err) {
                                    SpotifyImportErrorKind.INVALID_LINK -> R.string.spotify_import_error_invalid
                                    SpotifyImportErrorKind.NOT_FOUND_OR_PRIVATE -> R.string.spotify_import_error_private
                                    SpotifyImportErrorKind.NETWORK -> R.string.spotify_import_error_network
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Loaded Playlist Preview & Multi-Select Checklist
            if (playlist != null) {
                val ownedCount = state.ownedTrackIds.size
                val missingIndices = remember(playlist.id, state.ownedTrackIds) {
                    playlist.tracks.indices.filterNot { state.ownedTrackIds.containsKey(playlist.tracks[it].id) }.toSet()
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ArtworkImage(
                            uri = playlist.artworkUrl,
                            fallbackKey = playlist.title,
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentDescription = playlist.title
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildList {
                                if (playlist.subtitle.isNotBlank()) add(playlist.subtitle)
                                add(stringResource(R.string.spotify_import_tracks_count, playlist.tracks.size))
                                if (ownedCount > 0) {
                                    add(stringResource(R.string.spotify_import_owned_count, ownedCount))
                                }
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Selection shortcuts
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedIndices == missingIndices && missingIndices.isNotEmpty(),
                        onClick = { selectedIndices = missingIndices },
                        label = { Text(stringResource(R.string.spotify_import_select_missing, missingIndices.size)) },
                        modifier = Modifier.testTag("spotify_select_missing")
                    )
                    FilterChip(
                        selected = selectedIndices.size == playlist.tracks.size,
                        onClick = { selectedIndices = playlist.tracks.indices.toSet() },
                        label = { Text(stringResource(R.string.spotify_import_select_all)) },
                        modifier = Modifier.testTag("spotify_select_all")
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { selectedIndices = emptySet() },
                        enabled = selectedIndices.isNotEmpty()
                    ) {
                        Text(stringResource(R.string.spotify_import_clear))
                    }
                }

                // Track Checklist
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .testTag("spotify_track_list"),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(playlist.tracks, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
                        val isOwned = state.ownedTrackIds.containsKey(track.id)
                        val checked = idx in selectedIndices
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !state.queueing) {
                                    selectedIndices = if (checked) selectedIndices - idx else selectedIndices + idx
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { next ->
                                    selectedIndices = if (next) selectedIndices + idx else selectedIndices - idx
                                },
                                enabled = !state.queueing
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (track.artist.isNotBlank()) {
                                        Text(
                                            text = track.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                    if (track.durationMs > 0L) {
                                        Text(
                                            text = "· ${TimeUtils.formatDuration(track.durationMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (isOwned) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.spotify_import_on_device_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Auto-create local playlist toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { createLocalPlaylist = !createLocalPlaylist }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.spotify_import_create_playlist_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.spotify_import_create_playlist_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = createLocalPlaylist,
                        onCheckedChange = { createLocalPlaylist = it },
                        modifier = Modifier.testTag("spotify_create_playlist_switch")
                    )
                }

                val newDownloadCount = selectedIndices.count { idx ->
                    val t = playlist.tracks.getOrNull(idx)
                    t != null && !state.ownedTrackIds.containsKey(t.id)
                }

                Button(
                    onClick = { onConfirmDownload(selectedIndices, createLocalPlaylist) },
                    enabled = !state.queueing && selectedIndices.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("spotify_confirm_download_button")
                ) {
                    if (state.queueing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = if (newDownloadCount > 0) {
                            stringResource(R.string.spotify_import_download_selected, newDownloadCount)
                        } else {
                            stringResource(R.string.spotify_import_save_playlist_only)
                        }
                    )
                }
            } else if (!state.loading && state.error == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.spotify_import_public_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
