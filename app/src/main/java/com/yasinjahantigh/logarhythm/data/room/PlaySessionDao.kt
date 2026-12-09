package com.yasinjahantigh.logarhythm.data.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PlaySessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlaySessionEntity)

    @Query(
        """
        SELECT * FROM play_sessions
        WHERE uploadedAtMs = 0 AND isLocalOrigin = 1 AND startedAtMs >= :sinceMs AND endReason != 'ongoing'
        ORDER BY startedAtMs ASC
        LIMIT :limit
        """
    )
    suspend fun pending(sinceMs: Long, limit: Int): List<PlaySessionEntity>

    @Query("UPDATE play_sessions SET uploadedAtMs = :uploadedAtMs WHERE eventId IN (:eventIds)")
    suspend fun markUploaded(eventIds: List<String>, uploadedAtMs: Long)

    @Query("DELETE FROM play_sessions WHERE uploadedAtMs = 0")
    suspend fun deletePending()

    @Query("DELETE FROM play_sessions WHERE uploadedAtMs > 0 AND updatedAtMs < :cutoffMs")
    suspend fun deleteUploadedBefore(cutoffMs: Long): Int

}
