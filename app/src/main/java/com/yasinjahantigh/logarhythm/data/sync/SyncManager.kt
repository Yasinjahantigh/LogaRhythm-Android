package com.yasinjahantigh.logarhythm.data.sync

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import com.yasinjahantigh.logarhythm.BuildConfig
import com.yasinjahantigh.logarhythm.data.analytics.AppLog
import com.yasinjahantigh.logarhythm.data.analytics.InstallReporter
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.download.metadata.DeezerClient
import com.yasinjahantigh.logarhythm.data.download.metadata.ItunesClient
import com.yasinjahantigh.logarhythm.data.download.metadata.MetadataResolver
import com.yasinjahantigh.logarhythm.data.room.SyncPendingActionDao
import com.yasinjahantigh.logarhythm.data.room.SyncPendingActionEntity
import com.yasinjahantigh.logarhythm.data.room.MusicDatabase
import com.yasinjahantigh.logarhythm.data.room.SyncCursorEntity
import com.yasinjahantigh.logarhythm.data.room.SyncEntityMappingEntity
import com.yasinjahantigh.logarhythm.data.room.SyncPendingCommandAckEntity
import com.yasinjahantigh.logarhythm.data.room.SyncAppliedTombstoneEntity
import com.yasinjahantigh.logarhythm.data.room.SyncProtocolStateDao
import com.yasinjahantigh.logarhythm.data.room.toPendingAction
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckOutcome
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckRequest
import com.yasinjahantigh.logarhythm.data.sources.LrclibLyricsSource
import com.yasinjahantigh.logarhythm.domain.download.DownloadMetadataMerge
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMatchScorer
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMismatch
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.DownloadRepository
import com.yasinjahantigh.logarhythm.domain.repository.PlaylistRepository
import com.yasinjahantigh.logarhythm.domain.repository.StatsRepository
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import com.yasinjahantigh.logarhythm.domain.sync.JamFallbackDisplay
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountDevice
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncAccountSummary
import com.yasinjahantigh.logarhythm.domain.sync.SyncQuickLoginCode
import com.yasinjahantigh.logarhythm.domain.sync.SyncCatalogSource
import com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState
import com.yasinjahantigh.logarhythm.domain.sync.SyncErrorKind
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningHistoryEntry
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPairingPayload
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlayEventDto
import com.yasinjahantigh.logarhythm.domain.sync.SyncPreferences
import com.yasinjahantigh.logarhythm.domain.sync.SyncProtocol
import com.yasinjahantigh.logarhythm.domain.sync.SyncRemoteCommand
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomDiff
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncTombstone
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackTagRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedPlaylistRef
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import com.yasinjahantigh.logarhythm.playback.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class SyncRuntimeState(
    val room: SyncRoomSnapshot? = null,
    val activePairCode: String? = null,
    val pairCodeExpiresAtMs: Long = 0L,
    val isBusy: Boolean = false,
    val isSyncing: Boolean = false,
    val isScanningFolders: Boolean = false,
    val isDownloadingBatch: Boolean = false,
    val downloadingTrackKeys: Set<String> = emptySet(),
    val scannedFolderFiles: List<SyncTrackMatcher.FolderFileEntry> = emptyList(),
    val lastError: SyncErrorKind? = null,
    val lastErrorDetail: String? = null,
    val connectionState: SyncConnectionState = SyncConnectionState.UNPAIRED,
    val consecutiveFailures: Int = 0,
    val isAccountBusy: Boolean = false,
    val isAccountSyncing: Boolean = false,
    val revealedRecoveryCode: String? = null,
    val accountDevices: List<SyncAccountDevice> = emptyList(),
    val accountSummary: SyncAccountSummary? = null,
    val quickLoginCode: SyncQuickLoginCode? = null,
    val accountNotice: String? = null,
    val accountError: String? = null,
    val pendingIncomingPayload: SyncPairingPayload? = null,
    val activeJam: SyncJamSession? = null,
    val jamRole: SyncJamRole = SyncJamRole.NONE,
    val jamClockOffsetMs: Long = 0L,
    val jamMissingTrack: SyncJamTrack? = null,
    val jamMissingQueueTracks: List<SyncJamTrack> = emptyList(),
    val jamFallbackDisplay: JamFallbackDisplay? = null,
    val jamMissingOnPeers: List<String> = emptyList(),
    val jamNextMissingOnPeers: List<String> = emptyList(),
    val jamNextMissingTitle: String? = null,
    val autoDownloadJamQueue: Boolean = false,
    val jamPendingAutoPlay: Boolean = false,
    val isJamBusy: Boolean = false
)

data class SyncPlaylistImportSummary(
    val addedFavorites: Int,
    val updatedPlaylists: Int
)

/**
 * Coordinates cross-platform Device & Partner Sync:
 * - Room lifecycle (create, QR/code join, invite regeneration, leave)
 * - Periodic foreground polling & debounced live listening-state pushes
 * - Lightweight metadata sync (never uploads audio files)
 * - Catalog resolution via iTunes (unfiltered) or Deezer into LogaRhythm's download queue
 * - Existing music folder scanning via SAF to avoid duplicate downloads
 */
