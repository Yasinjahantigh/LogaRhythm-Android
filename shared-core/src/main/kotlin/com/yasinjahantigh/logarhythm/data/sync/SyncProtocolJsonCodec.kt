package com.yasinjahantigh.logarhythm.data.sync

import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckOutcome
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncCursorAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncIncrementalPullRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncIncrementalPullResponse
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncProtocol
import com.yasinjahantigh.logarhythm.domain.sync.SyncProtocolInfo
import com.yasinjahantigh.logarhythm.domain.sync.SyncRemoteCommand
import com.yasinjahantigh.logarhythm.domain.sync.SyncTombstone
import com.yasinjahantigh.logarhythm.domain.sync.SyncedPlaylistRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import org.json.JSONArray
import org.json.JSONObject

/** JSON wire codec for the versioned Shared Core sync protocol DTOs. */
object SyncProtocolJsonCodec {

    fun encode(value: SyncProtocolInfo): JSONObject = JSONObject()
        .put("protocolVersion", value.protocolVersion)
        .put("capabilities", JSONArray(value.capabilities))

    fun decodeProtocolInfo(json: JSONObject): SyncProtocolInfo = SyncProtocolInfo(
        protocolVersion = json.getInt("protocolVersion"),
        capabilities = json.getJSONArray("capabilities").toStringList()
    )

    fun encode(value: SyncedTrackRef): JSONObject = JSONObject().apply {
        put("title", value.title)
        put("artist", value.artist)
        put("album", value.album)
        put("durationMs", value.durationMs)
        put("isFavorite", value.isFavorite)
        put("mood", value.mood)
        put("vibe", value.vibe)
        putNullable("entityId", value.entityId)
        putNullable("revision", value.revision)
        putNullable("cursor", value.cursor)
    }

    fun decodeTrackRef(json: JSONObject): SyncedTrackRef = SyncedTrackRef(
        title = json.getString("title"),
        artist = json.getString("artist"),
        album = json.optString("album"),
        durationMs = json.optLong("durationMs", 0L),
        isFavorite = json.optBoolean("isFavorite", false),
        mood = json.optString("mood"),
        vibe = json.optString("vibe"),
        entityId = json.optNullableString("entityId"),
        revision = json.optNullableLong("revision"),
        cursor = json.optNullableLong("cursor")
    )

    fun encode(value: SyncedPlaylistRef): JSONObject = JSONObject().apply {
        put("name", value.name)
        put("tracks", JSONArray().apply {
            value.tracks.forEach { put(encode(it)) }
        })
        putNullable("entityId", value.entityId)
        putNullable("revision", value.revision)
        putNullable("cursor", value.cursor)
    }

    fun decodePlaylistRef(json: JSONObject): SyncedPlaylistRef {
        val tracks = json.optJSONArray("tracks")
        return SyncedPlaylistRef(
            name = json.getString("name"),
            tracks = tracks.toTrackRefs(),
            entityId = json.optNullableString("entityId"),
            revision = json.optNullableLong("revision"),
            cursor = json.optNullableLong("cursor")
        )
    }

    fun encode(value: SyncRemoteCommand): JSONObject = JSONObject().apply {
        put("commandId", value.commandId)
        put("fromDeviceId", value.fromDeviceId)
        put("fromDeviceName", value.fromDeviceName)
        put("targetDeviceId", value.targetDeviceId)
        put("command", value.command)
        put("positionMs", value.positionMs)
        put("createdAtMs", value.createdAtMs)
        put("attemptCount", value.attemptCount)
        if (value.track != null) put("track", encode(value.track))
    }

    fun decodeRemoteCommand(json: JSONObject): SyncRemoteCommand {
        val track = json.optJSONObject("track")
        return SyncRemoteCommand(
            commandId = json.getString("commandId"),
            fromDeviceId = json.getString("fromDeviceId"),
            fromDeviceName = json.getString("fromDeviceName"),
            targetDeviceId = json.getString("targetDeviceId"),
            command = json.getString("command"),
            positionMs = json.optLong("positionMs", 0L),
            track = track?.let(::decodeJamTrack),
            createdAtMs = json.optLong("createdAtMs", 0L),
            attemptCount = json.optInt("attemptCount", 0)
        )
    }

    fun encode(value: SyncCommandAckRequest): JSONObject = JSONObject().apply {
        put("roomId", value.roomId)
        put("commandId", value.commandId)
        put("targetDeviceId", value.targetDeviceId)
        put("outcome", value.outcome.wireValue)
        value.detail?.let { put("detail", it) }
        put("protocolVersion", value.protocolVersion)
        put("capabilities", JSONArray(value.capabilities))
    }

    fun decodeCommandAckRequest(json: JSONObject): SyncCommandAckRequest = SyncCommandAckRequest(
        roomId = json.getString("roomId"),
        commandId = json.getString("commandId"),
        targetDeviceId = json.getString("targetDeviceId"),
        outcome = SyncCommandAckOutcome.fromWire(json.getString("outcome")),
        detail = json.optNullableString("detail"),
        protocolVersion = json.optInt("protocolVersion", SyncProtocol.PROTOCOL_VERSION),
        capabilities = json.optJSONArray("capabilities")?.toStringList()
            ?: listOf(SyncProtocol.CAPABILITY_COMMAND_ACK)
    )

