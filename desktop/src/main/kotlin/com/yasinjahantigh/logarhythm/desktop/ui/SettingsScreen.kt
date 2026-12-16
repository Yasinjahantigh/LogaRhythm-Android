package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPlatformUtils
import com.yasinjahantigh.logarhythm.desktop.i18n.AppLanguage
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopThemePresets
import com.yasinjahantigh.logarhythm.desktop.update.DesktopUpdateState
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.net.URI

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: DesktopAppContainer,
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsStore.settings.collectAsState()
    val syncState by container.syncManager.state.collectAsState()
    val hiddenTracks by container.hiddenTracks.collectAsState()
    val sleepTimerRemainingMs by container.playbackController.sleepTimerRemainingMs.collectAsState()
    val updateState by container.updateManager.state.collectAsState()
    val latestRelease by container.updateManager.lastRelease.collectAsState()
    val autoCheckEnabled by container.updateManager.autoCheckEnabled.collectAsState()

    var deviceNameDraft by remember(settings.syncDeviceName) { mutableStateOf(settings.syncDeviceName) }
    var customSyncUrlDraft by remember(settings.syncCustomServerBaseUrl) { mutableStateOf(settings.syncCustomServerBaseUrl.orEmpty()) }
    var accountEmailInput by remember { mutableStateOf("") }
    var recoverCodeInput by remember { mutableStateOf("") }
    var showFeatureGuide by remember { mutableStateOf(false) }
    val allTracks by container.database.tracks.collectAsState()

    if (showFeatureGuide) {
        DesktopFeatureGuideDialog(
            strings = strings,
            isPersian = settings.language == "fa",
            onDismiss = { showFeatureGuide = false }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Text(strings.settingsTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }

        // Unified Account Section (Cloud Account, Email & Recovery)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.testTag("desktop_account_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Key, null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.accountTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Text(strings.accountSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    val accountId = settings.syncAccountId
                    if (accountId.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = accountEmailInput,
                                onValueChange = { accountEmailInput = it },
                                placeholder = { Text("Email (optional)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { scope.launch { container.syncManager.createAccount(accountEmailInput) } },
                                enabled = !syncState.isAccountBusy
                            ) {
                                if (syncState.isAccountBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(strings.accountCreateBtn)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = recoverCodeInput,
                                onValueChange = { recoverCodeInput = it },
                                placeholder = { Text("LG-XXXX-XXXX-XXXX") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = { scope.launch { container.syncManager.recoverAccount(recoverCodeInput) } },
                                enabled = !syncState.isAccountBusy && recoverCodeInput.trim().length >= 10
                            ) {
                                Text(strings.accountRecoverBtn)
                            }
                        }
                    } else {
                        if (!settings.syncAccountEmail.isNullOrBlank()) {
                            Text(
                                text = settings.syncAccountEmail!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val shownCode = syncState.revealedRecoveryCode ?: settings.syncAccountRecoveryCode.orEmpty()
                        if (shownCode.isNotBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(shownCode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = {
                                        if (DesktopPlatformUtils.copyToClipboard(shownCode)) {
                                            container.showSnack(strings.copiedToClipboard)
                                        }
                                    }) {
                                        Text(strings.accountCopyCode)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(
                                onClick = { scope.launch { container.syncManager.syncAccountNow(silent = false) } },
                                enabled = !syncState.isAccountSyncing
                            ) {
                                Text(strings.accountSyncNow)
                            }
                            OutlinedButton(onClick = { container.syncManager.signOutAccount() }) {
                                Text(strings.accountSignOut)
                            }
                        }
                    }
                }
            }
        }

        // About & Updates
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.testTag("desktop_about_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.aboutSectionTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }

                    // Version
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag("desktop_version_item"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.Info, null, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.appVersionTitle, style = MaterialTheme.typography.titleSmall)
                            Text(container.updateManager.installedVersion, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    if (container.updateManager.isSupported) {
                        val isPersian = settings.language == "fa"
                        val updateSubtitle = when (val state = updateState) {
                            DesktopUpdateState.Checking -> strings.updateChecking
                            is DesktopUpdateState.Available -> strings.updateAvailableShort(state.release.versionName)
                            is DesktopUpdateState.Downloading -> if (state.fraction >= 0f) {
                                strings.updateDownloadingPercent((state.fraction * 100).toInt())
                            } else {
                                strings.updateDownloadingWait
                            }
                            is DesktopUpdateState.Failed -> strings.updateFailedTitle
                            DesktopUpdateState.Hidden -> latestRelease?.let {
                                strings.updateLatestShort(it.versionName, formatCount(it.downloads.toInt(), isPersian))
                            } ?: strings.checkForUpdatesDesc
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { container.updateManager.check() }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("desktop_check_update_item"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.SystemUpdate, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.checkForUpdatesTitle, style = MaterialTheme.typography.titleSmall)
                                Text(updateSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth().testTag("desktop_auto_update_item"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.SystemUpdate, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.autoUpdateTitle, style = MaterialTheme.typography.titleSmall)
                                Text(strings.autoUpdateDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = autoCheckEnabled,
                                onCheckedChange = container.updateManager::setAutoCheckEnabled,
                                modifier = Modifier.testTag("desktop_auto_update_switch")
                            )
                        }
                    }

                    HorizontalDivider()

                    // GitHub
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    Desktop.getDesktop().browse(URI("https://github.com/Yasinjahantigh/LogaRhythm-Android"))
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("desktop_github_item"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.Code, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.githubTitle, style = MaterialTheme.typography.titleSmall)
                            Text(strings.githubDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Appearance & Language
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Palette, null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.appearanceSection, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }

                    // Language
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.Language, null, modifier = Modifier.size(20.dp))
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(150.dp))
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language.equals(lang.code, ignoreCase = true),
                                onClick = { container.updateSettings { it.copy(language = lang.code) } },
                                label = { Text(lang.nativeLabel) },
                                modifier = Modifier.testTag("lang_chip_${lang.code}")
                            )
                        }
                    }

                    HorizontalDivider()

                    // Theme mode
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.themeModeLabel, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "dark" to strings.themeModeDark,
                                "light" to strings.themeModeLight,
                                "system" to strings.themeModeSystem
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = settings.themeMode == key,
                                    onClick = { container.updateSettings { it.copy(themeMode = key) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    // Theme style
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.themeStyleLabel, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "ink_ember" to strings.themeStyleInkEmber,
                                "oled" to strings.themeStyleOled,
                                "album_art" to strings.themeStyleAlbumArt,
                                "preset" to strings.themeStylePreset
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = settings.themeStyle == key,
                                    onClick = { container.updateSettings { it.copy(themeStyle = key) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    // Curated presets swatches
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DesktopThemePresets.all.forEach { preset ->
                            val selected = settings.themeStyle == "preset" && settings.themePresetId == preset.id
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.primaryHex))
                                    .then(
                                        if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        else Modifier
                                    )
                                    .clickable {
                                        container.updateSettings {
                                            it.copy(themeStyle = "preset", themePresetId = preset.id)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = preset.id, tint = Color.Black, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Typography
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.fontLabel, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "vazirmatn" to "Vazirmatn",
                                "jakarta_vazir" to "Plus Jakarta + Vazir",
                                "space_kufi" to "Space Grotesk + Kufi",
                                "playfair_naskh" to "Playfair + Naskh",
                                "mono" to "JetBrains Mono",
                                "lalezar_jakarta" to "Lalezar Display",
                                "system" to strings.systemDefaultFontLabel
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = settings.appFont == key,
                                    onClick = { container.updateSettings { it.copy(appFont = key) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    // Corners
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.cornerLabel, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "standard" to strings.cornerStandard,
                                "soft" to strings.cornerSoft,
                                "sharp" to strings.cornerSharp
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = settings.cornerRoundness == key,
                                    onClick = { container.updateSettings { it.copy(cornerRoundness = key) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Music folders & download folder
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.FolderOpen, null, tint = MaterialTheme.colorScheme.primary)
                            Text(strings.libraryFoldersSection, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val picked = container.pickDirectoryDialog(strings.addMusicFolder)
                                    if (picked != null) {
                                        container.addMusicFolder(picked) { count -> strings.scanCompleteMessage(count) }
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.addMusicFolder)
                        }
                    }

                    settings.musicFolders.forEach { folder ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(folder, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { container.removeMusicFolder(folder) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = strings.removeFolder)
                            }
                        }
                    }

                    Text(
                        text = strings.supportedFormats,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.downloadFolderLabel, style = MaterialTheme.typography.titleSmall)
                            Text(settings.downloadDirectory, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val picked = container.pickDirectoryDialog(strings.changeDownloadFolder)
                                    if (picked != null) container.setDownloadDirectory(picked)
                                }
                            }
                        ) {
                            Text(strings.changeDownloadFolder)
                        }
                    }
                }
            }
        }

        // Hidden Folders, Whitelist, Hidden Tracks & Filters
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.VisibilityOff, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(strings.libraryFiltersSection, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(strings.excludedFoldersDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        FilledTonalButtonCompat(
                            label = strings.addHiddenFolder,
                            onClick = {
                                scope.launch {
                                    val picked = container.pickDirectoryDialog(strings.addHiddenFolder)
                                    if (picked != null) container.excludeFolder(picked)
                                }
                            }
                        )
                    }

                    Text("${strings.excludedFoldersTitle} (${settings.excludedFolders.size})", style = MaterialTheme.typography.titleSmall)
                    if (settings.excludedFolders.isEmpty()) {
                        Text(
                            text = "—",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        settings.excludedFolders.forEach { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(folder, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { container.unexcludeFolder(folder) }) {
                                    Text(strings.restoreFolder)
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Auto-discovered folders from tracked library + configured roots for one-tap Hide/Show
                    val discoveredDirs = remember(allTracks, settings.musicFolders, settings.excludedFolders) {
                        val dirs = LinkedHashSet<String>()
                        allTracks.forEach { t ->
                            java.io.File(t.filePath).parentFile?.absolutePath?.let { dirs += it }
                        }
                        settings.musicFolders.forEach { dirs += it }
                        settings.excludedFolders.forEach { dirs += it }
                        dirs.sortedBy { it.lowercase() }
                    }
                    if (discoveredDirs.isNotEmpty()) {
                        Text(strings.discoveredFoldersTitle, style = MaterialTheme.typography.titleSmall)
                        discoveredDirs.take(25).forEach { dirPath ->
                            val isExcluded = settings.excludedFolders.any { it.equals(dirPath, ignoreCase = com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths.isWindows()) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(dirPath, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = {
                                        if (isExcluded) container.unexcludeFolder(dirPath) else container.excludeFolder(dirPath)
                                    }
                                ) {
                                    Text(if (isExcluded) strings.unhideFolderAction else strings.hideFolderAction)
                                }
                            }
                        }
                        HorizontalDivider()
                    }

                    SyncSettingToggleRow(
                        label = "${strings.whitelistModeLabel} — ${strings.whitelistModeDesc}",
                        checked = settings.folderWhitelistMode,
                        onCheckedChange = { container.setFolderWhitelistMode(it) }
                    )
                    if (settings.folderWhitelistMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${strings.whitelistModeLabel} (${settings.whitelistedFolders.size})", style = MaterialTheme.typography.labelLarge)
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val picked = container.pickDirectoryDialog(strings.whitelistModeLabel)
                                        if (picked != null) container.toggleWhitelistedFolder(picked)
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.addMusicFolder)
                            }
                        }
                        settings.whitelistedFolders.forEach { wf ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(wf, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { container.toggleWhitelistedFolder(wf) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = strings.removeFolder)
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.minDurationLabel, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                0 to strings.minDurationOff,
                                15 to "15s",
                                30 to "30s",
                                60 to "60s"
                            ).forEach { (sec, label) ->
                                FilterChip(
                                    selected = settings.minTrackDurationSec == sec,
                                    onClick = { container.setMinTrackDurationSec(sec) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Text("${strings.hiddenTracksTitle} (${hiddenTracks.size})", style = MaterialTheme.typography.titleSmall)
                    if (hiddenTracks.isNotEmpty()) {
                        hiddenTracks.forEach { ht ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ht.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(ht.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                OutlinedButton(onClick = { container.unhideTrack(ht.id) }) {
                                    Text(strings.unhideTrack)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Playback & Sleep Timer
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Timer, null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.sleepTimerTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    if (sleepTimerRemainingMs != null) {
                        Text(
                            text = strings.sleepTimerRemaining(formatDurationMs(sleepTimerRemainingMs!!)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 15, 30, 45, 60).forEach { mins ->
                            FilterChip(
                                selected = mins == 0 && sleepTimerRemainingMs == null,
                                onClick = {
                                    if (mins == 0) container.playbackController.cancelSleepTimer()
                                    else container.playbackController.setSleepTimer(mins)
                                },
                                label = { Text(if (mins == 0) strings.sleepTimerOff else "${mins}m") }
                            )
                        }
                    }
                    HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.crossfadeLabel, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 2, 4, 6).forEach { sec ->
                                FilterChip(
                                    selected = settings.crossfadeSec == sec,
                                    onClick = { container.updateSettings { it.copy(crossfadeSec = sec) } },
                                    label = { Text(if (sec == 0) strings.minDurationOff else "${sec}s") }
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                    SyncSettingToggleRow(
                        label = strings.showSeekButtonsLabel,
                        checked = settings.showPlayerSeekButtons,
                        onCheckedChange = { v -> container.updateSettings { it.copy(showPlayerSeekButtons = v) } }
                    )
                    SyncSettingToggleRow(
                        label = strings.minimizeToTrayLabel,
                        checked = settings.minimizeToTray,
                        onCheckedChange = { v -> container.updateSettings { it.copy(minimizeToTray = v) } }
                    )
                }
            }
        }

        // Sync settings
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Sync, null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.syncSettingsSection, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }

                    val trimmedUrl = customSyncUrlDraft.trim()
                    val isUrlValid = trimmedUrl.isBlank() || trimmedUrl.startsWith("https://")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = deviceNameDraft,
                            onValueChange = { deviceNameDraft = it },
                            label = { Text(strings.deviceNameLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customSyncUrlDraft,
                            onValueChange = { customSyncUrlDraft = it },
                            label = { Text(strings.customSyncUrlLabel) },
                            isError = !isUrlValid,
                            supportingText = if (!isUrlValid) {
                                { Text(strings.invalidHttpsUrlHint) }
                            } else null,
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        Button(
                            enabled = isUrlValid,
                            onClick = {
                                container.updateSettings {
                                    it.copy(
                                        syncDeviceName = deviceNameDraft.trim().ifBlank { it.syncDeviceName },
                                        syncCustomServerBaseUrl = trimmedUrl.takeIf { u -> u.startsWith("https://") }
                                    )
                                }
                                container.showSnack(strings.save)
                            }
                        ) {
                            Text(strings.save)
                        }
                    }

                    SyncSettingToggleRow(
                        label = strings.syncListeningToggle,
                        checked = settings.syncListeningState,
                        onCheckedChange = { v -> container.updateSettings { it.copy(syncListeningState = v) } }
                    )
                    SyncSettingToggleRow(
                        label = strings.syncLibraryToggle,
                        checked = settings.syncLibraryTracks,
                        onCheckedChange = { v -> container.updateSettings { it.copy(syncLibraryTracks = v) } }
                    )
                    SyncSettingToggleRow(
                        label = strings.syncPlaylistsToggle,
                        checked = settings.syncPlaylists,
                        onCheckedChange = { v -> container.updateSettings { it.copy(syncPlaylists = v) } }
                    )
                    SyncSettingToggleRow(
                        label = strings.autoSyncToggle,
                        checked = settings.autoSyncForeground,
                        onCheckedChange = { v -> container.updateSettings { it.copy(autoSyncForeground = v) } }
                    )
                    SyncSettingToggleRow(
                        label = strings.lyricsCrowdsourceToggle,
                        checked = settings.lyricsCrowdsourceEnabled,
                        onCheckedChange = { v -> container.updateSettings { it.copy(lyricsCrowdsourceEnabled = v) } }
                    )
                    SyncSettingToggleRow(
                        label = strings.recoConsentToggle,
                        subtitle = strings.recoConsentDesc,
                        checked = settings.recoContributionEnabled,
                        onCheckedChange = { v -> container.setRecoContributionEnabled(v) }
                    )
                }
            }
        }

        item {
            DesktopLyricsSyncSettingsCard(container = container)
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(strings.featureGuideTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(strings.featureGuideSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Button(onClick = { showFeatureGuide = true }) {
                        Text(strings.featureGuideTitle)
                    }
                }
            }
        }
    }
}

/** Settings card that downloads the TinyASR model used by the on-device lyrics-sync pipeline. */
@Composable
private fun DesktopLyricsSyncSettingsCard(container: DesktopAppContainer) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()
    val syncState by container.lyricsSyncController.state.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth().testTag("desktop_lyrics_sync_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.lyricsSyncTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        strings.lyricsSyncSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SyncSettingToggleRow(
                label = strings.lyricsSyncPromptSettings,
                subtitle = strings.lyricsSyncPromptSettingsDesc,
                checked = settings.lyricsSyncPromptEnabled,
                onCheckedChange = { enabled ->
                    container.settingsStore.update { it.copy(lyricsSyncPromptEnabled = enabled) }
                },
                modifier = Modifier.testTag("desktop_lyrics_sync_prompt_switch")
            )

            if (syncState.isModelAvailable) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        strings.lyricsSyncModelReady,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                OutlinedButton(
                    onClick = {
                        isDownloading = true
                        statusMessage = null
                        scope.launch {
                            val ok = container.lyricsSyncController.downloadModel { ratio -> downloadProgress = ratio }
                            isDownloading = false
                            statusMessage = if (ok) strings.lyricsSyncModelReady else strings.lyricsSyncDownloadFailed
                        }
                    },
                    enabled = !isDownloading,
                    modifier = Modifier.testTag("lyrics_sync_download_model_btn")
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.lyricsSyncDownloadingModel)
                    } else {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.lyricsSyncDownloadModel)
                    }
                }
            }

            if (isDownloading) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            statusMessage?.let { message ->
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (!syncState.isNativeEngineAvailable) {
                Text(
                    strings.lyricsSyncNativeMissing,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun FilledTonalButtonCompat(
    label: String,
    onClick: () -> Unit
) {
    androidx.compose.material3.FilledTonalButton(onClick = onClick) {
        Icon(Icons.Filled.VisibilityOff, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}
