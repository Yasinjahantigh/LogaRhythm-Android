package com.yasinjahantigh.logarhythm.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yasinjahantigh.logarhythm.core.utils.SearchUtils
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.LyricSearchMatch
import com.yasinjahantigh.logarhythm.domain.repository.LyricsRepository
import com.yasinjahantigh.logarhythm.domain.repository.OnlineLyricSearchHit
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import com.yasinjahantigh.logarhythm.playback.PlayerController
import kotlinx.coroutines.flow.first
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val trackRepository: TrackRepository,
    private val lyricsRepository: LyricsRepository,
    private val playerController: PlayerController,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val recentSearches: StateFlow<List<String>> = preferencesManager.recentSearches
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val currentTrack: StateFlow<Track?> = playerController.currentTrack
    val isPlaying: StateFlow<Boolean> = playerController.isPlaying

    private val _onlineLyricHits = MutableStateFlow<List<OnlineLyricSearchHit>>(emptyList())
    val onlineLyricHits: StateFlow<List<OnlineLyricSearchHit>> = _onlineLyricHits.asStateFlow()

    private val _searchingOnlineLyrics = MutableStateFlow(false)
    val searchingOnlineLyrics: StateFlow<Boolean> = _searchingOnlineLyrics.asStateFlow()

    fun searchLyricsOnline(query: String = _searchQuery.value) {
        val term = query.trim()
        if (term.length < 3 || _searchingOnlineLyrics.value) return
        viewModelScope.launch {
            _searchingOnlineLyrics.value = true
            _onlineLyricHits.value = try {
                lyricsRepository.searchOnlineByLyrics(term)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            } finally {
                _searchingOnlineLyrics.value = false
            }
        }
    }

    fun playLyricMatch(match: LyricSearchMatch) {
        saveRecentQuery()
        playerController.play(listOf(match.track), 0)
        val ts = match.timestampMs
        if (ts != null && ts > 0L) {
            viewModelScope.launch {
                delay(220L)
                playerController.seekTo(ts)
            }
        }
    }

    fun playNext(track: Track) = playerController.playNext(track)
    fun addToQueue(track: Track) = playerController.addToQueue(track)

    val searchResults: StateFlow<SearchResults> = _searchQuery
        .flatMapLatest { query ->
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                flowOf(SearchResults())
            } else {
                flow {
                    // Keep results responsive without flashing a full-screen spinner on every keystroke.
                    delay(80L)
                    val normQuery = SearchUtils.normalize(trimmed).lowercase()
                    val lyricMatches = if (trimmed.length >= 3) {
                        val all = runCatching { trackRepository.getAllTracks().first() }.getOrDefault(emptyList())
                        runCatching { lyricsRepository.searchTracksByLyrics(trimmed, all) }.getOrDefault(emptyList())
                    } else emptyList()
                    emitAll(
                        combine(
                            trackRepository.searchTracks(trimmed),
                            trackRepository.searchAlbums(trimmed),
                            trackRepository.searchArtists(trimmed)
                        ) { songs, albums, artists ->
                            val rankedSongs = if (normQuery.isEmpty()) songs else songs.sortedWith(
                                compareBy(
                                    { track ->
                                        val nt = SearchUtils.normalize(track.title).lowercase()
                                        val na = SearchUtils.normalize(track.artist).lowercase()
                                        when {
                                            nt == normQuery -> 0
                                            nt.startsWith(normQuery) -> 1
                                            nt.contains(normQuery) -> 2
                                            na.startsWith(normQuery) || na.contains(normQuery) -> 3
                                            else -> 4
                                        }
                                    },
                                    { it.title.lowercase() }
                                )
                            )
                            SearchResults(
                                songs = rankedSongs,
                                albums = albums,
                                artists = artists,
                                lyricMatches = lyricMatches,
                                isLoading = false
                            )
                        }
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SearchResults()
        )

    fun onQueryChange(query: String) {
        _searchQuery.value = query
        if (query.trim().length < 3) _onlineLyricHits.value = emptyList()
    }

    fun clearQuery() {
        _searchQuery.value = ""
        _onlineLyricHits.value = emptyList()
    }

    fun saveRecentQuery(query: String = _searchQuery.value) {
        viewModelScope.launch {
            preferencesManager.addRecentSearch(query)
        }
    }

    fun onSelectRecentSearch(term: String) {
        _searchQuery.value = term
        saveRecentQuery(term)
    }

    fun onRemoveRecentSearch(term: String) {
        viewModelScope.launch {
            preferencesManager.removeRecentSearch(term)
        }
    }

    fun onClearRecentSearches() {
        viewModelScope.launch {
            preferencesManager.clearRecentSearches()
        }
    }

    fun restoreRecentSearches(terms: List<String>) {
        viewModelScope.launch {
            preferencesManager.restoreRecentSearches(terms)
        }
    }

    fun playTrack(track: Track, allSongs: List<Track>) {
        saveRecentQuery()
        val index = allSongs.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playerController.play(allSongs, index)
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
            val deleted = try {
                if (currentTrack.value?.id == track.id) {
                    playerController.next()
                }
                trackRepository.deleteTrack(track)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            onDone(deleted)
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
}