    fun encode(value: SyncCursorAckRequest): JSONObject = JSONObject().apply {
        put("roomId", value.roomId)
        put("deviceId", value.deviceId)
        put("cursor", value.cursor)
        put("protocolVersion", value.protocolVersion)
        put("capabilities", JSONArray(value.capabilities))
    }

    fun decodeCursorAckRequest(json: JSONObject): SyncCursorAckRequest = SyncCursorAckRequest(
        roomId = json.getString("roomId"),
        deviceId = json.getString("deviceId"),
        cursor = json.getLong("cursor"),
        protocolVersion = json.optInt("protocolVersion", SyncProtocol.PROTOCOL_VERSION),
        capabilities = json.optJSONArray("capabilities")?.toStringList()
            ?: listOf(SyncProtocol.CAPABILITY_ROOM_CURSOR, SyncProtocol.CAPABILITY_TOMBSTONES)
    )

    fun encode(value: SyncTombstone): JSONObject = JSONObject()
        .put("entityType", value.entityType)
        .put("entityId", value.entityId)
        .put("deviceId", value.deviceId)
        .put("deletedAtMs", value.deletedAtMs)
        .put("tombstoneId", value.tombstoneId)
        .put("cursor", value.cursor)

    fun decodeTombstone(json: JSONObject): SyncTombstone = SyncTombstone(
        entityType = json.getString("entityType"),
        entityId = json.getString("entityId"),
        deviceId = json.getString("deviceId"),
        deletedAtMs = json.getLong("deletedAtMs"),
        tombstoneId = json.getString("tombstoneId"),
        cursor = json.getLong("cursor")
    )

    fun decodeTombstones(array: JSONArray?): List<SyncTombstone> = array.toTombstones()

    fun encode(value: SyncIncrementalPullRequest): JSONObject = JSONObject().apply {
        put("afterCursor", value.afterCursor)
        put("protocolVersion", value.protocolVersion)
        put("capabilities", JSONArray(value.capabilities))
    }

    fun decodeIncrementalPullRequest(json: JSONObject): SyncIncrementalPullRequest =
        SyncIncrementalPullRequest(
            afterCursor = json.getLong("afterCursor"),
            protocolVersion = json.optInt("protocolVersion", SyncProtocol.PROTOCOL_VERSION),
            capabilities = json.optJSONArray("capabilities")?.toStringList()
                ?: listOf(SyncProtocol.CAPABILITY_ROOM_CURSOR, SyncProtocol.CAPABILITY_TOMBSTONES)
        )

    fun encode(value: SyncIncrementalPullResponse): JSONObject = JSONObject().apply {
        put("nextCursor", value.nextCursor)
        put("tombstones", JSONArray().apply {
            value.tombstones.forEach { put(encode(it)) }
        })
        put("fullSnapshotRequired", value.fullSnapshotRequired)
    }

    fun decodeIncrementalPullResponse(json: JSONObject): SyncIncrementalPullResponse {
        val tombstones = json.optJSONArray("tombstones")
        return SyncIncrementalPullResponse(
            nextCursor = json.getLong("nextCursor"),
            tombstones = tombstones.toTombstones(),
            fullSnapshotRequired = json.optBoolean("fullSnapshotRequired", false)
        )
    }

    private fun encode(track: SyncJamTrack): JSONObject = JSONObject()
        .put("title", track.title)
        .put("artist", track.artist)
        .put("album", track.album)
        .put("durationMs", track.durationMs)
        .put("artworkUrl", track.artworkUrl)

    private fun decodeJamTrack(json: JSONObject): SyncJamTrack = SyncJamTrack(
        title = json.getString("title"),
        artist = json.optString("artist"),
        album = json.optString("album"),
        durationMs = json.optLong("durationMs", 0L),
        artworkUrl = json.optString("artworkUrl")
    )

    private fun JSONObject.putNullable(name: String, value: Any?) {
        if (value != null) put(name, value)
    }

    private fun JSONObject.optNullableString(name: String): String? =
        if (!has(name) || isNull(name)) null else getString(name)

    private fun JSONObject.optNullableLong(name: String): Long? =
        if (!has(name) || isNull(name)) null else getLong(name).also {
            require(it in 0..SyncProtocol.MAX_SAFE_INTEGER) { "$name exceeds JSON safe integer range" }
        }

    private fun JSONArray.toStringList(): List<String> =
        List(length()) { index -> getString(index) }

    private fun JSONArray?.toTrackRefs(): List<SyncedTrackRef> {
        if (this == null) return emptyList()
        return buildList(length()) {
            for (index in 0 until length()) add(decodeTrackRef(getJSONObject(index)))
        }
    }

    private fun JSONArray?.toTombstones(): List<SyncTombstone> {
        if (this == null) return emptyList()
        return buildList(length()) {
            for (index in 0 until length()) add(decodeTombstone(getJSONObject(index)))
        }
    }
}
