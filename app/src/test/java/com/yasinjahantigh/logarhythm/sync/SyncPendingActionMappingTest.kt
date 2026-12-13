package com.yasinjahantigh.logarhythm.sync

import com.yasinjahantigh.logarhythm.data.room.toPendingAction
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncRemoteCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncPendingActionMappingTest {

    @Test
    fun remoteTrackCommandPersistsReplayFieldsAndStableCommandId() {
        val command = SyncRemoteCommand(
            commandId = "command-42",
            fromDeviceId = "peer",
            fromDeviceName = "Desktop",
            targetDeviceId = "android",
            command = "play_track",
            positionMs = 4_000L,
            track = SyncJamTrack(
                title = "Song",
                artist = "Artist",
                album = "Album",
                durationMs = 180_000L
            ),
            createdAtMs = 123L
        )

        assertEquals(
            "command-42",
            command.toPendingAction("play_track")?.commandId
        )
        assertEquals(
            listOf("play_track", "Song", "Artist", "Album", 180_000L, 4_000L, 123L),
            command.toPendingAction("play_track")?.let {
                listOf(it.action, it.title, it.artist, it.album, it.durationMs, it.positionMs, it.createdAtMs)
            }
        )
    }

    @Test
    fun commandWithoutTrackCannotCreateDeferredAction() {
        val command = SyncRemoteCommand(
            commandId = "command-42",
            fromDeviceId = "peer",
            fromDeviceName = "Desktop",
            targetDeviceId = "android",
            command = "play_track"
        )

        assertNull(command.toPendingAction("play_track"))
    }
}
