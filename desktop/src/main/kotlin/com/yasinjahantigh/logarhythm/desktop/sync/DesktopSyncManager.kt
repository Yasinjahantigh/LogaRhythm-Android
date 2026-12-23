package com.yasinjahantigh.logarhythm.desktop.sync

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.yasinjahantigh.logarhythm.data.download.metadata.MetadataResolver
import com.yasinjahantigh.logarhythm.data.sources.LrclibLyricsSource
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPlatformUtils
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSyncEntityMetadata
import com.yasinjahantigh.logarhythm.desktop.download.DesktopDownloadManager
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopPlaybackController
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMatchScorer
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMismatch
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.JamFallbackDisplay
import com.yasinjahantigh.logarhythm.domain.sync.SyncCatalogSource
import com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncErrorKind
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackTagRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningHistoryEntry
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPairingPayload
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncProtocol
import com.yasinjahantigh.logarhythm.domain.sync.SyncRemoteCommand
import com.yasinjahantigh.logarhythm.domain.sync.SyncEntityIdentity
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountDevice
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountSummary
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckOutcome
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncCursorAckRequest
import com.yasinjahantigh.logarhythm.domain.sync.SyncIncrementalPullResponse
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomDiff
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomDiff.toJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackDiffItem
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedPlaylistRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.awt.image.BufferedImage
import kotlin.math.abs

data class DesktopPeerHistoryItem(
    val key: String,
    val entry: SyncListeningHistoryEntry,
    val fromDeviceName: String,
    val fromPlatform: SyncPlatform,
    val matchedLocalTrackId: String?,
    val isDownloading: Boolean
)

private enum class RemoteTrackQueueResult {
    ALREADY_AVAILABLE,
    ALREADY_ACTIVE,
    QUEUED,
    NOT_QUEUED
}

data class DesktopSyncState(
    val room: SyncRoomSnapshot? = null,
    val activePairCode: String? = null,
    val pairCodeExpiresAtMs: Long = 0L,
    val isBusy: Boolean = false,
    val isSyncingNow: Boolean = false,
    val lastError: SyncErrorKind? = null,
    val lastErrorDetail: String? = null,
    val connectionState: SyncConnectionState = SyncConnectionState.UNPAIRED,
    val consecutiveFailures: Int = 0,
    val isAccountBusy: Boolean = false,
    val isAccountSyncing: Boolean = false,
    val revealedRecoveryCode: String? = null,
    val accountDevices: List<SyncAccountDevice> = emptyList(),
    val accountSummary: SyncAccountSummary? = null,
    val quickLoginCode: com.yasinjahantigh.logarhythm.domain.sync.SyncQuickLoginCode? = null,
    val accountError: String? = null,
    val accountNotice: String? = null,
    val activeJam: SyncJamSession? = null,
    val jamRole: SyncJamRole = SyncJamRole.NONE,
    val jamClockOffsetMs: Long = 0L,
    val jamMissingTrack: SyncJamTrack? = null,
    val jamMissingQueueTracks: List<SyncJamTrack> = emptyList(),
    val jamFallbackDisplay: JamFallbackDisplay? = null,
    val autoDownloadJamQueue: Boolean = false,
    val jamMissingOnPeers: List<String> = emptyList(),
    val jamNextMissingOnPeers: List<String> = emptyList(),
    val jamNextMissingTitle: String? = null,
    val jamPendingAutoPlay: Boolean = false,
    val isJamBusy: Boolean = false,
    val downloadingKeys: Set<String> = emptySet(),
    val diffTracks: List<SyncTrackDiffItem> = emptyList(),
    val peerPlaylists: List<SyncedPlaylistRef> = emptyList(),
    val peerHistory: List<DesktopPeerHistoryItem> = emptyList()
)

internal fun desktopPeerDiffSignature(
    devices: List<SyncDeviceSnapshot>,
    selfDeviceId: String
): List<List<Any?>> = devices
    .filter { it.deviceId != selfDeviceId }
    .map { peer ->
        listOf(
            peer.deviceId,
            peer.tracks.hashCode(),
            peer.playlists.hashCode(),
            peer.favorites.hashCode(),
            peer.recentHistory.hashCode()
        )
    }

