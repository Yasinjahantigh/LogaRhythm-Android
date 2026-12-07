package com.yasinjahantigh.logarhythm.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.datastore.UiVisibilityPreferences
import com.yasinjahantigh.logarhythm.data.datastore.UiVisibilityToggle
import com.yasinjahantigh.logarhythm.ui.designsystem.bounceOnPress
import com.yasinjahantigh.logarhythm.ui.designsystem.staggeredEntrance
import android.content.Context
import android.widget.Toast

/**
 * Appearance category content for [SettingsScreen].
 * Extracted from SettingsScreen.kt (monolithic 1796-line file).
 * Call inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsAppearanceSection(
    viewModel: SettingsViewModel,
    onNavigateToTheme: () -> Unit,
    themeStyleLabel: String,
    languageLabel: String,
    themeLabel: String,
    cornerLabel: String,
    appLanguage: String,
    themeMode: String,
    cornerRoundness: String,
    isCompactMiniPlayer: Boolean,
    context: Context,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroup(title = stringResource(R.string.settings_category_appearance)) {
            SettingsActionItem(
                title = stringResource(R.string.settings_theme_studio_title),
                subtitle = themeStyleLabel,
                icon = Icons.Filled.ColorLens,
                onClick = onNavigateToTheme,
                testTag = "settings_theme_studio_item"
            )
            SettingsChoiceRow(
                title = stringResource(R.string.settings_language_title),
                subtitle = languageLabel,
                icon = Icons.Filled.Language,
                options = listOf(
                    "system" to stringResource(R.string.settings_language_system),
                    "en" to stringResource(R.string.settings_language_english),
                    "fa" to stringResource(R.string.settings_language_persian)
                ),
                selectedKey = appLanguage,
                onSelectKey = { language ->
                    viewModel.setAppLanguage(
                        language = language,
                        onSaved = { (context as? android.content.ContextWrapper)?.baseContext?.let { Toast.makeText(it, it.getString(R.string.settings_language_save_failed), Toast.LENGTH_LONG).show() } },
                        onFailure = { Toast.makeText(context, context.getString(R.string.settings_language_save_failed), Toast.LENGTH_LONG).show() }
                    )
                },
                testTag = "settings_language_choice_row"
            )
            SettingsChoiceRow(
                title = stringResource(R.string.settings_theme_title),
                subtitle = themeLabel,
                icon = Icons.Filled.DarkMode,
                options = listOf(
                    "system" to stringResource(R.string.settings_theme_system),
                    "light" to stringResource(R.string.settings_theme_light),
                    "dark" to stringResource(R.string.settings_theme_dark)
                ),
                selectedKey = themeMode,
                onSelectKey = viewModel::setThemeMode,
                testTag = "settings_theme_choice_row"
            )
            SettingsChoiceRow(
                title = stringResource(R.string.settings_corner_title),
                subtitle = cornerLabel,
                icon = Icons.Filled.RoundedCorner,
                options = listOf(
                    "standard" to stringResource(R.string.settings_corner_standard),
                    "soft" to stringResource(R.string.settings_corner_soft),
                    "sharp" to stringResource(R.string.settings_corner_sharp)
                ),
                selectedKey = cornerRoundness,
                onSelectKey = viewModel::setCornerRoundness,
                testTag = "settings_corner_choice_row"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_compact_mini_player_title),
                subtitle = stringResource(R.string.settings_compact_mini_player_desc),
                icon = Icons.Filled.ViewStream,
                checked = isCompactMiniPlayer,
                onCheckedChange = viewModel::setCompactMiniPlayer,
                rowTag = "settings_compact_player_item",
                switchTag = "settings_compact_player_switch"
            )
        }
    }
}

/**
 * Customization category content for [SettingsScreen].
 * Extracted from SettingsScreen.kt.
 * Call inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsCustomizationSection(
    viewModel: SettingsViewModel,
    uiVisibility: UiVisibilityPreferences,
    modifier: Modifier = Modifier,
) {
    val uiEnabledCount = listOf(
        uiVisibility.playerShowFormatBadge,
        uiVisibility.playerShowSeekButtons,
        uiVisibility.playerWaveformSeekbar,
        uiVisibility.playerShowOutputButton,
        uiVisibility.playerShowUpNextHeader,
        uiVisibility.playerShowQuickActions,
        uiVisibility.homeShowRightNow,
        uiVisibility.homeShowQuickPicks,
        uiVisibility.homeShowQuickActions,
        uiVisibility.homeShowPlaylists,
        uiVisibility.homeShowFavorites,
        uiVisibility.homeShowJumpBackIn,
        uiVisibility.homeShowDailyMixes,
        uiVisibility.homeShowMoods,
        uiVisibility.homeShowStatsBanner,
        uiVisibility.showMicroTips,
        uiVisibility.showArtistPortraitBadges
    ).count { it }

    Column(modifier = modifier) {
        SettingsGroup(title = stringResource(R.string.settings_custom_player_group)) {
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_player_up_next_title),
                subtitle = stringResource(R.string.settings_ui_player_up_next_desc),
                icon = Icons.Filled.SkipNext,
                checked = uiVisibility.playerShowUpNextHeader,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.PLAYER_SHOW_UP_NEXT_HEADER, it) },
                rowTag = "settings_ui_player_up_next"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_player_format_title),
                subtitle = stringResource(R.string.settings_ui_player_format_desc),
                icon = Icons.Filled.GraphicEq,
                checked = uiVisibility.playerShowFormatBadge,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.PLAYER_SHOW_FORMAT_BADGE, it) },
                rowTag = "settings_ui_player_format"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_player_seek_buttons_title),
                subtitle = stringResource(R.string.settings_ui_player_seek_buttons_desc),
                icon = Icons.Filled.TouchApp,
                checked = uiVisibility.playerShowSeekButtons,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.PLAYER_SHOW_SEEK_BUTTONS, it) },
                rowTag = "settings_ui_player_seek_buttons"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_player_waveform_title),
                subtitle = stringResource(R.string.settings_ui_player_waveform_desc),
                icon = Icons.Filled.GraphicEq,
                checked = uiVisibility.playerWaveformSeekbar,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.PLAYER_WAVEFORM_SEEKBAR, it) },
                rowTag = "settings_ui_player_waveform"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_player_output_title),
                subtitle = stringResource(R.string.settings_ui_player_output_desc),
                icon = Icons.Filled.Headset,
                checked = uiVisibility.playerShowOutputButton,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.PLAYER_SHOW_OUTPUT_BUTTON, it) },
                rowTag = "settings_ui_player_output"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_player_quick_actions_title),
                subtitle = stringResource(R.string.settings_ui_player_quick_actions_desc),
                icon = Icons.Filled.ViewStream,
                checked = uiVisibility.playerShowQuickActions,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.PLAYER_SHOW_QUICK_ACTIONS, it) },
                rowTag = "settings_ui_player_quick_actions"
            )
        }
        SettingsGroup(title = stringResource(R.string.settings_custom_home_group)) {
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_right_now_title),
                subtitle = stringResource(R.string.settings_ui_home_right_now_desc),
                icon = Icons.Filled.AutoAwesome,
                checked = uiVisibility.homeShowRightNow,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_RIGHT_NOW, it) },
                rowTag = "settings_ui_home_right_now"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_quick_picks_title),
                subtitle = stringResource(R.string.settings_ui_home_quick_picks_desc),
                icon = Icons.Filled.LibraryMusic,
                checked = uiVisibility.homeShowQuickPicks,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_QUICK_PICKS, it) },
                rowTag = "settings_ui_home_quick_picks"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_quick_actions_title),
                subtitle = stringResource(R.string.settings_ui_home_quick_actions_desc),
                icon = Icons.Filled.Tune,
                checked = uiVisibility.homeShowQuickActions,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_QUICK_ACTIONS, it) },
                rowTag = "settings_ui_home_quick_actions"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_favorites_title),
                subtitle = stringResource(R.string.settings_ui_home_favorites_desc),
                icon = Icons.Filled.Favorite,
                checked = uiVisibility.homeShowFavorites,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_FAVORITES, it) },
                rowTag = "settings_ui_home_favorites"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_playlists_title),
                subtitle = stringResource(R.string.settings_ui_home_playlists_desc),
                icon = Icons.Filled.LibraryMusic,
                checked = uiVisibility.homeShowPlaylists,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_PLAYLISTS, it) },
                rowTag = "settings_ui_home_playlists"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_jump_back_in_title),
                subtitle = stringResource(R.string.settings_ui_home_jump_back_in_desc),
                icon = Icons.Filled.Restore,
                checked = uiVisibility.homeShowJumpBackIn,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_JUMP_BACK_IN, it) },
                rowTag = "settings_ui_home_jump_back_in"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_daily_mixes_title),
                subtitle = stringResource(R.string.settings_ui_home_daily_mixes_desc),
                icon = Icons.Filled.AutoFixHigh,
                checked = uiVisibility.homeShowDailyMixes,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_DAILY_MIXES, it) },
                rowTag = "settings_ui_home_daily_mixes"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_moods_title),
                subtitle = stringResource(R.string.settings_ui_home_moods_desc),
                icon = Icons.Filled.Favorite,
                checked = uiVisibility.homeShowMoods,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_MOODS, it) },
                rowTag = "settings_ui_home_moods"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_home_stats_title),
                subtitle = stringResource(R.string.settings_ui_home_stats_desc),
                icon = Icons.Filled.BarChart,
                checked = uiVisibility.homeShowStatsBanner,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.HOME_SHOW_STATS_BANNER, it) },
                rowTag = "settings_ui_home_stats"
            )
        }
        SettingsGroup(title = stringResource(R.string.settings_custom_extras_group)) {
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_artist_badges_title),
                subtitle = stringResource(R.string.settings_ui_artist_badges_desc),
                icon = Icons.Filled.Info,
                checked = uiVisibility.showArtistPortraitBadges,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.SHOW_ARTIST_PORTRAIT_BADGES, it) },
                rowTag = "settings_ui_artist_badges"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_ui_micro_tips_title),
                subtitle = stringResource(R.string.settings_ui_micro_tips_desc),
                icon = Icons.Filled.AutoAwesome,
                checked = uiVisibility.showMicroTips,
                onCheckedChange = { viewModel.setUiVisibility(UiVisibilityToggle.SHOW_MICRO_TIPS, it) },
                rowTag = "settings_ui_micro_tips"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_ui_reset_all_title),
                subtitle = stringResource(R.string.settings_ui_reset_all_desc),
                icon = Icons.Filled.Restore,
                onClick = viewModel::resetUiVisibilityDefaults,
                testTag = "settings_ui_reset_all"
            )
        }
    }
}
