package com.yasinjahantigh.logarhythm.feature.download

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.download.DownloadCatalogCache
import com.yasinjahantigh.logarhythm.data.download.DownloadCookies
import com.yasinjahantigh.logarhythm.data.download.DownloadEvents
import com.yasinjahantigh.logarhythm.data.download.DownloadAlternativesFinder
import com.yasinjahantigh.logarhythm.data.download.DownloadSavedEvent
import com.yasinjahantigh.logarhythm.data.download.DownloadSearchService
import com.yasinjahantigh.logarhythm.data.download.ResolvedShareAction
import com.yasinjahantigh.logarhythm.data.download.ShareLinkResolver
import com.yasinjahantigh.logarhythm.data.download.StreamPreviewPlayer
import com.yasinjahantigh.logarhythm.data.download.StreamPreviewState
import com.yasinjahantigh.logarhythm.data.download.YtDlpRuntime
import com.yasinjahantigh.logarhythm.data.download.YtdlpUpdateState
import com.yasinjahantigh.logarhythm.data.download.DirectWebDownloader
import com.yasinjahantigh.logarhythm.data.download.metadata.DeezerClient
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyImportErrorKind
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyImportResult
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyImportedPlaylist
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyPlaylistClient
import com.yasinjahantigh.logarhythm.data.download.radiojavan.RadioJavanClient
import com.yasinjahantigh.logarhythm.data.download.saavn.SaavnClient
import com.yasinjahantigh.logarhythm.data.radar.ArtistFollowRepository
import com.yasinjahantigh.logarhythm.data.radar.ReleaseRadarService
import com.yasinjahantigh.logarhythm.domain.download.ArtistMerger
import com.yasinjahantigh.logarhythm.domain.download.RankedDownloadAlternative
import com.yasinjahantigh.logarhythm.domain.reco.CohortRanker
import com.yasinjahantigh.logarhythm.domain.reco.CohortSignals
import com.yasinjahantigh.logarhythm.domain.download.DownloadTitleParser
import com.yasinjahantigh.logarhythm.domain.download.PersonalizedDiscoveryFeed
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchCategory
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.DownloadRepository
import com.yasinjahantigh.logarhythm.domain.repository.PlaylistRepository
import com.yasinjahantigh.logarhythm.domain.repository.StatsRepository
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import com.yasinjahantigh.logarhythm.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltViewModel
class DownloadViewModel @Inject constructor(
    private val searchService: DownloadSearchService,
    private val alternativesFinder: DownloadAlternativesFinder,
    private val repository: DownloadRepository,
    private val itunesClient: com.yasinjahantigh.logarhythm.data.download.metadata.ItunesClient,
    private val deezerClient: DeezerClient,
    private val radioJavanClient: RadioJavanClient,
    private val saavnClient: SaavnClient,
    private val catalogCache: DownloadCatalogCache,
    private val notifications: com.yasinjahantigh.logarhythm.data.download.DownloadNotifications,
    private val prefs: PreferencesManager,
    private val runtime: YtDlpRuntime,
    private val cookies: DownloadCookies,
    private val playerController: PlayerController,
    private val events: DownloadEvents,
    private val artistFollowRepository: ArtistFollowRepository,
    private val streamPreviewPlayer: StreamPreviewPlayer,
    private val shareLinkResolver: ShareLinkResolver,
    private val sourceRouter: com.yasinjahantigh.logarhythm.data.download.DownloadSourceRouter,
    private val trackRepository: TrackRepository,
    private val statsRepository: StatsRepository,
    private val spotifyPlaylistClient: SpotifyPlaylistClient,
    private val playlistRepository: PlaylistRepository,
    private val recoNeighborsStore: com.yasinjahantigh.logarhythm.data.reco.RecoNeighborsStore,
    savedStateHandle: androidx.lifecycle.SavedStateHandle
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _showOwned = MutableStateFlow(false)
    val showOwned: StateFlow<Boolean> = _showOwned.asStateFlow()

    private val ownedTrackMap: StateFlow<Map<String, Track>> = trackRepository.getAllTracks()
        .map { tracks -> buildOwnedTrackMap(tracks) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _rawSearchState = MutableStateFlow(DownloadSearchUiState())
    val searchState: StateFlow<DownloadSearchUiState> = combine(
        _rawSearchState,
        ownedTrackMap,
        _showOwned
    ) { state, owned, showOwned ->
        if (showOwned || owned.isEmpty()) state
        else state.copy(results = filterUnownedResults(state.results, owned.keys))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadSearchUiState())

    private val _preparing = MutableStateFlow(true)
    val preparing: StateFlow<Boolean> = _preparing.asStateFlow()

    private val _sourceFilter = MutableStateFlow<DownloadSource?>(null)
    val sourceFilter: StateFlow<DownloadSource?> = _sourceFilter.asStateFlow()

    private val _categoryFilter = MutableStateFlow(DownloadSearchCategory.ALL)
    val categoryFilter: StateFlow<DownloadSearchCategory> = _categoryFilter.asStateFlow()

    private val _rawCollectionDetail = MutableStateFlow<DownloadCollectionUiState?>(null)
    val collectionDetail: StateFlow<DownloadCollectionUiState?> = combine(
        _rawCollectionDetail,
        ownedTrackMap,
        _showOwned
    ) { detail, owned, showOwned ->
        if (detail == null || showOwned || owned.isEmpty()) detail
        else detail.copy(tracks = filterUnownedResults(detail.tracks, owned.keys))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val savedCollections: StateFlow<List<DownloadCatalogCache.SavedCollectionSummary>> =
        catalogCache.observeSavedCollections()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<DownloadItem>> = repository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _alternatives = MutableStateFlow<DownloadAlternativesUiState?>(null)
    val alternatives: StateFlow<DownloadAlternativesUiState?> = _alternatives.asStateFlow()
    private var alternativesJob: Job? = null
    private var lastAlternativesItem: DownloadItem? = null

    val recentSearches: StateFlow<List<String>> = prefs.downloadRecentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val updateState: StateFlow<YtdlpUpdateState> = runtime.updateState
    val ytdlpVersion: StateFlow<String?> = runtime.version
    val savedEvents: SharedFlow<DownloadSavedEvent> = events.saved
    val cookiesImported: StateFlow<Boolean> = cookies.imported
    val previewState: StateFlow<StreamPreviewState> = streamPreviewPlayer.state
    val pendingShareText: StateFlow<String?> = shareLinkResolver.pendingShareText
    val routingStatus: StateFlow<com.yasinjahantigh.logarhythm.data.download.SourceRoutingStatus> =
        sourceRouter.status

    val downloadQualityPref: StateFlow<String> = prefs.downloadQualityPref
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "best")

    private val _rawFreshResults = MutableStateFlow<List<DownloadSearchResult>>(emptyList())
    val freshResults: StateFlow<List<DownloadSearchResult>> = combine(
        _rawFreshResults,
        ownedTrackMap,
        _showOwned
    ) { items, owned, showOwned ->
        if (showOwned || owned.isEmpty()) items else filterUnownedResults(items, owned.keys)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _rawPopularResults = MutableStateFlow<List<DownloadSearchResult>>(emptyList())
    val popularResults: StateFlow<List<DownloadSearchResult>> = combine(
        _rawPopularResults,
        ownedTrackMap,
        _showOwned
    ) { items, owned, showOwned ->
        if (showOwned || owned.isEmpty()) items else filterUnownedResults(items, owned.keys)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _topPersonalArtists = MutableStateFlow<List<String>>(emptyList())
    val topPersonalArtists: StateFlow<List<String>> = _topPersonalArtists.asStateFlow()

    val followedArtistKeys: StateFlow<Set<String>> = artistFollowRepository.observeFollowed()
        .map { list -> list.map { it.artistKey }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun isArtistFollowed(artistName: String, keys: Set<String>): Boolean =
        ReleaseRadarService.normalizeArtistKey(artistName) in keys

    fun toggleFollowCollectionArtist(header: DownloadSearchResult) {
        viewModelScope.launch {
            artistFollowRepository.toggleFollow(
                displayName = header.title,
                artworkUrl = header.thumbnailUrl
            )
        }
    }

    private val _cookieImport = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val cookieImport: SharedFlow<Boolean> = _cookieImport

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            _sourceFilter.value = prefs.downloadSourceFilter.first()
        }
        viewModelScope.launch {
            try {
                runtime.ensureReady()
                runtime.currentVersion()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                com.yasinjahantigh.logarhythm.data.analytics.AppLog.w("DownloadVM", "yt-dlp init warmup failed: ${err.message}")
            } finally {
                _preparing.value = false
            }
        }
        viewModelScope.launch {
            sourceRouter.ensureFreshRanking(force = false)
        }
        loadDiscoveryFeeds()
        observeCompletedSpotifyPlaylistTracks()
        val initialQuery = savedStateHandle.get<String>("query")?.trim().orEmpty()
        if (initialQuery.isNotBlank()) {
            _query.value = initialQuery
            search(initialQuery)
        }
    }

    override fun onCleared() {
        streamPreviewPlayer.stop()
        super.onCleared()
    }

    fun setDownloadQuality(prefValue: String) {
        viewModelScope.launch { prefs.setDownloadQualityPref(prefValue) }
    }

    fun togglePreview(result: DownloadSearchResult) {
        streamPreviewPlayer.toggle(result)
    }

    fun isPreviewKey(result: DownloadSearchResult): String =
        streamPreviewPlayer.keyFor(result)

    fun consumeSharedLink(onDirectEnqueued: (DownloadSearchResult) -> Unit) {
        val text = shareLinkResolver.consumePending() ?: return
        viewModelScope.launch {
            when (val resolved = shareLinkResolver.resolve(text)) {
                is ResolvedShareAction.EnqueueDirect -> {
                    repository.enqueue(resolved.result)
                    onDirectEnqueued(resolved.result)
                }
                is ResolvedShareAction.SearchQuery -> {
                    _sourceFilter.value = resolved.sourceFilter
                    _query.value = resolved.query
                    search(resolved.query)
                }
                is ResolvedShareAction.ImportSpotifyPlaylist -> {
                    openSpotifyImport(resolved.url)
                }
                null -> Unit
            }
        }
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun toggleShowOwned() {
        _showOwned.value = !_showOwned.value
    }

    fun setSourceFilter(source: DownloadSource?) {
        if (_sourceFilter.value == source) return
        _sourceFilter.value = source
        viewModelScope.launch { prefs.setDownloadSourceFilter(source) }
        if (_rawSearchState.value.hasSearched && _query.value.isNotBlank()) search(_query.value)
    }

    fun setCategoryFilter(category: DownloadSearchCategory) {
        if (_categoryFilter.value == category) return
        _categoryFilter.value = category
        if (_rawSearchState.value.hasSearched && _query.value.isNotBlank()) search(_query.value)
    }

    fun search(term: String = _query.value) {
        val trimmed = term.trim()
        if (trimmed.isBlank()) return
        if (SpotifyPlaylistClient.isSpotifyPlaylistOrAlbumLink(trimmed)) {
            openSpotifyImport(trimmed)
            return
        }
        val category = _categoryFilter.value
        val source = _sourceFilter.value
        _query.value = trimmed
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            prefs.addDownloadRecentSearch(trimmed)
            val cached = runCatching { catalogCache.getSearch(trimmed, category, source) }.getOrNull().orEmpty()
            _rawSearchState.value = DownloadSearchUiState(
                searching = true,
                results = cached,
                hasSearched = true,
                category = category
            )

            try {
                searchService.searchFlow(trimmed, source, category).collect { outcome ->
                    val merged = if (outcome.results.isNotEmpty()) outcome.results else cached
                    if (outcome.isFinal) {
                        com.yasinjahantigh.logarhythm.data.analytics.AppLog.i(
                            "DownloadVM",
                            "Search finished q='${trimmed.take(40)}' count=${outcome.results.size} cached=${cached.size} err=${outcome.failure?.raw}"
                        )
                    }
                    _rawSearchState.value = DownloadSearchUiState(
                        searching = !outcome.isFinal,
                        results = merged,
                        error = if (outcome.isFinal && merged.isEmpty()) outcome.failure else null,
                        hasSearched = true,
                        category = category
                    )
                    if (outcome.isFinal && outcome.results.isNotEmpty()) {
                        catalogCache.saveSearch(trimmed, category, source, outcome.results)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                com.yasinjahantigh.logarhythm.data.analytics.AppLog.e("DownloadVM", "Search crashed q='${trimmed.take(40)}'", err)
                _rawSearchState.value = DownloadSearchUiState(
                    searching = false,
                    results = cached,
                    error = if (cached.isEmpty()) DownloadErrorKind.UNKNOWN else null,
                    hasSearched = true,
                    category = category
                )
            }
        }
    }

    private var collectionJob: Job? = null

    fun openArtistFromTrack(track: DownloadSearchResult) {
        val cleanArtist = track.artist.trim()
        if (cleanArtist.isBlank()) return
        val artistHeader = DownloadSearchResult(
            id = track.artistId?.takeIf { it.isNotBlank() } ?: cleanArtist.lowercase(),
            title = cleanArtist,
            artist = cleanArtist,
            source = track.source,
            url = track.url,
            durationMs = 0L,
            thumbnailUrl = track.thumbnailUrl,
            kind = com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind.ARTIST,
            artistId = track.artistId
        )
        if (!track.artistId.isNullOrBlank() &&
            (track.source == DownloadSource.DEEZER || track.source == DownloadSource.ITUNES)
        ) {
            openCollection(artistHeader)
        } else {
            _query.value = cleanArtist
            search(cleanArtist)
        }
    }

    fun openCollection(item: DownloadSearchResult, forceRefresh: Boolean = false) {
        collectionJob?.cancel()
        collectionJob = viewModelScope.launch {
            val cached = runCatching { catalogCache.getCollection(item) }.getOrNull()
            // Older caches for artists were capped at 50 tracks; auto-expand them while showing cached items immediately.
            val cachedLooksTruncated = cached != null &&
                item.kind == DownloadResultKind.ARTIST &&
                cached.tracks.size <= 50

            if (cached != null && !forceRefresh && !cachedLooksTruncated) {
                _rawCollectionDetail.value = DownloadCollectionUiState(
                    header = cached.header,
                    albums = cached.albums,
                    tracks = cached.tracks,
                    loading = false,
                    loadingMore = false,
                    fromCache = true
                )
                return@launch
            }

            _rawCollectionDetail.value = DownloadCollectionUiState(
                header = cached?.header ?: item,
                albums = cached?.albums.orEmpty(),
                tracks = cached?.tracks.orEmpty(),
                loading = cached == null,
                loadingMore = cached != null,
                fromCache = cached != null
            )

            try {
                if (item.kind == DownloadResultKind.ARTIST) {
                    val sourcesToQuery = (item.matchedSources + item.sourceArtistIds.keys + item.source).toSet()
                    val mutex = Mutex()
                    val combinedAlbums = LinkedHashMap<String, DownloadSearchResult>()
                    val combinedTracks = LinkedHashMap<String, DownloadSearchResult>()

                    cached?.albums?.forEach { a -> combinedAlbums[ArtistMerger.normalizeRawString(a.title)] = a }
                    cached?.tracks?.forEach { t -> combinedTracks[ArtistMerger.normalizeRawString(t.title)] = t }

                    fun mergeAlbums(newAlbums: List<DownloadSearchResult>) {
                        for (a in newAlbums) {
                            val key = ArtistMerger.normalizeRawString(a.title)
                            if (key.isNotBlank()) {
                                combinedAlbums.putIfAbsent(key, a)
                            }
                        }
                    }

                    fun mergeTracks(newTracks: List<DownloadSearchResult>) {
                        for (t in newTracks) {
                            val key = ArtistMerger.normalizeRawString(t.title)
                            if (key.isNotBlank()) {
                                val existing = combinedTracks[key]
                                if (existing == null) {
                                    combinedTracks[key] = t
                                } else if (!existing.hasReadyAudio && t.hasReadyAudio) {
                                    combinedTracks[key] = t
                                }
                            }
                        }
                    }

                    suspend fun emitState(loadingMore: Boolean = true) {
                        val albumList = combinedAlbums.values.toList()
                        val trackList = combinedTracks.values.toList()
                        _rawCollectionDetail.value = DownloadCollectionUiState(
                            header = item,
                            albums = albumList,
                            tracks = trackList,
                            loading = false,
                            loadingMore = loadingMore,
                            fromCache = false
                        )
                    }

                    coroutineScope {
                        if (sourcesToQuery.contains(DownloadSource.DEEZER)) {
                            launch(Dispatchers.IO) {
                                try {
                                    val dzId = item.sourceArtistIds[DownloadSource.DEEZER]
                                        ?: (if (item.source == DownloadSource.DEEZER) (item.artistId ?: item.id) else null)
                                    val dzArtistId = dzId ?: run {
                                        val dzSearch = deezerClient.searchArtists(item.title, limit = 3)
                                        dzSearch.firstOrNull { ArtistMerger.areArtistsMatching(it.title, item.title) }?.id
                                    }
                                    if (dzArtistId != null) {
                                        deezerClient.fetchArtistCatalog(
                                            artistId = dzArtistId,
                                            onProgress = { partialAlbums, partialTracks ->
                                                mutex.withLock {
                                                    mergeAlbums(partialAlbums)
                                                    mergeTracks(partialTracks)
                                                }
                                                emitState()
                                            }
                                        )
                                    }
                                } catch (_: Exception) {}
                            }
                        }

                        if (sourcesToQuery.contains(DownloadSource.RADIOJAVAN) || sourcesToQuery.isEmpty()) {
                            launch(Dispatchers.IO) {
                                try {
                                    val rjId = item.sourceArtistIds[DownloadSource.RADIOJAVAN]
                                        ?: (if (item.source == DownloadSource.RADIOJAVAN) (item.artistId ?: item.id) else null)
                                        ?: item.title
                                    val rjTracks = radioJavanClient.lookupArtistTracks(rjId)
                                    if (rjTracks.isNotEmpty()) {
                                        mutex.withLock {
                                            mergeTracks(rjTracks)
                                        }
                                        emitState()
                                    }
                                } catch (_: Exception) {}
                            }
                        }

                        if (sourcesToQuery.contains(DownloadSource.SAAVN)) {
                            launch(Dispatchers.IO) {
                                try {
                                    val saavnTracks = saavnClient.search(item.title, limit = 30)
                                    if (saavnTracks.isNotEmpty()) {
                                        mutex.withLock {
                                            mergeTracks(saavnTracks)
                                        }
                                        emitState()
                                    }
                                } catch (_: Exception) {}
                            }
                        }
                    }

                    val finalAlbums = combinedAlbums.values.toList()
                    val finalTracks = combinedTracks.values.toList()
                    if (finalAlbums.isNotEmpty() || finalTracks.isNotEmpty()) {
                        catalogCache.saveCollection(item, finalAlbums, finalTracks)
                    }
                    _rawCollectionDetail.value = DownloadCollectionUiState(
                        header = item,
                        albums = finalAlbums,
                        tracks = finalTracks,
                        loading = false,
                        loadingMore = false,
                        fromCache = false
                    )
                } else {
                    val (resolvedHeader, tracks) = when (item.source) {
                        DownloadSource.DEEZER -> deezerClient.lookupAlbumTracks(item.collectionId ?: item.id)
                        DownloadSource.ITUNES -> itunesClient.lookupAlbumTracks(item.collectionId ?: item.id)
                        else -> null to emptyList()
                    }
                    val finalHeader = resolvedHeader ?: item
                    if (tracks.isNotEmpty()) {
                        catalogCache.saveCollection(finalHeader, emptyList(), tracks)
                    }
                    _rawCollectionDetail.value = DownloadCollectionUiState(
                        header = finalHeader,
                        albums = emptyList(),
                        tracks = tracks,
                        loading = false,
                        loadingMore = false,
                        fromCache = false
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (cached != null) {
                    _rawCollectionDetail.value = DownloadCollectionUiState(
                        header = cached.header,
                        albums = cached.albums,
                        tracks = cached.tracks,
                        loading = false,
                        loadingMore = false,
                        fromCache = true
                    )
                } else {
                    _rawCollectionDetail.value = _rawCollectionDetail.value?.copy(
                        loading = false,
                        loadingMore = false,
                        error = "Could not load tracks."
                    )
                }
            }
        }
    }

    fun openSavedCollection(cacheKey: String) {
        viewModelScope.launch {
            val cached = runCatching { catalogCache.getCollection(cacheKey) }.getOrNull() ?: return@launch
            _rawCollectionDetail.value = DownloadCollectionUiState(
                header = cached.header,
                albums = cached.albums,
                tracks = cached.tracks,
                loading = false,
                loadingMore = false,
                fromCache = true
            )
        }
    }

    fun closeCollection() {
        collectionJob?.cancel()
        _rawCollectionDetail.value = null
    }

    fun downloadAllFromCollection(
        collectionTitle: String,
        tracks: List<DownloadSearchResult>
    ) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val queued = repository.enqueueBatch(tracks)
            if (queued > 0) notifications.notifyAlbumQueued(collectionTitle, queued)
            _albumSummary.value = AlbumDownloadSummary(collectionTitle, queued, 0, found = true)
        }
    }

    fun selectRecent(term: String) = search(term)

    fun removeRecent(term: String) {
        viewModelScope.launch { prefs.removeDownloadRecentSearch(term) }
    }

    fun clearRecent() {
        viewModelScope.launch { prefs.clearDownloadRecentSearches() }
    }

    fun enqueue(result: DownloadSearchResult) {
        viewModelScope.launch { repository.enqueue(result) }
    }

    data class AlbumDownloadSummary(val album: String, val queued: Int, val failed: Int, val found: Boolean)
    data class AlbumTrackItem(val title: String, val artist: String)
    data class AlbumPreview(val name: String, val artist: String, val tracks: List<AlbumTrackItem>)

    private val _albumSummary = MutableStateFlow<AlbumDownloadSummary?>(null)
    val albumSummary: StateFlow<AlbumDownloadSummary?> = _albumSummary.asStateFlow()
    private val _albumPreview = MutableStateFlow<AlbumPreview?>(null)
    val albumPreview: StateFlow<AlbumPreview?> = _albumPreview.asStateFlow()
    private val _albumBusy = MutableStateFlow(false)
    val albumBusy: StateFlow<Boolean> = _albumBusy.asStateFlow()

    /** Resolves the album first; nothing is queued until the user confirms the list. */
    fun previewAlbum(result: DownloadSearchResult) {
        if (_albumBusy.value) return
        viewModelScope.launch {
            _albumBusy.value = true
            _albumPreview.value = null
            val album = runCatching { itunesClient.albumForTrack(result.title, result.artist) }.getOrNull()
            if (album == null) {
                _albumSummary.value = AlbumDownloadSummary("", 0, 0, found = false)
            } else {
                _albumPreview.value = AlbumPreview(
                    name = album.name,
                    artist = album.artist,
                    tracks = album.tracks.map { AlbumTrackItem(it.title, it.artist) }
                )
            }
            _albumBusy.value = false
        }
    }

    fun dismissAlbumPreview() {
        if (_albumBusy.value) return
        _albumPreview.value = null
    }

    fun confirmAlbumDownload(indices: Set<Int>) {
        val preview = _albumPreview.value ?: return
        if (_albumBusy.value || indices.isEmpty()) return
        viewModelScope.launch {
            _albumBusy.value = true
            var queued = 0
            var failed = 0
            for (index in indices.sorted()) {
                val track = preview.tracks.getOrNull(index) ?: continue
                val outcome = runCatching {
                    searchService.search("${track.title} ${track.artist}".trim(), _sourceFilter.value)
                }.getOrNull()
                val best = outcome?.results?.firstOrNull()
                if (best == null) {
                    failed++
                } else {
                    val tagged = best.copy(
                        album = preview.name,
                        albumArtist = preview.artist,
                        trackNumber = index + 1
                    )
                    runCatching { repository.enqueue(tagged) }.onSuccess { queued++ }.onFailure { failed++ }
                }
            }
            if (queued > 0) notifications.notifyAlbumQueued(preview.name, queued)
            _albumSummary.value = AlbumDownloadSummary(preview.name, queued, failed, found = true)
            _albumPreview.value = null
            _albumBusy.value = false
        }
    }

    fun clearAlbumSummary() {
        _albumSummary.value = null
    }

    // ── Spotify Playlist / Album Importer ────────────────────────────────────────

    data class SpotifyImportUiState(
        val isOpen: Boolean = false,
        val linkInput: String = "",
        val loading: Boolean = false,
        val queueing: Boolean = false,
        val playlist: SpotifyImportedPlaylist? = null,
        val ownedTrackIds: Map<String, String> = emptyMap(),
        val error: SpotifyImportErrorKind? = null
    )

    private val _spotifyImport = MutableStateFlow(SpotifyImportUiState())
    val spotifyImport: StateFlow<SpotifyImportUiState> = _spotifyImport.asStateFlow()

    /** Maps normalized track titles of pending Spotify imports to the target local playlist ID. */
    private val pendingSpotifyPlaylistTargets = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var spotifyFetchJob: Job? = null

    fun openSpotifyImport(initialUrl: String = "") {
        val clean = initialUrl.trim()
        _spotifyImport.value = SpotifyImportUiState(
            isOpen = true,
            linkInput = clean.ifBlank { _spotifyImport.value.linkInput },
            playlist = if (clean.isNotBlank()) null else _spotifyImport.value.playlist,
            ownedTrackIds = if (clean.isNotBlank()) emptyMap() else _spotifyImport.value.ownedTrackIds
        )
        if (clean.isNotBlank()) {
            loadSpotifyPlaylist(clean)
        }
    }

    fun onSpotifyLinkChange(value: String) {
        _spotifyImport.value = _spotifyImport.value.copy(linkInput = value, error = null)
    }

    fun dismissSpotifyImport() {
        if (_spotifyImport.value.queueing) return
        spotifyFetchJob?.cancel()
        _spotifyImport.value = _spotifyImport.value.copy(isOpen = false, loading = false)
    }

    fun loadSpotifyPlaylist(rawUrl: String = _spotifyImport.value.linkInput) {
        val input = rawUrl.trim()
        if (input.isBlank()) {
            _spotifyImport.value = _spotifyImport.value.copy(error = SpotifyImportErrorKind.INVALID_LINK)
            return
        }
        spotifyFetchJob?.cancel()
        spotifyFetchJob = viewModelScope.launch {
            _spotifyImport.value = _spotifyImport.value.copy(
                linkInput = input,
                loading = true,
                error = null
            )
            when (val res = spotifyPlaylistClient.fetchPlaylist(input)) {
                is SpotifyImportResult.Success -> {
                    val owned = matchOwnedSpotifyTracks(res.playlist)
                    _spotifyImport.value = _spotifyImport.value.copy(
                        loading = false,
                        playlist = res.playlist,
                        ownedTrackIds = owned,
                        error = null
                    )
                }
                is SpotifyImportResult.Failure -> {
                    _spotifyImport.value = _spotifyImport.value.copy(
                        loading = false,
                        playlist = null,
                        ownedTrackIds = emptyMap(),
                        error = res.kind
                    )
                }
            }
        }
    }

    fun confirmSpotifyDownload(
        selectedIndices: Set<Int>,
        createLocalPlaylist: Boolean,
        onQueued: () -> Unit = {}
    ) {
        val state = _spotifyImport.value
        val playlist = state.playlist ?: return
        if (state.queueing || selectedIndices.isEmpty()) return

        viewModelScope.launch {
            _spotifyImport.value = state.copy(queueing = true)
            val chosenTracks = selectedIndices.sorted().mapNotNull { playlist.tracks.getOrNull(it) }
            val ownedMap = state.ownedTrackIds

            var targetPlaylistId: Long? = null
            if (createLocalPlaylist && playlist.title.isNotBlank()) {
                val existing = runCatching { playlistRepository.getAllPlaylists().first() }
                    .getOrDefault(emptyList())
                    .firstOrNull { it.name.equals(playlist.title, ignoreCase = true) }
                targetPlaylistId = existing?.id ?: runCatching {
                    playlistRepository.createPlaylist(playlist.title)
                }.getOrNull()

                if (targetPlaylistId != null) {
                    val alreadyOwnedIds = chosenTracks.mapNotNull { ownedMap[it.id] }.distinct()
                    if (alreadyOwnedIds.isNotEmpty()) {
                        runCatching { playlistRepository.addTracksToPlaylist(targetPlaylistId, alreadyOwnedIds) }
                    }
                }
            }

            val toDownload = chosenTracks.mapIndexedNotNull { idx, spTrack ->
                if (ownedMap.containsKey(spTrack.id)) return@mapIndexedNotNull null
                if (targetPlaylistId != null) {
                    val normKey = ReleaseRadarService.normalizeTrackTitle(spTrack.title)
                    if (normKey.isNotBlank()) {
                        pendingSpotifyPlaylistTargets[normKey] = targetPlaylistId
                    }
                }
                DownloadSearchResult(
                    id = "sp_${spTrack.id}",
                    title = spTrack.title,
                    artist = spTrack.artist,
                    source = DownloadSource.ITUNES,
                    url = "https://open.spotify.com/track/${spTrack.id}",
                    durationMs = spTrack.durationMs,
                    thumbnailUrl = spTrack.artworkUrl
                        ?: if (playlist.type.equals("album", ignoreCase = true)) playlist.artworkUrl else null,
                    kind = DownloadResultKind.TRACK,
                    album = spTrack.album,
                    albumArtist = "",
                    trackNumber = idx + 1,
                    hasReadyAudio = false
                )
            }

            val queued = if (toDownload.isNotEmpty()) {
                runCatching { repository.enqueueBatch(toDownload) }.getOrDefault(0)
            } else {
                0
            }
            if (queued > 0) {
                notifications.notifyAlbumQueued(playlist.title, queued)
                _albumSummary.value = AlbumDownloadSummary(playlist.title, queued, 0, found = true)
            }
            _spotifyImport.value = _spotifyImport.value.copy(queueing = false, isOpen = false)
            if (queued > 0) onQueued()
        }
    }

    private fun matchOwnedSpotifyTracks(playlist: SpotifyImportedPlaylist): Map<String, String> {
        val map = ownedTrackMap.value
        if (map.isEmpty()) return emptyMap()
        val matched = LinkedHashMap<String, String>()
        for (spTrack in playlist.tracks) {
            val probe = DownloadSearchResult(
                id = spTrack.id,
                title = spTrack.title,
                artist = spTrack.artist,
                source = DownloadSource.ITUNES,
                url = "",
                durationMs = spTrack.durationMs,
                thumbnailUrl = null
            )
            findLocalTrack(probe)?.let { local ->
                matched[spTrack.id] = local.id
            }
        }
        return matched
    }

    private fun observeCompletedSpotifyPlaylistTracks() {
        viewModelScope.launch {
            events.saved.collect { saved ->
                if (pendingSpotifyPlaylistTargets.isEmpty()) return@collect
                val mediaId = saved.mediaStoreId ?: return@collect
                val normTitle = ReleaseRadarService.normalizeTrackTitle(saved.title)
                val playlistId = pendingSpotifyPlaylistTargets.remove(normTitle) ?: return@collect
                runCatching {
                    playlistRepository.addTrackToPlaylist(playlistId, "local:$mediaId")
                }
            }
        }
    }

    // ── Direct Web Audio Download (In-App Google / Web Music Browser) ───────────

    fun enqueueDirectWebAudio(
        audioUrl: String,
        suggestedTitle: String = "",
        pageTitle: String = ""
    ): Boolean {
        val cleanUrl = audioUrl.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        val rawName = suggestedTitle.trim()
            .ifBlank { deriveTitleFromUrl(cleanUrl) }
            .ifBlank { pageTitle.trim() }
            .ifBlank { "Web Track" }
        val (parsedArtist, parsedTitle) = DownloadTitleParser.parse(rawName, "", "")
        val finalTitle = parsedTitle.ifBlank { rawName }
        val finalArtist = parsedArtist.ifBlank {
            pageTitle.trim().takeIf { it.isNotBlank() && !it.equals(finalTitle, ignoreCase = true) }
                ?.substringBefore('|')?.substringBefore('–')?.trim().orEmpty()
        }

        val result = DownloadSearchResult(
            id = "web_${cleanUrl.hashCode().toUInt().toString(16)}",
            title = finalTitle.take(120),
            artist = finalArtist.take(100),
            source = DownloadSource.WEB_DIRECT,
            url = cleanUrl,
            durationMs = 0L,
            thumbnailUrl = null,
            kind = DownloadResultKind.TRACK,
            hasReadyAudio = true
        )
        viewModelScope.launch { repository.enqueue(result) }
        return true
    }

    private fun deriveTitleFromUrl(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val segment = path.substringAfterLast('/', "")
        if (segment.isBlank()) return ""
        val decoded = runCatching { java.net.URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
        return decoded
            .substringBeforeLast('.')
            .replace(Regex("""[_\-]+"""), " ")
            .replace(Regex("""\b(128|192|256|320)\s*(kbps)?\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun cancel(item: DownloadItem) {
        viewModelScope.launch { repository.cancel(item.id) }
    }

    fun retry(item: DownloadItem) {
        viewModelScope.launch { repository.retry(item.id) }
    }

    fun retryAllFailed() {
        viewModelScope.launch { repository.retryAllFailed() }
    }

    fun findAlternatives(item: DownloadItem) {
        lastAlternativesItem = item
        alternativesJob?.cancel()
        _alternatives.value = DownloadAlternativesUiState(
            itemId = item.id,
            title = item.title,
            artist = item.artist,
            loading = true
        )
        alternativesJob = viewModelScope.launch {
            val candidates = try {
                alternativesFinder.findAlternatives(item)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            val current = _alternatives.value
            if (current?.itemId == item.id) {
                _alternatives.value = current.copy(
                    loading = false,
                    candidates = candidates,
                    failed = candidates.isEmpty()
                )
            }
        }
    }

    fun retryAlternatives() {
        lastAlternativesItem?.let(::findAlternatives)
    }

    fun dismissAlternatives() {
        alternativesJob?.cancel()
        alternativesJob = null
        _alternatives.value = null
    }

    fun downloadAlternative(candidate: RankedDownloadAlternative) {
        val original = lastAlternativesItem
        val chosen = candidate.result
        val result = chosen.copy(
            title = original?.title?.takeIf { it.isNotBlank() } ?: chosen.title,
            artist = original?.artist?.takeIf { it.isNotBlank() } ?: chosen.artist,
            album = original?.album?.takeIf { it.isNotBlank() } ?: chosen.album,
            albumArtist = original?.albumArtist?.takeIf { it.isNotBlank() } ?: chosen.artist,
            trackNumber = original?.trackNumber ?: chosen.trackNumber,
            durationMs = chosen.durationMs.takeIf { it > 0L } ?: original?.durationMs ?: 0L,
            thumbnailUrl = chosen.thumbnailUrl ?: original?.artworkUrl
        )
        dismissAlternatives()
        viewModelScope.launch { repository.enqueue(result) }
    }

    fun remove(item: DownloadItem) {
        viewModelScope.launch { repository.remove(item.id) }
    }

    fun clearFinished() {
        viewModelScope.launch { repository.clearFinished() }
    }

    fun updateYtdlp() {
        viewModelScope.launch {
            runCatching { runtime.updateAndVerify() }
            runCatching { runtime.currentVersion() }
        }
    }

    fun importCookies(uri: Uri) {
        viewModelScope.launch { _cookieImport.emit(cookies.import(uri)) }
    }

    fun clearCookies() {
        cookies.clear()
    }

    fun play(item: DownloadItem) {
        val uri = item.contentUri ?: return
        val track = Track(
            id = item.mediaStoreId?.let { "local:$it" } ?: "download:${item.id}",
            title = item.title,
            artist = item.artist,
            album = item.album,
            durationMs = item.durationMs,
            artworkUri = uri,
            sourceType = SourceType.LOCAL,
            uri = uri,
            folder = "LogaRhythm"
        )
        playerController.play(listOf(track), 0)
    }

    fun playLocalTrack(track: Track) {
        playerController.play(listOf(track), 0)
    }

    fun findLocalTrack(result: DownloadSearchResult): Track? {
        val map = ownedTrackMap.value
        if (map.isEmpty() || result.title.isBlank()) return null
        val key = ReleaseRadarService.titleKey(result.artist, result.title)
        map[key]?.let { return it }
        val normTitle = ReleaseRadarService.normalizeTrackTitle(result.title)
        if (normTitle.isNotBlank()) {
            map.values.firstOrNull { track ->
                ReleaseRadarService.normalizeTrackTitle(track.title) == normTitle &&
                    ReleaseRadarService.isArtistMatch(track.artist, result.artist)
            }?.let { return it }
        }
        return null
    }

    fun toSearchResult(item: DownloadItem): DownloadSearchResult =
        DownloadSearchResult(
            id = item.videoId.ifBlank { item.id },
            title = item.title,
            artist = item.artist,
            source = item.source,
            url = item.sourceUrl,
            durationMs = item.durationMs,
            thumbnailUrl = item.artworkUrl ?: item.contentUri,
            kind = DownloadResultKind.TRACK,
            album = item.album,
            albumArtist = item.albumArtist.ifBlank { item.artist },
            trackNumber = item.trackNumber
        )

    private fun buildOwnedTrackMap(tracks: List<Track>): Map<String, Track> {
        val map = LinkedHashMap<String, Track>(tracks.size * 2)
        for (track in tracks) {
            if (track.title.isBlank()) continue
            if (track.artist.isNotBlank()) {
                map.putIfAbsent(ReleaseRadarService.titleKey(track.artist, track.title), track)
            }
            if (track.albumArtist.isNotBlank() && !track.albumArtist.equals(track.artist, ignoreCase = true)) {
                map.putIfAbsent(ReleaseRadarService.titleKey(track.albumArtist, track.title), track)
            }
        }
        return map
    }

    private fun filterUnownedResults(
        results: List<DownloadSearchResult>,
        ownedKeys: Set<String>
    ): List<DownloadSearchResult> = results.filterNot { res ->
        res.kind == DownloadResultKind.TRACK &&
            ReleaseRadarService.isTrackOwned(res.artist, res.title, ownedKeys)
    }

    fun refreshDiscoveryFeeds() {
        loadDiscoveryFeeds()
    }

    private fun loadDiscoveryFeeds() {
        viewModelScope.launch(Dispatchers.IO) {
            val tracks = runCatching { trackRepository.getAllTracks().first() }.getOrDefault(emptyList())
            val events = runCatching { statsRepository.getAllPlayEvents().first() }.getOrDefault(emptyList())
            val rankedArtists = PersonalizedDiscoveryFeed.rankLibraryArtists(tracks, events, limit = 6)
            _topPersonalArtists.value = rankedArtists

            // Refresh the small collective slice in the background; the feed below works without it.
            val seedKeys = CohortRanker.seedKeys(events, tracks, limit = 60)
            if (seedKeys.isNotEmpty()) {
                launch(Dispatchers.IO) { runCatching { recoNeighborsStore.refresh(seedKeys) } }
            }

            coroutineScope {
                val personalJob = launch {
                    if (rankedArtists.isEmpty()) return@launch
                    val byArtist = rankedArtists.map { artist ->
                        async {
                            val itunesTracks = async {
                                withTimeoutOrNull(5_500L) {
                                    runCatching { itunesClient.searchDownload(artist, limit = 8) }.getOrDefault(emptyList())
                                }.orEmpty()
                            }
                            val deezerTracks = async {
                                withTimeoutOrNull(5_500L) {
                                    runCatching { deezerClient.searchDownload(artist, limit = 8) }.getOrDefault(emptyList())
                                }.orEmpty()
                            }
                            artist to (itunesTracks.await() + deezerTracks.await())
                        }
                    }.awaitAll().toMap()

                    val feed = PersonalizedDiscoveryFeed.buildArtistOrderedFeed(
                        rankedArtists = rankedArtists,
                        candidatesByArtist = byArtist,
                        limit = 24
                    )
                    if (feed.isNotEmpty()) {
                        val signals = runCatching { recoNeighborsStore.signals() }
                            .getOrDefault(CohortSignals.EMPTY)
                        _rawFreshResults.value = CohortRanker.boostExternalResults(feed, signals)
                    }
                }

                val chartsJob = launch {
                    val itunesChartsDeferred = async {
                        withTimeoutOrNull(6_000L) {
                            runCatching { itunesClient.fetchTopChart(20) }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val deezerChartsDeferred = async {
                        withTimeoutOrNull(6_000L) {
                            runCatching { deezerClient.fetchChartTracks(20) }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val itunesCharts = itunesChartsDeferred.await()
                    val deezerCharts = deezerChartsDeferred.await()
                    val combined = buildList {
                        val maxLen = maxOf(itunesCharts.size, deezerCharts.size)
                        for (i in 0 until maxLen) {
                            itunesCharts.getOrNull(i)?.let(::add)
                            deezerCharts.getOrNull(i)?.let(::add)
                        }
                    }.distinctBy {
                        "${ArtistMerger.normalizeRawString(it.title)}|${ArtistMerger.normalizeRawString(it.artist)}"
                    }.take(24)
                    if (combined.isNotEmpty()) {
                        _rawPopularResults.value = combined
                    }
                }

                personalJob.join()
                chartsJob.join()
            }
        }
    }
}
