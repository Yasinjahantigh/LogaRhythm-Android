package com.yasinjahantigh.logarhythm.sync

import com.yasinjahantigh.logarhythm.data.sync.QrCodeUtils
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadQuality
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.DownloadStatus
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncErrorKind
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPairingPayload
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SyncProtocolAndMatcherTest {

    @Test
    fun pairingPayload_parsesRawCodeAndQrUri_andRejectsInsecureBaseUrl() {
        val raw = SyncPairingPayload.parse("k7m9p4x2")
        assertNotNull(raw)
        assertEquals("K7M9-P4X2", raw!!.code)
        assertNull(raw.baseUrl)

        val uri = SyncPairingPayload.buildQrUri("K7M9P4X2", "https://sync.example.com/")
        assertEquals("logarhythm://sync?v=1&code=K7M9-P4X2&base=https%3A%2F%2Fsync.example.com", uri)
        val parsedUri = SyncPairingPayload.parse(uri)
        assertNotNull(parsedUri)
        assertEquals("K7M9-P4X2", parsedUri!!.code)
        assertEquals("https://sync.example.com", parsedUri.baseUrl)

        // Plain http:// base URLs must be stripped/rejected for transport security
        val insecure = SyncPairingPayload.parse("logarhythm://sync?v=1&code=K7M9-P4X2&base=http%3A%2F%2Fevil.local")
        assertNotNull(insecure)
        assertNull(insecure!!.baseUrl)

        // Invalid inputs return null
        assertNull(SyncPairingPayload.parse("https://example.com/not-sync"))
        assertNull(SyncPairingPayload.parse("short"))
    }

    @Test
    fun qrCodeUtils_roundTripsPairingUri() {
        val uri = SyncPairingPayload.buildQrUri("ABCD-2345")
        val bmp = QrCodeUtils.generateQrBitmap(uri, sizePx = 320)
        assertNotNull(bmp)
        val decoded = QrCodeUtils.decodeQrFromBitmap(bmp!!)
        assertEquals(uri, decoded)
    }

    @Test
    fun trackMatcher_deduplicatesLocalLibrary_existingFolders_andActiveDownloads() {
        val localTracks = listOf(
            fakeTrack(id = "t1", title = "ابر می‌بارد", artist = "همایون شجریان"),
            fakeTrack(id = "t2", title = "Blinding Lights", artist = "The Weeknd")
        )
        val existingFolderFiles = listOf(
            SyncTrackMatcher.FolderFileEntry("Old PC Music", "04 - Mohsen Chavoshi - Shahrzad (Official Audio).mp3"),
            SyncTrackMatcher.FolderFileEntry("Laptop Archive", "Daft Punk - Instant Crush.flac")
        )
        val activeDownloads = listOf(
            DownloadItem(
                id = "d1",
                title = "Starboy",
                artist = "The Weeknd",
                album = "Starboy",
                durationMs = 230_000L,
                source = DownloadSource.ITUNES,
                sourceUrl = "https://music.apple.com/song/1",
                videoId = "1",
                quality = DownloadQuality.BEST,
                status = DownloadStatus.DOWNLOADING,
                progress = 40,
                etaSeconds = 5L,
                artworkUrl = null,
                mediaStoreId = null,
                contentUri = null,
                filePath = null,
                fileSizeBytes = 0L,
                errorKind = null,
                errorMessage = null,
                statusDetail = null,
                usedFallback = false,
                createdAt = 0L,
                updatedAt = 0L
            )
        )

        val index = SyncTrackMatcher.buildIndex(localTracks, existingFolderFiles, activeDownloads)

        // Exact local match with Arabic/Persian normalization (ي vs ی, ك vs ک)
        val persianMatch = index.match("همايون شجريان", "ابر مي بارد")
        assertTrue(persianMatch.isOwned)
        assertEquals("t1", persianMatch.localTrackId)

        // Existing custom folder match (stripped track number + (Official Audio) + .mp3)
        val folderMatch = index.match("Mohsen Chavoshi", "Shahrzad")
        assertTrue(folderMatch.isOwned)
        assertNull(folderMatch.localTrackId)
        assertEquals("Old PC Music", folderMatch.folderName)

        // Another folder match
        val daftMatch = index.match("Daft Punk", "Instant Crush")
        assertTrue(daftMatch.isOwned)
        assertEquals("Laptop Archive", daftMatch.folderName)

        // Active download detection
        assertTrue(index.isDownloading("The Weeknd", "Starboy"))
        assertFalse(index.match("The Weeknd", "Starboy").isOwned)

        // Truly missing track
        val missing = index.match("Radiohead", "Creep")
        assertFalse(missing.isOwned)
        assertFalse(index.isDownloading("Radiohead", "Creep"))
    }

    @Test
    fun syncApiClient_createPushPullAndErrorClassification() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("").toString().trimEnd('/')
            val api = SyncApiClient(OkHttpClient())

            // 1. Create room
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "ok": true,
                      "roomId": "0123456789abcdef0123456789abcdef",
                      "roomSecret": "secret_token_with_plenty_of_entropy_12345",
                      "pairCode": "K7M9-P4X2",
                      "pairCodeExpiresAtMs": 1999999999000,
                      "serverTimeMs": 1700000000000,
                      "room": {
                        "roomId": "0123456789abcdef0123456789abcdef",
                        "createdAtMs": 1700000000000,
                        "updatedAtMs": 1700000000000,
                        "devices": [
                          {
                            "deviceId": "dev-android-1",
                            "deviceName": "Pixel 8",
                            "platform": "android",
                            "appVersion": "1.0"
                          }
                        ]
                      }
                    }
                    """.trimIndent()
                )
            )
            val created = api.createRoom(baseUrl, "dev-android-1", "Pixel 8", "1.0")
            assertTrue(created is SyncApiResult.Success)
            val createData = (created as SyncApiResult.Success).data
            assertEquals("K7M9-P4X2", createData.pairCode)
            assertEquals(1, createData.room.devices.size)
            assertEquals(SyncPlatform.ANDROID, createData.room.devices[0].platform)

            // 2. Push snapshot with Bearer auth
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "ok": true,
                      "serverTimeMs": 1700000005000,
                      "room": {
                        "roomId": "0123456789abcdef0123456789abcdef",
                        "devices": [
                          {
                            "deviceId": "dev-win-1",
                            "deviceName": "My Laptop",
                            "platform": "windows",
                            "listeningState": {
                              "title": "Nights",
                              "artist": "Frank Ocean",
                              "isPlaying": true,
                              "positionMs": 42000,
                              "durationMs": 307000,
                              "updatedAtMs": 1700000005000
                            },
                            "tracks": [
                              { "title": "Nights", "artist": "Frank Ocean", "durationMs": 307000 }
                            ]
                          }
                        ]
                      }
                    }
                    """.trimIndent()
                )
            )
            val pushed = api.push(
                baseUrl = baseUrl,
                roomId = createData.roomId,
                roomSecret = createData.roomSecret,
                deviceId = "dev-android-1",
                deviceName = "Pixel 8",
                appVersion = "1.0",
                listeningState = SyncListeningState(title = "Creep", artist = "Radiohead", isPlaying = true),
                tracks = listOf(SyncedTrackRef(title = "Creep", artist = "Radiohead"))
            )
            assertTrue(pushed is SyncApiResult.Success)
            val peer = (pushed as SyncApiResult.Success).data.room.devices.first()
            assertEquals(SyncPlatform.WINDOWS, peer.platform)
            assertEquals("Nights", peer.listeningState?.title)

            // Verify Authorization header was sent
            server.takeRequest() // create
            val pushReq = server.takeRequest()
            assertEquals("Bearer ${createData.roomSecret}", pushReq.getHeader("Authorization"))

            // 3. 404 on undeployed Worker
            server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"not found"}"""))
            val notDeployed = api.createRoom(baseUrl, "dev-android-1", "Pixel 8", "1.0")
            assertTrue(notDeployed is SyncApiResult.Failure)
            assertEquals(SyncErrorKind.ENDPOINT_NOT_DEPLOYED, (notDeployed as SyncApiResult.Failure).kind)

            // 4. 401 unauthorized
            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"unauthorized"}"""))
            val unauth = api.pull(baseUrl, createData.roomId, "wrong_secret_value_12345")
            assertTrue(unauth is SyncApiResult.Failure)
            assertEquals(SyncErrorKind.UNAUTHORIZED, (unauth as SyncApiResult.Failure).kind)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun liveJamSession_estimatesExpectedPositionAcrossSpeedPauseAndDurationBounds() {
        val track = SyncJamTrack(
            title = "Midnight City",
            artist = "M83",
            durationMs = 240_000L
        )
        val playing = SyncJamSession(
            roomId = "room1",
            hostDeviceId = "host1",
            hostDeviceName = "Pixel",
            track = track,
            isPlaying = true,
            positionMs = 30_000L,
            playbackSpeed = 1.0f,
            serverTimeMs = 1_000_000L,
            rev = 1L
        )

        // 4 seconds later at 1.0x -> 34_000ms
        assertEquals(34_000L, playing.expectedPositionMs(1_004_000L))
        // Speed 1.5x over 4 seconds -> 36_000ms
        assertEquals(36_000L, playing.copy(playbackSpeed = 1.5f).expectedPositionMs(1_004_000L))
        // Clamps to track duration
        assertEquals(240_000L, playing.expectedPositionMs(1_500_000L))
        // Paused session holds exact host position regardless of elapsed server time
        assertEquals(30_000L, playing.copy(isPlaying = false).expectedPositionMs(1_050_000L))
        // Active check respects maxAgeMs
        assertTrue(playing.isActive(1_060_000L))
        assertFalse(playing.isActive(1_000_000L + 60L * 60L * 1000L))
    }

    private fun fakeTrack(id: String, title: String, artist: String): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        durationMs = 200_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "content://media/external/audio/media/$id",
        folder = "Music"
    )
}
