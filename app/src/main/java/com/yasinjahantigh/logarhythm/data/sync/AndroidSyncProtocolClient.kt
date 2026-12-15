package com.yasinjahantigh.logarhythm.data.sync

import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncErrorKind
import com.yasinjahantigh.logarhythm.domain.sync.SyncProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidSyncProtocolClient @Inject constructor(
    baseClient: OkHttpClient
) {
    private val client = baseClient.newBuilder().build()

    suspend fun acknowledgeCommand(
        baseUrl: String,
        roomSecret: String,
        acknowledgement: SyncCommandAckRequest
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/sync/command/ack")
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $roomSecret")
            .post(
                SyncProtocolJsonCodec.encode(acknowledgement)
                    .put("protocolVersion", SyncProtocol.PROTOCOL_VERSION)
                    .put(
                        "capabilities",
                        org.json.JSONArray(listOf(SyncProtocol.CAPABILITY_COMMAND_ACK))
                    )
                    .toString()
                    .toRequestBody(JSON_MEDIA_TYPE)
            )
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    SyncApiResult.Success(Unit)
                } else {
                    val kind = when (response.code) {
                        401, 403 -> SyncErrorKind.UNAUTHORIZED
                        404 -> SyncErrorKind.ENDPOINT_NOT_DEPLOYED
                        in 400..499 -> SyncErrorKind.INVALID_INPUT
                        else -> SyncErrorKind.SERVER_ERROR
                    }
                    SyncApiResult.Failure(kind, response.body?.string()?.take(500))
                }
            }
        } catch (error: IOException) {
            SyncApiResult.Failure(SyncErrorKind.NETWORK, error.message)
        }

    }

    suspend fun acknowledgeCursor(
        baseUrl: String,
        roomSecret: String,
        roomId: String,
        deviceId: String,
        cursor: Long
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        val requestBody = JSONObject()
            .put("roomId", roomId)
            .put("deviceId", deviceId)
            .put("cursor", cursor)
            .put("protocolVersion", SyncProtocol.PROTOCOL_VERSION)
            .put(
                "capabilities",
                org.json.JSONArray(
                    listOf(SyncProtocol.CAPABILITY_ROOM_CURSOR, SyncProtocol.CAPABILITY_TOMBSTONES)
                )
            )
            .toString()
            .toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/sync/cursor/ack")
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $roomSecret")
            .post(requestBody)
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    SyncApiResult.Success(Unit)
                } else {
                    responseFailure(response.code, response.body?.string())
                }
            }
        } catch (error: IOException) {
            SyncApiResult.Failure(SyncErrorKind.NETWORK, error.message)
        }
    }

    private fun responseFailure(code: Int, detail: String?): SyncApiResult.Failure {
        val kind = when (code) {
            401, 403 -> SyncErrorKind.UNAUTHORIZED
            404 -> SyncErrorKind.ENDPOINT_NOT_DEPLOYED
            in 400..499 -> SyncErrorKind.INVALID_INPUT
            else -> SyncErrorKind.SERVER_ERROR
        }
        return SyncApiResult.Failure(kind, detail?.take(500))
    }

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
