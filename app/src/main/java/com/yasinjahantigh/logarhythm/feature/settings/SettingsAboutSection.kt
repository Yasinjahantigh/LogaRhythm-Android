package com.yasinjahantigh.logarhythm.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.update.UpdateState
import com.yasinjahantigh.logarhythm.ui.components.formatCount

/**
 * ABOUT category content for [SettingsScreen].
 * Call this inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsAboutSection(
    viewModel: SettingsViewModel,
    updateState: com.yasinjahantigh.logarhythm.data.update.UpdateState?,
    latestRelease: com.yasinjahantigh.logarhythm.data.update.AppRelease?,
    totalDeviceInstalls: Long?,
    autoCheckEnabled: Boolean,
    installedVersion: String,
    context: Context,
    showLicensesSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroup(title = stringResource(R.string.settings_category_about)) {
            SettingsInfoItem(
                title = stringResource(R.string.settings_version_title),
                subtitle = installedVersion,
                icon = Icons.Filled.Info,
                testTag = "settings_version_item"
            )

            val updateSubtitle = if (!viewModel.isSelfUpdateEnabled) {
                stringResource(R.string.settings_check_update_myket_desc)
            } else {
                when (val state = updateState) {
                    UpdateState.Checking -> stringResource(R.string.update_checking)
                    is UpdateState.Available ->
                        stringResource(R.string.update_available_short, state.release.versionName)
                    is UpdateState.Downloading -> if (state.fraction >= 0f) {
                        stringResource(R.string.update_downloading_percent, (state.fraction * 100).toInt())
                    } else {
                        stringResource(R.string.update_downloading_wait)
                    }
                    is UpdateState.Failed -> stringResource(R.string.update_failed_title)
                    UpdateState.Hidden, null -> latestRelease?.let {
                        val count = maxOf(it.downloads, totalDeviceInstalls ?: 0L)
                        stringResource(
                            R.string.update_latest_short,
                            it.versionName,
                            formatCount(count.toInt())
                        )
                    } ?: stringResource(R.string.settings_check_update_desc)
                }
            }

            SettingsActionItem(
                title = if (viewModel.isSelfUpdateEnabled) {
                    stringResource(R.string.settings_check_update_title)
                } else {
                    stringResource(R.string.settings_check_update_myket_title)
                },
                subtitle = updateSubtitle,
                icon = Icons.Filled.SystemUpdate,
                onClick = viewModel::checkForUpdates,
                testTag = "settings_check_update_item"
            )

            if (viewModel.isSelfUpdateEnabled) {
                SettingsSwitchItem(
                    title = stringResource(R.string.settings_auto_update_title),
                    subtitle = stringResource(R.string.settings_auto_update_desc),
                    icon = Icons.Filled.SystemUpdate,
                    checked = autoCheckEnabled,
                    onCheckedChange = viewModel::setAutoCheckEnabled,
                    rowTag = "settings_auto_update_item",
                    switchTag = "settings_auto_update_switch"
                )
            }

            SettingsActionItem(
                title = stringResource(R.string.settings_licenses_title),
                subtitle = stringResource(R.string.settings_licenses_desc),
                icon = Icons.Filled.Gavel,
                onClick = showLicensesSheet,
                testTag = "settings_licenses_item"
            )

            SettingsActionItem(
                title = stringResource(R.string.settings_github_title),
                subtitle = stringResource(R.string.settings_github_desc),
                icon = Icons.Filled.Code,
                onClick = {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Yasinjahantigh/LogaRhythm-Android"))
                        context.startActivity(intent)
                    }
                },
                testTag = "settings_github_item"
            )

            SettingsActionItem(
                title = stringResource(R.string.settings_donate_daramet_title),
                subtitle = stringResource(R.string.settings_donate_daramet_desc),
                icon = Icons.Filled.Favorite,
                onClick = {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://daramet.com/yasinjahantigh"))
                        context.startActivity(intent)
                    }
                },
                testTag = "settings_donate_daramet_item"
            )

            SettingsActionItem(
                title = stringResource(R.string.settings_donate_ton_title),
                subtitle = stringResource(R.string.settings_donate_ton_desc),
                icon = Icons.Filled.ContentCopy,
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(
                        android.content.ClipData.newPlainText(
                            "GRAM (TON)",
                            "UQD-le1G2GZN7rF8PE0PKZ6BeyqKGDqaby6IZvcmw5VgLNZj"
                        )
                    )
                    Toast.makeText(
                        context,
                        context.getString(R.string.settings_donate_ton_copied),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                testTag = "settings_donate_ton_item"
            )

            if (viewModel.installStatsAvailable) {
                val installSubtitle = if (totalDeviceInstalls != null && totalDeviceInstalls!! > 0) {
                    stringResource(R.string.settings_install_stats_count, formatCount(totalDeviceInstalls!!.toInt())) +
                        " · " + stringResource(R.string.settings_install_stats_desc)
                } else {
                    stringResource(R.string.settings_install_stats_desc)
                }
                SettingsInfoItem(
                    title = stringResource(R.string.settings_install_stats_title),
                    subtitle = installSubtitle,
                    icon = Icons.Filled.Info,
                    testTag = "settings_install_stats_item"
                )
            }
        }
    }
}
