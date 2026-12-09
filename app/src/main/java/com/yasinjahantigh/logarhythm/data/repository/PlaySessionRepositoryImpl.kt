package com.yasinjahantigh.logarhythm.data.repository

import com.yasinjahantigh.logarhythm.data.room.PlaySessionDao
import com.yasinjahantigh.logarhythm.data.room.PlaySessionEntity
import com.yasinjahantigh.logarhythm.domain.playback.PlayEndReason
import com.yasinjahantigh.logarhythm.domain.playback.PlaySession
import com.yasinjahantigh.logarhythm.domain.playback.PlaySource
import com.yasinjahantigh.logarhythm.domain.repository.PlaySessionRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaySessionRepositoryImpl @Inject constructor(
    private val dao: PlaySessionDao
) : PlaySessionRepository {

    override suspend fun upsert(session: PlaySession) {
        dao.upsert(session.toEntity())
    }

    override suspend fun pendingUploads(sinceMs: Long, limit: Int): List<PlaySession> =
        dao.pending(sinceMs, limit).map { it.toDomain() }

    override suspend fun markUploaded(eventIds: List<String>, uploadedAtMs: Long) {
        if (eventIds.isEmpty()) return
        dao.markUploaded(eventIds, uploadedAtMs)
    }

    override suspend fun clearPending() {
        dao.deletePending()
    }

    override suspend fun pruneUploadedBefore(cutoffMs: Long): Int = dao.deleteUploadedBefore(cutoffMs)


    private fun PlaySession.toEntity() = PlaySessionEntity(
        eventId = eventId,
        revision = revision,
        localTrackId = localTrackId,
        trackKey = trackKey,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        startedAtMs = startedAtMs,
        updatedAtMs = updatedAtMs,
        activePlayMs = activePlayMs,
        completed = completed,
        endReason = endReason.raw,
        source = source.raw,
        recommendationId = recommendationId,
        isLocalOrigin = isLocalOrigin,
        uploadedAtMs = 0L
    )

    private fun PlaySessionEntity.toDomain() = PlaySession(
        eventId = eventId,
        revision = revision,
        localTrackId = localTrackId,
        trackKey = trackKey,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        startedAtMs = startedAtMs,
        updatedAtMs = updatedAtMs,
        activePlayMs = activePlayMs,
        completed = completed,
        endReason = PlayEndReason.fromRaw(endReason),
        source = PlaySource.fromRaw(source),
        recommendationId = recommendationId,
        isLocalOrigin = isLocalOrigin
    )
}
