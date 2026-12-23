package com.yasinjahantigh.logarhythm.feature.download

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding
import kotlinx.coroutines.launch

@Composable
fun DownloadScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToTagEditor: (String) -> Unit = {},
    viewModel: DownloadViewModel = hiltViewModel()
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val alternatives by viewModel.alternatives.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val sourceFilter by viewModel.sourceFilter.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val savedCollections by viewModel.savedCollections.collectAsStateWithLifecycle()
    val collectionDetail by viewModel.collectionDetail.collectAsStateWithLifecycle()
    val albumSummary by viewModel.albumSummary.collectAsStateWithLifecycle()
    val albumPreview by viewModel.albumPreview.collectAsStateWithLifecycle()
    val albumBusy by viewModel.albumBusy.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val version by viewModel.ytdlpVersion.collectAsStateWithLifecycle()
    val cookiesImported by viewModel.cookiesImported.collectAsStateWithLifecycle()
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    val freshResults by viewModel.freshResults.collectAsStateWithLifecycle()
    val popularResults by viewModel.popularResults.collectAsStateWithLifecycle()
    val topPersonalArtists by viewModel.topPersonalArtists.collectAsStateWithLifecycle()
    val qualityPref by viewModel.downloadQualityPref.collectAsStateWithLifecycle()
    val pendingShareText by viewModel.pendingShareText.collectAsStateWithLifecycle()
    val routingStatus by viewModel.routingStatus.collectAsStateWithLifecycle()
    val showOwned by viewModel.showOwned.collectAsStateWithLifecycle()
    val spotifyImport by viewModel.spotifyImport.collectAsStateWithLifecycle()
    var inspectedTrack by remember { mutableStateOf<DownloadSearchResult?>(null) }

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    albumPreview?.let { preview ->
        AlbumDownloadDialog(
            preview = preview,
            busy = albumBusy,
            onDismiss = viewModel::dismissAlbumPreview,
            onConfirm = viewModel::confirmAlbumDownload
        )
    }
    if (albumBusy && albumPreview == null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.download_album)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.album_resolving))
                }
            },
            confirmButton = {}
        )
    }

    LaunchedEffect(albumSummary) {
        val summary = albumSummary ?: return@LaunchedEffect
        Toast.makeText(
            context,
            when {
                !summary.found -> context.getString(R.string.download_album_not_found)
                summary.queued == 0 -> context.getString(R.string.download_album_none)
                summary.failed > 0 -> context.getString(R.string.download_album_partial, summary.album, summary.queued, summary.failed)
                else -> context.getString(R.string.download_album_queued, summary.album, summary.queued)
            },
            Toast.LENGTH_LONG
        ).show()
        viewModel.clearAlbumSummary()
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showWebBrowser by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pendingShareText) {
        if (pendingShareText != null) {
            selectedTab = 0
            viewModel.consumeSharedLink {
                selectedTab = 1
            }
        }
    }
    var pendingStart by remember { mutableStateOf<(() -> Unit)?>(null) }
    val searchListState = androidx.compose.foundation.lazy.rememberLazyListState()

    val writePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingStart
        pendingStart = null
        if (granted) {
            action?.invoke()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.download_error_storage))
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val cookiePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importCookies(uri)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.cookieImport.collect { success ->
            snackbarHostState.showSnackbar(
                context.getString(
                    if (success) R.string.download_settings_cookies_import_success
                    else R.string.download_settings_cookies_import_invalid
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.savedEvents.collect { event ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            snackbarHostState.showSnackbar(
                context.getString(
                    if (event.usedFallback) R.string.download_fallback_notice
                    else R.string.download_saved_message,
                    event.title
                )
            )
        }
    }

    fun startDownload(result: DownloadSearchResult) {
        val action: () -> Unit = {
            viewModel.enqueue(result)
            selectedTab = 1
        }
        val needsLegacyWrite = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        if (needsLegacyWrite) {
            pendingStart = action
            runCatching {
                writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }.onFailure {
                pendingStart = null
                action()
            }
        } else {
            action()
        }
    }

    val bottomPadding = LocalPlaybackBottomPadding.current + 24.dp

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("download_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = LocalPlaybackBottomPadding.current)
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
                val activeDownloadCount = remember(history) { history.count { it.isActive } }
                val failedDownloadCount = remember(history) {
                    history.count { it.status == com.yasinjahantigh.logarhythm.domain.model.DownloadStatus.FAILED }
                }
                DownloadHeader(
                    onBack = onNavigateBack,
                    onOpenSettings = { showSettings = true },
                    isVpnActive = routingStatus.isVpnActive
                )
                com.yasinjahantigh.logarhythm.ui.components.FeatureMicroTip(
                    hintId = com.yasinjahantigh.logarhythm.ui.components.FeatureHintIds.DOWNLOAD_PREVIEW,
                    text = stringResource(R.string.tip_download_preview),
                    icon = Icons.Filled.Download,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
                DownloadSegmentedTabs(
                    selectedTab = selectedTab,
                    activeCount = activeDownloadCount,
                    failedCount = failedDownloadCount,
                    onSelectTab = { selectedTab = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    androidx.compose.animation.AnimatedContent(
                        targetState = selectedTab,
                        label = "download_tab_switch"
                    ) { tab ->
                        if (tab == 0) {
                            DownloadSearchTab(
                                query = query,
                                onQueryChange = viewModel::onQueryChange,
                                onSearch = { viewModel.search() },
                                state = searchState,
                                sourceFilter = sourceFilter,
                                onSourceFilterChange = viewModel::setSourceFilter,
                                categoryFilter = categoryFilter,
                                onCategoryFilterChange = viewModel::setCategoryFilter,
                                savedCollections = savedCollections,
                                onOpenSavedCollection = viewModel::openSavedCollection,
                                listState = searchListState,
                                recentSearches = recentSearches,
                                onSelectRecent = viewModel::selectRecent,
                                onRemoveRecent = viewModel::removeRecent,
                                onClearRecent = viewModel::clearRecent,
                                history = history,
                                preparing = preparing,
                                bottomPadding = bottomPadding,
                                onResultClick = { item ->
                                    if (item.kind == com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind.TRACK) {
                                        inspectedTrack = item
                                    } else {
                                        viewModel.openCollection(item)
                                    }
                                },
                                onDownloadTrack = { item -> startDownload(item) },
                                onDownloadAlbum = viewModel::previewAlbum,
                                routingStatus = routingStatus,
                                previewState = previewState,
                                onTogglePreview = viewModel::togglePreview,
                                freshResults = freshResults,
                                popularResults = popularResults,
                                topPersonalArtists = topPersonalArtists,
                                showOwned = showOwned,
                                onToggleShowOwned = viewModel::toggleShowOwned,
                                onOpenSpotifyImport = { viewModel.openSpotifyImport() },
                                onOpenWebSearch = { showWebBrowser = true },
                                onRetry = { viewModel.search() }
                            )
                        } else {
                            DownloadHistoryTab(
                                history = history,
                                bottomPadding = bottomPadding,
                                onPlay = viewModel::play,
                                onOpen = { openWith(context, it) },
                                onShare = { share(context, it) },
                                onCancel = viewModel::cancel,
                                onRetry = viewModel::retry,
                                onRetryAllFailed = viewModel::retryAllFailed,
                                onFindAlternatives = viewModel::findAlternatives,
                                onRemove = viewModel::remove,
                                onClearFinished = viewModel::clearFinished,
                                onEditTags = { item ->
                                    item.mediaStoreId?.let { id -> onNavigateToTagEditor("local:$id") }
                                },
                                onInspect = { item -> inspectedTrack = viewModel.toSearchResult(item) }
                            )
                        }
                    }
                }
            }
        }
    }

    collectionDetail?.let { detail ->
        val followedKeys by viewModel.followedArtistKeys.collectAsStateWithLifecycle()
        val isFollowed = viewModel.isArtistFollowed(detail.header.title, followedKeys)
        DownloadCollectionSheet(
            state = detail,
            history = history,
            isArtistFollowed = isFollowed,
            onToggleFollowArtist = { viewModel.toggleFollowCollectionArtist(detail.header) },
            previewState = previewState,
            onTogglePreview = viewModel::togglePreview,
            onDismiss = viewModel::closeCollection,
            onRefresh = { viewModel.openCollection(detail.header, forceRefresh = true) },
            onDownloadAll = { tracks ->
                viewModel.downloadAllFromCollection(detail.header.title, tracks)
                viewModel.closeCollection()
            },
            onTrackClick = { track -> inspectedTrack = track },
            onTrackDownload = { track -> startDownload(track) },
            onAlbumClick = { albumItem -> viewModel.openCollection(albumItem) }
        )
    }

    inspectedTrack?.let { track ->
        val activeItem = history.firstOrNull {
            it.sourceUrl == track.url || (it.videoId == track.id && it.source == track.source)
        }
        val localTrack = viewModel.findLocalTrack(track)
        val isOnDevice = localTrack != null || (activeItem?.status == com.yasinjahantigh.logarhythm.domain.model.DownloadStatus.SAVED && activeItem.contentUri != null)
        val playLocalAction: (() -> Unit)? = when {
            localTrack != null -> { { viewModel.playLocalTrack(localTrack) } }
            activeItem?.status == com.yasinjahantigh.logarhythm.domain.model.DownloadStatus.SAVED && activeItem.contentUri != null -> {
                { viewModel.play(activeItem) }
            }
            else -> null
        }
        val pKey = viewModel.isPreviewKey(track)
        OnlineTrackDetailSheet(
            result = track,
            activeItem = activeItem,
            isOnDevice = isOnDevice,
            isPreviewLoading = previewState.trackKey == pKey && previewState.isLoading,
            isPreviewPlaying = previewState.trackKey == pKey && previewState.isPlaying,
            onTogglePreview = { viewModel.togglePreview(track) },
            onDownload = { startDownload(track) },
            onPlayLocal = playLocalAction,
            onDownloadAlbum = { viewModel.previewAlbum(track) },
            onArtistClick = {
                selectedTab = 0
                viewModel.openArtistFromTrack(track)
            },
            onDismiss = { inspectedTrack = null }
        )
    }

    alternatives?.let { altState ->
        DownloadAlternativesSheet(
            state = altState,
            onRetry = viewModel::retryAlternatives,
            onDownload = { candidate ->
                viewModel.downloadAlternative(candidate)
                selectedTab = 1
            },
            onDismiss = viewModel::dismissAlternatives
        )
    }

    if (showSettings) {
        DownloadSettingsSheet(
            version = version,
            updateState = updateState,
            onUpdate = viewModel::updateYtdlp,
            cookiesImported = cookiesImported,
            onImportCookies = { cookiePicker.launch(arrayOf("*/*")) },
            onClearCookies = viewModel::clearCookies,
            qualityPref = qualityPref,
            onQualityChange = viewModel::setDownloadQuality,
            onDismiss = { showSettings = false }
        )
    }

    if (spotifyImport.isOpen) {
        SpotifyPlaylistImportSheet(
            state = spotifyImport,
            onLinkChange = viewModel::onSpotifyLinkChange,
            onLoad = { viewModel.loadSpotifyPlaylist() },
            onConfirmDownload = { indices, createPlaylist ->
                viewModel.confirmSpotifyDownload(indices, createPlaylist) {
                    selectedTab = 1
                }
            },
            onDismiss = viewModel::dismissSpotifyImport
        )
    }

    if (showWebBrowser) {
        WebMusicBrowserDialog(
            initialQuery = query,
            onEnqueueAudio = viewModel::enqueueDirectWebAudio,
            onOpenDownloadsTab = { selectedTab = 1 },
            onDismiss = { showWebBrowser = false }
        )
    }
}

@Composable
private fun DownloadHeader(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    isVpnActive: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 8.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("download_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back)
            )
        }
        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
            Text(
                text = stringResource(R.string.download_screen_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
        // Subtle live connection pill (VPN / Direct)
        Surface(
            shape = CircleShape,
            color = if (isVpnActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier.padding(end = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (isVpnActive) Color(0xFF22C55E)
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                )
                Icon(
                    imageVector = Icons.Filled.VpnLock,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = if (isVpnActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(if (isVpnActive) R.string.download_status_vpn_on else R.string.download_status_direct),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isVpnActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        FilledTonalIconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("download_settings_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = stringResource(R.string.cd_download_settings)
            )
        }
    }
}

@Composable
private fun DownloadSegmentedTabs(
    selectedTab: Int,
    activeCount: Int,
    failedCount: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val tabs = listOf(
                Triple(0, Icons.Filled.Search, stringResource(R.string.download_tab_search)),
                Triple(1, Icons.Filled.Download, stringResource(R.string.download_tab_downloads))
            )
            tabs.forEach { (idx, icon, label) ->
                val isSelected = selectedTab == idx
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectTab(idx) }
                        .testTag(if (idx == 0) "download_tab_search" else "download_tab_downloads")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        if (idx == 1 && (activeCount > 0 || failedCount > 0)) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = if (activeCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            ) {
                                Text(
                                    text = (if (activeCount > 0) activeCount else failedCount).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeCount > 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun openWith(context: Context, item: DownloadItem) {
    val uri = item.contentUri?.let(Uri::parse) ?: return
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "audio/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, null))
    }.onFailure {
        Toast.makeText(context, R.string.download_error_content, Toast.LENGTH_SHORT).show()
    }
}

private fun share(context: Context, item: DownloadItem) {
    val uri = item.contentUri?.let(Uri::parse) ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, null))
    }.onFailure {
        Toast.makeText(context, R.string.cannot_share_file, Toast.LENGTH_SHORT).show()
    }
}
