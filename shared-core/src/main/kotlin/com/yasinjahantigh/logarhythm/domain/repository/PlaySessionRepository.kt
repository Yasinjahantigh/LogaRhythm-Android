package com.yasinjahantigh.logarhythm.domain.repository

import com.yasinjahantigh.logarhythm.domain.playback.PlaySession

/**
 * Local, append-only store for listening sessions used by the recommendation pipeline.
 * Kept separate from [StatsRepository]: statistics answer "how much did I listen",
 * sessions answer "what exactly happened in this play" and are the only rows that may be
 * contributed to collective learning.
 */
interface PlaySessionRepository {
    suspend fun upsert(session: PlaySession)

    /** Sessions that were produced on this device and not yet accepted by the server. */
    suspend fun pendingUploads(sinceMs: Long, limit: Int = 120): List<PlaySession>

    suspend fun markUploaded(eventIds: List<String>, uploadedAtMs: Long = System.currentTimeMillis())

    /** Drops queued-but-not-uploaded rows; used when the listener revokes participation. */
    suspend fun clearPending()

    /** Removes old rows so the local table cannot grow without bound. */
    suspend fun pruneUploadedBefore(cutoffMs: Long): Int

}
