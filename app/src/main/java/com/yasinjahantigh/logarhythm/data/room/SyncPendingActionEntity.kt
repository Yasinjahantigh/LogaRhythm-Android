package com.yasinjahantigh.logarhythm.data.room

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.yasinjahantigh.logarhythm.domain.sync.SyncRemoteCommand

@Entity(
    tableName = "sync_pending_actions",
    indices = [Index("createdAtMs")]
)
data class SyncPendingActionEntity(
    @PrimaryKey val commandId: String,
    val action: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val positionMs: Long,
    val createdAtMs: Long
)

internal fun SyncRemoteCommand.toPendingAction(action: String): SyncPendingActionEntity? {
    val remoteTrack = track ?: return null
    val stableId = commandId.ifBlank {
        "$fromDeviceId:${createdAtMs}:${action}:${remoteTrack.artist}:${remoteTrack.title}"
    }
    return SyncPendingActionEntity(
        commandId = stableId,
        action = action,
        title = remoteTrack.title,
        artist = remoteTrack.artist,
        album = remoteTrack.album,
        durationMs = remoteTrack.durationMs,
        positionMs = positionMs.coerceAtLeast(0L),
        createdAtMs = createdAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
    )
}

@Dao
interface SyncPendingActionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(action: SyncPendingActionEntity)

    @Query("SELECT * FROM sync_pending_actions ORDER BY createdAtMs ASC")
    suspend fun getPending(): List<SyncPendingActionEntity>

    @Query("DELETE FROM sync_pending_actions WHERE commandId = :commandId")
    suspend fun delete(commandId: String)

    @Query("DELETE FROM sync_pending_actions")
    suspend fun deleteAll()

    @Query("DELETE FROM sync_pending_actions WHERE createdAtMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)
}
