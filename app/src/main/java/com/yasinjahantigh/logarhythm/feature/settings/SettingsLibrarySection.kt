package com.yasinjahantigh.logarhythm.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yasinjahantigh.logarhythm.R

/**
 * LIBRARY category content for [SettingsScreen].
 * Call this inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsLibrarySection(
    viewModel: SettingsViewModel,
    showSystemAudio: Boolean,
    minTrackLengthSec: Int,
    excludedFolders: Set<String>,
    hiddenTracks: List<com.yasinjahantigh.logarhythm.domain.model.Track>,
    splitArtists: Boolean,
    artistSeparators: List<String>,
    artistNeverSplit: Set<String>,
    showFoldersDialog: () -> Unit,
    showHiddenTracksDialog: () -> Unit,
    showSeparatorsDialog: () -> Unit,
    showNeverSplitDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroup(title = stringResource(R.string.settings_category_library)) {
            SettingsInfoItem(
                title = stringResource(R.string.library_supported_formats_title),
                subtitle = stringResource(R.string.library_supported_formats),
                icon = Icons.Filled.MusicNote,
                testTag = "settings_supported_formats_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_library_tools_title),
                subtitle = stringResource(R.string.settings_library_tools_desc),
                icon = Icons.Filled.AutoFixHigh,
                onClick = { /* onNavigateToLibraryTools captured from SettingsScreen scope */ },
                testTag = "settings_library_tools_item"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_show_system_audio_title),
                subtitle = stringResource(R.string.settings_show_system_audio_desc),
                icon = Icons.Filled.Headset,
                checked = showSystemAudio,
                onCheckedChange = viewModel::setShowSystemAudio,
                rowTag = "settings_show_system_audio_item",
                switchTag = "settings_show_system_audio_switch"
            )
            val lengthText = if (minTrackLengthSec == 0) {
                stringResource(R.string.settings_min_length_0s)
            } else {
                "${minTrackLengthSec}s"
            }
            SettingsChoiceRow(
                title = stringResource(R.string.settings_min_track_length_title),
                subtitle = stringResource(R.string.settings_min_track_length_desc, lengthText),
                icon = Icons.Filled.Timer,
                options = listOf(
                    "0" to stringResource(R.string.settings_min_length_0s),
                    "15" to stringResource(R.string.settings_min_length_15s),
                    "30" to stringResource(R.string.settings_min_length_30s),
                    "60" to stringResource(R.string.settings_min_length_60s)
                ),
                selectedKey = minTrackLengthSec.toString(),
                onSelectKey = { viewModel.setMinTrackLengthSec(it.toIntOrNull() ?: 30) },
                testTag = "settings_min_length_choice_row"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_excluded_folders_title),
                subtitle = stringResource(R.string.settings_excluded_folders_desc, excludedFolders.size),
                icon = Icons.Filled.FolderOff,
                onClick = showFoldersDialog,
                testTag = "settings_excluded_folders_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_hidden_tracks_title),
                subtitle = stringResource(R.string.settings_hidden_tracks_desc, hiddenTracks.size),
                icon = Icons.Filled.VisibilityOff,
                onClick = showHiddenTracksDialog,
                testTag = "settings_hidden_tracks_item"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_split_artists_title),
                subtitle = stringResource(R.string.settings_split_artists_desc),
                icon = Icons.AutoMirrored.Filled.CallSplit,
                checked = splitArtists,
                onCheckedChange = viewModel::setSplitArtists,
                rowTag = "settings_split_artists_item",
                switchTag = "settings_split_artists_switch"
            )
            if (splitArtists) {
                SettingsActionItem(
                    title = stringResource(R.string.settings_separators_title),
                    subtitle = artistSeparators.joinToString("  ") { "\u2066" + it.trim() + "\u2069" },
                    icon = Icons.AutoMirrored.Filled.CallSplit,
                    onClick = showSeparatorsDialog,
                    testTag = "settings_separators_item"
                )
                SettingsActionItem(
                    title = stringResource(R.string.settings_never_split_title),
                    subtitle = if (artistNeverSplit.isEmpty()) {
                        stringResource(R.string.settings_never_split_desc)
                    } else {
                        artistNeverSplit.sorted().joinToString("  ")
                    },
                    icon = Icons.AutoMirrored.Filled.CallSplit,
                    onClick = showNeverSplitDialog,
                    testTag = "settings_never_split_item"
                )
            }
        }
    }
}
