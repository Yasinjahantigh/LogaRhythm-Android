package com.yasinjahantigh.logarhythm.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yasinjahantigh.logarhythm.R

/**
 * PRIVACY_FEEDBACK category content for [SettingsScreen].
 * Call this inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsPrivacyFeedbackSection(
    viewModel: SettingsViewModel,
    crashReportsEnabled: Boolean,
    weeklyStatsEnabled: Boolean,
    lyricsCrowdsourceEnabled: Boolean,
    showSuggestionsDialog: () -> Unit,
    showBugReportSheet: () -> Unit,
    showDiagnosticLogsSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroup(title = stringResource(R.string.settings_group_feedback)) {
            SettingsActionItem(
                title = stringResource(R.string.settings_suggestions_title),
                subtitle = stringResource(R.string.settings_suggestions_desc),
                icon = Icons.Filled.Feedback,
                onClick = showSuggestionsDialog,
                testTag = "settings_suggestions_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_bug_report_title),
                subtitle = stringResource(R.string.settings_bug_report_desc),
                icon = Icons.Filled.BugReport,
                onClick = showBugReportSheet,
                testTag = "settings_bug_report_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_diagnostic_logs_title),
                subtitle = stringResource(R.string.settings_diagnostic_logs_desc),
                icon = Icons.Filled.Info,
                onClick = showDiagnosticLogsSheet,
                testTag = "settings_diagnostic_logs_item"
            )
        }

        SettingsGroup(title = stringResource(R.string.settings_group_privacy_telemetry)) {
            SettingsSwitchItem(
                title = stringResource(R.string.privacy_consent_crash_title),
                subtitle = stringResource(R.string.privacy_consent_crash_desc),
                icon = Icons.Filled.BugReport,
                checked = crashReportsEnabled,
                onCheckedChange = viewModel::setCrashReportsEnabled,
                rowTag = "settings_crash_reports_item",
                switchTag = "settings_crash_reports_switch"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.privacy_consent_weekly_title),
                subtitle = stringResource(R.string.privacy_consent_weekly_desc),
                icon = Icons.Filled.BarChart,
                checked = weeklyStatsEnabled,
                onCheckedChange = viewModel::setWeeklyStatsEnabled,
                rowTag = "settings_weekly_stats_item",
                switchTag = "settings_weekly_stats_switch"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_lyrics_crowdsource_title),
                subtitle = stringResource(R.string.settings_lyrics_crowdsource_desc),
                icon = Icons.Filled.Shield,
                checked = lyricsCrowdsourceEnabled,
                onCheckedChange = viewModel::setLyricsCrowdsourceEnabled,
                rowTag = "settings_lyrics_crowdsource_item",
                switchTag = "settings_lyrics_crowdsource_switch"
            )
        }
    }
}
