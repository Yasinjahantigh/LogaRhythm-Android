package com.yasinjahantigh.logarhythm.feature.home

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.core.utils.PermissionUtils
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Lock
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import com.yasinjahantigh.logarhythm.domain.curation.TrackCuration
import com.yasinjahantigh.logarhythm.domain.model.DailyMix
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.core.utils.rememberMediaStoreConsent
import com.yasinjahantigh.logarhythm.feature.library.TrackListItem
import com.yasinjahantigh.logarhythm.feature.ai.MagicPlaylistSheet
import com.yasinjahantigh.logarhythm.feature.playlist.AddToPlaylistDialog
import com.yasinjahantigh.logarhythm.feature.playlist.CreatePlaylistDialog
import com.yasinjahantigh.logarhythm.feature.playlist.SongMenuBottomSheet
import com.yasinjahantigh.logarhythm.ui.designsystem.staggeredEntrance
import com.yasinjahantigh.logarhythm.ui.theme.DisplayFontFamily
import com.yasinjahantigh.logarhythm.domain.discovery.Discovery
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToStats: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToSearch: () -> Unit = {},
    onNavigateToDownload: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToTagEditor: (String) -> Unit = {},
    onNavigateToSync: () -> Unit = {},
    onNavigateToPlaylist: (Long) -> Unit = {},
    onNavigateToWrapped: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val dailyMixes by viewModel.dailyMixes.collectAsStateWithLifecycle()
    val artistMixes by viewModel.artistMixes.collectAsStateWithLifecycle()
    val artistPhotos by viewModel.artistPhotos.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val isLibraryLoaded by viewModel.isLibraryLoaded.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayed.collectAsStateWithLifecycle()
    val totalTimeMs by viewModel.totalListenTimeMs.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistArtworks by viewModel.playlistArtworks.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val rightNow by viewModel.rightNow.collectAsStateWithLifecycle()
    val onRepeat by viewModel.onRepeat.collectAsStateWithLifecycle()
    val becauseYouPlayed by viewModel.becauseYouPlayed.collectAsStateWithLifecycle()
    val followedArtists by viewModel.followedArtists.collectAsStateWithLifecycle()
    val libraryArtists by viewModel.libraryArtists.collectAsStateWithLifecycle()
    val radarReleases by viewModel.radarReleases.collectAsStateWithLifecycle()
    val radarUnseenCount by viewModel.radarUnseenCount.collectAsStateWithLifecycle()
    val radarRefreshing by viewModel.radarRefreshing.collectAsStateWithLifecycle()
    val releaseRadarEnabled by viewModel.releaseRadarEnabled.collectAsStateWithLifecycle()
    val quickPicks by viewModel.quickPicks.collectAsStateWithLifecycle()
    val quickPicksMinimized by viewModel.quickPicksMinimized.collectAsStateWithLifecycle()
    val homePlaylistsMinimized by viewModel.homePlaylistsMinimized.collectAsStateWithLifecycle()
    val homeFavoritesMinimized by viewModel.homeFavoritesMinimized.collectAsStateWithLifecycle()
    val uiVisibility by viewModel.uiVisibility.collectAsStateWithLifecycle()
    val activePeerListening by viewModel.activePeerListening.collectAsStateWithLifecycle()
    val activeLiveJam by viewModel.activeLiveJam.collectAsStateWithLifecycle()
    val liveJamRole by viewModel.liveJamRole.collectAsStateWithLifecycle()

    var selectedTrackForMenu by remember { mutableStateOf<Track?>(null) }
    var trackForAddToPlaylist by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var selectedMixForDetail by remember { mutableStateOf<DailyMix?>(null) }
    var selectedMixTitleOverride by remember { mutableStateOf<String?>(null) }
    var selectedMixDescOverride by remember { mutableStateOf<String?>(null) }
    var showMagicPlaylist by remember { mutableStateOf(false) }
    var showFeatureGuide by remember { mutableStateOf(false) }
    var aiMixBase by remember { mutableStateOf<DailyMix?>(null) }
    var inspectedRadarRelease by remember { mutableStateOf<com.yasinjahantigh.logarhythm.data.room.ArtistReleaseEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val mediaStoreConsent = rememberMediaStoreConsent()
    val emptyMoodMessage = stringResource(R.string.mood_empty)

    val isLibraryEmpty = remember(allTracks, dailyMixes, recentlyPlayed, mostPlayed) {
        allTracks.isEmpty() && dailyMixes.isEmpty() && recentlyPlayed.isEmpty() && mostPlayed.isEmpty()
    }

    var shelf by remember { mutableStateOf(JumpShelf.RECENT) }
    val shelves = remember(recentlyPlayed, recentlyAdded, onRepeat, mostPlayed) {
        listOf(
            JumpShelf.RECENT to recentlyPlayed,
            JumpShelf.NEW to recentlyAdded,
            JumpShelf.REPEAT to onRepeat.ifEmpty { mostPlayed }
        ).filter { it.second.isNotEmpty() }
    }
    val activeShelf = remember(shelves, shelf) {
        shelves.firstOrNull { it.first == shelf } ?: shelves.firstOrNull()
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding.current)
            )
        },
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen")
    ) { innerPadding ->
        if (!isLibraryLoaded && isLibraryEmpty) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else if (isLibraryEmpty) {
            var audioGranted by remember { mutableStateOf(PermissionUtils.hasAudioPermission(context)) }
            var askedOnce by remember { mutableStateOf(false) }
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                audioGranted = granted
                askedOnce = true
                if (granted) viewModel.rescanLibrary()
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (audioGranted) Icons.Filled.MusicNote else Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(id = if (audioGranted) R.string.home_title else R.string.permission_audio_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(id = if (audioGranted) R.string.home_empty_message else R.string.permission_audio_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                if (!audioGranted) {
                    Button(
                        onClick = {
                            if (askedOnce) {
                                // Android stops showing the prompt after a refusal; only Settings can grant it now.
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = android.net.Uri.fromParts("package", context.packageName, null)
                                    }
                                )
                            } else {
                                permissionLauncher.launch(PermissionUtils.getRequiredAudioPermission())
                            }
                        },
                        modifier = Modifier.testTag("home_grant_permission_button")
                    ) {
                        Text(
                            text = stringResource(
                                id = if (askedOnce) R.string.permission_open_settings else R.string.permission_grant_button
                            )
                        )
                    }
                } else {
                    Button(
                        onClick = viewModel::rescanLibrary,
                        modifier = Modifier.testTag("home_rescan_button")
                    ) {
                        Text(text = stringResource(id = R.string.home_rescan))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = onNavigateToLibrary,
                        modifier = Modifier.testTag("home_browse_library_button")
                    ) {
                        Text(text = stringResource(id = R.string.home_browse_library))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = onNavigateToDownload,
                    modifier = Modifier.testTag("home_download_button")
                ) {
                    Text(text = stringResource(id = R.string.home_download_card_title))
                }
            }
        } else {
            val bottomPadding = com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding.current
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1040.dp)
                        .testTag("home_content_list"),
                    contentPadding = PaddingValues(bottom = bottomPadding + 24.dp)
                ) {
                    item(key = "header") {
                        HomeHeader(
                            title = rightNow?.let { greetingFor(it.daypart) }
                                ?: stringResource(id = R.string.home_title),
                            onSearchClick = onNavigateToSearch,
                            onDownloadClick = onNavigateToDownload,
                            onStatsClick = if (totalTimeMs > 0L) onNavigateToStats else null,
                            onSyncClick = onNavigateToSync,
                            isJamActive = activeLiveJam != null,
                            modifier = Modifier.staggeredEntrance(0)
                        )
                    }

                    // Prominent top Nowruz Wrapped Persepolis Hero (seasonal window; always accessible from Settings & Stats)
                    val forceWrappedBannerForTesting = false
                    item(key = "wrapped_hero_banner") {
                        val wrappedCalStr by viewModel.wrappedCalendar.collectAsStateWithLifecycle()
                        val dismissedYear by viewModel.wrappedBannerDismissedYear.collectAsStateWithLifecycle()
                        val wrappedCal = com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar.fromKey(wrappedCalStr)
                        val curWrappedYear = com.yasinjahantigh.logarhythm.domain.wrapped.JalaliDate.currentYear(wrappedCal)
                        val showSeasonal = (forceWrappedBannerForTesting ||
                            com.yasinjahantigh.logarhythm.domain.wrapped.JalaliDate.isSeasonalBannerWindow(wrappedCal)) &&
                            dismissedYear != curWrappedYear
                        if (showSeasonal) {
                            androidx.compose.material3.Surface(
                                onClick = onNavigateToWrapped,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
                                color = androidx.compose.ui.graphics.Color(0xFF141311),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.2.dp,
                                    androidx.compose.ui.graphics.Color(0xFFD6B36E).copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("home_wrapped_seasonal_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "✦  ${stringResource(R.string.wrapped_brand_persepolis)}  ·  $curWrappedYear",
                                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = androidx.compose.ui.graphics.Color(0xFFD6B36E)
                                        )
                                        TextButton(
                                            onClick = { viewModel.dismissWrappedBanner(curWrappedYear) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Text(
                                                text = "×",
                                                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                                                color = androidx.compose.ui.graphics.Color(0xFFEFEADF).copy(alpha = 0.72f)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.wrapped_entry_title),
                                        style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = androidx.compose.ui.graphics.Color(0xFFEFEADF)
                                    )
                                    Text(
                                        text = stringResource(R.string.wrapped_entry_subtitle),
                                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                                        color = androidx.compose.ui.graphics.Color(0xFFEFEADF).copy(alpha = 0.78f)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    androidx.compose.material3.Surface(
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(99.dp),
                                        color = androidx.compose.ui.graphics.Color(0xFFD6B36E)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.wrapped_entry_cta),
                                            style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = androidx.compose.ui.graphics.Color(0xFF141311),
                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "feature_guide_banner") {
                        com.yasinjahantigh.logarhythm.ui.components.FeatureSpotlightBanner(
                            onOpenGuide = { showFeatureGuide = true }
                        )
                    }

                    if (activeLiveJam != null || activePeerListening != null) {
                        item(key = "partner_listening_banner") {
                            com.yasinjahantigh.logarhythm.feature.sync.PartnerListeningBanner(
                                peer = activePeerListening,
                                activeJam = activeLiveJam,
                                jamRole = liveJamRole,
                                onListenAlong = { activePeerListening?.let(viewModel::listenAlongToPeer) },
                                onHandoff = { activePeerListening?.let(viewModel::handoffFromPeer) },
                                onRemoteCommand = { cmd -> activePeerListening?.let { viewModel.sendPeerCommand(it, cmd) } },
                                onOpenRemotePlayer = { activePeerListening?.let(viewModel::openRemotePlayer) },
                                onJoinJam = viewModel::joinLiveJam,
                                onOpenSync = onNavigateToSync,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .staggeredEntrance(1)
                            )
                        }
                    }

                    if (uiVisibility.homeShowRightNow) {
                        rightNow?.takeIf { it.tracks.isNotEmpty() }?.let { now ->
                            item(key = "right_now") {
                                RightNowCard(
                                    rightNow = now,
                                    onPlay = viewModel::playRightNow,
                                    modifier = Modifier.staggeredEntrance(1)
                                )
                            }
                        }
                    }

                    if (uiVisibility.homeShowQuickActions && allTracks.isNotEmpty()) {
                        item(key = "quick_start") {
                            HomeQuickActionsBar(
                                onShuffleAll = viewModel::shuffleAllTracks,
                                onDownloadClick = onNavigateToDownload,
                                onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                                onAiMixClick = {
                                    aiMixBase = null
                                    showMagicPlaylist = true
                                },
                                modifier = Modifier.staggeredEntrance(2)
                            )
                        }
                    }

                    if (uiVisibility.homeShowQuickPicks && quickPicks.isNotEmpty()) {
                        item(key = "quick_picks") {
                            QuickPicksGrid(
                                items = quickPicks,
                                onItemClick = { item ->
                                    when (item.kind) {
                                        QuickPickKind.FAVORITES -> {
                                            onNavigateToPlaylist(com.yasinjahantigh.logarhythm.domain.model.Playlist.FAVORITES_ID)
                                        }
                                        QuickPickKind.PLAYLIST -> {
                                            item.playlistId?.let(onNavigateToPlaylist)
                                        }
                                        QuickPickKind.DAILY_MIX -> {
                                            val mix = dailyMixes.find { it.id == item.id }
                                                ?: DailyMix(id = item.id, tracks = item.tracks, seedDate = 0L)
                                            selectedMixTitleOverride = null
                                            selectedMixDescOverride = null
                                            selectedMixForDetail = mix
                                        }
                                        QuickPickKind.ARTIST -> {
                                            if (item.tracks.isNotEmpty()) {
                                                selectedMixTitleOverride = item.title
                                                selectedMixDescOverride = ""
                                                selectedMixForDetail = DailyMix(
                                                    id = item.id,
                                                    tracks = item.tracks,
                                                    seedDate = 0L
                                                )
                                            }
                                        }
                                    }
                                },
                                minimized = quickPicksMinimized,
                                onToggleMinimized = viewModel::toggleQuickPicksMinimized,
                                modifier = Modifier.staggeredEntrance(3)
                            )
                        }
                    }

                    if (uiVisibility.homeShowFavorites) {
                        item(key = "home_favorites") {
                            HomeFavoritesSection(
                                favoriteTracks = favoriteTracks,
                                minimized = homeFavoritesMinimized,
                                onToggleMinimized = viewModel::toggleHomeFavoritesMinimized,
                                onHideSection = {
                                    val toggle = com.yasinjahantigh.logarhythm.data.datastore.UiVisibilityToggle.HOME_SHOW_FAVORITES
                                    viewModel.setHomeSectionVisible(toggle, false)
                                    coroutineScope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = context.getString(R.string.home_section_hidden_snackbar),
                                            actionLabel = context.getString(R.string.action_undo),
                                            withDismissAction = true
                                        )
                                        if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                            viewModel.setHomeSectionVisible(toggle, true)
                                        }
                                    }
                                },
                                onPlayTrack = { list, index -> viewModel.playTracks(list, index) },
                                onShuffleFavorites = { viewModel.playFavorites(shuffle = true) },
                                onOpenFavoritesPlaylist = {
                                    onNavigateToPlaylist(com.yasinjahantigh.logarhythm.domain.model.Playlist.FAVORITES_ID)
                                },
                                modifier = Modifier.staggeredEntrance(3)
                            )
                        }
                    }

                    if (uiVisibility.homeShowPlaylists) {
                        item(key = "home_playlists") {
                            HomePlaylistsSection(
                                playlists = playlists,
                                playlistArtworks = playlistArtworks,
                                minimized = homePlaylistsMinimized,
                                onToggleMinimized = viewModel::toggleHomePlaylistsMinimized,
                                onHideSection = {
                                    val toggle = com.yasinjahantigh.logarhythm.data.datastore.UiVisibilityToggle.HOME_SHOW_PLAYLISTS
                                    viewModel.setHomeSectionVisible(toggle, false)
                                    coroutineScope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = context.getString(R.string.home_section_hidden_snackbar),
                                            actionLabel = context.getString(R.string.action_undo),
                                            withDismissAction = true
                                        )
                                        if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                            viewModel.setHomeSectionVisible(toggle, true)
                                        }
                                    }
                                },
                                onOpenPlaylist = onNavigateToPlaylist,
                                onPlayPlaylist = viewModel::playPlaylist,
                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                modifier = Modifier.staggeredEntrance(3)
                            )
                        }
                    }

                    // One shelf instead of three: recently played / new / on repeat share a row.
                    if (uiVisibility.homeShowJumpBackIn && activeShelf != null) {
                        item(key = "jump_back_in") {
                            Column(modifier = Modifier.staggeredEntrance(3)) {
                                HomeSectionHeader(title = stringResource(R.string.home_jump_back_in))
                                if (shelves.size > 1) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        shelves.forEach { (kind, _) ->
                                            FilterChip(
                                                selected = kind == activeShelf.first,
                                                onClick = { shelf = kind },
                                                label = { Text(stringResource(kind.titleRes)) },
                                                shape = CircleShape,
                                                modifier = Modifier.testTag("home_shelf_${kind.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                                androidx.compose.animation.AnimatedContent(
                                    targetState = activeShelf,
                                    transitionSpec = {
                                        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220))
                                            .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)))
                                    },
                                    label = "home_shelf_transition"
                                ) { shelfPair ->
                                    TrackShelf(
                                        tracks = shelfPair.second,
                                        tagPrefix = "home_shelf_${shelfPair.first.name.lowercase()}",
                                        onPlay = { list, index -> viewModel.playTracks(list, index) }
                                    )
                                }
                            }
                        }
                    }

                    if (uiVisibility.homeShowDailyMixes && artistMixes.isNotEmpty()) {
                        item(key = "artist_mixes") {
                            HomeArtistMixesSection(
                                mixes = artistMixes,
                                artistPhotos = artistPhotos,
                                onMixClick = { mix ->
                                    val title = if (mix.kind == com.yasinjahantigh.logarhythm.domain.mix.ArtistMixKind.RADIO) {
                                        context.getString(R.string.artist_mix_radio_title, mix.artistName)
                                    } else {
                                        context.getString(R.string.artist_mix_this_is_title, mix.artistName)
                                    }
                                    val desc = if (mix.kind == com.yasinjahantigh.logarhythm.domain.mix.ArtistMixKind.RADIO && mix.subtitleArtists.isNotEmpty()) {
                                        context.getString(R.string.artist_mix_radio_subtitle, mix.subtitleArtists.joinToString(", "))
                                    } else {
                                        context.getString(R.string.artist_mix_this_is_subtitle, mix.artistName)
                                    }
                                    selectedMixTitleOverride = title
                                    selectedMixDescOverride = desc
                                    selectedMixForDetail = DailyMix(
                                        id = mix.id,
                                        tracks = mix.tracks,
                                        seedDate = System.currentTimeMillis()
                                    )
                                },
                                onPlayMix = { mix -> viewModel.playTracks(mix.tracks, 0) }
                            )
                        }
                    }

                    if (uiVisibility.homeShowDailyMixes && dailyMixes.isNotEmpty()) {
                        item(key = "daily_mixes") {
                            Column {
                                HomeSectionHeader(title = stringResource(R.string.home_daily_mixes))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.testTag("daily_mixes_row")
                                ) {
                                    items(dailyMixes, key = { it.id }) { mix ->
                                        DailyMixCard(
                                            mix = mix,
                                            onClick = {
                                                selectedMixTitleOverride = null
                                                selectedMixDescOverride = null
                                                selectedMixForDetail = mix
                                            },
                                            onPlayMix = { viewModel.playTracks(mix.tracks, 0) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (uiVisibility.homeShowDailyMixes) {
                        becauseYouPlayed?.let { because ->
                            item(key = "because_played") {
                                Column {
                                    HomeSectionHeader(title = stringResource(R.string.home_because_played, because.seed.title))
                                    TrackShelf(
                                        tracks = because.tracks,
                                        tagPrefix = "because_played",
                                        onPlay = { list, index -> viewModel.playTracks(list, index) }
                                    )
                                }
                            }
                        }
                    }

                    if (followedArtists.isNotEmpty() || libraryArtists.isNotEmpty()) {
                        item(key = "release_radar") {
                            ReleaseRadarHomeSection(
                                followedArtists = followedArtists,
                                releases = radarReleases,
                                unseenCount = radarUnseenCount,
                                refreshing = radarRefreshing,
                                radarEnabled = releaseRadarEnabled,
                                onRefresh = {
                                    viewModel.refreshReleaseRadar { summary ->
                                        coroutineScope.launch {
                                            val msg = when {
                                                summary.newReleases.isNotEmpty() ->
                                                    context.getString(R.string.radar_found_new, summary.newReleases.size)
                                                summary.suggestVpn ->
                                                    context.getString(R.string.radar_check_failed_vpn)
                                                else ->
                                                    context.getString(R.string.radar_up_to_date)
                                            }
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    }
                                },
                                onDownloadRelease = { release ->
                                    viewModel.downloadRadarRelease(release) { queued ->
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(
                                                    if (queued) R.string.download_added_to_queue
                                                    else R.string.radar_download_not_found
                                                )
                                            )
                                        }
                                    }
                                },
                                onDismissRelease = viewModel::dismissRadarRelease,
                                onMarkSeen = viewModel::markRadarSeen,
                                onUnfollowArtist = viewModel::unfollowArtist,
                                onSetRadarEnabled = viewModel::setReleaseRadarEnabled,
                                onInspectRelease = { release -> inspectedRadarRelease = release },
                                libraryArtists = libraryArtists,
                                onToggleFollowArtist = viewModel::toggleFollowArtist
                            )
                        }
                    }

                    if (uiVisibility.homeShowMoods) {
                        item(key = "moods") {
                            Column {
                                HomeSectionHeader(title = stringResource(R.string.home_mixes_title))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    TrackCuration.Mood.entries.forEach { mood ->
                                        val moodTitle = stringResource(moodTitleRes(mood))
                                        MoodChip(
                                            mood = mood,
                                            onClick = {
                                                viewModel.loadMoodMix(
                                                    mood = mood,
                                                    onResult = { tracks ->
                                                        selectedMixTitleOverride = moodTitle
                                                        selectedMixDescOverride = ""
                                                        selectedMixForDetail = DailyMix(
                                                            id = "mood_${mood.name}",
                                                            tracks = tracks,
                                                            seedDate = 0L
                                                        )
                                                    },
                                                    onEmpty = {
                                                        coroutineScope.launch {
                                                            snackbarHostState.showSnackbar(emptyMoodMessage)
                                                        }
                                                    }
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (uiVisibility.homeShowStatsBanner && totalTimeMs > 0L) {
                        item(key = "stats") {
                            HomeStatsBanner(
                                totalTimeMs = totalTimeMs,
                                onClick = onNavigateToStats,
                                modifier = Modifier.staggeredEntrance(6)
                            )
                        }
                    }
                }
            }
        }
    }

    selectedTrackForMenu?.let { track ->
        SongMenuBottomSheet(
            track = track,
            onDismissRequest = { selectedTrackForMenu = null },
            onPlayNext = {
                viewModel.playNext(track)
                selectedTrackForMenu = null
            },
            onAddToQueue = {
                viewModel.addToQueue(track)
                selectedTrackForMenu = null
            },
            onAddToPlaylist = {
                selectedTrackForMenu = null
                trackForAddToPlaylist = track
            },
            onDeleteTrack = {
                mediaStoreConsent.delete(track, onApproved = { approvedTrack ->
                    viewModel.deleteTrack(approvedTrack) { deleted ->
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(if (deleted) R.string.song_deleted else R.string.track_delete_failed)
                            )
                        }
                    }
                }, onCancelled = {
                    coroutineScope.launch { snackbarHostState.showSnackbar(context.getString(R.string.track_delete_failed)) }
                })
                selectedTrackForMenu = null
            },
            onEditTrack = {
                selectedTrackForMenu = null
                onNavigateToTagEditor(track.id)
            },
            onHideTrack = {
                viewModel.hideTrack(track)
                selectedTrackForMenu = null
                coroutineScope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.track_hidden_toast, track.title),
                        actionLabel = context.getString(R.string.action_undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.unhideTrack(track.id)
                    }
                }
            }
        )
    }

    trackForAddToPlaylist?.let { track ->
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { trackForAddToPlaylist = null },
            onSelectPlaylist = { playlist ->
                viewModel.addTrackToPlaylist(playlist.id, track.id)
                trackForAddToPlaylist = null
            },
            onCreatePlaylist = { name ->
                viewModel.createPlaylist(name)
            }
        )
    }

    selectedMixForDetail?.let { mix ->
        DailyMixDetailBottomSheet(
            mix = mix,
            onDismiss = {
                selectedMixForDetail = null
                selectedMixTitleOverride = null
                selectedMixDescOverride = null
            },
            onPlayAll = { viewModel.playTracks(mix.tracks, 0) },
            onShufflePlay = { viewModel.playTracks(mix.tracks.shuffled(), 0) },
            onTrackClick = { index -> viewModel.playTracks(mix.tracks, index) },
            onRebuildWithAi = {
                aiMixBase = mix
                showMagicPlaylist = true
            },
            titleOverride = selectedMixTitleOverride,
            descriptionOverride = selectedMixDescOverride
        )
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showCreatePlaylistDialog = false
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.playlist_created_toast, name))
                }
            }
        )
    }

    if (showFeatureGuide) {
        com.yasinjahantigh.logarhythm.ui.components.FeatureGuideSheet(
            onDismiss = { showFeatureGuide = false }
        )
    }

    if (showMagicPlaylist) {
        MagicPlaylistSheet(
            baseMix = aiMixBase,
            onPlayMix = { tracks -> viewModel.playTracks(tracks, 0) },
            onDismiss = {
                showMagicPlaylist = false
                aiMixBase = null
            },
            onOpenSettings = {
                showMagicPlaylist = false
                aiMixBase = null
                onNavigateToSettings()
            }
        )
    }

    inspectedRadarRelease?.let { release ->
        val detailResult = remember(release) { viewModel.releaseToSearchResult(release) }
        val localTrack = remember(release, allTracks) {
            viewModel.findLocalTrack(release.artistName, release.title)
        }
        val sourceOverride = if (release.source.equals("itunes", ignoreCase = true)) "iTunes" else null
        com.yasinjahantigh.logarhythm.feature.download.OnlineTrackDetailSheet(
            result = detailResult,
            activeItem = null,
            isOnDevice = localTrack != null,
            onDownload = {
                viewModel.downloadRadarRelease(release) { queued ->
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(
                                if (queued) R.string.download_added_to_queue
                                else R.string.radar_download_not_found
                            )
                        )
                    }
                }
            },
            onPlayLocal = localTrack?.let { lt -> { viewModel.playTracks(listOf(lt), 0) } },
            sourceLabelOverride = sourceOverride,
            onDismiss = { inspectedRadarRelease = null }
        )
    }
}

