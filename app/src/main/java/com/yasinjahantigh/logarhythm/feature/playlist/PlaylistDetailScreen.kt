package com.yasinjahantigh.logarhythm.feature.playlist

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.yasinjahantigh.logarhythm.feature.editor.CoverBitmap
import com.yasinjahantigh.logarhythm.feature.editor.CoverCropDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.WindowInsets
import com.yasinjahantigh.logarhythm.ui.components.DetailHero
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.core.utils.TimeUtils
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.feature.library.LibraryEmptyHint
import com.yasinjahantigh.logarhythm.feature.library.SelectionAction
import com.yasinjahantigh.logarhythm.feature.library.SelectionActionBar
import com.yasinjahantigh.logarhythm.feature.library.SelectionTopBar
import com.yasinjahantigh.logarhythm.feature.library.TrackListItem
import com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistDetailViewModel = hiltViewModel()
) {
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val allPlaylists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val customCoverUri by viewModel.customCoverUri.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = LocalHapticFeedback.current
    val mediaStoreConsent = com.yasinjahantigh.logarhythm.core.utils.rememberMediaStoreConsent()

    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showAddTracksSheet by remember { mutableStateOf(false) }
    var pickedCoverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val decoded = CoverBitmap.decode(context, uri)
            if (decoded != null && !decoded.isRecycled) {
                pickedCoverBitmap = decoded
            }
        }
    }
    var selectedTrackForMenu by remember { mutableStateOf<Track?>(null) }
    var tracksForAddToPlaylist by remember { mutableStateOf<List<Track>?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showFilterBar by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    val filteredTracks = remember(tracks, filterQuery) {
        val q = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(filterQuery).lowercase()
        if (q.isEmpty()) tracks
        else tracks.filter {
            com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(it.title).lowercase().contains(q) ||
                com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(it.artist).lowercase().contains(q) ||
                com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(it.album).lowercase().contains(q)
        }
    }
    val selectedTracks = remember(tracks, selectedTrackIds) { tracks.filter { it.id in selectedTrackIds } }
    val totalDurationText = remember(tracks) { TimeUtils.formatDuration(tracks.sumOf { it.durationMs }) }
    val originalIndexById = remember(tracks) {
        HashMap<String, Int>(tracks.size).apply {
            tracks.forEachIndexed { idx, t -> putIfAbsent(t.id, idx) }
        }
    }

    fun exitSelection() {
        selectionMode = false
        selectedTrackIds = emptySet()
    }

    fun toggleSelection(track: Track) {
        val next = if (track.id in selectedTrackIds) selectedTrackIds - track.id else selectedTrackIds + track.id
        selectedTrackIds = next
        if (next.isEmpty()) selectionMode = false
    }

    fun startSelection(track: Track) {
        selectionMode = true
        selectedTrackIds = setOf(track.id)
    }

    BackHandler(enabled = selectionMode) { exitSelection() }

    val isBuiltIn = playlist?.isBuiltIn ?: false
    val displayName = if (isBuiltIn) stringResource(R.string.playlist_favorites) else (playlist?.name.orEmpty())

    val cropCoverTarget = pickedCoverBitmap?.takeUnless { it.isRecycled }
    if (cropCoverTarget != null) {
        CoverCropDialog(
            bitmap = cropCoverTarget,
            onConfirm = { bytes ->
                pickedCoverBitmap = null
                viewModel.setCustomCoverBytes(bytes)
            },
            onDismiss = { pickedCoverBitmap = null }
        )
    }

    if (showRenameDialog) {
        RenamePlaylistDialog(
            currentName = playlist?.name.orEmpty(),
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                viewModel.renamePlaylist(newName)
            }
        )
    }

    if (showDeleteDialog) {
        DeletePlaylistDialog(
            playlistName = displayName,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                viewModel.deletePlaylist(onDeleted = onNavigateBack)
            }
        )
    }

    if (showBatchDeleteDialog && selectedTracks.isNotEmpty()) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text(stringResource(R.string.selection_delete_confirm_title)) },
            text = { Text(stringResource(R.string.selection_delete_confirm_msg, selectedTracks.size)) },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        showBatchDeleteDialog = false
                        val targets = selectedTracks.toList()
                        mediaStoreConsent.deleteTracks(targets, onApproved = { approved ->
                            viewModel.deleteTracks(approved) { count ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.selection_deleted, count)
                                    )
                                }
                            }
                            exitSelection()
                        }, onCancelled = {
                            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.track_delete_failed)) }
                        })
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.btn_delete))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showBatchDeleteDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    tracksForAddToPlaylist?.let { selected ->
        AddToPlaylistDialog(
            playlists = allPlaylists,
            onDismiss = { tracksForAddToPlaylist = null },
            onSelectPlaylist = { target ->
                viewModel.addTracksToPlaylist(target.id, selected.map { it.id })
                tracksForAddToPlaylist = null
                exitSelection()
                scope.launch {
                    if (selected.size == 1) {
                        snackbarHostState.showSnackbar(context.getString(R.string.added_to_playlist, target.name))
                    } else {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.selection_added_to_playlist, selected.size, target.name)
                        )
                    }
                }
            },
            onCreatePlaylist = { name ->
                viewModel.createPlaylist(name)
            }
        )
    }

    selectedTrackForMenu?.let { track ->
        SongMenuBottomSheet(
            track = track,
            onDismissRequest = { selectedTrackForMenu = null },
            onPlayNext = {
                viewModel.playNext(track)
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.playing_next))
                }
            },
            onAddToQueue = {
                viewModel.addToQueue(track)
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.added_to_queue))
                }
            },
            onAddToPlaylist = {
                tracksForAddToPlaylist = listOf(track)
            },
            onRemoveFromPlaylist = {
                viewModel.removeTrack(track.id)
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.removed_from_playlist),
                        actionLabel = context.getString(R.string.action_undo),
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.addTracksToCurrentPlaylist(listOf(track.id))
                    }
                }
            },
            onDeleteTrack = {
                mediaStoreConsent.delete(track, onApproved = { approvedTrack ->
                    viewModel.deleteTrack(approvedTrack) { deleted ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(if (deleted) R.string.song_deleted else R.string.track_delete_failed)
                            )
                        }
                    }
                }, onCancelled = {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.track_delete_failed)) }
                })
            },
            onHideTrack = {
                viewModel.hideTrack(track)
                scope.launch {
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

    Scaffold(
        modifier = modifier.fillMaxSize().testTag("playlist_detail_screen"),
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        val bottomPadding = LocalPlaybackBottomPadding.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (selectionMode) {
                    SelectionTopBar(
                        selectedCount = selectedTracks.size,
                        allSelected = tracks.isNotEmpty() && selectedTracks.size == tracks.size,
                        onClose = ::exitSelection,
                        onToggleSelectAll = {
                            if (selectedTracks.size == tracks.size) {
                                exitSelection()
                            } else {
                                selectedTrackIds = tracks.map { it.id }.toSet()
                            }
                        },
                        modifier = Modifier.widthIn(max = 840.dp)
                    )
                }

                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = bottomPadding + 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .widthIn(max = 840.dp)
                ) {
                if (!selectionMode) {
                    item(key = "playlist_hero", contentType = "hero") {
                        DetailHero(
                            title = displayName,
                            meta = stringResource(R.string.playlist_track_count, tracks.size) +
                                " • " + totalDurationText,
                            artworkUri = customCoverUri ?: tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                            icon = if (isBuiltIn) Icons.Default.Favorite else Icons.AutoMirrored.Filled.QueueMusic,
                            onBack = onNavigateBack,
                            onPlay = viewModel::playAll,
                            onShuffle = viewModel::shuffleAll,
                            actionsEnabled = tracks.isNotEmpty(),
                            backTag = "playlist_back_button",
                            playTag = "btn_playlist_play",
                            shuffleTag = "btn_playlist_shuffle",
                            topEndAction = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { showAddTracksSheet = true },
                                        modifier = Modifier.testTag("playlist_add_songs_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                            contentDescription = stringResource(R.string.playlist_add_songs)
                                        )
                                    }
                                    if (tracks.isNotEmpty()) {
                                        IconButton(
                                            onClick = { selectionMode = true },
                                            modifier = Modifier.testTag("playlist_select_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Checklist,
                                                contentDescription = stringResource(R.string.selection_enter)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            showFilterBar = !showFilterBar
                                            if (!showFilterBar) filterQuery = ""
                                        },
                                        modifier = Modifier.testTag("playlist_search_button")
                                    ) {
                                        Icon(
                                            imageVector = if (showFilterBar) Icons.Default.Close else Icons.Default.Search,
                                            contentDescription = stringResource(R.string.list_filter_action)
                                        )
                                    }
                                    if (!isBuiltIn) {
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                viewModel.toggleFavorite()
                                            },
                                            modifier = Modifier.testTag("playlist_favorite_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = stringResource(
                                                    if (isFavorite) R.string.cd_unfavorite_playlist else R.string.cd_favorite_playlist
                                                ),
                                                tint = if (isFavorite) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        Box {
                                            IconButton(onClick = { showMenu = true }) {
                                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_playlist_menu))
                                            }
                                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.playlist_change_cover)) },
                                                    onClick = {
                                                        showMenu = false
                                                        coverPicker.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    }
                                                )
                                                if (customCoverUri != null) {
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.playlist_remove_cover)) },
                                                        onClick = {
                                                            showMenu = false
                                                            viewModel.clearCustomCover()
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.btn_rename)) },
                                                    onClick = { showMenu = false; showRenameDialog = true }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.btn_delete)) },
                                                    onClick = { showMenu = false; showDeleteDialog = true }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }
                    if (showFilterBar && tracks.isNotEmpty()) {
                        item(key = "playlist_filter_bar", contentType = "filter_bar") {
                            androidx.compose.material3.OutlinedTextField(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                placeholder = { Text(stringResource(R.string.list_filter_hint)) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                shape = MaterialTheme.shapes.small,
                                trailingIcon = if (filterQuery.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { filterQuery = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                        }
                                    }
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .testTag("playlist_search_field")
                            )
                        }
                    }
                }

                if (filteredTracks.isEmpty()) {
                    item(key = "playlist_empty", contentType = "empty_state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            LibraryEmptyHint(
                                text = stringResource(R.string.empty_playlist_tracks),
                                icon = if (isBuiltIn) Icons.Default.Favorite else Icons.AutoMirrored.Filled.QueueMusic,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (filterQuery.isBlank() && allTracks.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                FilledTonalButton(
                                    onClick = { showAddTracksSheet = true },
                                    modifier = Modifier.testTag("playlist_empty_add_songs_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.playlist_add_songs))
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredTracks,
                        key = { index, track -> "${track.id}_$index" },
                        contentType = { _, _ -> "track_row" }
                    ) { _, track ->
                        val originalIndex = originalIndexById[track.id] ?: 0
                        TrackListItem(
                            track = track,
                            onClick = {
                                if (selectionMode) toggleSelection(track) else viewModel.playTrackAt(originalIndex)
                            },
                            onMenuClick = { selectedTrackForMenu = track },
                            selectionMode = selectionMode,
                            isSelected = track.id in selectedTrackIds,
                            onLongClick = {
                                if (selectionMode) toggleSelection(track) else startSelection(track)
                            },
                            onPlayNext = { viewModel.playNext(track) }
                        )
                    }
                }
            }
            }

            if (selectionMode && selectedTracks.isNotEmpty()) {
                PlaylistSelectionBar(
                    selectedTracks = selectedTracks,
                    snackbarHostState = snackbarHostState,
                    onPlay = viewModel::playTracks,
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = { tracksForAddToPlaylist = it },
                    onFavorite = viewModel::addTracksToFavorites,
                    onRemove = { removed ->
                        val ids = removed.map { it.id }
                        viewModel.removeTracks(ids)
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = context.getString(R.string.selection_removed_from_playlist, ids.size),
                                actionLabel = context.getString(R.string.action_undo),
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.addTracksToCurrentPlaylist(ids)
                            }
                        }
                    },
                    onHide = { hidden ->
                        val ids = hidden.map { it.id }
                        viewModel.hideTracks(hidden)
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = context.getString(R.string.selection_hidden, ids.size),
                                actionLabel = context.getString(R.string.action_undo),
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.unhideTracks(ids)
                            }
                        }
                    },
                    onDelete = { showBatchDeleteDialog = true },
                    onDone = ::exitSelection,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomPadding + 10.dp)
                )
            }
        }
    }

    if (showAddTracksSheet) {
        val existingIds = remember(tracks) { tracks.mapTo(HashSet()) { it.id } }
        AddTracksToPlaylistSheet(
            playlistName = displayName,
            allTracks = allTracks,
            existingTrackIds = existingIds,
            onDismiss = { showAddTracksSheet = false },
            onConfirmAdd = { chosenIds ->
                showAddTracksSheet = false
                viewModel.addTracksToCurrentPlaylist(chosenIds)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.playlist_songs_added_fmt, chosenIds.size)
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTracksToPlaylistSheet(
    playlistName: String,
    allTracks: List<Track>,
    existingTrackIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirmAdd: (List<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var pickedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val candidateTracks = remember(allTracks, existingTrackIds, searchQuery) {
        val base = allTracks.filter { it.id !in existingTrackIds }
        val q = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(searchQuery).lowercase()
        if (q.isEmpty()) base
        else base.filter {
            com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(it.title).lowercase().contains(q) ||
                com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(it.artist).lowercase().contains(q) ||
                com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(it.album).lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.playlist_add_songs),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (playlistName.isNotBlank()) {
                        Text(
                            text = playlistName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (candidateTracks.isNotEmpty()) {
                    val allVisiblePicked = candidateTracks.all { it.id in pickedIds }
                    TextButton(
                        onClick = {
                            pickedIds = if (allVisiblePicked) {
                                pickedIds - candidateTracks.map { it.id }.toSet()
                            } else {
                                pickedIds + candidateTracks.map { it.id }
                            }
                        }
                    ) {
                        Text(
                            stringResource(
                                if (allVisiblePicked) R.string.selection_unselect_all else R.string.selection_select_all
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.list_filter_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_clear_search))
                        }
                    }
                } else null,
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (candidateTracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (searchQuery.isNotBlank()) R.string.playlist_search_no_matches
                            else R.string.playlist_all_songs_already_added
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    itemsIndexed(
                        items = candidateTracks,
                        key = { index, track -> "${track.id}_$index" },
                        contentType = { _, _ -> "candidate_track" }
                    ) { _, track ->
                        val isPicked = track.id in pickedIds
                        TrackListItem(
                            track = track,
                            selectionMode = true,
                            isSelected = isPicked,
                            onClick = {
                                pickedIds = if (isPicked) pickedIds - track.id else pickedIds + track.id
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.btn_cancel))
                }
                Button(
                    onClick = { onConfirmAdd(pickedIds.toList()) },
                    enabled = pickedIds.isNotEmpty(),
                    modifier = Modifier.weight(2f)
                ) {
                    Text(
                        if (pickedIds.isEmpty()) {
                            stringResource(R.string.playlist_add_songs)
                        } else {
                            stringResource(R.string.playlist_add_songs_count_fmt, pickedIds.size)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistSelectionBar(
    selectedTracks: List<Track>,
    snackbarHostState: SnackbarHostState,
    onPlay: (List<Track>) -> Unit,
    onPlayNext: (List<Track>) -> Unit,
    onAddToQueue: (List<Track>) -> Unit,
    onAddToPlaylist: (List<Track>) -> Unit,
    onFavorite: (List<Track>) -> Unit,
    onRemove: (List<Track>) -> Unit,
    onHide: (List<Track>) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val count = selectedTracks.size

    fun notify(res: Int) {
        scope.launch { snackbarHostState.showSnackbar(context.getString(res, count)) }
    }

    SelectionActionBar(
        actions = listOf(
            SelectionAction(
                icon = Icons.Filled.PlayArrow,
                label = stringResource(R.string.selection_play),
                onClick = {
                    onPlay(selectedTracks)
                    onDone()
                }
            ),
            SelectionAction(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                label = stringResource(R.string.action_play_next),
                onClick = {
                    onPlayNext(selectedTracks)
                    notify(R.string.selection_playing_next)
                    onDone()
                }
            ),
            SelectionAction(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                label = stringResource(R.string.action_add_to_queue),
                onClick = {
                    onAddToQueue(selectedTracks)
                    notify(R.string.selection_added_to_queue)
                    onDone()
                }
            ),
            SelectionAction(
                icon = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                label = stringResource(R.string.action_add_to_playlist),
                onClick = { onAddToPlaylist(selectedTracks) }
            ),
            SelectionAction(
                icon = Icons.Filled.Favorite,
                label = stringResource(R.string.selection_favorite),
                onClick = {
                    onFavorite(selectedTracks)
                    notify(R.string.selection_added_to_favorites)
                    onDone()
                }
            ),
            SelectionAction(
                icon = Icons.Filled.DeleteOutline,
                label = stringResource(R.string.action_remove_from_playlist),
                onClick = {
                    onRemove(selectedTracks)
                    onDone()
                }
            ),
            SelectionAction(
                icon = Icons.Filled.VisibilityOff,
                label = stringResource(R.string.action_hide_track),
                onClick = {
                    onHide(selectedTracks)
                    onDone()
                }
            ),
            SelectionAction(
                icon = Icons.Filled.Share,
                label = stringResource(R.string.selection_share),
                onClick = {
                    com.yasinjahantigh.logarhythm.core.utils.FileUtils.shareTracks(context, selectedTracks)
                    onDone()
                }
            ),
            SelectionAction(
                icon = Icons.Filled.Delete,
                label = stringResource(R.string.selection_delete),
                iconTint = MaterialTheme.colorScheme.error,
                onClick = onDelete
            )
        ),
        modifier = modifier
    )
}
