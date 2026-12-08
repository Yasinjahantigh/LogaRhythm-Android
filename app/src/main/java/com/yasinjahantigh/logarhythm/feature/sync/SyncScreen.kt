package com.yasinjahantigh.logarhythm.feature.sync

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.sync.QrCodeUtils
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SyncScreenTab {
    DEVICES,
    JAM,
    LIBRARY,
    SETTINGS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(
    onBack: () -> Unit,
    viewModel: SyncViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bottomPadding = LocalPlaybackBottomPadding.current

    var showQrDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    var selectedTabOrdinal by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val msg = when (event) {
                SyncToastEvent.RoomCreated -> {
                    showQrDialog = true
                    context.getString(R.string.sync_toast_room_created)
                }
                SyncToastEvent.RoomJoined -> {
                    showJoinDialog = false
                    context.getString(R.string.sync_toast_room_joined)
                }
                SyncToastEvent.RoomLeft -> {
                    showLeaveDialog = false
                    context.getString(R.string.sync_toast_room_left)
                }
                SyncToastEvent.SyncCompleted -> context.getString(R.string.sync_toast_synced)
                is SyncToastEvent.DownloadEnqueued -> context.getString(R.string.sync_toast_downloads_queued, event.count)
                is SyncToastEvent.PlaylistsImported -> context.getString(
                    R.string.sync_toast_playlists_imported,
                    event.summary.addedFavorites,
                    event.summary.updatedPlaylists
                )
                SyncToastEvent.ListenAlongStarted -> context.getString(R.string.sync_toast_listen_along_started)
                SyncToastEvent.ListenAlongNotLocal -> context.getString(R.string.sync_toast_listen_along_not_local)
                SyncToastEvent.InvalidQrOrCode -> context.getString(R.string.sync_toast_invalid_qr)
                SyncToastEvent.JamStarted -> context.getString(R.string.sync_toast_jam_started)
                SyncToastEvent.JamJoined -> context.getString(R.string.sync_toast_jam_joined)
                SyncToastEvent.JamStopped -> context.getString(R.string.sync_toast_jam_stopped)
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val qrPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) { QrCodeUtils.decodeQrFromUri(context, uri) }
                if (decoded != null) {
                    viewModel.joinWithRawInput(decoded)
                } else {
                    Toast.makeText(context, context.getString(R.string.sync_toast_qr_not_found_in_image), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.addExistingMusicFolder(treeUri)
        }
    }

    fun launchQrScanner() {
        runCatching {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build()
            val scanner = GmsBarcodeScanning.getClient(context, options)
            scanner.startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue?.trim()
                    if (!raw.isNullOrBlank()) {
                        viewModel.joinWithRawInput(raw)
                    } else {
                        Toast.makeText(context, context.getString(R.string.sync_toast_invalid_qr), Toast.LENGTH_SHORT).show()
                    }
                }
                .addOnFailureListener {
                    Toast.makeText(context, context.getString(R.string.sync_toast_scanner_unavailable), Toast.LENGTH_LONG).show()
                    showJoinDialog = true
                }
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.sync_toast_scanner_unavailable), Toast.LENGTH_LONG).show()
            showJoinDialog = true
        }
    }

    val visibleTabs = remember(uiState.prefs.isPaired) {
        if (uiState.prefs.isPaired) {
            listOf(SyncScreenTab.DEVICES, SyncScreenTab.JAM, SyncScreenTab.LIBRARY, SyncScreenTab.SETTINGS)
        } else {
            listOf(SyncScreenTab.DEVICES, SyncScreenTab.JAM, SyncScreenTab.SETTINGS)
        }
    }
    val safeTabIdx = selectedTabOrdinal.coerceIn(0, visibleTabs.lastIndex)
    val activeTab = visibleTabs[safeTabIdx]

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.sync_screen_title),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("sync_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.sync_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
            ) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = safeTabIdx,
                    edgePadding = 16.dp,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    visibleTabs.forEachIndexed { idx, tab ->
                        val label = when (tab) {
                            SyncScreenTab.DEVICES -> stringResource(R.string.sync_tab_devices)
                            SyncScreenTab.JAM -> stringResource(R.string.sync_tab_jam)
                            SyncScreenTab.LIBRARY -> stringResource(R.string.sync_tab_library)
                            SyncScreenTab.SETTINGS -> stringResource(R.string.sync_tab_settings)
                        }
                        Tab(
                            selected = idx == safeTabIdx,
                            onClick = { selectedTabOrdinal = idx },
                            text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("sync_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = bottomPadding + 28.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    uiState.lastError?.let { err ->
                        item(key = "error_banner") {
                            SyncErrorBanner(
                                error = err,
                                detail = uiState.lastErrorDetail,
                                onDismiss = viewModel::clearError
                            )
                        }
                    }

                    if (uiState.prefs.isPaired && uiState.activeJam != null && activeTab != SyncScreenTab.JAM) {
                        item(key = "active_jam_jump_pill") {
                            val jam = uiState.activeJam!!
                            val jamIndex = visibleTabs.indexOf(SyncScreenTab.JAM).coerceAtLeast(0)
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedTabOrdinal = jamIndex }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (uiState.jamRole == SyncJamRole.HOST) {
                                            stringResource(R.string.sync_jam_banner_hosting)
                                        } else {
                                            stringResource(R.string.sync_jam_banner_synced, jam.hostDeviceName)
                                        } + " • ${jam.track.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    when (activeTab) {
                        SyncScreenTab.DEVICES -> {
                            if (!uiState.prefs.isPaired) {
                                item(key = "unpaired_hero") {
                                    SyncUnpairedHeroCard(
                                        deviceName = uiState.effectiveDeviceName,
                                        isBusy = uiState.isBusy,
                                        onDeviceNameChange = viewModel::setDeviceName,
                                        onCreateRoom = viewModel::createRoom,
                                        onScanQr = ::launchQrScanner,
                                        onPickQrImage = {
                                            qrPhotoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onEnterCode = { showJoinDialog = true }
                                    )
                                }
                                item(key = "desktop_ready_hint") {
                                    CrossPlatformInfoCard()
                                }
                            } else {
                                item(key = "paired_header") {
                                    SyncPairedHeaderCard(
                                        roomId = uiState.prefs.roomId.orEmpty(),
                                        devices = uiState.room?.devices.orEmpty(),
                                        selfDeviceId = uiState.selfDeviceId,
                                        connectionState = uiState.connectionState,
                                        isSyncing = uiState.isSyncing,
                                        isBusy = uiState.isBusy,
                                        onSyncNow = viewModel::syncNow,
                                        onShowQr = {
                                            showQrDialog = true
                                            val expired = uiState.activePairCode.isNullOrBlank() ||
                                                (uiState.pairCodeExpiresAtMs > 0L && System.currentTimeMillis() >= uiState.pairCodeExpiresAtMs)
                                            if (expired) viewModel.refreshInviteCode()
                                        },
                                        onLeave = { showLeaveDialog = true }
                                    )
                                }

                                item(key = "device_jam_quick") {
                                    val jamIndex = visibleTabs.indexOf(SyncScreenTab.JAM).coerceAtLeast(0)
                                    DeviceJamQuickCard(
                                        activeJam = uiState.activeJam,
                                        jamRole = uiState.jamRole,
                                        isBusy = uiState.isJamBusy,
                                        hasCurrentLocalTrack = uiState.hasCurrentLocalTrack,
                                        onStartJam = viewModel::startLiveJam,
                                        onJoinJam = viewModel::joinLiveJam,
                                        onLeaveJam = viewModel::leaveLiveJam,
                                        onStopJam = viewModel::stopLiveJam,
                                        onOpenJamTab = { selectedTabOrdinal = jamIndex },
                                        deviceName = uiState.effectiveDeviceName,
                                        syncListening = uiState.prefs.syncListeningState,
                                        autoForeground = uiState.prefs.autoSyncForeground,
                                        onToggleListening = viewModel::setSyncListeningState,
                                        onToggleAutoForeground = viewModel::setAutoSyncForeground
                                    )
                                }

                                if (uiState.peerListening.isNotEmpty()) {
                                    item(key = "peer_listening_header") {
                                        SectionHeader(stringResource(R.string.sync_section_live_listening))
                                    }
                                    items(uiState.peerListening.size, key = { "peer_ls_${uiState.peerListening[it].deviceId}" }) { idx ->
                                        val item = uiState.peerListening[idx]
                                        PeerListeningCard(
                                            item = item,
                                            onListenAlong = { viewModel.listenAlong(item) },
                                            onHandoffContinueHere = { viewModel.handoffFromPeer(item) },
                                            onRemoteCommand = { cmd -> viewModel.sendDeviceCommand(item.deviceId, cmd) },
                                            onDownloadTrack = {
                                                viewModel.downloadMissingTrack(
                                                    SyncedTrackRef(
                                                        title = item.listening.title,
                                                        artist = item.listening.artist,
                                                        album = item.listening.album,
                                                        durationMs = item.listening.durationMs
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }

                                if (uiState.peerHistory.isNotEmpty()) {
                                    item(key = "peer_history_header") {
                                        SectionHeader(stringResource(R.string.sync_section_history))
                                    }
                                    item(key = "peer_history_card") {
                                        PeerHistoryCard(
                                            history = uiState.peerHistory.take(10),
                                            onActionClick = viewModel::playHistoryItem
                                        )
                                    }
                                }
                            }
                        }

                        SyncScreenTab.JAM -> {
                            if (!uiState.prefs.isPaired) {
                                item(key = "jam_pair_required") {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.sync_jam_pair_required_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = stringResource(R.string.sync_jam_pair_required_body),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            androidx.compose.material3.Button(
                                                onClick = { selectedTabOrdinal = 0 },
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(stringResource(R.string.sync_jam_go_to_devices))
                                            }
                                        }
                                    }
                                }
                            } else {
                                item(key = "live_jam_card") {
                                    LiveJamCard(
                                        activeJam = uiState.activeJam,
                                        jamRole = uiState.jamRole,
                                        missingTrack = uiState.jamMissingTrack,
                                        missingOnPeers = uiState.jamMissingOnPeers,
                                        pendingAutoPlay = uiState.jamPendingAutoPlay,
                                        isBusy = uiState.isJamBusy,
                                        hasCurrentLocalTrack = uiState.hasCurrentLocalTrack,
                                        onStartJam = viewModel::startLiveJam,
                                        onJoinJam = viewModel::joinLiveJam,
                                        onTakeOverHost = viewModel::takeOverJamHost,
                                        onLeaveJam = viewModel::leaveLiveJam,
                                        onStopJam = viewModel::stopLiveJam,
                                        onDownloadMissing = viewModel::downloadJamTrack,
                                        onSkipToShared = viewModel::skipJamToSharedTrack
                                    )
                                }
                            }

                            item(key = "jam_settings_card") {
                                JamSettingsCard(
                                    deviceName = uiState.effectiveDeviceName,
                                    syncListening = uiState.prefs.syncListeningState,
                                    autoForeground = uiState.prefs.autoSyncForeground,
                                    backgroundKeepAlive = uiState.prefs.backgroundSyncKeepAlive,
                                    preferredCatalog = uiState.prefs.preferredCatalog,
                                    onDeviceNameSave = viewModel::setDeviceName,
                                    onToggleListening = viewModel::setSyncListeningState,
                                    onToggleAutoForeground = viewModel::setAutoSyncForeground,
                                    onToggleBackgroundKeepAlive = viewModel::setBackgroundSyncKeepAlive,
                                    onSelectCatalog = viewModel::setPreferredCatalog,
                                    onOpenServerSettings = { showServerDialog = true }
                                )
                            }
                        }

                        SyncScreenTab.LIBRARY -> {
                            item(key = "library_diff_card") {
                                SyncedLibraryDiffCard(
                                    missingTracks = uiState.missingTracks,
                                    ownedTracks = uiState.ownedPeerTracks,
                                    peerPlaylistsCount = uiState.peerPlaylistsCount,
                                    isDownloadingBatch = uiState.isDownloadingBatch,
                                    onDownloadTrack = viewModel::downloadMissingTrack,
                                    onDownloadAllMissing = viewModel::downloadAllMissing,
                                    onImportPlaylists = viewModel::importPlaylistsAndFavorites,
                                    onPlayLocalTrack = viewModel::playLocalMatchedTrack
                                )
                            }
                        }

                        SyncScreenTab.SETTINGS -> {
                            item(key = "selective_card") {
                                SelectiveSyncSettingsCard(
                                    syncListening = uiState.prefs.syncListeningState,
                                    syncLibrary = uiState.prefs.syncLibraryTracks,
                                    syncPlaylists = uiState.prefs.syncPlaylists,
                                    autoForeground = uiState.prefs.autoSyncForeground,
                                    backgroundKeepAlive = uiState.prefs.backgroundSyncKeepAlive,
                                    preferredCatalog = uiState.prefs.preferredCatalog,
                                    onToggleListening = viewModel::setSyncListeningState,
                                    onToggleLibrary = viewModel::setSyncLibraryTracks,
                                    onTogglePlaylists = viewModel::setSyncPlaylists,
                                    onToggleAutoForeground = viewModel::setAutoSyncForeground,
                                    onToggleBackgroundKeepAlive = viewModel::setBackgroundSyncKeepAlive,
                                    onSelectCatalog = viewModel::setPreferredCatalog
                                )
                            }

                            item(key = "folders_header") {
                                SectionHeader(stringResource(R.string.sync_section_existing_folders))
                            }
                            item(key = "folders_card") {
                                ExistingMusicFoldersCard(
                                    folders = uiState.prefs.existingMusicFolders,
                                    scannedFileCount = uiState.scannedFolderFileCount,
                                    isScanning = uiState.isScanningFolders,
                                    onAddFolder = { folderPicker.launch(null) },
                                    onRemoveFolder = viewModel::removeExistingMusicFolder,
                                    onRescan = viewModel::rescanExistingFolders
                                )
                            }

                            item(key = "advanced_server") {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showServerDialog = true }
                                        .testTag("sync_custom_server_row")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 60.dp)
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Dns,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.sync_custom_server_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = uiState.prefs.customServerBaseUrl ?: uiState.activeBaseUrl,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "bottom_spacer") { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }

    if (showQrDialog && uiState.prefs.isPaired) {
        SyncQrInviteDialog(
            pairCode = uiState.activePairCode,
            expiresAtMs = uiState.pairCodeExpiresAtMs,
            customBaseUrl = uiState.prefs.customServerBaseUrl,
            isBusy = uiState.isBusy,
            onRefreshCode = viewModel::refreshInviteCode,
            onDismiss = { showQrDialog = false }
        )
    }

    if (showJoinDialog) {
        JoinSyncCodeDialog(
            isBusy = uiState.isBusy,
            onConfirm = { raw -> viewModel.joinWithRawInput(raw) },
            onDismiss = { showJoinDialog = false }
        )
    }

    uiState.pendingIncomingPayload?.let { incoming ->
        ConfirmIncomingSyncLinkDialog(
            payload = incoming,
            isBusy = uiState.isBusy,
            onConfirm = { viewModel.joinWithPayload(incoming) },
            onDismiss = viewModel::dismissPendingIncomingPayload
        )
    }

    if (showLeaveDialog) {
        LeaveSyncRoomDialog(
            onConfirm = viewModel::leaveRoom,
            onDismiss = { showLeaveDialog = false }
        )
    }

    if (showServerDialog) {
        CustomSyncServerDialog(
            currentUrl = uiState.prefs.customServerBaseUrl,
            defaultUrl = uiState.activeBaseUrl,
            onSave = { newUrl ->
                viewModel.setCustomServerBaseUrl(newUrl)
                showServerDialog = false
            },
            onDismiss = { showServerDialog = false }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 4.dp)
    )
}

@Composable
private fun CrossPlatformInfoCard() {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.secondaryContainer.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Laptop,
                contentDescription = null,
                tint = cs.onSecondaryContainer
            )
            Text(
                text = stringResource(R.string.sync_cross_platform_note),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSecondaryContainer
            )
        }
    }
}
