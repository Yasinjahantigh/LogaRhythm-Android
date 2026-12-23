package com.yasinjahantigh.logarhythm

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.yasinjahantigh.logarhythm.core.library.LibrarySync
import com.yasinjahantigh.logarhythm.core.utils.ArtworkColorExtractor
import com.yasinjahantigh.logarhythm.core.utils.ShakeDetector
import com.yasinjahantigh.logarhythm.data.analytics.AppLogBuffer
import com.yasinjahantigh.logarhythm.data.analytics.DiagnosticSnapshotCollector
import com.yasinjahantigh.logarhythm.data.analytics.InboxBroadcast
import com.yasinjahantigh.logarhythm.data.analytics.InboxRepository
import com.yasinjahantigh.logarhythm.data.analytics.InstallReporter
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.datastore.ThemePreferences
import com.yasinjahantigh.logarhythm.data.download.ShareLinkResolver
import com.yasinjahantigh.logarhythm.data.sync.SyncManager
import com.yasinjahantigh.logarhythm.data.update.UpdateManager
import com.yasinjahantigh.logarhythm.feature.onboarding.OnboardingScreen
import com.yasinjahantigh.logarhythm.feature.settings.PrivacyConsentSheet
import com.yasinjahantigh.logarhythm.feature.settings.ShakeBugReportSheet
import com.yasinjahantigh.logarhythm.feature.update.UpdateDialogHost
import com.yasinjahantigh.logarhythm.playback.PlayerController
import com.yasinjahantigh.logarhythm.ui.MainScreen
import com.yasinjahantigh.logarhythm.ui.theme.LogaRhythmTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesManager: PreferencesManager

    @Inject
    lateinit var playerController: PlayerController

    @Inject
    lateinit var librarySync: LibrarySync

    @Inject
    lateinit var updateManager: UpdateManager

    @Inject
    lateinit var shareLinkResolver: ShareLinkResolver

    @Inject
    lateinit var installReporter: InstallReporter

    @Inject
    lateinit var inboxRepository: InboxRepository

    @Inject
    lateinit var appLogBuffer: AppLogBuffer

    @Inject
    lateinit var diagnosticSnapshotCollector: DiagnosticSnapshotCollector

    @Inject
    lateinit var syncManager: SyncManager

    private var shareEventSeq by mutableStateOf(0)
    private var syncEventSeq by mutableStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
    }

    private fun handleIncomingShare(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_VIEW) {
            val dataUri = intent.data
            if (dataUri != null &&
                dataUri.scheme.equals("logarhythm", ignoreCase = true) &&
                dataUri.host.equals("sync", ignoreCase = true)
            ) {
                syncManager.submitIncomingDeepLink(dataUri.toString())
                syncEventSeq++
                return
            }
        }
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                shareLinkResolver.submitIncomingText(shared)
                shareEventSeq++
            }
        }
    }

    override fun onStart() {
        super.onStart()
        librarySync.onForeground()
        syncManager.onForeground()
        playerController.reconnectIfNeeded()
    }

    override fun onStop() {
        syncManager.onBackground()
        librarySync.onBackground()
        super.onStop()
    }

    override fun attachBaseContext(newBase: Context) {
        // This preference lives in SharedPreferences so it is available before Hilt/DataStore
        // is initialized. It does not overwrite Android's system language setting.
        val language = newBase.getSharedPreferences("music_settings", Context.MODE_PRIVATE)
            .getString("app_locale_override", "system") ?: "system"
        val locale = when (language) {
            "fa" -> Locale.forLanguageTag("fa")
            "en" -> Locale.forLanguageTag("en")
            else -> null
        }
        val configured = if (locale == null) {
            Locale.setDefault(newBase.resources.configuration.locales[0])
            newBase
        } else {
            Locale.setDefault(locale)
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            newBase.createConfigurationContext(config)
        }
        super.attachBaseContext(configured)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // We handle configuration changes ourselves (so pending system dialogs and playback UI survive
        // rotation); re-apply the edge-to-edge bar styling so it follows a light/dark switch.
        enableEdgeToEdge()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingShare(intent)
        enableEdgeToEdge()
        // Synchronous SharedPreferences mirror written by PreferencesManager, so the first
        // composed frame already knows whether onboarding is done.
        val onboardingBootstrap = getSharedPreferences(
            PreferencesManager.BOOTSTRAP_PREFS, Context.MODE_PRIVATE
        ).getBoolean(PreferencesManager.BOOTSTRAP_ONBOARDING_KEY, false)
        setContent {
            val themePrefs by preferencesManager.themePreferences.collectAsStateWithLifecycle(
                initialValue = ThemePreferences()
            )
            val themeMode = themePrefs.themeMode
            val themeStyle = themePrefs.themeStyle
            val themePresetId = themePrefs.themePresetId
            val customAccent = themePrefs.customAccentColor
            val customBase = themePrefs.customBase
            val cornerRoundness = themePrefs.cornerRoundness
            val customBackgroundUri = themePrefs.customBackgroundUri
            val customBackgroundAlpha = themePrefs.customBackgroundAlpha
            val appFont = themePrefs.appFont
            val customFontPath = themePrefs.customFontPath
            val isOnboardingCompleted by preferencesManager.isOnboardingCompleted.collectAsStateWithLifecycle(
                initialValue = onboardingBootstrap
            )
            val privacyConsentAnswered by preferencesManager.privacyConsentAnswered.collectAsStateWithLifecycle(
                initialValue = true
            )
            val currentTrack by playerController.currentTrack.collectAsStateWithLifecycle()
            val updateState by updateManager.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            var showShakeReportSheet by remember { mutableStateOf(false) }

            DisposableEffect(lifecycleOwner, isOnboardingCompleted) {
                if (!isOnboardingCompleted) return@DisposableEffect onDispose {}
                val detector = ShakeDetector(context) {
                    if (!showShakeReportSheet) {
                        appLogBuffer.log("UI", "Shake bug report triggered")
                        showShakeReportSheet = true
                    }
                }
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> detector.start()
                        Lifecycle.Event.ON_PAUSE -> detector.stop()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    detector.start()
                }
                onDispose {
                    detector.stop()
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            LaunchedEffect(isOnboardingCompleted) {
                if (isOnboardingCompleted) {
                    delay(3_000L)
                    updateManager.autoCheck()
                }
            }

            var pendingBroadcast by remember { mutableStateOf<InboxBroadcast?>(null) }
            LaunchedEffect(isOnboardingCompleted, privacyConsentAnswered) {
                if (isOnboardingCompleted && privacyConsentAnswered) {
                    delay(1_200L)
                    val seenPrefs = getSharedPreferences("inbox_seen", Context.MODE_PRIVATE)
                    val lastSeenId = seenPrefs.getLong("last_seen_broadcast_id", -1L)
                    inboxRepository.fetchInbox().onSuccess { snapshot ->
                        val newestUnseen = snapshot.broadcasts
                            .filter { it.id > lastSeenId || it.unreadAdmin > 0 }
                            .maxWithOrNull(compareBy<InboxBroadcast> { it.createdMs }.thenBy { it.id })
                        if (newestUnseen != null) {
                            pendingBroadcast = newestUnseen
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                updateManager.messages.collect { message ->
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }

            var seedArtworkColor by remember { mutableStateOf<Color?>(null) }

            // Decoded once per song (cached, 64px, debounced), drives the artwork color theme.
            LaunchedEffect(currentTrack?.artworkUri, themeStyle) {
                val uri = currentTrack?.artworkUri
                if (uri != null && themeStyle == "album_art") {
                    delay(120)
                    seedArtworkColor = ArtworkColorExtractor.extractDominantColor(
                        this@MainActivity,
                        uri
                    )
                } else {
                    seedArtworkColor = null
                }
            }

            LogaRhythmTheme(
                themeMode = themeMode,
                themeStyle = themeStyle,
                themePresetId = themePresetId,
                customAccentColor = Color(customAccent),
                customBase = customBase,
                cornerRoundness = cornerRoundness,
                appFont = appFont,
                customFontPath = customFontPath,
                seedArtworkColor = seedArtworkColor,
                hasCustomBackground = customBackgroundUri != null && isOnboardingCompleted
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (customBackgroundUri != null && isOnboardingCompleted) {
                            AsyncImage(
                                model = customBackgroundUri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            val isDark = when (themeStyle) {
                                "oled" -> true
                                "custom" -> customBase != "light"
                                else -> when (themeMode) {
                                    "light" -> false
                                    "dark" -> true
                                    else -> isSystemInDarkTheme()
                                }
                            }
                            val overlayColor = if (isDark) Color.Black else Color.White
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(overlayColor.copy(alpha = 1f - customBackgroundAlpha))
                            )
                        }

                        Crossfade(targetState = isOnboardingCompleted, label = "onboarding_crossfade") { completed ->
                            if (!completed) {
                                OnboardingScreen(
                                    onFinish = {
                                        scope.launch {
                                            preferencesManager.setOnboardingCompleted(true)
                                            // Permission was just answered in onboarding; index the library now.
                                            librarySync.requestRefresh(force = true)
                                        }
                                    }
                                )
                            } else {
                                MainScreen(
                                    seedTint = seedArtworkColor,
                                    shareEventSeq = shareEventSeq,
                                    syncEventSeq = syncEventSeq
                                )
                            }
                        }
                    }
                }
                if (isOnboardingCompleted) {
                    UpdateDialogHost(
                        state = updateState,
                        installedVersion = updateManager.installedVersion,
                        onDownload = updateManager::download,
                        onDismiss = updateManager::dismiss
                    )
                    if (!privacyConsentAnswered) {
                        PrivacyConsentSheet(
                            onConfirm = { crashEnabled, weeklyEnabled ->
                                scope.launch {
                                    preferencesManager.setPrivacyConsent(crashEnabled, weeklyEnabled)
                                }
                            }
                        )
                    } else {
                        pendingBroadcast?.let { broadcast ->
                            val dismissBroadcast = {
                                val seenPrefs = getSharedPreferences("inbox_seen", Context.MODE_PRIVATE)
                                val prev = seenPrefs.getLong("last_seen_broadcast_id", -1L)
                                seenPrefs.edit()
                                    .putLong("last_seen_broadcast_id", maxOf(prev, broadcast.id))
                                    .apply()
                                pendingBroadcast = null
                                scope.launch { inboxRepository.markAllRead() }
                                Unit
                            }
                            val hasSafeCta = broadcast.ctaLabel.isNotBlank() &&
                                broadcast.ctaUrl.startsWith("https://")
                            AlertDialog(
                                onDismissRequest = dismissBroadcast,
                                title = {
                                    Text(
                                        text = broadcast.title.ifBlank { stringResource(R.string.settings_inbox_title) },
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                text = {
                                    Column(
                                        modifier = Modifier
                                            .heightIn(max = 320.dp)
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        Text(
                                            text = broadcast.body,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                },
                                confirmButton = {
                                    if (hasSafeCta) {
                                        Button(
                                            onClick = {
                                                runCatching {
                                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(broadcast.ctaUrl)))
                                                }
                                                dismissBroadcast()
                                            }
                                        ) {
                                            Text(text = broadcast.ctaLabel)
                                        }
                                    } else {
                                        Button(onClick = dismissBroadcast) {
                                            Text(text = stringResource(R.string.inbox_popup_dismiss))
                                        }
                                    }
                                },
                                dismissButton = if (hasSafeCta) {
                                    {
                                        TextButton(onClick = dismissBroadcast) {
                                            Text(text = stringResource(R.string.inbox_popup_dismiss))
                                        }
                                    }
                                } else null
                            )
                        }
                    }
                    var showDiagnosticLogViewer by remember { mutableStateOf(false) }
                    if (showShakeReportSheet) {
                        ShakeBugReportSheet(
                            recentLogsCount = appLogBuffer.lineCount(),
                            onSubmit = { category, description, contact, includeLogs ->
                                val stateSnapshot = if (includeLogs) {
                                    runCatching { diagnosticSnapshotCollector.collectStateSnapshot() }.getOrDefault("")
                                } else ""
                                val payloadLogs = if (includeLogs) {
                                    diagnosticSnapshotCollector.buildReportLogsPayload(includeLogs = true)
                                } else ""
                                installReporter.sendUserReport(
                                    category = category,
                                    description = description,
                                    contact = contact,
                                    recentLogs = payloadLogs,
                                    deviceSnapshot = stateSnapshot
                                )
                            },
                            onOpenLogViewer = {
                                showShakeReportSheet = false
                                showDiagnosticLogViewer = true
                            },
                            onDismiss = { showShakeReportSheet = false }
                        )
                    }
                    if (showDiagnosticLogViewer) {
                        com.yasinjahantigh.logarhythm.feature.settings.DiagnosticLogViewerSheet(
                            lineCountProvider = { appLogBuffer.lineCount() },
                            sizeBytesProvider = { appLogBuffer.totalLogSizeBytes() },
                            reportLoader = { diagnosticSnapshotCollector.buildFullDiagnosticReport() },
                            onShareFile = { title -> diagnosticSnapshotCollector.shareFullDiagnosticLogFile(title) },
                            onClearLogs = { appLogBuffer.clearLogs() },
                            onDismiss = { showDiagnosticLogViewer = false }
                        )
                    }
                }
            }
        }
    }
}
