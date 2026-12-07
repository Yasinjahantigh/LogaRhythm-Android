package com.yasinjahantigh.logarhythm.desktop.sync

import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef

/** Pure helpers extracted from DesktopSyncManager.kt. */
object DesktopSyncHelpers {
    fun peerOwnsTrack(peerTracks: List<SyncedTrackRef>, artist: String, title: String, durationMs: Long): Boolean {
        if (peerTracks.isEmpty()) return false
        val key = SyncTrackMatcher.trackKey(artist, title)
        return peerTracks.any { ref ->
            SyncTrackMatcher.trackKey(ref.artist, ref.title) == key
        }
    }

    fun activeBaseUrl(customServerBaseUrl: String?): String =
        customServerBaseUrl?.trim()?.takeIf { it.isNotBlank() } ?: "https://api.logarhythm.local"

    fun buildCurrentQueueSnapshot(queue: List<Track>, currentIndex: Int): Triple<List<SyncJamTrack>, Int, Int> {
        val q = queue
        val curIdx = currentIndex.coerceAtLeast(0)
        if (q.isEmpty()) return Triple(emptyList(), 0, 0)
        val start = (curIdx - 5).coerceAtLeast(0)
        val end = (start + 35).coerceAtMost(q.size)
        val sliced = q.subList(start, end).map { it.toJamTrack() }
        return Triple(sliced, (curIdx - start).coerceAtLeast(0), start)
    }
}

internal fun Track.toJamTrack(): SyncJamTrack = SyncJamTrack(
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs.coerceAtLeast(0L)
)
