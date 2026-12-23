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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

private enum class DesktopSettingsTab {
    ACCOUNT,
    APPEARANCE,
    LIBRARY,
    PLAYBACK,
    SYNC_ABOUT
}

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
    var activeTab by remember { mutableStateOf(DesktopSettingsTab.ACCOUNT) }
    val allTracks by container.database.tracks.collectAsState()
    val isFaUi = settings.language == "fa"

    if (showFeatureGuide) {
        DesktopFeatureGuideDialog(
            strings = strings,
            isPersian = isFaUi,
            onDismiss = { showFeatureGuide = false }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(strings.settingsTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        DesktopSettingsTab.ACCOUNT to (if (isFaUi) "حساب" else "Account"),
                        DesktopSettingsTab.APPEARANCE to (if (isFaUi) "ظاهر و زبان" else "Appearance"),
                        DesktopSettingsTab.PLAYBACK to (if (isFaUi) "پخش" else "Playback"),
                        DesktopSettingsTab.LIBRARY to (if (isFaUi) "کتابخانه و پوشه‌ها" else "Library"),
                        DesktopSettingsTab.SYNC_ABOUT to (if (isFaUi) "همگام‌سازی و درباره" else "Sync & About")
                    ).forEach { (tab, label) ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        // Unified Spotify-Style Account Section (Username/Password, Quick Login, Manual Reset & Recovery)
        if (activeTab == DesktopSettingsTab.ACCOUNT) {
            item {
            val isFa = settings.language == "fa"
            var isLoginMode by remember { mutableStateOf(true) }
            var displayNameInput by remember { mutableStateOf("") }
            var usernameInput by remember { mutableStateOf("") }
            var passwordInput by remember { mutableStateOf("") }
            var identifierInput by remember { mutableStateOf("") }
            var quickCodeInput by remember { mutableStateOf("") }
            var showResetBox by remember { mutableStateOf(false) }
            var resetContact by remember { mutableStateOf("") }
            var resetNote by remember { mutableStateOf("") }
            var resetCodeInput by remember { mutableStateOf("") }
            var resetNewPw by remember { mutableStateOf("") }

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

                    if (!syncState.accountError.isNullOrBlank()) {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                            Text(syncState.accountError!!, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                    if (syncState.accountNotice == "reset_requested") {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (isFa) "درخواستت ثبت شد! به‌محض تایید ادمین، کد ریست ارسال می‌شود." else "Reset request submitted! Once approved, your reset code will be sent.",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    val accountId = settings.syncAccountId
                    if (accountId.isNullOrBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = isLoginMode, onClick = { isLoginMode = true; container.syncManager.clearAccountMessages() }, label = { Text(if (isFa) "ورود" else "Log In") })
                            FilterChip(selected = !isLoginMode, onClick = { isLoginMode = false; container.syncManager.clearAccountMessages() }, label = { Text(if (isFa) "ساخت حساب" else "Sign Up") })
                            FilterChip(selected = showResetBox, onClick = { showResetBox = !showResetBox }, label = { Text(if (isFa) "فراموشی رمز" else "Reset Password") })
                        }

                        if (showResetBox) {
                            OutlinedTextField(value = identifierInput, onValueChange = { identifierInput = it }, label = { Text(if (isFa) "نام کاربری یا ایمیل" else "Username or email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(value = resetContact, onValueChange = { resetContact = it }, label = { Text(if (isFa) "راه ارتباطی (اختیاری)" else "Contact (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = resetNote, onValueChange = { resetNote = it }, label = { Text(if (isFa) "توضیح (اختیاری)" else "Note (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
                                FilledTonalButton(enabled = !syncState.isAccountBusy && identifierInput.isNotBlank(), onClick = { scope.launch { container.syncManager.requestPasswordReset(identifierInput, resetContact, resetNote) } }) {
                                    Text(if (isFa) "ارسال درخواست" else "Request")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(value = resetCodeInput, onValueChange = { resetCodeInput = it }, label = { Text("RST-XXXX-XXXX") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = resetNewPw, onValueChange = { resetNewPw = it }, label = { Text(if (isFa) "رمز جدید" else "New password") }, singleLine = true, modifier = Modifier.weight(1f))
                                Button(enabled = !syncState.isAccountBusy && identifierInput.isNotBlank() && resetCodeInput.length >= 6 && resetNewPw.length >= 6, onClick = { scope.launch { container.syncManager.completePasswordReset(identifierInput, resetCodeInput, resetNewPw) } }) {
                                    Text(if (isFa) "تغییر رمز و ورود" else "Reset")
                                }
                            }
                        } else if (!isLoginMode) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(value = displayNameInput, onValueChange = { displayNameInput = it }, label = { Text(if (isFa) "نام نمایشی" else "Display name") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = usernameInput, onValueChange = { usernameInput = it.filter { c -> c.isLetterOrDigit() || c == '.' || c == '_' } }, prefix = { Text("@") }, label = { Text(if (isFa) "نام کاربری" else "Username") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = passwordInput, onValueChange = { passwordInput = it }, label = { Text(if (isFa) "رمز عبور (حداقل ۶ کاراکتر)" else "Password (min 6)") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = accountEmailInput, onValueChange = { accountEmailInput = it }, label = { Text(if (isFa) "ایمیل (اختیاری)" else "Email (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
                                Button(
                                    onClick = { scope.launch { container.syncManager.registerAccount(usernameInput, passwordInput, displayNameInput.ifBlank { usernameInput }, email = accountEmailInput) } },
                                    enabled = !syncState.isAccountBusy && usernameInput.length >= 3 && passwordInput.length >= 6
                                ) {
                                    Text(strings.accountCreateBtn)
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = identifierInput, onValueChange = { identifierInput = it }, label = { Text(if (isFa) "نام کاربری یا ایمیل" else "Username or email") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = passwordInput, onValueChange = { passwordInput = it }, label = { Text(if (isFa) "رمز عبور" else "Password") }, singleLine = true, modifier = Modifier.weight(1f))
                                Button(
                                    onClick = { scope.launch { container.syncManager.loginAccount(identifierInput, passwordInput) } },
                                    enabled = !syncState.isAccountBusy && identifierInput.isNotBlank() && passwordInput.isNotBlank()
                                ) {
                                    Text(if (isFa) "ورود" else "Log In")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = quickCodeInput, onValueChange = { quickCodeInput = it.filter { c -> c.isDigit() }.take(6) }, label = { Text(if (isFa) "کد ورود سریع ۶ رقمی از گوشی" else "6-digit Quick Login from Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                                FilledTonalButton(enabled = !syncState.isAccountBusy && quickCodeInput.length == 6, onClick = { scope.launch { container.syncManager.claimQuickLogin(quickCodeInput) } }) {
                                    Text(if (isFa) "ورود سریع" else "Quick Login")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = recoverCodeInput, onValueChange = { recoverCodeInput = it }, placeholder = { Text("LG-XXXX-XXXX-XXXX") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedButton(enabled = !syncState.isAccountBusy && recoverCodeInput.trim().length >= 10, onClick = { scope.launch { container.syncManager.recoverAccount(recoverCodeInput) } }) {
                                    Text(strings.accountRecoverBtn)
                                }
                            }
                        }
                    } else {
                        val shownName = settings.syncAccountDisplayName?.takeIf { it.isNotBlank() }
                            ?: settings.syncAccountUsername?.let { "@$it" }
                            ?: settings.syncAccountEmail
                            ?: accountId.take(10)
                        LaunchedEffect(accountId) { container.syncManager.refreshAccountProfile() }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(shownName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (!settings.syncAccountUsername.isNullOrBlank()) {
                                    Text("@${settings.syncAccountUsername}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                                syncState.accountSummary?.let { sum ->
                                    Text(
                                        "${sum.playlistsCount} playlists · ${sum.favoritesCount} favorites · ${sum.playEventsCount} plays · ${sum.devicesCount} devices",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        syncState.quickLoginCode?.let { ql ->
                            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text((if (isFa) "کد ورود سریع: " else "Quick login code: ") + ql.code, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { container.syncManager.dismissQuickLoginCode() }) { Text("OK") }
                                }
                            }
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
                            FilledTonalButton(onClick = { scope.launch { container.syncManager.syncAccountNow(silent = false) } }, enabled = !syncState.isAccountSyncing) {
                                Text(strings.accountSyncNow)
                            }
                            OutlinedButton(onClick = { scope.launch { container.syncManager.startQuickLogin() } }) {
                                Text(if (isFa) "کد ورود سریع" else "Link Phone")
                            }
                            OutlinedButton(onClick = { container.syncManager.signOutAccount(false) }) {
                                Text(strings.accountSignOut)
                            }
                        }
                    }
                    Text(
                        if (isFa) "لایو جم و همگام‌سازی با دوستان همچنان با اکانت‌های جداگانه هم کار می‌کنه." else "Live Jam & Sync also work with separate accounts for listening with friends.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        }

        // About & Updates
        if (activeTab == DesktopSettingsTab.SYNC_ABOUT) {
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
        }

        // Appearance & Language
        if (activeTab == DesktopSettingsTab.APPEARANCE) {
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
        }

        // Music folders & download folder
        if (activeTab == DesktopSettingsTab.LIBRARY) {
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
        }

        // Playback & Sleep Timer
        if (activeTab == DesktopSettingsTab.PLAYBACK) {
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
                    HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val currentRgMode = com.yasinjahantigh.logarhythm.domain.playback.ReplayGainMode.from(settings.replayGainMode)
                        Text("ReplayGain", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                com.yasinjahantigh.logarhythm.domain.playback.ReplayGainMode.OFF to strings.sleepTimerOff,
                                com.yasinjahantigh.logarhythm.domain.playback.ReplayGainMode.TRACK to "Track",
                                com.yasinjahantigh.logarhythm.domain.playback.ReplayGainMode.ALBUM to "Album"
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = currentRgMode == mode,
                                    onClick = { container.playbackController.setReplayGainMode(mode) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SyncSettingToggleRow(
                            label = "Equalizer (10-Band, MP3/M4A/AAC/WAV)",
                            checked = settings.eqEnabled,
                            onCheckedChange = { enabled ->
                                container.playbackController.setEqualizer(enabled, settings.eqBandsDb)
                            }
                        )
                        if (settings.eqEnabled) {
                            val presets = listOf(
                                "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
                                "Bass Boost" to listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
                                "Vocal" to listOf(-2f, -1f, 0f, 2f, 4f, 4f, 3f, 1f, 0f, -1f),
                                "Rock" to listOf(4f, 3f, 1f, -1f, -1f, 1f, 3f, 4f, 4f, 3f),
                                "Electronic" to listOf(5f, 4f, 1f, 0f, -1f, 1f, 2f, 4f, 5f, 4f),
                                "Acoustic" to listOf(2f, 2f, 1f, 0f, 1f, 2f, 2f, 3f, 2f, 1f)
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                presets.forEach { (name, bands) ->
                                    FilterChip(
                                        selected = settings.eqBandsDb == bands,
                                        onClick = { container.playbackController.setEqualizer(true, bands) },
                                        label = { Text(name) }
                                    )
                                }
                            }
                            val bandLabels = listOf("32", "64", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                bandLabels.forEachIndexed { idx, freq ->
                                    val db = settings.eqBandsDb.getOrNull(idx) ?: 0f
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = freq,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.width(34.dp)
                                        )
                                        Slider(
                                            value = db,
                                            onValueChange = { nextDb ->
                                                val next = settings.eqBandsDb.toMutableList().apply {
                                                    while (size < 10) add(0f)
                                                    set(idx, nextDb.coerceIn(-12f, 12f))
                                                }
                                                container.playbackController.setEqualizer(true, next)
                                            },
                                            valueRange = -12f..12f,
                                            modifier = Modifier.weight(1f).height(24.dp)
                                        )
                                        Text(
                                            text = "${if (db > 0f) "+" else ""}${db.toInt()}dB",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.width(42.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Sync settings
        if (activeTab == DesktopSettingsTab.SYNC_ABOUT) {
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
        }

        if (activeTab == DesktopSettingsTab.PLAYBACK) {
            item {
                DesktopLyricsSyncSettingsCard(container = container)
            }
        }

        if (activeTab == DesktopSettingsTab.SYNC_ABOUT) {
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
