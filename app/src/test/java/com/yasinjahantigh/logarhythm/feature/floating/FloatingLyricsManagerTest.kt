package com.yasinjahantigh.logarhythm.feature.floating

import android.app.Application
import android.content.Context
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.test.core.app.ApplicationProvider
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceTestResult
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.LyricsRepository
import com.yasinjahantigh.logarhythm.playback.EqualizerState
import com.yasinjahantigh.logarhythm.playback.PlayerController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FloatingLyricsManagerTest {

    private lateinit var context: Context
    private lateinit var windowManager: WindowManager
    private lateinit var playerController: FakePlayerController
    private lateinit var lyricsRepository: FakeLyricsRepository
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var manager: FloatingLyricsManager

    private val sampleTrack = Track(
        id = "local:42",
        title = "Midnight City",
        artist = "M83",
        album = "Hurry Up, We're Dreaming",
        durationMs = 243_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "content://media/external/audio/media/42"
    )

    private fun overlayViews() = (shadowOf(windowManager) as ShadowWindowManagerImpl).views

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val prefsFile = File(context.filesDir, "floating_test_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create { prefsFile }
        preferencesManager = PreferencesManager(dataStore, context)
        playerController = FakePlayerController()
        lyricsRepository = FakeLyricsRepository()
        manager = FloatingLyricsManager(
            context = context,
            playerController = playerController,
            lyricsRepository = lyricsRepository,
            preferencesManager = preferencesManager
        )
    }

    @After
    fun tearDown() {
        manager.stop()
        ShadowLooper.idleMainLooper()
        ShadowSettings.setCanDrawOverlays(false)
    }

    @Test
    fun start_withoutOverlayPermission_returnsFalseAndAddsNoWindows() {
        ShadowSettings.setCanDrawOverlays(false)

        val started = manager.start()

        assertFalse(started)
        assertFalse(manager.isActive.value)
        assertTrue(overlayViews().isEmpty())
    }

    @Test
    fun start_withOverlayPermission_attachesLifecycleOwnersToAllWindowRootsWithoutCrashing() {
        ShadowSettings.setCanDrawOverlays(true)
        playerController.setTrackAndPlaying(sampleTrack, playing = true, positionMs = 12_000L)
        lyricsRepository.lyricsFlow.value = Lyrics(
            lines = listOf(
                LyricLine(timestampMs = 5_000L, text = "Waiting in a car"),
                LyricLine(timestampMs = 15_000L, text = "Waiting for a ride in the dark")
            ),
            isSynced = true,
            source = "test"
        )

        val started = manager.start()
        assertTrue(started)
        assertTrue(manager.isActive.value)

        val views = overlayViews()
        assertEquals(2, views.size)

        val lyricsRoot = views.first { it is ComposeView }
        val orbRoot = views.first { it is OverlayOrbHostView } as ViewGroup
        val orbComposeChild = orbRoot.getChildAt(0) as ComposeView

        // Verify ViewTree owners exist on BOTH the window root views and ComposeView children
        // so WindowRecomposer.createLifecycleAwareWindowRecomposer never throws.
        assertNotNull(lyricsRoot.findViewTreeLifecycleOwner())
        assertNotNull(lyricsRoot.findViewTreeSavedStateRegistryOwner())
        assertNotNull(lyricsRoot.findViewTreeViewModelStoreOwner())

        assertNotNull(orbRoot.findViewTreeLifecycleOwner())
        assertNotNull(orbRoot.findViewTreeSavedStateRegistryOwner())
        assertNotNull(orbRoot.findViewTreeViewModelStoreOwner())

        assertNotNull(orbComposeChild.findViewTreeLifecycleOwner())
        assertNotNull(orbComposeChild.findViewTreeSavedStateRegistryOwner())
        assertNotNull(orbComposeChild.findViewTreeViewModelStoreOwner())

        // Trigger window attach & Compose frame composition on the main looper.
        ShadowLooper.idleMainLooper()
        assertTrue(manager.isActive.value)

        // Exercise stopping & restarting rapidly.
        manager.stop()
        ShadowLooper.idleMainLooper()
        assertFalse(manager.isActive.value)
        assertTrue(overlayViews().isEmpty())

        assertTrue(manager.start())
        ShadowLooper.idleMainLooper()
        assertEquals(2, overlayViews().size)
    }

    @Test
    fun start_withNoTrackAndPausedState_attachesAndComposesCleanly() {
        ShadowSettings.setCanDrawOverlays(true)
        playerController.setTrackAndPlaying(null, playing = false, positionMs = 0L)

        assertTrue(manager.start())
        ShadowLooper.idleMainLooper()

        assertTrue(manager.isActive.value)
        assertEquals(2, overlayViews().size)
    }

    @Test
    fun lyricsFollowOrb_acrossRightLeftEdgesAndExpandedState() {
        ShadowSettings.setCanDrawOverlays(true)
        playerController.setTrackAndPlaying(sampleTrack, playing = true, positionMs = 10_000L)

        assertTrue(manager.start())
        ShadowLooper.idleMainLooper()

        // Initially docked on right edge -> lyrics sit to the left of the orb.
        assertEquals(FloatingLyricsPlacement.LEFT_OF_ORB, manager.currentLyricsAnchorForTest().placement)

        // Move orb to top-left edge -> lyrics flip to right of orb and move up near top Y.
        manager.simulateOrbPositionForTest(x = 12, y = 120, isExpanded = false)
        ShadowLooper.idleMainLooper()
        val leftAnchor = manager.currentLyricsAnchorForTest()
        val topY = manager.currentLyricsYForTest()
        assertEquals(FloatingLyricsPlacement.RIGHT_OF_ORB, leftAnchor.placement)

        // Move orb down -> lyrics move down cleanly with the orb.
        manager.simulateOrbPositionForTest(x = 12, y = 520, isExpanded = false)
        ShadowLooper.idleMainLooper()
        val lowerY = manager.currentLyricsYForTest()
        assertTrue("Expected lyrics Y ($lowerY) to follow orb downward from $topY", lowerY > topY)

        // Expand orb -> lyrics step clear above/below the radial arc so buttons don't overlap text.
        manager.simulateOrbPositionForTest(x = 12, y = 520, isExpanded = true)
        ShadowLooper.idleMainLooper()
        assertEquals(FloatingLyricsPlacement.ABOVE_OR_BELOW_ORB, manager.currentLyricsAnchorForTest().placement)
    }

    private class FakePlayerController : PlayerController {
        private val _currentTrack = MutableStateFlow<Track?>(null)
        private val _isPlaying = MutableStateFlow(false)
        private val _position = MutableStateFlow(0L)
        private val _duration = MutableStateFlow(0L)
        private val _shuffle = MutableStateFlow(false)
        private val _repeatMode = MutableStateFlow(0)
        private val _queue = MutableStateFlow<List<Track>>(emptyList())
        private val _queueIndex = MutableStateFlow(0)
        private val _playbackSpeed = MutableStateFlow(1f)
        private val _playbackPitch = MutableStateFlow(1f)
        private val _slowedReverb = MutableStateFlow(false)
        private val _abStart = MutableStateFlow<Long?>(null)
        private val _abEnd = MutableStateFlow<Long?>(null)
        private val _sleepMs = MutableStateFlow<Long?>(null)
        private val _sleepTracks = MutableStateFlow<Int?>(null)
        private val _sleepEot = MutableStateFlow(false)
        private val _eq = MutableStateFlow(EqualizerState())

        fun setTrackAndPlaying(track: Track?, playing: Boolean, positionMs: Long) {
            _currentTrack.value = track
            _isPlaying.value = playing
            _position.value = positionMs
            _duration.value = track?.durationMs ?: 0L
        }

        override val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()
        override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
        override val position: StateFlow<Long> = _position.asStateFlow()
        override val duration: StateFlow<Long> = _duration.asStateFlow()
        override val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()
        override val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()
        override val queue: StateFlow<List<Track>> = _queue.asStateFlow()
        override val queueIndex: StateFlow<Int> = _queueIndex.asStateFlow()
        override val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()
        override val playbackPitch: StateFlow<Float> = _playbackPitch.asStateFlow()
        override val slowedReverb: StateFlow<Boolean> = _slowedReverb.asStateFlow()
        override val abLoopStartMs: StateFlow<Long?> = _abStart.asStateFlow()
        override val abLoopEndMs: StateFlow<Long?> = _abEnd.asStateFlow()
        override val sleepTimerRemainingMs: StateFlow<Long?> = _sleepMs.asStateFlow()
        override val sleepTimerRemainingTracks: StateFlow<Int?> = _sleepTracks.asStateFlow()
        override val isSleepTimerEndOfTrack: StateFlow<Boolean> = _sleepEot.asStateFlow()
        override val equalizerState: StateFlow<EqualizerState> = _eq.asStateFlow()

        override fun play(list: List<Track>, startIndex: Int) {}
        override fun playRadio(seedTrack: Track, similarTracks: List<Track>) {}
        override fun pause() { _isPlaying.value = false }
        override fun resume() { _isPlaying.value = true }
        override fun next() {}
        override fun previous() {}
        override fun seekTo(positionMs: Long) { _position.value = positionMs }
        override fun toggleShuffle() {}
        override fun setShuffleEnabled(enabled: Boolean) {}
        override fun reshuffleQueue() {}
        override fun cycleRepeat() {}
        override fun setRepeatMode(mode: Int) {}
        override fun playNext(track: Track) {}
        override fun addToQueue(track: Track) {}
        override fun removeFromQueue(index: Int): Track? = null
        override fun insertIntoQueue(index: Int, track: Track) {}
        override fun moveQueueItem(fromIndex: Int, toIndex: Int) {}
        override fun playQueueItem(index: Int) {}
        override fun currentQueueIndex(): Int = 0
        override fun clearQueue() {}
        override fun setPlaybackSpeed(speed: Float) {}
        override fun setPlaybackPitch(pitch: Float) {}
        override fun setSlowedReverb(enabled: Boolean) {}
        override fun resetPlaybackSpeedAndPitch() {}
        override fun toggleAbLoopMarker() {}
        override fun clearAbLoop() {}
        override fun setSleepTimer(minutes: Int) {}
        override fun setSleepTimerTracks(tracks: Int) {}
        override fun setSleepTimerEndOfTrack() {}
        override fun cancelSleepTimer() {}
        override fun setEqualizerEnabled(enabled: Boolean) {}
        override fun setEqualizerPreset(presetIndex: Short) {}
        override fun setEqualizerBandLevel(bandIndex: Short, levelMb: Short) {}
        override fun setBassBoostStrength(strength: Short) {}
        override fun setVirtualizerStrength(strength: Short) {}
        override fun setStereoBalance(balance: Float) {}
        override fun setMonoAudio(enabled: Boolean) {}
        override fun setDeviceAutoEqEnabled(enabled: Boolean) {}
        override fun resetEqualizer() {}
        override fun updateTrackInPlayback(updatedTrack: Track) {}
    }

    private class FakeLyricsRepository : LyricsRepository {
        val lyricsFlow = MutableStateFlow<Lyrics?>(null)
        override fun getLyrics(track: Track): Flow<Lyrics?> = lyricsFlow
        override suspend fun loadLyrics(track: Track): Lyrics? = lyricsFlow.value
        override suspend fun saveLyrics(track: Track, content: String, source: String): Boolean = true
        override suspend fun saveCandidate(track: Track, candidate: LyricsCandidate): Boolean = true
        override suspend fun deleteLyrics(trackId: String) {}
        override suspend fun deleteLyrics(track: Track, removeFromFile: Boolean): Boolean = true
        override suspend fun resetLyricsToDefault(trackId: String) {}
        override suspend fun fetchOnlineLyrics(track: Track): Lyrics? = null
        override suspend fun searchLyricsCandidates(
            title: String,
            artist: String,
            album: String,
            durationMs: Long
        ): List<LyricsCandidate> = emptyList()
        override suspend fun testLyricsSources(title: String, artist: String): List<LyricsSourceTestResult> = emptyList()
        override fun getOffset(trackId: String): Flow<Long> = flowOf(0L)
        override suspend fun setOffset(trackId: String, offsetMs: Long) {}
        override fun getHiddenTrackIds(): Flow<List<String>> = flowOf(emptyList())
    }
}
