package com.yasinjahantigh.logarhythm.desktop

import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.desktop.download.DesktopDownloadManager
import com.yasinjahantigh.logarhythm.desktop.library.DesktopAudioScanner
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopAudioBackend
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopPlaybackController
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncManager
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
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
