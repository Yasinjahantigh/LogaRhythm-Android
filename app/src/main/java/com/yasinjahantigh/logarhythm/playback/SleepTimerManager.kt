package com.yasinjahantigh.logarhythm.playback

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.yasinjahantigh.logarhythm.core.utils.ShakeDetector
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages sleep timer countdown and auto-pause behavior directly inside PlaybackService.
 * Supports both duration countdown (minutes) and track countdown (number of tracks).
 *
 * When Smart Fade & Shake-to-Extend is enabled:
 * - [PlaybackEnhancer] performs a gentle 60-second perceptual volume fade-out.
 * - During the final 3 minutes of a minute timer (and for 2 minutes after auto-pause),
 *   a gentle phone shake extends/resumes playback by +10 minutes without waking the screen.
 */
@Singleton
class SleepTimerManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesManager: PreferencesManager
) {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var countdownJob: Job? = null
    private var postSleepShakeJob: Job? = null
    private var attachedPlayer: ExoPlayer? = null
    private var targetEndTimeMs: Long = 0L

    private val _remainingMs = MutableStateFlow<Long?>(null)
    val remainingMs: StateFlow<Long?> = _remainingMs.asStateFlow()

    private val _remainingTracks = MutableStateFlow<Int?>(null)
    val remainingTracks: StateFlow<Int?> = _remainingTracks.asStateFlow()

    private val _isEndOfTrack = MutableStateFlow(false)
    val isEndOfTrack: StateFlow<Boolean> = _isEndOfTrack.asStateFlow()

    private val _smartFadeEnabled = MutableStateFlow(true)
    val smartFadeEnabled: StateFlow<Boolean> = _smartFadeEnabled.asStateFlow()

    private val shakeDetector: ShakeDetector by lazy {
        ShakeDetector(context) {
            scope.launch {
                onShakeExtendTriggered()
            }
        }
    }

    init {
        scope.launch {
            preferencesManager.sleepTimerSmartFadeShake.collect { enabled ->
                _smartFadeEnabled.value = enabled
                if (!enabled) {
                    stopShakeExtensionWindow()
                }
            }
        }
    }

    fun setSmartFadeEnabled(enabled: Boolean) {
        _smartFadeEnabled.value = enabled
        if (!enabled) stopShakeExtensionWindow()
        scope.launch {
            preferencesManager.setSleepTimerSmartFadeShake(enabled)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
            val tracks = _remainingTracks.value
            if (tracks != null) {
                val newCount = tracks - 1
                if (newCount <= 0) {
                    attachedPlayer?.pause()
                    cancelTimer()
                } else {
                    _remainingTracks.value = newCount
                    _isEndOfTrack.value = (newCount == 1)
                }
            } else if (_isEndOfTrack.value) {
                attachedPlayer?.pause()
                cancelTimer()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if ((_isEndOfTrack.value || _remainingTracks.value != null) && playbackState == Player.STATE_ENDED) {
                attachedPlayer?.pause()
                cancelTimer()
            }
        }
    }

    fun attachPlayer(player: ExoPlayer) {
        detachPlayer()
        attachedPlayer = player
        player.addListener(playerListener)
    }

    fun detachPlayer() {
        stopShakeExtensionWindow()
        attachedPlayer?.removeListener(playerListener)
        attachedPlayer = null
    }

    fun startTimer(minutes: Int) {
        cancelTimer()
        _isEndOfTrack.value = false
        _remainingTracks.value = null
        val initialRemaining = minutes.coerceAtLeast(1) * 60 * 1000L
        _remainingMs.value = initialRemaining
        targetEndTimeMs = SystemClock.elapsedRealtime() + initialRemaining

        countdownJob = scope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                val remaining = (targetEndTimeMs - now).coerceAtLeast(0L)
                _remainingMs.value = remaining

                if (_smartFadeEnabled.value && remaining in 1L..SHAKE_PRE_WINDOW_MS) {
                    shakeDetector.start()
                }

                if (remaining <= 0L) {
                    attachedPlayer?.pause()
                    val keepShakeGrace = _smartFadeEnabled.value
                    clearActiveCountdownState()
                    if (keepShakeGrace) {
                        startPostSleepShakeGraceWindow()
                    }
                    break
                }
                delay(1000L)
            }
        }
    }

    fun extendByMinutes(extraMinutes: Int = DEFAULT_EXTEND_MINUTES) {
        val currentLeft = _remainingMs.value
        val extraMs = extraMinutes.coerceAtLeast(1) * 60_000L
        if (currentLeft != null && _remainingTracks.value == null && countdownJob?.isActive == true) {
            targetEndTimeMs += extraMs
            _remainingMs.value = (targetEndTimeMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            if ((_remainingMs.value ?: 0L) > SHAKE_PRE_WINDOW_MS) {
                shakeDetector.stop()
            }
        } else {
            // Post-sleep grace window: resume playback and start a fresh timer
            stopShakeExtensionWindow()
            attachedPlayer?.play()
            startTimer(extraMinutes)
        }
    }

    private fun onShakeExtendTriggered() {
        if (!_smartFadeEnabled.value) return
        val inFinalMinutes = _remainingTracks.value == null &&
            (_remainingMs.value?.let { it in 1L..SHAKE_PRE_WINDOW_MS } == true)
        val inPostGrace = postSleepShakeJob?.isActive == true
        if (inFinalMinutes || inPostGrace) {
            extendByMinutes(DEFAULT_EXTEND_MINUTES)
        }
    }

    private fun startPostSleepShakeGraceWindow() {
        postSleepShakeJob?.cancel()
        shakeDetector.start()
        postSleepShakeJob = scope.launch {
            delay(SHAKE_POST_GRACE_MS)
            shakeDetector.stop()
            postSleepShakeJob = null
        }
    }

    private fun stopShakeExtensionWindow() {
        postSleepShakeJob?.cancel()
        postSleepShakeJob = null
        shakeDetector.stop()
    }

    fun startTimerTracks(count: Int) {
        cancelTimer()
        val safeCount = count.coerceAtLeast(1)
        _remainingTracks.value = safeCount
        _isEndOfTrack.value = (safeCount == 1)

        val player = attachedPlayer
        val currentTrackRemaining = if (player != null && player.duration > 0L) {
            (player.duration - player.currentPosition).coerceAtLeast(0L)
        } else {
            0L
        }
        _remainingMs.value = currentTrackRemaining

        countdownJob = scope.launch {
            while (isActive && _remainingTracks.value != null) {
                val p = attachedPlayer
                if (p != null && p.duration > 0L) {
                    _remainingMs.value = (p.duration - p.currentPosition).coerceAtLeast(0L)
                } else {
                    _remainingMs.value = 0L
                }
                delay(500L)
            }
        }
    }

    fun startEndOfTrack() {
        startTimerTracks(1)
    }

    fun cancelTimer() {
        stopShakeExtensionWindow()
        clearActiveCountdownState()
    }

    private fun clearActiveCountdownState() {
        countdownJob?.cancel()
        countdownJob = null
        targetEndTimeMs = 0L
        _remainingMs.value = null
        _remainingTracks.value = null
        _isEndOfTrack.value = false
    }

    private companion object {
        const val SHAKE_PRE_WINDOW_MS = 3L * 60L * 1000L
        const val SHAKE_POST_GRACE_MS = 2L * 60L * 1000L
        const val DEFAULT_EXTEND_MINUTES = 10
    }
}
