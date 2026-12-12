package com.yasinjahantigh.logarhythm.data.sync

import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckOutcome
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncCursorAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncIncrementalPullRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncIncrementalPullResponse
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncProtocolInfo
import com.yasinjahantigh.logarhythm.domain.sync.SyncRemoteCommand
import com.yasinjahantigh.logarhythm.domain.sync.SyncEntityIdentity
import com.yasinjahantigh.logarhythm.domain.sync.SyncTombstone
import com.yasinjahantigh.logarhythm.domain.sync.SyncedPlaylistRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncProtocolJsonCodecTest {

    private inline fun <T> roundTrip(value: T, encode: (T) -> JSONObject, decode: (JSONObject) -> T): T =
        decode(JSONObject(encode(value).toString()))

    @Test
    fun `protocol info round trips negotiated version and capabilities`() {
        val info = SyncProtocolInfo()
        assertEquals(info, roundTrip(info, SyncProtocolJsonCodec::encode, SyncProtocolJsonCodec::decodeProtocolInfo))
    }

    @Test
    fun `track and playlist refs round trip server identity and versions`() {
        val track = SyncedTrackRef(
            title = "Song",
            artist = "Artist",
            entityId = "track-opaque-1",
            revision = 4L,
            cursor = 17L
        )
        val playlist = SyncedPlaylistRef(
            name = "Mix",
            tracks = listOf(track),
            entityId = "playlist-opaque-2",
            revision = 3L,
            cursor = 18L
        )

        assertEquals(track, roundTrip(track, SyncProtocolJsonCodec::encode, SyncProtocolJsonCodec::decodeTrackRef))
        assertEquals(playlist, roundTrip(playlist, SyncProtocolJsonCodec::encode, SyncProtocolJsonCodec::decodePlaylistRef))
    }

    @Test
    fun `metadata fallback identity is canonical and independent from server id`() {
        val first = SyncEntityIdentity.trackFallbackKey("کاوه یغمایی", "شب")
        val alternate = SyncEntityIdentity.trackFallbackKey("كاوه يغمائي", "شب")
        assertEquals(first, alternate)
        assertEquals("rk:artist::song", SyncEntityIdentity.trackFallbackKey("Artist", "Song"))
    }

    @Test
    fun `remote command and acknowledgement round trip stable command id and outcome`() {
        val command = SyncRemoteCommand(
            commandId = "cmd-1",
            fromDeviceId = "device-a",
            fromDeviceName = "A",
            targetDeviceId = "device-b",
            command = "play",
            track = SyncJamTrack(title = "Song", artist = "Artist"),
            attemptCount = 2
        )
        val ack = SyncCommandAckRequest(
            roomId = "room",
            commandId = "cmd-1",
            targetDeviceId = "device-b",
            outcome = SyncCommandAckOutcome.ACCEPTED,
            detail = "queued"
        )
        val cursorAck = SyncCursorAckRequest(roomId = "room", deviceId = "device-b", cursor = 17L)

        assertEquals(command, roundTrip(command, SyncProtocolJsonCodec::encode, SyncProtocolJsonCodec::decodeRemoteCommand))
        assertEquals(ack, roundTrip(ack, SyncProtocolJsonCodec::encode, SyncProtocolJsonCodec::decodeCommandAckRequest))
        assertEquals(
            cursorAck,
            roundTrip(cursorAck, SyncProtocolJsonCodec::encode, SyncProtocolJsonCodec::decodeCursorAckRequest)
        )
    }

    @Test
    fun `incremental pull models round trip cursor and tombstones`() {
        val request = SyncIncrementalPullRequest(afterCursor = 21L)
        val response = SyncIncrementalPullResponse(
            nextCursor = 23L,
            tombstones = listOf(
                SyncTombstone(
                    entityType = "playlist",
                    entityId = "playlist-opaque-2",
                    deviceId = "device-a",
                    deletedAtMs = 1_700_000_000_000L,
                    tombstoneId = "tombstone-1",
                    cursor = 22L
                )
            ),
            fullSnapshotRequired = true
        )

        assertEquals(request, roundTrip(request, SyncProtocolJsonCodec::encode, SyncProtocolJsonCodec::decodeIncrementalPullRequest))
        assertEquals(response, roundTrip(response, SyncProtocolJsonCodec::encode, SyncProtocolJsonCodec::decodeIncrementalPullResponse))
    }
}