private enum class JumpShelf(@androidx.annotation.StringRes val titleRes: Int) {
    RECENT(R.string.home_recently_played),
    NEW(R.string.home_recently_added),
    REPEAT(R.string.home_on_repeat)
}

@androidx.annotation.StringRes
private fun moodTitleRes(mood: TrackCuration.Mood): Int = when (mood) {
    TrackCuration.Mood.LATE_NIGHT_CHILL -> R.string.mood_late_night_chill
    TrackCuration.Mood.DEEP_FOCUS -> R.string.mood_deep_focus
    TrackCuration.Mood.ENERGY_BOOST -> R.string.mood_energy_boost
    TrackCuration.Mood.MELANCHOLY_RAIN -> R.string.mood_melancholy_rain
    TrackCuration.Mood.ACOUSTIC_MORNING -> R.string.mood_acoustic_morning
}

@Composable
private fun MoodChip(
    mood: TrackCuration.Mood,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onClick,
        modifier = Modifier.testTag("mood_${mood.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when (mood) {
                    TrackCuration.Mood.LATE_NIGHT_CHILL -> Icons.Filled.Bedtime
                    TrackCuration.Mood.DEEP_FOCUS -> Icons.Filled.CenterFocusStrong
                    TrackCuration.Mood.ENERGY_BOOST -> Icons.Filled.Whatshot
                    TrackCuration.Mood.MELANCHOLY_RAIN -> Icons.Filled.Cloud
                    TrackCuration.Mood.ACOUSTIC_MORNING -> Icons.Filled.WbSunny
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(moodTitleRes(mood)),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

