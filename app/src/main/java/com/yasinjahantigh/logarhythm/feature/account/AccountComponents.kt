package com.yasinjahantigh.logarhythm.feature.account

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountDevice
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountSummary
import com.yasinjahantigh.logarhythm.domain.sync.SyncPreferences
import com.yasinjahantigh.logarhythm.domain.sync.SyncQuickLoginCode
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

val ACCOUNT_AVATAR_PALETTE = listOf(
    "#D6B36E",
    "#8FA8C6",
    "#A8CFB5",
    "#C8957E",
    "#E5735C",
    "#9E8FD6",
    "#5EB3A6",
    "#E295B8"
)

fun parseAvatarColor(hex: String?): Color {
    val clean = hex?.trim().orEmpty()
    return runCatching { Color(android.graphics.Color.parseColor(clean)) }
        .getOrElse { Color(0xFFD6B36E) }
}

@Composable
fun ProfileAvatar(
    label: String,
    colorHex: String?,
    size: Dp = 56.dp
) {
    val bg = parseAvatarColor(colorHex)
    val initials = label.trim()
        .split(Regex("""\s+"""))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.take(1).uppercase() }
        .ifBlank { "♫" }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = Color(0xFF1A1107),
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.36f).sp
        )
    }
}

@Composable
fun SpotifyAccountCard(
    prefs: SyncPreferences,
    isBusy: Boolean,
    isSyncing: Boolean,
    revealedRecoveryCode: String?,
    accountDevices: List<SyncAccountDevice>,
    accountSummary: SyncAccountSummary?,
    quickLoginCode: SyncQuickLoginCode?,
    accountError: String?,
    accountNotice: String?,
    onRegister: (username: String, password: String, displayName: String, avatarColor: String, email: String) -> Unit,
    onLogin: (identifier: String, password: String) -> Unit,
    onClaimQuickLogin: (code: String) -> Unit,
    onRecoverLegacy: (code: String) -> Unit,
    onRequestReset: (identifier: String, contact: String, note: String) -> Unit,
    onCompleteReset: (identifier: String, resetCode: String, newPassword: String) -> Unit,
    onRefreshProfile: () -> Unit,
    onUpdateProfile: (displayName: String, username: String, avatarColor: String, bio: String, email: String) -> Unit,
    onChangePassword: (newPassword: String, currentPassword: String?, recoveryCode: String?, revokeOthers: Boolean) -> Unit,
    onRotateRecovery: () -> Unit,
    onCopyText: (String) -> Unit,
    onStoredRecoveryCode: () -> String?,
    onStartQuickLogin: () -> Unit,
    onDismissQuickLogin: () -> Unit,
    onRevokeDevice: (String) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: (allDevices: Boolean) -> Unit,
    onDeleteAccount: (password: String?, recoveryCode: String?) -> Unit,
    onClearMessages: () -> Unit
) {
    if (!prefs.hasAccount) {
        LoggedOutAccountCard(
            isBusy = isBusy,
            accountError = accountError,
            accountNotice = accountNotice,
            onRegister = onRegister,
            onLogin = onLogin,
            onClaimQuickLogin = onClaimQuickLogin,
            onRecoverLegacy = onRecoverLegacy,
            onRequestReset = onRequestReset,
            onCompleteReset = onCompleteReset,
            onClearMessages = onClearMessages
        )
    } else {
        LoggedInAccountHub(
            prefs = prefs,
            isBusy = isBusy,
            isSyncing = isSyncing,
            revealedRecoveryCode = revealedRecoveryCode,
            devices = accountDevices,
            summary = accountSummary,
            quickLoginCode = quickLoginCode,
            accountError = accountError,
            accountNotice = accountNotice,
            onRefreshProfile = onRefreshProfile,
            onUpdateProfile = onUpdateProfile,
            onChangePassword = onChangePassword,
            onRotateRecovery = onRotateRecovery,
            onCopyText = onCopyText,
            onStoredRecoveryCode = onStoredRecoveryCode,
            onStartQuickLogin = onStartQuickLogin,
            onDismissQuickLogin = onDismissQuickLogin,
            onRevokeDevice = onRevokeDevice,
            onSyncNow = onSyncNow,
            onSignOut = onSignOut,
            onDeleteAccount = onDeleteAccount,
            onClearMessages = onClearMessages
        )
    }
}

