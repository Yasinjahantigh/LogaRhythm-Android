package com.yasinjahantigh.logarhythm.data.sync

import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckOutcome
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckRequest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking

class AndroidSyncProtocolClientTest {

    @Test
    fun commandAckAdvertisesOnlyCommandAckCapability() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200))
        server.start()
        try {
            val client = AndroidSyncProtocolClient(OkHttpClient())
            val result = client.acknowledgeCommand(
                baseUrl = server.url("/").toString(),
                roomSecret = "secret",
                acknowledgement = SyncCommandAckRequest(
                    roomId = "room-1",
                    commandId = "command-7",
                    targetDeviceId = "android-1",
                    outcome = SyncCommandAckOutcome.ACCEPTED
                )
            )
            val request = server.takeRequest()
            val body = JSONObject(request.body.readUtf8())

            assertTrue(result is SyncApiResult.Success)
            assertEquals("/sync/command/ack", request.path)
            val capabilities = body.getJSONArray("capabilities")
            assertEquals(1, capabilities.length())
            assertEquals("sync_command_ack_v1", capabilities.getString(0))
            assertEquals(1, body.getInt("protocolVersion"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun commandAckPostsStableCommandIdentityAndOutcome() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200))
        server.start()
        try {
            val client = AndroidSyncProtocolClient(OkHttpClient())
            val result = client.acknowledgeCommand(
                baseUrl = server.url("/").toString(),
                roomSecret = "secret",
                acknowledgement = SyncCommandAckRequest(
                    roomId = "room-1",
                    commandId = "command-7",
                    targetDeviceId = "android-1",
                    outcome = SyncCommandAckOutcome.ACCEPTED
                )
            )
            val request = server.takeRequest()
            val body = JSONObject(request.body.readUtf8())

            assertTrue(result is SyncApiResult.Success)
            assertEquals("/sync/command/ack", request.path)
            assertEquals("command-7", body.getString("commandId"))
            assertEquals("accepted", body.getString("outcome"))
            assertEquals(1, body.getInt("protocolVersion"))
            assertTrue(body.has("capabilities"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun cursorAckPostsDeviceAndDurableCursor() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200))
        server.start()
        try {
            val client = AndroidSyncProtocolClient(OkHttpClient())
            val result = client.acknowledgeCursor(
                baseUrl = server.url("/").toString(),
                roomSecret = "secret",
                roomId = "room-1",
                deviceId = "android-1",
                cursor = 55L
            )
            val request = server.takeRequest()
            val body = JSONObject(request.body.readUtf8())

            assertTrue(result is SyncApiResult.Success)
            assertEquals("/sync/cursor/ack", request.path)
            assertEquals("android-1", body.getString("deviceId"))
            assertEquals(55L, body.getLong("cursor"))
            assertEquals(1, body.getInt("protocolVersion"))
            val capabilities = body.getJSONArray("capabilities")
            assertEquals(2, capabilities.length())
            assertEquals("sync_cursor_v1", capabilities.getString(0))
            assertEquals("sync_tombstones_v1", capabilities.getString(1))
        } finally {
            server.shutdown()
        }
    }
}
