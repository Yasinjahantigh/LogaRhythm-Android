package com.yasinjahantigh.logarhythm.desktop

import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSyncEntityMetadata
import com.yasinjahantigh.logarhythm.desktop.data.ScannedTrackRecord
import com.yasinjahantigh.logarhythm.desktop.download.DesktopDownloadManager
import com.yasinjahantigh.logarhythm.desktop.library.DesktopAudioScanner
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopAudioBackend
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopPlaybackController
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncManager
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckOutcome
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncedPlaylistRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopSyncManagerTest {

    private class NoOpBackend : DesktopAudioBackend {
        override fun play(
            file: File, knownDurationMs: Long, volume: Float, speed: Float,
            onProgress: (Long, Long) -> Unit, onCompleted: () -> Unit, onError: (String) -> Unit
        ) {}
        override fun pause() {}
        override fun resume() {}
        override fun seekTo(positionMs: Long) {}
        override fun setVolume(volume: Float) {}
        override fun setSpeed(speed: Float) {}
        override fun stop() {}
        override fun release() {}
    }

    private lateinit var tempRoot: File
    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var database: DesktopDatabase
    private lateinit var settingsStore: DesktopSettingsStore
    private lateinit var syncManager: DesktopSyncManager

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("logarhythm_sync_test").toFile()
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("").toString().trimEnd('/')

        val paths = DesktopPaths(File(tempRoot, "AppData"), File(tempRoot, "Music"))
        database = DesktopDatabase(paths)
        settingsStore = DesktopSettingsStore(paths)
        settingsStore.update {
            it.copy(
                syncCustomServerBaseUrl = "https://placeholder.example.com",
                autoSyncForeground = false
            )
        }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ok = OkHttpClient()
        val apiClient = SyncApiClient(
            baseClient = ok,
            platform = SyncPlatform.WINDOWS,
            defaultAppVersion = "2.2.0",
            defaultHitEndpoint = "$baseUrl/hit"
        )
        // Clear customServerBaseUrl so SyncApiClient uses our MockWebServer baseUrl
        settingsStore.update { it.copy(syncCustomServerBaseUrl = null) }

        val playback = DesktopPlaybackController(NoOpBackend(), database, settingsStore)
        val scanner = DesktopAudioScanner(paths)
        val dl = DesktopDownloadManager(
            paths = paths,
            database = database,
            settingsStore = settingsStore,
            scanner = scanner,
            scope = scope,
            httpClient = ok,
            syncApiClient = apiClient,
            syncServerConfigProvider = SyncServerConfigProvider { null }
        )
        syncManager = DesktopSyncManager(apiClient, database, settingsStore, playback, dl, scope, "2.2.0")
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
        server.shutdown()
        tempRoot.deleteRecursively()
    }

    @Test
    fun creates_room_sends_windows_platform_and_renders_qr() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "roomId": "abcdef0123456789",
                  "roomSecret": "secret_token_1234567890",
                  "pairCode": "K7M9-P4X2",
                  "pairCodeExpiresAtMs": 9999999999999,
                  "serverTimeMs": 1700000000000,
                  "room": {
                    "roomId": "abcdef0123456789",
                    "createdAtMs": 1700000000000,
                    "updatedAtMs": 1700000000000,
                    "devices": [
                      {
                        "deviceId": "pc-1",
                        "deviceName": "Studio PC",
                        "platform": "windows",
                        "appVersion": "2.2.0",
                        "tracks": [],
                        "playlists": [],
                        "favorites": []
                      },
                      {
                        "deviceId": "phone-1",
                        "deviceName": "Pixel 9",
                        "platform": "android",
                        "appVersion": "2.2.0",
                        "tracks": [{"title": "Starlight", "artist": "Muse", "album": "BHAR", "durationMs": 240000}],
                        "playlists": [],
                        "favorites": []
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        // Follow-up syncNow push inside createRoom
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "serverTimeMs": 1700000005000,
                  "room": {
                    "roomId": "abcdef0123456789",
                    "devices": [
                      {
                        "deviceId": "phone-1",
                        "deviceName": "Pixel 9",
                        "platform": "android",
                        "appVersion": "2.2.0",
                        "tracks": [{"title": "Starlight", "artist": "Muse", "album": "BHAR", "durationMs": 240000}],
                        "playlists": [],
                        "favorites": []
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val ok = syncManager.createRoom()
        assertTrue(ok)
        assertEquals("abcdef0123456789", settingsStore.current.syncRoomId)
        assertEquals("K7M9-P4X2", syncManager.state.value.activePairCode)

        val createReq = server.takeRequest()
        assertEquals("/sync/pair", createReq.path)
        val reqJson = JSONObject(createReq.body.readUtf8())
        assertEquals("windows", reqJson.getString("platform"))

        val qr = syncManager.buildQrBitmap("K7M9-P4X2", 160)
        assertNotNull(qr)
        assertEquals(160, qr!!.width)
    }

    @Test
    fun leave_room_resets_state_and_jam_role() = runBlocking {
        settingsStore.update { it.copy(syncRoomId = "r1", syncRoomSecret = "s1") }
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))
        syncManager.leaveRoom()
        assertEquals(null, settingsStore.current.syncRoomId)
        assertEquals(SyncJamRole.NONE, syncManager.state.value.jamRole)
    }

    @Test
    fun acknowledges_applied_and_unsupported_remote_commands() = runBlocking {
        settingsStore.update {
            it.copy(syncRoomId = "r1", syncRoomSecret = "secret", syncDeviceId = "d1")
        }
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "serverTimeMs": 1,
                  "room": {"roomId":"r1","devices":[]},
                  "nextCursor": 1,
                  "fullSnapshotRequired": false,
                  "tombstones": [],
                  "pendingCommands": [
                    {"commandId":"cmd-pause","targetDeviceId":"d1","command":"pause"},
                    {"commandId":"cmd-unknown","targetDeviceId":"d1","command":"do_magic"}
                  ]
                }
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))

        syncManager.pullOnly()

        val pullRequest = server.takeRequest()
        assertTrue(pullRequest.path.orEmpty().startsWith("/sync/pull?"))
        assertEquals("/sync/cursor/ack", server.takeRequest().path)
        val pauseAck = server.takeRequest()
        assertEquals("/sync/command/ack", pauseAck.path)
        assertEquals("applied", JSONObject(pauseAck.body.readUtf8()).getString("outcome"))
        val unknownAck = server.takeRequest()
        assertEquals("unsupported", JSONObject(unknownAck.body.readUtf8()).getString("outcome"))
        assertEquals(
            SyncCommandAckOutcome.APPLIED,
            database.syncCommandReceipt("r1", "d1", "cmd-pause")
        )
        assertEquals(
            SyncCommandAckOutcome.UNSUPPORTED,
            database.syncCommandReceipt("r1", "d1", "cmd-unknown")
        )
    }

    @Test
    fun acknowledges_track_download_only_after_persisting_the_download_queue_item() = runBlocking {
        settingsStore.update {
            it.copy(syncRoomId = "r1", syncRoomSecret = "secret", syncDeviceId = "d1")
        }
        scope.cancel()
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "serverTimeMs": 1,
                  "room": {"roomId":"r1","devices":[]},
                  "nextCursor": 1,
                  "fullSnapshotRequired": false,
                  "tombstones": [],
                  "pendingCommands": [{
                    "commandId":"cmd-download",
                    "targetDeviceId":"d1",
                    "command":"download_track",
                    "track":{"title":"Missing Song","artist":"Artist","durationMs":180000}
                  }]
                }
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))

        syncManager.pullOnly()

        server.takeRequest()
        val cursorAck = server.takeRequest()
        assertEquals("/sync/cursor/ack", cursorAck.path)
        val ack = server.takeRequest()
        assertEquals("accepted", JSONObject(ack.body.readUtf8()).getString("outcome"))
        assertTrue(database.downloads.value.any { it.title == "Missing Song" })
        assertEquals(
            SyncCommandAckOutcome.ACCEPTED,
            database.syncCommandReceipt("r1", "d1", "cmd-download")
        )

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "serverTimeMs": 2,
                  "room": {"roomId":"r1","devices":[]},
                  "nextCursor": 2,
                  "fullSnapshotRequired": false,
                  "tombstones": [],
                  "pendingCommands": [{
                    "commandId":"cmd-download",
                    "targetDeviceId":"d1",
                    "command":"download_track",
                    "track":{"title":"Missing Song","artist":"Artist","durationMs":180000}
                  }]
                }
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))
        syncManager.pullOnly()
        val duplicatePull = server.takeRequest()
        assertEquals("1", duplicatePull.requestUrl?.queryParameter("afterCursor"))
        assertEquals("/sync/cursor/ack", server.takeRequest().path)
        val duplicateAck = server.takeRequest()
        assertEquals("accepted", JSONObject(duplicateAck.body.readUtf8()).getString("outcome"))
        assertEquals(1, database.downloads.value.count { it.title == "Missing Song" })
    }

    @Test
    fun pushes_and_remembers_server_track_and_playlist_identities() = runBlocking {
        settingsStore.update {
            it.copy(
                syncRoomId = "r1",
                syncRoomSecret = "secret",
                syncDeviceId = "d1",
                syncDeviceName = "Desktop"
            )
        }
        val localTrack = Track(
            id = "desktop:track-1",
            title = "Song",
            artist = "Artist",
            album = "Album",
            durationMs = 180_000L,
            artworkUri = null,
            sourceType = SourceType.LOCAL,
            uri = "file:///music/song.mp3",
            filePath = "/music/song.mp3"
        )
        database.replaceScannedTracks(listOf(ScannedTrackRecord(localTrack)))
        database.setTrackSyncMetadata(
            localTrack.id,
            DesktopSyncEntityMetadata("server-track-1", revision = 2L)
        )
        val playlistId = database.createPlaylist("Mix")
        database.addTrackToPlaylist(playlistId, localTrack.id)
        database.setPlaylistSyncMetadata(
            playlistId,
            DesktopSyncEntityMetadata("server-playlist-1", revision = 3L)
        )
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "serverTimeMs": 1,
                  "room": {
                    "roomId": "r1",
                    "devices": [{
                      "deviceId": "d1",
                      "deviceName": "Desktop",
                      "platform": "windows",
                      "tracks": [{
                        "title": "Song",
                        "artist": "Artist",
                        "entityId": "server-track-1",
                        "revision": 8
                      }],
                      "playlists": [{
                        "name": "Mix",
                        "entityId": "server-playlist-1",
                        "revision": 9,
                        "tracks": []
                      }]
                    }]
                  },
                  "pendingCommands": []
                }
                """.trimIndent()
            )
        )

        assertTrue(syncManager.syncNow())
        val requestBody = JSONObject(server.takeRequest().body.readUtf8())
        val pushedTrack = requestBody.getJSONArray("tracks").getJSONObject(0)
        assertEquals("server-track-1", pushedTrack.getString("entityId"))
        assertEquals(2L, pushedTrack.getLong("revision"))
        val pushedPlaylist = requestBody.getJSONArray("playlists").getJSONObject(0)
        assertEquals("server-playlist-1", pushedPlaylist.getString("entityId"))
        assertEquals(3L, pushedPlaylist.getLong("revision"))
        assertEquals(8L, database.trackSyncMetadata(localTrack.id)?.revision)
        assertEquals(9L, database.playlistSyncMetadata(playlistId)?.revision)
    }

    @Test
    fun imported_peer_playlist_matches_tracks_by_server_entity_id_first() {
        val localTrack = Track(
            id = "desktop:track-identity",
            title = "Local title",
            artist = "Local artist",
            album = "",
            durationMs = 180_000L,
            artworkUri = null,
            sourceType = SourceType.LOCAL,
            uri = "file:///music/local.mp3",
            filePath = "/music/local.mp3"
        )
        database.replaceScannedTracks(listOf(ScannedTrackRecord(localTrack)))
        database.setTrackSyncMetadata(localTrack.id, DesktopSyncEntityMetadata("server-track-1"))

        val added = syncManager.importPeerPlaylist(
            SyncedPlaylistRef(
                name = "Peer Mix",
                entityId = "server-playlist-1",
                tracks = listOf(
                    SyncedTrackRef(
                        title = "Different title",
                        artist = "Different artist",
                        entityId = "server-track-1"
                    )
                )
            )
        )

        assertEquals(1, added)
        val playlistId = database.playlists.value.single().id
        assertEquals(listOf(localTrack.id), database.playlistTracks.value[playlistId]?.map { it.id })
        assertEquals("server-playlist-1", database.playlistSyncMetadata(playlistId)?.entityId)
    }

    @Test
    fun applies_delta_tombstones_before_acknowledging_and_persisting_cursor() = runBlocking {
        settingsStore.update {
            it.copy(syncRoomId = "r1", syncRoomSecret = "secret", syncDeviceId = "d1")
        }
        val localTrack = Track(
            id = "desktop:track-delete",
            title = "Deleted Song",
            artist = "Artist",
            album = "",
            durationMs = 180_000L,
            artworkUri = null,
            sourceType = SourceType.LOCAL,
            uri = "file:///music/deleted.mp3",
            filePath = "/music/deleted.mp3"
        )
        database.replaceScannedTracks(listOf(ScannedTrackRecord(localTrack)))
        database.setTrackSyncMetadata(localTrack.id, DesktopSyncEntityMetadata("server-track-delete"))
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "serverTimeMs": 1,
                  "room": {
                    "roomId": "r1",
                    "devices": [{
                      "deviceId": "d1",
                      "deviceName": "Desktop",
                      "platform": "windows",
                      "tracks": [{
                        "title": "Deleted Song",
                        "artist": "Artist",
                        "entityId": "server-track-delete"
                      }]
                    }]
                  },
                  "pendingCommands": [],
                  "nextCursor": 5,
                  "fullSnapshotRequired": false,
                  "tombstones": [{
                    "entityType": "track",
                    "entityId": "server-track-delete",
                    "deviceId": "d1",
                    "deletedAtMs": 4,
                    "tombstoneId": "tomb-1",
                    "cursor": 5
                  }]
                }
                """.trimIndent()
            )
        )
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))

        syncManager.pullOnly()

        val pullRequest = server.takeRequest()
        assertEquals("0", pullRequest.requestUrl?.queryParameter("afterCursor"))
        val cursorAck = server.takeRequest()
        assertEquals("/sync/cursor/ack", cursorAck.path)
        assertEquals(5L, JSONObject(cursorAck.body.readUtf8()).getLong("cursor"))
        assertTrue(database.tracks.value.isEmpty())
        assertEquals(5L, database.syncCursor("r1", "d1"))
    }

    @Test
    fun join_phone_jam_preserves_full_upcoming_queue_on_laptop() = runBlocking {
        settingsStore.update {
            it.copy(syncRoomId = "room-jam", syncRoomSecret = "sec-jam", syncDeviceId = "pc-1")
        }
        val tracks = listOf("Song A", "Song B", "Song C").mapIndexed { idx, title ->
            com.yasinjahantigh.logarhythm.desktop.data.ScannedTrackRecord(
                track = com.yasinjahantigh.logarhythm.domain.model.Track(
                    id = "loc_$idx",
                    title = title,
                    artist = "Artist $idx",
                    album = "Album",
                    durationMs = 200_000L,
                    artworkUri = null,
                    sourceType = com.yasinjahantigh.logarhythm.domain.model.SourceType.LOCAL,
                    uri = "file:///loc_$idx.mp3",
                    filePath = "/music/loc_$idx.mp3"
                )
            )
        }
        database.replaceScannedTracks(tracks)

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "serverTimeMs": 1700000010000,
                  "jam": {
                    "roomId": "room-jam",
                    "hostDeviceId": "phone-1",
                    "hostDeviceName": "Phone",
                    "hostPlatform": "android",
                    "track": { "title": "Song A", "artist": "Artist 0", "album": "Album", "durationMs": 200000 },
                    "queue": [
                      { "title": "Song A", "artist": "Artist 0", "album": "Album", "durationMs": 200000 },
                      { "title": "Song B", "artist": "Artist 1", "album": "Album", "durationMs": 200000 },
                      { "title": "Song C", "artist": "Artist 2", "album": "Album", "durationMs": 200000 }
                    ],
                    "queueIndex": 0,
                    "queueOffset": 0,
                    "isPlaying": true,
                    "positionMs": 5000,
                    "playbackSpeed": 1.0,
                    "serverTimeMs": 1700000009000,
                    "rev": 1
                  }
                }
                """.trimIndent()
            )
        )

        val playback = DesktopPlaybackController(NoOpBackend(), database, settingsStore)
        val ok = OkHttpClient()
        val baseUrl = server.url("").toString().trimEnd('/')
        val apiClient = SyncApiClient(ok, SyncPlatform.WINDOWS, "2.2.0", "$baseUrl/hit")
        val paths = DesktopPaths(File(tempRoot, "AppData2"), File(tempRoot, "Music2"))
        val scanner = DesktopAudioScanner(paths)
        val dl = DesktopDownloadManager(paths, database, settingsStore, scanner, scope, ok, apiClient) { null }
        val mgr = DesktopSyncManager(apiClient, database, settingsStore, playback, dl, scope, "2.2.0")

        val joined = mgr.joinLiveJam()
        assertTrue(joined)
        assertEquals(3, playback.queue.value.size)
        assertEquals(listOf("Song A", "Song B", "Song C"), playback.queue.value.map { it.title })
        assertEquals(3, mgr.state.value.activeJam?.queue?.size)
        mgr.leaveLiveJam()
    }

    @Test
    fun account_delta_merges_playlists_non_destructively_and_applies_track_tags() = runBlocking {
        settingsStore.update {
            it.copy(
                syncAccountId = "acc-1",
                syncAccountAuthToken = "tok-1",
                syncLastAccountSyncAtMs = 0L
            )
        }
        val tracks = listOf(
            com.yasinjahantigh.logarhythm.desktop.data.ScannedTrackRecord(
                track = com.yasinjahantigh.logarhythm.domain.model.Track(
                    id = "loc_1",
                    title = "Song A",
                    artist = "Artist 1",
                    album = "Album",
                    durationMs = 200_000L,
                    artworkUri = null,
                    sourceType = com.yasinjahantigh.logarhythm.domain.model.SourceType.LOCAL,
                    uri = "file:///loc_1.mp3",
                    filePath = "/music/loc_1.mp3",
                    dateModified = 1000L,
                    mood = "",
                    vibe = "ManualVibe"
                )
            ),
            com.yasinjahantigh.logarhythm.desktop.data.ScannedTrackRecord(
                track = com.yasinjahantigh.logarhythm.domain.model.Track(
                    id = "loc_2",
                    title = "Song B",
                    artist = "Artist 2",
                    album = "Album",
                    durationMs = 210_000L,
                    artworkUri = null,
                    sourceType = com.yasinjahantigh.logarhythm.domain.model.SourceType.LOCAL,
                    uri = "file:///loc_2.mp3",
                    filePath = "/music/loc_2.mp3",
                    dateModified = 1000L
                )
            )
        )
        database.replaceScannedTracks(tracks)
        val existingPlId = database.createPlaylist("Roadtrip")
        database.addTrackToPlaylist(existingPlId, "loc_1")

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "serverTimeMs": 1700000020000,
                  "playlists": [
                    {
                      "name": "Roadtrip",
                      "tracks": [
                        { "title": "Song A", "artist": "Artist 1", "durationMs": 200000 },
                        { "title": "Song B", "artist": "Artist 2", "durationMs": 210000 }
                      ]
                    }
                  ],
                  "favorites": [],
                  "playEvents": [],
                  "trackTags": [
                    {
                      "title": "Song A",
                      "artist": "Artist 1",
                      "mood": "Dreamy",
                      "vibe": "OtherVibe",
                      "updatedAtMs": 500
                    }
                  ]
                }
                """.trimIndent()
            )
        )

        assertTrue(syncManager.syncAccountNow(silent = false))
        val roadtripTracks = database.playlistTracks.value[existingPlId].orEmpty().map { it.id }
        assertEquals(listOf("loc_1", "loc_2"), roadtripTracks)

        val updatedA = database.tracks.value.first { it.id == "loc_1" }
        assertEquals("Dreamy", updatedA.mood)
        // Older incoming timestamp (500 < 1000) must not overwrite existing ManualVibe
        assertEquals("ManualVibe", updatedA.vibe)
    }
}
