package com.yasinjahantigh.logarhythm.domain.sync

import com.yasinjahantigh.logarhythm.domain.model.Track

data class SyncQueueSnapshot(
    val tracks: List<SyncJamTrack>,
    val relativeIndex: Int,
    val offset: Int
)

data class SyncPeerHistoryMatch(
    val key: String,
    val entry: SyncListeningHistoryEntry,
    val fromDeviceName: String,
    val fromPlatform: SyncPlatform,
    val matchedLocalTrackId: String? = null,
    val isDownloading: Boolean = false
)

data class SyncPeerMissingSummary(
    val missingOnPeers: List<String> = emptyList(),
    val nextMissingOnPeers: List<String> = emptyList(),
    val nextMissingTitle: String? = null
)

data class SyncRoomDiffResult(
    val diffTracks: List<SyncTrackDiffItem> = emptyList(),
    val peerPlaylists: List<SyncedPlaylistRef> = emptyList(),
    val peerHistory: List<SyncPeerHistoryMatch> = emptyList(),
    val jamMissingSummary: SyncPeerMissingSummary = SyncPeerMissingSummary()
)

/**
 * Pure cross-platform Sync room diffing, peer-ownership checks, and Jam queue slicing
 * shared between Android and Desktop.
 */
object SyncRoomDiff {

    fun Track.toJamTrack(): SyncJamTrack = SyncJamTrack(
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs.coerceAtLeast(0L)
    )

    fun sliceJamQueueSnapshot(queue: List<Track>, currentIndex: Int): SyncQueueSnapshot {
        if (queue.isEmpty()) return SyncQueueSnapshot(emptyList(), 0, 0)
        val curIdx = currentIndex.coerceIn(0, queue.lastIndex)
        val start = (curIdx - 5).coerceAtLeast(0)
        val end = (start + 35).coerceAtMost(queue.size)
        val sliced = ArrayList<SyncJamTrack>(end - start)
        for (i in start until end) {
            sliced.add(queue[i].toJamTrack())
        }
        return SyncQueueSnapshot(
            tracks = sliced,
            relativeIndex = (curIdx - start).coerceAtLeast(0),
            offset = start
        )
    }

    fun computePeerMissingSummary(
        peers: List<SyncDeviceSnapshot>,
        jam: SyncJamSession?,
        peerIndices: Map<String, SyncTrackMatcher.Index> = emptyMap()
    ): SyncPeerMissingSummary {
        if (jam == null || peers.isEmpty()) return SyncPeerMissingSummary()
        val peersWithLibrary = peers.filter { it.tracks.isNotEmpty() }
        if (peersWithLibrary.isEmpty()) return SyncPeerMissingSummary()

        val indexFor = { peer: SyncDeviceSnapshot ->
            peerIndices[peer.deviceId] ?: SyncTrackMatcher.buildIndexFromRefs(peer.tracks)
        }
        val missingOnPeers = peersWithLibrary.filter { peer ->
            !indexFor(peer).match(jam.track.artist, jam.track.title, jam.track.durationMs).isOwned
        }.map { it.deviceName }

        val nextTrack = jam.queue.getOrNull(jam.queueIndex + 1)
        val nextMissingOnPeers = if (nextTrack != null) {
            peersWithLibrary.filter { peer ->
                !indexFor(peer).match(nextTrack.artist, nextTrack.title, nextTrack.durationMs).isOwned
            }.map { it.deviceName }
        } else emptyList()

        return SyncPeerMissingSummary(
            missingOnPeers = missingOnPeers,
            nextMissingOnPeers = nextMissingOnPeers,
            nextMissingTitle = if (nextMissingOnPeers.isNotEmpty()) nextTrack?.title else null
        )
    }

