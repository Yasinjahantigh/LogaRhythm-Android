package com.yasinjahantigh.logarhythm.feature.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yasinjahantigh.logarhythm.core.utils.PermissionUtils
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.repository.ArtistPhotoRepository
import com.yasinjahantigh.logarhythm.domain.model.Album
import com.yasinjahantigh.logarhythm.domain.model.Artist
import com.yasinjahantigh.logarhythm.domain.model.Folder
import com.yasinjahantigh.logarhythm.domain.model.Genre
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.model.TrackPlayStat
import com.yasinjahantigh.logarhythm.domain.repository.PlaylistRepository
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import com.yasinjahantigh.logarhythm.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val trackRepository: TrackRepository,
    private val playlistRepository: PlaylistRepository,
    private val playerController: PlayerController,
    private val preferencesManager: PreferencesManager,
    private val artistPhotoRepository: ArtistPhotoRepository,
    private val batchTagFixerManager: com.yasinjahantigh.logarhythm.feature.tools.BatchTagFixerManager,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val initialSort = preferencesManager
        .librarySortOrderCached(LibraryTab.SONGS.name)
        .toSortOption(LibraryTab.SONGS)

    private val _uiState = MutableStateFlow(
        LibraryUiState(
            hasPermission = PermissionUtils.hasAudioPermission(context),
            sortOption = initialSort
        )
    )
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()
    private val scanErrorChannel = Channel<Unit>(Channel.BUFFERED)
    val scanErrors: Flow<Unit> = scanErrorChannel.receiveAsFlow()
    private val scanSuccessChannel = Channel<Int>(Channel.BUFFERED)
    val scanSuccess: Flow<Int> = scanSuccessChannel.receiveAsFlow()

    val currentTrack: StateFlow<Track?> = playerController.currentTrack
    val isPlaying: StateFlow<Boolean> = playerController.isPlaying

    val isTagFixerBusy: StateFlow<Boolean> = combine(
        batchTagFixerManager.findingFixes,
        batchTagFixerManager.applyingProgress
    ) { scanning, applying -> scanning || applying != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val allPlaylists: StateFlow<List<Playlist>> = playlistRepository.getAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artistPhotos: StateFlow<Map<String, String>> = artistPhotoRepository.photos

    fun prefetchArtistPhotos(artists: List<Artist>) {
        if (artists.isNotEmpty()) {
            artistPhotoRepository.prefetchBatch(artists.map { it.name }, limit = 20)
        }
    }

    private val sortOptionFlow = MutableStateFlow(initialSort)
    private val trackFilterFlow = MutableStateFlow(TrackFilter.ALL)
    private val selectedTabFlow = MutableStateFlow(LibraryTab.SONGS)
    private var randomSeed = System.nanoTime()

    init {
        checkPermissionAndLoad()
        observeSortPreference()
        observeLibraryData()
    }

    /** Everything the library screen shows, sorted. */
    private data class SortedLibrary(
        val tracks: List<Track>,
        val albums: List<Album>,
        val artists: List<Artist>,
        val genres: List<Genre>,
        val folders: List<Folder>,
        val visibleTracks: List<Track> = emptyList(),
        val playStats: Map<String, TrackPlayStat> = emptyMap(),
        val favorites: Set<String> = emptySet(),
        val downloadedUris: Set<String> = emptySet()
    )

    /** Each tab remembers its own field/direction, so switching tabs does not reset the list. */
    private fun observeSortPreference() {
        viewModelScope.launch {
            selectedTabFlow.flatMapLatest { tab ->
                preferencesManager.librarySortOrder(tab.name).map { (fieldName, directionName) ->
                    tab to (fieldName to directionName).toSortOption(tab)
                }
            }.collect { (tab, sort) ->
                if (tab != selectedTabFlow.value) return@collect
                sortOptionFlow.value = sort
                _uiState.update { it.copy(sortOption = sort) }
            }
        }
    }

    private fun Pair<String, String>.toSortOption(tab: LibraryTab): SortOption {
        val field = runCatching { SortField.valueOf(first) }
            .getOrDefault(SortField.TITLE)
            .takeIf { it.appliesTo(tab) } ?: SortField.TITLE
        val direction = runCatching { SortDirection.valueOf(second) }
            .getOrDefault(SortDirection.ASCENDING)
        return SortOption(field, direction)
    }

    /**
     * One pipeline for all five lists plus play counts and filter sets. Mapping and sorting
     * thousands of songs runs on a background dispatcher, and incremental memoization skips
     * re-sorting lists whose inputs did not change (e.g. playStats updates when sorted by title).
     */
    private fun observeLibraryData() {
        viewModelScope.launch {
            val libraryFlow = combine(
                trackRepository.getAllTracks(),
                trackRepository.getAlbums(),
                trackRepository.getArtists(),
                trackRepository.getGenres(),
                trackRepository.getFolders()
            ) { tracks, albums, artists, genres, folders ->
                SortedLibrary(tracks, albums, artists, genres, folders)
            }
            val extrasFlow = combine(
                trackRepository.getPlayStats(),
                trackRepository.getFavoriteTrackIds(),
                trackRepository.getDownloadedTrackUris()
            ) { stats, favorites, downloads -> Triple(stats, favorites, downloads) }

            var lastRawTracks: List<Track>? = null
            var lastRawAlbums: List<Album>? = null
            var lastRawArtists: List<Artist>? = null
            var lastSort: SortOption? = null
            var lastSeed: Long = Long.MIN_VALUE
            var lastPlayStats: Map<String, TrackPlayStat>? = null
            var lastFilter: TrackFilter? = null
            var lastFavorites: Set<String>? = null
            var lastDownloaded: Set<String>? = null

            var cachedTracks: List<Track> = emptyList()
            var cachedVisibleTracks: List<Track> = emptyList()
            var cachedAlbums: List<Album> = emptyList()
            var cachedArtists: List<Artist> = emptyList()

            combine(libraryFlow, extrasFlow, sortOptionFlow, trackFilterFlow) { library, extras, sort, filter ->
                val full = library.copy(
                    playStats = extras.first,
                    favorites = extras.second,
                    downloadedUris = extras.third
                )
                val seed = randomSeed
                val sortChanged = sort != lastSort || (sort.field == SortField.RANDOM && seed != lastSeed)
                val playStatSort = sort.field == SortField.PLAY_COUNT || sort.field == SortField.LAST_PLAYED
                val tracksNeedSort = lastRawTracks !== full.tracks ||
                    sortChanged ||
                    (playStatSort && lastPlayStats != full.playStats)
                if (tracksNeedSort) {
                    cachedTracks = sortTracks(full.tracks, sort, full.playStats, seed)
                }

                val filterNeedsRecompute = tracksNeedSort ||
                    filter != lastFilter ||
                    (filter == TrackFilter.FAVORITES && lastFavorites != full.favorites) ||
                    (filter == TrackFilter.DOWNLOADED && lastDownloaded != full.downloadedUris)
                if (filterNeedsRecompute) {
                    cachedVisibleTracks = filterTracks(cachedTracks, filter, full)
                }

                if (lastRawAlbums !== full.albums || sortChanged) {
                    cachedAlbums = sortAlbums(full.albums, sort, seed)
                }
                if (lastRawArtists !== full.artists || sortChanged) {
                    cachedArtists = sortArtists(full.artists, sort, seed)
                }

                lastRawTracks = full.tracks
                lastRawAlbums = full.albums
                lastRawArtists = full.artists
                lastSort = sort
                lastSeed = seed
                lastPlayStats = full.playStats
                lastFilter = filter
                lastFavorites = full.favorites
                lastDownloaded = full.downloadedUris

                full.copy(
                    tracks = cachedTracks,
                    visibleTracks = cachedVisibleTracks,
                    albums = cachedAlbums,
                    artists = cachedArtists,
                    genres = full.genres,
                    folders = full.folders
                )
            }
                .flowOn(Dispatchers.Default)
                .collect { sorted ->
                    _uiState.update { current ->
                        if (!current.isLoading &&
                            current.tracks === sorted.tracks &&
                            current.visibleTracks === sorted.visibleTracks &&
                            current.albums === sorted.albums &&
                            current.artists === sorted.artists &&
                            current.genres === sorted.genres &&
                            current.folders === sorted.folders
                        ) {
                            current
                        } else {
                            current.copy(
                                tracks = sorted.tracks,
                                visibleTracks = sorted.visibleTracks,
                                albums = sorted.albums,
                                artists = sorted.artists,
                                genres = sorted.genres,
                                folders = sorted.folders,
                                isLoading = false
                            )
                        }
                    }
                }
        }
    }

    private fun <T> List<T>.orderedBy(asc: Boolean, comparator: Comparator<T>): List<T> =
        if (asc) sortedWith(comparator) else sortedWith(comparator.reversed())

    private fun sortTracks(
        tracks: List<Track>,
        sort: SortOption,
        playStats: Map<String, TrackPlayStat>,
        seed: Long
    ): List<Track> {
        val asc = sort.direction == SortDirection.ASCENDING
        val text = String.CASE_INSENSITIVE_ORDER
        return when (sort.field) {
            SortField.TITLE -> tracks.orderedBy(asc, compareBy(text) { it.title })
            SortField.ARTIST -> tracks.orderedBy(asc, compareBy(text) { it.artist })
            SortField.ALBUM -> tracks.orderedBy(asc, compareBy(text) { it.album })
            SortField.DATE_ADDED -> tracks.orderedBy(asc, compareBy { it.dateAdded })
            SortField.DATE_MODIFIED -> tracks.orderedBy(asc, compareBy { it.dateModified })
            SortField.DURATION -> tracks.orderedBy(asc, compareBy { it.durationMs })
            SortField.YEAR -> tracks.orderedBy(asc, compareBy { it.year })
            SortField.PLAY_COUNT -> tracks.orderedBy(
                asc,
                compareBy<Track> { playStats[it.id]?.playCount ?: 0 }
                    .thenBy(text) { it.title }
            )
            SortField.LAST_PLAYED -> tracks.orderedBy(
                asc,
                compareBy<Track> { playStats[it.id]?.lastPlayedAt ?: 0L }
                    .thenBy(text) { it.title }
            )
            SortField.RANDOM -> tracks.shuffled(Random(seed))
            SortField.TRACK_COUNT -> tracks.orderedBy(asc, compareBy(text) { it.title })
        }
    }

    private fun sortAlbums(albums: List<Album>, sort: SortOption, seed: Long): List<Album> {
        val asc = sort.direction == SortDirection.ASCENDING
        val text = String.CASE_INSENSITIVE_ORDER
        return when (sort.field) {
            SortField.ARTIST -> albums.orderedBy(
                asc,
                compareBy<Album, String>(text) { it.artist }.thenBy(text) { it.name }
            )
            SortField.YEAR -> albums.orderedBy(
                asc,
                compareBy<Album> { it.year }.thenBy(text) { it.name }
            )
            SortField.TRACK_COUNT -> albums.orderedBy(
                asc,
                compareBy<Album> { it.trackCount }.thenBy(text) { it.name }
            )
            SortField.RANDOM -> albums.shuffled(Random(seed))
            else -> albums.orderedBy(asc, compareBy(text) { it.name })
        }
    }

    private fun sortArtists(artists: List<Artist>, sort: SortOption, seed: Long): List<Artist> {
        val asc = sort.direction == SortDirection.ASCENDING
        val text = String.CASE_INSENSITIVE_ORDER
        return when (sort.field) {
            SortField.TRACK_COUNT -> artists.orderedBy(
                asc,
                compareBy<Artist> { it.trackCount }.thenBy(text) { it.name }
            )
            SortField.RANDOM -> artists.shuffled(Random(seed))
            else -> artists.orderedBy(asc, compareBy(text) { it.name })
        }
    }

    private fun filterTracks(
        tracks: List<Track>,
        filter: TrackFilter,
        library: SortedLibrary
    ): List<Track> = when (filter) {
        TrackFilter.ALL -> tracks
        TrackFilter.FAVORITES -> tracks.filter { it.id in library.favorites }
        TrackFilter.DOWNLOADED -> tracks.filter { it.uri in library.downloadedUris }
        TrackFilter.RECENTLY_ADDED -> {
            val cutoffSeconds = System.currentTimeMillis() / 1000 - RECENTLY_ADDED_WINDOW_SECONDS
            tracks.filter { track ->
                val stamp = track.dateAdded.takeIf { it > 0 } ?: track.dateModified
                stamp >= cutoffSeconds
            }
        }
    }

    fun selectTab(tab: LibraryTab) {
        val cached = preferencesManager.librarySortOrderCached(tab.name).toSortOption(tab)
        _uiState.update { it.copy(selectedTab = tab, sortOption = cached) }
        sortOptionFlow.value = cached
        selectedTabFlow.value = tab
    }

    fun setTrackFilter(filter: TrackFilter) {
        trackFilterFlow.value = filter
        _uiState.update { it.copy(trackFilter = filter) }
    }

    fun setSortOption(sortOption: SortOption, reshuffle: Boolean = false) {
        if (sortOption.field == SortField.RANDOM &&
            (reshuffle || _uiState.value.sortOption.field != SortField.RANDOM)
        ) {
            randomSeed = System.nanoTime()
        }
        val tab = _uiState.value.selectedTab
        val normalized = if (sortOption.field.appliesTo(tab)) sortOption
        else sortOption.copy(field = SortField.TITLE)
        _uiState.update { it.copy(sortOption = normalized) }
        sortOptionFlow.value = normalized
        viewModelScope.launch {
            preferencesManager.setLibrarySortOrder(
                tab.name,
                normalized.field.name,
                normalized.direction.name
            )
            if (tab == LibraryTab.SONGS) {
                com.yasinjahantigh.logarhythm.widget.MusicWidgetUpdater.requestUpdate(context)
            }
        }
    }

    fun playTrack(track: Track) {
        val tracks = _uiState.value.visibleTracks
        val index = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playerController.play(tracks, index)
    }

    /** Plays the currently filtered, sorted library in order, from the top. */
    fun playAll() {
        val tracks = _uiState.value.visibleTracks
        if (tracks.isEmpty()) return
        playerController.setShuffleEnabled(false)
        playerController.play(tracks, 0)
    }

    /** Shuffles the currently filtered library, starting from a random song. */
    fun shuffleAll() {
        val tracks = _uiState.value.visibleTracks
        if (tracks.isEmpty()) return
        playerController.setShuffleEnabled(true)
        playerController.play(tracks, tracks.indices.random())
    }

    fun playNext(track: Track) = playerController.playNext(track)
    fun addToQueue(track: Track) = playerController.addToQueue(track)

    fun playTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        playerController.setShuffleEnabled(false)
        playerController.play(tracks, 0)
    }

    /** Reversed insertion keeps the visible selection order when each item lands right after the current song. */
    fun playNext(tracks: List<Track>) {
        tracks.asReversed().forEach(playerController::playNext)
    }

    fun addToQueue(tracks: List<Track>) {
        tracks.forEach(playerController::addToQueue)
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch { playlistRepository.addTrackToPlaylist(playlistId, trackId) }
    }

    fun addTracksToPlaylist(playlistId: Long, trackIds: List<String>) {
        viewModelScope.launch {
            playlistRepository.addTracksToPlaylist(playlistId, trackIds)
        }
    }

    fun addTracksToFavorites(tracks: List<Track>) {
        viewModelScope.launch {
            playlistRepository.addFavorites(tracks.map { it.id })
        }
    }

    fun hideTracks(tracks: List<Track>) {
        viewModelScope.launch {
            val currentId = currentTrack.value?.id
            if (tracks.any { it.id == currentId }) playerController.next()
            tracks.forEach { trackRepository.hideTrack(it.id) }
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
            if (currentTrack.value?.id == track.id) {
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

    fun deleteTracks(tracks: List<Track>, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val currentId = currentTrack.value?.id
            if (tracks.any { it.id == currentId }) {
                playerController.next()
            }
            val count = try {
                trackRepository.deleteTracks(tracks)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                0
            }
            onDone(count)
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch { playlistRepository.createPlaylist(name) }
    }

    fun checkPermissionAndLoad() {
        val granted = PermissionUtils.hasAudioPermission(context)
        _uiState.update { it.copy(hasPermission = granted) }
        // No auto-scan: the library renders from the Room snapshot, and LibrarySync refreshes
        // only when the MediaStore stamp changed or the user pulls to refresh.
        if (!granted) _uiState.update { it.copy(isLoading = false) }
    }

    fun onPermissionResult(isGranted: Boolean) {
        _uiState.update { it.copy(hasPermission = isGranted) }
        // LibrarySync (forced refresh from onboarding) owns scanning.
        if (!isGranted) _uiState.update { it.copy(isLoading = false) }
    }

    fun refresh(isPullToRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                trackRepository.refreshTracks()
                val count = _uiState.value.tracks.size
                scanSuccessChannel.trySend(count)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                _uiState.update { it.copy(hasPermission = false) }
                scanErrorChannel.trySend(Unit)
            } catch (_: Exception) {
                // Keep the last good database snapshot and tell the user the refresh failed.
                scanErrorChannel.trySend(Unit)
            } finally {
                _uiState.update { it.copy(isRefreshing = false, isLoading = false) }
            }
        }
    }

    fun hideTrack(track: Track) {
        viewModelScope.launch {
            if (currentTrack.value?.id == track.id) {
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

    fun unhideTracks(trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            trackIds.forEach { trackRepository.unhideTrack(it) }
        }
    }

    companion object {
        /** "Recently added" means the last 30 days, in MediaStore's seconds-since-epoch stamps. */
        private const val RECENTLY_ADDED_WINDOW_SECONDS = 30L * 24 * 60 * 60
    }
}
