package com.yasinjahantigh.logarhythm.domain.sync

import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedCoreSyncTest {

    @Test
    fun `SyncApiClient resolves Windows platform and custom worker URL`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """
                    {
                      "roomId": "abcdef1234567890",
                      "roomSecret": "secret-token-value-1234",
                      "pairCode": "K7M9-P4X2",
                      "pairCodeExpiresAtMs": 9999999999999,
                      "serverTimeMs": 1700000000000,
                      "room": {
                        "roomId": "abcdef1234567890",
                        "createdAtMs": 1700000000000,
                        "updatedAtMs": 1700000000000,
                        "devices": []
                      }
                    }
                    """.trimIndent()
                )
            )
            val api = SyncApiClient(
                baseClient = OkHttpClient(),
                platform = SyncPlatform.WINDOWS,
                defaultAppVersion = "2.2.0",
                defaultHitEndpoint = "https://logarhythm-installs.yasinjahantigh.workers.dev/hit"
            )
            assertEquals(
                "https://logarhythm-installs.yasinjahantigh.workers.dev",
                api.resolveBaseUrl(null)
            )
            val res = api.createRoom(
                baseUrl = server.url("/").toString().trimEnd('/'),
                deviceId = "win-dev-1",
                deviceName = "My Windows PC",
                appVersion = "2.2.0"
            )
            assertTrue(res is SyncApiResult.Success)
            val recorded = server.takeRequest()
            val sentBody = recorded.body.readUtf8()
            assertTrue(sentBody.contains("\"platform\":\"windows\""))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `SyncTrackMatcher and TrackKeyNormalizer match Persian half-spaces and artists`() {
        val owned = listOf(
            Track(
                id = "desktop:1",
                title = "گل یخ",
                artist = "کورش یغمایی",
                album = "آلبوم",
                durationMs = 240_000L,
                artworkUri = null,
                sourceType = SourceType.LOCAL,
                uri = "file:///music/gole_yakh.mp3"
            )
        )
        val index = SyncTrackMatcher.buildIndex(owned)
        val matched = index.match(artist = "کورش یغمایی", title = "گل\u200Cیخ")
        assertTrue(matched.isOwned)
        assertEquals("desktop:1", matched.localTrackId)
    }
}
