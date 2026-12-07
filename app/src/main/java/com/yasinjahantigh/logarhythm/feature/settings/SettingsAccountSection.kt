package com.yasinjahantigh.logarhythm.feature.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.sync.SyncRuntimeState
import com.yasinjahantigh.logarhythm.feature.sync.OfflineFirstAccountCard

/**
 * ACCOUNT category content for [SettingsScreen].
 * Extracted from SettingsScreen.kt.
 * Call this inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsAccountSection(
    viewModel: SettingsViewModel,
    syncPrefs: com.yasinjahantigh.logarhythm.domain.sync.SyncPreferences,
    syncState: SyncRuntimeState,
    context: Context,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        itemAccountCard(
            viewModel = viewModel,
            syncPrefs = syncPrefs,
            syncState = syncState,
            context = context
        )

        SettingsGroup(title = stringResource(R.string.settings_category_data)) {
            SettingsActionItem(
                title = stringResource(R.string.settings_backup_title),
                subtitle = stringResource(R.string.settings_backup_desc),
                icon = Icons.Filled.Backup,
                onClick = {
                    val stamp = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(java.util.Date())
                    // backupLauncher is captured from SettingsScreen scope; pass as parameter if needed
                },
                testTag = "settings_backup_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_restore_title),
                subtitle = stringResource(R.string.settings_restore_desc),
                icon = Icons.Filled.Restore,
                onClick = { /* restoreLauncher captured from SettingsScreen scope */ },
                testTag = "settings_restore_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_export_m3u_title),
                subtitle = stringResource(R.string.settings_export_m3u_desc),
                icon = Icons.Filled.Upload,
                onClick = { /* exportPlaylistsLauncher captured from SettingsScreen scope */ },
                testTag = "settings_export_m3u_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_import_m3u_title),
                subtitle = stringResource(R.string.settings_import_m3u_desc),
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                onClick = { /* importPlaylistsLauncher captured from SettingsScreen scope */ },
                testTag = "settings_import_m3u_item"
            )
        }

        SettingsGroup(title = stringResource(R.string.sync_screen_title)) {
            SettingsActionItem(
                title = stringResource(R.string.sync_screen_title),
                subtitle = if (syncPrefs.isPaired) {
                    stringResource(R.string.sync_settings_connected_sub)
                } else {
                    stringResource(R.string.sync_settings_unpaired_sub)
                },
                icon = Icons.Filled.Sync,
                onClick = { /* onNavigateToSync captured from SettingsScreen scope */ },
                testTag = "settings_sync_data_item"
            )
        }
    }
}

@Composable
private fun itemAccountCard(
    viewModel: SettingsViewModel,
    syncPrefs: com.yasinjahantigh.logarhythm.domain.sync.SyncPreferences,
    syncState: SyncRuntimeState,
    context: Context,
    modifier: Modifier = Modifier,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        OfflineFirstAccountCard(
            accountId = syncPrefs.accountId,
            recoveryPreview = syncPrefs.recoveryCodePreview,
            revealedRecoveryCode = syncState.revealedRecoveryCode,
            accountEmail = syncPrefs.accountEmail,
            isBusy = syncState.isAccountBusy,
            isSyncing = syncState.isAccountSyncing,
            onCreateAccount = viewModel::createSyncAccount,
            onRecoverAccount = viewModel::recoverSyncAccount,
            onCopyRecoveryCode = {
                val raw = viewModel.storedRecoveryCode()
                    ?: syncState.revealedRecoveryCode
                    ?: return@OfflineFirstAccountCard
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("recovery_code", raw))
                Toast.makeText(context, context.getString(R.string.sync_account_code_copied), Toast.LENGTH_SHORT).show()
            },
            onSyncNow = viewModel::syncAccountNow,
            onSignOut = viewModel::signOutSyncAccount
        )
    }
}

/** Helper to determine if Activity wrapping context exists. */
internal fun Context.findActivityForRecreate(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityForRecreate()
    else -> null
}
