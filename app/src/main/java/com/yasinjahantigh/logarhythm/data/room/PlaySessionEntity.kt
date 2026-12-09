package com.yasinjahantigh.logarhythm.data.room

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One listening session. Separate from [PlayEventEntity] on purpose: play events feed statistics and
 * keep their existing 50% rule, while sessions carry the recommendation contract (active time,
 * completion, end reason, origin) and are the only rows eligible for collective contribution.
 *
 * [uploadedAtMs] = 0 means still queued. [isLocalOrigin] is always true for rows written here;
 * rows that arrived from another device through Sync are never inserted into this table.
 */
@Entity(
    tableName = "play_sessions",
    indices = [Index("startedAtMs"), Index("uploadedAtMs")]
)
data class PlaySessionEntity(
    @PrimaryKey val eventId: String,
    val revision: Int = 1,
    val localTrackId: String,
    val trackKey: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val startedAtMs: Long,
    val updatedAtMs: Long,
    val activePlayMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val completed: Boolean = false,
    val endReason: String = "unknown",
    val source: String = "unknown",
    val recommendationId: String? = null,
    @ColumnInfo(defaultValue = "1") val isLocalOrigin: Boolean = true,
    @ColumnInfo(defaultValue = "0") val uploadedAtMs: Long = 0L
)
