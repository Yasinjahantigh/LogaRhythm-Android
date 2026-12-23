package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VisibilityOff
import java.io.File
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEdit
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsManager
import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitter
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LibraryTab {
    SONGS, ALBUMS, ARTISTS, FOLDERS, PLAYLISTS, FAVORITES
}

enum class LibrarySort {
    TITLE, ARTIST, ALBUM, DURATION, RECENT, MOST_PLAYED
}

private data class LibraryComputedState(
    val filteredTracks: List<Track> = emptyList(),
    val albums: List<Map.Entry<String, List<Track>>> = emptyList(),
    val artists: List<Map.Entry<String, List<Track>>> = emptyList(),
    val favoriteTracks: List<Track> = emptyList(),
    val folders: List<Map.Entry<String, List<Track>>> = emptyList()
)

@Composable
fun LibraryScreen(
    container: DesktopAppContainer,
    requestedPlaylistId: Long? = null,
    onClearRequestedPlaylist: () -> Unit = {},
    searchFocusTick: Int = 0,
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }

    val tracks by container.visibleTracks.collectAsState()
    val favoriteIds by container.database.favoriteIds.collectAsState()
    val playlists by container.database.playlists.collectAsState()
    val playlistTracks by container.database.playlistTracks.collectAsState()
    val playStats by container.database.playStats.collectAsState()
    val currentTrack by container.playbackController.currentTrack.collectAsState()
    val isPlaying by container.playbackController.isPlaying.collectAsState()
    val isScanning by container.isScanning.collectAsState()

    var selectedTab by remember { mutableStateOf(LibraryTab.SONGS) }
    var sortMode by remember { mutableStateOf(LibrarySort.TITLE) }
    var sortAscending by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var playlistTargetTrack by remember { mutableStateOf<Track?>(null) }
    var tagEditorTarget by remember { mutableStateOf<Pair<Track, String>?>(null) }
    var playlistPendingDelete by remember { mutableStateOf<Playlist?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    LaunchedEffect(searchFocusTick) {
        if (searchFocusTick > 0) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(requestedPlaylistId, playlists) {
        if (requestedPlaylistId == -1L) {
            selectedTab = LibraryTab.PLAYLISTS
            selectedPlaylist = null
            showCreatePlaylistDialog = true
            onClearRequestedPlaylist()
        } else if (requestedPlaylistId != null) {
            val found = playlists.firstOrNull { it.id == requestedPlaylistId }
            if (found != null) {
                selectedTab = LibraryTab.PLAYLISTS
                selectedAlbum = null
                selectedArtist = null
                selectedPlaylist = found
                onClearRequestedPlaylist()
            }
        }
    }

    val computed by produceState(
        initialValue = LibraryComputedState(filteredTracks = tracks),
        tracks,
        searchQuery,
        sortMode,
        sortAscending,
        playStats,
        favoriteIds,
        strings.unknownAlbum,
        strings.unknownArtist
    ) {
        value = withContext(Dispatchers.Default) {
            val q = searchQuery.trim()
            val matched = if (q.isBlank()) tracks
            else tracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
            val baseSorted = when (sortMode) {
                LibrarySort.TITLE -> matched.sortedBy { it.title.lowercase() }
                LibrarySort.ARTIST -> matched.sortedBy { it.artist.lowercase() }
                LibrarySort.ALBUM -> matched.sortedBy { it.album.lowercase() }
                LibrarySort.DURATION -> matched.sortedBy { it.durationMs }
                LibrarySort.RECENT -> matched.sortedByDescending { it.dateAdded }
                LibrarySort.MOST_PLAYED -> matched.sortedByDescending { playStats[it.id]?.playCount ?: 0 }
            }
            val sorted = if (sortAscending) baseSorted else baseSorted.reversed()
            val albumList = sorted
                .groupBy { it.album.ifBlank { strings.unknownAlbum } }
                .entries
                .sortedBy { it.key.lowercase() }
            val artistBuckets = LinkedHashMap<String, MutableList<Track>>()
            for (track in sorted) {
                val rawArtist = track.artist.ifBlank { strings.unknownArtist }
                val split = ArtistSplitter.split(rawArtist)
                val names = if (split.isEmpty()) listOf(rawArtist) else split
                for (name in names) {
                    artistBuckets.getOrPut(name) { ArrayList() }.add(track)
                }
            }
            val artistList = artistBuckets.entries
                .sortedBy { it.key.lowercase() }
            val favList = sorted.filter { it.id in favoriteIds }
            val folderList = sorted
                .groupBy { File(it.filePath).parentFile?.absolutePath ?: it.folder }
                .entries
                .sortedBy { File(it.key).name.ifBlank { it.key }.lowercase() }
            LibraryComputedState(
                filteredTracks = sorted,
                albums = albumList,
                artists = artistList,
                favoriteTracks = favList,
                folders = folderList
            )
        }
    }
    val filteredTracks = computed.filteredTracks
    val albums = computed.albums
    val artists = computed.artists
    val favoriteTracks = computed.favoriteTracks
    val folders = computed.folders

    val openTagEditor: (Track) -> Unit = { track ->
        scope.launch {
            val cachedLyr = withContext(Dispatchers.IO) { container.database.getLyrics(track.id) }
            tagEditorTarget = track to DesktopLyricsManager.toEditableText(cachedLyr)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                    when {
                        selectedAlbum != null -> { selectedAlbum = null; true }
                        selectedArtist != null -> { selectedArtist = null; true }
                        selectedFolder != null -> { selectedFolder = null; true }
                        selectedPlaylist != null -> { selectedPlaylist = null; true }
                        searchQuery.isNotEmpty() -> { searchQuery = ""; true }
                        else -> false
                    }
                } else false
            }
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        // Header row: title + search + actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.navLibrary,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${strings.tracksCount(tracks.size)} • ${strings.albumsCount(albums.size)} • ${strings.artistsCount(artists.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, null)
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .width(300.dp)
                    .focusRequester(searchFocusRequester)
                    .testTag("library_search_input")
            )

            FilledTonalButton(
                onClick = {
                    scope.launch {
                        val picked = container.pickDirectoryDialog(strings.addMusicFolder)
                        if (picked != null) {
                            container.addMusicFolder(picked) { count -> strings.scanCompleteMessage(count) }
                        }
                    }
                },
                modifier = Modifier.testTag("library_add_folder_btn")
            ) {
                Icon(Icons.Filled.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.addFolder)
            }

            OutlinedButton(
                onClick = {
                    container.rescanMusicFolders { count -> strings.scanCompleteMessage(count) }
                },
                enabled = !isScanning,
                modifier = Modifier.testTag("library_rescan_btn")
            ) {
                if (isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isScanning) strings.scanningFolders else strings.rescanFolders)
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            DesktopSegmentedTabs(
                items = listOf(
                    LibraryTab.SONGS to "${strings.tabTracks} (${filteredTracks.size})",
                    LibraryTab.ALBUMS to "${strings.tabAlbums} (${albums.size})",
                    LibraryTab.ARTISTS to "${strings.tabArtists} (${artists.size})",
                    LibraryTab.FOLDERS to "${strings.tabFolders} (${folders.size})",
                    LibraryTab.PLAYLISTS to "${strings.tabPlaylists} (${playlists.size})",
                    LibraryTab.FAVORITES to "${strings.tabFavorites} (${favoriteTracks.size})"
                ),
                selected = selectedTab,
                onSelect = {
                    selectedTab = it
                    selectedAlbum = null
                    selectedArtist = null
                    selectedFolder = null
                    selectedPlaylist = null
                }
            )

            if (selectedTab == LibraryTab.SONGS || selectedTab == LibraryTab.FAVORITES) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        LibrarySort.TITLE to strings.sortTitle,
                        LibrarySort.ARTIST to strings.sortArtist,
                        LibrarySort.RECENT to strings.sortRecent,
                        LibrarySort.MOST_PLAYED to strings.sortMostPlayed
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = {
                                if (sortMode == mode) sortAscending = !sortAscending
                                else {
                                    sortMode = mode
                                    sortAscending = true
                                }
                            },
                            label = {
                                Text(
                                    if (sortMode == mode) "$label ${if (sortAscending) "▲" else "▼"}"
                                    else label
                                )
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (tracks.isEmpty() && selectedTab != LibraryTab.PLAYLISTS) {
            DesktopEmptyStateCard(
                icon = Icons.Filled.LibraryMusic,
                title = if (isScanning) strings.scanningFolders else strings.emptyLibraryTitle,
                body = strings.emptyLibraryBody + "\n\n" + strings.supportedFormats,
                isLoading = isScanning,
                primaryActionLabel = if (isScanning) null else strings.addMusicFolder,
                primaryActionIcon = Icons.Filled.FolderOpen,
                onPrimaryAction = {
                    scope.launch {
                        val picked = container.pickDirectoryDialog(strings.addMusicFolder)
                        if (picked != null) {
                            container.addMusicFolder(picked) { count -> strings.scanCompleteMessage(count) }
                        }
                    }
                }
            )
            return@Column
        }

        when (selectedTab) {
            LibraryTab.SONGS -> {
                TrackCollectionList(
                    container = container,
                    tracks = filteredTracks,
                    favoriteIds = favoriteIds,
                    currentTrack = currentTrack,
                    isPlaying = isPlaying,
                    emptyText = strings.noSearchResults,
                    onOpenAddToPlaylist = { playlistTargetTrack = it },
                    onEditTags = openTagEditor,
                    activeSortColumn = sortMode,
                    sortAscending = sortAscending,
                    onSortColumnClick = { col ->
                        if (sortMode == col) sortAscending = !sortAscending
                        else {
                            sortMode = col
                            sortAscending = true
                        }
                    }
                )
            }

            LibraryTab.FAVORITES -> {
                TrackCollectionList(
                    container = container,
                    tracks = favoriteTracks,
                    favoriteIds = favoriteIds,
                    currentTrack = currentTrack,
                    isPlaying = isPlaying,
                    emptyText = strings.noSearchResults,
                    onOpenAddToPlaylist = { playlistTargetTrack = it },
                    onEditTags = openTagEditor,
                    activeSortColumn = sortMode,
                    sortAscending = sortAscending,
                    onSortColumnClick = { col ->
                        if (sortMode == col) sortAscending = !sortAscending
                        else {
                            sortMode = col
                            sortAscending = true
                        }
                    }
                )
            }

            LibraryTab.ALBUMS -> {
                val activeAlbum = selectedAlbum
                if (activeAlbum != null) {
                    val albumTracks = albums.firstOrNull { it.key == activeAlbum }?.value.orEmpty()
                    val heroArt = albumTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                    DrillDownHeroHeader(
                        container = container,
                        artworkUris = listOfNotNull(heroArt),
                        title = activeAlbum,
                        subtitle = "${albumTracks.firstOrNull()?.artist ?: strings.unknownArtist} • ${strings.tracksCount(albumTracks.size)}",
                        onBack = { selectedAlbum = null },
                        onPlayAll = { container.playbackController.play(albumTracks, 0) },
                        onShuffleAll = { container.playbackController.play(albumTracks.shuffled(), 0) }
                    )
                    Spacer(Modifier.height(12.dp))
                    TrackCollectionList(
                        container = container,
                        tracks = albumTracks,
                        favoriteIds = favoriteIds,
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        emptyText = strings.noSearchResults,
                        onOpenAddToPlaylist = { playlistTargetTrack = it },
                        onEditTags = openTagEditor,
                        showActionBar = false
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 186.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(albums, key = { it.key }) { (albumName, albumTracks) ->
                            val art = albumTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                            DesktopGridCoverCard(
                                container = container,
                                artworkUris = listOfNotNull(art),
                                title = albumName,
                                subtitle = "${albumTracks.firstOrNull()?.artist ?: strings.unknownArtist} • ${strings.tracksCount(albumTracks.size)}",
                                onClick = { selectedAlbum = albumName },
                                onPlay = { container.playbackController.play(albumTracks, 0) }
                            )
                        }
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                val activeArtist = selectedArtist
                if (activeArtist != null) {
                    val artistTracks = artists.firstOrNull { it.key == activeArtist }?.value.orEmpty()
                    val arts = artistTracks.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                    DrillDownHeroHeader(
                        container = container,
                        artworkUris = arts,
                        title = activeArtist,
                        subtitle = strings.tracksCount(artistTracks.size),
                        onBack = { selectedArtist = null },
                        onPlayAll = { container.playbackController.play(artistTracks, 0) },
                        onShuffleAll = { container.playbackController.play(artistTracks.shuffled(), 0) }
                    )
                    Spacer(Modifier.height(12.dp))
                    TrackCollectionList(
                        container = container,
                        tracks = artistTracks,
                        favoriteIds = favoriteIds,
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        emptyText = strings.noSearchResults,
                        onOpenAddToPlaylist = { playlistTargetTrack = it },
                        onEditTags = openTagEditor,
                        showActionBar = false
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 186.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(artists, key = { it.key }) { (artistName, artistTracks) ->
                            val arts = artistTracks.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                            DesktopGridCoverCard(
                                container = container,
                                artworkUris = arts,
                                title = artistName,
                                subtitle = strings.tracksCount(artistTracks.size),
                                onClick = { selectedArtist = artistName },
                                onPlay = { container.playbackController.play(artistTracks, 0) }
                            )
                        }
                    }
                }
            }

            LibraryTab.FOLDERS -> {
                val activeFolder = selectedFolder
                if (activeFolder != null) {
                    val folderTracks = folders.firstOrNull { it.key == activeFolder }?.value.orEmpty()
                    val folderTitle = File(activeFolder).name.ifBlank { activeFolder }
                    val arts = folderTracks.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                    DrillDownHeroHeader(
                        container = container,
                        artworkUris = arts,
                        title = folderTitle,
                        subtitle = "$activeFolder • ${strings.tracksCount(folderTracks.size)}",
                        onBack = { selectedFolder = null },
                        onPlayAll = { container.playbackController.play(folderTracks, 0) },
                        onShuffleAll = { container.playbackController.play(folderTracks.shuffled(), 0) }
                    )
                    Spacer(Modifier.height(12.dp))
                    TrackCollectionList(
                        container = container,
                        tracks = folderTracks,
                        favoriteIds = favoriteIds,
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        emptyText = strings.noSearchResults,
                        onOpenAddToPlaylist = { playlistTargetTrack = it },
                        onEditTags = openTagEditor,
                        showActionBar = false
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 200.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folders, key = { it.key }) { (folderPath, folderTracks) ->
                            val folderTitle = File(folderPath).name.ifBlank { folderPath }
                            val arts = folderTracks.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFolder = folderPath }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                                        DesktopMixCollage(
                                            container = container,
                                            artworkUris = arts,
                                            modifier = Modifier.fillMaxSize(),
                                            shape = MaterialTheme.shapes.small
                                        )
                                        FilledIconButton(
                                            onClick = { container.playbackController.play(folderTracks, 0) },
                                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(38.dp)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, null)
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(folderTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                strings.tracksCount(folderTracks.size),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                container.excludeFolder(folderPath)
                                                container.showSnack(
                                                    message = strings.folderHiddenMessage(folderTitle),
                                                    actionLabel = strings.undoAction,
                                                    onAction = { container.unexcludeFolder(folderPath) }
                                                )
                                            }
                                        ) {
                                            Icon(
                                                Icons.Filled.VisibilityOff,
                                                contentDescription = strings.addHiddenFolder,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LibraryTab.PLAYLISTS -> {
                val activePl = selectedPlaylist
                if (activePl != null) {
                    val plTracks = playlistTracks[activePl.id].orEmpty()
                    val arts = plTracks.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                    DrillDownHeroHeader(
                        container = container,
                        artworkUris = arts,
                        title = activePl.name,
                        subtitle = strings.tracksCount(plTracks.size),
                        onBack = { selectedPlaylist = null },
                        onPlayAll = { container.playbackController.play(plTracks, 0) },
                        onShuffleAll = { container.playbackController.play(plTracks.shuffled(), 0) }
                    )
                    Spacer(Modifier.height(12.dp))
                    TrackCollectionList(
                        container = container,
                        tracks = plTracks,
                        favoriteIds = favoriteIds,
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        emptyText = strings.noSearchResults,
                        onOpenAddToPlaylist = { playlistTargetTrack = it },
                        extraActionLabel = strings.delete,
                        onExtraAction = { track ->
                            container.database.removeTrackFromPlaylist(activePl.id, track.id)
                        },
                        onEditTags = openTagEditor,
                        showActionBar = false
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(onClick = { showCreatePlaylistDialog = true }) {
                            Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.newPlaylist)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 196.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            val plTracks = playlistTracks[pl.id].orEmpty()
                            val arts = plTracks.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedPlaylist = pl }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                                        DesktopMixCollage(
                                            container = container,
                                            artworkUris = arts,
                                            modifier = Modifier.fillMaxSize(),
                                            shape = MaterialTheme.shapes.small
                                        )
                                        if (plTracks.isNotEmpty()) {
                                            FilledIconButton(
                                                onClick = { container.playbackController.play(plTracks, 0) },
                                                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(38.dp)
                                            ) {
                                                Icon(Icons.Filled.PlayArrow, null)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pl.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                strings.tracksCount(plTracks.size),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { playlistPendingDelete = pl }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = strings.delete)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    playlistTargetTrack?.let { target ->
        AddToPlaylistDialog(
            playlists = playlists,
            track = target,
            onAddToPlaylist = { pid -> container.database.addTrackToPlaylist(pid, target.id) },
            onCreateAndAdd = { name ->
                val pid = container.database.createPlaylist(name)
                container.database.addTrackToPlaylist(pid, target.id)
            },
            onDismiss = { playlistTargetTrack = null }
        )
    }

    playlistPendingDelete?.let { pl ->
        DesktopConfirmDialog(
            title = strings.confirmDeletePlaylistTitle,
            message = strings.confirmDeletePlaylistBody(pl.name),
            confirmLabel = strings.delete,
            cancelLabel = strings.cancel,
            onConfirm = {
                container.database.deletePlaylist(pl.id)
                if (selectedPlaylist?.id == pl.id) selectedPlaylist = null
            },
            onDismiss = { playlistPendingDelete = null }
        )
    }

    tagEditorTarget?.let { (track, initialLyrics) ->
        TrackTagEditorDialog(
            strings = strings,
            track = track,
            initialLyrics = initialLyrics,
            onSave = { title, artist, album, mood, vibe, lyrText ->
                val ok = container.editTrackTags(
                    track,
                    TagEdit(
                        title = title,
                        artist = artist,
                        album = album,
                        mood = mood,
                        vibe = vibe,
                        lyrics = lyrText
                    )
                )
                container.showSnack(if (ok) strings.tagsSavedMessage else strings.failed)
                if (ok) tagEditorTarget = null
            },
            onDismiss = { tagEditorTarget = null }
        )
    }

    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text(strings.newPlaylist) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.playlistNameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            container.database.createPlaylist(name.trim())
                            showCreatePlaylistDialog = false
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text(strings.create) }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun DesktopGridCoverCard(
    container: DesktopAppContainer,
    artworkUris: List<String>,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interaction)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                DesktopMixCollage(
                    container = container,
                    artworkUris = artworkUris,
                    modifier = Modifier.fillMaxSize(),
                    shape = MaterialTheme.shapes.small
                )
                if (hovered) {
                    FilledIconButton(
                        onClick = onPlay,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(40.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DrillDownHeroHeader(
    container: DesktopAppContainer,
    artworkUris: List<String>,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), Color.Transparent)
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                }
                DesktopMixCollage(
                    container = container,
                    artworkUris = artworkUris,
                    modifier = Modifier.size(84.dp),
                    shape = MaterialTheme.shapes.medium
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = onPlayAll) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.playAll)
                }
                FilledTonalButton(onClick = onShuffleAll) {
                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.shufflePlay)
                }
            }
        }
    }
}

@Composable
fun TrackCollectionList(
    container: DesktopAppContainer,
    tracks: List<Track>,
    favoriteIds: Set<String>,
    currentTrack: Track?,
    isPlaying: Boolean,
    emptyText: String,
    onOpenAddToPlaylist: (Track) -> Unit,
    extraActionLabel: String? = null,
    onExtraAction: ((Track) -> Unit)? = null,
    onEditTags: ((Track) -> Unit)? = null,
    showActionBar: Boolean = true,
    activeSortColumn: LibrarySort? = null,
    sortAscending: Boolean = true,
    onSortColumnClick: ((LibrarySort) -> Unit)? = null
) {
    val strings = LocalDesktopStrings.current
    if (tracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (showActionBar) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = { container.playbackController.play(tracks, 0) }) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.playAll)
                }
                FilledTonalButton(onClick = { container.playbackController.play(tracks.shuffled(), 0) }) {
                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.shufflePlay)
                }
            }
        }

        // Table Header
        val arrow = if (sortAscending) " ▲" else " ▼"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("#", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(28.dp))
            Spacer(Modifier.width(44.dp))
            Text(
                text = strings.sortTitle.uppercase() + if (activeSortColumn == LibrarySort.TITLE) arrow else "",
                style = MaterialTheme.typography.labelSmall,
                color = if (activeSortColumn == LibrarySort.TITLE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1.4f)
                    .then(
                        if (onSortColumnClick != null) Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { onSortColumnClick(LibrarySort.TITLE) }
                        else Modifier
                    )
            )
            Text(
                text = strings.tabAlbums.uppercase() + if (activeSortColumn == LibrarySort.ALBUM) arrow else "",
                style = MaterialTheme.typography.labelSmall,
                color = if (activeSortColumn == LibrarySort.ALBUM) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(0.9f)
                    .then(
                        if (onSortColumnClick != null) Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { onSortColumnClick(LibrarySort.ALBUM) }
                        else Modifier
                    )
            )
            Text(
                text = "⏱" + if (activeSortColumn == LibrarySort.DURATION) arrow else "",
                style = MaterialTheme.typography.labelSmall,
                color = if (activeSortColumn == LibrarySort.DURATION) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .width(52.dp)
                    .then(
                        if (onSortColumnClick != null) Modifier.pointerHoverIcon(PointerIcon.Hand).clickable { onSortColumnClick(LibrarySort.DURATION) }
                        else Modifier
                    )
            )
            Spacer(Modifier.width(36.dp + 36.dp + 24.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        Spacer(Modifier.height(4.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                DesktopTrackRow(
                    container = container,
                    track = track,
                    isCurrent = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    isFavorite = track.id in favoriteIds,
                    onPlay = { container.playbackController.play(tracks, idx) },
                    onToggleFavorite = { container.database.toggleFavorite(track.id) },
                    onAddToQueue = { container.playbackController.addToQueue(track) },
                    onAddToPlaylist = { onOpenAddToPlaylist(track) },
                    indexLabel = "${idx + 1}",
                    extraActionLabel = extraActionLabel,
                    onExtraAction = onExtraAction?.let { fn -> { fn(track) } },
                    onEditTags = onEditTags?.let { fn -> { fn(track) } }
                )
            }
        }
    }
}
