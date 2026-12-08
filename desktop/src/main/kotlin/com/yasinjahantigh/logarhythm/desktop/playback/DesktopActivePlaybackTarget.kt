package com.yasinjahantigh.logarhythm.desktop.playback

import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher

enum class DesktopTargetSource {
    LOCAL,
    REMOTE_PEER,
    JAM_HOST
}

data class DesktopPlaybackTarget(
    val source: DesktopTargetSource,
    val title: String?,
    val artist: String?,
    val album: String?,
    val artworkHint: String?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val deviceId: String? = null,
    val deviceName: String? = null,
    val localMatchedTrack: Track? = null
) {
    val hasMedia: Boolean get() = !title.isNullOrBlank()
    val isRemote: Boolean get() = source != DesktopTargetSource.LOCAL && !deviceId.isNullOrBlank()
}

/**
 * Picks what the Floating Window (and taskbar/tray controls) should display and control:
 * 1. Explicit remote device selected in Connect, if any.
 * 2. Local playback when the laptop is actively playing.
 * 3. Actively playing phone/peer when the laptop is idle or paused.
 * 4. Paused local track if loaded.
 * 5. Active phone-hosted Live Jam when laptop has no local track yet.
 * 6. Most recently updated remote peer if laptop has nothing loaded.
 */
object DesktopActivePlaybackTarget {

    fun filterAndSortRemotePeers(
        devices: List<SyncDeviceSnapshot>?,
        selfDeviceId: String
    ): List<SyncDeviceSnapshot> {
        if (devices.isNullOrEmpty()) return emptyList()
        return devices
            .filter { it.deviceId != selfDeviceId && it.listeningState != null }
            .sortedWith(
                compareByDescending<SyncDeviceSnapshot> { it.listeningState?.isPlaying == true }
                    .thenByDescending { it.listeningState?.updatedAtMs ?: 0L }
            )
    }

