package com.yasinjahantigh.logarhythm.desktop

import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsManager
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopActivePlaybackTarget
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopAudioBackend
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopPlaybackController
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncHelpers
import com.yasinjahantigh.logarhythm.desktop.sync.desktopPeerDiffSignature
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

class DesktopOptimizationsAndUxTest {

    private class NoOpBackend : DesktopAudioBackend {
        override fun play(
            file: File,
            knownDurationMs: Long,
            volume: Float,
            speed: Float,
            onProgress: (Long, Long) -> Unit,
            onCompleted: () -> Unit,
            onError: (String) -> Unit
        ) {}
        override fun pause() {}
        override fun resume() {}
        override fun seekTo(positionMs: Long) {}
        override fun setVolume(volume: Float) {}
        override fun setSpeed(speed: Float) {}
        override fun stop() {}
        override fun release() {}
    }

    private fun track(id: String) = Track(
        id = id,
        title = "Title $id",
        artist = "Artist $id",
        album = "Album",
        durationMs = 180_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "file:///tmp/$id.mp3",
        filePath = "/tmp/$id.mp3"
    )

    @Test
    fun artworkLoader_downscalesLargeBitmapsAndEnforcesByteBudgetLru() = runBlocking {
        val dir = Files.createTempDirectory("lr_art_test").toFile()
        try {
            val f1 = File(dir, "art1.png")
            val f2 = File(dir, "art2.png")
            val f3 = File(dir, "art3.png")
            val img = BufferedImage(1024, 1024, BufferedImage.TYPE_INT_ARGB)
            ImageIO.write(img, "png", f1)
            ImageIO.write(img, "png", f2)
            ImageIO.write(img, "png", f3)

            // Each 128x128 ARGB bitmap is 128*128*4 = 65,536 bytes. Budget 140 KB fits at most 2 entries.
            val loader = DesktopArtworkLoader(
                httpClient = OkHttpClient(),
                maxCacheBytes = 140_000L
            )
            val b1 = loader.loadBitmap(f1.absolutePath, DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx)
            assertNotNull(b1)
            assertEquals(128, b1!!.width)
            assertEquals(128, b1.height)

            loader.loadBitmap(f2.absolutePath, DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx)
            assertTrue(loader.cachedByteSize() <= 140_000L)
            assertEquals(2, loader.cachedEntryCount())

            loader.loadBitmap(f3.absolutePath, DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx)
            assertTrue(loader.cachedByteSize() <= 140_000L)
            assertEquals(2, loader.cachedEntryCount())

            loader.invalidate(f3.absolutePath)
            assertEquals(1, loader.cachedEntryCount())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun playbackController_shuffleIsNonRepeatingAndPlayNextInsertsAfterCurrent() {
        val dir = Files.createTempDirectory("lr_shuffle_test").toFile()
        val paths = DesktopPaths(File(dir, "AppData"), File(dir, "Music"))
        val db = DesktopDatabase(paths)
        val settings = DesktopSettingsStore(paths)
        val controller = DesktopPlaybackController(NoOpBackend(), db, settings)
        try {
            val tracks = (1..5).map { track("t$it") }
            controller.play(tracks, 0)
            controller.toggleShuffle()

            val visited = mutableListOf(controller.currentTrack.value!!.id)
            repeat(4) {
                controller.playNext(false)
                visited += controller.currentTrack.value!!.id
            }
            // All 5 unique tracks visited before repeating
            assertEquals(5, visited.distinct().size)

            // playPrevious returns to the previously played track in shuffle history
            val beforeBack = visited[3]
            controller.playPrevious()
            assertEquals(beforeBack, controller.currentTrack.value!!.id)

            // playNextInQueue places track immediately after currentIndex
            val extra = track("extra")
            controller.playNextInQueue(extra)
            val curIdx = controller.currentIndex.value
            assertEquals("extra", controller.queue.value[curIdx + 1].id)
        } finally {
            controller.release()
            db.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun settingsStore_persistsWindowAndSidebarState() {
        val dir = Files.createTempDirectory("lr_settings_test").toFile()
        try {
            val paths = DesktopPaths(File(dir, "AppData"), File(dir, "Music"))
            val store1 = DesktopSettingsStore(paths)
            store1.update {
                it.copy(
                    windowWidth = 1440f,
                    windowHeight = 900f,
                    windowX = 120f,
                    windowY = 80f,
                    windowMaximized = true,
                    sidebarCollapsed = true,
                    floatingWindowWidth = 420f,
                    floatingWindowHeight = 200f
                )
            }
            val store2 = DesktopSettingsStore(paths)
            assertEquals(1440f, store2.current.windowWidth, 0.1f)
            assertEquals(900f, store2.current.windowHeight, 0.1f)
            assertEquals(120f, store2.current.windowX, 0.1f)
            assertEquals(80f, store2.current.windowY, 0.1f)
            assertTrue(store2.current.windowMaximized)
            assertTrue(store2.current.sidebarCollapsed)
            assertEquals(420f, store2.current.floatingWindowWidth, 0.1f)
            assertEquals(200f, store2.current.floatingWindowHeight, 0.1f)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun settingsStore_reportsPersistenceFailureWithoutPublishingUnsavedState() {
        val dir = Files.createTempDirectory("lr_settings_failure_test").toFile()
        try {
            val paths = DesktopPaths(File(dir, "AppData"), File(dir, "Music"))
            val store = DesktopSettingsStore(paths)
            val original = store.current
            assertTrue(paths.dataDir.deleteRecursively())
            paths.dataDir.writeText("not a directory")

            val saved = store.update { it.copy(windowWidth = original.windowWidth + 100f) }

            assertFalse(saved)
            assertEquals(original, store.current)
            assertNotNull(store.persistenceError.value)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun lyricsManager_preservesSyncedLrcTimestampsOnEditableText() {
        val lyr = Lyrics(
            lines = listOf(
                LyricLine(12_340L, "Hello world"),
                LyricLine(65_000L, "Second line")
            ),
            plainText = "Hello world\nSecond line",
            source = "lrclib"
        )
        val editable = DesktopLyricsManager.toEditableText(lyr)
        assertEquals("[00:12.34]Hello world\n[01:05.00]Second line", editable)
    }

    @Test
    fun remotePeerFilteringAndSyncKeyHelperWorkAccurately() {
        val self = SyncDeviceSnapshot("self", "My PC", SyncPlatform.WINDOWS, "2.2.6", listeningState = SyncListeningState("A", "B"))
        val pausedOld = SyncDeviceSnapshot("p1", "Tablet", SyncPlatform.ANDROID, "2.2.6", listeningState = SyncListeningState("X", "Y", isPlaying = false, updatedAtMs = 100L))
        val playing = SyncDeviceSnapshot("p2", "Phone", SyncPlatform.ANDROID, "2.2.6", listeningState = SyncListeningState("Z", "W", isPlaying = true, updatedAtMs = 50L))
        val noState = SyncDeviceSnapshot("p3", "Idle", SyncPlatform.LINUX, "2.2.6", listeningState = null)

        val sorted = DesktopActivePlaybackTarget.filterAndSortRemotePeers(listOf(self, pausedOld, noState, playing), "self")
        assertEquals(listOf("p2", "p1"), sorted.map { it.deviceId })

        val keys = DesktopSyncHelpers.buildPeerTrackKeys(listOf(SyncedTrackRef("Time", "Pink Floyd")))
        assertTrue(SyncTrackMatcher.trackKey("Pink Floyd", "Time") in keys)
    }

    @Test
    fun peerDiffSignatureChangesWhenTrackContentChangesWithoutCountChange() {
        val first = SyncDeviceSnapshot(
            "peer",
            "Phone",
            SyncPlatform.ANDROID,
            "3.0.0",
            tracks = listOf(SyncedTrackRef("Old Song", "Artist"))
        )
        val changed = first.copy(tracks = listOf(SyncedTrackRef("New Song", "Artist")))

        assertNotEquals(
            desktopPeerDiffSignature(listOf(first), "self"),
            desktopPeerDiffSignature(listOf(changed), "self")
        )
    }
}
