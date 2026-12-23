package com.yasinjahantigh.logarhythm.feature.wrapped

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.repository.WrappedRepository
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrapped
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedReport
import com.yasinjahantigh.logarhythm.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WrappedUiState(
    val isLoading: Boolean = true,
    val showSetup: Boolean = false,
    val calendar: WrappedCalendar = WrappedCalendar.JALALI,
    val language: String = "app",
    val selectedYear: Int = 1405,
    val availableYears: List<Int> = emptyList(),
    val report: WrappedReport? = null,
    val community: CommunityWrapped? = null,
    val topTrackUri: String? = null,
    val trackUrisByKey: Map<String, String> = emptyMap(),
    val activeTrackTitle: String? = null,
    val activeTrackContext: String? = null,
    val activeTrackUri: String? = null,
    val isMuted: Boolean = true
)

@HiltViewModel
class WrappedViewModel @Inject constructor(
    private val wrappedRepository: WrappedRepository,
    private val trackRepository: TrackRepository,
    private val preferencesManager: PreferencesManager,
    private val playerController: PlayerController,
    savedStateHandle: SavedStateHandle,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val initialYearArg: Int? = savedStateHandle.get<String>("year")?.toIntOrNull()
        ?: savedStateHandle.get<Int>("year")?.takeIf { it > 0 }

    private val _state = MutableStateFlow(WrappedUiState())
    val state: StateFlow<WrappedUiState> = _state.asStateFlow()

    private var soundtrackPlayer: ExoPlayer? = null
    private var fadeJob: Job? = null

    init {
        viewModelScope.launch {
            val setupDone = preferencesManager.wrappedSetupDone.first()
            val calStr = preferencesManager.wrappedCalendar.first()
            val lang = preferencesManager.wrappedLanguage.first()
            val calendar = WrappedCalendar.fromKey(calStr)
            val defaultMute = playerController.isPlaying.value

            _state.value = _state.value.copy(
                showSetup = !setupDone,
                calendar = calendar,
                language = lang,
                isMuted = defaultMute
            )
            if (setupDone) {
                loadYear(initialYearArg, calendar)
            } else {
                _state.value = _state.value.copy(isLoading = false)
            }
        }
    }

    fun openSetup() {
        _state.value = _state.value.copy(showSetup = true)
    }

    fun completeSetup(calendar: WrappedCalendar, language: String) {
        viewModelScope.launch {
            preferencesManager.setWrappedSetup(calendar.key, language)
            _state.value = _state.value.copy(
                showSetup = false,
                calendar = calendar,
                language = language,
                isLoading = true
            )
            loadYear(null, calendar)
        }
    }

    fun selectYear(year: Int) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            loadYear(year, _state.value.calendar)
        }
    }

    private suspend fun loadYear(year: Int?, calendar: WrappedCalendar) {
        val bundle = wrappedRepository.buildWrapped(year, calendar)
        val topTrack = bundle.report.topTracks.firstOrNull()
        _state.value = _state.value.copy(
            isLoading = false,
            selectedYear = bundle.report.year,
            availableYears = bundle.availableYears,
            report = bundle.report,
            community = bundle.community,
            topTrackUri = bundle.topTrackUri,
            trackUrisByKey = bundle.trackUrisByKey,
            activeTrackTitle = topTrack?.title,
            activeTrackContext = null,
            activeTrackUri = bundle.topTrackUri
        )
        if (!_state.value.isMuted && !bundle.topTrackUri.isNullOrBlank() && !playerController.isPlaying.value) {
            crossfadeTo(bundle.topTrackUri)
        }
    }

    fun playContextTrack(trackKey: String?, title: String?, contextLabel: String?) {
        val current = _state.value
        val resolvedUri = trackKey?.let { current.trackUrisByKey[it] } ?: current.topTrackUri
        if (current.activeTrackTitle == title && current.activeTrackContext == contextLabel && current.activeTrackUri == resolvedUri) {
            return
        }
        _state.value = current.copy(
            activeTrackTitle = title ?: current.activeTrackTitle,
            activeTrackContext = contextLabel,
            activeTrackUri = resolvedUri
        )
        if (!current.isMuted && !resolvedUri.isNullOrBlank() && !playerController.isPlaying.value) {
            crossfadeTo(resolvedUri)
        }
    }

    fun playAlbumContextTrack(
        albumName: String?,
        fallbackTrackKey: String?,
        fallbackTitle: String?,
        contextLabel: String?
    ) {
        val targetAlbum = albumName?.trim().orEmpty()
        if (targetAlbum.isBlank()) {
            playContextTrack(fallbackTrackKey, fallbackTitle, contextLabel)
            return
        }
        viewModelScope.launch {
            val allLocal = runCatching { trackRepository.getAllTracks().first() }.getOrDefault(emptyList())
            val normAlbum = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(targetAlbum).lowercase()
            val matchedTrack = allLocal.firstOrNull { tr ->
                tr.uri.isNotBlank() &&
                    com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(tr.album).lowercase() == normAlbum
            } ?: allLocal.firstOrNull { tr ->
                tr.uri.isNotBlank() && tr.album.isNotBlank() &&
                    com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(tr.album).lowercase().contains(normAlbum)
            }
            if (matchedTrack != null) {
                val current = _state.value
                val shownTitle = matchedTrack.title.ifBlank { targetAlbum }
                if (current.activeTrackUri == matchedTrack.uri && current.activeTrackTitle == shownTitle && current.activeTrackContext == contextLabel) {
                    return@launch
                }
                _state.value = current.copy(
                    activeTrackTitle = shownTitle,
                    activeTrackContext = contextLabel ?: targetAlbum,
                    activeTrackUri = matchedTrack.uri
                )
                if (!current.isMuted && !playerController.isPlaying.value) {
                    crossfadeTo(matchedTrack.uri)
                }
            } else {
                playContextTrack(fallbackTrackKey, fallbackTitle, contextLabel)
            }
        }
    }

    fun toggleMute() {
        val nextMuted = !_state.value.isMuted
        _state.value = _state.value.copy(isMuted = nextMuted)
        if (nextMuted) {
            fadeOutAndPause()
        } else {
            val uri = _state.value.activeTrackUri ?: _state.value.topTrackUri
            if (!uri.isNullOrBlank() && !playerController.isPlaying.value) {
                crossfadeTo(uri)
            }
        }
    }

    private fun crossfadeTo(uriString: String) {
        fadeJob?.cancel()
        runCatching {
            val player = soundtrackPlayer ?: ExoPlayer.Builder(context).build().also { exo ->
                exo.repeatMode = Player.REPEAT_MODE_ONE
                exo.volume = 0f
                soundtrackPlayer = exo
            }
            val currentUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
            if (currentUri == uriString && player.isPlaying) return

            fadeJob = viewModelScope.launch {
                if (currentUri != uriString) {
                    // Quick graceful fade-out of the previous clip before switching
                    if (player.isPlaying && player.volume > 0.02f) {
                        val startVol = player.volume
                        val outSteps = 7
                        for (i in 1..outSteps) {
                            player.volume = startVol * (1f - i.toFloat() / outSteps)
                            delay(50L)
                        }
                    }
                    player.volume = 0f
                    player.setMediaItem(MediaItem.fromUri(Uri.parse(uriString)))
                    player.prepare()
                    player.addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY) {
                                val dur = player.duration
                                if (dur > 10_000L && player.currentPosition < 2000L) {
                                    player.seekTo((dur * 0.30).toLong())
                                }
                                player.removeListener(this)
                            }
                        }
                    })
                }
                player.playWhenReady = true
                val inSteps = 12
                for (i in 1..inSteps) {
                    player.volume = (i.toFloat() / inSteps) * 0.70f
                    delay(75L)
                }
            }
        }
    }

    private fun fadeOutAndPause() {
        val player = soundtrackPlayer ?: return
        fadeJob?.cancel()
        fadeJob = viewModelScope.launch {
            val startVol = player.volume
            val steps = 10
            for (i in 1..steps) {
                player.volume = startVol * (1f - i.toFloat() / steps)
                delay(80L)
            }
            player.pause()
        }
    }

    override fun onCleared() {
        fadeJob?.cancel()
        soundtrackPlayer?.release()
        soundtrackPlayer = null
        super.onCleared()
    }
}
