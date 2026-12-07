package com.yasinjahantigh.logarhythm.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yasinjahantigh.logarhythm.R

/**
 * PLAYBACK category content for [SettingsScreen].
 * Call this inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsPlaybackSection(
    viewModel: SettingsViewModel,
    fadeSec: Int,
    replayGainMode: String,
    replayGainPreampDb: Float,
    skipSilence: Boolean,
    resumeOnHeadset: Boolean,
    doubleTapSeek: Boolean,
    privateSession: Boolean,
    onNavigateToEqualizer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroup(title = stringResource(R.string.settings_category_playback)) {
            SettingsActionItem(
                title = stringResource(R.string.settings_equalizer_title),
                subtitle = stringResource(R.string.settings_hub_eq_sub),
                icon = Icons.Filled.GraphicEq,
                onClick = onNavigateToEqualizer,
                testTag = "settings_equalizer_sub_item"
            )
            SettingsChoiceRow(
                title = stringResource(R.string.settings_fade_title),
                subtitle = if (fadeSec == 0) stringResource(R.string.settings_off)
                    else stringResource(R.string.settings_seconds_fmt, fadeSec),
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                options = listOf(0, 2, 4, 6, 8, 10).map { sec ->
                    sec.toString() to if (sec == 0) stringResource(R.string.settings_off) else stringResource(R.string.settings_seconds_fmt, sec)
                },
                selectedKey = fadeSec.toString(),
                onSelectKey = { viewModel.setFadeSec(it.toIntOrNull() ?: 0) },
                testTag = "settings_fade_choice_row"
            )
            SettingsChoiceRow(
                title = stringResource(R.string.settings_replaygain_title),
                subtitle = when (replayGainMode) {
                    "track" -> stringResource(R.string.settings_replaygain_track)
                    "album" -> stringResource(R.string.settings_replaygain_album)
                    else -> stringResource(R.string.settings_off)
                },
                icon = Icons.Filled.GraphicEq,
                options = listOf(
                    "off" to stringResource(R.string.settings_off),
                    "track" to stringResource(R.string.settings_replaygain_track),
                    "album" to stringResource(R.string.settings_replaygain_album)
                ),
                selectedKey = replayGainMode,
                onSelectKey = viewModel::setReplayGainMode,
                testTag = "settings_replaygain_choice_row"
            )
            SettingsChoiceRow(
                title = stringResource(R.string.settings_replaygain_preamp_title),
                subtitle = if (replayGainPreampDb == 0f) stringResource(R.string.settings_off)
                    else "${replayGainPreampDb.toInt()} dB",
                icon = Icons.Filled.Tune,
                options = listOf(-6, -4, -2, 0, 2, 4, 6).map { db ->
                    db.toFloat().toString() to if (db == 0) stringResource(R.string.settings_off) else "$db dB"
                },
                selectedKey = replayGainPreampDb.toInt().toFloat().toString(),
                onSelectKey = { viewModel.setReplayGainPreampDb(it.toFloatOrNull() ?: 0f) },
                testTag = "settings_replaygain_preamp_choice_row"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_skip_silence_title),
                subtitle = stringResource(R.string.settings_skip_silence_desc),
                icon = Icons.Filled.SkipNext,
                checked = skipSilence,
                onCheckedChange = viewModel::setSkipSilence,
                rowTag = "settings_skip_silence_item",
                switchTag = "settings_skip_silence_switch"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_resume_headset_title),
                subtitle = stringResource(R.string.settings_resume_headset_desc),
                icon = Icons.Filled.Headset,
                checked = resumeOnHeadset,
                onCheckedChange = viewModel::setResumeOnHeadset,
                rowTag = "settings_resume_headset_item",
                switchTag = "settings_resume_headset_switch"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_double_tap_seek_title),
                subtitle = stringResource(R.string.settings_double_tap_seek_desc),
                icon = Icons.Filled.TouchApp,
                checked = doubleTapSeek,
                onCheckedChange = viewModel::setDoubleTapSeek,
                rowTag = "settings_double_tap_seek_item",
                switchTag = "settings_double_tap_seek_switch"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_private_session_title),
                subtitle = stringResource(R.string.settings_private_session_desc),
                icon = Icons.Filled.VisibilityOff,
                checked = privateSession,
                onCheckedChange = viewModel::setPrivateSession,
                rowTag = "settings_private_session_item",
                switchTag = "settings_private_session_switch"
            )
        }
    }
}
