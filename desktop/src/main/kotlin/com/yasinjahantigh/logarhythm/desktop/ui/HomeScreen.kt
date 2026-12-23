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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.DesktopNavDestination
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.domain.mix.ArtistMixGenerator
import com.yasinjahantigh.logarhythm.domain.mix.ArtistMixKind
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import kotlinx.coroutines.launch
import java.time.LocalTime

private enum class HomeShelfTab { RECENT, NEW, REPEAT }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    container: DesktopAppContainer,
    onNavigate: (DesktopNavDestination) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenSmartMixes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()

    val tracks by container.visibleTracks.collectAsState()
    val favoriteIds by container.database.favoriteIds.collectAsState()
    val playlists by container.database.playlists.collectAsState()
    val playlistTracks by container.database.playlistTracks.collectAsState()
    val playEvents by container.database.playEvents.collectAsState()
    val playStats by container.database.playStats.collectAsState()
    val dailyMixes by container.dailyMixes.collectAsState()
    val smartMixes by container.smartMixEntries.collectAsState()
    val currentTrack by container.playbackController.currentTrack.collectAsState()
    val isPlaying by container.playbackController.isPlaying.collectAsState()
    val isScanning by container.isScanning.collectAsState()
    val syncState by container.syncManager.state.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()

    var playlistTargetTrack by remember { mutableStateOf<Track?>(null) }
    var shelfTab by remember { mutableStateOf(HomeShelfTab.RECENT) }

    val greeting = remember(strings) {
        val hour = LocalTime.now().hour
        when {
            hour in 5..11 -> strings.greetingMorning
            hour in 12..16 -> strings.greetingAfternoon
            hour in 17..21 -> strings.greetingEvening
            else -> strings.greetingNight
        }
    }

    val quickPicks = remember(tracks, playStats, favoriteIds) {
        if (tracks.isEmpty()) emptyList()
        else {
            val top = tracks.sortedByDescending {
                (playStats[it.id]?.playCount ?: 0) * 3 + (if (it.id in favoriteIds) 4 else 0)
            }.take(9)
            top
        }
    }

    val favoriteTracks = remember(tracks, favoriteIds) {
        tracks.filter { it.id in favoriteIds }
    }

    val artistMixes = remember(tracks, playEvents, favoriteIds) {
        ArtistMixGenerator.generateHomeArtistMixes(
            tracks = tracks,
            playEvents = playEvents,
            favoriteIds = favoriteIds
        )
    }

    val recentlyPlayed = remember(tracks, playEvents) {
        val byId = tracks.associateBy { it.id }
        playEvents.asSequence()
            .map { it.trackId }
            .distinct()
            .mapNotNull { byId[it] }
            .take(16)
            .toList()
    }

    val recentlyAdded = remember(tracks) {
        tracks.sortedByDescending { it.dateAdded }.take(16)
    }

    val mostPlayed = remember(tracks, playStats) {
        tracks.filter { (playStats[it.id]?.playCount ?: 0) > 0 }
            .sortedByDescending { playStats[it.id]?.playCount ?: 0 }
            .take(16)
    }

    val shelfTracks = remember(shelfTab, recentlyPlayed, recentlyAdded, mostPlayed) {
        when (shelfTab) {
            HomeShelfTab.RECENT -> recentlyPlayed.ifEmpty { recentlyAdded }
            HomeShelfTab.NEW -> recentlyAdded
            HomeShelfTab.REPEAT -> mostPlayed.ifEmpty { recentlyAdded }
        }
    }

    val activeJam = syncState.activeJam
    val activePeerListening = remember(syncState.room, settings.syncDeviceId) {
        syncState.room?.devices
            ?.firstOrNull { it.deviceId != settings.syncDeviceId && it.listeningState?.isRecent() == true }
    }

    if (tracks.isEmpty()) {
        DesktopEmptyStateCard(
            icon = Icons.Filled.LibraryMusic,
            title = if (isScanning) strings.scanningFolders else greeting,
            body = strings.emptyLibraryBody,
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
            },
            secondaryActionLabel = if (isScanning) null else strings.navDownloads,
            secondaryActionIcon = Icons.Filled.CloudDownload,
            onSecondaryAction = { onNavigate(DesktopNavDestination.DOWNLOADS) },
            modifier = modifier.testTag("home_screen")
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
        modifier = modifier.fillMaxSize().testTag("home_screen")
    ) {
        // Hero Greeting Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 24.dp, vertical = 22.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${strings.tracksCount(tracks.size)} • ${strings.tabPlaylists}: ${playlists.size} • ${strings.tabFavorites}: ${favoriteTracks.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(onClick = { container.playbackController.play(tracks.shuffled(), 0) }) {
                                Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.shufflePlay)
                            }
                            FilledTonalButton(onClick = { onNavigate(DesktopNavDestination.SYNC) }) {
                                Icon(Icons.Filled.Radio, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.navSync)
                            }
                            FilledTonalButton(onClick = { onNavigate(DesktopNavDestination.STATS) }) {
                                Icon(Icons.Filled.BarChart, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.navStats)
                            }
                            FilledTonalButton(onClick = { onNavigate(DesktopNavDestination.DOWNLOADS) }) {
                                Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.navDownloads)
                            }
                            OutlinedButton(
                                onClick = {
                                    container.rescanMusicFolders { count -> strings.scanCompleteMessage(count) }
                                },
                                enabled = !isScanning
                            ) {
                                Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isScanning) strings.scanningFolders else strings.rescanFolders)
                            }
                        }
                    }
                }
            }
        }

        // Live Jam / Peer Listening Banner OR Cross-Device Resume Prompt
        val latestPeerResume = syncState.peerHistory.firstOrNull { it.matchedLocalTrackId != null }
        if (activeJam != null || activePeerListening != null) {
            item {
                val matcher = remember(tracks) { SyncTrackMatcher.buildIndex(tracks) }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (activeJam != null) Icons.Filled.Radio else Icons.Filled.Headphones,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                if (activeJam != null) {
                                    Text(
                                        text = "${strings.liveJamTitle} • ${activeJam.hostDeviceName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${activeJam.track.title} — ${activeJam.track.artist}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else if (activePeerListening?.listeningState != null) {
                                    val ls = activePeerListening.listeningState!!
                                    Text(
                                        text = "${activePeerListening.deviceName} • ${strings.peerListeningNow}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${ls.title} — ${ls.artist}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (activeJam != null && syncState.jamRole == SyncJamRole.NONE) {
                                Button(onClick = { scope.launch { container.syncManager.joinLiveJam() } }) {
                                    Text(strings.joinLiveJam)
                                }
                            } else if (activePeerListening?.listeningState != null) {
                                val ls = activePeerListening.listeningState!!
                                val m = matcher.match(ls.artist, ls.title)
                                if (m.localTrackId != null) {
                                    FilledTonalButton(onClick = { scope.launch { container.syncManager.listenAlong(ls, m.localTrackId) } }) {
                                        Text(strings.listenAlong)
                                    }
                                }
                            }
                            OutlinedButton(onClick = { onNavigate(DesktopNavDestination.SYNC) }) {
                                Text(strings.navSync)
                            }
                        }
                    }
                }
            }
        }

        if (activeJam == null && activePeerListening == null && currentTrack == null && latestPeerResume != null) {
            item {
                val resumeTrack = remember(latestPeerResume.matchedLocalTrackId, tracks) {
                    tracks.firstOrNull { it.id == latestPeerResume.matchedLocalTrackId }
                }
                if (resumeTrack != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    strings.resumeFromPeerTitle(latestPeerResume.fromDeviceName),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${latestPeerResume.entry.title} — ${latestPeerResume.entry.artist}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(onClick = {
                                container.playbackController.play(listOf(resumeTrack), 0)
                                val pos = latestPeerResume.entry.positionMs
                                if (pos > 2_000L && (resumeTrack.durationMs <= 0L || pos < resumeTrack.durationMs - 2_000L)) {
                                    container.playbackController.seekTo(pos)
                                }
                            }) {
                                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.continueHere)
                            }
                        }
                    }
                }
            }
        }

        // Quick Picks 3-column grid
        if (quickPicks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.quickPicksTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { onNavigate(DesktopNavDestination.LIBRARY) }) {
                            Text(strings.seeAll)
                        }
                    }
                    val rows = quickPicks.chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowItems.forEach { track ->
                                    val idx = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    val isCurrentPick = currentTrack?.id == track.id
                                    QuickPickTile(
                                        container = container,
                                        track = track,
                                        isCurrent = isCurrentPick,
                                        isPlaying = isPlaying,
                                        isFavorite = track.id in favoriteIds,
                                        onClick = {
                                            if (isCurrentPick) container.playbackController.togglePlayPause()
                                            else container.playbackController.play(tracks, idx)
                                        },
                                        onAddToPlaylist = { playlistTargetTrack = track },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Daily Mixes & Smart Mixes Carousel
        if (dailyMixes.isNotEmpty() || smartMixes.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.dailyMixesTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        TextButton(onClick = onOpenSmartMixes) {
                            Text(strings.seeAll)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        itemsIndexed(dailyMixes) { idx, mix ->
                            val title = strings.dailyMixTitles.getOrElse(idx) { "Daily Mix ${idx + 1}" }
                            val arts = mix.tracks.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                            HomeCoverCard(
                                container = container,
                                artworkUris = arts,
                                title = title,
                                subtitle = strings.mixTrackCount(mix.tracks.size),
                                onClick = { container.playbackController.play(mix.tracks, 0) },
                                onPlay = { container.playbackController.play(mix.tracks, 0) }
                            )
                        }
                        items(smartMixes.take(6), key = { it.type.name }) { entry ->
                            HomeCoverCard(
                                container = container,
                                artworkUris = entry.artworkUris,
                                title = smartMixLabel(entry.type, strings),
                                subtitle = strings.mixTrackCount(entry.tracks.size),
                                onClick = { container.playbackController.play(entry.tracks, 0) },
                                onPlay = { container.playbackController.play(entry.tracks, 0) }
                            )
                        }
                    }
                }
            }
        }

        // Spotify-style Artist Mixes ("This Is [Artist]" & "[Artist] Radio")
        if (artistMixes.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        strings.artistMixesTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(artistMixes, key = { it.id }) { mix ->
                            val title = when (mix.kind) {
                                ArtistMixKind.THIS_IS -> strings.thisIsArtist(mix.artistName)
                                ArtistMixKind.RADIO -> strings.artistRadio(mix.artistName)
                            }
                            val subtitle = if (mix.subtitleArtists.isNotEmpty()) {
                                mix.subtitleArtists.take(3).joinToString(" · ")
                            } else {
                                strings.mixTrackCount(mix.tracks.size)
                            }
                            HomeCoverCard(
                                container = container,
                                artworkUris = mix.artworkUris,
                                title = title,
                                subtitle = subtitle,
                                onClick = { container.playbackController.play(mix.tracks, 0) },
                                onPlay = { container.playbackController.play(mix.tracks, 0) }
                            )
                        }
                    }
                }
            }
        }

        // Playlists Shelf
        if (playlists.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.yourPlaylistsTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { onNavigate(DesktopNavDestination.LIBRARY) }) {
                            Text(strings.seeAll)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(playlists, key = { it.id }) { pl ->
                            val plTracks = playlistTracks[pl.id].orEmpty()
                            val arts = plTracks.mapNotNull { it.artworkUri?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
                            HomeCoverCard(
                                container = container,
                                artworkUris = arts,
                                title = pl.name,
                                subtitle = strings.tracksCount(plTracks.size),
                                onClick = { onOpenPlaylist(pl.id) },
                                onPlay = {
                                    if (plTracks.isNotEmpty()) container.playbackController.play(plTracks, 0)
                                    else onOpenPlaylist(pl.id)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Favorite Songs Shelf
        if (favoriteTracks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(strings.favoriteSongsTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        itemsIndexed(favoriteTracks.take(18), key = { _, t -> t.id }) { idx, track ->
                            HomeCoverCard(
                                container = container,
                                artworkUris = listOfNotNull(track.artworkUri),
                                title = track.title,
                                subtitle = track.artist.ifBlank { strings.unknownArtist },
                                onClick = { container.playbackController.play(favoriteTracks, idx) },
                                onPlay = { container.playbackController.play(favoriteTracks, idx) }
                            )
                        }
                    }
                }
            }
        }

        // Jump Back In Shelf
        if (shelfTracks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.jumpBackInTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        DesktopSegmentedTabs(
                            items = listOf(
                                HomeShelfTab.RECENT to strings.recentlyPlayedTab,
                                HomeShelfTab.NEW to strings.recentlyAddedTab,
                                HomeShelfTab.REPEAT to strings.mostPlayedTab
                            ),
                            selected = shelfTab,
                            onSelect = { shelfTab = it }
                        )
                    }
                }
            }
            itemsIndexed(shelfTracks.take(10), key = { _, t -> "shelf_${shelfTab.name}_${t.id}" }) { idx, track ->
                DesktopTrackRow(
                    container = container,
                    track = track,
                    isCurrent = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    isFavorite = track.id in favoriteIds,
                    onPlay = { container.playbackController.play(shelfTracks, idx) },
                    onToggleFavorite = { container.database.toggleFavorite(track.id) },
                    onAddToQueue = { container.playbackController.addToQueue(track) },
                    onAddToPlaylist = { playlistTargetTrack = track },
                    indexLabel = "${idx + 1}"
                )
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
}

@Composable
private fun QuickPickTile(
    container: DesktopAppContainer,
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var menuExpanded by remember { mutableStateOf(false) }
    var menuOffset by remember { mutableStateOf(DpOffset.Zero) }
    var tileSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    Box(modifier = modifier) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = when {
                isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                isHovered -> MaterialTheme.colorScheme.surfaceContainerHigh
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
                1.dp,
                if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .onSizeChanged { tileSize = it }
                .hoverable(interactionSource)
                .pointerHoverIcon(PointerIcon.Hand)
                .pointerInput(track.id) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                val pos = event.changes.firstOrNull()?.position
                                event.changes.forEach { it.consume() }
                                menuOffset = if (pos != null && tileSize.height > 0) {
                                    with(density) {
                                        DpOffset(pos.x.toDp(), (pos.y - tileSize.height).toDp())
                                    }
                                } else DpOffset.Zero
                                menuExpanded = true
                            }
                        }
                    }
                }
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DesktopArtwork(
                    container = container,
                    uriOrPath = track.artworkUri,
                    contentDescription = track.title,
                    modifier = Modifier.size(64.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                    iconSize = 24.dp,
                    borderAlpha = 0f,
                    maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist.ifBlank { strings.unknownArtist },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isHovered || isCurrent) {
                    FilledIconButton(
                        onClick = onClick,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isCurrent && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isCurrent && isPlaying) strings.pause else strings.play,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        if (menuExpanded) {
            DropdownMenu(
                expanded = true,
                offset = menuOffset,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(if (isCurrent && isPlaying) strings.pause else strings.play) },
                    leadingIcon = { Icon(if (isCurrent && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text(strings.playNextInQueue) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null) },
                    onClick = {
                        menuExpanded = false
                        container.playbackController.playNextInQueue(track)
                    }
                )
                DropdownMenuItem(
                    text = { Text(strings.addToQueue) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                    onClick = {
                        menuExpanded = false
                        container.playbackController.addToQueue(track)
                    }
                )
                DropdownMenuItem(
                    text = { Text(strings.addToPlaylist) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    }
                )
                DropdownMenuItem(
                    text = { Text(if (isFavorite) strings.unfavorite else strings.favorite) },
                    leadingIcon = { Icon(if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null) },
                    onClick = {
                        menuExpanded = false
                        container.database.toggleFavorite(track.id)
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeCoverCard(
    container: DesktopAppContainer,
    artworkUris: List<String>,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isHovered) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = Modifier
            .width(172.dp)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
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
                if (isHovered) {
                    FilledIconButton(
                        onClick = onPlay,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(40.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = strings.play)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