@Singleton
class SyncManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val apiClient: SyncApiClient,
    private val keyStore: SyncKeyStore,
    private val preferencesManager: PreferencesManager,
    private val installReporter: InstallReporter,
    private val trackRepository: TrackRepository,
    private val playlistRepository: PlaylistRepository,
    private val statsRepository: StatsRepository,
    private val downloadRepository: DownloadRepository,
    private val playerController: PlayerController,
    private val itunesClient: ItunesClient,
    private val deezerClient: DeezerClient,
    private val folderScanner: ExistingMusicFolderScanner,
    private val remoteStatsStore: SyncRemoteStatsStore,
    private val metadataResolver: MetadataResolver,
    private val lrclibLyricsSource: LrclibLyricsSource,
    private val syncPendingActionDao: SyncPendingActionDao,
    private val musicDatabase: MusicDatabase,
    private val syncProtocolStateDao: SyncProtocolStateDao,
    private val protocolClient: AndroidSyncProtocolClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val pendingActionMutex = Mutex()

    private val _state = MutableStateFlow(SyncRuntimeState())
    val state: StateFlow<SyncRuntimeState> = _state.asStateFlow()

    private val _controlledRemoteDeviceId = MutableStateFlow<String?>(null)
    val controlledRemoteDeviceId: StateFlow<String?> = _controlledRemoteDeviceId.asStateFlow()

    private val roomLifecycleGeneration = java.util.concurrent.atomic.AtomicLong(0L)

    private val remoteCoverCache = android.util.LruCache<String, String>(256)

    fun selectRemoteDevice(deviceId: String?) {
        _controlledRemoteDeviceId.value = deviceId
    }

    suspend fun resolveRemoteArtworkUrl(artist: String, title: String): String? {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return null
        val key = SyncTrackMatcher.trackKey(artist, cleanTitle)
        remoteCoverCache.get(key)?.let { return it.ifBlank { null } }
        val query = listOf(artist.trim(), cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
        val found = runCatching {
            itunesClient.searchDownload(query, limit = 1)
                .firstOrNull()
                ?.thumbnailUrl
                ?.trim()
                ?.takeIf { it.startsWith("https://") }
        }.getOrNull()
        remoteCoverCache.put(key, found.orEmpty())
        return found
    }

    val deviceId: String
        get() = installReporter.getOrCreateInstallId()

    val defaultDeviceName: String
        get() {
            val brand = Build.MANUFACTURER.orEmpty().trim()
            val model = Build.MODEL.orEmpty().trim()
            val combined = when {
                model.isBlank() -> "Android Phone"
                brand.isNotBlank() && !model.startsWith(brand, ignoreCase = true) ->
                    "${brand.replaceFirstChar { it.titlecase(Locale.US) }} $model"
                else -> model
            }
            return combined.take(40)
        }

    private var foregroundPollJob: Job? = null
    private var playbackObserverJob: Job? = null
    private var jamHostObserverJob: Job? = null
    private var jamEventObserverJob: Job? = null
    private var jamListenerLoopJob: Job? = null
    private var autoPlayDownloadWatcherJob: Job? = null
    private var lastFullSyncAtMs: Long = 0L
    private var lastPushedListeningKey: String? = null
    private var lastListeningPushAtMs: Long = 0L
    private var lastJamHostPushAtMs: Long = 0L
    private var lastJamHostPosMs: Long = 0L
    private var lastJamHostTrackKey: String? = null
    private var lastJamHostPlaying: Boolean? = null

    @Volatile
    private var remoteApplyLatchUntilMs: Long = 0L

    private val matcherCacheLock = Any()
    private var cachedMatcherKey: Pair<List<Track>, List<SyncTrackMatcher.FolderFileEntry>>? = null
    private var cachedMatcherIndex: SyncTrackMatcher.Index? = null

    private fun getOrBuildMatcher(
        localTracks: List<Track>,
        folderFiles: List<SyncTrackMatcher.FolderFileEntry> = emptyList()
    ): SyncTrackMatcher.Index = synchronized(matcherCacheLock) {
        val key = localTracks to folderFiles
        val existing = cachedMatcherIndex
        if (existing != null && cachedMatcherKey == key) return existing
        return SyncTrackMatcher.buildIndex(localTracks, folderFiles).also {
            cachedMatcherKey = key
            cachedMatcherIndex = it
        }
    }

    @Volatile
    private var localPushLatchUntilMs: Long = 0L

    @Volatile
    private var localStopLatchUntilMs: Long = 0L

    @Volatile
    private var pendingAutoPlayJamKey: String? = null

    @Volatile
    private var lastAppliedJamRev: Long = 0L

    private val uiForegroundCount = java.util.concurrent.atomic.AtomicInteger(0)

    @Volatile
    private var playbackServiceActive: Boolean = false

    @Volatile
    private var keepAliveServiceActive: Boolean = false

    init {
        scope.launch {
            trackRepository.getAllTracks().collect { localTracks ->
                replayPendingRemoteActions(localTracks)
            }
        }
    }

    private fun shouldRunPolling(): Boolean =
        uiForegroundCount.get() > 0 || playbackServiceActive || keepAliveServiceActive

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

    fun onForeground() {
        uiForegroundCount.incrementAndGet()
        SyncKeepAliveService.setRunning(appContext, false)
        scope.launch {
            val prefs = preferencesManager.syncPreferences.first()
            if (prefs.existingMusicFolders.isNotEmpty() && _state.value.scannedFolderFiles.isEmpty()) {
                rescanExistingFolders()
            }
            if (prefs.hasAccount && System.currentTimeMillis() - prefs.lastAccountSyncAtMs > FULL_SYNC_INTERVAL_MS) {
                syncAccountNow(silent = true)
            }
        }
        startForegroundLoops()
    }

    fun onBackground() {
        val remaining = uiForegroundCount.updateAndGet { (it - 1).coerceAtLeast(0) }
        if (remaining > 0) return
        scope.launch {
            val prefs = preferencesManager.syncPreferences.first()
            if (uiForegroundCount.get() == 0 &&
                prefs.isPaired &&
                prefs.autoSyncForeground &&
                prefs.backgroundSyncKeepAlive &&
                !playbackServiceActive
            ) {
                startKeepAliveService()
            }
            if (!shouldRunPolling()) {
                stopPollingLoops()
            }
        }
    }

    fun onPlaybackServiceStarted() {
        playbackServiceActive = true
        SyncKeepAliveService.setRunning(appContext, false)
        startForegroundLoops()
    }

    fun onPlaybackServiceDestroyed() {
        playbackServiceActive = false
        scope.launch {
            val prefs = preferencesManager.syncPreferences.first()
            if (uiForegroundCount.get() == 0 && prefs.isPaired && prefs.autoSyncForeground && prefs.backgroundSyncKeepAlive) {
                startKeepAliveService()
            } else if (!shouldRunPolling()) {
                stopPollingLoops()
            }
        }
    }

    private fun startKeepAliveService() {
        if (!SyncKeepAliveService.setRunning(appContext, true)) {
            updateConnectionHealth(
                isPaired = true,
                success = false,
                errorKind = SyncErrorKind.SERVER_ERROR,
                detail = "Android did not allow the background sync service to start."
            )
        }
    }

    fun onKeepAliveServiceStateChanged(active: Boolean) {
        keepAliveServiceActive = active
        if (active) {
            startForegroundLoops()
        } else if (!shouldRunPolling()) {
            stopPollingLoops()
        }
    }

    fun onKeepAliveServiceTimedOut() {
        keepAliveServiceActive = false
        if (!shouldRunPolling()) {
            stopPollingLoops()
        }
    }

    private fun stopPollingLoops() {
        foregroundPollJob?.cancel()
        foregroundPollJob = null
        playbackObserverJob?.cancel()
        playbackObserverJob = null
    }

    fun submitIncomingDeepLink(rawUri: String) {
        val payload = SyncPairingPayload.parse(rawUri) ?: return
        _state.update { it.copy(pendingIncomingPayload = payload, lastError = null, lastErrorDetail = null) }
    }

    fun consumePendingIncomingPayload() {
        _state.update { it.copy(pendingIncomingPayload = null) }
    }

    fun clearError() {
        _state.update { it.copy(lastError = null, lastErrorDetail = null) }
    }

    fun effectiveDeviceName(prefs: SyncPreferences): String =
        prefs.deviceName.trim()
            .ifBlank { prefs.accountDisplayName.orEmpty().trim() }
            .ifBlank { defaultDeviceName }

    fun activeBaseUrl(prefs: SyncPreferences): String =
        apiClient.resolveBaseUrl(prefs.customServerBaseUrl)

    suspend fun createRoom(): Boolean {
        _state.update { it.copy(isBusy = true, lastError = null, lastErrorDetail = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            val baseUrl = activeBaseUrl(prefs)
            when (val res = apiClient.createRoom(
                baseUrl = baseUrl,
                deviceId = deviceId,
                deviceName = effectiveDeviceName(prefs),
                appVersion = BuildConfig.VERSION_NAME
            )) {
                is SyncApiResult.Success -> {
                    keyStore.saveSecret(res.data.roomSecret)
                    preferencesManager.setSyncRoomId(res.data.roomId)
                    preferencesManager.setSyncLastSyncedAt(res.data.serverTimeMs)
                    _state.update {
                        it.copy(
                            room = res.data.room,
                            activePairCode = res.data.pairCode,
                            pairCodeExpiresAtMs = res.data.pairCodeExpiresAtMs,
                            isBusy = false,
                            lastError = null,
                            lastErrorDetail = null
                        )
                    }
                    // Immediately push current library/listening snapshot into the fresh room.
                    scope.launch { syncNow(includeLibrary = true) }
                    startForegroundLoops()
                    true
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isBusy = false, lastError = res.kind, lastErrorDetail = res.detail) }
                    false
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isBusy = false, lastError = SyncErrorKind.SERVER_ERROR, lastErrorDetail = e.message) }
            false
        }
    }

    suspend fun joinRoom(payload: SyncPairingPayload): Boolean {
        if (!payload.isValid) {
            _state.update { it.copy(lastError = SyncErrorKind.INVALID_INPUT, lastErrorDetail = null) }
            return false
        }
        _state.update { it.copy(isBusy = true, lastError = null, lastErrorDetail = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            val targetBase = payload.baseUrl?.takeIf { it.startsWith("https://") } ?: activeBaseUrl(prefs)
            when (val res = apiClient.joinRoom(
                baseUrl = targetBase,
                payload = payload,
                deviceId = deviceId,
                deviceName = effectiveDeviceName(prefs),
                appVersion = BuildConfig.VERSION_NAME
            )) {
                is SyncApiResult.Success -> {
                    keyStore.saveSecret(res.data.roomSecret)
                    preferencesManager.setSyncRoomId(res.data.roomId)
                    val incomingBaseUrl = payload.baseUrl
                    if (!incomingBaseUrl.isNullOrBlank() && incomingBaseUrl.startsWith("https://")) {
                        preferencesManager.setSyncCustomServerBaseUrl(incomingBaseUrl)
                    }
                    preferencesManager.setSyncLastSyncedAt(res.data.serverTimeMs)
                    _state.update {
                        it.copy(
                            room = res.data.room,
                            activePairCode = null,
                            pairCodeExpiresAtMs = 0L,
                            isBusy = false,
                            pendingIncomingPayload = null,
                            lastError = null,
                            lastErrorDetail = null
                        )
                    }
                    scope.launch { syncNow(includeLibrary = true) }
                    startForegroundLoops()
                    true
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isBusy = false, lastError = res.kind, lastErrorDetail = res.detail) }
                    false
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isBusy = false, lastError = SyncErrorKind.SERVER_ERROR, lastErrorDetail = e.message) }
            false
        }
    }

    suspend fun refreshInviteCode(): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId ?: return false
        val secret = keyStore.loadSecret() ?: return false
        _state.update { it.copy(isBusy = true, lastError = null, lastErrorDetail = null) }
        return when (val res = apiClient.requestInviteCode(activeBaseUrl(prefs), roomId, secret)) {
            is SyncApiResult.Success -> {
                _state.update {
                    it.copy(
                        activePairCode = res.data.pairCode,
                        pairCodeExpiresAtMs = res.data.pairCodeExpiresAtMs,
                        isBusy = false,
                        lastError = null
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
        roomLifecycleGeneration.incrementAndGet()
        _state.update { it.copy(isBusy = true, lastError = null, lastErrorDetail = null) }
        syncMutex.withLock {
            val prefs = preferencesManager.syncPreferences.first()
            val roomId = prefs.roomId
            val secret = keyStore.loadSecret()
            if (!roomId.isNullOrBlank() && !secret.isNullOrBlank()) {
                runCatching {
                    apiClient.leaveRoom(activeBaseUrl(prefs), roomId, secret, deviceId)
                }
            }
            keyStore.clear()
            preferencesManager.setSyncRoomId(null)
            preferencesManager.setSyncLastSyncedAt(0L)
            lastPushedListeningKey = null
            lastFullSyncAtMs = 0L
            syncPendingActionDao.deleteAll()
            _state.update {
                it.copy(
                    room = null,
                    activePairCode = null,
                    pairCodeExpiresAtMs = 0L,
                    isBusy = false,
                    isSyncing = false,
                    lastError = null,
                    lastErrorDetail = null
                )
            }
        }
    }

    suspend fun syncNow(includeLibrary: Boolean = true): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId ?: return false
        val secret = keyStore.loadSecret()
        if (secret.isNullOrBlank()) {
            _state.update { it.copy(lastError = SyncErrorKind.UNAUTHORIZED) }
            return false
        }
        val requestGeneration = roomLifecycleGeneration.get()

        _state.update { it.copy(isSyncing = true, lastError = null, lastErrorDetail = null) }

        // Perform the network push + local state mutation while holding the (non-reentrant) mutex,
        // but deliberately run the potentially re-entrant command handling OUTSIDE the lock.
        // `handleIncomingCommands` can call `syncNow` again (e.g. after a track transition);
        // running it inside `withLock` self-deadlocks a non-reentrant Mutex and hangs every
        // subsequent sync until the process is killed.
        val (success, room, pendingCommands) = syncMutex.withLock {
            try {
                if (roomLifecycleGeneration.get() != requestGeneration ||
                    preferencesManager.syncPreferences.first().roomId != roomId ||
                    keyStore.loadSecret() != secret
                ) {
                    _state.update { it.copy(isSyncing = false) }
                    return@withLock Triple(false, null, emptyList())
                }
                val privateMode = preferencesManager.privateSession.first()
                val listeningPayload = if (prefs.syncListeningState && !privateMode) {
                    buildCurrentListeningState()
                } else null
                val clearListening = !prefs.syncListeningState || privateMode || listeningPayload == null
                val snapshotTracks = trackRepository.getAllTracks().first()
                val snapshotFavIds = if (includeLibrary) trackRepository.getFavoriteTrackIds().first() else emptySet()
                val snapshotMappings = if (includeLibrary) syncProtocolStateDao.getMappings(roomId) else emptyList()
                val recentHistoryPayload = if (prefs.syncListeningState && !privateMode) {
                    buildRecentHistory(snapshotTracks)
                } else null
                val playEventsPayload = if (includeLibrary) {
                    buildLocalPlayEvents(snapshotTracks)
                } else null

                var tracksPayload: List<SyncedTrackRef>? = null
                var playlistsPayload: List<SyncedPlaylistRef>? = null
                var favoritesPayload: List<SyncedTrackRef>? = null
                // Claimed only when the push carries a non-truncated complete playlist
                // snapshot; the server then prunes server-side playlists absent from it.
                var playlistSnapshotComplete: Boolean? = null

                if (includeLibrary) {
                    val deletedTrackIds = syncProtocolStateDao.getTombstones(roomId, "track")
                        .mapNotNull { it.localEntityId }
                        .toSet()
                    val deletedFavoriteEntityIds = syncProtocolStateDao.getTombstones(roomId, "favorite")
                        .map { it.entityId }
                        .toSet()
                    val trackMappings = snapshotMappings
                        .filter { it.entityType == "track" }
                        .associateBy { it.localEntityId }
                    if (prefs.syncLibraryTracks) {
                        val allTracks = snapshotTracks
                        val favIds = snapshotFavIds
                        tracksPayload = allTracks
                            .filterNot { it.id in deletedTrackIds }
                            .take(MAX_PUSH_TRACKS)
                            .map { t ->
                                val mapping = trackMappings[t.id]
                                val favoriteTombstoned = mapping?.entityId
                                    ?.let { it in deletedFavoriteEntityIds } == true
                                SyncedTrackRef(
                                    title = t.title,
                                    artist = t.artist,
                                    album = t.album,
                                    durationMs = t.durationMs,
                                    isFavorite = t.id in favIds && !favoriteTombstoned,
                                    mood = t.mood,
                                    vibe = t.vibe,
                                    entityId = mapping?.entityId,
                                    revision = mapping?.revision,
                                    cursor = mapping?.cursor
                                )
                            }
                    } else {
                        tracksPayload = emptyList()
                    }

                    if (prefs.syncPlaylists) {
                        val allTracks = snapshotTracks
                        val favIds = snapshotFavIds
                        val mappings = snapshotMappings
                        val playlistMappings = mappings.filter { it.entityType == "playlist" }
                            .associateBy { it.localEntityId }
                        favoritesPayload = allTracks
                            .filter { it.id in favIds && it.id !in deletedTrackIds }
                            .take(MAX_PUSH_FAVORITES)
                            .map { t ->
                                val mapping = trackMappings[t.id]
                                if (mapping?.entityId?.let { it in deletedFavoriteEntityIds } == true) {
                                    return@map null
                                }
                                SyncedTrackRef(
                                    title = t.title,
                                    artist = t.artist,
                                    album = t.album,
                                    durationMs = t.durationMs,
                                    isFavorite = true,
                                    entityId = mapping?.entityId,
                                    revision = mapping?.revision,
                                    cursor = mapping?.cursor
                                )
                            }.filterNotNull()
                        val playlists = playlistRepository.getAllPlaylists().first().take(MAX_PUSH_PLAYLISTS)
                        playlistSnapshotComplete = playlists.size < MAX_PUSH_PLAYLISTS
                        playlistsPayload = playlists.map { pl ->
                            val plTracks = playlistRepository.getPlaylistTracks(pl.id).first()
                                .take(MAX_PUSH_PLAYLIST_TRACKS)
                                .filterNot { track ->
                                    track.id in deletedTrackIds ||
                                        (pl.id == Playlist.FAVORITES_ID &&
                                            trackMappings[track.id]?.entityId
                                                ?.let { it in deletedFavoriteEntityIds } == true)
                                }
                                .map { t ->
                                    val mapping = trackMappings[t.id]
                                    SyncedTrackRef(
                                        title = t.title,
                                        artist = t.artist,
                                        album = t.album,
                                        durationMs = t.durationMs,
                                        entityId = mapping?.entityId,
                                        revision = mapping?.revision,
                                        cursor = mapping?.cursor
                                    )
                                }
                            val mapping = playlistMappings[pl.id.toString()]
                            SyncedPlaylistRef(
                                name = pl.name,
                                tracks = plTracks,
                                entityId = mapping?.entityId,
                                revision = mapping?.revision,
                                cursor = mapping?.cursor
                            )
                        }
                    } else {
                        favoritesPayload = emptyList()
                        playlistsPayload = emptyList()
                    }
                }

                val res = apiClient.push(
                    baseUrl = activeBaseUrl(prefs),
                    roomId = roomId,
                    roomSecret = secret,
                    deviceId = deviceId,
                    deviceName = effectiveDeviceName(prefs),
                    appVersion = BuildConfig.VERSION_NAME,
                    listeningState = listeningPayload,
                    clearListeningState = clearListening,
                    recentHistory = recentHistoryPayload,
                    playEvents = playEventsPayload,
                    tracks = tracksPayload,
                    playlists = playlistsPayload,
                    favorites = favoritesPayload,
                    protocolVersion = SyncProtocol.PROTOCOL_VERSION,
                    capabilities = SyncProtocol.capabilities,
                    playlistSnapshotComplete = playlistSnapshotComplete
                )
                when (res) {
                    is SyncApiResult.Success -> {
                        when (val pulled = pullRoomWithDelta(prefs, roomId, secret)) {
                            is SyncApiResult.Success -> {
                                preferencesManager.setSyncLastSyncedAt(pulled.data.serverTimeMs)
                                if (includeLibrary) lastFullSyncAtMs = System.currentTimeMillis()
                                lastPushedListeningKey = listeningKeyFor(listeningPayload)
                                lastListeningPushAtMs = System.currentTimeMillis()
                                _state.update {
                                    it.copy(
                                        room = pulled.data.room,
                                        isSyncing = false
                                    )
                                }
                                updateConnectionHealth(isPaired = true, success = true)
                                Triple(true, pulled.data.room, pulled.data.pendingCommands)
                            }
                            is SyncApiResult.Failure -> {
                                _state.update { it.copy(isSyncing = false) }
                                updateConnectionHealth(
                                    isPaired = true,
                                    success = false,
                                    errorKind = pulled.kind,
                                    detail = pulled.detail
                                )
                                Triple(false, null, emptyList())
                            }
                        }
                    }
                    is SyncApiResult.Failure -> {
                        _state.update { it.copy(isSyncing = false) }
                        updateConnectionHealth(isPaired = true, success = false, errorKind = res.kind, detail = res.detail)
                        Triple(false, null, emptyList())
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(isSyncing = false) }
                updateConnectionHealth(isPaired = true, success = false, errorKind = SyncErrorKind.SERVER_ERROR, detail = e.message)
                Triple(false, null, emptyList())
            }
        }

        // Command handling runs after the lock is released so any re-entrant syncNow()
        // (triggered by play/pause/next commands or a track transition) can acquire the mutex.
        if (success && room != null && roomLifecycleGeneration.get() == requestGeneration) {
            onRoomReceived(room)
            handleIncomingCommands(pendingCommands)
            return success && acknowledgePendingCursor(prefs, roomId, secret)
        }
        return success
    }

    private suspend fun pullRoomWithDelta(
        prefs: SyncPreferences,
        roomId: String,
        secret: String
    ): SyncApiResult<SyncSnapshotResponse> {
        flushPendingCommandAcks(prefs, roomId, secret)
        val savedCursor = syncProtocolStateDao.getCursor(roomId, deviceId)
        val afterCursor = savedCursor?.cursor ?: 0L

        // A single negotiated pull. Issuing a cursor-only delta pull followed by a
        // capability-less snapshot pull made the server run its destructive legacy
        // command pop twice: the first pop permanently destroyed pending commands
        // before the negotiated non-destructive delivery could return them.
        val snapshot = when (val result = apiClient.pull(
            baseUrl = activeBaseUrl(prefs),
            roomId = roomId,
            roomSecret = secret,
            deviceId = deviceId,
            protocolVersion = SyncProtocol.PROTOCOL_VERSION,
            capabilities = SyncProtocol.capabilities,
            afterCursor = afterCursor
        )) {
            is SyncApiResult.Success -> result.data
            is SyncApiResult.Failure -> return result
        }
        val nextCursor = snapshot.nextCursor ?: return SyncApiResult.Failure(
            SyncErrorKind.SERVER_ERROR,
            "Negotiated pull response missing incremental pull payload"
        )
        if (nextCursor < afterCursor) {
            return SyncApiResult.Failure(
                SyncErrorKind.SERVER_ERROR,
                "Server returned a sync cursor older than the acknowledged cursor"
            )
        }

        try {
            // Tombstones, snapshot resets, mappings and the pending cursor acknowledgement
            // must land atomically: a crash between them would re-deliver or lose deltas.
            musicDatabase.withTransaction {
                for (tombstone in snapshot.tombstones) {
                    applyTombstone(roomId, tombstone)
                }
                if (snapshot.fullSnapshotRequired) {
                    syncProtocolStateDao.deleteMappingsForRoom(roomId)
                }
                persistRoomMappings(roomId, snapshot.room)
                syncProtocolStateDao.saveCursor(
                    SyncCursorEntity(
                        roomId = roomId,
                        deviceId = deviceId,
                        cursor = nextCursor,
                        ackPending = true
                    )
                )
            }
            if (snapshot.fullSnapshotRequired) {
                _state.update { it.copy(room = snapshot.room) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.e("Sync", "Failed to durably apply room delta", error)
            return SyncApiResult.Failure(SyncErrorKind.SERVER_ERROR, error.message)
        }

        return SyncApiResult.Success(snapshot)
    }

    private suspend fun acknowledgePendingCursor(
        prefs: SyncPreferences,
        roomId: String,
        secret: String
    ): Boolean {
        val cursor = syncProtocolStateDao.getCursor(roomId, deviceId) ?: return true
        if (!cursor.ackPending) return true
        if (preferencesManager.syncPreferences.first().roomId != roomId ||
            keyStore.loadSecret() != secret
        ) return false
        return when (val ack = protocolClient.acknowledgeCursor(
            baseUrl = activeBaseUrl(prefs),
            roomSecret = secret,
            roomId = roomId,
            deviceId = deviceId,
            cursor = cursor.cursor
        )) {
            is SyncApiResult.Success -> {
                syncProtocolStateDao.saveCursor(cursor.copy(ackPending = false))
                true
            }
            is SyncApiResult.Failure -> {
                updateConnectionHealth(
                    isPaired = true,
                    success = false,
                    errorKind = ack.kind,
                    detail = ack.detail
                )
                false
            }
        }
    }

    private suspend fun applyTombstone(roomId: String, tombstone: SyncTombstone) {
        val entityType = tombstone.entityType
        val entityId = tombstone.entityId
        val mappingType = if (entityType == "favorite") "track" else entityType
        val mapping = syncProtocolStateDao.getMapping(roomId, mappingType, entityId)
        syncProtocolStateDao.saveTombstone(
            SyncAppliedTombstoneEntity(
                roomId = roomId,
                entityType = entityType,
                entityId = entityId,
                localEntityId = mapping?.localEntityId,
                tombstoneId = tombstone.tombstoneId,
                cursor = tombstone.cursor
            )
        )
        when (entityType) {
            "track" -> {
                mapping?.let {
                    val trackId = it.localEntityId
                    musicDatabase.playlistDao().removeTrackFromAllPlaylists(trackId)
                    syncProtocolStateDao.deleteMapping(roomId, "track", entityId)
                }
            }
            "favorite" -> {
                mapping?.let {
                    musicDatabase.playlistDao().deletePlaylistTrack(Playlist.FAVORITES_ID, it.localEntityId)
                }
            }
            "playlist" -> {
                mapping?.let {
                    val playlistId = it.localEntityId.toLongOrNull()
                        ?: throw IllegalStateException("Invalid local playlist mapping")
                    musicDatabase.playlistDao().deletePlaylist(playlistId)
                    syncProtocolStateDao.deleteMapping(roomId, "playlist", entityId)
                }
            }
            else -> throw IllegalArgumentException("Unsupported sync tombstone type: $entityType")
        }
    }

    private suspend fun persistRoomMappings(roomId: String, room: SyncRoomSnapshot) {
        val ownDevice = room.devices.firstOrNull { it.deviceId == deviceId } ?: return
        val tracks = trackRepository.getAllTracks().first()
        val trackMatcher = SyncTrackMatcher.buildIndex(tracks, _state.value.scannedFolderFiles)
        val trackRefs = ownDevice.tracks + ownDevice.favorites + ownDevice.playlists.flatMap { it.tracks }
        for (ref in trackRefs) {
            val entityId = ref.entityId?.takeIf { it.isNotBlank() } ?: continue
            if (syncProtocolStateDao.getTombstone(roomId, "track", entityId) != null) continue
            val savedMapping = syncProtocolStateDao.getMapping(roomId, "track", entityId)
            if (savedMapping != null) {
                syncProtocolStateDao.saveMapping(savedMapping.copy(revision = ref.revision, cursor = ref.cursor))
                continue
            }
            val localTrack = metadataFallbackTrack(ref, tracks, trackMatcher) ?: continue
            val localId = localTrack.id
            val conflictingMapping = syncProtocolStateDao.getMappingForLocalId(roomId, "track", localId)
            if (conflictingMapping != null && conflictingMapping.entityId != entityId) continue
            syncProtocolStateDao.saveMapping(
                SyncEntityMappingEntity(
                    roomId = roomId,
                    entityType = "track",
                    entityId = entityId,
                    localEntityId = localId,
                    revision = ref.revision,
                    cursor = ref.cursor
                )
            )
        }

        val localPlaylists = playlistRepository.getAllPlaylists().first()
            .filterNot { it.id == Playlist.FAVORITES_ID }
        for (ref in ownDevice.playlists) {
            val entityId = ref.entityId?.takeIf { it.isNotBlank() } ?: continue
            if (syncProtocolStateDao.getTombstone(roomId, "playlist", entityId) != null) continue
            val savedMapping = syncProtocolStateDao.getMapping(roomId, "playlist", entityId)
            if (savedMapping != null) {
                syncProtocolStateDao.saveMapping(savedMapping.copy(revision = ref.revision, cursor = ref.cursor))
                continue
            }
            val local = localPlaylists.filter {
                it.name.trim().equals(ref.name.trim(), ignoreCase = true)
            }.singleOrNull() ?: continue
            val localId = local.id.toString()
            val conflictingMapping = syncProtocolStateDao.getMappingForLocalId(roomId, "playlist", localId)
            if (conflictingMapping != null && conflictingMapping.entityId != entityId) continue
            syncProtocolStateDao.saveMapping(
                SyncEntityMappingEntity(
                    roomId = roomId,
                    entityType = "playlist",
                    entityId = entityId,
                    localEntityId = localId,
                    revision = ref.revision,
                    cursor = ref.cursor
                )
            )
        }
    }

    private suspend fun resolveSyncedTrack(
        roomId: String,
        ref: SyncedTrackRef,
        localTracks: List<Track>,
        matcher: SyncTrackMatcher.Index
    ): Track? {
        val entityId = ref.entityId?.takeIf { it.isNotBlank() }
        if (entityId != null) {
            if (syncProtocolStateDao.getTombstone(roomId, "track", entityId) != null) return null
            val saved = syncProtocolStateDao.getMapping(roomId, "track", entityId)
            if (saved != null) {
                syncProtocolStateDao.saveMapping(saved.copy(revision = ref.revision, cursor = ref.cursor))
                return localTracks.firstOrNull { it.id == saved.localEntityId }
            }
        }

        val localTrack = metadataFallbackTrack(ref, localTracks, matcher) ?: return null
        val localId = localTrack.id
        if (entityId != null) {
            val existingForLocal = syncProtocolStateDao.getMappingForLocalId(roomId, "track", localId)
            if (existingForLocal != null && existingForLocal.entityId != entityId) return null
            syncProtocolStateDao.saveMapping(
                SyncEntityMappingEntity(
                    roomId = roomId,
                    entityType = "track",
                    entityId = entityId,
                    localEntityId = localId,
                    revision = ref.revision,
                    cursor = ref.cursor
                )
            )
        }
        return localTrack
    }

    private fun metadataFallbackTrack(
        ref: SyncedTrackRef,
        localTracks: List<Track>,
        matcher: SyncTrackMatcher.Index
    ): Track? {
        val localId = matcher.match(ref.artist, ref.title, ref.durationMs).localTrackId ?: return null
        val candidate = localTracks.firstOrNull { it.id == localId } ?: return null
        if (ref.durationMs > 0L && candidate.durationMs > 0L &&
            abs(ref.durationMs - candidate.durationMs) > 7_000L
        ) return null
        return candidate
    }

    suspend fun pullOnly(): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId ?: return false
        val secret = keyStore.loadSecret() ?: return false
        val requestGeneration = roomLifecycleGeneration.get()
        val (success, room, pendingCommands) = syncMutex.withLock {
            if (roomLifecycleGeneration.get() != requestGeneration ||
                preferencesManager.syncPreferences.first().roomId != roomId ||
                keyStore.loadSecret() != secret
            ) {
                return@withLock Triple(false, null, emptyList())
            }
            when (val res = pullRoomWithDelta(prefs, roomId, secret)) {
                is SyncApiResult.Success -> {
                    preferencesManager.setSyncLastSyncedAt(res.data.serverTimeMs)
                    _state.update { it.copy(room = res.data.room) }
                    updateConnectionHealth(isPaired = true, success = true)
                    Triple(true, res.data.room, res.data.pendingCommands)
                }
                is SyncApiResult.Failure -> {
                    updateConnectionHealth(isPaired = true, success = false, errorKind = res.kind, detail = res.detail)
                    Triple(false, null, emptyList())
                }
            }
        }
        if (success && room != null && roomLifecycleGeneration.get() == requestGeneration) {
            onRoomReceived(room)
            handleIncomingCommands(pendingCommands)
            return success && acknowledgePendingCursor(prefs, roomId, secret)
        }
        return success
    }

    private suspend fun handleIncomingCommands(commands: List<SyncRemoteCommand>) {
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId ?: return
        val secret = keyStore.loadSecret()
        flushPendingCommandAcks(prefs, roomId, secret)
        if (commands.isEmpty()) return

        for (cmd in commands) {
            val existingAck = syncProtocolStateDao.getPendingAck(roomId, cmd.commandId)
            if (existingAck != null) {
                sendPendingCommandAck(prefs, existingAck, secret)
                continue
            }
            val outcome = try {
                when (cmd.command.lowercase()) {
                    "play" -> {
                        withContext(Dispatchers.Main.immediate) { playerController.resume() }
                        SyncCommandAckOutcome.APPLIED
                    }
                    "pause" -> {
                        withContext(Dispatchers.Main.immediate) { playerController.pause() }
                        SyncCommandAckOutcome.APPLIED
                    }
                    "toggle" -> {
                        withContext(Dispatchers.Main.immediate) {
                            if (playerController.isPlaying.value) playerController.pause() else playerController.resume()
                        }
                        SyncCommandAckOutcome.APPLIED
                    }
                    "next" -> {
                        withContext(Dispatchers.Main.immediate) { playerController.next() }
                        SyncCommandAckOutcome.APPLIED
                    }
                    "previous" -> {
                        withContext(Dispatchers.Main.immediate) { playerController.previous() }
                        SyncCommandAckOutcome.APPLIED
                    }
                    "seek" -> {
                        withContext(Dispatchers.Main.immediate) { playerController.seekTo(cmd.positionMs) }
                        SyncCommandAckOutcome.APPLIED
                    }
                    "play_track", "add_to_queue" -> {
                        val remoteTrack = cmd.track
                        if (remoteTrack == null) {
                            SyncCommandAckOutcome.REJECTED
                        } else {
                            val tracks = trackRepository.getAllTracks().first()
                            val matchedId = SyncTrackMatcher.buildIndex(tracks)
                                .match(remoteTrack.artist, remoteTrack.title, remoteTrack.durationMs).localTrackId
                            val local = matchedId?.let { id -> tracks.firstOrNull { it.id == id } }
                            if (local == null) {
                                if (deferRemoteTrackAction(cmd, cmd.command.lowercase(), remoteTrack)) {
                                    SyncCommandAckOutcome.ACCEPTED
                                } else {
                                    SyncCommandAckOutcome.RETRYABLE
                                }
                            } else if (cmd.command.equals("play_track", ignoreCase = true)) {
                                withContext(Dispatchers.Main.immediate) {
                                    playerController.play(listOf(local), 0)
                                    if (cmd.positionMs > 1_000L) {
                                        delay(260L)
                                        playerController.seekTo(cmd.positionMs)
                                    }
                                }
                                SyncCommandAckOutcome.APPLIED
                            } else {
                                withContext(Dispatchers.Main.immediate) {
                                    playerController.addToQueue(local)
                                }
                                SyncCommandAckOutcome.APPLIED
                            }
                        }
                    }
                    "play_queue_index" -> {
                        val targetIdx = cmd.positionMs.toInt()
                        val queue = playerController.queue.value
                        if (targetIdx !in queue.indices) {
                            SyncCommandAckOutcome.REJECTED
                        } else {
                            withContext(Dispatchers.Main.immediate) {
                                playerController.play(queue, targetIdx)
                            }
                            SyncCommandAckOutcome.APPLIED
                        }
                    }
                    "download_track" -> {
                        val remoteTrack = cmd.track
                        if (remoteTrack == null) {
                            SyncCommandAckOutcome.REJECTED
                        } else if (downloadMissingTrack(remoteTrack.toTrackRef())) {
                            SyncCommandAckOutcome.ACCEPTED
                        } else {
                            existingTrackDownloadOutcome(remoteTrack.toTrackRef())
                                ?: SyncCommandAckOutcome.RETRYABLE
                        }
                    }
                    else -> SyncCommandAckOutcome.UNSUPPORTED
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppLog.e("Sync", "Remote command ${cmd.commandId} failed", error)
                SyncCommandAckOutcome.RETRYABLE
            }

            val pendingAck = SyncPendingCommandAckEntity(
                roomId = roomId,
                commandId = cmd.commandId,
                targetDeviceId = cmd.targetDeviceId,
                outcome = outcome.wireValue,
                detail = null
            )
            syncProtocolStateDao.savePendingAck(pendingAck)
            sendPendingCommandAck(prefs, pendingAck, secret)
        }
        delay(200L)
        syncNow(includeLibrary = false)
    }

    private suspend fun deferRemoteTrackAction(
        command: SyncRemoteCommand,
        action: String,
        track: SyncJamTrack
    ): Boolean {
        val pending = command.toPendingAction(action) ?: return false
        syncPendingActionDao.upsert(pending)
        val downloadQueued = downloadMissingTrack(track.toTrackRef())
        if (!downloadQueued && existingTrackDownloadOutcome(track.toTrackRef()) == null) return false
        replayPendingRemoteActions(trackRepository.getAllTracks().first())
        return true
    }

    private suspend fun existingTrackDownloadOutcome(track: SyncedTrackRef): SyncCommandAckOutcome? {
        val localTracks = trackRepository.getAllTracks().first()
        val history = downloadRepository.observeHistory().first()
        val index = SyncTrackMatcher.buildIndex(localTracks, _state.value.scannedFolderFiles, history)
        if (index.match(track.artist, track.title, track.durationMs).localTrackId != null) {
            return SyncCommandAckOutcome.APPLIED
        }
        if (index.isDownloading(track.artist, track.title)) return SyncCommandAckOutcome.ACCEPTED
        return null
    }

    private suspend fun flushPendingCommandAcks(
        prefs: SyncPreferences,
        roomId: String,
        secret: String?
    ) {
        if (secret.isNullOrBlank()) return
        for (ack in syncProtocolStateDao.getPendingAcks(roomId)) {
            sendPendingCommandAck(prefs, ack, secret)
        }
    }

    private suspend fun sendPendingCommandAck(
        prefs: SyncPreferences,
        ack: SyncPendingCommandAckEntity,
        secret: String?
    ) {
        if (secret.isNullOrBlank()) return
        when (val result = protocolClient.acknowledgeCommand(
            baseUrl = activeBaseUrl(prefs),
            roomSecret = secret,
            acknowledgement = SyncCommandAckRequest(
                roomId = ack.roomId,
                commandId = ack.commandId,
                targetDeviceId = ack.targetDeviceId,
                outcome = SyncCommandAckOutcome.fromWire(ack.outcome)
            )
        )) {
            is SyncApiResult.Success -> {
                syncProtocolStateDao.deletePendingAck(ack.roomId, ack.commandId)
            }
            is SyncApiResult.Failure -> updateConnectionHealth(
                isPaired = true,
                success = false,
                errorKind = result.kind,
                detail = result.detail
            )
        }
    }

    private suspend fun replayPendingRemoteActions(localTracks: List<Track>) {
        pendingActionMutex.withLock {
            val now = System.currentTimeMillis()
            syncPendingActionDao.deleteOlderThan(now - MAX_PENDING_REMOTE_ACTION_AGE_MS)
            val matcher = SyncTrackMatcher.buildIndex(localTracks, _state.value.scannedFolderFiles)
            for (pending in syncPendingActionDao.getPending()) {
                val localId = matcher.match(pending.artist, pending.title, pending.durationMs).localTrackId
                    ?: continue
                val localTrack = localTracks.firstOrNull { it.id == localId } ?: continue
                val applied = when (pending.action) {
                    "play_track" -> {
                        withContext(Dispatchers.Main.immediate) {
                            playerController.play(listOf(localTrack), 0)
                        }
                        val becameCurrent = withTimeoutOrNull(5_000L) {
                            playerController.currentTrack.first { it?.id == localTrack.id }
                            true
                        } == true
                        if (becameCurrent && pending.positionMs > 1_000L) {
                            withContext(Dispatchers.Main.immediate) {
                                delay(260L)
                                playerController.seekTo(pending.positionMs)
                            }
                        }
                        becameCurrent
                    }
                    "add_to_queue" -> {
                        if (playerController.queue.value.none { it.id == localTrack.id }) {
                            withContext(Dispatchers.Main.immediate) {
                                playerController.addToQueue(localTrack)
                            }
                        }
                        withTimeoutOrNull(5_000L) {
                            playerController.queue.first { queue -> queue.any { it.id == localTrack.id } }
                            true
                        } == true
                    }
                    else -> false
                }
                if (applied) syncPendingActionDao.delete(pending.commandId)
            }
        }
    }

    private suspend fun onRoomReceived(room: SyncRoomSnapshot) {
        val peers = room.devices.filter { it.deviceId != deviceId }
        if (peers.isEmpty()) return

        // 1. Merge peer play events into SyncRemoteStatsStore (for cross-device Statistics parity)
        val incomingEvents = peers.flatMap { it.playEvents }
        if (incomingEvents.isNotEmpty()) {
            remoteStatsStore.mergeRemoteEvents(deviceId, incomingEvents)
        }

        // 2. Auto-sync Liked Songs (favorites) from paired peers
        val prefs = preferencesManager.syncPreferences.first()
        if (prefs.syncPlaylists) {
            val localTracks = trackRepository.getAllTracks().first()
            if (localTracks.isNotEmpty()) {
                val existingFavIds = trackRepository.getFavoriteTrackIds().first()
                val matcher = getOrBuildMatcher(localTracks)
                val toLike = LinkedHashSet<String>()
                for (peer in peers) {
                    val refs = peer.favorites + peer.tracks.filter { it.isFavorite }
                    for (ref in refs) {
                        if (remoteStatsStore.isFavoriteDismissed(ref.artist, ref.title)) continue
                        val entityId = ref.entityId
                        if (entityId != null && entityId.isNotBlank() &&
                            syncProtocolStateDao.getTombstone(room.roomId, "favorite", entityId) != null
                        ) continue
                        val local = resolveSyncedTrack(room.roomId, ref, localTracks, matcher) ?: continue
                        if (local.id !in existingFavIds) toLike += local.id
                    }
                }
                if (toLike.isNotEmpty()) {
                    playlistRepository.addFavorites(toLike.toList())
                }
            }
        }
    }

    private suspend fun buildLocalPlayEvents(preloadedTracks: List<Track>? = null): List<SyncPlayEventDto> {
        val tracks = preloadedTracks ?: trackRepository.getAllTracks().first()
        val byId = tracks.associateBy { it.id }
        return statsRepository.getAllPlayEvents().first()
            .asSequence()
            .filter { it.timestamp > 0L && it.listenedMs > 0L }
            .sortedByDescending { it.timestamp }
            .take(1000)
            .mapNotNull { ev ->
                val t = byId[ev.trackId] ?: return@mapNotNull null
                if (t.title.isBlank()) return@mapNotNull null
                SyncPlayEventDto(
                    sourceDeviceId = deviceId,
                    title = t.title,
                    artist = t.artist,
                    album = t.album,
                    durationMs = t.durationMs,
                    timestamp = ev.timestamp,
                    listenedMs = ev.listenedMs,
                    skipped = ev.skipped
                )
            }
            .toList()
    }

    suspend fun sendDeviceCommand(
        targetDeviceId: String,
        command: String,
        positionMs: Long = 0L,
        track: SyncJamTrack? = null
    ): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId ?: return false
        val secret = keyStore.loadSecret() ?: return false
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
            baseUrl = activeBaseUrl(prefs),
            roomId = roomId,
            roomSecret = secret,
            fromDeviceId = deviceId,
            fromDeviceName = effectiveDeviceName(prefs),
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

    private suspend fun buildRecentHistory(preloadedTracks: List<Track>? = null): List<SyncListeningHistoryEntry> {
        val tracks = preloadedTracks ?: trackRepository.getAllTracks().first()
        val byId = tracks.associateBy { it.id }
        val events = statsRepository.getAllPlayEvents().first().sortedByDescending { it.timestamp }
        val seen = HashSet<String>()
        val out = ArrayList<SyncListeningHistoryEntry>(25)
        for (ev in events) {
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

    suspend fun importPeerPlaylistsAndFavorites(): SyncPlaylistImportSummary {
        val room = _state.value.room ?: return SyncPlaylistImportSummary(0, 0)
        val roomId = room.roomId
        val peers = room.devices.filter { it.deviceId != deviceId }
        if (peers.isEmpty()) return SyncPlaylistImportSummary(0, 0)

        val localTracks = trackRepository.getAllTracks().first()
        val existingFavIds = trackRepository.getFavoriteTrackIds().first()
        val matcher = SyncTrackMatcher.buildIndex(localTracks)

        // 1. Match peer favorites to local tracks
        val favIdsToAdd = LinkedHashSet<String>()
        for (peer in peers) {
            val allFavRefs = peer.favorites + peer.tracks.filter { it.isFavorite }
            for (ref in allFavRefs) {
                val entityId = ref.entityId
                if (entityId != null && entityId.isNotBlank() &&
                    syncProtocolStateDao.getTombstone(roomId, "favorite", entityId) != null
                ) continue
                val matched = resolveSyncedTrack(roomId, ref, localTracks, matcher) ?: continue
                if (matched.id !in existingFavIds) favIdsToAdd.add(matched.id)
            }
        }
        if (favIdsToAdd.isNotEmpty()) {
            playlistRepository.addFavorites(favIdsToAdd.toList())
        }

        // 2. Match peer playlists to local tracks and merge by name
        val existingPlaylists = playlistRepository.getAllPlaylists().first()
        val playlistByName = existingPlaylists.associateBy { it.name.trim().lowercase() }.toMutableMap()
        var updatedPlaylists = 0

        for (peer in peers) {
            for (remotePl in peer.playlists) {
                val entityId = remotePl.entityId?.takeIf { it.isNotBlank() }
                if (entityId != null &&
                    syncProtocolStateDao.getTombstone(roomId, "playlist", entityId) != null
                ) continue
                val matchedIds = remotePl.tracks.mapNotNull { ref ->
                    resolveSyncedTrack(roomId, ref, localTracks, matcher)?.id
                }.distinct()
                if (matchedIds.isEmpty() && entityId == null) continue
                val normName = remotePl.name.trim().lowercase()
                val mappedPlaylist = entityId?.let {
                    syncProtocolStateDao.getMapping(roomId, "playlist", it)
                }
                val mappedId = mappedPlaylist?.localEntityId?.toLongOrNull()
                val namedFallback = if (entityId == null) {
                    playlistByName[normName]
                } else {
                    existingPlaylists.filter { it.name.trim().equals(remotePl.name.trim(), ignoreCase = true) }
                        .singleOrNull()
                }
                val existingPl = mappedId?.let { id -> existingPlaylists.firstOrNull { it.id == id } }
                    ?: namedFallback
                val targetId = existingPl?.id ?: playlistRepository.createPlaylist(remotePl.name.trim())
                if (targetId < 0L) continue
                if (entityId != null) {
                    val mappingConflict = syncProtocolStateDao.getMappingForLocalId(
                        roomId,
                        "playlist",
                        targetId.toString()
                    )
                    if (mappingConflict == null || mappingConflict.entityId == entityId) {
                        syncProtocolStateDao.saveMapping(
                            SyncEntityMappingEntity(
                                roomId = roomId,
                                entityType = "playlist",
                                entityId = entityId,
                                localEntityId = targetId.toString(),
                                revision = remotePl.revision,
                                cursor = remotePl.cursor
                            )
                        )
                    }
                }
                val resolvedPlaylist = existingPl ?: playlistRepository.getAllPlaylists().first()
                    .firstOrNull { it.id == targetId }
                if (resolvedPlaylist != null) playlistByName[normName] = resolvedPlaylist
                val existingTrackIds = if (existingPl != null) {
                    playlistRepository.getPlaylistTracks(targetId).first().map { it.id }.toSet()
                } else emptySet()
                val newTrackIds = matchedIds.filterNot { it in existingTrackIds }
                if (newTrackIds.isNotEmpty()) {
                    playlistRepository.addTracksToPlaylist(targetId, newTrackIds)
                    updatedPlaylists++
                }
            }
        }
        return SyncPlaylistImportSummary(addedFavorites = favIdsToAdd.size, updatedPlaylists = updatedPlaylists)
    }

    suspend fun downloadMissingTrack(track: SyncedTrackRef): Boolean {
        val key = SyncTrackMatcher.trackKey(track.artist, track.title)
        val localTracks = trackRepository.getAllTracks().first()
        val activeDownloads = downloadRepository.observeHistory().first()
        val index = SyncTrackMatcher.buildIndex(localTracks, _state.value.scannedFolderFiles, activeDownloads)
        if (index.match(track.artist, track.title, track.durationMs).isOwned || index.isDownloading(track.artist, track.title)) {
            return false
        }

        _state.update { it.copy(downloadingTrackKeys = it.downloadingTrackKeys + key) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            val resolved = resolveTrackForDownload(track, prefs.preferredCatalog)
            downloadRepository.enqueue(resolved)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.e("Sync", "Failed to enqueue remote track download", error)
            false
        } finally {
            _state.update { it.copy(downloadingTrackKeys = it.downloadingTrackKeys - key) }
        }
    }

    suspend fun downloadAllMissing(tracks: List<SyncedTrackRef>): Int {
        if (tracks.isEmpty()) return 0
        _state.update { it.copy(isDownloadingBatch = true) }
        var enqueued = 0
        try {
            val prefs = preferencesManager.syncPreferences.first()
            val localTracks = trackRepository.getAllTracks().first()
            val activeDownloads = downloadRepository.observeHistory().first()
            val index = SyncTrackMatcher.buildIndex(localTracks, _state.value.scannedFolderFiles, activeDownloads)

            val pending = tracks.filter { t ->
                !index.match(t.artist, t.title, t.durationMs).isOwned && !index.isDownloading(t.artist, t.title)
            }.take(MAX_BATCH_DOWNLOAD)

            val resolvedList = ArrayList<DownloadSearchResult>(pending.size)
            for (t in pending) {
                val key = SyncTrackMatcher.trackKey(t.artist, t.title)
                _state.update { it.copy(downloadingTrackKeys = it.downloadingTrackKeys + key) }
                try {
                    resolvedList.add(resolveTrackForDownload(t, prefs.preferredCatalog))
                } finally {
                    _state.update { it.copy(downloadingTrackKeys = it.downloadingTrackKeys - key) }
                }
            }
            if (resolvedList.isNotEmpty()) {
                enqueued = downloadRepository.enqueueBatch(resolvedList)
            }
        } finally {
            _state.update { it.copy(isDownloadingBatch = false) }
        }
        return enqueued
    }

    suspend fun listenAlong(listening: SyncListeningState, matchedLocalTrackId: String?): Boolean {
        val localTracks = trackRepository.getAllTracks().first()
        val matcher = SyncTrackMatcher.buildIndex(localTracks)
        val track = if (matchedLocalTrackId != null) {
            localTracks.firstOrNull { it.id == matchedLocalTrackId }
        } else {
            val id = matcher.match(listening.artist, listening.title, listening.durationMs).localTrackId
            localTracks.firstOrNull { it.id == id }
        } ?: return false

        // Match full peer queue when available so symmetric Phone <-> Desktop handoff carries Up Next
        val mappedQueue = if (listening.queue.size > 1) {
            listening.queue.mapNotNull { qt ->
                matcher.match(qt.artist, qt.title, qt.durationMs).localTrackId?.let { id ->
                    localTracks.firstOrNull { it.id == id }
                }
            }
        } else emptyList()
        val playQueue = if (mappedQueue.any { it.id == track.id }) mappedQueue else listOf(track)
        val playIdx = playQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        withContext(Dispatchers.Main.immediate) {
            playerController.play(playQueue, playIdx)
            val targetPos = listening.estimatedPositionMs()
            if (targetPos > 2_000L && (track.durationMs <= 0L || targetPos < track.durationMs - 2_000L)) {
                delay(320L)
                playerController.seekTo(targetPos)
                if (playerController.duration.value <= 0L) {
                    delay(380L)
                    playerController.seekTo(targetPos)
                }
            }
            if (!listening.isPlaying) {
                delay(150L)
                playerController.pause()
            }
        }
        return true
    }

    suspend fun addExistingMusicFolder(treeUri: Uri) {
        val folder = folderScanner.persistFolderAccess(treeUri)
        preferencesManager.addSyncExistingMusicFolder(folder)
        rescanExistingFolders()
    }

    suspend fun removeExistingMusicFolder(uri: String) {
        folderScanner.releaseFolderAccess(uri)
        preferencesManager.removeSyncExistingMusicFolder(uri)
        rescanExistingFolders()
    }

    suspend fun rescanExistingFolders() {
        val folders = preferencesManager.syncPreferences.first().existingMusicFolders
        if (folders.isEmpty()) {
            _state.update { it.copy(scannedFolderFiles = emptyList(), isScanningFolders = false) }
            return
        }
        _state.update { it.copy(isScanningFolders = true) }
        val files = runCatching { folderScanner.scanFolders(folders) }.getOrDefault(emptyList())
        _state.update { it.copy(scannedFolderFiles = files, isScanningFolders = false) }
    }

    private fun startForegroundLoops() {
        if (foregroundPollJob?.isActive != true) {
            foregroundPollJob = scope.launch {
                while (isActive && shouldRunPolling()) {
                    val prefs = preferencesManager.syncPreferences.first()
                    if (prefs.isPaired && prefs.autoSyncForeground && keyStore.hasSecret()) {
                        val now = System.currentTimeMillis()
                        if (now - lastFullSyncAtMs > FULL_SYNC_INTERVAL_MS || _state.value.room == null) {
                            syncNow(includeLibrary = true)
                        } else {
                            pullOnly()
                        }
                        if (_state.value.jamRole == SyncJamRole.NONE && System.currentTimeMillis() >= localStopLatchUntilMs) {
                            refreshJamStateQuietly()
                        }
                    } else if (!prefs.isPaired) {
                        updateConnectionHealth(isPaired = false, success = true)
                    }
                    val failures = _state.value.consecutiveFailures
                    val stepDelay = when {
                        failures >= 3 -> 6_000L
                        uiForegroundCount.get() == 0 && !playbackServiceActive -> 3_500L
                        else -> POLL_INTERVAL_MS
                    }
                    delay(stepDelay)
                }
            }
        }

        if (playbackObserverJob?.isActive != true) {
            playbackObserverJob = scope.launch {
                combine(
                    playerController.currentTrack,
                    playerController.isPlaying,
                    preferencesManager.privateSession,
                    preferencesManager.syncPreferences
                ) { track, isPlaying, privateMode, prefs ->
                    PlaybackSyncSignal(track?.id, track?.title, track?.artist, isPlaying, privateMode, prefs.isPaired, prefs.syncListeningState, prefs.autoSyncForeground)
                }.distinctUntilChanged().collect { signal ->
                    if (!signal.isPaired || !signal.autoSyncForeground || !keyStore.hasSecret()) return@collect
                    delay(PLAYBACK_DEBOUNCE_MS)
                    val currentListening = if (signal.syncListening && !signal.privateMode) {
                        buildCurrentListeningState()
                    } else null
                    val key = listeningKeyFor(currentListening)
                    val now = System.currentTimeMillis()
                    if (key != lastPushedListeningKey || now - lastListeningPushAtMs > LISTENING_HEARTBEAT_MS) {
                        syncNow(includeLibrary = false)
                    }
                }
            }
        }
    }

    private fun buildCurrentQueueSnapshot(): Triple<List<SyncJamTrack>, Int, Int> {
        val snap = SyncRoomDiff.sliceJamQueueSnapshot(playerController.queue.value, playerController.queueIndex.value)
        return Triple(snap.tracks, snap.relativeIndex, snap.offset)
    }

    private fun buildCurrentListeningState(): SyncListeningState? {
        val track = playerController.currentTrack.value ?: return null
        if (track.title.isBlank()) return null
        val durationMs = playerController.duration.value.takeIf { it > 0L } ?: track.durationMs
        val (queueSlice, relIdx, queueOffset) = buildCurrentQueueSnapshot()
        return SyncListeningState(
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = durationMs.coerceAtLeast(0L),
            positionMs = playerController.position.value.coerceAtLeast(0L),
            isPlaying = playerController.isPlaying.value,
            updatedAtMs = System.currentTimeMillis(),
            queue = queueSlice,
            queueIndex = relIdx,
            queueOffset = queueOffset
        )
    }

    private fun listeningKeyFor(state: SyncListeningState?): String =
        if (state == null) "none" else "${state.title}|${state.artist}|${state.isPlaying}|${state.queue.size}|${state.queueIndex}"

    private suspend fun resolveTrackForDownload(
        track: SyncedTrackRef,
        catalog: SyncCatalogSource
    ): DownloadSearchResult {
        val query = listOf(track.artist, track.title).filter { it.isNotBlank() }.joinToString(" ")
        val order = when (catalog) {
            SyncCatalogSource.AUTO_ITUNES_FIRST -> listOf(DownloadSource.ITUNES, DownloadSource.DEEZER)
            SyncCatalogSource.ITUNES -> listOf(DownloadSource.ITUNES)
            SyncCatalogSource.DEEZER -> listOf(DownloadSource.DEEZER, DownloadSource.ITUNES)
        }
        for (source in order) {
            val candidates = runCatching {
                when (source) {
                    DownloadSource.ITUNES -> itunesClient.searchDownload(query, limit = 8)
                    DownloadSource.DEEZER -> deezerClient.searchDownload(query, limit = 8)
                    else -> emptyList()
                }
            }.getOrDefault(emptyList())
            val best = pickBestCatalogCandidate(candidates, track)
            if (best != null) return best
        }

        // Fallback: hand track metadata directly to DownloadWorker using iTunes catalog source
        // so LogaRhythm's audio source router still resolves & downloads the track cleanly.
        val syntheticId = "sync_${SyncTrackMatcher.trackKey(track.artist, track.title).hashCode().toUInt()}"
        val fallbackSource = if (catalog == SyncCatalogSource.DEEZER) DownloadSource.DEEZER else DownloadSource.ITUNES
        return DownloadSearchResult(
            id = syntheticId,
            title = track.title,
            artist = track.artist,
            source = fallbackSource,
            url = "https://music.apple.com/song/$syntheticId",
            durationMs = track.durationMs,
            thumbnailUrl = null,
            kind = DownloadResultKind.TRACK,
            album = track.album,
            albumArtist = track.artist
        )
    }

    private fun pickBestCatalogCandidate(
        candidates: List<DownloadSearchResult>,
        target: SyncedTrackRef
    ): DownloadSearchResult? {
        var best: DownloadSearchResult? = null
        var bestScore = 0.0
        for (cand in candidates) {
            val titleScore = DownloadMetadataMerge.similarity(cand.title, target.title)
            if (titleScore < 0.45) continue
            val artistScore = if (target.artist.isBlank()) 0.7 else DownloadMetadataMerge.similarity(cand.artist, target.artist)
            val durationBonus = if (target.durationMs > 0L && cand.durationMs > 0L && abs(cand.durationMs - target.durationMs) <= 15_000L) 0.1 else 0.0
            val total = titleScore * 0.65 + artistScore * 0.35 + durationBonus
            if (total > bestScore) {
                bestScore = total
                best = cand
            }
        }
        return best
    }

    // â”€â”€ Live Jam (Durable Object synchronized listening with shared control) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    suspend fun startLiveJam(): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId ?: return false
        val secret = keyStore.loadSecret() ?: return false
        val track = buildCurrentJamTrack() ?: return false

        _state.update { it.copy(isJamBusy = true, lastError = null, lastErrorDetail = null) }
        localPushLatchUntilMs = System.currentTimeMillis() + 2_200L
        localStopLatchUntilMs = 0L
        val (jamQueue, jamQIdx, jamQOffset) = buildCurrentQueueSnapshot()
        val res = apiClient.pushJam(
            baseUrl = activeBaseUrl(prefs),
            roomId = roomId,
            roomSecret = secret,
            deviceId = deviceId,
            deviceName = effectiveDeviceName(prefs),
            action = "start",
            track = track,
            queue = jamQueue,
            queueIndex = jamQIdx,
            queueOffset = jamQOffset,
            isPlaying = playerController.isPlaying.value,
            positionMs = playerController.position.value.coerceAtLeast(0L),
            playbackSpeed = playerController.playbackSpeed.value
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
                startJamSessionObservers(asHost = true)
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isJamBusy = false, lastError = res.kind, lastErrorDetail = res.detail) }
                false
            }
        }
    }

    suspend fun joinLiveJam(): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId ?: return false
        val secret = keyStore.loadSecret() ?: return false

        _state.update { it.copy(isJamBusy = true, lastError = null, lastErrorDetail = null) }
        val res = apiClient.pullJam(activeBaseUrl(prefs), roomId, secret)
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
                val role = if (jam.hostDeviceId == deviceId) SyncJamRole.HOST else SyncJamRole.LISTENER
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
                    applyJamToLocalPlayer(jam, res.data.clockOffsetMs)
                }
                startJamSessionObservers(asHost = role == SyncJamRole.HOST)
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
        if (wasListener) {
            withContext(Dispatchers.Main.immediate) {
                if (playerController.isPlaying.value) playerController.pause()
            }
        }
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId
        val secret = keyStore.loadSecret()
        if (roomId == null || secret == null) {
            _state.update { it.copy(activeJam = null, jamRole = SyncJamRole.NONE, jamMissingTrack = null, jamPendingAutoPlay = false, isJamBusy = false) }
            return true
        }
        _state.update { it.copy(isJamBusy = true) }
        val res = apiClient.pushJam(
            baseUrl = activeBaseUrl(prefs),
            roomId = roomId,
            roomSecret = secret,
            deviceId = deviceId,
            deviceName = effectiveDeviceName(prefs),
            action = "stop"
        )
        return when (res) {
            is SyncApiResult.Success -> {
                _state.update {
                    it.copy(
                        activeJam = null,
                        jamRole = SyncJamRole.NONE,
                        jamMissingTrack = null,
                        jamPendingAutoPlay = false,
                        isJamBusy = false
                    )
                }
                updateConnectionHealth(isPaired = true, success = true)
                true
            }
            is SyncApiResult.Failure -> {
                _state.update {
                    it.copy(
                        activeJam = null,
                        jamRole = SyncJamRole.NONE,
                        jamMissingTrack = null,
                        jamPendingAutoPlay = false,
                        isJamBusy = false
                    )
                }
                updateConnectionHealth(isPaired = true, success = false, errorKind = res.kind, detail = res.detail)
                false
            }
        }
    }

    suspend fun downloadJamTrack(autoPlayWhenReady: Boolean = true): Boolean {
        val missing = _state.value.jamMissingTrack ?: _state.value.activeJam?.track ?: return false
        if (autoPlayWhenReady) {
            pendingAutoPlayJamKey = SyncTrackMatcher.trackKey(missing.artist, missing.title)
            _state.update { it.copy(jamPendingAutoPlay = true) }
            startAutoPlayDownloadWatcher()
        }
        return downloadMissingTrack(missing.toTrackRef())
    }

    suspend fun downloadUpcomingJamTrack(track: SyncJamTrack): Boolean {
        return downloadMissingTrack(track.toTrackRef())
    }

    suspend fun skipJamToSharedTrack(): Boolean {
        val room = _state.value.room ?: return false
        val peersWithLibrary = room.devices.filter { it.deviceId != deviceId && it.tracks.isNotEmpty() }
        val currentId = playerController.currentTrack.value?.id
        val q = playerController.queue.value
        val curIdx = playerController.queueIndex.value
        val allTracks = trackRepository.getAllTracks().first()
        val orderedCandidates = buildList {
            if (curIdx in q.indices && curIdx + 1 < q.size) addAll(q.subList(curIdx + 1, q.size))
            addAll(allTracks)
        }.distinctBy { it.id }.filter { it.id != currentId }

        val shared = orderedCandidates.firstOrNull { local ->
            peersWithLibrary.all { peer -> peerOwnsTrack(peer.tracks, local.artist, local.title, local.durationMs) }
        } ?: return false

        val qIdx = q.indexOfFirst { it.id == shared.id }
        withContext(Dispatchers.Main.immediate) {
            if (qIdx >= 0) {
                playerController.play(q, qIdx)
            } else {
                playerController.play(listOf(shared), 0)
            }
        }
        if (_state.value.jamRole == SyncJamRole.NONE) {
            return startLiveJam()
        }
        pushJamUpdateNow()
        return true
    }

    private fun peerOwnsTrack(peerTracks: List<SyncedTrackRef>, artist: String, title: String, durationMs: Long): Boolean {
        if (peerTracks.isEmpty()) return false
        return SyncTrackMatcher.buildIndexFromRefs(peerTracks).match(artist, title, durationMs).isOwned
    }

    private fun startAutoPlayDownloadWatcher() {
        autoPlayDownloadWatcherJob?.cancel()
        autoPlayDownloadWatcherJob = scope.launch {
            trackRepository.getAllTracks().collect { localTracks ->
                val autoKey = pendingAutoPlayJamKey ?: return@collect
                val jam = _state.value.activeJam ?: return@collect
                if (_state.value.jamRole == SyncJamRole.NONE) return@collect
                val jamKey = SyncTrackMatcher.trackKey(jam.track.artist, jam.track.title)
                if (jamKey != autoKey) return@collect
                val match = SyncTrackMatcher.buildIndex(localTracks).match(jam.track.artist, jam.track.title, jam.track.durationMs)
                if (match.localTrackId != null) {
                    pendingAutoPlayJamKey = null
                    _state.update { it.copy(jamMissingTrack = null, jamPendingAutoPlay = false) }
                    applyJamToLocalPlayer(jam, _state.value.jamClockOffsetMs)
                    autoPlayDownloadWatcherJob?.cancel()
                }
            }
        }
    }

    private suspend fun refreshJamStateQuietly() {
        if (System.currentTimeMillis() < localStopLatchUntilMs) return
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId ?: return
        val secret = keyStore.loadSecret() ?: return
        val res = apiClient.pullJam(activeBaseUrl(prefs), roomId, secret)
        if (res is SyncApiResult.Success) {
            val jam = res.data.jam?.takeIf { it.isActive(res.data.serverTimeMs) }
            _state.update { it.copy(activeJam = jam, jamClockOffsetMs = res.data.clockOffsetMs) }
        }
    }

    private fun stopJamJobs() {
        jamHostObserverJob?.cancel()
        jamHostObserverJob = null
        jamEventObserverJob?.cancel()
        jamEventObserverJob = null
        jamListenerLoopJob?.cancel()
        jamListenerLoopJob = null
        autoPlayDownloadWatcherJob?.cancel()
        autoPlayDownloadWatcherJob = null
        jamFallbackJob?.cancel()
        jamFallbackJob = null
        _state.update {
            it.copy(
                jamFallbackDisplay = null,
                jamMissingOnPeers = emptyList(),
                jamNextMissingOnPeers = emptyList(),
                jamNextMissingTitle = null
            )
        }
    }

    private var jamFallbackJob: Job? = null

    private fun refreshPeerMissingSummary(jam: SyncJamSession?) {
        if (jam == null) {
            _state.update {
                it.copy(
                    jamMissingOnPeers = emptyList(),
                    jamNextMissingOnPeers = emptyList(),
                    jamNextMissingTitle = null
                )
            }
            return
        }
        val peers = _state.value.room?.devices.orEmpty()
            .filter { it.deviceId != deviceId && it.tracks.isNotEmpty() }
        val summary = SyncRoomDiff.computePeerMissingSummary(peers, jam)

        _state.update {
            it.copy(
                jamMissingOnPeers = summary.missingOnPeers,
                jamNextMissingOnPeers = summary.nextMissingOnPeers,
                jamNextMissingTitle = summary.nextMissingTitle
            )
        }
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
                metadataResolver.resolve(track.title, track.artist, track.durationMs)?.artworkUrl
            }.getOrNull()
            val resolvedLyrics = runCatching {
                val query = LyricsQuery(
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs
                )
                val res = lrclibLyricsSource.search(query)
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

    private suspend fun pushJamUpdateNow() {
        if (_state.value.jamRole == SyncJamRole.NONE) return
        val prefs = preferencesManager.syncPreferences.first()
        val roomId = prefs.roomId
        val secret = keyStore.loadSecret()
        if (!prefs.isPaired || roomId == null || secret == null) {
            leaveLiveJam()
            return
        }
        val track = buildCurrentJamTrack() ?: return
        val now = System.currentTimeMillis()
        localPushLatchUntilMs = now + 2_000L
        val pos = playerController.position.value.coerceAtLeast(0L)
        val playing = playerController.isPlaying.value
        val speed = playerController.playbackSpeed.value
        val trackKey = playerController.currentTrack.value?.let { "${it.id}|${it.title}|${it.artist}" }
        val (jamQueue, jamQIdx, jamQOffset) = buildCurrentQueueSnapshot()
        val res = apiClient.pushJam(
            baseUrl = activeBaseUrl(prefs),
            roomId = roomId,
            roomSecret = secret,
            deviceId = deviceId,
            deviceName = effectiveDeviceName(prefs),
            action = "update",
            track = track,
            queue = jamQueue,
            queueIndex = jamQIdx,
            queueOffset = jamQOffset,
            isPlaying = playing,
            positionMs = pos,
            playbackSpeed = speed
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
            refreshPeerMissingSummary(res.data.jam)
        }
    }

    fun setAutoDownloadJamQueue(enabled: Boolean) {
        _state.update { it.copy(autoDownloadJamQueue = enabled) }
    }

    private fun startJamSessionObservers(asHost: Boolean) {
        stopJamJobs()
        lastJamHostPushAtMs = System.currentTimeMillis()
        lastJamHostPosMs = playerController.position.value
        lastJamHostPlaying = playerController.isPlaying.value
        lastJamHostTrackKey = playerController.currentTrack.value?.let { "${it.id}|${it.title}|${it.artist}" }

        // Instant reactive push on local Play/Pause, Track switch, Queue edit, or Speed change (equal mutual Jam control!)
        jamEventObserverJob = scope.launch {
            var initialized = false
            combine(
                playerController.currentTrack,
                playerController.isPlaying,
                playerController.playbackSpeed,
                playerController.queue,
                playerController.queueIndex
            ) { track, playing, speed, q, qIdx ->
                listOf(track?.id, playing, speed, q.size, qIdx)
            }.distinctUntilChanged().collect {
                if (!initialized) {
                    initialized = true
                    return@collect
                }
                if (_state.value.jamRole == SyncJamRole.NONE) return@collect
                if (System.currentTimeMillis() <= remoteApplyLatchUntilMs) return@collect
                if (_state.value.jamMissingTrack != null) return@collect
                pushJamUpdateNow()
            }
        }

        // Fast seek detector for BOTH Host and Listener (+ heartbeat when HOST) so either side can scrub freely!
        jamHostObserverJob = scope.launch {
            var prevTickPos = playerController.position.value.coerceAtLeast(0L)
            var prevTickAt = System.currentTimeMillis()
            while (isActive && _state.value.jamRole != SyncJamRole.NONE) {
                delay(JAM_HOST_TICK_MS)
                val now = System.currentTimeMillis()
                val pos = playerController.position.value.coerceAtLeast(0L)
                val playing = playerController.isPlaying.value
                val speed = playerController.playbackSpeed.value
                if (now <= remoteApplyLatchUntilMs || _state.value.jamMissingTrack != null) {
                    prevTickPos = pos
                    prevTickAt = now
                    continue
                }
                val dtTick = (now - prevTickAt).coerceAtLeast(0L)
                val expectedStepPos = if (playing) prevTickPos + (dtTick * speed).toLong() else prevTickPos
                val userSeeked = abs(pos - expectedStepPos) > JAM_HOST_SEEK_THRESHOLD_MS
                prevTickPos = pos
                prevTickAt = now

                val isHostNow = _state.value.jamRole == SyncJamRole.HOST
                val trackKey = playerController.currentTrack.value?.let { "${it.id}|${it.title}|${it.artist}" }
                val dtPush = (now - lastJamHostPushAtMs).coerceAtLeast(0L)
                val stateChanged = isHostNow && (trackKey != lastJamHostTrackKey || playing != lastJamHostPlaying)
                val heartbeatDue = isHostNow && dtPush >= JAM_HOST_HEARTBEAT_MS

                if (userSeeked || stateChanged || heartbeatDue) {
                    pushJamUpdateNow()
                }
            }
        }

        // Poll Durable Object for remote Jam updates (works for both LISTENER and HOST takeover!)
        jamListenerLoopJob = scope.launch {
            while (isActive && _state.value.jamRole != SyncJamRole.NONE) {
                delay(JAM_LISTENER_POLL_MS)
                if (System.currentTimeMillis() < localPushLatchUntilMs) continue
                val prefs = preferencesManager.syncPreferences.first()
                val roomId = prefs.roomId
                val secret = keyStore.loadSecret()
                if (!prefs.isPaired || roomId == null || secret == null) {
                    leaveLiveJam()
                    break
                }
                val res = apiClient.pullJam(activeBaseUrl(prefs), roomId, secret)
                if (res is SyncApiResult.Success) {
                    val jam = res.data.jam
                    if (jam == null || !jam.isActive(res.data.serverTimeMs)) {
                        val wasListener = _state.value.jamRole == SyncJamRole.LISTENER
                        _state.update {
                            it.copy(
                                activeJam = null,
                                jamRole = SyncJamRole.NONE,
                                jamMissingTrack = null,
                                jamPendingAutoPlay = false
                            )
                        }
                        if (wasListener) {
                            withContext(Dispatchers.Main.immediate) {
                                if (playerController.isPlaying.value) playerController.pause()
                            }
                        }
                        stopJamJobs()
                        break
                    }
                    if (System.currentTimeMillis() < localPushLatchUntilMs) continue
                    if (jam.rev > 0L && jam.rev < lastAppliedJamRev) continue
                    lastAppliedJamRev = jam.rev

                    if (jam.hostDeviceId == deviceId) {
                        if (_state.value.jamRole != SyncJamRole.HOST) {
                            _state.update { it.copy(activeJam = jam, jamRole = SyncJamRole.HOST, jamClockOffsetMs = res.data.clockOffsetMs) }
                            startJamSessionObservers(asHost = true)
                            refreshPeerMissingSummary(jam)
                            break
                        } else {
                            _state.update { it.copy(activeJam = jam, jamClockOffsetMs = res.data.clockOffsetMs) }
                            refreshPeerMissingSummary(jam)
                        }
                    } else {
                        if (_state.value.jamRole == SyncJamRole.HOST) {
                            _state.update { it.copy(activeJam = jam, jamRole = SyncJamRole.LISTENER, jamClockOffsetMs = res.data.clockOffsetMs) }
                            applyJamToLocalPlayer(jam, res.data.clockOffsetMs)
                            startJamSessionObservers(asHost = false)
                            break
                        } else {
                            _state.update { it.copy(activeJam = jam, jamClockOffsetMs = res.data.clockOffsetMs) }
                            applyJamToLocalPlayer(jam, res.data.clockOffsetMs)
                        }
                    }
                }
            }
        }
    }

    private suspend fun applyJamToLocalPlayer(jam: SyncJamSession, clockOffsetMs: Long) {
        val localTracks = trackRepository.getAllTracks().first()
        val matcher = getOrBuildMatcher(localTracks, _state.value.scannedFolderFiles)
        val missingQueue = jam.queue
            .drop((jam.queueIndex + 1).coerceAtLeast(0))
            .filter { qt -> matcher.match(qt.artist, qt.title, qt.durationMs).localTrackId == null }
        val match = matcher.match(jam.track.artist, jam.track.title, jam.track.durationMs)
        val matchedTrack = match.localTrackId?.let { id -> localTracks.firstOrNull { it.id == id } }
        if (matchedTrack == null) {
            _state.update { it.copy(jamMissingTrack = jam.track, jamMissingQueueTracks = missingQueue) }
            withContext(Dispatchers.Main.immediate) {
                if (playerController.isPlaying.value) playerController.pause()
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
            if (key.isNotBlank() && key !in _state.value.downloadingTrackKeys) {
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

        val current = playerController.currentTrack.value
        val needsTrackSwitch = current == null || current.id != matchedTrack.id
        val nowServerMs = System.currentTimeMillis() + clockOffsetMs
        val targetPos = jam.expectedPositionMs(nowServerMs)

        remoteApplyLatchUntilMs = System.currentTimeMillis() + 1_600L

        withContext(Dispatchers.Main.immediate) {
            if (needsTrackSwitch) {
                playerController.play(playQueue, playIdx)
                delay(280L)
                if (targetPos > 1_200L && (matchedTrack.durationMs <= 0L || targetPos < matchedTrack.durationMs - 1_500L)) {
                    playerController.seekTo(targetPos)
                }
                if (!jam.isPlaying) {
                    delay(120L)
                    playerController.pause()
                }
                return@withContext
            }

            if (playQueue.size > 1 && playerController.queue.value.map { it.id } != playQueue.map { it.id }) {
                playerController.replaceQueueKeepingCurrent(playQueue, playIdx)
            }

            val localPlaying = playerController.isPlaying.value
            if (jam.isPlaying && !localPlaying) {
                playerController.resume()
            } else if (!jam.isPlaying && localPlaying) {
                playerController.pause()
            }

            val localPos = playerController.position.value
            if (abs(localPos - targetPos) > JAM_DRIFT_THRESHOLD_MS) {
                val safeTarget = if (matchedTrack.durationMs > 0L) {
                    targetPos.coerceIn(0L, (matchedTrack.durationMs - 1_000L).coerceAtLeast(0L))
                } else {
                    targetPos.coerceAtLeast(0L)
                }
                playerController.seekTo(safeTarget)
            }
        }
    }

    private fun buildCurrentJamTrack(): SyncJamTrack? {
        val track = playerController.currentTrack.value ?: return null
        if (track.title.isBlank()) return null
        val durationMs = playerController.duration.value.takeIf { it > 0L } ?: track.durationMs
        return SyncJamTrack(
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = durationMs.coerceAtLeast(0L)
        )
    }

    // ── Spotify-Style & Offline-First Cloud Accounts (PBKDF2 + Recovery Code + Delta Sync) ──

    fun clearAccountMessages() {
        _state.update { it.copy(accountNotice = null, accountError = null) }
    }

    private suspend fun persistAccountSession(session: SyncAccountSession, revealCode: Boolean) {
        if (session.authToken.isNotBlank()) keyStore.saveAccountAuthToken(session.authToken)
        if (session.recoveryCode.isNotBlank()) keyStore.saveRecoveryCode(session.recoveryCode)
        val preview = session.recoveryCode.takeIf { it.length >= 7 }?.let { it.take(7) + "••••" }
            ?: keyStore.loadRecoveryCode()?.takeIf { it.length >= 7 }?.let { it.take(7) + "••••" }
        preferencesManager.setSyncAccountInfo(
            accountId = session.accountId,
            recoveryCodePreview = preview,
            email = session.optionalEmail.ifBlank { null },
            lastSyncAtMs = 0L,
            username = session.username,
            displayName = session.displayName,
            avatarColor = session.avatarColor,
            bio = session.bio,
            hasPassword = session.hasPassword
        )
        _state.update {
            it.copy(
                isAccountBusy = false,
                accountError = null,
                revealedRecoveryCode = if (revealCode && session.recoveryCode.isNotBlank()) session.recoveryCode else null
            )
        }
    }

    suspend fun registerAccount(
        username: String,
        password: String,
        displayName: String,
        avatarColor: String = "#D6B36E",
        optionalEmail: String = ""
    ): SyncAccountSession? {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null, lastError = null, lastErrorDetail = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            when (val res = apiClient.registerAccount(
                baseUrl = activeBaseUrl(prefs),
                username = username,
                password = password,
                displayName = displayName,
                avatarColor = avatarColor,
                optionalEmail = optionalEmail,
                deviceId = deviceId,
                deviceName = effectiveDeviceName(prefs)
            )) {
                is SyncApiResult.Success -> {
                    persistAccountSession(res.data, revealCode = true)
                    scope.launch {
                        syncAccountNow(silent = true)
                        refreshAccountProfile()
                    }
                    res.data
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name, lastError = res.kind, lastErrorDetail = res.detail) }
                    null
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isAccountBusy = false, accountError = e.message) }
            null
        }
    }

    suspend fun loginAccount(identifier: String, password: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null, lastError = null, lastErrorDetail = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            when (val res = apiClient.loginAccount(
                baseUrl = activeBaseUrl(prefs),
                identifier = identifier,
                password = password,
                deviceId = deviceId,
                deviceName = effectiveDeviceName(prefs)
            )) {
                is SyncApiResult.Success -> {
                    persistAccountSession(res.data, revealCode = false)
                    scope.launch {
                        syncAccountNow(silent = false)
                        refreshAccountProfile()
                    }
                    true
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name, lastError = res.kind, lastErrorDetail = res.detail) }
                    false
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isAccountBusy = false, accountError = e.message) }
            false
        }
    }

    suspend fun refreshAccountProfile(): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken()
        if (!prefs.hasAccount || token.isNullOrBlank()) return false
        return when (val res = apiClient.fetchAccountMe(activeBaseUrl(prefs), token)) {
            is SyncApiResult.Success -> {
                val d = res.data
                preferencesManager.setSyncAccountInfo(
                    accountId = d.session.accountId,
                    recoveryCodePreview = prefs.recoveryCodePreview,
                    email = d.session.optionalEmail.ifBlank { null },
                    lastSyncAtMs = prefs.lastAccountSyncAtMs,
                    username = d.session.username,
                    displayName = d.session.displayName,
                    avatarColor = d.session.avatarColor,
                    bio = d.session.bio,
                    hasPassword = d.session.hasPassword
                )
                _state.update { it.copy(accountDevices = d.devices, accountSummary = d.summary) }
                true
            }
            is SyncApiResult.Failure -> false
        }
    }

    suspend fun updateAccountProfile(
        displayName: String,
        username: String,
        avatarColor: String,
        bio: String,
        email: String
    ): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken() ?: return false
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        return when (val res = apiClient.updateAccountProfile(
            baseUrl = activeBaseUrl(prefs),
            authToken = token,
            displayName = displayName,
            username = username,
            avatarColor = avatarColor,
            bio = bio,
            email = email
        )) {
            is SyncApiResult.Success -> {
                val s = res.data
                preferencesManager.setSyncAccountInfo(
                    accountId = s.accountId,
                    recoveryCodePreview = prefs.recoveryCodePreview,
                    email = s.optionalEmail.ifBlank { null },
                    lastSyncAtMs = prefs.lastAccountSyncAtMs,
                    username = s.username,
                    displayName = s.displayName,
                    avatarColor = s.avatarColor,
                    bio = s.bio,
                    hasPassword = s.hasPassword
                )
                _state.update { it.copy(isAccountBusy = false, accountNotice = "saved") }
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                false
            }
        }
    }

    suspend fun changeAccountPassword(
        newPassword: String,
        currentPassword: String? = null,
        recoveryCode: String? = null,
        revokeOtherDevices: Boolean = false
    ): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken() ?: return false
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        return when (val res = apiClient.changeAccountPassword(
            baseUrl = activeBaseUrl(prefs),
            authToken = token,
            newPassword = newPassword,
            currentPassword = currentPassword,
            recoveryCode = recoveryCode,
            revokeOtherDevices = revokeOtherDevices
        )) {
            is SyncApiResult.Success -> {
                preferencesManager.setSyncAccountInfo(
                    accountId = prefs.accountId,
                    recoveryCodePreview = prefs.recoveryCodePreview,
                    email = prefs.accountEmail,
                    lastSyncAtMs = prefs.lastAccountSyncAtMs,
                    hasPassword = true
                )
                _state.update { it.copy(isAccountBusy = false, accountNotice = "password_updated") }
                refreshAccountProfile()
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                false
            }
        }
    }

    suspend fun rotateRecoveryCode(): String? {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken() ?: return null
        _state.update { it.copy(isAccountBusy = true, accountError = null) }
        return when (val res = apiClient.rotateRecoveryCode(activeBaseUrl(prefs), token)) {
            is SyncApiResult.Success -> {
                val code = res.data
                keyStore.saveRecoveryCode(code)
                preferencesManager.setSyncAccountInfo(
                    accountId = prefs.accountId,
                    recoveryCodePreview = code.take(7) + "••••",
                    email = prefs.accountEmail,
                    lastSyncAtMs = prefs.lastAccountSyncAtMs
                )
                _state.update { it.copy(isAccountBusy = false, revealedRecoveryCode = code) }
                code
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                null
            }
        }
    }

    suspend fun revokeAccountDevice(tokenPrefix: String): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken() ?: return false
        return when (apiClient.revokeAccountDevice(activeBaseUrl(prefs), token, tokenPrefix)) {
            is SyncApiResult.Success -> {
                refreshAccountProfile()
                true
            }
            is SyncApiResult.Failure -> false
        }
    }

    suspend fun startQuickLogin(): SyncQuickLoginCode? {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken() ?: return null
        _state.update { it.copy(isAccountBusy = true, accountError = null) }
        return when (val res = apiClient.startQuickLogin(activeBaseUrl(prefs), token)) {
            is SyncApiResult.Success -> {
                _state.update { it.copy(isAccountBusy = false, quickLoginCode = res.data) }
                res.data
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                null
            }
        }
    }

    fun dismissQuickLoginCode() {
        _state.update { it.copy(quickLoginCode = null) }
    }

    suspend fun claimQuickLogin(code: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            when (val res = apiClient.claimQuickLogin(
                baseUrl = activeBaseUrl(prefs),
                code = code,
                deviceId = deviceId,
                deviceName = effectiveDeviceName(prefs)
            )) {
                is SyncApiResult.Success -> {
                    persistAccountSession(res.data, revealCode = false)
                    scope.launch {
                        syncAccountNow(silent = false)
                        refreshAccountProfile()
                    }
                    true
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                    false
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isAccountBusy = false, accountError = e.message) }
            false
        }
    }

    suspend fun requestPasswordReset(identifier: String, contact: String, note: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            when (val res = apiClient.requestPasswordReset(
                baseUrl = activeBaseUrl(prefs),
                identifier = identifier,
                contact = contact,
                note = note,
                installId = installReporter.getOrCreateInstallId()
            )) {
                is SyncApiResult.Success -> {
                    _state.update { it.copy(isAccountBusy = false, accountNotice = "reset_requested") }
                    true
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                    false
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isAccountBusy = false, accountError = e.message) }
            false
        }
    }

    suspend fun completePasswordReset(identifier: String, resetCode: String, newPassword: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, accountNotice = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            when (val res = apiClient.completePasswordReset(
                baseUrl = activeBaseUrl(prefs),
                identifier = identifier,
                resetCode = resetCode,
                newPassword = newPassword,
                deviceId = deviceId,
                deviceName = effectiveDeviceName(prefs)
            )) {
                is SyncApiResult.Success -> {
                    persistAccountSession(res.data, revealCode = false)
                    scope.launch {
                        syncAccountNow(silent = false)
                        refreshAccountProfile()
                    }
                    true
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                    false
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isAccountBusy = false, accountError = e.message) }
            false
        }
    }

    suspend fun deleteAccount(password: String? = null, recoveryCode: String? = null): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken() ?: return false
        _state.update { it.copy(isAccountBusy = true, accountError = null) }
        return when (val res = apiClient.deleteAccount(
            baseUrl = activeBaseUrl(prefs),
            authToken = token,
            password = password,
            recoveryCode = recoveryCode
        )) {
            is SyncApiResult.Success -> {
                keyStore.clearAccountSecrets()
                preferencesManager.setSyncAccountInfo(accountId = null, recoveryCodePreview = null, email = null)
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
                true
            }
            is SyncApiResult.Failure -> {
                _state.update { it.copy(isAccountBusy = false, accountError = res.detail ?: res.kind.name) }
                false
            }
        }
    }

    suspend fun createAccount(optionalEmail: String = ""): SyncAccountSession? {
        _state.update { it.copy(isAccountBusy = true, accountError = null, lastError = null, lastErrorDetail = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            when (val res = apiClient.createAccount(
                baseUrl = activeBaseUrl(prefs),
                deviceId = deviceId,
                deviceName = effectiveDeviceName(prefs),
                optionalEmail = optionalEmail
            )) {
                is SyncApiResult.Success -> {
                    val session = res.data
                    persistAccountSession(session, revealCode = true)
                    scope.launch { syncAccountNow(silent = true) }
                    session
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isAccountBusy = false, accountError = res.detail, lastError = res.kind, lastErrorDetail = res.detail) }
                    null
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isAccountBusy = false, lastError = SyncErrorKind.SERVER_ERROR, lastErrorDetail = e.message) }
            null
        }
    }

    suspend fun recoverAccount(recoveryCode: String): Boolean {
        _state.update { it.copy(isAccountBusy = true, accountError = null, lastError = null, lastErrorDetail = null) }
        return try {
            val prefs = preferencesManager.syncPreferences.first()
            when (val res = apiClient.recoverAccount(
                baseUrl = activeBaseUrl(prefs),
                recoveryCode = recoveryCode,
                deviceId = deviceId,
                deviceName = effectiveDeviceName(prefs)
            )) {
                is SyncApiResult.Success -> {
                    val session = res.data
                    persistAccountSession(session, revealCode = false)
                    syncAccountNow(silent = false)
                    refreshAccountProfile()
                    true
                }
                is SyncApiResult.Failure -> {
                    _state.update { it.copy(isAccountBusy = false, accountError = res.detail, lastError = res.kind, lastErrorDetail = res.detail) }
                    false
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isAccountBusy = false, lastError = SyncErrorKind.SERVER_ERROR, lastErrorDetail = e.message) }
            false
        }
    }

    suspend fun signOutAccount(allDevices: Boolean = false) {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken()
        if (!token.isNullOrBlank()) {
            runCatching { apiClient.logoutAccount(activeBaseUrl(prefs), token, allDevices = allDevices) }
        }
        keyStore.clearAccountSecrets()
        preferencesManager.setSyncAccountInfo(accountId = null, recoveryCodePreview = null, email = null)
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

    fun dismissRevealedRecoveryCode() {
        _state.update { it.copy(revealedRecoveryCode = null) }
    }

    fun loadStoredRecoveryCode(): String? = keyStore.loadRecoveryCode()

    suspend fun syncAccountNow(silent: Boolean = false): Boolean {
        val prefs = preferencesManager.syncPreferences.first()
        val token = keyStore.loadAccountAuthToken()
        if (!prefs.hasAccount || token.isNullOrBlank()) return false
        _state.update { it.copy(isAccountSyncing = true) }
        return try {
            val allTracks = trackRepository.getAllTracks().first()
            val favIds = trackRepository.getFavoriteTrackIds().first()
            val pendingDeletedPlaylists = preferencesManager.pendingSyncDeletedPlaylists.first()
            val pendingUnfavKeys = preferencesManager.pendingSyncUnfavoritedKeys.first()
            val favUnlikes = pendingUnfavKeys.mapNotNull { raw ->
                val parts = raw.split("::", limit = 2)
                if (parts.size == 2 && parts[1].isNotBlank()) {
                    SyncedTrackRef(title = parts[1], artist = parts[0], isFavorite = false)
                } else null
            }
            val favorites = (allTracks.filter { it.id in favIds }.take(MAX_PUSH_FAVORITES).map { t ->
                SyncedTrackRef(title = t.title, artist = t.artist, album = t.album, durationMs = t.durationMs, isFavorite = true)
            } + favUnlikes).take(1000)
            val playlists = playlistRepository.getAllPlaylists().first().take(MAX_PUSH_PLAYLISTS).map { pl ->
                val plTracks = playlistRepository.getPlaylistTracks(pl.id).first()
                    .take(MAX_PUSH_PLAYLIST_TRACKS)
                    .map { t -> SyncedTrackRef(title = t.title, artist = t.artist, album = t.album, durationMs = t.durationMs) }
                SyncedPlaylistRef(name = pl.name, tracks = plTracks)
            }
            val events = buildLocalPlayEvents().filter { it.timestamp > prefs.lastAccountSyncAtMs }
            val tags = allTracks.filter { it.mood.isNotBlank() || it.vibe.isNotBlank() }
                .take(500)
                .map { t ->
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

            var cursorMs = prefs.lastAccountSyncAtMs
            var lastServerTime = prefs.lastAccountSyncAtMs
            var lastSummary: SyncAccountSummary? = null
            var receivedUnappliedLibraryData = false
            var pages = 0
            var succeeded = true
            while (pages < 5) {
                val res = apiClient.syncAccountDelta(
                    baseUrl = activeBaseUrl(prefs),
                    authToken = token,
                    deviceId = deviceId,
                    sinceMs = cursorMs,
                    playlists = if (pages == 0) playlists else null,
                    favorites = if (pages == 0) favorites else null,
                    playEvents = if (pages == 0) events else null,
                    trackTags = if (pages == 0) tags else null,
                    deletedPlaylists = if (pages == 0) pendingDeletedPlaylists.toList() else null
                )
                when (res) {
                    is SyncApiResult.Success -> {
                        val delta = res.data
                        lastServerTime = delta.serverTimeMs
                        if (delta.summary != null) lastSummary = delta.summary
                        if (pages == 0) {
                            preferencesManager.clearPendingDeletedPlaylists(pendingDeletedPlaylists)
                            preferencesManager.clearPendingUnfavoritedKeys(pendingUnfavKeys)
                        }
                        if (delta.playEvents.isNotEmpty()) {
                            remoteStatsStore.mergeRemoteEvents(deviceId, delta.playEvents)
                        }
                        if (allTracks.isEmpty() && (
                                delta.favorites.isNotEmpty() ||
                                    delta.playlists.isNotEmpty() ||
                                    delta.trackTags.isNotEmpty() ||
                                    delta.deletedFavorites.isNotEmpty() ||
                                    delta.deletedPlaylists.isNotEmpty()
                                )
                        ) {
                            // Keep sync cursor intact until local music library finishes scanning so
                            // favorites, playlists, and tags can be restored on the next sync.
                            receivedUnappliedLibraryData = true
                        }
                        if (allTracks.isNotEmpty()) {
                            val matcher = SyncTrackMatcher.buildIndex(allTracks)
                            if (delta.deletedFavorites.isNotEmpty()) {
                                val delKeys = delta.deletedFavorites.map { it.lowercase() }.toSet()
                                val existingFavIds = trackRepository.getFavoriteTrackIds().first()
                                val echoedKeys = mutableSetOf<String>()
                                allTracks.filter { it.id in existingFavIds }.forEach { tr ->
                                    if (SyncTrackMatcher.trackKey(tr.artist, tr.title).lowercase() in delKeys) {
                                        playlistRepository.toggleFavorite(tr.id)
                                        echoedKeys.add("${tr.artist.trim()}::${tr.title.trim()}")
                                    }
                                }
                                if (echoedKeys.isNotEmpty()) {
                                    preferencesManager.clearPendingUnfavoritedKeys(echoedKeys)
                                }
                            }
                            if (delta.deletedPlaylists.isNotEmpty()) {
                                val delNames = delta.deletedPlaylists.map { it.trim().lowercase() }.toSet()
                                val echoedNames = mutableSetOf<String>()
                                playlistRepository.getAllPlaylists().first().forEach { pl ->
                                    if (pl.name.trim().lowercase() in delNames) {
                                        playlistRepository.deletePlaylist(pl.id)
                                        echoedNames.add(pl.name.trim())
                                    }
                                }
                                if (echoedNames.isNotEmpty()) {
                                    preferencesManager.clearPendingDeletedPlaylists(echoedNames)
                                }
                            }
                            if (delta.favorites.isNotEmpty()) {
                                val existingFavIds = trackRepository.getFavoriteTrackIds().first()
                                val toLike = delta.favorites.mapNotNull { ref ->
                                    if (ref.isFavorite == false) return@mapNotNull null
                                    if (remoteStatsStore.isFavoriteDismissed(ref.artist, ref.title)) return@mapNotNull null
                                    matcher.match(ref.artist, ref.title, ref.durationMs).localTrackId?.takeIf { it !in existingFavIds }
                                }
                                if (toLike.isNotEmpty()) playlistRepository.addFavorites(toLike)
                            }
                            if (delta.playlists.isNotEmpty()) {
                                val existingPlaylists = playlistRepository.getAllPlaylists().first()
                                val playlistByName = existingPlaylists.associateBy { it.name.trim().lowercase() }.toMutableMap()
                                for (remotePl in delta.playlists) {
                                    val cleanName = remotePl.name.trim()
                                    if (cleanName.isBlank()) continue
                                    val matchedIds = remotePl.tracks.mapNotNull { ref ->
                                        matcher.match(ref.artist, ref.title, ref.durationMs).localTrackId
                                    }.distinct()
                                    if (matchedIds.isEmpty()) continue
                                    val existingPl = playlistByName[cleanName.lowercase()]
                                    val targetId = existingPl?.id ?: playlistRepository.createPlaylist(cleanName)
                                    val existingTrackIds = if (existingPl != null) {
                                        playlistRepository.getPlaylistTracks(targetId).first().map { it.id }.toSet()
                                    } else emptySet()
                                    val newTrackIds = matchedIds.filterNot { it in existingTrackIds }
                                    if (newTrackIds.isNotEmpty()) {
                                        playlistRepository.addTracksToPlaylist(targetId, newTrackIds)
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
                                    trackRepository.updateTrackMoodVibe(local.id, merged.first, merged.second, nextModified)
                                }
                            }
                        }
                        if (delta.hasMoreEvents && delta.playEvents.isNotEmpty()) {
                            cursorMs = delta.playEvents.maxOf { it.timestamp }
                            pages++
                        } else {
                            break
                        }
                    }
                    is SyncApiResult.Failure -> {
                        _state.update {
                            if (silent) it.copy(isAccountSyncing = false)
                            else it.copy(isAccountSyncing = false, lastError = res.kind, lastErrorDetail = res.detail)
                        }
                        succeeded = false
                        break
                    }
                }
            }
            if (succeeded) {
                if (!receivedUnappliedLibraryData) {
                    preferencesManager.setSyncLastAccountSyncAt(lastServerTime)
                }
                _state.update { it.copy(isAccountSyncing = false, accountSummary = lastSummary ?: it.accountSummary) }
            }
            succeeded
        } catch (e: Exception) {
            _state.update {
                if (silent) it.copy(isAccountSyncing = false)
                else it.copy(isAccountSyncing = false, lastError = SyncErrorKind.SERVER_ERROR, lastErrorDetail = e.message)
            }
            false
        }
    }

    private data class PlaybackSyncSignal(
        val trackId: String?,
        val title: String?,
        val artist: String?,
        val isPlaying: Boolean,
        val privateMode: Boolean,
        val isPaired: Boolean,
        val syncListening: Boolean,
        val autoSyncForeground: Boolean
    )

    private companion object {
        const val POLL_INTERVAL_MS = 1_600L
        const val FULL_SYNC_INTERVAL_MS = 5L * 60L * 1000L
        const val PLAYBACK_DEBOUNCE_MS = 500L
        const val LISTENING_HEARTBEAT_MS = 20_000L
        const val JAM_HOST_TICK_MS = 800L
        const val JAM_HOST_SEEK_THRESHOLD_MS = 1_500L
        const val JAM_HOST_HEARTBEAT_MS = 10_000L
        const val JAM_LISTENER_POLL_MS = 1_100L
        const val JAM_DRIFT_THRESHOLD_MS = 1_200L
        const val MAX_PUSH_TRACKS = 1500
        const val MAX_PUSH_PLAYLISTS = 80
        const val MAX_PUSH_PLAYLIST_TRACKS = 300
        const val MAX_PUSH_FAVORITES = 500
        const val MAX_BATCH_DOWNLOAD = 50
        const val MAX_PENDING_REMOTE_ACTION_AGE_MS = 24L * 60L * 60L * 1000L
    }
}
