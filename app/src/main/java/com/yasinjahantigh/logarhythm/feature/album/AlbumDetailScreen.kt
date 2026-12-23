package com.yasinjahantigh.logarhythm.feature.album

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.WindowInsets
import com.yasinjahantigh.logarhythm.ui.components.DetailHero
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.feature.artist.ArtistSplitViewModel
import com.yasinjahantigh.logarhythm.feature.library.BatchDeleteConfirmDialog
import com.yasinjahantigh.logarhythm.feature.library.LibraryEmptyHint
import com.yasinjahantigh.logarhythm.feature.library.SelectionAction
import com.yasinjahantigh.logarhythm.feature.library.SelectionActionBar
import com.yasinjahantigh.logarhythm.feature.library.SelectionTopBar
import com.yasinjahantigh.logarhythm.feature.library.TrackListItem
import com.yasinjahantigh.logarhythm.feature.playlist.AddToPlaylistDialog
import com.yasinjahantigh.logarhythm.feature.playlist.PlaylistViewModel
import com.yasinjahantigh.logarhythm.feature.playlist.SongMenuBottomSheet
import com.yasinjahantigh.logarhythm.ui.components.rememberArtistNavigationHandler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToArtist: ((String) -> Unit)? = null,
    viewModel: AlbumDetailViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    artistSplitViewModel: ArtistSplitViewModel = hiltViewModel()
) {
    val album by viewModel.album.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val playlists by playlistViewModel.playlists.collectAsStateWithLifecycle()
    val artistSplitConfig by artistSplitViewModel.config.collectAsStateWithLifecycle()
    val safeNavigateToArtist = rememberArtistNavigationHandler(artistSplitConfig, onNavigateToArtist)

    var selectedTrackForMenu by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    val selectedTracks = remember(tracks, selectedTrackIds) { tracks.filter { it.id in selectedTrackIds } }
    fun exitSelection() { selectionMode = false; selectedTrackIds = emptySet() }
    fun toggleSelection(track: Track) {
        val next = if (track.id in selectedTrackIds) selectedTrackIds - track.id else selectedTrackIds + track.id
        selectedTrackIds = next
        if (next.isEmpty()) selectionMode = false
    }
    BackHandler(enabled = selectionMode) { exitSelection() }
    val context = LocalContext.current
    val mediaStoreConsent = com.yasinjahantigh.logarhythm.core.utils.rememberMediaStoreConsent()

    if (showBatchDeleteDialog && selectedTracks.isNotEmpty()) {
        BatchDeleteConfirmDialog(
            count = selectedTracks.size,
            onDismiss = { showBatchDeleteDialog = false },
            onConfirm = {
                showBatchDeleteDialog = false
                mediaStoreConsent.deleteTracks(selectedTracks, onApproved = { approved ->
                    viewModel.deleteTracks(approved) { count ->
                        Toast.makeText(context, context.getString(R.string.selection_deleted, count), Toast.LENGTH_SHORT).show()
                    }
                    exitSelection()
                }, onCancelled = {
                    Toast.makeText(context, context.getString(R.string.track_delete_failed), Toast.LENGTH_SHORT).show()
                })
            }
        )
    }

    if (selectedTrackForMenu != null) {
        val menuTrack = selectedTrackForMenu!!
        SongMenuBottomSheet(
            track = menuTrack,
            onDismissRequest = { selectedTrackForMenu = null },
            onPlayNext = { viewModel.playNext(menuTrack) },
            onAddToQueue = { viewModel.addToQueue(menuTrack) },
            onAddToPlaylist = { showAddToPlaylistDialog = true },
            onGoToArtist = if (onNavigateToArtist != null && menuTrack.artist.isNotBlank() && menuTrack.artist != "Unknown Artist") {
                { artistName -> onNavigateToArtist(artistName) }
            } else null,
            onDeleteTrack = {
                mediaStoreConsent.delete(menuTrack, onApproved = { approvedTrack ->
                    viewModel.deleteTrack(approvedTrack) { deleted ->
                        Toast.makeText(
                            context,
                            context.getString(if (deleted) R.string.song_deleted else R.string.track_delete_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }, onCancelled = {
                    Toast.makeText(context, context.getString(R.string.track_delete_failed), Toast.LENGTH_SHORT).show()
                })
            },
            onHideTrack = {
                viewModel.hideTrack(menuTrack)
                Toast.makeText(context, context.getString(R.string.track_hidden_toast, menuTrack.title), Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAddToPlaylistDialog && selectedTrackForMenu != null) {
        val targetTrack = selectedTrackForMenu!!
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { showAddToPlaylistDialog = false },
            onSelectPlaylist = { playlist ->
                playlistViewModel.addTrackToPlaylist(playlist.id, targetTrack.id)
                showAddToPlaylistDialog = false
                Toast.makeText(context, context.getString(R.string.added_to_playlist, playlist.name), Toast.LENGTH_SHORT).show()
            },
            onCreatePlaylist = { name ->
                playlistViewModel.createPlaylist(name)
            }
        )
    }

    val displayAlbumName = if (viewModel.albumName.isBlank() ||
        viewModel.albumName.equals("<unknown>", ignoreCase = true) ||
        viewModel.albumName.equals("unknown", ignoreCase = true) ||
        viewModel.albumName.equals("null", ignoreCase = true)
    ) {
        stringResource(R.string.unknown_album)
    } else viewModel.albumName

    val rawArtistName = album?.artist ?: tracks.firstOrNull()?.artist.orEmpty()
    val displayArtistName = if (rawArtistName.isBlank() ||
        rawArtistName.equals("<unknown>", ignoreCase = true) ||
        rawArtistName.equals("unknown", ignoreCase = true) ||
        rawArtistName.equals("null", ignoreCase = true)
    ) {
        stringResource(R.string.unknown_artist)
    } else rawArtistName

    Scaffold(
        modifier = modifier.fillMaxSize().testTag("album_detail_screen"),
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
    ) { innerPadding ->
        val bottomPadding = com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding.current
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (selectionMode) {
                    SelectionTopBar(
                        selectedCount = selectedTracks.size,
                        allSelected = tracks.isNotEmpty() && selectedTracks.size == tracks.size,
                        onClose = ::exitSelection,
                        onToggleSelectAll = {
                            selectedTrackIds = if (selectedTracks.size == tracks.size) emptySet()
                            else tracks.map { it.id }.toSet()
                        }
                    )
                }
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = bottomPadding + 16.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    if (!selectionMode) {
                        item {
                            DetailHero(
                                title = displayAlbumName,
                                subtitle = displayArtistName,
                                onSubtitleClick = safeNavigateToArtist?.let { nav -> { nav(rawArtistName.ifBlank { displayArtistName }) } },
                                meta = if ((album?.year ?: 0) > 0) {
                                    "${album!!.year} • ${stringResource(R.string.album_track_count, tracks.size)}"
                                } else {
                                    stringResource(R.string.album_track_count, tracks.size)
                                },
                                artworkUri = album?.artworkUri ?: tracks.firstOrNull()?.artworkUri,
                                onBack = onNavigateBack,
                                onPlay = viewModel::playAll,
                                onShuffle = viewModel::shuffleAll,
                                actionsEnabled = tracks.isNotEmpty(),
                                backTag = "album_back_button",
                                playTag = "album_play_button",
                                shuffleTag = "album_shuffle_button",
                                topEndAction = if (tracks.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { selectionMode = true }) {
                                            Icon(Icons.Filled.Checklist, contentDescription = stringResource(R.string.selection_enter))
                                        }
                                    }
                                } else null
                            )
                        }
                    }

                    if (tracks.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                                LibraryEmptyHint(
                                    text = stringResource(R.string.empty_album_tracks),
                                    icon = Icons.Filled.Album,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    } else {
                        items(items = tracks, key = { it.id }) { track ->
                            val isCurrent = currentTrack?.id == track.id
                            TrackListItem(
                                track = track,
                                onClick = { if (selectionMode) toggleSelection(track) else viewModel.playTrack(track) },
                                onLongClick = { if (selectionMode) toggleSelection(track) else { selectionMode = true; selectedTrackIds = setOf(track.id) } },
                                isCurrentTrack = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                selectionMode = selectionMode,
                                isSelected = track.id in selectedTrackIds,
                                onMenuClick = { selectedTrackForMenu = track },
                                onPlayNext = { viewModel.playNext(track) }
                            )
                        }
                    }
                }
            }
            if (selectionMode && selectedTracks.isNotEmpty()) {
                SelectionActionBar(
                    actions = listOf(
                        SelectionAction(Icons.Filled.PlayArrow, stringResource(R.string.selection_play), { viewModel.playTracks(selectedTracks); exitSelection() }),
                        SelectionAction(Icons.AutoMirrored.Filled.QueueMusic, stringResource(R.string.action_play_next), { viewModel.playNext(selectedTracks); exitSelection() }),
                        SelectionAction(Icons.AutoMirrored.Filled.PlaylistAdd, stringResource(R.string.action_add_to_queue), { viewModel.addToQueue(selectedTracks); exitSelection() }),
                        SelectionAction(Icons.Filled.Delete, stringResource(R.string.selection_delete), { showBatchDeleteDialog = true }, iconTint = MaterialTheme.colorScheme.error)
                    ),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPadding + 10.dp)
                )
            }
        }
    }
}