@Composable
private fun LoggedOutAccountCard(
    isBusy: Boolean,
    accountError: String?,
    accountNotice: String?,
    onRegister: (String, String, String, String, String) -> Unit,
    onLogin: (String, String) -> Unit,
    onClaimQuickLogin: (String) -> Unit,
    onRecoverLegacy: (String) -> Unit,
    onRequestReset: (String, String, String) -> Unit,
    onCompleteReset: (String, String, String) -> Unit,
    onClearMessages: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var isLoginTab by remember { mutableStateOf(false) }
    var showAltLogin by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var avatarColor by remember { mutableStateOf(ACCOUNT_AVATAR_PALETTE.first()) }

    var identifier by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var quickCode by remember { mutableStateOf("") }
    var recoveryInput by remember { mutableStateOf("") }

    if (showResetDialog) {
        ForgotPasswordDialog(
            initialIdentifier = identifier,
            isBusy = isBusy,
            accountNotice = accountNotice,
            accountError = accountError,
            onRequestReset = onRequestReset,
            onCompleteReset = { id, code, newPw ->
                onCompleteReset(id, code, newPw)
            },
            onDismiss = {
                showResetDialog = false
                onClearMessages()
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sync_account_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = cs.primary, modifier = Modifier.size(26.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.account_hero_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.account_hero_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            if (!accountError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = accountError,
                        color = cs.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
            if (accountNotice == "reset_requested") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.account_reset_requested_ok),
                        color = cs.onPrimaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !isLoginTab,
                    onClick = { isLoginTab = false; onClearMessages() },
                    label = { Text(stringResource(R.string.account_tab_signup)) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = isLoginTab,
                    onClick = { isLoginTab = true; onClearMessages() },
                    label = { Text(stringResource(R.string.account_tab_login)) },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!isLoginTab) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(48) },
                    label = { Text(stringResource(R.string.account_display_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.filter { c -> c.isLetterOrDigit() || c == '.' || c == '_' }.take(24) },
                    label = { Text(stringResource(R.string.account_username)) },
                    prefix = { Text("@") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(128) },
                    label = { Text(stringResource(R.string.account_password)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.take(120) },
                    label = { Text(stringResource(R.string.sync_account_email_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.account_avatar_color),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                    ACCOUNT_AVATAR_PALETTE.forEach { hex ->
                        val selected = avatarColor.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(if (selected) 26.dp else 22.dp)
                                .clip(CircleShape)
                                .background(parseAvatarColor(hex))
                                .then(
                                    if (selected) Modifier.border(2.dp, cs.onSurface, CircleShape) else Modifier
                                )
                                .clickable { avatarColor = hex }
                        )
                    }
                }
                Button(
                    onClick = { onRegister(username, password, displayName.ifBlank { username }, avatarColor, email) },
                    enabled = !isBusy && username.length >= 3 && password.length >= 6,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.onPrimary)
                    else Text(stringResource(R.string.account_signup_btn))
                }
            } else {
                OutlinedTextField(
                    value = identifier,
                    onValueChange = { identifier = it.take(120) },
                    label = { Text(stringResource(R.string.account_identifier_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = loginPassword,
                    onValueChange = { loginPassword = it.take(128) },
                    label = { Text(stringResource(R.string.account_password)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onLogin(identifier, loginPassword) },
                    enabled = !isBusy && identifier.isNotBlank() && loginPassword.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    if (isBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.onPrimary)
                    else Text(stringResource(R.string.account_login_btn))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { showResetDialog = true }) {
                        Text(stringResource(R.string.account_forgot_password))
                    }
                    TextButton(onClick = { showAltLogin = !showAltLogin }) {
                        Text(stringResource(R.string.account_other_login_options))
                    }
                }
                AnimatedVisibility(visible = showAltLogin) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = quickCode,
                                onValueChange = { quickCode = it.filter { c -> c.isDigit() }.take(6) },
                                label = { Text(stringResource(R.string.account_quick_login_input)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = { onClaimQuickLogin(quickCode) },
                                enabled = !isBusy && quickCode.length == 6
                            ) {
                                Text(stringResource(R.string.account_login_btn))
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = recoveryInput,
                                onValueChange = { recoveryInput = it.take(32) },
                                label = { Text("LG-XXXX-XXXX-XXXX") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onRecoverLegacy(recoveryInput) },
                                enabled = !isBusy && recoveryInput.trim().length >= 10
                            ) {
                                Text(stringResource(R.string.sync_account_recover_btn))
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.account_jam_multi_note),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun LoggedInAccountHub(
    prefs: SyncPreferences,
    isBusy: Boolean,
    isSyncing: Boolean,
    revealedRecoveryCode: String?,
    devices: List<SyncAccountDevice>,
    summary: SyncAccountSummary?,
    quickLoginCode: SyncQuickLoginCode?,
    accountError: String?,
    accountNotice: String?,
    onRefreshProfile: () -> Unit,
    onUpdateProfile: (String, String, String, String, String) -> Unit,
    onChangePassword: (String, String?, String?, Boolean) -> Unit,
    onRotateRecovery: () -> Unit,
    onCopyText: (String) -> Unit,
    onStoredRecoveryCode: () -> String?,
    onStartQuickLogin: () -> Unit,
    onDismissQuickLogin: () -> Unit,
    onRevokeDevice: (String) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: (Boolean) -> Unit,
    onDeleteAccount: (String?, String?) -> Unit,
    onClearMessages: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var showEditProfile by remember { mutableStateOf(false) }
    var showSecurity by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(prefs.accountId) {
        onRefreshProfile()
    }

    if (showEditProfile) {
        EditProfileDialog(
            prefs = prefs,
            isBusy = isBusy,
            onSave = { dn, un, col, bio, em ->
                onUpdateProfile(dn, un, col, bio, em)
                showEditProfile = false
            },
            onDismiss = { showEditProfile = false }
        )
    }

    if (showSecurity) {
        SecurityDialog(
            hasPassword = prefs.accountHasPassword,
            revealedOrPreview = revealedRecoveryCode ?: prefs.recoveryCodePreview.orEmpty(),
            isBusy = isBusy,
            onChangePassword = { newPw, curPw, rec, revOthers ->
                onChangePassword(newPw, curPw, rec, revOthers)
                showSecurity = false
            },
            onCopyCode = {
                val raw = onStoredRecoveryCode() ?: revealedRecoveryCode ?: return@SecurityDialog
                onCopyText(raw)
            },
            onRotateCode = onRotateRecovery,
            onDismiss = { showSecurity = false }
        )
    }

    if (showDevices) {
        DevicesDialog(
            devices = devices,
            onRevoke = onRevokeDevice,
            onSignOutAll = {
                showDevices = false
                onSignOut(true)
            },
            onDismiss = { showDevices = false }
        )
    }

    if (quickLoginCode != null) {
        QuickLoginCodeDialog(
            code = quickLoginCode,
            onCopy = { onCopyText(quickLoginCode.code) },
            onDismiss = onDismissQuickLogin
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text(stringResource(R.string.sync_account_sign_out_title)) },
            text = { Text(stringResource(R.string.sync_account_sign_out_body)) },
            confirmButton = {
                Button(onClick = { showSignOutConfirm = false; onSignOut(false) }) {
                    Text(stringResource(R.string.sync_account_sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showDeleteConfirm) {
        var pwConfirm by remember { mutableStateOf("") }
        var deleteWord by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.account_delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.account_delete_body), style = MaterialTheme.typography.bodySmall)
                    if (prefs.accountHasPassword) {
                        OutlinedTextField(
                            value = pwConfirm,
                            onValueChange = { pwConfirm = it },
                            label = { Text(stringResource(R.string.account_password)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = deleteWord,
                        onValueChange = { deleteWord = it },
                        label = { Text(stringResource(R.string.account_delete_type_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                    enabled = deleteWord.trim().equals("DELETE", ignoreCase = true) && (!prefs.accountHasPassword || pwConfirm.isNotBlank()),
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount(pwConfirm.takeIf { it.isNotBlank() }, onStoredRecoveryCode())
                    }
                ) {
                    Text(stringResource(R.string.account_delete_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    val displayLabel = prefs.accountDisplayName?.takeIf { it.isNotBlank() }
        ?: prefs.accountUsername?.let { "@$it" }
        ?: prefs.accountEmail
        ?: stringResource(R.string.sync_account_title)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sync_account_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Profile Hero Banner
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProfileAvatar(
                    label = displayLabel,
                    colorHex = prefs.accountAvatarColor,
                    size = 56.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!prefs.accountUsername.isNullOrBlank()) {
                        Text(
                            text = "@${prefs.accountUsername}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary
                        )
                    } else if (!prefs.accountEmail.isNullOrBlank()) {
                        Text(
                            text = prefs.accountEmail!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                    if (!prefs.accountBio.isNullOrBlank()) {
                        Text(
                            text = prefs.accountBio!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(shape = CircleShape, color = cs.primaryContainer) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.CloudDone, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(R.string.sync_account_status_active),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onPrimaryContainer
                        )
                    }
                }
            }

            if (!accountError.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(10.dp), color = cs.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(accountError, color = cs.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                }
            }
            if (accountNotice == "saved" || accountNotice == "password_updated") {
                Surface(shape = RoundedCornerShape(10.dp), color = cs.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(if (accountNotice == "saved") R.string.account_saved_ok else R.string.account_password_updated),
                        color = cs.onTertiaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Legacy upgrade prompt
            if (!prefs.accountHasPassword || prefs.accountUsername.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSecurity = true }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Key, null, tint = cs.onSecondaryContainer)
                        Text(
                            text = stringResource(R.string.account_upgrade_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Revealed recovery code right after signup / rotation
            if (!revealedRecoveryCode.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = revealedRecoveryCode,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(onClick = { onCopyText(revealedRecoveryCode) }) {
                                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.sync_account_copy_code))
                            }
                        }
                        Text(
                            text = stringResource(R.string.sync_account_recovery_warning),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // Cloud stats strip
            if (summary != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniStatTile(summary.playlistsCount.toString(), stringResource(R.string.account_stat_playlists), Modifier.weight(1f))
                    MiniStatTile(summary.favoritesCount.toString(), stringResource(R.string.account_stat_favorites), Modifier.weight(1f))
                    MiniStatTile(summary.playEventsCount.toString(), stringResource(R.string.account_stat_plays), Modifier.weight(1f))
                    MiniStatTile(summary.devicesCount.coerceAtLeast(devices.size).toString(), stringResource(R.string.account_stat_devices), Modifier.weight(1f))
                }
            }

            Button(
                onClick = onSyncNow,
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSyncing) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = cs.onPrimary)
                else Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.sync_account_sync_now))
            }

            if (prefs.lastAccountSyncAtMs > 0L) {
                Text(
                    text = stringResource(R.string.account_last_sync, formatShortTime(prefs.lastAccountSyncAtMs)),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

            AccountActionRow(Icons.Rounded.Edit, stringResource(R.string.account_edit_profile)) { showEditProfile = true }
            AccountActionRow(Icons.Rounded.QrCode2, stringResource(R.string.account_quick_login_start)) { onStartQuickLogin() }
            AccountActionRow(Icons.Rounded.Devices, stringResource(R.string.account_devices_title)) { onRefreshProfile(); showDevices = true }
            AccountActionRow(Icons.Rounded.Key, stringResource(R.string.account_security_title)) { showSecurity = true }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showSignOutConfirm = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Logout, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sync_account_sign_out), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = cs.error)
                ) {
                    Icon(Icons.Rounded.DeleteForever, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.account_delete_btn))
                }
            }

            Text(
                text = stringResource(R.string.account_jam_multi_note),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MiniStatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AccountActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ForgotPasswordDialog(
    initialIdentifier: String,
    isBusy: Boolean,
    accountNotice: String?,
    accountError: String?,
    onRequestReset: (String, String, String) -> Unit,
    onCompleteReset: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var hasCode by remember { mutableStateOf(false) }
    var ident by remember { mutableStateOf(initialIdentifier) }
    var contact by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var resetCode by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.LockReset, null) },
        title = { Text(stringResource(R.string.account_forgot_password)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !hasCode,
                        onClick = { hasCode = false },
                        label = { Text(stringResource(R.string.account_reset_tab_request)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = hasCode,
                        onClick = { hasCode = true },
                        label = { Text(stringResource(R.string.account_reset_tab_code)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!accountError.isNullOrBlank()) {
                    Text(accountError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (accountNotice == "reset_requested") {
                    Text(stringResource(R.string.account_reset_requested_ok), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = ident,
                    onValueChange = { ident = it.take(120) },
                    label = { Text(stringResource(R.string.account_identifier_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!hasCode) {
                    OutlinedTextField(
                        value = contact,
                        onValueChange = { contact = it.take(120) },
                        label = { Text(stringResource(R.string.account_reset_contact_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(300) },
                        label = { Text(stringResource(R.string.account_reset_note_hint)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = resetCode,
                        onValueChange = { resetCode = it.take(24) },
                        label = { Text("RST-XXXX-XXXX") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it.take(128) },
                        label = { Text(stringResource(R.string.account_new_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && ident.isNotBlank() && (!hasCode || (resetCode.trim().length >= 6 && newPw.length >= 6)),
                onClick = {
                    if (!hasCode) onRequestReset(ident, contact, note)
                    else onCompleteReset(ident, resetCode, newPw)
                }
            ) {
                Text(stringResource(if (!hasCode) R.string.account_reset_send_btn else R.string.account_reset_apply_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun EditProfileDialog(
    prefs: SyncPreferences,
    isBusy: Boolean,
    onSave: (String, String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var displayName by remember { mutableStateOf(prefs.accountDisplayName.orEmpty()) }
    var username by remember { mutableStateOf(prefs.accountUsername.orEmpty()) }
    var colorHex by remember { mutableStateOf(prefs.accountAvatarColor ?: ACCOUNT_AVATAR_PALETTE.first()) }
    var bio by remember { mutableStateOf(prefs.accountBio.orEmpty()) }
    var email by remember { mutableStateOf(prefs.accountEmail.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_edit_profile)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileAvatar(displayName.ifBlank { username }, colorHex, size = 44.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ACCOUNT_AVATAR_PALETTE.forEach { hex ->
                            val sel = colorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(if (sel) 24.dp else 20.dp)
                                    .clip(CircleShape)
                                    .background(parseAvatarColor(hex))
                                    .then(if (sel) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                    .clickable { colorHex = hex }
                            )
                        }
                    }
                }
                OutlinedTextField(value = displayName, onValueChange = { displayName = it.take(48) }, label = { Text(stringResource(R.string.account_display_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it.filter { c -> c.isLetterOrDigit() || c == '.' || c == '_' }.take(24) }, prefix = { Text("@") }, label = { Text(stringResource(R.string.account_username)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bio, onValueChange = { bio = it.take(180) }, label = { Text(stringResource(R.string.account_bio)) }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it.take(120) }, label = { Text(stringResource(R.string.sync_account_email_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = !isBusy, onClick = { onSave(displayName, username, colorHex, bio, email) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun SecurityDialog(
    hasPassword: Boolean,
    revealedOrPreview: String,
    isBusy: Boolean,
    onChangePassword: (String, String?, String?, Boolean) -> Unit,
    onCopyCode: () -> Unit,
    onRotateCode: () -> Unit,
    onDismiss: () -> Unit
) {
    var curPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_security_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasPassword) {
                    OutlinedTextField(
                        value = curPw,
                        onValueChange = { curPw = it },
                        label = { Text(stringResource(R.string.account_current_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it },
                    label = { Text(stringResource(R.string.account_new_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider()
                Text(stringResource(R.string.account_backup_key_label), style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(revealedOrPreview.ifBlank { "LG-••••-••••" }, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onCopyCode) { Icon(Icons.Rounded.ContentCopy, null) }
                    IconButton(onClick = onRotateCode) { Icon(Icons.Rounded.Refresh, null) }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && newPw.length >= 6 && (!hasPassword || curPw.isNotBlank()),
                onClick = { onChangePassword(newPw, curPw.takeIf { it.isNotBlank() }, null, false) }
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun DevicesDialog(
    devices: List<SyncAccountDevice>,
    onRevoke: (String) -> Unit,
    onSignOutAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_devices_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                devices.forEach { d ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                if (d.platform.equals("desktop", ignoreCase = true)) Icons.Rounded.Laptop else Icons.Rounded.Smartphone,
                                contentDescription = null
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(d.deviceName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = (if (d.isCurrent) stringResource(R.string.account_device_current) + " · " else "") + formatShortTime(d.lastSeenMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!d.isCurrent) {
                                TextButton(onClick = { onRevoke(d.id) }) {
                                    Text(stringResource(R.string.account_device_revoke), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSignOutAll) {
                Text(stringResource(R.string.account_sign_out_all), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun QuickLoginCodeDialog(
    code: SyncQuickLoginCode,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(code.code) {
        while (nowMs < code.expiresAtMs) {
            delay(1000)
            nowMs = System.currentTimeMillis()
        }
    }
    val remainingSec = ((code.expiresAtMs - nowMs).coerceAtLeast(0L) / 1000L)
    val formatted = "%d:%02d".format(remainingSec / 60, remainingSec % 60)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.account_quick_login_start)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.account_quick_login_desc), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Text(
                    text = code.code.chunked(3).joinToString(" "),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(stringResource(R.string.sync_qr_expires_in, formatted), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = onCopy) { Text(stringResource(R.string.sync_account_copy_code)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

private fun formatShortTime(ms: Long): String {
    if (ms <= 0L) return ""
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))
    }.getOrDefault("")
}
