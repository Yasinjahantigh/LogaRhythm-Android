package com.yasinjahantigh.logarhythm.data.sync

import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningHistoryEntry
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncedPlaylistRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Regression guard for the streaming JSON writer: every pushed body must stay valid JSON when a
 * nested object or array is followed by another key (that is what the worker's parseBody checks).
 */
class SyncPushBodyTest {

    private lateinit var server: MockWebServer
    private lateinit var client: SyncApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = SyncApiClient(OkHttpClient())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun snapshotResponse() = """
        {"serverTimeMs":1,"room":{"roomId":"r1","createdAtMs":1,"updatedAtMs":1,"devices":[]},"pendingCommands":[]}
    """.trimIndent()

    @Test
    fun `push body with nested state tracks and playlists is valid json`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(snapshotResponse()))

        val state = SyncListeningState(
            title = "Song \"quoted\"",
            artist = "Artist \\ backslash",
            album = "Album",
            durationMs = 200_000L,
            positionMs = 1_000L,
            isPlaying = true,
            updatedAtMs = 1L,
            queue = listOf(SyncJamTrack(title = "Next", artist = "Other"))
        )
        client.push(
            baseUrl = server.url("/").toString().trimEnd('/'),
            roomId = "r1",
            roomSecret = "secret",
            deviceId = "d1",
            deviceName = "Desktop",
            appVersion = "3.0.0",
            listeningState = state,
            recentHistory = listOf(
                SyncListeningHistoryEntry(title = "Old", artist = "A", playedAtMs = 1L)
            ),
            tracks = listOf(SyncedTrackRef(title = "Owned", artist = "B")),
            playlists = listOf(
                SyncedPlaylistRef(name = "Mix", tracks = listOf(SyncedTrackRef(title = "In list", artist = "C")))
            ),
            favorites = listOf(SyncedTrackRef(title = "Fav", artist = "D", isFavorite = true))
        )

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.isNotEmpty())
        val json = JSONObject(body)
        assertEquals("r1", json.optString("roomId"))
        assertTrue(json.has("listeningState"))
        assertTrue(json.has("recentHistory"))
        assertTrue(json.has("tracks"))
        assertTrue(json.has("playlists"))
        assertTrue(json.has("favorites"))
        assertEquals("Song \"quoted\"", json.getJSONObject("listeningState").optString("title"))
        assertEquals(1, json.getJSONArray("tracks").length())
        assertEquals(1, json.getJSONArray("playlists").optJSONObject(0)?.optJSONArray("tracks")?.length())
    }

    @Test
    fun `empty arrays keep the following key comma separated`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(snapshotResponse()))
        client.push(
            baseUrl = server.url("/").toString().trimEnd('/'),
            roomId = "r1",
            roomSecret = "secret",
            deviceId = "d1",
            deviceName = "Desktop",
            appVersion = "3.0.0",
            tracks = emptyList(),
            favorites = listOf(SyncedTrackRef(title = "Fav", artist = "D", isFavorite = true))
        )
        val body = server.takeRequest().body.readUtf8()
        val json = JSONObject(body)
        assertEquals(0, json.getJSONArray("tracks").length())
        assertEquals(1, json.getJSONArray("favorites").length())
    }

    @Test
    fun `push sends server entity identity and parses command delivery metadata`() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "serverTimeMs": 1,
                  "room": {
                    "roomId": "r1",
                    "devices": [{
                      "deviceId": "d2",
                      "deviceName": "Peer",
                      "platform": "windows",
                      "tracks": [{
                        "title": "Shared",
                        "artist": "Artist",
                        "entityId": "track-server-1",
                        "revision": 7,
                        "cursor": 11
                      }]
                    }]
                  },
                  "pendingCommands": [{
                    "commandId": "cmd-1",
                    "fromDeviceId": "d1",
                    "fromDeviceName": "Desktop",
                    "targetDeviceId": "d2",
                    "command": "play",
                    "attemptCount": 2
                  }]
                }
                """.trimIndent()
            )
        )
        val result = client.push(
            baseUrl = server.url("/").toString().trimEnd('/'),
            roomId = "r1",
            roomSecret = "secret",
            deviceId = "d1",
            deviceName = "Desktop",
            appVersion = "3.0.0",
            tracks = listOf(
                SyncedTrackRef(
                    title = "Shared",
                    artist = "Artist",
                    entityId = "track-server-1",
                    revision = 6L,
                    cursor = 10L
                )
            )
        )

        val body = JSONObject(server.takeRequest().body.readUtf8())
        val pushedTrack = body.getJSONArray("tracks").getJSONObject(0)
        assertEquals("track-server-1", pushedTrack.getString("entityId"))
        assertEquals(6L, pushedTrack.getLong("revision"))
        assertTrue(!pushedTrack.has("cursor"))

        val data = (result as SyncApiResult.Success).data
        val pulledTrack = data.room.devices.single().tracks.single()
        assertEquals("track-server-1", pulledTrack.entityId)
        assertEquals(7L, pulledTrack.revision)
        assertEquals(11L, pulledTrack.cursor)
        assertEquals("cmd-1", data.pendingCommands.single().commandId)
        assertEquals(2, data.pendingCommands.single().attemptCount)
        assertEquals("cmd-1", data.pendingCommands.single().id)
    }

}