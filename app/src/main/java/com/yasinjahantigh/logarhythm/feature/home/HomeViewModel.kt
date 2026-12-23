package com.yasinjahantigh.logarhythm.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yasinjahantigh.logarhythm.core.library.LibrarySync
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.datastore.UiVisibilityPreferences
import com.yasinjahantigh.logarhythm.data.datastore.UiVisibilityToggle
import com.yasinjahantigh.logarhythm.data.radar.ArtistFollowRepository
import com.yasinjahantigh.logarhythm.data.radar.RadarRefreshSummary
import com.yasinjahantigh.logarhythm.data.radar.ReleaseRadarNotifications
import com.yasinjahantigh.logarhythm.data.radar.ReleaseRadarService
import com.yasinjahantigh.logarhythm.data.repository.ArtistPhotoRepository
import com.yasinjahantigh.logarhythm.data.room.ArtistReleaseEntity
import com.yasinjahantigh.logarhythm.data.room.FollowedArtistEntity
import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitter
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.curation.TrackCuration
import com.yasinjahantigh.logarhythm.domain.discovery.Discovery
import com.yasinjahantigh.logarhythm.domain.mix.ArtistMix
import com.yasinjahantigh.logarhythm.domain.mix.ArtistMixGenerator
import com.yasinjahantigh.logarhythm.domain.mix.DailyMixGenerator
import com.yasinjahantigh.logarhythm.domain.model.DailyMix
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.PlaylistRepository
import com.yasinjahantigh.logarhythm.domain.repository.StatsRepository
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import com.yasinjahantigh.logarhythm.domain.session.ListeningSessionPlanner
import com.yasinjahantigh.logarhythm.data.sync.SyncManager
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.taste.TasteProfile
import com.yasinjahantigh.logarhythm.feature.sync.PeerListeningItem
import com.yasinjahantigh.logarhythm.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import java.util.Calendar
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    statsRepository: StatsRepository,
    private val trackRepository: TrackRepository,
    private val playlistRepository: PlaylistRepository,
    private val playerController: PlayerController,
    private val librarySync: LibrarySync,
    private val preferencesManager: PreferencesManager,
    private val artistFollowRepository: ArtistFollowRepository,
    private val releaseRadarNotifications: ReleaseRadarNotifications,
    private val artistPhotoRepository: ArtistPhotoRepository,
    private val syncManager: SyncManager
) : ViewModel() {

    @Volatile
    private var cachedPeerMatcherKey: Pair<List<Track>, List<SyncTrackMatcher.FolderFileEntry>>? = null
    @Volatile
    private var cachedPeerMatcher: SyncTrackMatcher.Index? = null

    val activePeerListening: StateFlow<PeerListeningItem?> = combine(
        syncManager.state,
        preferencesManager.syncPreferences,
        trackRepository.getAllTracks()
    ) { runtime, prefs, localTracks ->
        if (!prefs.isPaired) return@combine null
        val selfId = syncManager.deviceId
        val peers = runtime.room?.devices?.filter { it.deviceId != selfId }.orEmpty()
        val bestPeer = peers.firstOrNull { peer -> peer.listeningState?.let { it.isRecent() && it.isPlaying } == true }
            ?: peers.firstOrNull { it.listeningState?.isRecent() == true }
            ?: return@combine null
        val ls = bestPeer.listeningState ?: return@combine null
        val matcherKey = localTracks to runtime.scannedFolderFiles
        val matcher = cachedPeerMatcher?.takeIf { cachedPeerMatcherKey == matcherKey }
            ?: SyncTrackMatcher.buildIndex(localTracks, runtime.scannedFolderFiles).also {
                cachedPeerMatcherKey = matcherKey
                cachedPeerMatcher = it
            }
        val match = matcher.match(ls.artist, ls.title)
        PeerListeningItem(
            deviceId = bestPeer.deviceId,
            deviceName = bestPeer.deviceName,
            platform = bestPeer.platform,
            listening = ls,
            matchedLocalTrackId = match.localTrackId,
            matchedFolderName = match.folderName
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeLiveJam: StateFlow<SyncJamSession?> = syncManager.state
        .map { it.activeJam }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val liveJamRole: StateFlow<SyncJamRole> = syncManager.state
        .map { it.jamRole }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SyncJamRole.NONE)

    fun listenAlongToPeer(peer: PeerListeningItem) {
        viewModelScope.launch {
            syncManager.listenAlong(peer.listening, peer.matchedLocalTrackId)
        }
    }

    fun handoffFromPeer(peer: PeerListeningItem) {
        viewModelScope.launch {
            syncManager.handoffFromPeer(peer.deviceId, peer.listening, peer.matchedLocalTrackId)
        }
    }

    fun sendPeerCommand(peer: PeerListeningItem, command: String) {
        viewModelScope.launch {
            syncManager.sendDeviceCommand(peer.deviceId, command)
        }
    }

    fun openRemotePlayer(peer: PeerListeningItem) {
        syncManager.selectRemoteDevice(peer.deviceId)
    }

    fun joinLiveJam() {
        viewModelScope.launch {
            syncManager.joinLiveJam()
        }
    }

    val followedArtists: StateFlow<List<FollowedArtistEntity>> = artistFollowRepository.observeFollowed()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val radarReleases: StateFlow<List<ArtistReleaseEntity>> = artistFollowRepository.observeReleases()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val radarUnseenCount: StateFlow<Int> = artistFollowRepository.observeUnseenCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val releaseRadarEnabled: StateFlow<Boolean> = preferencesManager.releaseRadarEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val quickPicksMinimized: StateFlow<Boolean> = preferencesManager.quickPicksMinimized
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val homePlaylistsMinimized: StateFlow<Boolean> = preferencesManager.homePlaylistsMinimized
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val homeFavoritesMinimized: StateFlow<Boolean> = preferencesManager.homeFavoritesMinimized
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val uiVisibility: StateFlow<UiVisibilityPreferences> = preferencesManager.uiVisibility
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiVisibilityPreferences())

    fun toggleQuickPicksMinimized() {
        viewModelScope.launch {
            preferencesManager.setQuickPicksMinimized(!quickPicksMinimized.value)
        }
    }

    fun toggleHomePlaylistsMinimized() {
        viewModelScope.launch {
            preferencesManager.setHomePlaylistsMinimized(!homePlaylistsMinimized.value)
        }
    }

    fun toggleHomeFavoritesMinimized() {
        viewModelScope.launch {
            preferencesManager.setHomeFavoritesMinimized(!homeFavoritesMinimized.value)
        }
    }

    fun setHomeSectionVisible(toggle: UiVisibilityToggle, visible: Boolean) {
        viewModelScope.launch {
            preferencesManager.setUiVisibility(toggle, visible)
        }
    }

    private val _radarRefreshing = MutableStateFlow(false)
    val radarRefreshing: StateFlow<Boolean> = _radarRefreshing.asStateFlow()

    fun refreshReleaseRadar(onResult: (RadarRefreshSummary) -> Unit) {
        if (_radarRefreshing.value) return
        viewModelScope.launch {
            _radarRefreshing.value = true
            try {
                val summary = artistFollowRepository.refreshAll()
                if (summary.newReleases.isNotEmpty()) {
                    releaseRadarNotifications.notifyReleases(summary.newReleases)
                }
                onResult(summary)
            } finally {
                _radarRefreshing.value = false
            }
        }
    }

    fun markRadarSeen() {
        viewModelScope.launch { artistFollowRepository.markAllSeen() }
    }

    fun unfollowArtist(artistKey: String) {
        viewModelScope.launch { artistFollowRepository.unfollow(artistKey) }
    }

    fun toggleFollowArtist(displayName: String, artworkUrl: String? = null) {
        viewModelScope.launch { artistFollowRepository.toggleFollow(displayName, artworkUrl) }
    }

    fun setReleaseRadarEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setReleaseRadarEnabled(enabled) }
    }

    fun downloadRadarRelease(release: ArtistReleaseEntity, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val queued = runCatching { artistFollowRepository.downloadRelease(release) }.getOrDefault(false)
            onResult(queued)
        }
    }

    fun dismissRadarRelease(release: ArtistReleaseEntity) {
        viewModelScope.launch {
            artistFollowRepository.dismissRelease(release)
        }
    }

    fun releaseToSearchResult(release: ArtistReleaseEntity): DownloadSearchResult =
        artistFollowRepository.releaseToSearchResult(release)

    fun findLocalTrack(artistName: String, title: String): Track? {
        val tracks = allTracks.value
        if (tracks.isEmpty() || title.isBlank()) return null
        val targetKey = ReleaseRadarService.titleKey(artistName, title)
        tracks.firstOrNull { ReleaseRadarService.titleKey(it.artist, it.title) == targetKey }?.let { return it }
        val normTitle = ReleaseRadarService.normalizeTrackTitle(title)
        return tracks.firstOrNull {
            ReleaseRadarService.normalizeTrackTitle(it.title) == normTitle &&
                ReleaseRadarService.isArtistMatch(it.artist, artistName)
        }
    }

    /** Index the device's music now (after permission is granted or on a manual rescan). */
    fun rescanLibrary() = librarySync.requestRefresh(force = true)


    private val dailyMixGenerator = DailyMixGenerator()

    /** One shared library snapshot for Home discovery and smart-mix actions. */
    val allTracks: StateFlow<List<Track>> = trackRepository.getAllTracks()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** True once Room has emitted the initial library list, preventing cold-start empty flashes. */
    val isLibraryLoaded: StateFlow<Boolean> = trackRepository.getAllTracks()
        .map { true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val recentlyAdded: StateFlow<List<Track>> = allTracks
        .map { tracks -> HomeTrackCollections.recentlyAdded(tracks) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val playlists: StateFlow<List<Playlist>> = playlistRepository.getAllPlaylists()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val recentlyPlayed: StateFlow<List<Track>> = statsRepository.getRecentlyPlayedTracks(limit = 20)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val mostPlayed: StateFlow<List<Track>> = statsRepository.getMostPlayedTracks(limit = 20)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val totalListenTimeMs: StateFlow<Long> = statsRepository.getTotalListenTimeMs()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0L
        )

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private val allPlayEvents = statsRepository.getAllPlayEvents()
        .debounce(400L)
        .map { events -> if (events.size > 3_000) events.take(3_000) else events }
        .distinctUntilChanged()

    private val favoritesTrackIds = trackRepository.getFavoriteTrackIds()

    val favoriteTracks: StateFlow<List<Track>> = combine(
        allTracks,
        favoritesTrackIds
    ) { tracks, favIds ->
        if (favIds.isEmpty()) emptyList()
        else tracks.filter { it.id in favIds }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** What the listener's own history says about their taste; empty until there is history. */
    private val tasteProfile: StateFlow<TasteProfile> = combine(
        allTracks,
        allPlayEvents,
        favoritesTrackIds
    ) { tracks, events, favIds ->
        TasteProfile.build(events, favIds, library = tracks)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = TasteProfile.EMPTY
        )

    private val currentDay = flow {
        while (true) {
            emit(System.currentTimeMillis() / TasteProfile.DAY_MS)
            delay(60_000L)
        }
    }.distinctUntilChanged()

    val dailyMixes: StateFlow<List<DailyMix>> = combine(
        allTracks,
        allPlayEvents,
        favoritesTrackIds,
        tasteProfile,
        currentDay
    ) { tracks, events, favIds, profile, seedDate ->
        if (tracks.isEmpty()) return@combine emptyList()
        val exposure = preferencesManager.mixExposureHistory.first()
        val mixes = dailyMixGenerator.generateMixes(
            allTracks = tracks,
            playEvents = events,
            favoriteTrackIds = favIds,
            seedDate = seedDate,
            tasteProfile = profile,
            recentExposureDays = exposure
        )
        if (mixes.isNotEmpty()) {
            val allIds = mixes.flatMap { mix -> mix.tracks.map { it.id } }
            if (allIds.any { exposure[it] != seedDate }) {
                viewModelScope.launch {
                    preferencesManager.recordMixExposure(allIds, seedDate)
                }
            }
        }
        mixes
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    /** Local hour of day, refreshed so Home's daypart follows the clock while the app stays open. */
    private val currentHour = flow {
        while (true) {
            emit(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
            delay(60_000L)
        }
    }.distinctUntilChanged()

    val artistPhotos: StateFlow<Map<String, String>> = artistPhotoRepository.photos

    val artistMixes: StateFlow<List<ArtistMix>> = combine(
        allTracks,
        allPlayEvents,
        favoritesTrackIds
    ) { tracks, events, favIds ->
        ArtistMixGenerator.generateHomeArtistMixes(tracks, events, favIds)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val rightNow: StateFlow<Discovery.RightNow?> = combine(allTracks, tasteProfile, currentHour) { tracks, profile, hour ->
        if (tracks.isEmpty()) null else Discovery.rightNow(tracks, profile, hour)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val onRepeat: StateFlow<List<Track>> = combine(allTracks, allPlayEvents) { tracks, events ->
        Discovery.onRepeat(tracks, events)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val becauseYouPlayed: StateFlow<Discovery.BecauseYouPlayed?> = combine(allTracks, allPlayEvents, tasteProfile) { tracks, events, profile ->
        Discovery.becauseYouPlayed(tracks, events, profile)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val libraryArtists: StateFlow<List<LibraryArtistPick>> = combine(
        allTracks,
        artistPhotoRepository.photos
    ) { tracks, photos ->
        if (tracks.isEmpty()) return@combine emptyList()
        val counts = LinkedHashMap<String, Int>()
        val displayNames = HashMap<String, String>()
        val fallbackArt = HashMap<String, String>()
        tracks.forEach { track ->
            val names = ArtistSplitter.split(track.artist).ifEmpty { listOf(track.artist) }
            names.forEach { rawName ->
                val clean = rawName.trim()
                if (clean.isBlank() ||
                    clean.equals("<unknown>", ignoreCase = true) ||
                    clean.equals("unknown", ignoreCase = true) ||
                    clean.equals("unknown artist", ignoreCase = true)
                ) return@forEach
                val key = ReleaseRadarService.normalizeArtistKey(clean)
                if (key.isBlank()) return@forEach
                counts[key] = (counts[key] ?: 0) + 1
                displayNames.putIfAbsent(key, clean)
                if (!fallbackArt.containsKey(key) && !track.artworkUri.isNullOrBlank()) {
                    fallbackArt[key] = track.artworkUri!!
                }
            }
        }
        counts.entries
            .sortedByDescending { it.value }
            .map { (key, count) ->
                val name = displayNames.getValue(key)
                val photoKey = artistPhotoRepository.normalizeKey(name)
                LibraryArtistPick(
                    artistKey = key,
                    displayName = name,
                    artworkUrl = photos[photoKey] ?: fallbackArt[key],
                    trackCount = count
                )
            }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val playlistArtworks: StateFlow<Map<Long, List<String>>> = playlistRepository
        .getAllPlaylistArtworkUris()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    val quickPicks: StateFlow<List<QuickPickItem>> = combine(
        allTracks,
        playlists,
        preferencesManager.favoritePlaylistIds,
        dailyMixes,
        mostPlayed,
        favoritesTrackIds,
        artistPhotoRepository.photos,
        playlistArtworks
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val tracks = values[0] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val allPlaylists = values[1] as List<Playlist>
        @Suppress("UNCHECKED_CAST")
        val favPlaylistIds = values[2] as Set<Long>
        @Suppress("UNCHECKED_CAST")
        val mixes = values[3] as List<DailyMix>
        @Suppress("UNCHECKED_CAST")
        val topPlayed = values[4] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val favIds = values[5] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val photos = values[6] as Map<String, String>
        @Suppress("UNCHECKED_CAST")
        val plArtworks = values[7] as Map<Long, List<String>>

        if (tracks.isEmpty()) return@combine emptyList()

        val items = mutableListOf<QuickPickItem>()
        val usedIds = HashSet<String>()

        // 1. Liked Songs (Favorites)
        val favTracks = tracks.filter { it.id in favIds }
        if (favTracks.isNotEmpty()) {
            val favArt = favTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
            items += QuickPickItem(
                id = "favorites",
                kind = QuickPickKind.FAVORITES,
                title = "",
                artworkUri = favArt,
                trackCount = favTracks.size,
                playlistId = Playlist.FAVORITES_ID,
                tracks = favTracks
            )
            usedIds.add("favorites")
        }

        // 2. Pinned favorite playlists
        allPlaylists
            .filter { it.id != Playlist.FAVORITES_ID && it.id in favPlaylistIds && it.trackCount > 0 }
            .take(3)
            .forEach { pl ->
                val id = "pl_${pl.id}"
                if (usedIds.add(id)) {
                    items += QuickPickItem(
                        id = id,
                        kind = QuickPickKind.PLAYLIST,
                        title = pl.name,
                        artworkUri = plArtworks[pl.id]?.firstOrNull(),
                        artworkUris = plArtworks[pl.id].orEmpty(),
                        trackCount = pl.trackCount,
                        playlistId = pl.id
                    )
                }
            }

        // 3. Top Daily Mix
        mixes.firstOrNull()?.takeIf { it.tracks.isNotEmpty() }?.let { mix ->
            if (usedIds.add(mix.id)) {
                items += QuickPickItem(
                    id = mix.id,
                    kind = QuickPickKind.DAILY_MIX,
                    title = mix.id,
                    artworkUri = mix.tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                    artworkUris = mix.tracks.mapNotNull { it.artworkUri?.takeIf(String::isNotBlank) }.distinct().take(4),
                    trackCount = mix.tracks.size,
                    tracks = mix.tracks
                )
            }
        }

        // 4. Top Artist
        val candidateSource = topPlayed.ifEmpty { tracks }
        val topArtistName = candidateSource
            .asSequence()
            .mapNotNull { t -> ArtistSplitter.split(t.artist).firstOrNull()?.trim() }
            .firstOrNull { name ->
                name.isNotBlank() &&
                    !name.equals("<unknown>", ignoreCase = true) &&
                    !name.equals("unknown", ignoreCase = true) &&
                    !name.equals("unknown artist", ignoreCase = true)
            }
        if (!topArtistName.isNullOrBlank()) {
            val artistKey = artistPhotoRepository.normalizeKey(topArtistName)
            val artistTracks = tracks.filter { candidate ->
                ArtistSplitter.split(candidate.artist).any {
                    artistPhotoRepository.normalizeKey(it) == artistKey
                } || artistPhotoRepository.normalizeKey(candidate.artist) == artistKey
            }
            if (artistTracks.isNotEmpty()) {
                val id = "artist_$artistKey"
                if (usedIds.add(id)) {
                    val photoUri = photos[artistKey]
                        ?: artistTracks.firstNotNullOfOrNull { it.artworkUri?.takeIf(String::isNotBlank) }
                    items += QuickPickItem(
                        id = id,
                        kind = QuickPickKind.ARTIST,
                        title = topArtistName,
                        artworkUri = photoUri,
                        artworkUris = listOfNotNull(photoUri) + artistTracks.mapNotNull { it.artworkUri?.takeIf(String::isNotBlank) }.distinct().take(4),
                        trackCount = artistTracks.size,
                        tracks = artistTracks
                    )
                }
            }
        }

        // 5. Fill remaining slots up to 6 with other playlists and Daily Mixes
        if (items.size < 6) {
            for (pl in allPlaylists) {
                if (items.size >= 6) break
                if (pl.id == Playlist.FAVORITES_ID || pl.trackCount <= 0) continue
                val id = "pl_${pl.id}"
                if (usedIds.add(id)) {
                    items += QuickPickItem(
                        id = id,
                        kind = QuickPickKind.PLAYLIST,
                        title = pl.name,
                        artworkUri = plArtworks[pl.id]?.firstOrNull(),
                        artworkUris = plArtworks[pl.id].orEmpty(),
                        trackCount = pl.trackCount,
                        playlistId = pl.id
                    )
                }
            }
        }
        if (items.size < 6) {
            for (mix in mixes.drop(1)) {
                if (items.size >= 6) break
                if (mix.tracks.isEmpty()) continue
                if (usedIds.add(mix.id)) {
                    items += QuickPickItem(
                        id = mix.id,
                        kind = QuickPickKind.DAILY_MIX,
                        title = mix.id,
                        artworkUri = mix.tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                        trackCount = mix.tracks.size,
                        tracks = mix.tracks
                    )
                }
            }
        }

        items.take(6)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun playQuickPick(item: QuickPickItem) {
        if (item.tracks.isNotEmpty()) {
            playerController.play(item.tracks, 0)
            return
        }
        val playlistId = item.playlistId ?: return
        viewModelScope.launch {
            val tracks = playlistRepository.getPlaylistTracks(playlistId).first()
            if (tracks.isNotEmpty()) {
                playerController.play(tracks, 0)
            }
        }
    }

    /** Plays the current "right now" queue exactly as the card shows it. */
    fun playRightNow() {
        val queue = rightNow.value?.tracks.orEmpty()
        if (queue.isNotEmpty()) playerController.play(queue, 0)
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        playerController.play(tracks, startIndex)
    }

    fun shuffleAllTracks() {
        val tracks = allTracks.value
        if (tracks.isEmpty()) return
        playerController.setShuffleEnabled(true)
        playerController.play(tracks, tracks.indices.random())
    }

    fun playPlaylist(playlistId: Long) {
        viewModelScope.launch {
            val tracks = playlistRepository.getPlaylistTracks(playlistId).first()
            if (tracks.isNotEmpty()) {
                playerController.play(tracks, 0)
            }
        }
    }

    fun playFavorites(shuffle: Boolean = false) {
        val tracks = favoriteTracks.value
        if (tracks.isEmpty()) return
        if (shuffle) {
            playerController.setShuffleEnabled(true)
            playerController.play(tracks, tracks.indices.random())
        } else {
            playerController.play(tracks, 0)
        }
    }

    /** Starts a varied queue that fits the listener's available time. */
    fun playListeningSession(minutes: Int, onEmpty: () -> Unit = {}) {
        if (minutes !in setOf(15, 30, 60)) return
        val tracks = allTracks.value
        val preferredIds = dailyMixes.value.firstOrNull()?.tracks?.map { it.id }?.toSet().orEmpty()
        val session = ListeningSessionPlanner.buildSession(
            tracks = tracks,
            targetDurationMs = minutes * 60_000L,
            preferredTrackIds = preferredIds,
            seed = System.currentTimeMillis()
        )
        if (session.isEmpty()) {
            onEmpty()
        } else {
            // A timed session should behave like a finite listening window, not loop forever.
            playerController.setShuffleEnabled(false)
            playerController.setRepeatMode(androidx.media3.common.Player.REPEAT_MODE_OFF)
            playerController.play(session, 0)
        }
    }

    fun playNext(track: Track) {
        playerController.playNext(track)
    }

    fun addToQueue(track: Track) {
        playerController.addToQueue(track)
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch {
            playlistRepository.addTrackToPlaylist(playlistId, trackId)
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            playlistRepository.createPlaylist(name)
        }
    }

    fun updateTrackMetadata(
        id: String,
        title: String,
        artist: String,
        album: String,
        genre: String,
        onDone: (Track?) -> Unit = {}
    ) {
        viewModelScope.launch {
            val updated = try {
                trackRepository.updateTrackMetadata(id, title, artist, album, genre)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (updated != null) playerController.updateTrackInPlayback(updated)
            onDone(updated)
        }
    }

    fun deleteTrack(track: Track, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            if (playerController.currentTrack.value?.id == track.id) {
                playerController.next()
            }
            val deleted = try {
                trackRepository.deleteTrack(track)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            onDone(deleted)
        }
    }

    fun loadMoodMix(
        mood: TrackCuration.Mood,
        onResult: (List<Track>) -> Unit,
        onEmpty: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val tracks = allTracks.value.ifEmpty { trackRepository.getAllTracks().first() }
            val profile = tasteProfile.value
            val moodTracks = withContext(Dispatchers.Default) {
                TrackCuration.generateMoodPlaylist(mood, tracks, profile = profile)
            }
            if (moodTracks.isNotEmpty()) {
                onResult(moodTracks)
            } else {
                onEmpty()
            }
        }
    }

    fun playMoodPlaylist(mood: TrackCuration.Mood, onEmpty: () -> Unit = {}) {
        viewModelScope.launch {
            // A tap should create one playlist from the current library snapshot. Keeping a
            // collect alive here can unexpectedly restart playback after every library update.
            val tracks = allTracks.value.ifEmpty { trackRepository.getAllTracks().first() }
            val profile = tasteProfile.value
            val moodTracks = withContext(Dispatchers.Default) {
                TrackCuration.generateMoodPlaylist(mood, tracks, profile = profile)
            }
            if (moodTracks.isNotEmpty()) {
                playerController.play(moodTracks, 0)
            } else {
                onEmpty()
            }
        }
    }

    fun hideTrack(track: Track) {
        viewModelScope.launch {
            if (playerController.currentTrack.value?.id == track.id) {
                playerController.next()
            }
            trackRepository.hideTrack(track.id)
        }
    }

    fun unhideTrack(trackId: String) {
        viewModelScope.launch {
            trackRepository.unhideTrack(trackId)
        }
    }

    val wrappedCalendar: StateFlow<String> = preferencesManager.wrappedCalendar
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "jalali")

    val wrappedBannerDismissedYear: StateFlow<Int> = preferencesManager.wrappedBannerDismissedYear
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun dismissWrappedBanner(year: Int) {
        viewModelScope.launch {
            preferencesManager.dismissWrappedBannerForYear(year)
        }
    }
}

data class LibraryArtistPick(
    val artistKey: String,
    val displayName: String,
    val artworkUrl: String?,
    val trackCount: Int
)

enum class QuickPickKind { FAVORITES, PLAYLIST, DAILY_MIX, ARTIST }

data class QuickPickItem(
    val id: String,
    val kind: QuickPickKind,
    val title: String,
    val artworkUri: String?,
    val trackCount: Int,
    val playlistId: Long? = null,
    val tracks: List<Track> = emptyList(),
    val artworkUris: List<String> = emptyList()
)