class DesktopSyncManager(
    private val apiClient: SyncApiClient,
    private val database: DesktopDatabase,
    private val settingsStore: DesktopSettingsStore,
    private val playbackController: DesktopPlaybackController,
    private val downloadManager: DesktopDownloadManager,
    private val scope: CoroutineScope,
    private val appVersion: String = "3.0.0",
    private val metadataResolver: MetadataResolver? = null,
    private val lrclibLyricsSource: LrclibLyricsSource? = null
) {
    private val _state = MutableStateFlow(DesktopSyncState())
    val state: StateFlow<DesktopSyncState> = _state.asStateFlow()

    private var pollJob: Job? = null
    private var playbackJob: Job? = null
    private var jamHostJob: Job? = null
    private var jamEventJob: Job? = null
    private var jamListenerJob: Job? = null
    private var jamFallbackJob: Job? = null

    private var lastFullSyncAtMs = 0L
    private var lastJamHostPushAtMs = 0L

    @Volatile
    private var localStopLatchUntilMs = 0L

    private fun updateConnectionHealth(
        isPaired: Boolean,
        success: Boolean,
        errorKind: SyncErrorKind? = null,
        detail: String? = null
    ) {
        _state.update { st ->
            if (!isPaired) {
                st.copy(
                    connectionState = SyncConnectionState.UNPAIRED,
                    consecutiveFailures = 0,
                    lastError = null,
                    lastErrorDetail = null
                )
            } else if (success) {
                st.copy(
                    connectionState = SyncConnectionState.CONNECTED,
                    consecutiveFailures = 0,
                    lastError = null,
                    lastErrorDetail = null
                )
            } else {
                val failures = st.consecutiveFailures + 1
                val conn = if (failures >= 3 || errorKind == SyncErrorKind.UNAUTHORIZED) {
                    SyncConnectionState.DISCONNECTED
                } else {
                    SyncConnectionState.DEGRADED
                }
                st.copy(
                    connectionState = conn,
                    consecutiveFailures = failures,
                    lastError = errorKind,
                    lastErrorDetail = detail
                )
            }
        }
    }
    private var lastJamHostPosMs = 0L
    private var lastJamHostPlaying: Boolean? = null
    private var lastJamHostTrackKey: String? = null

    @Volatile
    private var remoteApplyLatchUntilMs: Long = 0L

    @Volatile
    private var localPushLatchUntilMs: Long = 0L

    @Volatile
    private var pendingAutoPlayJamKey: String? = null

    @Volatile
    private var lastAppliedJamRev: Long = 0L

    @Volatile
    private var lastProcessedRoomMetadataKey: String? = null

    private var cachedMatcherKey: Pair<List<Track>, List<String>>? = null
    private var cachedMatcherIndex: SyncTrackMatcher.Index? = null

    private fun getOrBuildMatcher(
        localTracks: List<Track>,
        downloads: List<com.yasinjahantigh.logarhythm.domain.model.DownloadItem> = database.downloads.value
    ): SyncTrackMatcher.Index {
        val activeKeys = downloads.filter { it.isActive }.map { "${it.id}:${it.artist}:${it.title}" }
        val key = localTracks to activeKeys
        val existing = cachedMatcherIndex
        if (existing != null && cachedMatcherKey == key) return existing
        return SyncTrackMatcher.buildIndex(localTracks, emptyList(), downloads).also {
            cachedMatcherKey = key
            cachedMatcherIndex = it
        }
    }

    private suspend fun applyIncrementalPull(
        roomId: String,
        deviceId: String,
        room: SyncRoomSnapshot,
        delta: SyncIncrementalPullResponse
    ): Boolean {
        val cfg = settingsStore.current
        val selfSnapshot = room.devices.firstOrNull { it.deviceId == deviceId }
        if (delta.fullSnapshotRequired && selfSnapshot == null) {
            _state.update {
                it.copy(lastErrorDetail = "Server required a full sync snapshot but omitted this device.")
            }
            return false
        }
        val fullSnapshotTrackEntityIds = if (delta.fullSnapshotRequired && cfg.syncLibraryTracks) {
            selfSnapshot?.tracks?.mapNotNull { it.entityId?.takeIf(String::isNotBlank) }?.toSet()
        } else null
        val fullSnapshotPlaylistEntityIds = if (delta.fullSnapshotRequired && cfg.syncPlaylists) {
            selfSnapshot?.playlists?.mapNotNull { it.entityId?.takeIf(String::isNotBlank) }?.toSet()
        } else null
        val fullSnapshotFavoriteEntityIds = if (delta.fullSnapshotRequired && cfg.syncPlaylists) {
            selfSnapshot?.let { device ->
                (device.favorites + device.tracks.filter { it.isFavorite })
                    .mapNotNull { it.entityId?.takeIf(String::isNotBlank) }
                    .toSet()
            }
        } else null

        try {
            database.applySyncDeltaAndAdvanceCursor(
                roomId = roomId,
                deviceId = deviceId,
                delta = delta,
                fullSnapshotTrackEntityIds = fullSnapshotTrackEntityIds,
                fullSnapshotPlaylistEntityIds = fullSnapshotPlaylistEntityIds,
                fullSnapshotFavoriteEntityIds = fullSnapshotFavoriteEntityIds
            )
        } catch (error: Exception) {
            _state.update {
                it.copy(
                    lastError = SyncErrorKind.SERVER_ERROR,
                    lastErrorDetail = "Could not apply sync delta: ${error.message ?: error.javaClass.simpleName}"
                )
            }
            return false
        }

        return when (val ack = apiClient.acknowledgeSyncCursor(
            baseUrl = activeBaseUrl(),
            roomSecret = settingsStore.current.syncRoomSecret ?: return false,
            acknowledgment = SyncCursorAckRequest(
                roomId = roomId,
                deviceId = deviceId,
                cursor = delta.nextCursor
            )
        )) {
            is SyncApiResult.Success -> true
            is SyncApiResult.Failure -> {
                _state.update {
                    it.copy(
                        lastError = ack.kind,
                        lastErrorDetail = ack.detail ?: "Could not acknowledge sync cursor ${delta.nextCursor}."
                    )
                }
                false
            }
        }
    }

    private fun toSyncedTrackRef(track: Track, isFavorite: Boolean): SyncedTrackRef {
        val metadata = database.trackSyncMetadata(track.id)
        return SyncedTrackRef(
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            isFavorite = isFavorite,
            mood = track.mood,
            vibe = track.vibe,
            entityId = metadata?.entityId,
            revision = metadata?.revision
        )
    }

    private fun matchLocalTrack(
        ref: SyncedTrackRef,
        localTracks: List<Track>,
        matcher: SyncTrackMatcher.Index = getOrBuildMatcher(localTracks),
        localTrackIds: Set<String>? = null
    ): String? {
        val entityId = ref.entityId?.takeIf { it.isNotBlank() }
        val exactMatch = entityId?.let(database::findTrackIdBySyncEntityId)
            ?.takeIf { localId ->
                if (localTrackIds != null) localId in localTrackIds
                else localTracks.any { it.id == localId }
            }
        if (exactMatch != null) return exactMatch

        val fallbackId = matcher.match(ref.artist, ref.title, ref.durationMs).localTrackId ?: return null
        val existingEntityId = database.trackSyncMetadata(fallbackId)?.entityId
        return if (entityId == null || existingEntityId.isNullOrBlank() || existingEntityId == entityId) {
            fallbackId
        } else {
            null
        }
    }

    private fun rememberTrackSyncMetadata(ref: SyncedTrackRef, localTrackId: String) {
        val entityId = ref.entityId?.takeIf { it.isNotBlank() } ?: return
        val current = database.trackSyncMetadata(localTrackId)
        if (!current?.entityId.isNullOrBlank() && current?.entityId != entityId) return
        database.setTrackSyncMetadata(
            localTrackId,
            DesktopSyncEntityMetadata(
                entityId = entityId,
                revision = listOfNotNull(current?.revision, ref.revision).maxOrNull(),
                cursor = listOfNotNull(current?.cursor, ref.cursor).maxOrNull()
            )
        )
    }

    private fun rememberPlaylistSyncMetadata(ref: SyncedPlaylistRef, playlistId: Long) {
        val entityId = ref.entityId?.takeIf { it.isNotBlank() } ?: return
        val current = database.playlistSyncMetadata(playlistId)
        if (!current?.entityId.isNullOrBlank() && current?.entityId != entityId) return
        database.setPlaylistSyncMetadata(
            playlistId,
            DesktopSyncEntityMetadata(
                entityId = entityId,
                revision = listOfNotNull(current?.revision, ref.revision).maxOrNull(),
                cursor = listOfNotNull(current?.cursor, ref.cursor).maxOrNull()
            )
        )
    }

    private fun rememberRoomEntityMetadata(room: SyncRoomSnapshot) {
        val localTracks = database.tracks.value
        val localTrackIds = localTracks.mapTo(HashSet(localTracks.size * 2)) { it.id }
        val matcher = getOrBuildMatcher(localTracks)
        val localPlaylists = database.playlists.value
        for (device in room.devices) {
            val trackRefs = device.tracks + device.favorites + device.playlists.flatMap { it.tracks }
            for (ref in trackRefs) {
                matchLocalTrack(ref, localTracks, matcher, localTrackIds)?.let { localId ->
                    rememberTrackSyncMetadata(ref, localId)
                }
            }
            for (ref in device.playlists) {
                val mappedId = ref.entityId?.let(database::findPlaylistIdBySyncEntityId)
                val fallback = localPlaylists.firstOrNull { it.name.trim().equals(ref.name.trim(), ignoreCase = true) }?.id
                val localId = mappedId ?: fallback
                if (localId != null) {
                    val current = database.playlistSyncMetadata(localId)
                    if (ref.entityId.isNullOrBlank() || current?.entityId.isNullOrBlank() || current?.entityId == ref.entityId) {
                        rememberPlaylistSyncMetadata(ref, localId)
                    }
                }
            }
        }
    }

    init {
        scope.launch {
            val selfId = settingsStore.current.syncDeviceId
            combine(
                _state,
                database.tracks,
                database.downloads
            ) { st, localTracks, downloads ->
                val room = st.room
                val activeJam = st.activeJam
                val peerDiffSig = desktopPeerDiffSignature(room?.devices.orEmpty(), selfId)
                val activeDlKeys = downloads.filter { it.isActive }.map { "${it.id}:${it.artist}:${it.title}" }
                val jamSig = activeJam?.let { "${it.rev}:${it.track.artist}:${it.track.title}:${it.queueIndex}:${it.queue.size}" }
                Triple(room to activeJam, localTracks to downloads, Triple(peerDiffSig, activeDlKeys, jamSig))
            }.distinctUntilChanged { old, new ->
                old.second.first == new.second.first &&
                    old.third == new.third &&
                    (old.first.first == null) == (new.first.first == null)
            }.collect { (roomAndJam, localAndDownloads, _) ->
                val (room, activeJam) = roomAndJam
                val (localTracks, downloads) = localAndDownloads
                if (room == null) {
                    _state.update {
                        it.copy(
                            diffTracks = emptyList(),
                            peerPlaylists = emptyList(),
                            peerHistory = emptyList(),
                            jamMissingOnPeers = emptyList()
                        )
                    }

                    return@collect
                }
                val peers = room.devices.filter { it.deviceId != selfId }
                val index = getOrBuildMatcher(localTracks, downloads)
                val diff = SyncRoomDiff.computeRoomDiff(
                    peers = peers,
                    matcher = index,
                    activeJam = activeJam,
                    downloadingKeys = _state.value.downloadingKeys,
                    localTrackEntityIds = database.trackSyncEntityIds()
                )
                val mergedHistory = diff.peerHistory.map { h ->
                    DesktopPeerHistoryItem(
                        key = h.key,
                        entry = h.entry,
                        fromDeviceName = h.fromDeviceName,
                        fromPlatform = h.fromPlatform,
                        matchedLocalTrackId = h.matchedLocalTrackId,
                        isDownloading = h.isDownloading
                    )
                }

                _state.update {
                    it.copy(
                        diffTracks = diff.diffTracks,
                        peerPlaylists = diff.peerPlaylists,
                        peerHistory = mergedHistory,
                        jamMissingOnPeers = diff.jamMissingSummary.missingOnPeers,
                        jamNextMissingOnPeers = diff.jamMissingSummary.nextMissingOnPeers,
                        jamNextMissingTitle = diff.jamMissingSummary.nextMissingTitle
                    )
                }

                // Auto-play Jam track as soon as a requested download completes and scans in
                val autoKey = pendingAutoPlayJamKey
                if (activeJam != null && autoKey != null && _state.value.jamRole != SyncJamRole.NONE) {
                    val jamKey = SyncTrackMatcher.trackKey(activeJam.track.artist, activeJam.track.title)
                    if (jamKey == autoKey && index.match(activeJam.track.artist, activeJam.track.title, activeJam.track.durationMs).localTrackId != null) {
                        pendingAutoPlayJamKey = null
                        _state.update { it.copy(jamMissingTrack = null, jamPendingAutoPlay = false) }
                        applyJamToPlayer(activeJam, _state.value.jamClockOffsetMs)
                    }
                }
            }
        }
        startLoops()
    }

    private fun peerOwnsTrack(peerTracks: List<SyncedTrackRef>, artist: String, title: String, durationMs: Long): Boolean =
        DesktopSyncHelpers.peerOwnsTrack(peerTracks, artist, title, durationMs)

    private fun activeBaseUrl(): String =
        apiClient.resolveBaseUrl(settingsStore.current.syncCustomServerBaseUrl)

    suspend fun createRoom(): Boolean {
        val cfg = settingsStore.current
        _state.update { it.copy(isBusy = true, lastError = null, lastErrorDetail = null) }
        return when (val res = apiClient.createRoom(
            baseUrl = activeBaseUrl(),
            deviceId = cfg.syncDeviceId,
            deviceName = cfg.syncDeviceName.ifBlank { DesktopPlatformUtils.osFallbackDeviceName() },
            appVersion = appVersion
        )) {
            is SyncApiResult.Success -> {
                settingsStore.update {
                    it.copy(
                        syncRoomId = res.data.roomId,
                        syncRoomSecret = res.data.roomSecret,
                        syncLastSyncedAtMs = res.data.serverTimeMs
                    )
                }
                _state.update {
                    it.copy(
                        room = res.data.room,
                        activePairCode = res.data.pairCode,
                        pairCodeExpiresAtMs = res.data.pairCodeExpiresAtMs,
                        isBusy = false
                    )
                }
                syncNow(includeLibrary = true)
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isBusy = false, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun joinRoom(rawInput: String): Boolean {
        val payload = SyncPairingPayload.parse(rawInput)
        if (payload == null || !payload.isValid) {
            _state.update { it.copy(lastError = SyncErrorKind.INVALID_INPUT, lastErrorDetail = "Invalid pair code or link") }
            return false
        }
        val cfg = settingsStore.current
        val targetBase = payload.baseUrl?.takeIf { it.startsWith("https://") } ?: activeBaseUrl()
        _state.update { it.copy(isBusy = true, lastError = null, lastErrorDetail = null) }
        return when (val res = apiClient.joinRoom(
            baseUrl = targetBase,
            payload = payload,
            deviceId = cfg.syncDeviceId,
            deviceName = cfg.syncDeviceName.ifBlank { DesktopPlatformUtils.osFallbackDeviceName() },
            appVersion = appVersion
        )) {
            is SyncApiResult.Success -> {
                settingsStore.update {
                    it.copy(
                        syncRoomId = res.data.roomId,
                        syncRoomSecret = res.data.roomSecret,
                        syncCustomServerBaseUrl = payload.baseUrl ?: it.syncCustomServerBaseUrl,
                        syncLastSyncedAtMs = res.data.serverTimeMs
                    )
                }
                _state.update {
                    it.copy(
                        room = res.data.room,
                        activePairCode = null,
                        pairCodeExpiresAtMs = 0L,
                        isBusy = false
                    )
                }
                syncNow(includeLibrary = true)
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isBusy = false, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun requestNewInviteCode(): Boolean {
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId ?: return false
        val secret = cfg.syncRoomSecret ?: return false
        _state.update { it.copy(isBusy = true, lastError = null) }
        return when (val res = apiClient.requestInviteCode(activeBaseUrl(), roomId, secret)) {
            is SyncApiResult.Success -> {
                _state.update {
                    it.copy(
                        activePairCode = res.data.pairCode,
                        pairCodeExpiresAtMs = res.data.pairCodeExpiresAtMs,
                        isBusy = false
                    )
                }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isBusy = false, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun leaveRoom() {
        stopJamJobs()
        pendingAutoPlayJamKey = null
        lastProcessedRoomMetadataKey = null
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId
        val secret = cfg.syncRoomSecret
        if (!roomId.isNullOrBlank() && !secret.isNullOrBlank()) {
            runCatching { apiClient.leaveRoom(activeBaseUrl(), roomId, secret, cfg.syncDeviceId) }
        }
        settingsStore.update {
            it.copy(syncRoomId = null, syncRoomSecret = null, syncLastSyncedAtMs = 0L)
        }
        _state.value = DesktopSyncState()
    }

    suspend fun syncNow(includeLibrary: Boolean = true): Boolean {
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId ?: return false
        val secret = cfg.syncRoomSecret ?: return false
        _state.update { it.copy(isSyncingNow = true, lastError = null) }

        val listening = if (cfg.syncListeningState) buildListeningState() else null
        val favIds = database.favoriteIds.value
        val allTracks = database.tracks.value
        val recentHistory = if (cfg.syncListeningState) buildRecentHistory(allTracks) else null
        val playEvents = if (includeLibrary) database.buildLocalSyncPlayEvents(cfg.syncDeviceId, 1000) else null

        val trackRefs = if (includeLibrary) {
            if (cfg.syncLibraryTracks) {
                allTracks.take(1500).map { t -> toSyncedTrackRef(t, t.id in favIds) }
            } else emptyList()
        } else null

        val playlistRefs = if (includeLibrary) {
            if (cfg.syncPlaylists) {
                val map = database.playlistTracks.value
                database.playlists.value.take(80).map { pl ->
                    val tracks = map[pl.id].orEmpty().take(300).map { t ->
                        toSyncedTrackRef(t, t.id in favIds)
                    }
                    val metadata = database.playlistSyncMetadata(pl.id)
                    SyncedPlaylistRef(
                        name = pl.name,
                        tracks = tracks,
                        entityId = metadata?.entityId,
                        revision = metadata?.revision
                    )
                }
            } else emptyList()
        } else null

        val favRefs = if (includeLibrary) {
            if (cfg.syncPlaylists) {
                allTracks.filter { it.id in favIds }.take(500).map { t -> toSyncedTrackRef(t, true) }
            } else emptyList()
        } else null

        val playlistSnapshotComplete: Boolean? = if (includeLibrary && cfg.syncPlaylists) {
            database.playlists.value.size < 80
        } else null

        return when (val res = apiClient.push(
            baseUrl = activeBaseUrl(),
            roomId = roomId,
            roomSecret = secret,
            deviceId = cfg.syncDeviceId,
            deviceName = cfg.syncDeviceName.ifBlank { DesktopPlatformUtils.osFallbackDeviceName() },
            appVersion = appVersion,
            listeningState = listening,
            clearListeningState = !cfg.syncListeningState || listening == null,
            recentHistory = recentHistory,
            playEvents = playEvents,
            tracks = trackRefs,
            playlists = playlistRefs,
            favorites = favRefs,
            protocolVersion = SyncProtocol.PROTOCOL_VERSION,
            capabilities = SyncProtocol.capabilities,
            playlistSnapshotComplete = playlistSnapshotComplete
        )) {
            is SyncApiResult.Success -> {
                if (includeLibrary) lastFullSyncAtMs = System.currentTimeMillis()
                settingsStore.update { it.copy(syncLastSyncedAtMs = res.data.serverTimeMs) }
                _state.update { it.copy(room = res.data.room, isSyncingNow = false) }
                updateConnectionHealth(isPaired = true, success = true)
                onRoomReceived(res.data.room)
                handleIncomingCommands(res.data.pendingCommands)
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isSyncingNow = false) }
                updateConnectionHealth(isPaired = true, success = false, errorKind = res.kind, detail = res.detail)
                false
            }
        }
    }

    suspend fun pullOnly() {
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId ?: return
        val secret = cfg.syncRoomSecret ?: return
        val cursor = database.syncCursor(roomId, cfg.syncDeviceId)
        when (val res = apiClient.pull(
            baseUrl = activeBaseUrl(),
            roomId = roomId,
            roomSecret = secret,
            deviceId = cfg.syncDeviceId,
            protocolVersion = SyncProtocol.PROTOCOL_VERSION,
            capabilities = SyncProtocol.capabilities,
            afterCursor = cursor
        )) {
            is SyncApiResult.Success -> {
                _state.update { it.copy(room = res.data.room) }
                onRoomReceived(res.data.room)
                val applied = res.data.incrementalPull?.let { delta ->
                    applyIncrementalPull(roomId, cfg.syncDeviceId, res.data.room, delta)
                } ?: true
                if (applied) {
                    settingsStore.update { it.copy(syncLastSyncedAtMs = res.data.serverTimeMs) }
                }
                updateConnectionHealth(
                    isPaired = true,
                    success = applied,
                    errorKind = if (applied) null else SyncErrorKind.SERVER_ERROR,
                    detail = if (applied) null else _state.value.lastErrorDetail
                )
                handleIncomingCommands(res.data.pendingCommands)
            }
            is SyncApiResult.Failure -> {
                updateConnectionHealth(isPaired = true, success = false, errorKind = res.kind, detail = res.detail)
            }
        }
    }

    private suspend fun handleIncomingCommands(commands: List<SyncRemoteCommand>) {
        if (commands.isEmpty()) return
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId ?: return
        val roomSecret = cfg.syncRoomSecret ?: return
        for (cmd in commands) {
            val savedOutcome = database.syncCommandReceipt(roomId, cfg.syncDeviceId, cmd.commandId)
            val outcome = savedOutcome ?: applyIncomingCommand(cmd)
            if (savedOutcome == null && outcome != SyncCommandAckOutcome.RETRYABLE) {
                database.storeSyncCommandReceipt(roomId, cfg.syncDeviceId, cmd.commandId, outcome)
            }
            when (val ack = apiClient.acknowledgeRemoteCommand(
                baseUrl = activeBaseUrl(),
                roomSecret = roomSecret,
                acknowledgment = SyncCommandAckRequest(
                    roomId = roomId,
                    commandId = cmd.commandId,
                    targetDeviceId = cmd.targetDeviceId,
                    outcome = outcome
                )
            )) {
                is SyncApiResult.Success -> Unit
                is SyncApiResult.Failure -> updateConnectionHealth(
                    isPaired = true,
                    success = false,
                    errorKind = ack.kind,
                    detail = ack.detail ?: "Could not acknowledge remote command ${cmd.commandId}."
                )
            }
        }
    }

    private suspend fun applyIncomingCommand(cmd: SyncRemoteCommand): SyncCommandAckOutcome {
        return try {
            when (cmd.command.lowercase()) {
                "play" -> {
                    playbackController.resume()
                    SyncCommandAckOutcome.APPLIED
                }
                "pause" -> {
                    playbackController.pause()
                    SyncCommandAckOutcome.APPLIED
                }
                "toggle" -> {
                    playbackController.togglePlayPause()
                    SyncCommandAckOutcome.APPLIED
                }
                "next" -> {
                    playbackController.playNext(false)
                    SyncCommandAckOutcome.APPLIED
                }
                "previous" -> {
                    playbackController.playPrevious()
                    SyncCommandAckOutcome.APPLIED
                }
                "seek" -> {
                    playbackController.seekTo(cmd.positionMs)
                    SyncCommandAckOutcome.APPLIED
                }
                "play_track", "add_to_queue", "download_track" -> {
                    val jamTrack = cmd.track ?: return SyncCommandAckOutcome.REJECTED
                    val ref = jamTrack.toTrackRef()
                    val localTracks = database.tracks.value
                    val matchedId = SyncTrackMatcher.buildIndex(localTracks)
                        .match(jamTrack.artist, jamTrack.title, jamTrack.durationMs).localTrackId
                    val localTrack = matchedId?.let { id -> localTracks.firstOrNull { it.id == id } }
                    when (cmd.command.lowercase()) {
                        "play_track" -> {
                            if (localTrack != null) {
                                playbackController.play(listOf(localTrack), 0)
                                if (cmd.positionMs > 1_000L) playbackController.seekTo(cmd.positionMs)
                                SyncCommandAckOutcome.APPLIED
                            } else {
                                when (requestMissingTrack(ref)) {
                                    RemoteTrackQueueResult.QUEUED,
                                    RemoteTrackQueueResult.ALREADY_ACTIVE -> SyncCommandAckOutcome.ACCEPTED
                                    RemoteTrackQueueResult.ALREADY_AVAILABLE -> {
                                        val refreshed = database.tracks.value.firstOrNull {
                                            it.id == SyncTrackMatcher.buildIndex(database.tracks.value)
                                                .match(jamTrack.artist, jamTrack.title, jamTrack.durationMs).localTrackId
                                        }
                                        if (refreshed == null) SyncCommandAckOutcome.RETRYABLE else {
                                            playbackController.play(listOf(refreshed), 0)
                                            SyncCommandAckOutcome.APPLIED
                                        }
                                    }
                                    RemoteTrackQueueResult.NOT_QUEUED -> SyncCommandAckOutcome.RETRYABLE
                                }
                            }
                        }
                        "add_to_queue" -> {
                            if (localTrack != null) {
                                playbackController.addToQueue(localTrack)
                                SyncCommandAckOutcome.APPLIED
                            } else {
                                when (requestMissingTrack(ref)) {
                                    RemoteTrackQueueResult.QUEUED,
                                    RemoteTrackQueueResult.ALREADY_ACTIVE -> SyncCommandAckOutcome.ACCEPTED
                                    RemoteTrackQueueResult.ALREADY_AVAILABLE -> SyncCommandAckOutcome.RETRYABLE
                                    RemoteTrackQueueResult.NOT_QUEUED -> SyncCommandAckOutcome.RETRYABLE
                                }
                            }
                        }
                        else -> when (requestMissingTrack(ref)) {
                            RemoteTrackQueueResult.ALREADY_AVAILABLE -> SyncCommandAckOutcome.APPLIED
                            RemoteTrackQueueResult.QUEUED,
                            RemoteTrackQueueResult.ALREADY_ACTIVE -> SyncCommandAckOutcome.ACCEPTED
                            RemoteTrackQueueResult.NOT_QUEUED -> SyncCommandAckOutcome.RETRYABLE
                        }
                    }
                }
                "play_queue_index" -> {
                    val idx = cmd.positionMs.toInt()
                    val queue = playbackController.queue.value
                    if (idx !in queue.indices) return SyncCommandAckOutcome.REJECTED
                    playbackController.play(queue, idx)
                    SyncCommandAckOutcome.APPLIED
                }
                else -> SyncCommandAckOutcome.UNSUPPORTED
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _state.update {
                it.copy(
                    lastError = SyncErrorKind.SERVER_ERROR,
                    lastErrorDetail = "Remote command ${cmd.commandId} failed: ${error.message ?: error.javaClass.simpleName}"
                )
            }
            SyncCommandAckOutcome.RETRYABLE
        }
    }

    private fun roomMetadataKey(room: SyncRoomSnapshot, localTracksCount: Int, syncPlaylists: Boolean): String {
        val sb = StringBuilder(256)
        sb.append(room.roomId).append('|').append(localTracksCount).append('|').append(syncPlaylists)
        for (dev in room.devices) {
            sb.append(';')
                .append(dev.deviceId).append(':')
                .append(dev.tracks.size).append(',')
                .append(dev.favorites.size).append(',')
                .append(dev.playlists.size).append(',')
                .append(dev.playlists.sumOf { it.tracks.size }).append(',')
                .append(dev.playEvents.size).append(',')
                .append(dev.playEvents.lastOrNull()?.timestamp ?: 0L).append(',')
                .append(dev.playEvents.maxOfOrNull { it.timestamp } ?: 0L).append(',')
                .append(dev.tracks.count { it.isFavorite })
        }
        return sb.toString()
    }

    private fun onRoomReceived(room: SyncRoomSnapshot) {
        val cfg = settingsStore.current
        val localTracks = database.tracks.value
        val metadataKey = roomMetadataKey(room, localTracks.size, cfg.syncPlaylists)
        if (metadataKey == lastProcessedRoomMetadataKey) return
        lastProcessedRoomMetadataKey = metadataKey

        rememberRoomEntityMetadata(room)
        val selfId = cfg.syncDeviceId
        val peers = room.devices.filter { it.deviceId != selfId }
        if (peers.isEmpty()) return

        // 1. Merge peer play events for shared Listening Statistics parity
        val incomingEvents = peers.flatMap { it.playEvents }
        if (incomingEvents.isNotEmpty()) {
            database.mergeRemotePlayEvents(selfId, incomingEvents)
        }

        // 2. Auto-sync Liked Songs (favorites) across devices
        if (cfg.syncPlaylists && localTracks.isNotEmpty()) {
            val favIds = database.favoriteIds.value
            val localTrackIds = localTracks.mapTo(HashSet(localTracks.size * 2)) { it.id }
            val matcher = getOrBuildMatcher(localTracks)
            for (peer in peers) {
                val refs = peer.favorites + peer.tracks.filter { it.isFavorite }
                for (ref in refs) {
                    val localId = matchLocalTrack(ref, localTracks, matcher, localTrackIds) ?: continue
                    if (localId !in favIds) {
                        database.setFavorite(localId, true)
                    }
                }
            }
        }
    }

    suspend fun sendDeviceCommand(
        targetDeviceId: String,
        command: String,
        positionMs: Long = 0L,
        track: SyncJamTrack? = null
    ): Boolean {
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId ?: return false
        val secret = cfg.syncRoomSecret ?: return false
        // Optimistically reflect play/pause/seek in local peer snapshot so UI responds immediately.
        val nowMs = System.currentTimeMillis()
        _state.update { st ->
            val currentRoom = st.room ?: return@update st
            val updatedDevices = currentRoom.devices.map { dev ->
                if (dev.deviceId != targetDeviceId) dev
                else {
                    val ls = dev.listeningState ?: return@map dev
                    val nextLs = when (command.lowercase()) {
                        "play" -> ls.copy(isPlaying = true, updatedAtMs = nowMs)
                        "pause" -> ls.copy(positionMs = ls.estimatedPositionMs(nowMs), isPlaying = false, updatedAtMs = nowMs)
                        "toggle" -> ls.copy(positionMs = ls.estimatedPositionMs(nowMs), isPlaying = !ls.isPlaying, updatedAtMs = nowMs)
                        "seek" -> ls.copy(positionMs = positionMs.coerceAtLeast(0L), updatedAtMs = nowMs)
                        else -> ls
                    }
                    dev.copy(listeningState = nextLs)
                }
            }
            st.copy(room = currentRoom.copy(devices = updatedDevices))
        }
        val res = apiClient.sendRemoteCommand(
            baseUrl = activeBaseUrl(),
            roomId = roomId,
            roomSecret = secret,
            fromDeviceId = cfg.syncDeviceId,
            fromDeviceName = cfg.syncDeviceName.ifBlank { DesktopPlatformUtils.osFallbackDeviceName() },
            targetDeviceId = targetDeviceId,
            command = command,
            positionMs = positionMs,
            track = track
        )
        if (res is SyncApiResult.Success) {
            delay(450L)
            pullOnly()
            return true
        }
        return false
    }

    suspend fun handoffFromPeer(
        peerDeviceId: String,
        listening: SyncListeningState,
        matchedLocalTrackId: String?
    ): Boolean {
        val started = listenAlong(listening, matchedLocalTrackId)
        if (started && listening.isPlaying) {
            sendDeviceCommand(peerDeviceId, "pause")
        }
        return started
    }

    suspend fun downloadMissingTrack(track: SyncedTrackRef) {
        requestMissingTrack(track)
    }

    private suspend fun requestMissingTrack(track: SyncedTrackRef): RemoteTrackQueueResult {
        val key = SyncEntityIdentity.trackFallbackKey(track.artist, track.title)
        val localTracks = database.tracks.value
        val index = getOrBuildMatcher(localTracks, database.downloads.value)
        if (matchLocalTrack(track, localTracks, index) != null) return RemoteTrackQueueResult.ALREADY_AVAILABLE
        if (index.isDownloading(track.artist, track.title)) return RemoteTrackQueueResult.ALREADY_ACTIVE
        if (index.match(track.artist, track.title, track.durationMs).folderName != null) {
            return RemoteTrackQueueResult.NOT_QUEUED
        }
        _state.update { it.copy(downloadingKeys = it.downloadingKeys + key) }
        try {
            val catalog = settingsStore.current.syncPreferredCatalog
            val source = if (catalog == SyncCatalogSource.DEEZER) DownloadSource.DEEZER else DownloadSource.ITUNES
            val syntheticId = "sync_${key.hashCode().toUInt()}"
            downloadManager.enqueue(
                DownloadSearchResult(
                    id = syntheticId,
                    title = track.title,
                    artist = track.artist,
                    source = source,
                    url = "https://music.apple.com/song/$syntheticId",
                    durationMs = track.durationMs,
                    thumbnailUrl = null,
                    kind = DownloadResultKind.TRACK,
                    album = track.album
                )
            )
            return RemoteTrackQueueResult.QUEUED
        } finally {
            _state.update { it.copy(downloadingKeys = it.downloadingKeys - key) }
        }
    }

    suspend fun downloadAllMissing() {
        val missing = _state.value.diffTracks.filter { !it.isOwnedLocally }.take(50)
        for (item in missing) {
            downloadMissingTrack(item.track)
        }
    }

    fun importPeerPlaylist(peerPlaylist: SyncedPlaylistRef): Int {
        val playlistId = peerPlaylist.entityId?.let(database::findPlaylistIdBySyncEntityId)
            ?: database.createPlaylist(peerPlaylist.name)
        rememberPlaylistSyncMetadata(peerPlaylist, playlistId)
        val localTracks = database.tracks.value
        val index = getOrBuildMatcher(localTracks)
        var added = 0
        for (ref in peerPlaylist.tracks) {
            val localId = matchLocalTrack(ref, localTracks, index) ?: continue
            rememberTrackSyncMetadata(ref, localId)
            database.addTrackToPlaylist(playlistId, localId)
            added++
        }
        return added
    }

    suspend fun listenAlong(listening: SyncListeningState, matchedLocalTrackId: String?): Boolean {
        val tracks = database.tracks.value
        val matcher = SyncTrackMatcher.buildIndex(tracks)
        val track = if (matchedLocalTrackId != null) {
            tracks.firstOrNull { it.id == matchedLocalTrackId }
        } else {
            val id = matcher.match(listening.artist, listening.title, listening.durationMs).localTrackId
            tracks.firstOrNull { it.id == id }
        } ?: return false

        val mappedQueue = if (listening.queue.size > 1) {
            listening.queue.mapNotNull { qt ->
                matcher.match(qt.artist, qt.title, qt.durationMs).localTrackId?.let { id ->
                    tracks.firstOrNull { it.id == id }
                }
            }
        } else emptyList()
        val playQueue = if (mappedQueue.any { it.id == track.id }) mappedQueue else listOf(track)
        val playIdx = playQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        playbackController.play(playQueue, playIdx)
        val targetPos = listening.estimatedPositionMs()
        if (targetPos > 1_200L && (track.durationMs <= 0L || targetPos < track.durationMs - 1_500L)) {
            delay(220L)
            playbackController.seekTo(targetPos)
        }
        if (!listening.isPlaying) {
            delay(100L)
            playbackController.pause()
        }
        return true
    }

    // ── Live Jam ──────────────────────────────────────────────────────────

    suspend fun startLiveJam(): Boolean {
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId ?: return false
        val secret = cfg.syncRoomSecret ?: return false
        val track = buildCurrentJamTrack() ?: return false

        _state.update { it.copy(isJamBusy = true, lastError = null) }
        localPushLatchUntilMs = System.currentTimeMillis() + 2_200L
        localStopLatchUntilMs = 0L
        val (jamQueue, jamQIdx, jamQOffset) = buildCurrentQueueSnapshot()
        val res = apiClient.pushJam(
            baseUrl = activeBaseUrl(),
            roomId = roomId,
            roomSecret = secret,
            deviceId = cfg.syncDeviceId,
            deviceName = cfg.syncDeviceName.ifBlank { DesktopPlatformUtils.osFallbackDeviceName() },
            action = "start",
            track = track,
            queue = jamQueue,
            queueIndex = jamQIdx,
            queueOffset = jamQOffset,
            isPlaying = playbackController.isPlaying.value,
            positionMs = playbackController.positionMs.value,
            playbackSpeed = playbackController.playbackSpeed.value,
            appVersion = appVersion
        )
        return when (res) {
            is SyncApiResult.Success -> {
                stopJamJobs()
                pendingAutoPlayJamKey = null
                lastAppliedJamRev = res.data.jam?.rev ?: 0L
                _state.update {
                    it.copy(
                        activeJam = res.data.jam,
                        jamRole = SyncJamRole.HOST,
                        jamClockOffsetMs = res.data.clockOffsetMs,
                        jamMissingTrack = null,
                        jamPendingAutoPlay = false,
                        isJamBusy = false
                    )
                }
                startJamSessionLoops(asHost = true)
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isJamBusy = false, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun joinLiveJam(): Boolean {
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId ?: return false
        val secret = cfg.syncRoomSecret ?: return false
        _state.update { it.copy(isJamBusy = true, lastError = null) }
        val res = apiClient.pullJam(activeBaseUrl(), roomId, secret)
        return when (res) {
            is SyncApiResult.Success -> {
                val jam = res.data.jam
                if (jam == null || !jam.isActive(res.data.serverTimeMs)) {
                    _state.update { it.copy(activeJam = null, jamRole = SyncJamRole.NONE, isJamBusy = false) }
                    return false
                }
                stopJamJobs()
                pendingAutoPlayJamKey = null
                lastAppliedJamRev = jam.rev
                val role = if (jam.hostDeviceId == cfg.syncDeviceId) SyncJamRole.HOST else SyncJamRole.LISTENER
                _state.update {
                    it.copy(
                        activeJam = jam,
                        jamRole = role,
                        jamClockOffsetMs = res.data.clockOffsetMs,
                        jamMissingTrack = null,
                        jamPendingAutoPlay = false,
                        isJamBusy = false
                    )
                }
                if (role == SyncJamRole.LISTENER) {
                    applyJamToPlayer(jam, res.data.clockOffsetMs)
                }
                startJamSessionLoops(asHost = role == SyncJamRole.HOST)
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isJamBusy = false, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun takeOverJamHost(): Boolean = startLiveJam()

    fun leaveLiveJam() {
        stopJamJobs()
        pendingAutoPlayJamKey = null
        lastAppliedJamRev = 0L
        _state.update { it.copy(jamRole = SyncJamRole.NONE, jamMissingTrack = null, jamPendingAutoPlay = false) }
    }

    suspend fun stopLiveJam(): Boolean {
        val wasListener = _state.value.jamRole == SyncJamRole.LISTENER
        stopJamJobs()
        pendingAutoPlayJamKey = null
        lastAppliedJamRev = 0L
        localStopLatchUntilMs = System.currentTimeMillis() + 3_500L
        if (wasListener && playbackController.isPlaying.value) {
            playbackController.pause()
        }
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId
        val secret = cfg.syncRoomSecret
        if (roomId.isNullOrBlank() || secret.isNullOrBlank()) {
            _state.update { it.copy(activeJam = null, jamRole = SyncJamRole.NONE, jamMissingTrack = null, jamPendingAutoPlay = false, isJamBusy = false) }
            return true
        }
        _state.update { it.copy(isJamBusy = true) }
        val res = apiClient.pushJam(
            baseUrl = activeBaseUrl(),
            roomId = roomId,
            roomSecret = secret,
            deviceId = cfg.syncDeviceId,
            deviceName = cfg.syncDeviceName.ifBlank { DesktopPlatformUtils.osFallbackDeviceName() },
            action = "stop",
            appVersion = appVersion
        )
        return when (res) {
            is SyncApiResult.Success -> {
                _state.update { it.copy(activeJam = null, jamRole = SyncJamRole.NONE, jamMissingTrack = null, jamPendingAutoPlay = false, isJamBusy = false) }
                updateConnectionHealth(isPaired = true, success = true)
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(activeJam = null, jamRole = SyncJamRole.NONE, jamMissingTrack = null, jamPendingAutoPlay = false, isJamBusy = false) }
                updateConnectionHealth(isPaired = true, success = false, errorKind = res.kind, detail = res.detail)
                false
            }
        }
    }

    suspend fun downloadJamTrack(autoPlayWhenReady: Boolean = true) {
        val missing = _state.value.jamMissingTrack ?: _state.value.activeJam?.track ?: return
        if (autoPlayWhenReady) {
            pendingAutoPlayJamKey = SyncTrackMatcher.trackKey(missing.artist, missing.title)
            _state.update { it.copy(jamPendingAutoPlay = true) }
        }
        downloadMissingTrack(missing.toTrackRef())
    }

    suspend fun skipJamToSharedTrack(): Boolean {
        val room = _state.value.room ?: return false
        val selfId = settingsStore.current.syncDeviceId
        val peersWithLibrary = room.devices.filter { it.deviceId != selfId && it.tracks.isNotEmpty() }
        val currentId = playbackController.currentTrack.value?.id
        val q = playbackController.queue.value
        val curIdx = playbackController.currentIndex.value
        val orderedCandidates = buildList {
            if (curIdx in q.indices && curIdx + 1 < q.size) addAll(q.subList(curIdx + 1, q.size))
            addAll(database.tracks.value)
        }.distinctBy { it.id }.filter { it.id != currentId }

        val shared = orderedCandidates.firstOrNull { local ->
            peersWithLibrary.all { peer ->
                peerOwnsTrack(peer.tracks, local.artist, local.title, local.durationMs)
            }
        } ?: return false

        val qIdx = q.indexOfFirst { it.id == shared.id }
        if (qIdx >= 0) {
            playbackController.play(q, qIdx)
        } else {
            playbackController.play(listOf(shared), 0)
        }
        if (_state.value.jamRole == SyncJamRole.NONE) {
            return startLiveJam()
        }
        pushJamUpdateNow()
        return true
    }

    fun buildQrBitmap(pairCode: String, sizePx: Int = 280): ImageBitmap? = runCatching {
        val uri = SyncPairingPayload.buildQrUri(pairCode, settingsStore.current.syncCustomServerBaseUrl)
        val matrix = QRCodeWriter().encode(
            uri,
            BarcodeFormat.QR_CODE,
            sizePx,
            sizePx,
            mapOf(EncodeHintType.MARGIN to 1)
        )
        val img = BufferedImage(sizePx, sizePx, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until sizePx) {
            for (x in 0 until sizePx) {
                img.setRGB(x, y, if (matrix[x, y]) 0xFF0E1013.toInt() else 0xFFFFFFFF.toInt())
            }
        }
        img.toComposeImageBitmap()
    }.getOrNull()

    private fun startLoops() {
        pollJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val cfg = settingsStore.current
                val paired = !cfg.syncRoomId.isNullOrBlank() && !cfg.syncRoomSecret.isNullOrBlank()
                if (paired && cfg.autoSyncForeground) {
                    val now = System.currentTimeMillis()
                    if (now - lastFullSyncAtMs > 5 * 60_000L || _state.value.room == null) {
                        syncNow(includeLibrary = true)
                    } else {
                        pullOnly()
                    }
                    if (_state.value.jamRole == SyncJamRole.NONE && System.currentTimeMillis() >= localStopLatchUntilMs) {
                        val res = apiClient.pullJam(activeBaseUrl(), cfg.syncRoomId!!, cfg.syncRoomSecret!!)
                        if (res is SyncApiResult.Success) {
                            val jam = res.data.jam?.takeIf { it.isActive(res.data.serverTimeMs) }
                            _state.update { it.copy(activeJam = jam, jamClockOffsetMs = res.data.clockOffsetMs) }
                        }
                    }
                } else if (!paired) {
                    updateConnectionHealth(isPaired = false, success = true)
                }
                val failures = _state.value.consecutiveFailures
                val stepDelay = when {
                    !paired -> 10_000L
                    failures >= 3 -> 6_000L
                    else -> 1_600L
                }
                delay(stepDelay)
            }
        }

        playbackJob = scope.launch(Dispatchers.IO) {
            combine(
                playbackController.currentTrack,
                playbackController.isPlaying,
                playbackController.seekRevision
            ) { t, playing, seekRev -> Triple(t?.id, playing, seekRev) }
                .distinctUntilChanged()
                .collect {
                    val cfg = settingsStore.current
                    if (cfg.syncRoomId.isNullOrBlank() || cfg.syncRoomSecret.isNullOrBlank()) return@collect
                    if (!cfg.autoSyncForeground || !cfg.syncListeningState) return@collect
                    delay(450L)
                    syncNow(includeLibrary = false)
                }
        }
    }

    private fun stopJamJobs() {
        jamHostJob?.cancel()
        jamHostJob = null
        jamEventJob?.cancel()
        jamEventJob = null
        jamListenerJob?.cancel()
        jamListenerJob = null
    }

    private suspend fun pushJamUpdateNow() {
        if (_state.value.jamRole == SyncJamRole.NONE) return
        val cfg = settingsStore.current
        val roomId = cfg.syncRoomId
        val secret = cfg.syncRoomSecret
        if (roomId.isNullOrBlank() || secret.isNullOrBlank()) {
            leaveLiveJam()
            return
        }
        val track = buildCurrentJamTrack() ?: return
        val now = System.currentTimeMillis()
        localPushLatchUntilMs = now + 2_000L
        val pos = playbackController.positionMs.value.coerceAtLeast(0L)
        val playing = playbackController.isPlaying.value
        val speed = playbackController.playbackSpeed.value
        val trackKey = playbackController.currentTrack.value?.let { "${it.id}|${it.title}|${it.artist}" }
        val (jamQueue, jamQIdx, jamQOffset) = buildCurrentQueueSnapshot()
        val res = apiClient.pushJam(
            baseUrl = activeBaseUrl(),
            roomId = roomId,
            roomSecret = secret,
            deviceId = cfg.syncDeviceId,
            deviceName = cfg.syncDeviceName.ifBlank { DesktopPlatformUtils.osFallbackDeviceName() },
            action = "update",
            track = track,
            queue = jamQueue,
            queueIndex = jamQIdx,
            queueOffset = jamQOffset,
            isPlaying = playing,
            positionMs = pos,
            playbackSpeed = speed,
            appVersion = appVersion
        )
        if (res is SyncApiResult.Success) {
            lastJamHostPushAtMs = now
            lastJamHostPosMs = pos
            lastJamHostPlaying = playing
            lastJamHostTrackKey = trackKey
            lastAppliedJamRev = res.data.jam?.rev ?: lastAppliedJamRev
            _state.update {
                it.copy(
                    activeJam = res.data.jam,
                    jamRole = SyncJamRole.HOST,
                    jamClockOffsetMs = res.data.clockOffsetMs
                )
            }
        }
    }

    fun setAutoDownloadJamQueue(enabled: Boolean) {
        _state.update { it.copy(autoDownloadJamQueue = enabled) }
    }

    private fun startJamSessionLoops(asHost: Boolean) {
        stopJamJobs()
        lastJamHostPushAtMs = System.currentTimeMillis()
        lastJamHostPosMs = playbackController.positionMs.value
        lastJamHostPlaying = playbackController.isPlaying.value
        lastJamHostTrackKey = playbackController.currentTrack.value?.let { "${it.id}|${it.title}|${it.artist}" }

        // Mutual shared-control observer: any local play/pause/seek/track/queue change updates Jam immediately
        jamEventJob = scope.launch(Dispatchers.IO) {
            var initialized = false
            combine(
                combine(
                    playbackController.currentTrack,
                    playbackController.isPlaying,
                    playbackController.seekRevision
                ) { track, playing, seekRev -> Triple(track, playing, seekRev) },
                combine(
                    playbackController.playbackSpeed,
                    playbackController.queue,
                    playbackController.currentIndex
                ) { speed, q, idx -> Triple(speed, q.map { it.id }, idx) }
            ) { left, right ->
                listOf(left.first?.id, left.first?.title, left.second, left.third, right.first, right.second, right.third)
            }.distinctUntilChanged().collect {
                if (!initialized) {
                    initialized = true
                    return@collect
                }
                if (_state.value.jamRole == SyncJamRole.NONE) return@collect
                if (System.currentTimeMillis() <= remoteApplyLatchUntilMs) return@collect
                // Only push if we have a local track (don't overwrite Jam while missing track)
                if (_state.value.jamMissingTrack != null) return@collect
                pushJamUpdateNow()
            }
        }

        // Fast seek detector for BOTH Host and Listener (+ heartbeat when HOST) so either side can scrub cleanly
        jamHostJob = scope.launch(Dispatchers.IO) {
            var prevTickPos = playbackController.positionMs.value.coerceAtLeast(0L)
            var prevTickAt = System.currentTimeMillis()
            while (isActive && _state.value.jamRole != SyncJamRole.NONE) {
                delay(1_000L)
                val now = System.currentTimeMillis()
                val pos = playbackController.positionMs.value.coerceAtLeast(0L)
                val playing = playbackController.isPlaying.value
                val speed = playbackController.playbackSpeed.value
                if (now <= remoteApplyLatchUntilMs || _state.value.jamMissingTrack != null) {
                    prevTickPos = pos
                    prevTickAt = now
                    continue
                }
                val dtTick = (now - prevTickAt).coerceAtLeast(0L)
                val expectedStepPos = if (playing) prevTickPos + (dtTick * speed).toLong() else prevTickPos
                val jumped = abs(pos - expectedStepPos) > 1_500L
                prevTickPos = pos
                prevTickAt = now

                val isHostNow = _state.value.jamRole == SyncJamRole.HOST
                val trackKey = playbackController.currentTrack.value?.let { "${it.id}|${it.title}|${it.artist}" }
                val dt = (now - lastJamHostPushAtMs).coerceAtLeast(0L)
                val changed = isHostNow && (trackKey != lastJamHostTrackKey || playing != lastJamHostPlaying)
                val heartbeat = isHostNow && dt >= 10_000L

                if (jumped || changed || heartbeat) {
                    pushJamUpdateNow()
                }
            }
        }

        // Poll server even if we're HOST? Yes! So if the OTHER device takes over control (shared Jam), we follow immediately!
        jamListenerJob = scope.launch(Dispatchers.IO) {
            while (isActive && _state.value.jamRole != SyncJamRole.NONE) {
                delay(1_000L)
                if (System.currentTimeMillis() < localPushLatchUntilMs) continue
                val cfg = settingsStore.current
                val roomId = cfg.syncRoomId
                val secret = cfg.syncRoomSecret
                if (roomId.isNullOrBlank() || secret.isNullOrBlank()) {
                    leaveLiveJam()
                    break
                }
                val res = apiClient.pullJam(activeBaseUrl(), roomId, secret)
                if (res is SyncApiResult.Success) {
                    val jam = res.data.jam
                    if (jam == null || !jam.isActive(res.data.serverTimeMs)) {
                        val wasListener = _state.value.jamRole == SyncJamRole.LISTENER
                        _state.update { it.copy(activeJam = null, jamRole = SyncJamRole.NONE, jamMissingTrack = null, jamPendingAutoPlay = false) }
                        if (wasListener && playbackController.isPlaying.value) {
                            playbackController.pause()
                        }
                        stopJamJobs()
                        break
                    }
                    if (System.currentTimeMillis() < localPushLatchUntilMs) continue
                    if (jam.rev > 0L && jam.rev < lastAppliedJamRev) continue
                    lastAppliedJamRev = jam.rev

                    val isSelfHost = jam.hostDeviceId == cfg.syncDeviceId
                    if (isSelfHost) {
                        if (_state.value.jamRole != SyncJamRole.HOST) {
                            _state.update { it.copy(activeJam = jam, jamRole = SyncJamRole.HOST, jamClockOffsetMs = res.data.clockOffsetMs) }
                            startJamSessionLoops(asHost = true)
                            break
                        } else {
                            _state.update { it.copy(activeJam = jam, jamClockOffsetMs = res.data.clockOffsetMs) }
                        }
                    } else {
                        if (_state.value.jamRole == SyncJamRole.HOST) {
                            // Peer took DJ control — seamlessly switch to listener mode
                            _state.update { it.copy(activeJam = jam, jamRole = SyncJamRole.LISTENER, jamClockOffsetMs = res.data.clockOffsetMs) }
                            applyJamToPlayer(jam, res.data.clockOffsetMs)
                            startJamSessionLoops(asHost = false)
                            break
                        } else {
                            _state.update { it.copy(activeJam = jam, jamClockOffsetMs = res.data.clockOffsetMs) }
                            applyJamToPlayer(jam, res.data.clockOffsetMs)
                        }
                    }
                }
            }
        }
    }

    suspend fun downloadUpcomingJamTrack(track: SyncJamTrack) {
        downloadMissingTrack(track.toTrackRef())
    }

    private fun fetchJamFallbackDisplay(track: SyncJamTrack) {
        val current = _state.value.jamFallbackDisplay
        if (current != null &&
            SyncTrackMatcher.trackKey(current.track.artist, current.track.title) ==
            SyncTrackMatcher.trackKey(track.artist, track.title)
        ) {
            return
        }
        jamFallbackJob?.cancel()
        _state.update {
            it.copy(
                jamFallbackDisplay = JamFallbackDisplay(
                    track = track,
                    artworkUrl = track.artworkUrl.ifBlank { null },
                    lyrics = null,
                    isLoading = true
                )
            )
        }
        jamFallbackJob = scope.launch(Dispatchers.IO) {
            val resolvedArt = track.artworkUrl.takeIf { it.isNotBlank() } ?: runCatching {
                metadataResolver?.resolve(track.title, track.artist, track.durationMs)?.artworkUrl
            }.getOrNull()
            val resolvedLyrics = runCatching {
                val query = LyricsQuery(
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs
                )
                val res = lrclibLyricsSource?.search(query) ?: return@runCatching null
                val scored = res.candidates
                    .map { cand -> cand to LyricsMatchScorer.match(query, cand) }
                    .filter { (cand, score) ->
                        !cand.lyrics.isEmpty && score.confident &&
                            !(cand.isSynced && LyricsMismatch.isLikely(cand.lyrics.lines, track.durationMs))
                    }
                scored.filter { it.first.isSynced }.maxByOrNull { it.second.total }?.first?.lyrics
                    ?: scored.maxByOrNull { it.second.total }?.first?.lyrics
            }.getOrNull()
            _state.update { st ->
                if (st.jamMissingTrack == null) st
                else st.copy(
                    jamFallbackDisplay = JamFallbackDisplay(
                        track = track,
                        artworkUrl = resolvedArt,
                        lyrics = resolvedLyrics,
                        isLoading = false
                    )
                )
            }
        }
    }

    private suspend fun applyJamToPlayer(jam: SyncJamSession, clockOffsetMs: Long) {
        val localTracks = database.tracks.value
        val matcher = getOrBuildMatcher(localTracks)
        val missingQueue = jam.queue
            .drop((jam.queueIndex + 1).coerceAtLeast(0))
            .filter { qt -> matcher.match(qt.artist, qt.title, qt.durationMs).localTrackId == null }
        val match = matcher.match(jam.track.artist, jam.track.title, jam.track.durationMs)
        val matchedTrack: Track? = match.localTrackId?.let { id -> localTracks.firstOrNull { it.id == id } }
        if (matchedTrack == null) {
            _state.update { it.copy(jamMissingTrack = jam.track, jamMissingQueueTracks = missingQueue) }
            if (playbackController.isPlaying.value) {
                playbackController.pause()
            }
            fetchJamFallbackDisplay(jam.track)
            return
        }
        jamFallbackJob?.cancel()
        _state.update {
            it.copy(
                jamMissingTrack = null,
                jamMissingQueueTracks = missingQueue,
                jamFallbackDisplay = null,
                jamPendingAutoPlay = false
            )
        }
        if (_state.value.autoDownloadJamQueue && missingQueue.isNotEmpty()) {
            val nextMissing = missingQueue.first()
            val key = SyncTrackMatcher.trackKey(nextMissing.artist, nextMissing.title)
            if (key.isNotBlank() && key !in _state.value.downloadingKeys) {
                scope.launch { downloadMissingTrack(nextMissing.toTrackRef()) }
            }
        }
        pendingAutoPlayJamKey = null

        val mappedQueue = if (jam.queue.size > 1) {
            jam.queue.mapNotNull { qt ->
                matcher.match(qt.artist, qt.title, qt.durationMs).localTrackId?.let { id ->
                    localTracks.firstOrNull { it.id == id }
                }
            }
        } else emptyList()
        val playQueue = if (mappedQueue.any { it.id == matchedTrack.id }) mappedQueue else listOf(matchedTrack)
        val playIdx = playQueue.indexOfFirst { it.id == matchedTrack.id }.coerceAtLeast(0)

        val current = playbackController.currentTrack.value
        val nowServerMs = System.currentTimeMillis() + clockOffsetMs
        val targetPos = jam.expectedPositionMs(nowServerMs)

        remoteApplyLatchUntilMs = System.currentTimeMillis() + 1_400L

        if (current == null || current.id != matchedTrack.id) {
            playbackController.play(playQueue, playIdx)
            if (targetPos > 1_000L && (matchedTrack.durationMs <= 0L || targetPos < matchedTrack.durationMs - 1_500L)) {
                playbackController.seekTo(targetPos)
            }
            if (!jam.isPlaying) {
                playbackController.pause()
            }
            return
        }

        if (playQueue.size > 1 && playbackController.queue.value.map { it.id } != playQueue.map { it.id }) {
            playbackController.replaceQueueKeepingCurrent(playQueue, playIdx)
        }

        val localPlaying = playbackController.isPlaying.value
        if (jam.isPlaying && !localPlaying) playbackController.resume()
        else if (!jam.isPlaying && localPlaying) playbackController.pause()

        val localPos = playbackController.positionMs.value
        if (abs(localPos - targetPos) > 1_200L) {
            val safeTarget = if (matchedTrack.durationMs > 0L) {
                targetPos.coerceIn(0L, (matchedTrack.durationMs - 1_000L).coerceAtLeast(0L))
            } else {
                targetPos.coerceAtLeast(0L)
            }
            playbackController.seekTo(safeTarget)
        }
    }

    private fun buildCurrentQueueSnapshot(): Triple<List<SyncJamTrack>, Int, Int> {
        val snap = SyncRoomDiff.sliceJamQueueSnapshot(playbackController.queue.value, playbackController.currentIndex.value)
        return Triple(snap.tracks, snap.relativeIndex, snap.offset)
    }

    private fun buildListeningState(): SyncListeningState? {
        val track = playbackController.currentTrack.value ?: return null
        if (track.title.isBlank()) return null
        val dur = playbackController.durationMs.value.takeIf { it > 0L } ?: track.durationMs
        val (queueSlice, relIdx, queueOffset) = buildCurrentQueueSnapshot()
        return SyncListeningState(
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = dur.coerceAtLeast(0L),
            positionMs = playbackController.positionMs.value.coerceAtLeast(0L),
            isPlaying = playbackController.isPlaying.value,
            updatedAtMs = System.currentTimeMillis(),
            queue = queueSlice,
            queueIndex = relIdx,
            queueOffset = queueOffset
        )
    }

    private fun buildRecentHistory(tracks: List<Track>): List<SyncListeningHistoryEntry> {
        val byId = tracks.associateBy { it.id }
        val seen = HashSet<String>()
        val out = ArrayList<SyncListeningHistoryEntry>(25)
        for (ev in database.playEvents.value) {
            val t = byId[ev.trackId] ?: continue
            if (t.title.isBlank()) continue
            val key = SyncTrackMatcher.trackKey(t.artist, t.title)
            if (!seen.add(key)) continue
            out += SyncListeningHistoryEntry(
                title = t.title,
                artist = t.artist,
                album = t.album,
                durationMs = t.durationMs,
                positionMs = ev.listenedMs.coerceIn(0L, t.durationMs.coerceAtLeast(0L)),
                playedAtMs = ev.timestamp
            )
            if (out.size >= 25) break
        }
        return out
    }

    private fun buildCurrentJamTrack(): SyncJamTrack? {
        val track = playbackController.currentTrack.value ?: return null
        if (track.title.isBlank()) return null
        val dur = playbackController.durationMs.value.takeIf { it > 0L } ?: track.durationMs
        return SyncJamTrack(
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = dur.coerceAtLeast(0L)
        )
    }

    // ── Spotify-Style & Offline-First Cloud Account ─────────────────────────────

    fun clearAccountMessages() {
        _state.update { it.copy(accountError = null, accountNotice = null) }
    }

    private fun saveDesktopSession(s: SyncAccountSession, revealRecovery: Boolean) {
        settingsStore.update { cur ->
            cur.copy(
                syncAccountId = s.accountId,
                syncAccountAuthToken = s.authToken.ifBlank { cur.syncAccountAuthToken },
                syncAccountRecoveryCode = s.recoveryCode.ifBlank { cur.syncAccountRecoveryCode },
                syncAccountEmail = s.optionalEmail.ifBlank { null },
                syncAccountUsername = s.username.ifBlank { cur.syncAccountUsername },
                syncAccountDisplayName = s.displayName.ifBlank { cur.syncAccountDisplayName },
                syncAccountAvatarColor = s.avatarColor.ifBlank { cur.syncAccountAvatarColor },
                syncAccountBio = s.bio.ifBlank { null },
                syncAccountHasPassword = s.hasPassword,
                syncLastAccountSyncAtMs = 0L
            )
        }
        _state.update {
            it.copy(
                isAccountBusy = false,
                accountError = null,
                revealedRecoveryCode = if (revealRecovery && s.recoveryCode.isNotBlank()) s.recoveryCode else null
            )
        }
    }

    private fun desktopDeviceName(): String {
        val cfg = settingsStore.current
        return cfg.syncDeviceName.ifBlank { cfg.syncAccountDisplayName.orEmpty() }
            .ifBlank { DesktopPlatformUtils.osFallbackDeviceName() }
    }

    suspend fun registerAccount(username: String, password: String, displayName: String, avatarColor: String = "#D6B36E", email: String = ""): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        val cfg = settingsStore.current
        return when (val res = apiClient.registerAccount(
            baseUrl = activeBaseUrl(),
            username = username,
            password = password,
            displayName = displayName,
            avatarColor = avatarColor,
            optionalEmail = email,
            deviceId = cfg.syncDeviceId,
            deviceName = desktopDeviceName()
        )) {
            is SyncApiResult.Success -> {
                saveDesktopSession(res.data, revealRecovery = true)
                scope.launch(Dispatchers.IO) { syncAccountNow(silent = true); refreshAccountProfile() }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun loginAccount(identifier: String, password: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        val cfg = settingsStore.current
        return when (val res = apiClient.loginAccount(
            baseUrl = activeBaseUrl(),
            identifier = identifier,
            password = password,
            deviceId = cfg.syncDeviceId,
            deviceName = desktopDeviceName()
        )) {
            is SyncApiResult.Success -> {
                saveDesktopSession(res.data, revealRecovery = false)
                scope.launch(Dispatchers.IO) { syncAccountNow(silent = false); refreshAccountProfile() }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun claimQuickLogin(code: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        val cfg = settingsStore.current
        return when (val res = apiClient.claimQuickLogin(
            baseUrl = activeBaseUrl(),
            code = code,
            deviceId = cfg.syncDeviceId,
            deviceName = desktopDeviceName()
        )) {
            is SyncApiResult.Success -> {
                saveDesktopSession(res.data, revealRecovery = false)
                scope.launch(Dispatchers.IO) { syncAccountNow(silent = false); refreshAccountProfile() }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                false
            }
        }
    }

    suspend fun startQuickLogin(): Boolean {
        val token = settingsStore.current.syncAccountAuthToken ?: return false
        return when (val res = apiClient.startQuickLogin(activeBaseUrl(), token)) {
            is SyncApiResult.Success -> { _state.update { it.copy(quickLoginCode = res.data) }; true }
            is SyncApiResult.Failure -> { _state.update { it.copy(accountError = res.detail ?: res.kind.name) }; false }
        }
    }

    fun dismissQuickLoginCode() { _state.update { it.copy(quickLoginCode = null) } }

    suspend fun refreshAccountProfile() {
        val token = settingsStore.current.syncAccountAuthToken ?: return
        when (val res = apiClient.fetchAccountMe(activeBaseUrl(), token)) {
            is SyncApiResult.Success -> {
                val d = res.data
                settingsStore.update {
                    it.copy(
                        syncAccountUsername = d.session.username.ifBlank { null },
                        syncAccountDisplayName = d.session.displayName.ifBlank { null },
                        syncAccountAvatarColor = d.session.avatarColor.ifBlank { null },
                        syncAccountBio = d.session.bio.ifBlank { null },
                        syncAccountEmail = d.session.optionalEmail.ifBlank { null },
                        syncAccountHasPassword = d.session.hasPassword
                    )
                }
                _state.update { it.copy(accountDevices = d.devices, accountSummary = d.summary) }
            }
            is SyncApiResult.Failure -> Unit
        }
    }

    suspend fun requestPasswordReset(identifier: String, contact: String, note: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        return when (val res = apiClient.requestPasswordReset(activeBaseUrl(), identifier, contact, note)) {
            is SyncApiResult.Success -> {
                _state.update { it.copy(isAccountBusy = false, accountNotice = "reset_requested") }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                false
            }
        }
    }

    suspend fun completePasswordReset(identifier: String, resetCode: String, newPassword: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        val cfg = settingsStore.current
        return when (val res = apiClient.completePasswordReset(
            baseUrl = activeBaseUrl(),
            identifier = identifier,
            resetCode = resetCode,
            newPassword = newPassword,
            deviceId = cfg.syncDeviceId,
            deviceName = desktopDeviceName()
        )) {
            is SyncApiResult.Success -> {
                saveDesktopSession(res.data, revealRecovery = false)
                scope.launch(Dispatchers.IO) { syncAccountNow(silent = false); refreshAccountProfile() }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                false
            }
        }
    }

    suspend fun revokeAccountDevice(tokenPrefix: String) {
        val token = settingsStore.current.syncAccountAuthToken ?: return
        if (apiClient.revokeAccountDevice(activeBaseUrl(), token, tokenPrefix) is SyncApiResult.Success) {
            refreshAccountProfile()
        }
    }

    suspend fun createAccount(optionalEmail: String = ""): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, lastError = null, lastErrorDetail = null) }
        val cfg = settingsStore.current
        return when (val res = apiClient.createAccount(
            baseUrl = activeBaseUrl(),
            deviceId = cfg.syncDeviceId,
            deviceName = desktopDeviceName(),
            optionalEmail = optionalEmail
        )) {
            is SyncApiResult.Success -> {
                saveDesktopSession(res.data, revealRecovery = true)
                scope.launch(Dispatchers.IO) { syncAccountNow(silent = true) }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun recoverAccount(recoveryCode: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, lastError = null, lastErrorDetail = null) }
        val cfg = settingsStore.current
        return when (val res = apiClient.recoverAccount(
            baseUrl = activeBaseUrl(),
            recoveryCode = recoveryCode,
            deviceId = cfg.syncDeviceId,
            deviceName = desktopDeviceName()
        )) {
            is SyncApiResult.Success -> {
                saveDesktopSession(res.data, revealRecovery = false)
                syncAccountNow(silent = false)
                refreshAccountProfile()
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    fun signOutAccount(allDevices: Boolean = false) {
        val token = settingsStore.current.syncAccountAuthToken
        if (!token.isNullOrBlank()) {
            scope.launch(Dispatchers.IO) {
                runCatching { apiClient.logoutAccount(activeBaseUrl(), token, allDevices = allDevices) }
            }
        }
        settingsStore.update {
            it.copy(
                syncAccountId = null,
                syncAccountAuthToken = null,
                syncAccountRecoveryCode = null,
                syncAccountEmail = null,
                syncAccountUsername = null,
                syncAccountDisplayName = null,
                syncAccountAvatarColor = null,
                syncAccountBio = null,
                syncAccountHasPassword = false,
                syncLastAccountSyncAtMs = 0L
            )
        }
        _state.update {
            it.copy(
                revealedRecoveryCode = null,
                accountDevices = emptyList(),
                accountSummary = null,
                quickLoginCode = null,
                isAccountBusy = false,
                isAccountSyncing = false
            )
        }
    }

    suspend fun syncAccountNow(silent: Boolean = false): Boolean {
        val cfg = settingsStore.current
        val token = cfg.syncAccountAuthToken
        if (cfg.syncAccountId.isNullOrBlank() || token.isNullOrBlank()) return false
        _state.update { it.copy(isAccountSyncing = true) }
        val allTracks = database.tracks.value
        val favIds = database.favoriteIds.value
        val favRefs = allTracks.filter { it.id in favIds }.take(500).map { t ->
            SyncedTrackRef(t.title, t.artist, t.album, t.durationMs, isFavorite = true)
        }
        val plMap = database.playlistTracks.value
        val playlists = database.playlists.value.take(80).map { pl ->
            val tracks = plMap[pl.id].orEmpty().take(300).map { t ->
                SyncedTrackRef(t.title, t.artist, t.album, t.durationMs)
            }
            SyncedPlaylistRef(pl.name, tracks)
        }
        val events = database.buildLocalSyncPlayEvents(cfg.syncDeviceId, 1000)
            .filter { it.timestamp > cfg.syncLastAccountSyncAtMs }
        val tags = allTracks.filter { it.mood.isNotBlank() || it.vibe.isNotBlank() }.take(500).map { t ->
            SyncTrackTagRef(
                title = t.title,
                artist = t.artist,
                album = t.album,
                durationMs = t.durationMs,
                mood = t.mood,
                vibe = t.vibe,
                updatedAtMs = t.dateModified.coerceAtLeast(1L)
            )
        }
        return when (val res = apiClient.syncAccountDelta(
            baseUrl = activeBaseUrl(),
            authToken = token,
            deviceId = cfg.syncDeviceId,
            sinceMs = cfg.syncLastAccountSyncAtMs,
            playlists = playlists,
            favorites = favRefs,
            playEvents = events,
            trackTags = tags
        )) {
            is SyncApiResult.Success -> {
                val delta = res.data
                if (delta.playEvents.isNotEmpty()) {
                    database.mergeRemotePlayEvents(cfg.syncDeviceId, delta.playEvents)
                }
                if (allTracks.isNotEmpty()) {
                    val matcher = getOrBuildMatcher(allTracks)
                    if (delta.favorites.isNotEmpty()) {
                        for (fav in delta.favorites) {
                            matchLocalTrack(fav, allTracks, matcher)?.let { id ->
                                rememberTrackSyncMetadata(fav, id)
                                if (id !in favIds) database.setFavorite(id, true)
                            }
                        }
                    }

                    if (delta.playlists.isNotEmpty()) {
                        val existingByName = database.playlists.value.associateBy { it.name.trim().lowercase() }
                        val existingTracksMap = database.playlistTracks.value
                        for (remotePl in delta.playlists) {
                            val cleanName = remotePl.name.trim()
                            if (cleanName.isBlank()) continue
                            val matchedIds = remotePl.tracks.mapNotNull { ref ->
                                matchLocalTrack(ref, allTracks, matcher)?.also { localId ->
                                    rememberTrackSyncMetadata(ref, localId)
                                }
                            }.distinct()
                            if (matchedIds.isEmpty()) continue
                            val mappedPlaylistId = remotePl.entityId?.let(database::findPlaylistIdBySyncEntityId)
                            val existingPl = mappedPlaylistId?.let { mappedId ->
                                database.playlists.value.firstOrNull { it.id == mappedId }
                            } ?: existingByName[cleanName.lowercase()]
                            val targetId = existingPl?.id ?: database.createPlaylist(cleanName)
                            rememberPlaylistSyncMetadata(remotePl, targetId)
                            val existingTrackIds = if (existingPl != null) {
                                existingTracksMap[targetId].orEmpty().map { it.id }.toSet()
                            } else emptySet()
                            for (tid in matchedIds) {
                                if (tid !in existingTrackIds) {
                                    database.addTrackToPlaylist(targetId, tid)
                                }
                            }
                        }
                    }
                    if (delta.trackTags.isNotEmpty()) {
                        val byId = allTracks.associateBy { it.id }
                        for (tag in delta.trackTags) {
                            val localId = matcher.match(tag.artist, tag.title, tag.durationMs).localTrackId ?: continue
                            val local = byId[localId] ?: continue
                            val merged = SyncRoomDiff.resolveTrackTagMerge(
                                localMood = local.mood,
                                localVibe = local.vibe,
                                localDateModified = local.dateModified,
                                incoming = tag
                            ) ?: continue
                            val nextModified = maxOf(local.dateModified, tag.updatedAtMs)
                            database.updateTrackMoodVibe(local.id, merged.first, merged.second, nextModified)
                        }
                    }
                }
                val hasUnappliedLibraryData = allTracks.isEmpty() && (
                    delta.favorites.isNotEmpty() ||
                        delta.playlists.isNotEmpty() ||
                        delta.trackTags.isNotEmpty() ||
                        delta.deletedFavorites.isNotEmpty() ||
                        delta.deletedPlaylists.isNotEmpty()
                    )
                if (!hasUnappliedLibraryData) {
                    settingsStore.update { it.copy(syncLastAccountSyncAtMs = delta.serverTimeMs) }
                }
                _state.update { it.copy(isAccountSyncing = false) }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update {
                    if (silent) it.copy(isAccountSyncing = false)
                    else it.copy(isAccountSyncing = false, lastError = res.kind, lastErrorDetail = res.detail)
                }
                false
            }
        }
    }
}
