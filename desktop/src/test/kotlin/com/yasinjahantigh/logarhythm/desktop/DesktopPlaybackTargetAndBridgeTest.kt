package com.yasinjahantigh.logarhythm.desktop

import com.sun.jna.Native
import com.sun.jna.Platform
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopActivePlaybackTarget
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopTargetSource
import com.yasinjahantigh.logarhythm.desktop.ui.equalizerBarFactors
import com.yasinjahantigh.logarhythm.desktop.windows.TaskbarMediaCommand
import com.yasinjahantigh.logarhythm.desktop.windows.WindowsTaskbarMediaBridge
import com.yasinjahantigh.logarhythm.desktop.windows.WindowsTaskbarThumbModel
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPlaybackTargetAndBridgeTest {

    private fun track(id: String, title: String, artist: String) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        durationMs = 200_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "file:///$id.mp3"
    )

    @Test
    fun floatingTarget_fallsBackToPlayingPhoneWhenLaptopIdleOrPaused() {
        val phonePeer = SyncDeviceSnapshot(
            deviceId = "phone-1",
            deviceName = "Pixel 9",
            platform = SyncPlatform.ANDROID,
            appVersion = "2.2.6",
            listeningState = SyncListeningState(
                title = "Starlight",
                artist = "Muse",
                durationMs = 240_000L,
                positionMs = 30_000L,
                isPlaying = true,
                updatedAtMs = 1_000_000L
            )
        )

        val idleTarget = DesktopActivePlaybackTarget.select(
            localTrack = null,
            localIsPlaying = false,
            localPositionMs = 0L,
            localDurationMs = 0L,
            localTracks = emptyList(),
            remotePeers = listOf(phonePeer),
            controlledRemotePeer = null,
            activeJam = null,
            jamRole = SyncJamRole.NONE,
            jamClockOffsetMs = 0L,
            nowMs = 1_005_000L
        )
        assertEquals(DesktopTargetSource.REMOTE_PEER, idleTarget.source)
        assertEquals("Starlight", idleTarget.title)
        assertEquals("phone-1", idleTarget.deviceId)
        assertEquals(35_000L, idleTarget.positionMs)

        // When laptop is actively playing locally, local wins over remote
        val local = track("t1", "Local Song", "Local Artist")
        val localPlayingTarget = DesktopActivePlaybackTarget.select(
            localTrack = local,
            localIsPlaying = true,
            localPositionMs = 12_000L,
            localDurationMs = 200_000L,
            localTracks = listOf(local),
            remotePeers = listOf(phonePeer),
            controlledRemotePeer = null,
            activeJam = null,
            jamRole = SyncJamRole.NONE,
            jamClockOffsetMs = 0L,
            nowMs = 1_005_000L
        )
        assertEquals(DesktopTargetSource.LOCAL, localPlayingTarget.source)
        assertEquals("Local Song", localPlayingTarget.title)

        // When laptop is idle during phone-hosted Jam, Jam host target is shown
        val jamTarget = DesktopActivePlaybackTarget.select(
            localTrack = null,
            localIsPlaying = false,
            localPositionMs = 0L,
            localDurationMs = 0L,
            localTracks = emptyList(),
            remotePeers = emptyList(),
            controlledRemotePeer = null,
            activeJam = SyncJamSession(
                roomId = "room1",
                hostDeviceId = "phone-1",
                hostDeviceName = "Pixel 9",
                hostPlatform = SyncPlatform.ANDROID,
                track = SyncJamTrack("Jam Song", "Jam Artist", durationMs = 180_000L),
                isPlaying = true,
                positionMs = 10_000L,
                serverTimeMs = 1_000_000L
            ),
            jamRole = SyncJamRole.LISTENER,
            jamClockOffsetMs = 0L,
            nowMs = 1_002_000L
        )
        assertEquals(DesktopTargetSource.JAM_HOST, jamTarget.source)
        assertEquals("Jam Song", jamTarget.title)
        assertEquals(12_000L, jamTarget.positionMs)
    }

    @Test
    fun taskbarCommandDecodingAndStructLayoutAreValid() {
        val mkWParam: (Int, Int) -> Long = { hi, lo -> ((hi.toLong() shl 16) or (lo.toLong() and 0xFFFFL)) }
        assertEquals(
            TaskbarMediaCommand.PREVIOUS,
            WindowsTaskbarThumbModel.decodeCommand(mkWParam(WindowsTaskbarThumbModel.THBN_CLICKED, WindowsTaskbarThumbModel.BTN_PREV_ID))
        )
        assertEquals(
            TaskbarMediaCommand.TOGGLE_PLAY_PAUSE,
            WindowsTaskbarThumbModel.decodeCommand(mkWParam(WindowsTaskbarThumbModel.THBN_CLICKED, WindowsTaskbarThumbModel.BTN_PLAY_ID))
        )
        assertEquals(
            TaskbarMediaCommand.NEXT,
            WindowsTaskbarThumbModel.decodeCommand(mkWParam(WindowsTaskbarThumbModel.THBN_CLICKED, WindowsTaskbarThumbModel.BTN_NEXT_ID))
        )
        assertNull(WindowsTaskbarThumbModel.decodeCommand(mkWParam(0x0001, WindowsTaskbarThumbModel.BTN_PLAY_ID)))

        // JNA computes struct sizes from native platform alignment, so the ThumbButton layout
        // only matches the Windows ABI it was written for. The bridge never runs elsewhere,
        // and the windows-desktop-check CI job validates this assertion on a real Windows runner.
        if (Platform.isWindows()) {
            val expectedSize = if (Native.POINTER_SIZE == 8) 552 else 540
            assertEquals(expectedSize, WindowsTaskbarMediaBridge.ThumbButton().size())
        }
        assertEquals(0, WindowsTaskbarThumbModel.premultiplyArgb(0x00FFFFFF))
    }

    @Test
    fun equalizerBarFactorsStayWithinSmoothBounds() {
        val active = equalizerBarFactors(isPlaying = true, phase = 1.5f, barCount = 5)
        assertEquals(5, active.size)
        assertTrue(active.all { it in 0.18f..1.0f })

        val paused = equalizerBarFactors(isPlaying = false, phase = 1.5f, barCount = 3)
        assertEquals(listOf(0.22f, 0.30f, 0.22f), paused)
    }
}
