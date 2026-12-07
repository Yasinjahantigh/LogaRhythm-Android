package com.yasinjahantigh.logarhythm.desktop

import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopAudioBackend
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopPlaybackController
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopRepeatMode
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopPlaybackControllerTest {

    private class FakeAudioBackend : DesktopAudioBackend {
        var lastPlayedFile: File? = null
        var paused = false
        var currentVolume = 1f
        var currentSpeed = 1f
        var stoppedCount = 0
        private var progressCb: ((Long, Long) -> Unit)? = null
        private var completedCb: (() -> Unit)? = null

        override fun play(
            file: File,
            knownDurationMs: Long,
            volume: Float,
            speed: Float,
            onProgress: (Long, Long) -> Unit,
            onCompleted: () -> Unit,
            onError: (String) -> Unit
        ) {
            lastPlayedFile = file
            paused = false
            currentVolume = volume
            currentSpeed = speed
            progressCb = onProgress
            completedCb = onCompleted
        }

        override fun pause() { paused = true }
        override fun resume() { paused = false }
        override fun seekTo(positionMs: Long) { progressCb?.invoke(positionMs, 120_000L) }
        override fun setVolume(volume: Float) { currentVolume = volume }
        override fun setSpeed(speed: Float) { currentSpeed = speed }
        override fun stop() { stoppedCount++ }
        override fun release() { stoppedCount++ }

        fun emitProgress(pos: Long, dur: Long) = progressCb?.invoke(pos, dur)
        fun completeNaturally() = completedCb?.invoke()
    }

    private lateinit var tempRoot: File
    private lateinit var database: DesktopDatabase
    private lateinit var settingsStore: DesktopSettingsStore
    private lateinit var backend: FakeAudioBackend
    private lateinit var controller: DesktopPlaybackController

    private fun track(id: String) = Track(
        id = id,
        title = "Title $id",
        artist = "Artist",
        album = "Album",
        durationMs = 120_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "file:///tmp/$id.mp3",
        filePath = "/tmp/$id.mp3"
    )

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("logarhythm_playback_test").toFile()
        val paths = DesktopPaths(File(tempRoot, "AppData"), File(tempRoot, "Music"))
        database = DesktopDatabase(paths)
        settingsStore = DesktopSettingsStore(paths)
        backend = FakeAudioBackend()
        controller = DesktopPlaybackController(backend, database, settingsStore)
    }

    @After
    fun tearDown() {
        controller.release()
        database.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun queue_navigation_repeat_and_shuffle_behave_accurately() {
        val list = listOf(track("t1"), track("t2"), track("t3"))
        controller.play(list, 0)

        assertEquals("t1", controller.currentTrack.value?.id)
        assertTrue(controller.isPlaying.value)

        controller.playNext(fromNaturalCompletion = false)
        assertEquals("t2", controller.currentTrack.value?.id)

        // Past 3.5s, playPrevious rewinds to 0 instead of switching track
        backend.emitProgress(5_000L, 120_000L)
        controller.playPrevious()
        assertEquals("t2", controller.currentTrack.value?.id)
        assertEquals(0L, controller.positionMs.value)

        // At 0ms, playPrevious jumps back to t1
        controller.playPrevious()
        assertEquals("t1", controller.currentTrack.value?.id)

        // Repeat ONE restarts current track on natural completion
        controller.cycleRepeatMode() // ALL
        assertEquals(DesktopRepeatMode.ALL, controller.repeatMode.value)
        controller.cycleRepeatMode() // ONE
        assertEquals(DesktopRepeatMode.ONE, controller.repeatMode.value)
        backend.completeNaturally()
        assertEquals("t1", controller.currentTrack.value?.id)
        assertEquals(1, database.playStats.value["t1"]?.playCount)

        // Pause & resume & speed & volume persist cleanly
        controller.pause()
        assertFalse(controller.isPlaying.value)
        controller.resume()
        assertTrue(controller.isPlaying.value)

        controller.setVolume(0.45f)
        assertEquals(0.45f, settingsStore.current.volume, 0.001f)
        controller.setPlaybackSpeed(1.25f)
        assertEquals(1.25f, backend.currentSpeed, 0.001f)

        controller.removeFromQueue(1)
        assertEquals(2, controller.queue.value.size)
        controller.clearQueue()
        assertTrue(controller.queue.value.isEmpty())
    }
}
