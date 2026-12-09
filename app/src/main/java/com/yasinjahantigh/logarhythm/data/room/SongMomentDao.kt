package com.yasinjahantigh.logarhythm.data.room

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * A personal timestamped memory (note + optional photo) attached to a specific moment of a song.
 */
@Entity(
    tableName = "song_moments",
    indices = [
        Index(value = ["trackId"]),
        Index(value = ["createdAt"])
    ]
)
data class SongMomentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: String,
    val timestampMs: Long,
    val note: String,
    val photoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface SongMomentDao {

    @Query("SELECT * FROM song_moments WHERE trackId = :trackId ORDER BY timestampMs ASC, createdAt DESC")
    fun observeForTrack(trackId: String): Flow<List<SongMomentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(moment: SongMomentEntity): Long

    @Query("SELECT * FROM song_moments ORDER BY createdAt ASC")
    suspend fun getAllOnce(): List<SongMomentEntity>

    @Query("DELETE FROM song_moments WHERE id = :id")
    suspend fun deleteById(id: Long)
}
