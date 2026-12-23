package com.yasinjahantigh.logarhythm.data.sync

import com.yasinjahantigh.logarhythm.domain.sync.CrowdsourcedLyricsEntry
import com.yasinjahantigh.logarhythm.domain.sync.LyricsRequestResult
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityPercentiles
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrapped
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrappedArtist
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrappedTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountDelta
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountDevice
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountProfileDetails
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountSummary
import com.yasinjahantigh.logarhythm.domain.sync.SyncQuickLoginCode
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncCursorAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncErrorKind
import com.yasinjahantigh.logarhythm.domain.sync.SyncIncrementalPullResponse
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningHistoryEntry
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPairingPayload
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlayEventDto
import com.yasinjahantigh.logarhythm.domain.sync.SyncProtocol
import com.yasinjahantigh.logarhythm.domain.sync.SyncRemoteCommand
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncTombstone
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackTagRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedPlaylistRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed class SyncApiResult<out T> {
    data class Success<T>(val data: T) : SyncApiResult<T>()
    data class Failure(val kind: SyncErrorKind, val detail: String? = null) : SyncApiResult<Nothing>()
}

data class SyncCreateResponse(
    val roomId: String,
    val roomSecret: String,
    val pairCode: String,
    val pairCodeExpiresAtMs: Long,
    val serverTimeMs: Long,
    val room: SyncRoomSnapshot
)

data class SyncJoinResponse(
    val roomId: String,
    val roomSecret: String,
    val serverTimeMs: Long,
    val room: SyncRoomSnapshot
)

data class SyncInviteResponse(
    val roomId: String,
    val pairCode: String,
    val pairCodeExpiresAtMs: Long,
    val serverTimeMs: Long
)

data class SyncSnapshotResponse(
    val serverTimeMs: Long,
    val room: SyncRoomSnapshot,
    val pendingCommands: List<SyncRemoteCommand> = emptyList(),
    val incrementalPull: SyncIncrementalPullResponse? = null
) {
    val nextCursor: Long? get() = incrementalPull?.nextCursor
    val tombstones: List<SyncTombstone> get() = incrementalPull?.tombstones.orEmpty()
    val fullSnapshotRequired: Boolean get() = incrementalPull?.fullSnapshotRequired ?: false
}

data class SyncJamResponse(
    val serverTimeMs: Long,
    /** Estimated (serverTimeMs - localClientTimeMs) using request midpoint to cancel RTT skew. */
    val clockOffsetMs: Long,
    val jam: SyncJamSession?
)

/**
 * REST client for the cross-platform LogaRhythm Sync endpoints hosted on the existing
 * Cloudflare Worker (`POST /sync/pair`, `POST /sync/push`, `GET /sync/pull`).
 */
