package com.yasinjahantigh.logarhythm.feature.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.ai.AiProvider
import com.yasinjahantigh.logarhythm.data.datastore.UiVisibilityToggle
import com.yasinjahantigh.logarhythm.data.update.UpdateState
import com.yasinjahantigh.logarhythm.ui.components.FeatureGuideSheet
import com.yasinjahantigh.logarhythm.ui.components.formatCount
import com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding
import com.yasinjahantigh.logarhythm.ui.designsystem.bounceOnPress
import com.yasinjahantigh.logarhythm.ui.designsystem.staggeredEntrance

private enum class SettingsCategory(
    val titleRes: Int,
    val icon: ImageVector,
    val accentHex: Long
) {
    ACCOUNT(R.string.settings_category_account, Icons.Filled.Person, 0xFF3B82F6),
    APPEARANCE(R.string.settings_category_appearance, Icons.Filled.ColorLens, 0xFFEC4899),
    CUSTOMIZATION(R.string.settings_category_customization, Icons.Filled.Tune, 0xFF8B5CF6),
    PLAYBACK(R.string.settings_category_playback, Icons.AutoMirrored.Filled.VolumeUp, 0xFF10B981),
    LIBRARY(R.string.settings_category_library, Icons.Filled.LibraryMusic, 0xFFF59E0B),
    LYRICS(R.string.settings_category_lyrics, Icons.Filled.Lyrics, 0xFF06B6D4),
    LYRICS_SYNC(R.string.settings_category_lyrics_sync, Icons.Filled.AutoFixHigh, 0xFF6366F1),
    AI_DATA(R.string.settings_category_ai, Icons.Filled.AutoAwesome, 0xFFA855F7),
    PRIVACY_FEEDBACK(R.string.settings_category_privacy_feedback, Icons.Filled.Shield, 0xFF14B8A6),
    ABOUT(R.string.settings_category_about, Icons.Filled.Info, 0xFF64748B)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onNavigateToStats: () -> Unit = {},
    onNavigateToEqualizer: () -> Unit = {},
    onNavigateToLibraryTools: () -> Unit = {},
    onNavigateToTheme: () -> Unit = {},
    onNavigateToDownload: () -> Unit = {},
    onNavigateToSync: () -> Unit = {},
    onNavigateToInbox: () -> Unit = {},
    onNavigateToWrapped: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val themeStyle by viewModel.themeStyle.collectAsStateWithLifecycle()
    val cornerRoundness by viewModel.cornerRoundness.collectAsStateWithLifecycle()
    val isCompactMiniPlayer by viewModel.isCompactMiniPlayer.collectAsStateWithLifecycle()
    val minTrackLengthSec by viewModel.minTrackLengthSec.collectAsStateWithLifecycle()
    val excludedFolders by viewModel.excludedFolders.collectAsStateWithLifecycle()
    val showSystemAudio by viewModel.showSystemAudio.collectAsStateWithLifecycle()
    val allFolders by viewModel.allFolders.collectAsStateWithLifecycle()
    val isLrclibEnabled by viewModel.isLrclibEnabled.collectAsStateWithLifecycle()
    val isGeniusEnabled by viewModel.isGeniusEnabled.collectAsStateWithLifecycle()
    val isNeteaseEnabled by viewModel.isNeteaseEnabled.collectAsStateWithLifecycle()
    val isKugouEnabled by viewModel.isKugouEnabled.collectAsStateWithLifecycle()
    val isLyricsOvhEnabled by viewModel.isLyricsOvhEnabled.collectAsStateWithLifecycle()
    val isCustomLyricsEnabled by viewModel.isCustomLyricsEnabled.collectAsStateWithLifecycle()
    val customLyricsUrl by viewModel.customLyricsUrl.collectAsStateWithLifecycle()
    val sourceTestResults by viewModel.sourceTestResults.collectAsStateWithLifecycle()
    val isTestingSources by viewModel.isTestingSources.collectAsStateWithLifecycle()
    val isLyricsSyncEnabled by viewModel.isLyricsSyncEnabled.collectAsStateWithLifecycle()
    val isLyricsSyncFallbackEnabled by viewModel.isLyricsSyncFallbackEnabled.collectAsStateWithLifecycle()
    val isLyricsSyncPromptEnabled by viewModel.isLyricsSyncPromptEnabled.collectAsStateWithLifecycle()
    val isTinyasrModelDownloaded by viewModel.isTinyasrModelDownloaded.collectAsStateWithLifecycle()
    val tinyasrDownloadProgress by viewModel.tinyasrDownloadProgress.collectAsStateWithLifecycle()
    val isDownloadingModel by viewModel.isDownloadingModel.collectAsStateWithLifecycle()
    val fadeSec by viewModel.fadeSec.collectAsStateWithLifecycle()
    val skipSilence by viewModel.skipSilence.collectAsStateWithLifecycle()
    val replayGainMode by viewModel.replayGainMode.collectAsStateWithLifecycle()
    val replayGainPreampDb by viewModel.replayGainPreampDb.collectAsStateWithLifecycle()
    val resumeOnHeadset by viewModel.resumeOnHeadset.collectAsStateWithLifecycle()
    val privateSession by viewModel.privateSession.collectAsStateWithLifecycle()
    val doubleTapSeek by viewModel.doubleTapSeek.collectAsStateWithLifecycle()
    val folderWhitelistMode by viewModel.folderWhitelistMode.collectAsStateWithLifecycle()
    val whitelistedFolders by viewModel.whitelistedFolders.collectAsStateWithLifecycle()
    val splitArtists by viewModel.splitArtists.collectAsStateWithLifecycle()
    val artistSeparators by viewModel.artistSeparators.collectAsStateWithLifecycle()
    val artistNeverSplit by viewModel.artistNeverSplit.collectAsStateWithLifecycle()
    val hiddenLyrics by viewModel.hiddenLyricsTracks.collectAsStateWithLifecycle()
    val hiddenTracks by viewModel.hiddenTracks.collectAsStateWithLifecycle()
    val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
    val aiTestState by viewModel.aiTestState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val latestRelease by viewModel.latestRelease.collectAsStateWithLifecycle()
    val autoCheckEnabled by viewModel.autoCheckEnabled.collectAsStateWithLifecycle()
    val crashReportsEnabled by viewModel.crashReportsEnabled.collectAsStateWithLifecycle()
    val weeklyStatsEnabled by viewModel.weeklyStatsEnabled.collectAsStateWithLifecycle()
    val lyricsCrowdsourceEnabled by viewModel.lyricsCrowdsourceEnabled.collectAsStateWithLifecycle()
    val recoContributionEnabled by viewModel.recoContributionEnabled.collectAsStateWithLifecycle()
    val totalDeviceInstalls by viewModel.totalDeviceInstalls.collectAsStateWithLifecycle()
    val uiVisibility by viewModel.uiVisibility.collectAsStateWithLifecycle()
    val isFloatingModeActive by viewModel.isFloatingModeActive.collectAsStateWithLifecycle()
    val floatingLyricsPrefs by viewModel.floatingLyricsPrefs.collectAsStateWithLifecycle()
    val syncPrefs by viewModel.syncPreferences.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val syncPeerCount by viewModel.syncPeerCount.collectAsStateWithLifecycle()
    val onToggleFloatingMode = com.yasinjahantigh.logarhythm.feature.floating.rememberFloatingModeController(
        isFloatingActive = isFloatingModeActive,
        onToggleFloating = viewModel::toggleFloatingMode,
        onStartFloating = viewModel::startFloatingMode
    )
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, context.getString(it.res, *it.args.toTypedArray()), Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }

    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showResetUiConfirm by remember { mutableStateOf(false) }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::backupTo) }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) pendingRestoreUri = uri }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text(stringResource(R.string.settings_restore_confirm_title)) },
            text = { Text(stringResource(R.string.settings_restore_confirm_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRestoreUri = null
                        viewModel.restoreFrom(uri)
                    }
                ) { Text(stringResource(R.string.settings_restore_action)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showResetUiConfirm) {
        AlertDialog(
            onDismissRequest = { showResetUiConfirm = false },
            title = { Text(stringResource(R.string.settings_ui_reset_confirm_title)) },
            text = { Text(stringResource(R.string.settings_ui_reset_confirm_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetUiConfirm = false
                        viewModel.resetUiVisibilityDefaults()
                    }
                ) { Text(stringResource(R.string.settings_reset_default)) }
            },
            dismissButton = {
                TextButton(onClick = { showResetUiConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    val exportPlaylistsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(viewModel::exportPlaylists) }
    val importPlaylistsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.importPlaylists(uris) }

    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = selectedCategoryName?.let { name ->
        SettingsCategory.entries.firstOrNull { it.name == name }
    }

    var showFadeDialog by remember { mutableStateOf(false) }
    var showReplayGainDialog by remember { mutableStateOf(false) }
    var showPreampDialog by remember { mutableStateOf(false) }
    var showSeparatorsDialog by remember { mutableStateOf(false) }
    var showNeverSplitDialog by remember { mutableStateOf(false) }
    var showHiddenLyricsDialog by remember { mutableStateOf(false) }
    var showHiddenTracksDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showCornerDialog by remember { mutableStateOf(false) }
    var showMinLengthDialog by remember { mutableStateOf(false) }
    var showFoldersDialog by remember { mutableStateOf(false) }
    var showCustomLyricsDialog by remember { mutableStateOf(false) }
    var showLyricsTestDialog by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    var showFeatureGuide by remember { mutableStateOf(false) }
    var showSuggestionsDialog by remember { mutableStateOf(false) }
    var showBugReportSheet by remember { mutableStateOf(false) }
    var showDiagnosticLogsSheet by remember { mutableStateOf(false) }
    var showLicensesSheet by remember { mutableStateOf(false) }

    if (showAiDialog) {
        AiSettingsDialog(
            settings = aiSettings,
            testState = aiTestState,
            onTest = viewModel::testAiConnection,
            onSave = { provider, baseUrl, model, apiKey ->
                viewModel.saveAiSettings(provider, baseUrl, model, apiKey) {
                    showAiDialog = false
                }
            },
            onClearKey = {
                viewModel.clearAiKey()
                viewModel.resetAiTestState()
            },
            onDismiss = {
                viewModel.resetAiTestState()
                showAiDialog = false
            },
            onClearTestState = viewModel::resetAiTestState
        )
    }

    if (showLanguageDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_language_title),
            options = listOf(
                "system" to stringResource(R.string.settings_language_system),
                "en" to stringResource(R.string.settings_language_english),
                "fa" to stringResource(R.string.settings_language_persian)
            ),
            selectedKey = appLanguage,
            onSelectKey = { language ->
                viewModel.setAppLanguage(
                    language = language,
                    onSaved = { context.findActivity()?.recreate() },
                    onFailure = {
                        Toast.makeText(context, context.getString(R.string.settings_language_save_failed), Toast.LENGTH_LONG).show()
                    }
                )
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showThemeDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_theme_title),
            options = listOf(
                "system" to stringResource(R.string.settings_theme_system),
                "light" to stringResource(R.string.settings_theme_light),
                "dark" to stringResource(R.string.settings_theme_dark)
            ),
            selectedKey = themeMode,
            onSelectKey = viewModel::setThemeMode,
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showCornerDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_corner_title),
            options = listOf(
                "standard" to stringResource(R.string.settings_corner_standard),
                "soft" to stringResource(R.string.settings_corner_soft),
                "sharp" to stringResource(R.string.settings_corner_sharp)
            ),
            selectedKey = cornerRoundness,
            onSelectKey = viewModel::setCornerRoundness,
            onDismiss = { showCornerDialog = false }
        )
    }

    if (showMinLengthDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_min_track_length_title),
            options = listOf(
                "0" to stringResource(R.string.settings_min_length_0s),
                "15" to stringResource(R.string.settings_min_length_15s),
                "30" to stringResource(R.string.settings_min_length_30s),
                "60" to stringResource(R.string.settings_min_length_60s)
            ),
            selectedKey = minTrackLengthSec.toString(),
            onSelectKey = { viewModel.setMinTrackLengthSec(it.toIntOrNull() ?: 30) },
            onDismiss = { showMinLengthDialog = false }
        )
    }

    if (showFoldersDialog) {
        ExcludedFoldersDialog(
            allFolders = allFolders,
            excludedFolders = excludedFolders,
            onToggleFolder = viewModel::toggleExcludedFolder,
            onResetDefaults = viewModel::resetExcludedFoldersToDefault,
            onClearAll = viewModel::clearAllExcludedFolders,
            whitelistMode = folderWhitelistMode,
            whitelistedFolders = whitelistedFolders,
            onSetWhitelistMode = viewModel::setFolderWhitelistMode,
            onToggleWhitelistFolder = viewModel::toggleWhitelistedFolder,
            onDismiss = { showFoldersDialog = false }
        )
    }

    if (showHiddenTracksDialog) {
        HiddenTracksDialog(
            tracks = hiddenTracks,
            onRestore = { trackId ->
                val restoredTitle = hiddenTracks.firstOrNull { it.id == trackId }?.title.orEmpty()
                viewModel.unhideTrack(trackId)
                Toast.makeText(context, context.getString(R.string.track_restored_toast, restoredTitle), Toast.LENGTH_SHORT).show()
            },
            onRestoreAll = {
                viewModel.unhideAllTracks()
                Toast.makeText(context, context.getString(R.string.all_tracks_restored_toast), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showHiddenTracksDialog = false }
        )
    }

    if (showFadeDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_fade_title),
            options = listOf(0, 2, 4, 6, 8, 10).map { sec ->
                sec.toString() to if (sec == 0) stringResource(R.string.settings_off) else stringResource(R.string.settings_seconds_fmt, sec)
            },
            selectedKey = fadeSec.toString(),
            onSelectKey = { viewModel.setFadeSec(it.toIntOrNull() ?: 0) },
            onDismiss = { showFadeDialog = false }
        )
    }

    if (showReplayGainDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_replaygain_title),
            options = listOf(
                "off" to stringResource(R.string.settings_off),
                "track" to stringResource(R.string.settings_replaygain_track),
                "album" to stringResource(R.string.settings_replaygain_album)
            ),
            selectedKey = replayGainMode,
            onSelectKey = viewModel::setReplayGainMode,
            onDismiss = { showReplayGainDialog = false }
        )
    }

    if (showPreampDialog) {
        val offLabel = stringResource(R.string.settings_off)
        SingleChoiceDialog(
            title = stringResource(R.string.settings_replaygain_preamp_title),
            options = listOf(-6, -4, -2, 0, 2, 4, 6).map { db ->
                db.toFloat().toString() to if (db == 0) offLabel else "$db dB"
            },
            selectedKey = replayGainPreampDb.toInt().toFloat().toString(),
            onSelectKey = { viewModel.setReplayGainPreampDb(it.toFloatOrNull() ?: 0f) },
            onDismiss = { showPreampDialog = false }
        )
    }

    if (showSeparatorsDialog) {
        SeparatorsDialog(
            current = artistSeparators,
            onSave = { viewModel.setArtistSeparators(it) },
            onReset = { viewModel.setArtistSeparators(null) },
            onDismiss = { showSeparatorsDialog = false }
        )
    }

    if (showNeverSplitDialog) {
        NeverSplitDialog(
            current = artistNeverSplit,
            onSave = viewModel::setArtistNeverSplit,
            onReset = { viewModel.setArtistNeverSplit(emptySet()) },
            onDismiss = { showNeverSplitDialog = false }
        )
    }

    if (showHiddenLyricsDialog) {
        HiddenLyricsDialog(
            tracks = hiddenLyrics,
            onRestore = viewModel::restoreLyrics,
            onDismiss = { showHiddenLyricsDialog = false }
        )
    }

    if (showCustomLyricsDialog) {
        TextInputDialog(
            title = stringResource(R.string.settings_lyrics_custom_url_title),
            initialValue = customLyricsUrl.orEmpty(),
            label = stringResource(R.string.settings_lyrics_url_label),
            placeholder = stringResource(R.string.settings_lyrics_custom_url_hint),
            isValid = { it.startsWith("https://") && it.length > "https://".length },
            invalidMessage = stringResource(R.string.settings_lyrics_custom_url_invalid),
            onConfirm = { url ->
                viewModel.setCustomLyricsUrl(url.ifBlank { null })
                showCustomLyricsDialog = false
            },
            onDismiss = { showCustomLyricsDialog = false }
        )
    }

    if (showLyricsTestDialog) {
        LyricsTestDialog(
            results = sourceTestResults.orEmpty(),
            isTesting = isTestingSources,
            onDismiss = {
                showLyricsTestDialog = false
                viewModel.dismissSourceTestResults()
            }
        )
    }

    if (showFeatureGuide) {
        FeatureGuideSheet(onDismiss = { showFeatureGuide = false })
    }

    if (showSuggestionsDialog) {
        SuggestionsDialog(
            onSubmit = viewModel::sendSuggestion,
            onDismiss = { showSuggestionsDialog = false }
        )
    }

    if (showBugReportSheet) {
        ShakeBugReportSheet(
            recentLogsCount = viewModel.recentLogLineCount(),
            onSubmit = viewModel::sendBugReport,
            onOpenLogViewer = {
                showBugReportSheet = false
                showDiagnosticLogsSheet = true
            },
            onDismiss = { showBugReportSheet = false }
        )
    }

    if (showDiagnosticLogsSheet) {
        DiagnosticLogViewerSheet(
            lineCountProvider = viewModel::recentLogLineCount,
            sizeBytesProvider = viewModel::diagnosticLogSizeBytes,
            reportLoader = viewModel::buildDiagnosticReport,
            onShareFile = { title -> viewModel.shareDiagnosticLogFile(title) },
            onClearLogs = viewModel::clearDiagnosticLogs,
            onDismiss = { showDiagnosticLogsSheet = false }
        )
    }

    if (showLicensesSheet) {
        OpenSourceLicensesSheet(onDismiss = { showLicensesSheet = false })
    }

    val languageLabel = when (appLanguage) {
        "en" -> stringResource(R.string.settings_language_english)
        "fa" -> stringResource(R.string.settings_language_persian)
        else -> stringResource(R.string.settings_language_system)
    }
    val themeLabel = when (themeMode) {
        "light" -> stringResource(R.string.settings_theme_light)
        "dark" -> stringResource(R.string.settings_theme_dark)
        else -> stringResource(R.string.settings_theme_system)
    }
    val themeStyleLabel = when (themeStyle) {
        "oled" -> stringResource(R.string.theme_preset_oled)
        "album_art" -> stringResource(R.string.theme_preset_album_art)
        "wallpaper" -> stringResource(R.string.theme_preset_wallpaper)
        "custom" -> stringResource(R.string.theme_preset_custom)
        else -> stringResource(R.string.theme_preset_default)
    }
    val cornerLabel = when (cornerRoundness) {
        "soft" -> stringResource(R.string.settings_corner_soft)
        "sharp" -> stringResource(R.string.settings_corner_sharp)
        else -> stringResource(R.string.settings_corner_standard)
    }
    val enabledLyricsCount = listOf(
        isLrclibEnabled,
        isGeniusEnabled,
        isNeteaseEnabled,
        isKugouEnabled,
        isLyricsOvhEnabled,
        isCustomLyricsEnabled
    ).count { it }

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

    val accountSubtitle = when {
        !syncPrefs.accountDisplayName.isNullOrBlank() && !syncPrefs.accountUsername.isNullOrBlank() ->
            "${syncPrefs.accountDisplayName} (@${syncPrefs.accountUsername})"
        !syncPrefs.accountUsername.isNullOrBlank() -> "@${syncPrefs.accountUsername}"
        !syncPrefs.accountEmail.isNullOrBlank() -> syncPrefs.accountEmail!!
        syncPrefs.hasAccount -> syncPrefs.recoveryCodePreview ?: stringResource(R.string.settings_hub_account_sub)
        else -> stringResource(R.string.settings_hub_account_sub)
    }

    val categorySubtitles: Map<SettingsCategory, String> = mapOf(
        SettingsCategory.ACCOUNT to accountSubtitle,
        SettingsCategory.APPEARANCE to "$themeStyleLabel · $languageLabel",
        SettingsCategory.CUSTOMIZATION to stringResource(R.string.settings_hub_customization_sub, formatCount(uiEnabledCount), formatCount(17)),
        SettingsCategory.PLAYBACK to stringResource(R.string.settings_hub_playback_sub),
        SettingsCategory.LIBRARY to stringResource(R.string.settings_hub_library_sub),
        SettingsCategory.LYRICS to "${formatCount(enabledLyricsCount)}/${formatCount(6)} · " +
            stringResource(R.string.settings_lyrics_sources_desc),
        SettingsCategory.LYRICS_SYNC to stringResource(
            if (isTinyasrModelDownloaded) R.string.settings_lyrics_sync_model_ready
            else R.string.settings_lyrics_sync_model_not_downloaded
        ),
        SettingsCategory.AI_DATA to stringResource(R.string.settings_hub_ai_sub),
        SettingsCategory.PRIVACY_FEEDBACK to stringResource(R.string.settings_hub_privacy_feedback_sub),
        SettingsCategory.ABOUT to "v${viewModel.installedVersion} · " + stringResource(R.string.settings_hub_about_sub)
    )

    var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
    val categoryKeywords = remember {
        mapOf(
            SettingsCategory.ACCOUNT to "account cloud sync backup restore m3u playlist export import recovery email حساب بکاپ پشتیبان همگام اکانت پلی‌لیست",
            SettingsCategory.APPEARANCE to "theme dark light oled color font language persian english corner roundness wallpaper تم رنگ تاریک روشن فونت زبان فارسی گوشه",
            SettingsCategory.CUSTOMIZATION to "interface hide show toggle player home quick picks waveform slider buttons dock شخصی‌سازی نمایش مخفی دکمه پلیر خانه",
            SettingsCategory.PLAYBACK to "playback audio equalizer crossfade fade skip silence replaygain speed headset sleep timer صدا اکولایزر فید سکوت سرعت هدفون خواب پخش",
            SettingsCategory.LIBRARY to "library folders exclude whitelist min duration hidden tracks artist split scan پوشه کتابخانه مخفی هنرمند اسکن",
            SettingsCategory.LYRICS to "lyrics lrc lrclib genius netease kugou floating translate source متن شعر ترجمه شناور منبع",
            SettingsCategory.LYRICS_SYNC to "tinyasr sync offline transcribe align model همگام‌سازی متن آفلاین مدل تایم",
            SettingsCategory.AI_DATA to "ai gemini openai playlist key هوش مصنوعی پلی‌لیست",
            SettingsCategory.PRIVACY_FEEDBACK to "privacy crash report weekly stats feedback suggestion bug recommendation حریم خصوصی گزارش خطا آمار پیشنهاد",
            SettingsCategory.ABOUT to "about version update license github telegram donate درباره نسخه آپدیت لایسنس"
        )
    }
    val categoryTitles = SettingsCategory.entries.associateWith { stringResource(it.titleRes) }
    val filteredCategories = remember(settingsSearchQuery, categoryTitles, categorySubtitles) {
        val norm = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(settingsSearchQuery).lowercase()
        if (norm.isEmpty()) SettingsCategory.entries
        else SettingsCategory.entries.filter { cat ->
            val title = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(categoryTitles[cat].orEmpty()).lowercase()
            val sub = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(categorySubtitles[cat].orEmpty()).lowercase()
            val kw = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(categoryKeywords[cat].orEmpty()).lowercase()
            title.contains(norm) || sub.contains(norm) || kw.contains(norm)
        }
    }

    val playbackBottomPadding = LocalPlaybackBottomPadding.current

    val renderCategoryContent: @Composable (SettingsCategory) -> Unit = { category ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = playbackBottomPadding + 32.dp)
        ) {
            when (category) {
                SettingsCategory.APPEARANCE -> {
                    item {
                        SettingsGroup(title = stringResource(R.string.settings_category_appearance)) {
                            SettingsActionItem(
                                title = stringResource(R.string.settings_theme_studio_title),
                                subtitle = themeStyleLabel,
                                icon = Icons.Filled.ColorLens,
                                onClick = onNavigateToTheme,
                                testTag = "settings_theme_studio_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_language_title),
                                subtitle = languageLabel,
                                icon = Icons.Filled.Language,
                                onClick = { showLanguageDialog = true },
                                testTag = "settings_language_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_theme_title),
                                subtitle = themeLabel,
                                icon = Icons.Filled.DarkMode,
                                onClick = { showThemeDialog = true },
                                testTag = "settings_theme_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_corner_title),
                                subtitle = cornerLabel,
                                icon = Icons.Filled.RoundedCorner,
                                onClick = { showCornerDialog = true },
                                testTag = "settings_corner_item"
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

                SettingsCategory.CUSTOMIZATION -> {
                    item {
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
                    }
                    item {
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
                    }
                    item {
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
                                onClick = { showResetUiConfirm = true },
                                testTag = "settings_ui_reset_all"
                            )
                        }
                    }
                }

                SettingsCategory.PLAYBACK -> {
                    item {
                        SettingsGroup(title = stringResource(R.string.settings_category_playback)) {
                            SettingsActionItem(
                                title = stringResource(R.string.settings_equalizer_title),
                                subtitle = stringResource(R.string.settings_hub_eq_sub),
                                icon = Icons.Filled.GraphicEq,
                                onClick = onNavigateToEqualizer,
                                testTag = "settings_equalizer_sub_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_fade_title),
                                subtitle = if (fadeSec == 0) stringResource(R.string.settings_off)
                                else stringResource(R.string.settings_seconds_fmt, fadeSec),
                                icon = Icons.AutoMirrored.Filled.VolumeUp,
                                onClick = { showFadeDialog = true },
                                testTag = "settings_fade_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_replaygain_title),
                                subtitle = when (replayGainMode) {
                                    "track" -> stringResource(R.string.settings_replaygain_track)
                                    "album" -> stringResource(R.string.settings_replaygain_album)
                                    else -> stringResource(R.string.settings_off)
                                },
                                icon = Icons.Filled.GraphicEq,
                                onClick = { showReplayGainDialog = true },
                                testTag = "settings_replaygain_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_replaygain_preamp_title),
                                subtitle = if (replayGainPreampDb == 0f) stringResource(R.string.settings_off)
                                else "${replayGainPreampDb.toInt()} dB",
                                icon = Icons.Filled.Tune,
                                onClick = { showPreampDialog = true },
                                testTag = "settings_replaygain_preamp_item"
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

                SettingsCategory.LIBRARY -> {
                    item {
                        SettingsGroup(title = stringResource(R.string.settings_category_library)) {
                            SettingsActionItem(
                                title = stringResource(R.string.settings_library_tools_title),
                                subtitle = stringResource(R.string.settings_library_tools_desc),
                                icon = Icons.Filled.AutoFixHigh,
                                onClick = onNavigateToLibraryTools,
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
                            SettingsActionItem(
                                title = stringResource(R.string.settings_min_track_length_title),
                                subtitle = stringResource(R.string.settings_min_track_length_desc, lengthText),
                                icon = Icons.Filled.Timer,
                                onClick = { showMinLengthDialog = true },
                                testTag = "settings_min_length_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_excluded_folders_title),
                                subtitle = stringResource(
                                    R.string.settings_excluded_folders_desc,
                                    if (folderWhitelistMode) whitelistedFolders.size else excludedFolders.size
                                ),
                                icon = Icons.Filled.FolderOff,
                                onClick = { showFoldersDialog = true },
                                testTag = "settings_excluded_folders_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_hidden_tracks_title),
                                subtitle = stringResource(R.string.settings_hidden_tracks_desc, hiddenTracks.size),
                                icon = Icons.Filled.VisibilityOff,
                                onClick = { showHiddenTracksDialog = true },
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
                                    onClick = { showSeparatorsDialog = true },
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
                                    onClick = { showNeverSplitDialog = true },
                                    testTag = "settings_never_split_item"
                                )
                            }
                        }
                    }
                }

                SettingsCategory.LYRICS -> {
                    item {
                        SettingsGroup(title = stringResource(R.string.settings_floating_lyrics_group)) {
                            SettingsSwitchItem(
                                title = stringResource(R.string.settings_floating_lyrics_title),
                                subtitle = stringResource(R.string.settings_floating_lyrics_desc),
                                icon = Icons.Filled.PictureInPictureAlt,
                                checked = isFloatingModeActive,
                                onCheckedChange = { onToggleFloatingMode() },
                                rowTag = "settings_floating_lyrics_item",
                                switchTag = "settings_floating_lyrics_switch"
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_floating_lyrics_position_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = when {
                                            floatingLyricsPrefs.verticalBias < 0.34f -> stringResource(R.string.settings_floating_lyrics_position_top)
                                            floatingLyricsPrefs.verticalBias > 0.62f -> stringResource(R.string.settings_floating_lyrics_position_bottom)
                                            else -> stringResource(R.string.settings_floating_lyrics_position_center)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = floatingLyricsPrefs.verticalBias,
                                    onValueChange = viewModel::setFloatingLyricsVerticalBias,
                                    valueRange = 0.18f..0.78f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_floating_lyrics_position_slider")
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_floating_lyrics_size_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${(floatingLyricsPrefs.fontScale * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = floatingLyricsPrefs.fontScale,
                                    onValueChange = viewModel::setFloatingLyricsFontScale,
                                    valueRange = 0.8f..1.4f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_floating_lyrics_size_slider")
                                )
                            }
                            SettingsSwitchItem(
                                title = stringResource(R.string.settings_floating_lyrics_hide_paused_title),
                                subtitle = stringResource(R.string.settings_floating_lyrics_hide_paused_desc),
                                icon = Icons.Filled.VisibilityOff,
                                checked = floatingLyricsPrefs.hideWhenPaused,
                                onCheckedChange = viewModel::setFloatingLyricsHideWhenPaused,
                                rowTag = "settings_floating_lyrics_hide_paused_item",
                                switchTag = "settings_floating_lyrics_hide_paused_switch"
                            )
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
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
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.vpn_proactive_lyrics_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                    item {
                        var lyricsSourcesExpanded by remember { mutableStateOf(true) }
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
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${formatCount(enabledLyricsCount)}/${formatCount(6)} · " +
                                            stringResource(R.string.settings_lyrics_sources_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                                Icon(
                                    imageVector = if (lyricsSourcesExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AnimatedVisibility(visible = lyricsSourcesExpanded) {
                                Column {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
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
                                        onClick = { showCustomLyricsDialog = true },
                                        testTag = "settings_custom_lyrics_url_item"
                                    )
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
                                    showLyricsTestDialog = true
                                    if (!isTestingSources) viewModel.testLyricsSources()
                                },
                                testTag = "settings_lyrics_test_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_hidden_lyrics_title),
                                subtitle = stringResource(R.string.settings_hidden_lyrics_desc, hiddenLyrics.size),
                                icon = Icons.Filled.VisibilityOff,
                                onClick = { showHiddenLyricsDialog = true },
                                testTag = "settings_hidden_lyrics_item"
                            )
                        }
                    }
                }

                SettingsCategory.LYRICS_SYNC -> {
                    item {
                        var lyricsSyncExpanded by remember { mutableStateOf(false) }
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
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (isTinyasrModelDownloaded) {
                                            stringResource(R.string.settings_lyrics_sync_model_ready)
                                        } else {
                                            stringResource(R.string.settings_lyrics_sync_model_not_downloaded)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                                Icon(
                                    imageVector = if (lyricsSyncExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AnimatedVisibility(visible = lyricsSyncExpanded) {
                                Column {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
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
                                        title = stringResource(R.string.settings_lyrics_sync_prompt_title),
                                        subtitle = stringResource(R.string.settings_lyrics_sync_prompt_desc),
                                        icon = Icons.Filled.Lyrics,
                                        checked = isLyricsSyncPromptEnabled,
                                        onCheckedChange = viewModel::setLyricsSyncPromptEnabled,
                                        rowTag = "settings_lyrics_sync_prompt_item",
                                        switchTag = "settings_lyrics_sync_prompt_switch"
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
                    }
                }

                SettingsCategory.ACCOUNT -> {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            com.yasinjahantigh.logarhythm.feature.account.SpotifyAccountCard(
                                prefs = syncPrefs,
                                isBusy = syncState.isAccountBusy,
                                isSyncing = syncState.isAccountSyncing,
                                revealedRecoveryCode = syncState.revealedRecoveryCode,
                                accountDevices = syncState.accountDevices,
                                accountSummary = syncState.accountSummary,
                                quickLoginCode = syncState.quickLoginCode,
                                accountError = syncState.accountError,
                                accountNotice = syncState.accountNotice,
                                onRegister = viewModel::registerSyncAccount,
                                onLogin = viewModel::loginSyncAccount,
                                onClaimQuickLogin = viewModel::claimQuickLogin,
                                onRecoverLegacy = viewModel::recoverSyncAccount,
                                onRequestReset = viewModel::requestPasswordReset,
                                onCompleteReset = viewModel::completePasswordReset,
                                onRefreshProfile = viewModel::refreshAccountProfile,
                                onUpdateProfile = viewModel::updateAccountProfile,
                                onChangePassword = viewModel::changeAccountPassword,
                                onRotateRecovery = viewModel::rotateRecoveryCode,
                                onCopyText = { raw ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("logarhythm_account", raw))
                                    Toast.makeText(context, context.getString(R.string.sync_account_code_copied), Toast.LENGTH_SHORT).show()
                                },
                                onStoredRecoveryCode = viewModel::storedRecoveryCode,
                                onStartQuickLogin = viewModel::startQuickLogin,
                                onDismissQuickLogin = viewModel::dismissQuickLogin,
                                onRevokeDevice = viewModel::revokeAccountDevice,
                                onSyncNow = viewModel::syncAccountNow,
                                onSignOut = viewModel::signOutSyncAccount,
                                onDeleteAccount = viewModel::deleteSyncAccount,
                                onClearMessages = viewModel::clearAccountMessages
                            )
                        }
                    }
                    item {
                        SettingsGroup(title = stringResource(R.string.settings_category_data)) {
                            val showSeasonalWrapped = remember {
                                com.yasinjahantigh.logarhythm.domain.wrapped.JalaliDate.isSeasonalBannerWindow(
                                    com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar.JALALI
                                )
                            }
                            if (showSeasonalWrapped) {
                                SettingsActionItem(
                                    title = stringResource(R.string.wrapped_entry_title),
                                    subtitle = stringResource(R.string.wrapped_entry_subtitle),
                                    icon = Icons.Filled.AutoAwesome,
                                    onClick = onNavigateToWrapped,
                                    testTag = "settings_wrapped_item"
                                )
                            }
                            SettingsActionItem(
                                title = stringResource(R.string.settings_backup_title),
                                subtitle = stringResource(R.string.settings_backup_desc),
                                icon = Icons.Filled.Backup,
                                onClick = {
                                    val stamp = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(java.util.Date())
                                    backupLauncher.launch("logarhythm-backup-$stamp.json")
                                },
                                testTag = "settings_backup_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_restore_title),
                                subtitle = stringResource(R.string.settings_restore_desc),
                                icon = Icons.Filled.Restore,
                                onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                                testTag = "settings_restore_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_export_m3u_title),
                                subtitle = stringResource(R.string.settings_export_m3u_desc),
                                icon = Icons.Filled.Upload,
                                onClick = { exportPlaylistsLauncher.launch(null) },
                                testTag = "settings_export_m3u_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_import_m3u_title),
                                subtitle = stringResource(R.string.settings_import_m3u_desc),
                                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                                onClick = { importPlaylistsLauncher.launch(arrayOf("*/*")) },
                                testTag = "settings_import_m3u_item"
                            )
                        }
                    }
                    item {
                        SettingsGroup(title = stringResource(R.string.sync_screen_title)) {
                            SettingsActionItem(
                                title = stringResource(R.string.sync_screen_title),
                                subtitle = if (syncPrefs.isPaired) {
                                    stringResource(R.string.sync_settings_connected_sub, syncPeerCount)
                                } else {
                                    stringResource(R.string.sync_settings_unpaired_sub)
                                },
                                icon = Icons.Filled.Sync,
                                onClick = onNavigateToSync,
                                testTag = "settings_sync_data_item"
                            )
                        }
                    }
                }

                SettingsCategory.AI_DATA -> {
                    item {
                        SettingsGroup(title = stringResource(R.string.settings_category_ai)) {
                            SettingsActionItem(
                                title = stringResource(R.string.settings_ai_title),
                                subtitle = if (aiSettings.hasKey) {
                                    stringResource(
                                        R.string.settings_ai_configured,
                                        stringResource(
                                            if (aiSettings.provider == AiProvider.GEMINI) {
                                                R.string.settings_ai_provider_gemini
                                            } else {
                                                R.string.settings_ai_provider_openai
                                            }
                                        )
                                    )
                                } else {
                                    stringResource(R.string.settings_ai_not_configured)
                                },
                                icon = Icons.Filled.AutoAwesome,
                                onClick = {
                                    viewModel.resetAiTestState()
                                    showAiDialog = true
                                },
                                testTag = "settings_ai_item"
                            )
                        }
                    }
                }

                SettingsCategory.PRIVACY_FEEDBACK -> {
                    item {
                        SettingsGroup(title = stringResource(R.string.settings_group_feedback)) {
                            SettingsActionItem(
                                title = stringResource(R.string.settings_inbox_title),
                                subtitle = stringResource(R.string.settings_inbox_desc),
                                icon = Icons.Filled.Notifications,
                                onClick = onNavigateToInbox,
                                testTag = "settings_inbox_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_suggestions_title),
                                subtitle = stringResource(R.string.settings_suggestions_desc),
                                icon = Icons.Filled.Feedback,
                                onClick = { showSuggestionsDialog = true },
                                testTag = "settings_suggestions_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_bug_report_title),
                                subtitle = stringResource(R.string.settings_bug_report_desc),
                                icon = Icons.Filled.BugReport,
                                onClick = { showBugReportSheet = true },
                                testTag = "settings_bug_report_item"
                            )
                            SettingsActionItem(
                                title = stringResource(R.string.settings_diagnostic_logs_title),
                                subtitle = stringResource(R.string.settings_diagnostic_logs_desc),
                                icon = Icons.Filled.Info,
                                onClick = { showDiagnosticLogsSheet = true },
                                testTag = "settings_diagnostic_logs_item"
                            )
                        }
                    }
                    item {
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
                            SettingsSwitchItem(
                                title = stringResource(R.string.settings_reco_consent_title),
                                subtitle = stringResource(R.string.settings_reco_consent_desc),
                                icon = Icons.Filled.AutoAwesome,
                                checked = recoContributionEnabled,
                                onCheckedChange = viewModel::setRecoContributionEnabled,
                                rowTag = "settings_reco_consent_item",
                                switchTag = "settings_reco_consent_switch"
                            )
                        }
                    }
                }

                SettingsCategory.ABOUT -> {
                    item {
                        SettingsGroup(title = stringResource(R.string.settings_category_about)) {
                            SettingsInfoItem(
                                title = stringResource(R.string.settings_version_title),
                                subtitle = viewModel.installedVersion,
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
                                    UpdateState.Hidden -> latestRelease?.let {
                                        val count = totalDeviceInstalls?.takeIf { n -> n > 0L } ?: it.downloads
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
                                onClick = { showLicensesSheet = true },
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
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        ClipData.newPlainText(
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
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isTwoPane = maxWidth >= 720.dp

            // On phones, pressing system Back inside a Settings sub-page returns to the Settings Hub.
            BackHandler(enabled = !isTwoPane && selectedCategory != null) {
                selectedCategoryName = null
            }

            if (isTwoPane) {
                val activeCategory = selectedCategory ?: SettingsCategory.APPEARANCE
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1140.dp)
                        .align(Alignment.TopCenter)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .width(330.dp)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = playbackBottomPadding + 28.dp)
                    ) {
                        item {
                            Text(
                                text = stringResource(id = R.string.settings_title),
                                style = MaterialTheme.typography.headlineLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
                            )
                            OutlinedTextField(
                                value = settingsSearchQuery,
                                onValueChange = { settingsSearchQuery = it },
                                placeholder = { Text(stringResource(R.string.search_placeholder), maxLines = 1) },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = if (settingsSearchQuery.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { settingsSearchQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                        }
                                    }
                                } else null,
                                singleLine = true,
                                shape = androidx.compose.foundation.shape.CircleShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .padding(bottom = 12.dp)
                                    .testTag("settings_search_field")
                            )
                        }
                        if (settingsSearchQuery.isBlank()) {
                            item {
                                SettingsProfileHeroCard(
                                    syncPrefs = syncPrefs,
                                    selected = activeCategory == SettingsCategory.ACCOUNT,
                                    onClick = { selectedCategoryName = SettingsCategory.ACCOUNT.name },
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            item {
                                SettingsQuickShortcutsGrid(
                                    onEqualizer = onNavigateToEqualizer,
                                    onStats = onNavigateToStats,
                                    onTagFixer = onNavigateToLibraryTools,
                                    onDownload = onNavigateToDownload,
                                    onSync = onNavigateToSync,
                                    syncConnected = syncPrefs.isPaired,
                                    syncPeerCount = syncPeerCount,
                                    onGuide = { showFeatureGuide = true }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            item {
                                SettingsHubQuickControls(
                                    themeLabel = themeLabel,
                                    languageLabel = languageLabel,
                                    isFloatingModeActive = isFloatingModeActive,
                                    onThemeClick = { showThemeDialog = true },
                                    onLanguageClick = { showLanguageDialog = true },
                                    onToggleFloating = { onToggleFloatingMode() },
                                    onInboxClick = onNavigateToInbox,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            val hubSections = listOf(
                                R.string.settings_section_look to listOf(
                                    SettingsCategory.APPEARANCE,
                                    SettingsCategory.CUSTOMIZATION
                                ),
                                R.string.settings_section_sound to listOf(
                                    SettingsCategory.PLAYBACK,
                                    SettingsCategory.LYRICS,
                                    SettingsCategory.LYRICS_SYNC
                                ),
                                R.string.settings_section_library_tools to listOf(
                                    SettingsCategory.LIBRARY,
                                    SettingsCategory.AI_DATA
                                ),
                                R.string.settings_section_app to listOf(
                                    SettingsCategory.PRIVACY_FEEDBACK,
                                    SettingsCategory.ABOUT
                                )
                            )
                            hubSections.forEach { (headerRes, cats) ->
                                item(key = "tablet_sec_$headerRes") {
                                    Text(
                                        text = stringResource(headerRes),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(start = 22.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)
                                    )
                                }
                                items(cats.size, key = { i -> "tablet_${cats[i].name}" }) { i ->
                                    val cat = cats[i]
                                    SettingsCategoryRowCard(
                                        category = cat,
                                        subtitle = categorySubtitles[cat].orEmpty(),
                                        selected = cat == activeCategory,
                                        onClick = { selectedCategoryName = cat.name },
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        } else {
                            items(filteredCategories.size, key = { idx -> filteredCategories[idx].name }) { idx ->
                                val cat = filteredCategories[idx]
                                SettingsCategoryRowCard(
                                    category = cat,
                                    subtitle = categorySubtitles[cat].orEmpty(),
                                    selected = cat == activeCategory,
                                    onClick = { selectedCategoryName = cat.name },
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    VerticalDivider(
                        thickness = 0.8.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding()
                    ) {
                        Text(
                            text = stringResource(activeCategory.titleRes),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 24.dp, end = 20.dp, top = 16.dp, bottom = 6.dp)
                        )
                        AnimatedContent(
                            targetState = activeCategory,
                            transitionSpec = {
                                fadeIn(tween(180)).togetherWith(fadeOut(tween(130)))
                            },
                            label = "settings_tablet_detail"
                        ) { cat ->
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalSettingsAccentColor provides androidx.compose.ui.graphics.Color(cat.accentHex)
                            ) {
                                renderCategoryContent(cat)
                            }
                        }
                    }
                }
            } else {
                AnimatedContent(
                    targetState = selectedCategory,
                    transitionSpec = {
                        if (targetState != null) {
                            (slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(220)))
                                .togetherWith(slideOutHorizontally(tween(200)) { -it / 6 } + fadeOut(tween(160)))
                        } else {
                            (slideInHorizontally(tween(240)) { -it / 4 } + fadeIn(tween(220)))
                                .togetherWith(slideOutHorizontally(tween(200)) { it / 6 } + fadeOut(tween(160)))
                        }
                    },
                    label = "settings_phone_pages"
                ) { activeCategory ->
                    if (activeCategory == null) {
                        // Clean Settings Hub
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = playbackBottomPadding + 32.dp)
                        ) {
                            item {
                                Text(
                                    text = stringResource(id = R.string.settings_title),
                                    style = MaterialTheme.typography.headlineLarge,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .padding(start = 24.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
                                        .staggeredEntrance(0)
                                )
                                OutlinedTextField(
                                    value = settingsSearchQuery,
                                    onValueChange = { settingsSearchQuery = it },
                                    placeholder = { Text(stringResource(R.string.search_placeholder), maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    trailingIcon = if (settingsSearchQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { settingsSearchQuery = "" }) {
                                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                            }
                                        }
                                    } else null,
                                    singleLine = true,
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 12.dp)
                                        .testTag("settings_search_field")
                                )
                            }
                            if (settingsSearchQuery.isBlank()) {
                                item {
                                    SettingsProfileHeroCard(
                                        syncPrefs = syncPrefs,
                                        selected = false,
                                        onClick = { selectedCategoryName = SettingsCategory.ACCOUNT.name },
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp)
                                            .staggeredEntrance(1)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                                item {
                                    SettingsQuickShortcutsGrid(
                                        onEqualizer = onNavigateToEqualizer,
                                        onStats = onNavigateToStats,
                                        onTagFixer = onNavigateToLibraryTools,
                                        onDownload = onNavigateToDownload,
                                        onSync = onNavigateToSync,
                                        syncConnected = syncPrefs.isPaired,
                                        syncPeerCount = syncPeerCount,
                                        onGuide = { showFeatureGuide = true },
                                        modifier = Modifier.staggeredEntrance(2)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                                item {
                                    SettingsHubQuickControls(
                                        themeLabel = themeLabel,
                                        languageLabel = languageLabel,
                                        isFloatingModeActive = isFloatingModeActive,
                                        onThemeClick = { showThemeDialog = true },
                                        onLanguageClick = { showLanguageDialog = true },
                                        onToggleFloating = { onToggleFloatingMode() },
                                        onInboxClick = onNavigateToInbox,
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp)
                                            .staggeredEntrance(3)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }
                                val hubSections = listOf(
                                    R.string.settings_section_look to listOf(
                                        SettingsCategory.APPEARANCE,
                                        SettingsCategory.CUSTOMIZATION
                                    ),
                                    R.string.settings_section_sound to listOf(
                                        SettingsCategory.PLAYBACK,
                                        SettingsCategory.LYRICS,
                                        SettingsCategory.LYRICS_SYNC
                                    ),
                                    R.string.settings_section_library_tools to listOf(
                                        SettingsCategory.LIBRARY,
                                        SettingsCategory.AI_DATA
                                    ),
                                    R.string.settings_section_app to listOf(
                                        SettingsCategory.PRIVACY_FEEDBACK,
                                        SettingsCategory.ABOUT
                                    )
                                )
                                var animIdx = 4
                                hubSections.forEach { (headerRes, cats) ->
                                    item(key = "sec_$headerRes") {
                                        Text(
                                            text = stringResource(headerRes),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                                        )
                                    }
                                    items(cats.size, key = { i -> cats[i].name }) { i ->
                                        val cat = cats[i]
                                        SettingsCategoryRowCard(
                                            category = cat,
                                            subtitle = categorySubtitles[cat].orEmpty(),
                                            selected = false,
                                            onClick = { selectedCategoryName = cat.name },
                                            modifier = Modifier
                                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                                .staggeredEntrance(animIdx + i)
                                        )
                                    }
                                    animIdx += cats.size
                                }
                            } else {
                                items(filteredCategories.size, key = { idx -> filteredCategories[idx].name }) { idx ->
                                    val cat = filteredCategories[idx]
                                    SettingsCategoryRowCard(
                                        category = cat,
                                        subtitle = categorySubtitles[cat].orEmpty(),
                                        selected = false,
                                        onClick = { selectedCategoryName = cat.name },
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp, vertical = 5.dp)
                                            .staggeredEntrance(idx + 1)
                                    )
                                }
                            }
                        }
                    } else {
                        // Focused Settings Sub-Page
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { selectedCategoryName = null },
                                    modifier = Modifier.testTag("settings_subpage_back")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back)
                                    )
                                }
                                Text(
                                    text = stringResource(activeCategory.titleRes),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalSettingsAccentColor provides androidx.compose.ui.graphics.Color(activeCategory.accentHex)
                            ) {
                                renderCategoryContent(activeCategory)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsQuickShortcutsGrid(
    onEqualizer: () -> Unit,
    onStats: () -> Unit,
    onTagFixer: () -> Unit,
    onDownload: () -> Unit,
    onSync: () -> Unit,
    syncConnected: Boolean,
    syncPeerCount: Int,
    onGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsShortcutTile(
                title = stringResource(R.string.settings_library_tools_title),
                icon = Icons.Filled.AutoFixHigh,
                onClick = onTagFixer,
                modifier = Modifier.weight(1f),
                testTag = "settings_tag_fixer_tile"
            )
            SettingsShortcutTile(
                title = stringResource(R.string.settings_equalizer_title),
                icon = Icons.Filled.GraphicEq,
                onClick = onEqualizer,
                modifier = Modifier.weight(1f),
                testTag = "settings_equalizer_item"
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsShortcutTile(
                title = stringResource(R.string.settings_stats_title),
                icon = Icons.Filled.BarChart,
                onClick = onStats,
                modifier = Modifier.weight(1f),
                testTag = "settings_stats_item"
            )
            SettingsShortcutTile(
                title = stringResource(R.string.settings_download_title),
                icon = Icons.Filled.CloudDownload,
                onClick = onDownload,
                modifier = Modifier.weight(1f),
                testTag = "settings_download_item"
            )
        }
        val syncInteraction = remember { MutableInteractionSource() }
        Surface(
            onClick = onSync,
            interactionSource = syncInteraction,
            shape = RoundedCornerShape(18.dp),
            color = if (syncConnected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            border = BorderStroke(
                0.8.dp,
                if (syncConnected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bounceOnPress(syncInteraction)
                .testTag("settings_sync_shortcut_item")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconTile(Icons.Filled.Sync)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sync_screen_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (syncConnected) {
                            stringResource(R.string.sync_settings_connected_sub, syncPeerCount)
                        } else {
                            stringResource(R.string.sync_settings_unpaired_sub)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        val guideInteraction = remember { MutableInteractionSource() }
        Surface(
            onClick = onGuide,
            interactionSource = guideInteraction,
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .bounceOnPress(guideInteraction)
                .testTag("settings_feature_guide_item")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconTile(Icons.Filled.AutoAwesome)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.feature_guide_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsProfileHeroCard(
    syncPrefs: com.yasinjahantigh.logarhythm.domain.sync.SyncPreferences,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val accountAccent = androidx.compose.ui.graphics.Color(SettingsCategory.ACCOUNT.accentHex)
    val avatarColor = remember(syncPrefs.accountAvatarColor) {
        val raw = syncPrefs.accountAvatarColor?.trim().orEmpty()
        if (raw.startsWith("#") && (raw.length == 7 || raw.length == 9)) {
            runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(raw)) }
                .getOrDefault(accountAccent)
        } else accountAccent
    }
    val isSignedIn = syncPrefs.hasAccount
    val titleText = when {
        !syncPrefs.accountDisplayName.isNullOrBlank() -> syncPrefs.accountDisplayName!!
        !syncPrefs.accountUsername.isNullOrBlank() -> "@${syncPrefs.accountUsername}"
        !syncPrefs.accountEmail.isNullOrBlank() -> syncPrefs.accountEmail!!
        isSignedIn -> stringResource(R.string.settings_category_account)
        else -> stringResource(R.string.settings_profile_signin_title)
    }
    val subtitleText = when {
        isSignedIn && !syncPrefs.accountUsername.isNullOrBlank() -> {
            val base = "@${syncPrefs.accountUsername}"
            if (syncPrefs.isPaired) "$base · ${stringResource(R.string.settings_profile_synced)}" else base
        }
        isSignedIn && !syncPrefs.accountEmail.isNullOrBlank() -> syncPrefs.accountEmail!!
        isSignedIn -> stringResource(R.string.settings_hub_account_sub)
        else -> stringResource(R.string.settings_profile_signin_sub)
    }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(24.dp),
        color = if (selected) {
            accountAccent.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.8.dp,
            color = if (selected) {
                accountAccent.copy(alpha = 0.55f)
            } else {
                accountAccent.copy(alpha = 0.24f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .bounceOnPress(interactionSource)
            .testTag("settings_category_account")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 76.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .background(
                        color = if (isSignedIn) avatarColor else accountAccent.copy(alpha = 0.16f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSignedIn) {
                    val initial = titleText.trimStart('@').firstOrNull()?.uppercaseChar()?.toString() ?: "L"
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = accountAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!selected) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun SettingsHubQuickControls(
    themeLabel: String,
    languageLabel: String,
    isFloatingModeActive: Boolean,
    onThemeClick: () -> Unit,
    onLanguageClick: () -> Unit,
    onToggleFloating: () -> Unit,
    onInboxClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsGroup(title = stringResource(R.string.settings_section_quick)) {
            SettingsActionItem(
                title = stringResource(R.string.settings_inbox_title),
                subtitle = stringResource(R.string.settings_inbox_desc),
                icon = Icons.Filled.Notifications,
                onClick = onInboxClick,
                testTag = "settings_hub_inbox_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_theme_title),
                subtitle = themeLabel,
                icon = Icons.Filled.DarkMode,
                onClick = onThemeClick,
                testTag = "settings_hub_theme_item"
            )
            SettingsActionItem(
                title = stringResource(R.string.settings_language_title),
                subtitle = languageLabel,
                icon = Icons.Filled.Language,
                onClick = onLanguageClick,
                testTag = "settings_hub_language_item"
            )
            SettingsSwitchItem(
                title = stringResource(R.string.settings_floating_lyrics_title),
                subtitle = stringResource(R.string.settings_floating_lyrics_desc),
                icon = Icons.Filled.PictureInPictureAlt,
                checked = isFloatingModeActive,
                onCheckedChange = { onToggleFloating() },
                rowTag = "settings_hub_floating_item",
                switchTag = "settings_hub_floating_switch"
            )
        }
    }
}

@Composable
private fun SettingsCategoryRowCard(
    category: SettingsCategory,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val categoryAccent = androidx.compose.ui.graphics.Color(category.accentHex)
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(22.dp),
        color = if (selected) {
            categoryAccent.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.7.dp,
            color = if (selected) {
                categoryAccent.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .bounceOnPress(interactionSource)
            .testTag("settings_category_${category.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 70.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconTile(
                icon = category.icon,
                accentColor = categoryAccent
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(category.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!selected) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
