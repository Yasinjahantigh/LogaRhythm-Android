package com.yasinjahantigh.logarhythm.data.sync

import com.yasinjahantigh.logarhythm.domain.sync.CrowdsourcedLyricsEntry
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountDelta
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncErrorKind
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningHistoryEntry
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPairingPayload
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlayEventDto
import com.yasinjahantigh.logarhythm.domain.sync.SyncRemoteCommand
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackTagRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedPlaylistRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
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
    val pendingCommands: List<SyncRemoteCommand> = emptyList()
)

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
        favorites: List<SyncedTrackRef>? = null
    ): SyncApiResult<SyncSnapshotResponse> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("roomId", roomId)
            put("deviceId", deviceId)
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
            put("appVersion", appVersion.take(24))
            if (clearListeningState) {
                put("clearListeningState", true)
            } else if (listeningState != null) {
                put("listeningState", serializeListeningState(listeningState))
            }
            if (recentHistory != null) {
                put("recentHistory", serializeHistoryEntries(recentHistory))
            }
            if (playEvents != null) {
                put("playEvents", serializePlayEvents(playEvents))
            }
            if (tracks != null) {
                put("tracks", serializeTrackRefs(tracks))
            }
            if (playlists != null) {
                put("playlists", serializePlaylists(playlists))
            }
            if (favorites != null) {
                put("favorites", serializeTrackRefs(favorites))
            }
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/push")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { json ->
            val roomObj = json.optJSONObject("room") ?: return@executeJsonRequest null
            SyncSnapshotResponse(
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
                room = parseRoom(roomObj),
                pendingCommands = parseCommands(json.optJSONArray("pendingCommands"))
            )
        }
    }

    suspend fun pull(
        baseUrl: String,
        roomId: String,
        roomSecret: String,
        deviceId: String? = null
    ): SyncApiResult<SyncSnapshotResponse> = withContext(Dispatchers.IO) {
        val encodedRoom = URLEncoder.encode(roomId, "UTF-8")
        val devQuery = deviceId?.takeIf { it.isNotBlank() }?.let {
            "&deviceId=${URLEncoder.encode(it, "UTF-8")}"
        }.orEmpty()
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/pull?room=$encodedRoom$devQuery")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .get()
                .build(),
            isPairEndpoint = false
        ) { json ->
            val roomObj = json.optJSONObject("room") ?: return@executeJsonRequest null
            SyncSnapshotResponse(
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
                room = parseRoom(roomObj),
                pendingCommands = parseCommands(json.optJSONArray("pendingCommands"))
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
        track: SyncJamTrack? = null
    ): SyncApiResult<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("roomId", roomId)
            put("fromDeviceId", fromDeviceId)
            put("fromDeviceName", fromDeviceName.take(48))
            put("targetDeviceId", targetDeviceId)
            put("command", command)
            put("positionMs", positionMs.coerceAtLeast(0L))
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
        val body = JSONObject().apply {
            put("roomId", roomId)
            put("deviceId", deviceId)
            put("deviceName", deviceName.take(48))
            put("platform", platform.raw)
            put("appVersion", appVersion.take(24))
            put("action", action)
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
                put("isPlaying", isPlaying)
                put("positionMs", positionMs.coerceAtLeast(0L))
                put("playbackSpeed", playbackSpeed.coerceIn(0.5f, 2.0f).toDouble())
            }
            if (queue != null) {
                put("queue", serializeJamTracks(queue.take(40)))
            }
            if (queueIndex != null) {
                put("queueIndex", queueIndex.coerceAtLeast(0))
                put("queueOffset", queueOffset.coerceAtLeast(0))
            }
        }
        val t0 = System.currentTimeMillis()
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/sync/jam")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $roomSecret")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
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
        parser: (JSONObject) -> T?
    ): SyncApiResult<T> {
        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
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
            409 -> SyncErrorKind.ROOM_FULL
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

    private fun serializeListeningState(state: SyncListeningState): JSONObject = JSONObject().apply {
        put("title", state.title.take(120))
        put("artist", state.artist.take(120))
        put("album", state.album.take(120))
        put("durationMs", state.durationMs.coerceAtLeast(0L))
        put("positionMs", state.positionMs.coerceAtLeast(0L))
        put("isPlaying", state.isPlaying)
        put("updatedAtMs", state.updatedAtMs)
        if (state.artworkUrl.startsWith("https://")) {
            put("artworkUrl", state.artworkUrl.take(400))
        }
        if (state.queue.isNotEmpty()) {
            put("queue", serializeJamTracks(state.queue.take(40)))
            put("queueIndex", state.queueIndex.coerceAtLeast(0))
            if (state.queueOffset > 0) {
                put("queueOffset", state.queueOffset)
            }
        }
    }

    private fun serializeJamTracks(tracks: List<SyncJamTrack>): JSONArray = JSONArray().apply {
        for (t in tracks) {
            put(JSONObject().apply {
                put("title", t.title.take(120))
                put("artist", t.artist.take(120))
                put("album", t.album.take(120))
                put("durationMs", t.durationMs.coerceAtLeast(0L))
                if (t.artworkUrl.startsWith("https://")) {
                    put("artworkUrl", t.artworkUrl.take(400))
                }
            })
        }
    }

    private fun serializePlayEvents(events: List<SyncPlayEventDto>): JSONArray = JSONArray().apply {
        for (e in events.take(1000)) {
            put(JSONObject().apply {
                put("sourceDeviceId", e.sourceDeviceId.take(80))
                put("title", e.title.take(120))
                put("artist", e.artist.take(120))
                put("album", e.album.take(120))
                put("durationMs", e.durationMs.coerceAtLeast(0L))
                put("timestamp", e.timestamp)
                put("listenedMs", e.listenedMs.coerceAtLeast(0L))
                if (e.skipped) put("skipped", true)
            })
        }
    }

    private fun serializeTrackRefs(tracks: List<SyncedTrackRef>): JSONArray = JSONArray().apply {
        for (t in tracks) {
            put(JSONObject().apply {
                put("title", t.title.take(120))
                put("artist", t.artist.take(120))
                if (t.album.isNotBlank()) put("album", t.album.take(120))
                if (t.durationMs > 0L) put("durationMs", t.durationMs)
                if (t.isFavorite) put("isFavorite", true)
                if (t.mood.isNotBlank()) put("mood", t.mood.take(40))
                if (t.vibe.isNotBlank()) put("vibe", t.vibe.take(40))
            })
        }
    }

    private fun serializeHistoryEntries(entries: List<SyncListeningHistoryEntry>): JSONArray = JSONArray().apply {
        for (h in entries.take(30)) {
            put(JSONObject().apply {
                put("title", h.title.take(120))
                put("artist", h.artist.take(120))
                put("album", h.album.take(120))
                put("durationMs", h.durationMs.coerceAtLeast(0L))
                put("positionMs", h.positionMs.coerceAtLeast(0L))
                put("playedAtMs", h.playedAtMs)
                if (h.artworkUrl.startsWith("https://")) put("artworkUrl", h.artworkUrl.take(400))
            })
        }
    }

    private fun serializePlaylists(playlists: List<SyncedPlaylistRef>): JSONArray = JSONArray().apply {
        for (pl in playlists) {
            put(JSONObject().apply {
                put("name", pl.name.take(80))
                put("tracks", serializeTrackRefs(pl.tracks))
            })
        }
    }

    private fun parseRoom(obj: JSONObject): SyncRoomSnapshot {
        val devicesArr = obj.optJSONArray("devices") ?: JSONArray()
        val devices = (0 until devicesArr.length()).mapNotNull { i ->
            devicesArr.optJSONObject(i)?.let(::parseDevice)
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
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = obj.optString("title").trim()
            if (title.isBlank()) return@mapNotNull null
            SyncListeningHistoryEntry(
                title = title,
                artist = obj.optString("artist").trim(),
                album = obj.optString("album").trim(),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                playedAtMs = obj.optLong("playedAtMs", 0L),
                artworkUrl = obj.optString("artworkUrl").trim().takeIf { it.startsWith("https://") }.orEmpty()
            )
        }
    }

    private fun parseCommands(arr: JSONArray?): List<SyncRemoteCommand> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = obj.optString("id").trim()
            val cmd = obj.optString("command").trim()
            if (id.isBlank() || cmd.isBlank()) return@mapNotNull null
            val trackObj = obj.optJSONObject("track")
            val trackTitle = trackObj?.optString("title")?.trim().orEmpty()
            SyncRemoteCommand(
                id = id,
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
                createdAtMs = obj.optLong("createdAtMs", 0L)
            )
        }
    }

    private fun parsePlayEvents(arr: JSONArray?, fallbackDeviceId: String): List<SyncPlayEventDto> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = obj.optString("title").trim()
            val ts = obj.optLong("timestamp", 0L)
            val listened = obj.optLong("listenedMs", 0L)
            if (title.isBlank() || ts <= 0L || listened <= 0L) return@mapNotNull null
            SyncPlayEventDto(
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
    }

    private fun parseJamTracks(arr: JSONArray?): List<SyncJamTrack> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = obj.optString("title").trim()
            if (title.isBlank()) return@mapNotNull null
            SyncJamTrack(
                title = title,
                artist = obj.optString("artist").trim(),
                album = obj.optString("album").trim(),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                artworkUrl = obj.optString("artworkUrl").trim().takeIf { it.startsWith("https://") }.orEmpty()
            )
        }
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

    private fun parseTrackRefs(arr: JSONArray?): List<SyncedTrackRef> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = obj.optString("title").trim()
            if (title.isBlank()) return@mapNotNull null
            SyncedTrackRef(
                title = title,
                artist = obj.optString("artist").trim(),
                album = obj.optString("album").trim(),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                isFavorite = obj.optBoolean("isFavorite", false),
                mood = obj.optString("mood").trim(),
                vibe = obj.optString("vibe").trim()
            )
        }
    }

    private fun parsePlaylists(arr: JSONArray?): List<SyncedPlaylistRef> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = obj.optString("name").trim()
            if (name.isBlank()) return@mapNotNull null
            SyncedPlaylistRef(
                name = name,
                tracks = parseTrackRefs(obj.optJSONArray("tracks"))
            )
        }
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

    // ---- Offline-First Account (Recovery Code + optional email, D1 backed) --------------------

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
            val accountId = json.optString("accountId").trim()
            val recoveryCode = json.optString("recoveryCode").trim()
            val authToken = json.optString("authToken").trim()
            if (accountId.isBlank() || recoveryCode.isBlank() || authToken.isBlank()) return@executeJsonRequest null
            SyncAccountSession(
                accountId = accountId,
                recoveryCode = recoveryCode,
                authToken = authToken,
                optionalEmail = json.optString("email").trim(),
                createdAtMs = json.optLong("createdAtMs", System.currentTimeMillis())
            )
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
            val accountId = json.optString("accountId").trim()
            val authToken = json.optString("authToken").trim()
            if (accountId.isBlank() || authToken.isBlank()) return@executeJsonRequest null
            SyncAccountSession(
                accountId = accountId,
                recoveryCode = json.optString("recoveryCode").trim().ifBlank { recoveryCode.trim().uppercase() },
                authToken = authToken,
                optionalEmail = json.optString("email").trim(),
                createdAtMs = json.optLong("createdAtMs", 0L)
            )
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
        trackTags: List<SyncTrackTagRef>? = null
    ): SyncApiResult<SyncAccountDelta> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("deviceId", deviceId.take(80))
            put("sinceMs", sinceMs.coerceAtLeast(0L))
            if (playlists != null) put("playlists", serializePlaylists(playlists))
            if (favorites != null) put("favorites", serializeTrackRefs(favorites))
            if (playEvents != null) put("playEvents", serializePlayEvents(playEvents))
            if (trackTags != null) {
                put("trackTags", JSONArray().apply {
                    for (tag in trackTags.take(500)) {
                        put(JSONObject().apply {
                            put("title", tag.title.take(120))
                            put("artist", tag.artist.take(120))
                            put("album", tag.album.take(120))
                            put("durationMs", tag.durationMs.coerceAtLeast(0L))
                            put("mood", tag.mood.take(40))
                            put("vibe", tag.vibe.take(40))
                            put("updatedAtMs", tag.updatedAtMs)
                        })
                    }
                })
            }
        }
        executeJsonRequest(
            request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/account/sync")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $authToken")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build(),
            isPairEndpoint = false
        ) { json ->
            val tagsArr = json.optJSONArray("trackTags")
            val parsedTags = if (tagsArr == null) emptyList() else {
                (0 until tagsArr.length()).mapNotNull { i ->
                    val o = tagsArr.optJSONObject(i) ?: return@mapNotNull null
                    val t = o.optString("title").trim()
                    if (t.isBlank()) return@mapNotNull null
                    SyncTrackTagRef(
                        title = t,
                        artist = o.optString("artist").trim(),
                        album = o.optString("album").trim(),
                        durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
                        mood = o.optString("mood").trim(),
                        vibe = o.optString("vibe").trim(),
                        updatedAtMs = o.optLong("updatedAtMs", 0L)
                    )
                }
            }
            SyncAccountDelta(
                serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
                playlists = parsePlaylists(json.optJSONArray("playlists")),
                favorites = parseTrackRefs(json.optJSONArray("favorites")),
                playEvents = parsePlayEvents(json.optJSONArray("playEvents"), deviceId),
                trackTags = parsedTags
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

    companion object {
        const val DEFAULT_HIT_ENDPOINT = "https://logarhythm-installs.yasinjahantigh.workers.dev/hit"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
