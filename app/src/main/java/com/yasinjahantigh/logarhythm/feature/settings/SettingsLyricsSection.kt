package com.yasinjahantigh.logarhythm.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.ui.components.formatCount
import com.yasinjahantigh.logarhythm.ui.designsystem.bounceOnPress
import com.yasinjahantigh.logarhythm.ui.designsystem.staggeredEntrance

/**
 * LYRICS category content for [SettingsScreen].
 * Extracted from SettingsScreen.kt.
 * Call this inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsLyricsSection(
    viewModel: SettingsViewModel,
    isLrclibEnabled: Boolean,
    isGeniusEnabled: Boolean,
    isNeteaseEnabled: Boolean,
    isKugouEnabled: Boolean,
    isLyricsOvhEnabled: Boolean,
    isCustomLyricsEnabled: Boolean,
    customLyricsUrl: String?,
    isTestingSources: Boolean,
    enabledLyricsCount: Int,
    hiddenLyrics: List<com.yasinjahantigh.logarhythm.domain.model.Track>,
    showCustomLyricsDialog: Boolean,
    setShowCustomLyricsDialog: (Boolean) -> Unit,
    showLyricsTestDialog: Boolean,
    setShowLyricsTestDialog: (Boolean) -> Unit,
    showHiddenLyricsDialog: Boolean,
    setShowHiddenLyricsDialog: (Boolean) -> Unit,
    isLyricsSyncEnabled: Boolean,
    isLyricsSyncFallbackEnabled: Boolean,
    isTinyasrModelDownloaded: Boolean,
    tinyasrDownloadProgress: Float,
    isDownloadingModel: Boolean,
    modifier: Modifier = Modifier,
) {
    var lyricsSourcesExpanded by remember { mutableStateOf(true) }
    var lyricsSyncExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        // VPN proactive hint
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.VpnLock,
                    contentDescription = null,
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.vpn_proactive_lyrics_hint),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        // Lyrics sources group (expandable)
        SettingsGroup(title = stringResource(R.string.settings_category_lyrics)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { lyricsSourcesExpanded = !lyricsSourcesExpanded }
                    .defaultMinSize(minHeight = 60.dp)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("settings_lyrics_sources_expand"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconTile(Icons.Filled.Lyrics)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_lyrics_sources_title),
                        style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = "${formatCount(enabledLyricsCount)}/${formatCount(6)} · " +
                            stringResource(R.string.settings_lyrics_sources_desc),
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                Icon(
                    imageVector = if (lyricsSourcesExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (lyricsSourcesExpanded) {
                Column {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        thickness = 0.5.dp,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    SettingsSwitchItem(
                        title = stringResource(id = R.string.settings_lrclib_title),
                        subtitle = stringResource(id = R.string.settings_lrclib_desc),
                        icon = Icons.Filled.Lyrics,
                        checked = isLrclibEnabled,
                        onCheckedChange = viewModel::setLrclibEnabled,
                        rowTag = "settings_lrclib_item",
                        switchTag = "settings_lrclib_switch"
                    )
                    SettingsSwitchItem(
                        title = stringResource(id = R.string.settings_genius_title),
                        subtitle = stringResource(id = R.string.settings_genius_desc),
                        icon = Icons.Filled.Lyrics,
                        checked = isGeniusEnabled,
                        onCheckedChange = viewModel::setGeniusEnabled,
                        rowTag = "settings_genius_item",
                        switchTag = "settings_genius_switch"
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_lyrics_netease_title),
                        subtitle = stringResource(R.string.settings_lyrics_netease_desc),
                        icon = Icons.Filled.Lyrics,
                        checked = isNeteaseEnabled,
                        onCheckedChange = viewModel::setNeteaseEnabled,
                        rowTag = "settings_netease_item",
                        switchTag = "settings_netease_switch"
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_lyrics_kugou_title),
                        subtitle = stringResource(R.string.settings_lyrics_kugou_desc),
                        icon = Icons.Filled.Lyrics,
                        checked = isKugouEnabled,
                        onCheckedChange = viewModel::setKugouEnabled,
                        rowTag = "settings_kugou_item",
                        switchTag = "settings_kugou_switch"
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_lyrics_ovh_title),
                        subtitle = stringResource(R.string.settings_lyrics_ovh_desc),
                        icon = Icons.Filled.Lyrics,
                        checked = isLyricsOvhEnabled,
                        onCheckedChange = viewModel::setLyricsOvhEnabled,
                        rowTag = "settings_lyrics_ovh_item",
                        switchTag = "settings_lyrics_ovh_switch"
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_lyrics_custom_title),
                        subtitle = stringResource(R.string.settings_lyrics_custom_desc),
                        icon = Icons.Filled.Lyrics,
                        checked = isCustomLyricsEnabled,
                        onCheckedChange = viewModel::setCustomLyricsEnabled,
                        rowTag = "settings_custom_lyrics_item",
                        switchTag = "settings_custom_lyrics_switch"
                    )
                    SettingsActionItem(
                        title = stringResource(R.string.settings_lyrics_custom_url_title),
                        subtitle = customLyricsUrl ?: stringResource(R.string.settings_lyrics_custom_url_not_set),
                        icon = Icons.Filled.Language,
                        onClick = { setShowCustomLyricsDialog(true) },
                        testTag = "settings_custom_lyrics_url_item"
                    )
                }
            }
        }

        // Lyrics Sync (TinyASR) group (expandable)
        SettingsGroup(title = stringResource(R.string.settings_category_lyrics_sync)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { lyricsSyncExpanded = !lyricsSyncExpanded }
                    .defaultMinSize(minHeight = 60.dp)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("settings_lyrics_sync_expand"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconTile(Icons.Filled.Lyrics)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_lyrics_sync_title),
                        style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = if (isTinyasrModelDownloaded) {
                            stringResource(R.string.settings_lyrics_sync_model_ready)
                        } else {
                            stringResource(R.string.settings_lyrics_sync_model_not_downloaded)
                        },
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                Icon(
                    imageVector = if (lyricsSyncExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (lyricsSyncExpanded) {
                Column {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        thickness = 0.5.dp,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_lyrics_sync_enabled_title),
                        subtitle = stringResource(R.string.settings_lyrics_sync_enabled_desc),
                        icon = Icons.Filled.Lyrics,
                        checked = isLyricsSyncEnabled,
                        onCheckedChange = viewModel::setLyricsSyncEnabled,
                        rowTag = "settings_lyrics_sync_enabled_item",
                        switchTag = "settings_lyrics_sync_enabled_switch"
                    )

                    SettingsSwitchItem(
                        title = stringResource(R.string.settings_lyrics_sync_fallback_title),
                        subtitle = stringResource(R.string.settings_lyrics_sync_fallback_desc),
                        icon = Icons.Filled.Lyrics,
                        checked = isLyricsSyncFallbackEnabled,
                        onCheckedChange = viewModel::setLyricsSyncFallbackEnabled,
                        rowTag = "settings_lyrics_sync_fallback_item",
                        switchTag = "settings_lyrics_sync_fallback_switch",
                        enabled = isLyricsSyncEnabled
                    )

                    if (!isTinyasrModelDownloaded) {
                        SettingsActionItem(
                            title = stringResource(R.string.settings_lyrics_sync_download_model_title),
                            subtitle = stringResource(R.string.settings_lyrics_sync_download_model_desc),
                            icon = Icons.Filled.Lyrics,
                            onClick = { viewModel.downloadTinyasrModel() },
                            testTag = "settings_lyrics_sync_download_model_item",
                            isLoading = isDownloadingModel,
                            progress = tinyasrDownloadProgress
                        )
                    } else {
                        SettingsActionItem(
                            title = stringResource(R.string.settings_lyrics_sync_model_downloaded_title),
                            subtitle = stringResource(R.string.settings_lyrics_sync_model_downloaded_desc),
                            icon = Icons.Filled.Lyrics,
                            onClick = null,
                            testTag = "settings_lyrics_sync_model_downloaded_item"
                        )
                    }
                }
            }
        }

        SettingsActionItem(
            title = stringResource(R.string.settings_lyrics_test_title),
            subtitle = if (isTestingSources) {
                stringResource(R.string.lyrics_test_running)
            } else {
                stringResource(R.string.settings_lyrics_test_desc)
            },
            icon = Icons.Filled.Lyrics,
            onClick = {
                setShowLyricsTestDialog(true)
                if (!isTestingSources) viewModel.testLyricsSources()
            },
            testTag = "settings_lyrics_test_item"
        )

        SettingsActionItem(
            title = stringResource(R.string.settings_hidden_lyrics_title),
            subtitle = stringResource(R.string.settings_hidden_lyrics_desc, hiddenLyrics.size),
            icon = Icons.Filled.VisibilityOff,
            onClick = { setShowHiddenLyricsDialog(true) },
            testTag = "settings_hidden_lyrics_item"
        )
    }
}
