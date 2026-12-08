package com.yasinjahantigh.logarhythm.desktop.sync

import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomDiff
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomDiff.toJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef

/** Pure helpers extracted from DesktopSyncManager.kt. */
object DesktopSyncHelpers {
    fun buildPeerTrackKeys(peerTracks: List<SyncedTrackRef>): Set<String> {
        if (peerTracks.isEmpty()) return emptySet()
        val keys = HashSet<String>(peerTracks.size)
        for (ref in peerTracks) {
            val k = SyncTrackMatcher.trackKey(ref.artist, ref.title)
            if (k.isNotBlank()) keys += k
        }
        return keys
    }

    fun peerOwnsTrack(peerTracks: List<SyncedTrackRef>, artist: String, title: String, durationMs: Long): Boolean {
        if (peerTracks.isEmpty()) return false
        return SyncTrackMatcher.buildIndexFromRefs(peerTracks).match(artist, title, durationMs).isOwned
    }

    fun activeBaseUrl(customServerBaseUrl: String?): String =
        customServerBaseUrl?.trim()?.takeIf { it.isNotBlank() } ?: "https://api.logarhythm.local"

    fun buildCurrentQueueSnapshot(queue: List<Track>, currentIndex: Int): Triple<List<SyncJamTrack>, Int, Int> {
        val snap = SyncRoomDiff.sliceJamQueueSnapshot(queue, currentIndex)
        return Triple(snap.tracks, snap.relativeIndex, snap.offset)
    }
}