    fun computeRoomDiff(
        peers: List<SyncDeviceSnapshot>,
        matcher: SyncTrackMatcher.Index,
        activeJam: SyncJamSession? = null,
        downloadingKeys: Set<String> = emptySet(),
        peerIndices: Map<String, SyncTrackMatcher.Index> = emptyMap(),
        historyLimit: Int = 30,
        localTrackEntityIds: Map<String, String> = emptyMap()
    ): SyncRoomDiffResult {
        if (peers.isEmpty()) return SyncRoomDiffResult()

        val localIdsByEntityId = localTrackEntityIds.entries
            .groupBy({ it.value }, { it.key })
        val seenKeys = HashSet<String>()
        val diff = ArrayList<SyncTrackDiffItem>()
        for (peer in peers) {
            for (ref in peer.tracks) {
                val entityId = ref.entityId?.takeIf { it.isNotBlank() }
                val key = entityId?.let { "entity:$it" }
                    ?: SyncEntityIdentity.trackFallbackKey(ref.artist, ref.title)
                if (key.isBlank() || !seenKeys.add(key)) continue
                val metadataMatch = matcher.match(ref.artist, ref.title, ref.durationMs)
                val localMatch = if (entityId == null) {
                    metadataMatch
                } else {
                    val exactMatch = localIdsByEntityId[entityId]?.firstOrNull()
                    when {
                        exactMatch != null -> SyncTrackMatcher.LocalMatch(localTrackId = exactMatch)
                        metadataMatch.localTrackId != null &&
                            localTrackEntityIds[metadataMatch.localTrackId].isNullOrBlank() -> metadataMatch
                        else -> SyncTrackMatcher.LocalMatch()
                    }
                }
                diff += SyncTrackDiffItem(
                    key = key,
                    track = ref,
                    fromDeviceName = peer.deviceName,
                    fromPlatform = peer.platform,
                    isOwnedLocally = localMatch.isOwned,
                    matchedLocalTrackId = localMatch.localTrackId,
                    matchedFolderName = localMatch.folderName,
                    isDownloading = matcher.isDownloading(ref.artist, ref.title) || key in downloadingKeys
                )
            }
        }

        val playlists = peers.flatMap { it.playlists }.distinctBy { playlist ->
            playlist.entityId?.takeIf { it.isNotBlank() }?.let { "entity:$it" }
                ?: "fallback:${playlist.name.trim().lowercase()}"
        }

        val historySeen = HashSet<String>()
        val rawHistory = ArrayList<Pair<SyncDeviceSnapshot, SyncListeningHistoryEntry>>()
        for (peer in peers) {
            for (h in peer.recentHistory) {
                rawHistory += peer to h
            }
        }
        rawHistory.sortByDescending { it.second.playedAtMs }
        val mergedHistory = ArrayList<SyncPeerHistoryMatch>(minOf(historyLimit, rawHistory.size))
        for ((peer, h) in rawHistory) {
            val k = SyncTrackMatcher.trackKey(h.artist, h.title)
            if (k.isBlank()) continue
            val dedup = "${h.playedAtMs}|$k"
            if (!historySeen.add(dedup)) continue
            val m = matcher.match(h.artist, h.title, h.durationMs)
            mergedHistory += SyncPeerHistoryMatch(
                key = k,
                entry = h,
                fromDeviceName = peer.deviceName,
                fromPlatform = peer.platform,
                matchedLocalTrackId = m.localTrackId,
                isDownloading = matcher.isDownloading(h.artist, h.title) || k in downloadingKeys
            )
            if (mergedHistory.size >= historyLimit) break
        }

        val missingSummary = computePeerMissingSummary(peers, activeJam, peerIndices)
        return SyncRoomDiffResult(
            diffTracks = diff,
            peerPlaylists = playlists,
            peerHistory = mergedHistory,
            jamMissingSummary = missingSummary
        )
    }

    /**
     * Non-destructive merge for account-synced mood/vibe tags:
     * prefers incoming non-blank values when `incoming.updatedAtMs > localDateModified`
     * (when both timestamps are known), otherwise only fills blank local fields.
     * Returns `null` when no local change is needed.
     */
    fun resolveTrackTagMerge(
        localMood: String,
        localVibe: String,
        localDateModified: Long,
        incoming: SyncTrackTagRef
    ): Pair<String, String>? {
        val incMood = incoming.mood.trim()
        val incVibe = incoming.vibe.trim()
        if (incMood.isBlank() && incVibe.isBlank()) return null

        val incomingNewer = incoming.updatedAtMs > 0L &&
            localDateModified > 0L &&
            incoming.updatedAtMs > localDateModified

        val nextMood = when {
            incMood.isBlank() -> localMood
            localMood.isBlank() || incomingNewer -> incMood
            else -> localMood
        }
        val nextVibe = when {
            incVibe.isBlank() -> localVibe
            localVibe.isBlank() || incomingNewer -> incVibe
            else -> localVibe
        }
        return if (nextMood == localMood && nextVibe == localVibe) null else (nextMood to nextVibe)
    }
}