    fun select(
        localTrack: Track?,
        localIsPlaying: Boolean,
        localPositionMs: Long,
        localDurationMs: Long,
        localTracks: List<Track>,
        remotePeers: List<SyncDeviceSnapshot>,
        controlledRemotePeer: SyncDeviceSnapshot?,
        activeJam: SyncJamSession?,
        jamRole: SyncJamRole,
        jamClockOffsetMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        hasJamMissingTrack: Boolean = false,
        jamFallbackArtworkUrl: String? = null
    ): DesktopPlaybackTarget {
        val explicitRemote = controlledRemotePeer?.listeningState?.let { ls ->
            val matched = matchLocalTrack(localTracks, ls.artist, ls.title, ls.durationMs)
            DesktopPlaybackTarget(
                source = DesktopTargetSource.REMOTE_PEER,
                title = ls.title,
                artist = ls.artist,
                album = ls.album,
                artworkHint = matched?.artworkUri ?: ls.artworkUrl.takeIf { it.startsWith("https://") },
                isPlaying = ls.isPlaying,
                positionMs = ls.estimatedPositionMs(nowMs),
                durationMs = ls.durationMs.coerceAtLeast(1L),
                deviceId = controlledRemotePeer.deviceId,
                deviceName = controlledRemotePeer.deviceName,
                localMatchedTrack = matched
            )
        }
        if (explicitRemote != null) return explicitRemote

        if (localTrack != null && localIsPlaying) {
            return localTarget(localTrack, true, localPositionMs, localDurationMs)
        }

        val playingPeer = remotePeers.firstOrNull { it.listeningState?.isPlaying == true }
        if (playingPeer?.listeningState != null) {
            val ls = playingPeer.listeningState!!
            val matched = matchLocalTrack(localTracks, ls.artist, ls.title, ls.durationMs)
            return DesktopPlaybackTarget(
                source = DesktopTargetSource.REMOTE_PEER,
                title = ls.title,
                artist = ls.artist,
                album = ls.album,
                artworkHint = matched?.artworkUri ?: ls.artworkUrl.takeIf { it.startsWith("https://") },
                isPlaying = ls.isPlaying,
                positionMs = ls.estimatedPositionMs(nowMs),
                durationMs = ls.durationMs.coerceAtLeast(1L),
                deviceId = playingPeer.deviceId,
                deviceName = playingPeer.deviceName,
                localMatchedTrack = matched
            )
        }

        if (activeJam != null && jamRole != SyncJamRole.HOST && (localTrack == null || hasJamMissingTrack)) {
            val matched = matchLocalTrack(localTracks, activeJam.track.artist, activeJam.track.title, activeJam.track.durationMs)
            return DesktopPlaybackTarget(
                source = DesktopTargetSource.JAM_HOST,
                title = activeJam.track.title,
                artist = activeJam.track.artist,
                album = activeJam.track.album,
                artworkHint = matched?.artworkUri
                    ?: jamFallbackArtworkUrl?.takeIf { it.isNotBlank() }
                    ?: activeJam.track.artworkUrl.takeIf { it.startsWith("https://") },
                isPlaying = activeJam.isPlaying,
                positionMs = activeJam.expectedPositionMs(nowMs + jamClockOffsetMs),
                durationMs = activeJam.track.durationMs.coerceAtLeast(1L),
                deviceId = activeJam.hostDeviceId,
                deviceName = activeJam.hostDeviceName,
                localMatchedTrack = matched
            )
        }

        if (localTrack != null) {
            return localTarget(localTrack, localIsPlaying, localPositionMs, localDurationMs)
        }

        if (activeJam != null && jamRole != SyncJamRole.HOST) {
            val matched = matchLocalTrack(localTracks, activeJam.track.artist, activeJam.track.title, activeJam.track.durationMs)
            return DesktopPlaybackTarget(
                source = DesktopTargetSource.JAM_HOST,
                title = activeJam.track.title,
                artist = activeJam.track.artist,
                album = activeJam.track.album,
                artworkHint = matched?.artworkUri
                    ?: jamFallbackArtworkUrl?.takeIf { it.isNotBlank() }
                    ?: activeJam.track.artworkUrl.takeIf { it.startsWith("https://") },
                isPlaying = activeJam.isPlaying,
                positionMs = activeJam.expectedPositionMs(nowMs + jamClockOffsetMs),
                durationMs = activeJam.track.durationMs.coerceAtLeast(1L),
                deviceId = activeJam.hostDeviceId,
                deviceName = activeJam.hostDeviceName,
                localMatchedTrack = matched
            )
        }

        val recentPeer = remotePeers.firstOrNull { it.listeningState != null }
        if (recentPeer?.listeningState != null) {
            val ls = recentPeer.listeningState!!
            val matched = matchLocalTrack(localTracks, ls.artist, ls.title, ls.durationMs)
            return DesktopPlaybackTarget(
                source = DesktopTargetSource.REMOTE_PEER,
                title = ls.title,
                artist = ls.artist,
                album = ls.album,
                artworkHint = matched?.artworkUri ?: ls.artworkUrl.takeIf { it.startsWith("https://") },
                isPlaying = ls.isPlaying,
                positionMs = ls.estimatedPositionMs(nowMs),
                durationMs = ls.durationMs.coerceAtLeast(1L),
                deviceId = recentPeer.deviceId,
                deviceName = recentPeer.deviceName,
                localMatchedTrack = matched
            )
        }

        return DesktopPlaybackTarget(
            source = DesktopTargetSource.LOCAL,
            title = null,
            artist = null,
            album = null,
            artworkHint = null,
            isPlaying = false,
            positionMs = 0L,
            durationMs = 0L
        )
    }

    private fun localTarget(
        track: Track,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long
    ): DesktopPlaybackTarget = DesktopPlaybackTarget(
        source = DesktopTargetSource.LOCAL,
        title = track.title,
        artist = track.artist,
        album = track.album,
        artworkHint = track.artworkUri,
        isPlaying = isPlaying,
        positionMs = positionMs,
        durationMs = (durationMs.takeIf { it > 0L } ?: track.durationMs).coerceAtLeast(1L),
        localMatchedTrack = track
    )

    private fun matchLocalTrack(
        localTracks: List<Track>,
        artist: String,
        title: String,
        durationMs: Long
    ): Track? {
        if (localTracks.isEmpty() || title.isBlank()) return null
        val mid = SyncTrackMatcher.buildIndex(localTracks).match(artist, title, durationMs).localTrackId
        return mid?.let { id -> localTracks.firstOrNull { it.id == id } }
    }
}
