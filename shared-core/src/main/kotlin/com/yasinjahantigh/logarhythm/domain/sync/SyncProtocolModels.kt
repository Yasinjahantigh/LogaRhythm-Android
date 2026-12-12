package com.yasinjahantigh.logarhythm.domain.sync

import com.yasinjahantigh.logarhythm.domain.library.TrackIdentity

object SyncProtocol {
    const val PROTOCOL_VERSION: Int = 1
    const val CAPABILITY_ENTITY_IDS = "sync_entity_ids_v1"
    const val CAPABILITY_COMMAND_ACK = "sync_command_ack_v1"
    const val CAPABILITY_TOMBSTONES = "sync_tombstones_v1"
    const val CAPABILITY_ROOM_CURSOR = "sync_cursor_v1"
    const val MAX_SAFE_INTEGER: Long = 9_007_199_254_740_991L

    val capabilities: List<String> = listOf(
        CAPABILITY_ENTITY_IDS,
        CAPABILITY_COMMAND_ACK,
        CAPABILITY_TOMBSTONES,
        CAPABILITY_ROOM_CURSOR
    )
}

data class SyncProtocolInfo(
    val protocolVersion: Int = SyncProtocol.PROTOCOL_VERSION,
    val capabilities: List<String> = SyncProtocol.capabilities
)

enum class SyncCommandAckOutcome(val wireValue: String) {
    APPLIED("applied"),
    ACCEPTED("accepted"),
    REJECTED("rejected"),
    UNSUPPORTED("unsupported"),
    RETRYABLE("retryable");

    companion object {
        fun fromWire(value: String): SyncCommandAckOutcome =
            entries.firstOrNull { it.wireValue == value }
                ?: throw IllegalArgumentException("Unknown command ACK outcome: $value")
    }
}

data class SyncCommandAckRequest(
    val roomId: String,
    val commandId: String,
    val targetDeviceId: String,
    val outcome: SyncCommandAckOutcome,
    val detail: String? = null,
    val protocolVersion: Int = SyncProtocol.PROTOCOL_VERSION,
    val capabilities: List<String> = listOf(SyncProtocol.CAPABILITY_COMMAND_ACK)
)

data class SyncCursorAckRequest(
    val roomId: String,
    val deviceId: String,
    val cursor: Long,
    val protocolVersion: Int = SyncProtocol.PROTOCOL_VERSION,
    val capabilities: List<String> = listOf(
        SyncProtocol.CAPABILITY_ROOM_CURSOR,
        SyncProtocol.CAPABILITY_TOMBSTONES
    )
)

data class SyncTombstone(
    val entityType: String,
    val entityId: String,
    val deviceId: String,
    val deletedAtMs: Long,
    val tombstoneId: String,
    val cursor: Long
)

data class SyncIncrementalPullRequest(
    val afterCursor: Long,
    val protocolVersion: Int = SyncProtocol.PROTOCOL_VERSION,
    val capabilities: List<String> = listOf(
        SyncProtocol.CAPABILITY_ROOM_CURSOR,
        SyncProtocol.CAPABILITY_TOMBSTONES
    )
)

data class SyncIncrementalPullResponse(
    val nextCursor: Long,
    val tombstones: List<SyncTombstone> = emptyList(),
    val fullSnapshotRequired: Boolean = false
)

/** Metadata fallback only; a non-null server entityId is always authoritative. */
object SyncEntityIdentity {
    fun trackFallbackKey(artist: String, title: String): String =
        TrackIdentity.trackKey(artist, title)
}
