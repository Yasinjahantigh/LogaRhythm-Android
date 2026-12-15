package com.yasinjahantigh.logarhythm.data.room

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Query
import androidx.room.Upsert

@Entity(
    tableName = "sync_cursors",
    primaryKeys = ["roomId", "deviceId"]
)
data class SyncCursorEntity(
    val roomId: String,
    val deviceId: String,
    val cursor: Long,
    val ackPending: Boolean
)

@Entity(
    tableName = "sync_entity_mappings",
    primaryKeys = ["roomId", "entityType", "entityId"],
    indices = [
        Index(value = ["roomId", "entityType", "localEntityId"], unique = true)
    ]
)
data class SyncEntityMappingEntity(
    val roomId: String,
    val entityType: String,
    val entityId: String,
    val localEntityId: String,
    val revision: Long?,
    val cursor: Long?
)

@Entity(
    tableName = "sync_pending_command_acks",
    primaryKeys = ["roomId", "commandId"]
)
data class SyncPendingCommandAckEntity(
    val roomId: String,
    val commandId: String,
    val targetDeviceId: String,
    val outcome: String,
    val detail: String?
)

@Entity(
    tableName = "sync_applied_tombstones",
    primaryKeys = ["roomId", "entityType", "entityId"],
    indices = [Index(value = ["roomId", "entityType", "localEntityId"])]
)
data class SyncAppliedTombstoneEntity(
    val roomId: String,
    val entityType: String,
    val entityId: String,
    val localEntityId: String?,
    val tombstoneId: String,
    val cursor: Long
)

@Dao
interface SyncProtocolStateDao {
    @Query("SELECT * FROM sync_cursors WHERE roomId = :roomId AND deviceId = :deviceId")
    suspend fun getCursor(roomId: String, deviceId: String): SyncCursorEntity?

    @Upsert
    suspend fun saveCursor(cursor: SyncCursorEntity)

    @Query("SELECT * FROM sync_entity_mappings WHERE roomId = :roomId AND entityType = :entityType AND entityId = :entityId")
    suspend fun getMapping(roomId: String, entityType: String, entityId: String): SyncEntityMappingEntity?

    @Query("SELECT * FROM sync_entity_mappings WHERE roomId = :roomId AND entityType = :entityType AND localEntityId = :localEntityId")
    suspend fun getMappingForLocalId(roomId: String, entityType: String, localEntityId: String): SyncEntityMappingEntity?

    @Query("SELECT * FROM sync_entity_mappings WHERE roomId = :roomId")
    suspend fun getMappings(roomId: String): List<SyncEntityMappingEntity>

    @Upsert
    suspend fun saveMapping(mapping: SyncEntityMappingEntity)

    @Query("DELETE FROM sync_entity_mappings WHERE roomId = :roomId AND entityType = :entityType AND entityId = :entityId")
    suspend fun deleteMapping(roomId: String, entityType: String, entityId: String)

    @Query("DELETE FROM sync_entity_mappings WHERE roomId = :roomId")
    suspend fun deleteMappingsForRoom(roomId: String)

    @Query("SELECT * FROM sync_applied_tombstones WHERE roomId = :roomId AND entityType = :entityType")
    suspend fun getTombstones(roomId: String, entityType: String): List<SyncAppliedTombstoneEntity>

    @Query("SELECT * FROM sync_applied_tombstones WHERE roomId = :roomId AND entityType = :entityType AND entityId = :entityId")
    suspend fun getTombstone(roomId: String, entityType: String, entityId: String): SyncAppliedTombstoneEntity?

    @Upsert
    suspend fun saveTombstone(tombstone: SyncAppliedTombstoneEntity)

    @Query("SELECT * FROM sync_pending_command_acks WHERE roomId = :roomId ORDER BY commandId")
    suspend fun getPendingAcks(roomId: String): List<SyncPendingCommandAckEntity>

    @Query("SELECT * FROM sync_pending_command_acks WHERE roomId = :roomId AND commandId = :commandId")
    suspend fun getPendingAck(roomId: String, commandId: String): SyncPendingCommandAckEntity?

    @Upsert
    suspend fun savePendingAck(ack: SyncPendingCommandAckEntity)

    @Query("DELETE FROM sync_pending_command_acks WHERE roomId = :roomId AND commandId = :commandId")
    suspend fun deletePendingAck(roomId: String, commandId: String)
}