@Singleton
class SyncApiClient @Inject constructor(
    baseClient: OkHttpClient,
    private val platform: SyncPlatform,
    private val defaultAppVersion: String,
    private val defaultHitEndpoint: String
) {
    constructor(baseClient: OkHttpClient) : this(
        baseClient = baseClient,
        platform = SyncPlatform.ANDROID,
        defaultAppVersion = "2.2.0",
        defaultHitEndpoint = DEFAULT_HIT_ENDPOINT
    )

    private val client: OkHttpClient = baseClient.newBuilder()
        .callTimeout(15, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun resolveBaseUrl(customBaseUrl: String?): String {
        val custom = customBaseUrl?.trim()?.trimEnd('/')
        if (!custom.isNullOrBlank() && custom.startsWith("https://")) {
            return custom
        }
        val configured = defaultHitEndpoint.trim().ifBlank { DEFAULT_HIT_ENDPOINT }
        return configured.replace(Regex("""/hit/?$"""), "").trimEnd('/')
    }

    suspend fun createRoom(
        baseUrl: String,
        deviceId: String,
        deviceName: String,
        appVersion: String
    ): SyncApiResult<SyncCreateResponse> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("action", "create")
            put("deviceId", deviceId)
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
            put("appVersion", appVersion.take(24))
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/pair")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val roomId = json.optString("roomId").trim()
            val roomSecret = json.optString("roomSecret").trim()
            val pairCode = json.optString("pairCode").trim()
            val roomObj = json.optJSONObject("room")
            if (roomId.isBlank() || roomSecret.isBlank() || roomObj == null) {
                return@executeJsonRequest null
            }
            SyncCreateResponse(
                roomId = roomId,
                roomSecret = roomSecret,
                pairCode = pairCode,
                pairCodeExpiresAtMs = json.optLong("pairCodeExpiresAtMs", 0L),
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
                room = parseRoom(roomObj)
            )
        }
    }

    suspend fun joinRoom(
        baseUrl: String,
        payload: SyncPairingPayload,
        deviceId: String,
        deviceName: String,
        appVersion: String
    ): SyncApiResult<SyncJoinResponse> = withContext(Dispatchers.IO) {
        if (!payload.isValid) {
            return@withContext SyncApiResult.Failure(SyncErrorKind.INVALID_INPUT)
        }
        val body = JSONObject().apply {
            put("action", "join")
            put("deviceId", deviceId)
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
            put("appVersion", appVersion.take(24))
            if (!payload.code.isNullOrBlank()) {
                put("pairCode", payload.code)
            } else {
                put("roomId", payload.roomId)
                put("roomSecret", payload.token)
            }
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/pair")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val roomId = json.optString("roomId").trim()
            val roomSecret = json.optString("roomSecret").trim()
            val roomObj = json.optJSONObject("room")
            if (roomId.isBlank() || roomSecret.isBlank() || roomObj == null) {
                return@executeJsonRequest null
            }
            SyncJoinResponse(
                roomId = roomId,
                roomSecret = roomSecret,
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
                room = parseRoom(roomObj)
            )
        }
    }

    suspend fun requestInviteCode(
        baseUrl: String,
        roomId: String,
        roomSecret: String
    ): SyncApiResult<SyncInviteResponse> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("action", "invite")
            put("roomId", roomId)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/pair")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val code = json.optString("pairCode").trim()
            if (code.isBlank()) return@executeJsonRequest null
            SyncInviteResponse(
                roomId = json.optString("roomId").ifBlank { roomId },
                pairCode = code,
                pairCodeExpiresAtMs = json.optLong("pairCodeExpiresAtMs", 0L),
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis())
            )
        }
    }

    suspend fun leaveRoom(
        baseUrl: String,
        roomId: String,
        roomSecret: String,
        deviceId: String
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("action", "leave")
            put("roomId", roomId)
            put("deviceId", deviceId)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/pair")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { Unit }
    }

    suspend fun push(
        baseUrl: String,
        roomId: String,
        roomSecret: String,
        deviceId: String,
        deviceName: String,
        appVersion: String,
        listeningState: SyncListeningState? = null,
        clearListeningState: Boolean = false,
        recentHistory: List<SyncListeningHistoryEntry>? = null,
        playEvents: List<SyncPlayEventDto>? = null,
        tracks: List<SyncedTrackRef>? = null,
        playlists: List<SyncedPlaylistRef>? = null,
        favorites: List<SyncedTrackRef>? = null,
        protocolVersion: Int? = null,
        capabilities: List<String> = emptyList(),
        playlistSnapshotComplete: Boolean? = null
    ): SyncApiResult<SyncSnapshotResponse> = withContext(Dispatchers.IO) {
        val requestBody = streamingJsonBody {
            obj {
                field("roomId", roomId)
                field("deviceId", deviceId)
                field("deviceName", deviceName.take(48))
                field("platform", platform.raw)
                field("appVersion", appVersion.take(24))
                if (protocolVersion != null) {
                    fieldInt("protocolVersion", protocolVersion)
                }
                if (capabilities.isNotEmpty()) {
                    field("capabilities", capabilities.joinToString(","))
                }
                if (playlistSnapshotComplete != null) {
                    fieldBool("playlistSnapshotComplete", playlistSnapshotComplete)
                }
                if (clearListeningState) {
                    fieldBool("clearListeningState", true)
                } else if (listeningState != null) {
                    key("listeningState")
                    writeListeningState(listeningState)
                }
                if (recentHistory != null) {
                    key("recentHistory")
                    writeHistoryEntries(recentHistory)
                }
                if (playEvents != null) {
                    key("playEvents")
                    writePlayEvents(playEvents)
                }
                if (tracks != null) {
                    key("tracks")
                    writeTrackRefs(tracks)
                }
                if (playlists != null) {
                    key("playlists")
                    writePlaylists(playlists)
                }
                if (favorites != null) {
                    key("favorites")
                    writeTrackRefs(favorites)
                }
            }
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/push")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(requestBody)
                .build(),
            isPairEndpoint = false
        ) { json ->
            val roomObj = json.optJSONObject("room") ?: return@executeJsonRequest null
            SyncSnapshotResponse(
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
                room = parseRoom(roomObj),
                pendingCommands = parseCommands(json.optJSONArray("pendingCommands")),
                // Push responses are never deltas: the server includes cursor/tombstone
                // bookkeeping in negotiated push responses, which must not be consumed
                // as an incremental pull.
                incrementalPull = null
            )
        }
    }

    suspend fun pull(
        baseUrl: String,
        roomId: String,
        roomSecret: String,
        deviceId: String? = null,
        protocolVersion: Int? = null,
        capabilities: List<String> = emptyList(),
        afterCursor: Long? = null
    ): SyncApiResult<SyncSnapshotResponse> = withContext(Dispatchers.IO) {
        require(afterCursor == null || afterCursor in 0..SyncProtocol.MAX_SAFE_INTEGER)
        val query = buildList {
            add("room=${URLEncoder.encode(roomId, "UTF-8")}")
            deviceId?.takeIf { it.isNotBlank() }?.let {
                add("deviceId=${URLEncoder.encode(it, "UTF-8")}")
            }
            protocolVersion?.let { add("protocolVersion=$it") }
            capabilities.takeIf { it.isNotEmpty() }?.let {
                add("capabilities=${URLEncoder.encode(it.joinToString(","), "UTF-8")}")
            }
            afterCursor?.let { add("afterCursor=$it") }
        }.joinToString("&")
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/pull?$query")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .get()
                .build(),
            isPairEndpoint = false
        ) { json ->
            val roomObj = json.optJSONObject("room") ?: return@executeJsonRequest null
            val incrementalPull = parseIncrementalPull(json)
            if (protocolVersion != null && incrementalPull == null) return@executeJsonRequest null
            SyncSnapshotResponse(
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
                room = parseRoom(roomObj),
                pendingCommands = parseCommands(json.optJSONArray("pendingCommands")),
                incrementalPull = incrementalPull
            )
        }
    }

    suspend fun sendRemoteCommand(
        baseUrl: String,
        roomId: String,
        roomSecret: String,
        fromDeviceId: String,
        fromDeviceName: String,
        targetDeviceId: String,
        command: String,
        positionMs: Long = 0L,
        track: SyncJamTrack? = null,
        commandId: String = UUID.randomUUID().toString()
    ): SyncApiResult<String> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("roomId", roomId)
            put("fromDeviceId", fromDeviceId)
            put("fromDeviceName", fromDeviceName.take(48))
            put("targetDeviceId", targetDeviceId)
            put("command", command)
            put("positionMs", positionMs.coerceAtLeast(0L))
            put("commandId", commandId)
            put("protocolVersion", SyncProtocol.PROTOCOL_VERSION)
            put("capabilities", JSONArray(listOf(SyncProtocol.CAPABILITY_COMMAND_ACK)))
            if (track != null) {
                put("track", JSONObject().apply {
                    put("title", track.title.take(120))
                    put("artist", track.artist.take(120))
                    put("album", track.album.take(120))
                    put("durationMs", track.durationMs.coerceAtLeast(0L))
                    if (track.artworkUrl.startsWith("https://")) {
                        put("artworkUrl", track.artworkUrl.take(400))
                    }
                })
            }
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/command")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { json ->
            json?.optString("commandId")?.takeIf { it.isNotBlank() } ?: commandId
        }
    }

    suspend fun acknowledgeRemoteCommand(
        baseUrl: String,
        roomSecret: String,
        acknowledgment: SyncCommandAckRequest
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/command/ack")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(SyncProtocolJsonCodec.encode(acknowledgment).toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false,
            allowEmptySuccessResponse = true
        ) { Unit }
    }

    suspend fun acknowledgeSyncCursor(
        baseUrl: String,
        roomSecret: String,
        acknowledgment: SyncCursorAckRequest
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        require(acknowledgment.cursor in 0..SyncProtocol.MAX_SAFE_INTEGER)
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/cursor/ack")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(SyncProtocolJsonCodec.encode(acknowledgment).toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false,
            allowEmptySuccessResponse = true
        ) { Unit }
    }

    suspend fun pushJam(
        baseUrl: String,
        roomId: String,
        roomSecret: String,
        deviceId: String,
        deviceName: String,
        action: String,
        track: SyncJamTrack? = null,
        queue: List<SyncJamTrack>? = null,
        queueIndex: Int? = null,
        queueOffset: Int = 0,
        isPlaying: Boolean = false,
        positionMs: Long = 0L,
        playbackSpeed: Float = 1.0f,
        appVersion: String = defaultAppVersion
    ): SyncApiResult<SyncJamResponse> = withContext(Dispatchers.IO) {
        val requestBody = streamingJsonBody {
            obj {
                field("roomId", roomId)
                field("deviceId", deviceId)
                field("deviceName", deviceName.take(48))
                field("platform", platform.raw)
                field("appVersion", appVersion.take(24))
                field("action", action)
                if (track != null) {
                    key("track")
                    obj {
                        field("title", track.title.take(120))
                        field("artist", track.artist.take(120))
                        field("album", track.album.take(120))
                        fieldLong("durationMs", track.durationMs.coerceAtLeast(0L))
                        if (track.artworkUrl.startsWith("https://")) {
                            field("artworkUrl", track.artworkUrl.take(400))
                        }
                    }
                    fieldBool("isPlaying", isPlaying)
                    fieldLong("positionMs", positionMs.coerceAtLeast(0L))
                    key("playbackSpeed")
                    writeRawNumber(playbackSpeed.coerceIn(0.5f, 2.0f).toDouble().toString())
                }
                if (queue != null) {
                    key("queue")
                    writeJamTracks(queue.take(40))
                }
                if (queueIndex != null) {
                    fieldInt("queueIndex", queueIndex.coerceAtLeast(0))
                    fieldInt("queueOffset", queueOffset.coerceAtLeast(0))
                }
            }
        }
        val t0 = System.currentTimeMillis()
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/jam")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(requestBody)
                .build(),
            isPairEndpoint = false
        ) { json ->
            val t1 = System.currentTimeMillis()
            val midpoint = t0 + (t1 - t0) / 2L
            val serverTime = json.optLong("serverTimeMs", midpoint)
            SyncJamResponse(
                serverTimeMs = serverTime,
                clockOffsetMs = serverTime - midpoint,
                jam = json.optJSONObject("jam")?.let(::parseJam)
            )
        }
    }

    suspend fun pullJam(
        baseUrl: String,
        roomId: String,
        roomSecret: String
    ): SyncApiResult<SyncJamResponse> = withContext(Dispatchers.IO) {
        val encodedRoom = URLEncoder.encode(roomId, "UTF-8")
        val t0 = System.currentTimeMillis()
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/jam?room=$encodedRoom")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .get()
                .build(),
            isPairEndpoint = false
        ) { json ->
            val t1 = System.currentTimeMillis()
            val midpoint = t0 + (t1 - t0) / 2L
            val serverTime = json.optLong("serverTimeMs", midpoint)
            SyncJamResponse(
                serverTimeMs = serverTime,
                clockOffsetMs = serverTime - midpoint,
                jam = json.optJSONObject("jam")?.let(::parseJam)
            )
        }
    }

    private fun <T> executeJsonRequest(
        request: Request,
        isPairEndpoint: Boolean,
        allowEmptySuccessResponse: Boolean = false,
        parser: (JSONObject) -> T?
    ): SyncApiResult<T> {
        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val json = if (allowEmptySuccessResponse && response.isSuccessful && rawBody.isBlank()) {
                    JSONObject()
                } else {
                    runCatching { JSONObject(rawBody) }.getOrNull()
                }
                if (!response.isSuccessful) {
                    val errText = json?.optString("error").orEmpty().ifBlank { rawBody.take(120) }
                    return SyncApiResult.Failure(
                        kind = classifyHttpError(response.code, errText, isPairEndpoint),
                        detail = errText.ifBlank { "HTTP ${response.code}" }
                    )
                }
                val parsed = json?.let(parser)
                if (parsed == null) {
                    SyncApiResult.Failure(SyncErrorKind.SERVER_ERROR, "Malformed sync response")
                } else {
                    SyncApiResult.Success(parsed)
                }
            }
        } catch (e: IOException) {
            SyncApiResult.Failure(SyncErrorKind.NETWORK, e.message)
        } catch (e: Exception) {
            SyncApiResult.Failure(SyncErrorKind.SERVER_ERROR, e.message)
        }
    }

    private fun classifyHttpError(code: Int, errorBody: String, isPairEndpoint: Boolean): SyncErrorKind {
        val lower = errorBody.lowercase()
        return when (code) {
            401, 403 -> SyncErrorKind.UNAUTHORIZED
            409 -> when {
                lower.contains("revision") -> SyncErrorKind.REVISION_CONFLICT
                else -> SyncErrorKind.ROOM_FULL
            }
            410 -> SyncErrorKind.ENTITY_DELETED
            400 -> SyncErrorKind.INVALID_INPUT
            404 -> when {
                lower.contains("pair code") || lower.contains("expired") -> SyncErrorKind.INVALID_CODE
                lower.contains("room not found") -> SyncErrorKind.UNAUTHORIZED
                isPairEndpoint || lower == "not found" || lower.isBlank() -> SyncErrorKind.ENDPOINT_NOT_DEPLOYED
                else -> SyncErrorKind.ENDPOINT_NOT_DEPLOYED
            }
            else -> SyncErrorKind.SERVER_ERROR
        }
    }

    private fun streamingJsonBody(block: StreamingJsonWriter.() -> Unit): RequestBody =
        object : RequestBody() {
            override fun contentType(): MediaType = JSON_MEDIA_TYPE
            override fun writeTo(sink: BufferedSink) {
                val writer = StreamingJsonWriter(sink)
                writer.block()
            }
        }

    private class StreamingJsonWriter(private val sink: BufferedSink) {
        private var needComma = false

        fun obj(block: () -> Unit) {
            sink.writeByte('{'.code)
            needComma = false
            block()
            sink.writeByte('}'.code)
            // An object is a complete value; the next sibling key needs a comma.
            needComma = true
        }

        fun arr(block: () -> Unit) {
            sink.writeByte('['.code)
            needComma = false
            block()
            sink.writeByte(']'.code)
            // An array is a complete value too; without this the next key produced invalid JSON.
            needComma = true
        }

        fun nextElement() {
            if (needComma) sink.writeByte(','.code)
            needComma = true
        }

        fun key(name: String) {
            nextElement()
            writeQuoted(name)
            sink.writeByte(':'.code)
            needComma = false
        }

        fun field(name: String, value: String) {
            key(name)
            writeQuoted(value)
            needComma = true
        }

        fun fieldLong(name: String, value: Long) {
            key(name)
            sink.writeUtf8(value.toString())
            needComma = true
        }

        fun fieldInt(name: String, value: Int) {
            key(name)
            sink.writeUtf8(value.toString())
            needComma = true
        }

        fun fieldBool(name: String, value: Boolean) {
            key(name)
            sink.writeUtf8(if (value) "true" else "false")
            needComma = true
        }

        fun writeRawNumber(raw: String) {
            sink.writeUtf8(raw)
            needComma = true
        }

        fun writeQuoted(s: String) {
            sink.writeByte('"'.code)
            var start = 0
            for (i in 0 until s.length) {
                val ch = s[i]
                val esc = when (ch) {
                    '"' -> "\\\""
                    '\\' -> "\\\\"
                    '\b' -> "\\b"
                    '\u000C' -> "\\f"
                    '\n' -> "\\n"
                    '\r' -> "\\r"
                    '\t' -> "\\t"
                    else -> if (ch.code < 0x20) String.format("\\u%04x", ch.code) else null
                }
                if (esc != null) {
                    if (i > start) sink.writeUtf8(s, start, i)
                    sink.writeUtf8(esc)
                    start = i + 1
                }
            }
            if (start < s.length) sink.writeUtf8(s, start, s.length)
            sink.writeByte('"'.code)
        }
    }

    private fun StreamingJsonWriter.writeListeningState(state: SyncListeningState) = obj {
        field("title", state.title.take(120))
        field("artist", state.artist.take(120))
        field("album", state.album.take(120))
        fieldLong("durationMs", state.durationMs.coerceAtLeast(0L))
        fieldLong("positionMs", state.positionMs.coerceAtLeast(0L))
        fieldBool("isPlaying", state.isPlaying)
        fieldLong("updatedAtMs", state.updatedAtMs)
        if (state.artworkUrl.startsWith("https://")) {
            field("artworkUrl", state.artworkUrl.take(400))
        }
        if (state.queue.isNotEmpty()) {
            key("queue")
            writeJamTracks(state.queue.take(40))
            fieldInt("queueIndex", state.queueIndex.coerceAtLeast(0))
            if (state.queueOffset > 0) {
                fieldInt("queueOffset", state.queueOffset)
            }
        }
    }

    private fun StreamingJsonWriter.writeJamTracks(tracks: List<SyncJamTrack>) = arr {
        for (t in tracks) {
            nextElement()
            obj {
                field("title", t.title.take(120))
                field("artist", t.artist.take(120))
                field("album", t.album.take(120))
                fieldLong("durationMs", t.durationMs.coerceAtLeast(0L))
                if (t.artworkUrl.startsWith("https://")) {
                    field("artworkUrl", t.artworkUrl.take(400))
                }
            }
        }
    }

    private fun StreamingJsonWriter.writePlayEvents(events: List<SyncPlayEventDto>) = arr {
        val limit = minOf(events.size, 1000)
        for (i in 0 until limit) {
            val e = events[i]
            nextElement()
            obj {
                field("sourceDeviceId", e.sourceDeviceId.take(80))
                field("title", e.title.take(120))
                field("artist", e.artist.take(120))
                field("album", e.album.take(120))
                fieldLong("durationMs", e.durationMs.coerceAtLeast(0L))
                fieldLong("timestamp", e.timestamp)
                fieldLong("listenedMs", e.listenedMs.coerceAtLeast(0L))
                if (e.skipped) fieldBool("skipped", true)
            }
        }
    }

    private fun StreamingJsonWriter.writeTrackRefs(tracks: List<SyncedTrackRef>) = arr {
        for (t in tracks) {
            nextElement()
            obj {
                field("title", t.title.take(120))
                field("artist", t.artist.take(120))
                if (t.album.isNotBlank()) field("album", t.album.take(120))
                if (t.durationMs > 0L) fieldLong("durationMs", t.durationMs)
                if (t.isFavorite) fieldBool("isFavorite", true)
                if (t.mood.isNotBlank()) field("mood", t.mood.take(40))
                if (t.vibe.isNotBlank()) field("vibe", t.vibe.take(40))
                if (!t.entityId.isNullOrBlank()) field("entityId", t.entityId)
                t.revision?.let { fieldLong("revision", it) }
            }
        }
    }

    private fun StreamingJsonWriter.writeHistoryEntries(entries: List<SyncListeningHistoryEntry>) = arr {
        val limit = minOf(entries.size, 30)
        for (i in 0 until limit) {
            val h = entries[i]
            nextElement()
            obj {
                field("title", h.title.take(120))
                field("artist", h.artist.take(120))
                field("album", h.album.take(120))
                fieldLong("durationMs", h.durationMs.coerceAtLeast(0L))
                fieldLong("positionMs", h.positionMs.coerceAtLeast(0L))
                fieldLong("playedAtMs", h.playedAtMs)
                if (h.artworkUrl.startsWith("https://")) field("artworkUrl", h.artworkUrl.take(400))
            }
        }
    }

    private fun StreamingJsonWriter.writePlaylists(playlists: List<SyncedPlaylistRef>) = arr {
        for (pl in playlists) {
            nextElement()
            obj {
                field("name", pl.name.take(80))
                if (!pl.entityId.isNullOrBlank()) field("entityId", pl.entityId)
                pl.revision?.let { fieldLong("revision", it) }
                key("tracks")
                writeTrackRefs(pl.tracks)
            }
        }
    }

    private fun parseRoom(obj: JSONObject): SyncRoomSnapshot {
        val devicesArr = obj.optJSONArray("devices")
        val devices = if (devicesArr == null) emptyList() else ArrayList<SyncDeviceSnapshot>(devicesArr.length()).apply {
            for (i in 0 until devicesArr.length()) {
                devicesArr.optJSONObject(i)?.let(::parseDevice)?.let(::add)
            }
        }
        return SyncRoomSnapshot(
            roomId = obj.optString("roomId"),
            createdAtMs = obj.optLong("createdAtMs", 0L),
            updatedAtMs = obj.optLong("updatedAtMs", 0L),
            devices = devices
        )
    }

    private fun parseDevice(obj: JSONObject): SyncDeviceSnapshot? {
        val deviceId = obj.optString("deviceId").trim()
        if (deviceId.isBlank()) return null
        val lsObj = obj.optJSONObject("listeningState")
        return SyncDeviceSnapshot(
            deviceId = deviceId,
            deviceName = obj.optString("deviceName").ifBlank { "LogaRhythm Device" },
            platform = SyncPlatform.fromRaw(obj.optString("platform")),
            appVersion = obj.optString("appVersion"),
            joinedAtMs = obj.optLong("joinedAtMs", 0L),
            lastSeenAtMs = obj.optLong("lastSeenAtMs", 0L),
            listeningState = lsObj?.let(::parseListeningState),
            recentHistory = parseHistoryEntries(obj.optJSONArray("recentHistory")),
            playEvents = parsePlayEvents(obj.optJSONArray("playEvents"), deviceId),
            tracks = parseTrackRefs(obj.optJSONArray("tracks")),
            playlists = parsePlaylists(obj.optJSONArray("playlists")),
            favorites = parseTrackRefs(obj.optJSONArray("favorites"))
        )
    }

    private fun parseHistoryEntries(arr: JSONArray?): List<SyncListeningHistoryEntry> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<SyncListeningHistoryEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue
            out += SyncListeningHistoryEntry(
                title = title,
                artist = obj.optString("artist").trim(),
                album = obj.optString("album").trim(),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                playedAtMs = obj.optLong("playedAtMs", 0L),
                artworkUrl = obj.optString("artworkUrl").trim().takeIf { it.startsWith("https://") }.orEmpty()
            )
        }
        return out
    }

    private fun parseCommands(arr: JSONArray?): List<SyncRemoteCommand> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<SyncRemoteCommand>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("commandId").trim().ifBlank { obj.optString("id").trim() }
            val cmd = obj.optString("command").trim()
            if (id.isBlank() || cmd.isBlank()) continue
            val trackObj = obj.optJSONObject("track")
            val trackTitle = trackObj?.optString("title")?.trim().orEmpty()
            out += SyncRemoteCommand(
                commandId = id,
                fromDeviceId = obj.optString("fromDeviceId").trim(),
                fromDeviceName = obj.optString("fromDeviceName").ifBlank { "LogaRhythm Device" },
                targetDeviceId = obj.optString("targetDeviceId").trim(),
                command = cmd,
                positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                track = if (trackObj != null && trackTitle.isNotBlank()) {
                    SyncJamTrack(
                        title = trackTitle,
                        artist = trackObj.optString("artist").trim(),
                        album = trackObj.optString("album").trim(),
                        durationMs = trackObj.optLong("durationMs", 0L).coerceAtLeast(0L),
                        artworkUrl = trackObj.optString("artworkUrl").trim().takeIf { it.startsWith("https://") }.orEmpty()
                    )
                } else null,
                createdAtMs = obj.optLong("createdAtMs", 0L),
                attemptCount = obj.optInt("attemptCount", 0).coerceAtLeast(0)
            )
        }
        return out
    }

    private fun parsePlayEvents(arr: JSONArray?, fallbackDeviceId: String): List<SyncPlayEventDto> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<SyncPlayEventDto>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            val ts = obj.optLong("timestamp", 0L)
            val listened = obj.optLong("listenedMs", 0L)
            if (title.isBlank() || ts <= 0L || listened <= 0L) continue
            out += SyncPlayEventDto(
                sourceDeviceId = obj.optString("sourceDeviceId").trim().ifBlank { fallbackDeviceId },
                title = title,
                artist = obj.optString("artist").trim(),
                album = obj.optString("album").trim(),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                timestamp = ts,
                listenedMs = listened,
                skipped = obj.optBoolean("skipped", false)
            )
        }
        return out
    }

    private fun parseJamTracks(arr: JSONArray?): List<SyncJamTrack> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<SyncJamTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue
            out += SyncJamTrack(
                title = title,
                artist = obj.optString("artist").trim(),
                album = obj.optString("album").trim(),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                artworkUrl = obj.optString("artworkUrl").trim().takeIf { it.startsWith("https://") }.orEmpty()
            )
        }
        return out
    }

    private fun parseListeningState(obj: JSONObject): SyncListeningState? {
        val title = obj.optString("title").trim()
        if (title.isBlank()) return null
        return SyncListeningState(
            title = title,
            artist = obj.optString("artist").trim(),
            album = obj.optString("album").trim(),
            durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
            positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
            isPlaying = obj.optBoolean("isPlaying", false),
            updatedAtMs = obj.optLong("updatedAtMs", 0L),
            artworkUrl = obj.optString("artworkUrl").trim().takeIf { it.startsWith("https://") }.orEmpty(),
            queue = parseJamTracks(obj.optJSONArray("queue")),
            queueIndex = obj.optInt("queueIndex", 0).coerceAtLeast(0),
            queueOffset = obj.optInt("queueOffset", 0).coerceAtLeast(0)
        )
    }

    private fun parseIncrementalPull(json: JSONObject): SyncIncrementalPullResponse? =
        if (json.has("nextCursor")) SyncProtocolJsonCodec.decodeIncrementalPullResponse(json) else null

    private fun parseTrackRefs(arr: JSONArray?): List<SyncedTrackRef> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<SyncedTrackRef>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue
            out += SyncedTrackRef(
                title = title,
                artist = obj.optString("artist").trim(),
                album = obj.optString("album").trim(),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                isFavorite = obj.optBoolean("isFavorite", false),
                mood = obj.optString("mood").trim(),
                vibe = obj.optString("vibe").trim(),
                entityId = obj.optString("entityId").trim().takeIf { it.isNotBlank() },
                revision = obj.optLong("revision", -1L).takeIf { it >= 0L },
                cursor = obj.optLong("cursor", -1L).takeIf { it >= 0L }
            )
        }
        return out
    }

    private fun parsePlaylists(arr: JSONArray?): List<SyncedPlaylistRef> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<SyncedPlaylistRef>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isBlank()) continue
            out += SyncedPlaylistRef(
                name = name,
                tracks = parseTrackRefs(obj.optJSONArray("tracks")),
                entityId = obj.optString("entityId").trim().takeIf { it.isNotBlank() },
                revision = obj.optLong("revision", -1L).takeIf { it >= 0L },
                cursor = obj.optLong("cursor", -1L).takeIf { it >= 0L }
            )
        }
        return out
    }

    private fun parseJam(obj: JSONObject): SyncJamSession? {
        val trackObj = obj.optJSONObject("track") ?: return null
        val title = trackObj.optString("title").trim()
        if (title.isBlank()) return null
        val roomId = obj.optString("roomId").trim()
        val hostId = obj.optString("hostDeviceId").trim()
        if (hostId.isBlank()) return null
        return SyncJamSession(
            roomId = roomId,
            hostDeviceId = hostId,
            hostDeviceName = obj.optString("hostDeviceName").ifBlank { "LogaRhythm Device" },
            hostPlatform = SyncPlatform.fromRaw(obj.optString("hostPlatform")),
            track = SyncJamTrack(
                title = title,
                artist = trackObj.optString("artist").trim(),
                album = trackObj.optString("album").trim(),
                durationMs = trackObj.optLong("durationMs", 0L).coerceAtLeast(0L),
                artworkUrl = trackObj.optString("artworkUrl").trim().takeIf { it.startsWith("https://") }.orEmpty()
            ),
            queue = parseJamTracks(obj.optJSONArray("queue")),
            queueIndex = obj.optInt("queueIndex", 0).coerceAtLeast(0),
            queueOffset = obj.optInt("queueOffset", 0).coerceAtLeast(0),
            isPlaying = obj.optBoolean("isPlaying", false),
            positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
            playbackSpeed = obj.optDouble("playbackSpeed", 1.0).toFloat().coerceIn(0.5f, 2.0f),
            serverTimeMs = obj.optLong("serverTimeMs", System.currentTimeMillis()),
            rev = obj.optLong("rev", 0L)
        )
    }

    // ---- Offline-First / Spotify-Style Cloud Accounts (D1 + PBKDF2) --------------------------

    private fun parseAccountSession(json: JSONObject, fallbackRecoveryCode: String = ""): SyncAccountSession? {
        val accountId = json.optString("accountId").trim()
        if (accountId.isBlank()) return null
        return SyncAccountSession(
            accountId = accountId,
            recoveryCode = json.optString("recoveryCode").trim().ifBlank { fallbackRecoveryCode },
            authToken = json.optString("authToken").trim(),
            optionalEmail = json.optString("email").trim().ifBlank { json.optString("optionalEmail").trim() },
            createdAtMs = json.optLong("createdAtMs", 0L),
            username = json.optString("username").trim(),
            displayName = json.optString("displayName").trim(),
            avatarColor = json.optString("avatarColor").trim().ifBlank { "#D6B36E" },
            bio = json.optString("bio").trim(),
            hasPassword = json.optBoolean("hasPassword", false)
        )
    }

    private fun parseAccountSummary(obj: JSONObject?): SyncAccountSummary? {
        if (obj == null) return null
        return SyncAccountSummary(
            playlistsCount = obj.optInt("playlistsCount", 0),
            favoritesCount = obj.optInt("favoritesCount", 0),
            playEventsCount = obj.optInt("playEventsCount", 0),
            trackTagsCount = obj.optInt("trackTagsCount", 0),
            devicesCount = obj.optInt("devicesCount", 0)
        )
    }

    suspend fun registerAccount(
        baseUrl: String,
        username: String,
        password: String,
        displayName: String,
        avatarColor: String,
        optionalEmail: String = "",
        deviceId: String,
        deviceName: String
    ): SyncApiResult<SyncAccountSession> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("username", username.trim())
            put("password", password)
            put("displayName", displayName.trim().take(48))
            put("avatarColor", avatarColor.trim())
            put("deviceId", deviceId.take(80))
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
            if (optionalEmail.isNotBlank()) put("email", optionalEmail.trim().take(120))
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/register")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val session = parseAccountSession(json) ?: return@executeJsonRequest null
            if (session.authToken.isBlank()) null else session
        }
    }

    suspend fun loginAccount(
        baseUrl: String,
        identifier: String,
        password: String,
        deviceId: String,
        deviceName: String
    ): SyncApiResult<SyncAccountSession> = withContext(Dispatchers.IO) {
        val cleanIdent = identifier.trim()
        val body = JSONObject().apply {
            put("identifier", cleanIdent)
            if (cleanIdent.contains("@")) {
                put("email", cleanIdent.lowercase())
            }
            put("password", password)
            put("deviceId", deviceId.take(80))
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/login")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val session = parseAccountSession(json) ?: return@executeJsonRequest null
            if (session.authToken.isBlank()) null else session
        }
    }

    suspend fun fetchAccountMe(
        baseUrl: String,
        authToken: String
    ): SyncApiResult<SyncAccountProfileDetails> = withContext(Dispatchers.IO) {
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/me")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .get()
                .build(),
            isPairEndpoint = false
        ) { json ->
            val accObj = json.optJSONObject("account") ?: return@executeJsonRequest null
            val session = parseAccountSession(accObj) ?: return@executeJsonRequest null
            val summary = parseAccountSummary(json.optJSONObject("summary")) ?: SyncAccountSummary()
            val devArr = json.optJSONArray("devices")
            val devices = if (devArr == null) emptyList() else List(devArr.length()) { i ->
                val d = devArr.optJSONObject(i) ?: JSONObject()
                SyncAccountDevice(
                    id = d.optString("id"),
                    deviceId = d.optString("deviceId"),
                    deviceName = d.optString("deviceName", "Device"),
                    platform = d.optString("platform", "unknown"),
                    createdAtMs = d.optLong("createdAtMs", 0L),
                    lastSeenMs = d.optLong("lastSeenMs", 0L),
                    isCurrent = d.optBoolean("current", false)
                )
            }
            SyncAccountProfileDetails(session = session, summary = summary, devices = devices)
        }
    }

    suspend fun updateAccountProfile(
        baseUrl: String,
        authToken: String,
        displayName: String? = null,
        username: String? = null,
        avatarColor: String? = null,
        bio: String? = null,
        email: String? = null
    ): SyncApiResult<SyncAccountSession> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            if (displayName != null) put("displayName", displayName.trim().take(48))
            if (username != null) put("username", username.trim())
            if (avatarColor != null) put("avatarColor", avatarColor.trim())
            if (bio != null) put("bio", bio.trim().take(180))
            if (email != null) put("email", email.trim().take(120))
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/profile")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .patch(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { json ->
            val accObj = json.optJSONObject("account") ?: return@executeJsonRequest null
            parseAccountSession(accObj)
        }
    }

    suspend fun changeAccountPassword(
        baseUrl: String,
        authToken: String,
        newPassword: String,
        currentPassword: String? = null,
        recoveryCode: String? = null,
        revokeOtherDevices: Boolean = false
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("newPassword", newPassword)
            if (!currentPassword.isNullOrBlank()) put("currentPassword", currentPassword)
            if (!recoveryCode.isNullOrBlank()) put("recoveryCode", recoveryCode.trim().uppercase())
            put("revokeOtherDevices", revokeOtherDevices)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/password")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { Unit }
    }

    suspend fun rotateRecoveryCode(
        baseUrl: String,
        authToken: String
    ): SyncApiResult<String> = withContext(Dispatchers.IO) {
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/recovery/rotate")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { json ->
            json.optString("recoveryCode").trim().takeIf { it.isNotBlank() }
        }
    }

    suspend fun logoutAccount(
        baseUrl: String,
        authToken: String,
        allDevices: Boolean = false
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply { put("allDevices", allDevices) }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/logout")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { Unit }
    }

    suspend fun revokeAccountDevice(
        baseUrl: String,
        authToken: String,
        tokenPrefix: String
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/devices/${URLEncoder.encode(tokenPrefix, "UTF-8")}")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .delete()
                .build(),
            isPairEndpoint = false
        ) { Unit }
    }

    suspend fun startQuickLogin(
        baseUrl: String,
        authToken: String
    ): SyncApiResult<SyncQuickLoginCode> = withContext(Dispatchers.IO) {
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/quick-login/start")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { json ->
            val code = json.optString("code").trim()
            if (code.length != 6) return@executeJsonRequest null
            SyncQuickLoginCode(code = code, expiresAtMs = json.optLong("expiresAtMs", 0L))
        }
    }

    suspend fun claimQuickLogin(
        baseUrl: String,
        code: String,
        deviceId: String,
        deviceName: String
    ): SyncApiResult<SyncAccountSession> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("code", code.filter { it.isDigit() })
            put("deviceId", deviceId.take(80))
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/quick-login/claim")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val session = parseAccountSession(json) ?: return@executeJsonRequest null
            if (session.authToken.isBlank()) null else session
        }
    }

    suspend fun requestPasswordReset(
        baseUrl: String,
        identifier: String,
        contact: String = "",
        note: String = "",
        installId: String = ""
    ): SyncApiResult<Long> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("identifier", identifier.trim())
            if (contact.isNotBlank()) put("contact", contact.trim().take(120))
            if (note.isNotBlank()) put("note", note.trim().take(500))
            if (installId.isNotBlank()) put("installId", installId.trim())
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/reset-request")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            json.optLong("requestId", 0L)
        }
    }

    suspend fun completePasswordReset(
        baseUrl: String,
        identifier: String,
        resetCode: String,
        newPassword: String,
        deviceId: String,
        deviceName: String
    ): SyncApiResult<SyncAccountSession> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("identifier", identifier.trim())
            put("resetCode", resetCode.trim().uppercase())
            put("newPassword", newPassword)
            put("deviceId", deviceId.take(80))
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/reset-complete")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val session = parseAccountSession(json) ?: return@executeJsonRequest null
            if (session.authToken.isBlank()) null else session
        }
    }

    suspend fun deleteAccount(
        baseUrl: String,
        authToken: String,
        password: String? = null,
        recoveryCode: String? = null
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("confirmText", "DELETE")
            if (!password.isNullOrBlank()) put("password", password)
            if (!recoveryCode.isNullOrBlank()) put("recoveryCode", recoveryCode.trim().uppercase())
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .delete(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { Unit }
    }

    suspend fun createAccount(
        baseUrl: String,
        deviceId: String,
        deviceName: String,
        optionalEmail: String = ""
    ): SyncApiResult<SyncAccountSession> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("deviceId", deviceId.take(80))
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
            if (optionalEmail.isNotBlank()) put("email", optionalEmail.trim().take(120))
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/create")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val session = parseAccountSession(json) ?: return@executeJsonRequest null
            if (session.recoveryCode.isBlank() || session.authToken.isBlank()) return@executeJsonRequest null
            session
        }
    }

    suspend fun recoverAccount(
        baseUrl: String,
        recoveryCode: String,
        deviceId: String,
        deviceName: String
    ): SyncApiResult<SyncAccountSession> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("recoveryCode", recoveryCode.trim().uppercase())
            put("deviceId", deviceId.take(80))
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/recover")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = true
        ) { json ->
            val session = parseAccountSession(json, recoveryCode.trim().uppercase()) ?: return@executeJsonRequest null
            if (session.authToken.isBlank()) return@executeJsonRequest null
            session
        }
    }

    suspend fun syncAccountDelta(
        baseUrl: String,
        authToken: String,
        deviceId: String,
        sinceMs: Long,
        playlists: List<SyncedPlaylistRef>? = null,
        favorites: List<SyncedTrackRef>? = null,
        playEvents: List<SyncPlayEventDto>? = null,
        trackTags: List<SyncTrackTagRef>? = null,
        deletedPlaylists: List<String>? = null
    ): SyncApiResult<SyncAccountDelta> = withContext(Dispatchers.IO) {
        val requestBody = streamingJsonBody {
            obj {
                field("deviceId", deviceId.take(80))
                fieldLong("sinceMs", sinceMs.coerceAtLeast(0L))
                if (deletedPlaylists != null && deletedPlaylists.isNotEmpty()) {
                    key("deletedPlaylists")
                    arr {
                        deletedPlaylists.take(100).forEach { name ->
                            nextElement()
                            writeQuoted(name.take(80))
                        }
                    }
                }
                if (playlists != null) {
                    key("playlists")
                    writePlaylists(playlists)
                }
                if (favorites != null) {
                    key("favorites")
                    writeTrackRefs(favorites)
                }
                if (playEvents != null) {
                    key("playEvents")
                    writePlayEvents(playEvents)
                }
                if (trackTags != null) {
                    key("trackTags")
                    arr {
                        val limit = minOf(trackTags.size, 500)
                        for (i in 0 until limit) {
                            val tag = trackTags[i]
                            nextElement()
                            obj {
                                field("title", tag.title.take(120))
                                field("artist", tag.artist.take(120))
                                field("album", tag.album.take(120))
                                fieldLong("durationMs", tag.durationMs.coerceAtLeast(0L))
                                field("mood", tag.mood.take(40))
                                field("vibe", tag.vibe.take(40))
                                fieldLong("updatedAtMs", tag.updatedAtMs)
                            }
                        }
                    }
                }
            }
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/sync")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .post(requestBody)
                .build(),
            isPairEndpoint = false
        ) { json ->
            val tagsArr = json.optJSONArray("trackTags")
            val parsedTags = if (tagsArr == null || tagsArr.length() == 0) emptyList() else {
                ArrayList<SyncTrackTagRef>(tagsArr.length()).apply {
                    for (i in 0 until tagsArr.length()) {
                        val o = tagsArr.optJSONObject(i) ?: continue
                        val t = o.optString("title").trim()
                        if (t.isBlank()) continue
                        add(
                            SyncTrackTagRef(
                                title = t,
                                artist = o.optString("artist").trim(),
                                album = o.optString("album").trim(),
                                durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
                                mood = o.optString("mood").trim(),
                                vibe = o.optString("vibe").trim(),
                                updatedAtMs = o.optLong("updatedAtMs", 0L)
                            )
                        )
                    }
                }
            }
            val delPlArr = json.optJSONArray("deletedPlaylists")
            val deletedPl = if (delPlArr == null) emptyList() else List(delPlArr.length()) { delPlArr.optString(it) }.filter { it.isNotBlank() }
            val delFavArr = json.optJSONArray("deletedFavorites")
            val deletedFav = if (delFavArr == null) emptyList() else List(delFavArr.length()) { delFavArr.optString(it) }.filter { it.isNotBlank() }
            SyncAccountDelta(
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
                playlists = parsePlaylists(json.optJSONArray("playlists")),
                favorites = parseTrackRefs(json.optJSONArray("favorites")),
                playEvents = parsePlayEvents(json.optJSONArray("playEvents"), deviceId),
                trackTags = parsedTags,
                deletedPlaylists = deletedPl,
                deletedFavorites = deletedFav,
                hasMoreEvents = json.optBoolean("hasMoreEvents", false),
                summary = parseAccountSummary(json.optJSONObject("summary"))
            )
        }
    }

    // ---- Anonymous Crowdsourced Lyrics --------------------------------------------------------

    suspend fun contributeLyrics(
        baseUrl: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        lrcContent: String,
        synced: Boolean
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        if (title.isBlank() || lrcContent.isBlank()) {
            return@withContext SyncApiResult.Failure(SyncErrorKind.INVALID_INPUT, "Empty title or lyrics")
        }
        val body = JSONObject().apply {
            put("title", title.trim().take(120))
            put("artist", artist.trim().take(120))
            put("album", album.trim().take(120))
            put("durationMs", durationMs.coerceAtLeast(0L))
            put("lrcContent", lrcContent.take(32_000))
            put("synced", synced)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/lyrics/contribute")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { Unit }
    }

    suspend fun lookupCrowdsourcedLyrics(
        baseUrl: String,
        title: String,
        artist: String,
        durationMs: Long = 0L
    ): SyncApiResult<CrowdsourcedLyricsEntry?> = withContext(Dispatchers.IO) {
        val url = buildString {
            append(baseUrl.trimEnd('/'))
            append("/lyrics/lookup?title=").append(URLEncoder.encode(title.trim(), "UTF-8"))
            if (artist.isNotBlank()) append("&artist=").append(URLEncoder.encode(artist.trim(), "UTF-8"))
            if (durationMs > 0L) append("&durationMs=").append(durationMs)
        }
        executeJsonRequest(
            request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get()
                .build(),
            isPairEndpoint = false
        ) { json ->
            val lrc = json.optString("lrcContent").trim()
            if (!json.optBoolean("found", lrc.isNotBlank()) || lrc.isBlank()) {
                return@executeJsonRequest null
            }
            CrowdsourcedLyricsEntry(
                title = json.optString("title").ifBlank { title },
                artist = json.optString("artist").ifBlank { artist },
                album = json.optString("album").trim(),
                durationMs = json.optLong("durationMs", durationMs).coerceAtLeast(0L),
                lrcContent = lrc,
                synced = json.optBoolean("synced", lrc.contains('[')),
                contributorCount = json.optInt("contributorCount", 1).coerceAtLeast(1)
            )
        }
    }

    suspend fun requestLyrics(
        baseUrl: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L
    ): SyncApiResult<LyricsRequestResult> = withContext(Dispatchers.IO) {
        if (title.isBlank()) {
            return@withContext SyncApiResult.Failure(SyncErrorKind.INVALID_INPUT, "Empty title")
        }
        val body = JSONObject().apply {
            put("title", title.trim().take(120))
            put("artist", artist.trim().take(120))
            put("album", album.trim().take(120))
            put("durationMs", durationMs.coerceAtLeast(0L))
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/lyrics/request")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { json ->
            LyricsRequestResult(
                status = json.optString("status", "open"),
                requestCount = json.optInt("requestCount", 1).coerceAtLeast(0)
            )
        }
    }

    suspend fun fetchCommunityWrapped(
        baseUrl: String,
        calendar: String,
        year: Int
    ): SyncApiResult<CommunityWrapped> = withContext(Dispatchers.IO) {
        val calParam = if (calendar.equals("gregorian", ignoreCase = true)) "gregorian" else "jalali"
        val url = "${baseUrl.trimEnd('/')}/wrapped/community?calendar=$calParam&year=$year"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
        try {
            val shortClient = client.newBuilder()
                .callTimeout(6, TimeUnit.SECONDS)
                .build()
            shortClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext SyncApiResult.Failure(SyncErrorKind.SERVER_ERROR, "HTTP ${resp.code}")
                }
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val monthsArr = json.optJSONArray("monthlyMinutes")
                val monthly = List(12) { idx -> monthsArr?.optLong(idx, 0L) ?: 0L }
                val tracksArr = json.optJSONArray("topTracks")
                val tracks = if (tracksArr == null) emptyList() else List(tracksArr.length()) { i ->
                    val o = tracksArr.optJSONObject(i) ?: JSONObject()
                    CommunityWrappedTrack(
                        artist = o.optString("artist"),
                        title = o.optString("title"),
                        plays = o.optInt("plays", 0),
                        rank = o.optInt("rank", i + 1)
                    )
                }
                val artistsArr = json.optJSONArray("topArtists")
                val artists = if (artistsArr == null) emptyList() else List(artistsArr.length()) { i ->
                    val o = artistsArr.optJSONObject(i) ?: JSONObject()
                    CommunityWrappedArtist(
                        artist = o.optString("artist"),
                        plays = o.optInt("plays", 0)
                    )
                }
                val pObj = json.optJSONObject("percentiles")
                val percentiles = if (pObj != null) {
                    CommunityPercentiles(
                        p50 = pObj.optLong("p50", 0L),
                        p75 = pObj.optLong("p75", 0L),
                        p90 = pObj.optLong("p90", 0L),
                        p95 = pObj.optLong("p95", 0L),
                        p99 = pObj.optLong("p99", 0L)
                    )
                } else null
                SyncApiResult.Success(
                    CommunityWrapped(
                        calendar = json.optString("calendar", calParam),
                        year = json.optInt("year", year),
                        listeners = json.optInt("listeners", 0),
                        totalMinutes = json.optLong("totalMinutes", 0L),
                        totalPlays = json.optLong("totalPlays", 0L),
                        monthlyMinutes = monthly,
                        topTracks = tracks,
                        topArtists = artists,
                        percentiles = percentiles,
                        generatedAtMs = json.optLong("generatedAtMs", System.currentTimeMillis())
                    )
                )
            }
        } catch (e: IOException) {
            SyncApiResult.Failure(SyncErrorKind.NETWORK, e.message)
        } catch (e: Exception) {
            SyncApiResult.Failure(SyncErrorKind.SERVER_ERROR, e.message)
        }
    }

    companion object {
        const val DEFAULT_HIT_ENDPOINT = "https://logarhythm-installs.yasinjahantigh.workers.dev/hit"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
