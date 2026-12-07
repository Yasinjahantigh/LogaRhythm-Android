package com.yasinjahantigh.logarhythm.feature.sync

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.sync.SyncManager
import com.yasinjahantigh.logarhythm.data.sync.SyncPlaylistImportSummary
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.DownloadRepository
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import com.yasinjahantigh.logarhythm.domain.sync.SyncCatalogSource
import com.yasinjahantigh.logarhythm.domain.sync.SyncConnectionState
import com.yasinjahantigh.logarhythm.domain.sync.SyncDeviceSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncErrorKind
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamRole
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamSession
import com.yasinjahantigh.logarhythm.domain.sync.SyncJamTrack
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningHistoryEntry
import com.yasinjahantigh.logarhythm.domain.sync.SyncListeningState
import com.yasinjahantigh.logarhythm.domain.sync.SyncPairingPayload
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import com.yasinjahantigh.logarhythm.domain.sync.SyncPreferences
import com.yasinjahantigh.logarhythm.domain.sync.SyncRoomSnapshot
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackDiffItem
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import com.yasinjahantigh.logarhythm.domain.sync.SyncedTrackRef
import com.yasinjahantigh.logarhythm.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class PeerHistoryItem(
    val key: String,
    val entry: SyncListeningHistoryEntry,
    val fromDeviceName: String,
    val fromPlatform: SyncPlatform,
    val matchedLocalTrackId: String? = null,
    val isDownloading: Boolean = false
)

@Immutable
data class PeerListeningItem(
    val deviceId: String,
    val deviceName: String,
    val platform: SyncPlatform,
    val listening: SyncListeningState,
    val matchedLocalTrackId: String? = null,
    val matchedFolderName: String? = null,
    val isDownloading: Boolean = false
)

@Immutable
data class SyncUiState(
    val prefs: SyncPreferences = SyncPreferences(),
    val effectiveDeviceName: String = "",
    val activeBaseUrl: String = "",
    val selfDeviceId: String = "",
    val room: SyncRoomSnapshot? = null,
    val peerDevices: List<SyncDeviceSnapshot> = emptyList(),
    val peerListening: List<PeerListeningItem> = emptyList(),
    val missingTracks: List<SyncTrackDiffItem> = emptyList(),
    val ownedPeerTracks: List<SyncTrackDiffItem> = emptyList(),
    val peerPlaylistsCount: Int = 0,
    val scannedFolderFileCount: Int = 0,
    val activePairCode: String? = null,
    val pairCodeExpiresAtMs: Long = 0L,
    val isBusy: Boolean = false,
    val isSyncing: Boolean = false,
    val isScanningFolders: Boolean = false,
    val isDownloadingBatch: Boolean = false,
    val lastError: SyncErrorKind? = null,
    val lastErrorDetail: String? = null,
    val connectionState: SyncConnectionState = SyncConnectionState.UNPAIRED,
    val isAccountBusy: Boolean = false,
    val isAccountSyncing: Boolean = false,
    val revealedRecoveryCode: String? = null,
    val pendingIncomingPayload: SyncPairingPayload? = null,
    val activeJam: SyncJamSession? = null,
    val jamRole: SyncJamRole = SyncJamRole.NONE,
    val jamMissingTrack: SyncJamTrack? = null,
    val jamMissingOnPeers: List<String> = emptyList(),
    val jamPendingAutoPlay: Boolean = false,
    val peerHistory: List<PeerHistoryItem> = emptyList(),
    val isJamBusy: Boolean = false,
    val hasCurrentLocalTrack: Boolean = false
)

sealed class SyncToastEvent {
    data object RoomCreated : SyncToastEvent()
    data object RoomJoined : SyncToastEvent()
    data object RoomLeft : SyncToastEvent()
    data object SyncCompleted : SyncToastEvent()
    data class DownloadEnqueued(val count: Int) : SyncToastEvent()
    data class PlaylistsImported(val summary: SyncPlaylistImportSummary) : SyncToastEvent()
    data object ListenAlongStarted : SyncToastEvent()
    data object ListenAlongNotLocal : SyncToastEvent()
    data object InvalidQrOrCode : SyncToastEvent()
    data object JamStarted : SyncToastEvent()
    data object JamJoined : SyncToastEvent()
    data object JamStopped : SyncToastEvent()
}

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val syncManager: SyncManager,
    private val preferencesManager: PreferencesManager,
    private val playerController: PlayerController,
    trackRepository: TrackRepository,
    downloadRepository: DownloadRepository
) : ViewModel() {

    private val _events = MutableSharedFlow<SyncToastEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SyncToastEvent> = _events.asSharedFlow()

    val uiState: StateFlow<SyncUiState> = combine(
        syncManager.state,
        preferencesManager.syncPreferences,
        trackRepository.getAllTracks(),
        downloadRepository.observeHistory(),
        playerController.currentTrack
    ) { runtime, prefs, localTracks, downloads, currentTrack ->
        val selfId = syncManager.deviceId
        val peers = runtime.room?.devices?.filter { it.deviceId != selfId }.orEmpty()
        val matcher = SyncTrackMatcher.buildIndex(localTracks, runtime.scannedFolderFiles, downloads)

        val peerListening = peers.mapNotNull { peer ->
            val ls = peer.listeningState ?: return@mapNotNull null
            if (!ls.isRecent()) return@mapNotNull null
            val match = matcher.match(ls.artist, ls.title)
            val key = SyncTrackMatcher.trackKey(ls.artist, ls.title)
            PeerListeningItem(
                deviceId = peer.deviceId,
                deviceName = peer.deviceName,
                platform = peer.platform,
                listening = ls,
                matchedLocalTrackId = match.localTrackId,
                matchedFolderName = match.folderName,
                isDownloading = matcher.isDownloading(ls.artist, ls.title) || key in runtime.downloadingTrackKeys
            )
        }

        val seenKeys = HashSet<String>()
        val missing = ArrayList<SyncTrackDiffItem>()
        val owned = ArrayList<SyncTrackDiffItem>()
        var playlistsCount = 0

        for (peer in peers) {
            playlistsCount += peer.playlists.size
            for (t in peer.tracks) {
                val key = SyncTrackMatcher.trackKey(t.artist, t.title)
                if (!seenKeys.add(key)) continue
                val match = matcher.match(t.artist, t.title)
                val item = SyncTrackDiffItem(
                    key = key,
                    track = t,
                    fromDeviceName = peer.deviceName,
                    fromPlatform = peer.platform,
                    isOwnedLocally = match.isOwned,
                    matchedLocalTrackId = match.localTrackId,
                    matchedFolderName = match.folderName,
                    isDownloading = matcher.isDownloading(t.artist, t.title) || key in runtime.downloadingTrackKeys
                )
                if (item.isOwnedLocally) owned.add(item) else missing.add(item)
            }
        }

        val historySeen = HashSet<String>()
        val peerHistory = peers.flatMap { peer ->
            peer.recentHistory.map { h -> Triple(peer, h, "${h.playedAtMs}|${SyncTrackMatcher.trackKey(h.artist, h.title)}") }
        }.sortedByDescending { it.second.playedAtMs }
            .mapNotNull { (peer, h, dedup) ->
                val k = SyncTrackMatcher.trackKey(h.artist, h.title)
                if (k.isBlank() || !historySeen.add(dedup)) return@mapNotNull null
                val m = matcher.match(h.artist, h.title, h.durationMs)
                PeerHistoryItem(
                    key = k,
                    entry = h,
                    fromDeviceName = peer.deviceName,
                    fromPlatform = peer.platform,
                    matchedLocalTrackId = m.localTrackId,
                    isDownloading = matcher.isDownloading(h.artist, h.title) || k in runtime.downloadingTrackKeys
                )
            }.take(30)

        val jam = runtime.activeJam
        val jamMissingOnPeers = if (jam != null) {
            peers.filter { peer ->
                if (peer.tracks.isEmpty()) return@filter false
                val asLocal = peer.tracks.mapIndexed { idx, ref ->
                    Track(
                        id = "p_$idx",
                        title = ref.title,
                        artist = ref.artist,
                        album = ref.album,
                        durationMs = ref.durationMs,
                        artworkUri = null,
                        sourceType = SourceType.LOCAL,
                        uri = ""
                    )
                }
                SyncTrackMatcher.buildIndex(asLocal).match(jam.track.artist, jam.track.title, jam.track.durationMs).localTrackId == null
            }.map { it.deviceName }
        } else emptyList()

        SyncUiState(
            prefs = prefs,
            effectiveDeviceName = syncManager.effectiveDeviceName(prefs),
            activeBaseUrl = syncManager.activeBaseUrl(prefs),
            selfDeviceId = selfId,
            room = runtime.room,
            peerDevices = peers,
            peerListening = peerListening,
            missingTracks = missing,
            ownedPeerTracks = owned,
            peerPlaylistsCount = playlistsCount,
            scannedFolderFileCount = runtime.scannedFolderFiles.size,
            activePairCode = runtime.activePairCode,
            pairCodeExpiresAtMs = runtime.pairCodeExpiresAtMs,
            isBusy = runtime.isBusy,
            isSyncing = runtime.isSyncing,
            isScanningFolders = runtime.isScanningFolders,
            isDownloadingBatch = runtime.isDownloadingBatch,
            lastError = runtime.lastError,
            lastErrorDetail = runtime.lastErrorDetail,
            connectionState = runtime.connectionState,
            isAccountBusy = runtime.isAccountBusy,
            isAccountSyncing = runtime.isAccountSyncing,
            revealedRecoveryCode = runtime.revealedRecoveryCode,
            pendingIncomingPayload = runtime.pendingIncomingPayload,
            activeJam = runtime.activeJam,
            jamRole = runtime.jamRole,
            jamMissingTrack = runtime.jamMissingTrack,
            jamMissingOnPeers = jamMissingOnPeers,
            jamPendingAutoPlay = runtime.jamPendingAutoPlay,
            peerHistory = peerHistory,
            isJamBusy = runtime.isJamBusy,
            hasCurrentLocalTrack = currentTrack != null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SyncUiState(
            effectiveDeviceName = syncManager.defaultDeviceName,
            selfDeviceId = syncManager.deviceId
        )
    )

    fun createRoom() {
        viewModelScope.launch {
            if (syncManager.createRoom()) {
                _events.tryEmit(SyncToastEvent.RoomCreated)
            }
        }
    }

    fun joinWithRawInput(rawInput: String) {
        val parsed = SyncPairingPayload.parse(rawInput)
        if (parsed == null) {
            _events.tryEmit(SyncToastEvent.InvalidQrOrCode)
            return
        }
        joinWithPayload(parsed)
    }

    fun joinWithPayload(payload: SyncPairingPayload) {
        viewModelScope.launch {
            if (syncManager.joinRoom(payload)) {
                _events.tryEmit(SyncToastEvent.RoomJoined)
            }
        }
    }

    fun dismissPendingIncomingPayload() {
        syncManager.consumePendingIncomingPayload()
    }

    fun refreshInviteCode() {
        viewModelScope.launch {
            syncManager.refreshInviteCode()
        }
    }

    fun leaveRoom() {
        viewModelScope.launch {
            syncManager.leaveRoom()
            _events.tryEmit(SyncToastEvent.RoomLeft)
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            if (syncManager.syncNow(includeLibrary = true)) {
                _events.tryEmit(SyncToastEvent.SyncCompleted)
            }
        }
    }

    fun importPlaylistsAndFavorites() {
        viewModelScope.launch {
            val summary = syncManager.importPeerPlaylistsAndFavorites()
            _events.tryEmit(SyncToastEvent.PlaylistsImported(summary))
        }
    }

    fun downloadMissingTrack(track: SyncedTrackRef) {
        viewModelScope.launch {
            if (syncManager.downloadMissingTrack(track)) {
                _events.tryEmit(SyncToastEvent.DownloadEnqueued(1))
            }
        }
    }

    fun downloadAllMissing() {
        val tracks = uiState.value.missingTracks.map { it.track }
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val count = syncManager.downloadAllMissing(tracks)
            if (count > 0) {
                _events.tryEmit(SyncToastEvent.DownloadEnqueued(count))
            }
        }
    }

    fun listenAlong(item: PeerListeningItem) {
        viewModelScope.launch {
            val ok = syncManager.listenAlong(item.listening, item.matchedLocalTrackId)
            _events.tryEmit(if (ok) SyncToastEvent.ListenAlongStarted else SyncToastEvent.ListenAlongNotLocal)
        }
    }

    fun playLocalMatchedTrack(localTrackId: String) {
        viewModelScope.launch {
            syncManager.listenAlong(
                SyncListeningState(title = "", artist = "", isPlaying = true),
                matchedLocalTrackId = localTrackId
            )
        }
    }

    fun setDeviceName(name: String) {
        viewModelScope.launch {
            preferencesManager.setSyncDeviceName(name)
        }
    }

    fun setSyncListeningState(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setSyncListeningState(enabled)
            if (uiState.value.prefs.isPaired) syncManager.syncNow(includeLibrary = false)
        }
    }

    fun setSyncLibraryTracks(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setSyncLibraryTracks(enabled)
            if (uiState.value.prefs.isPaired) syncManager.syncNow(includeLibrary = true)
        }
    }

    fun setSyncPlaylists(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setSyncPlaylists(enabled)
            if (uiState.value.prefs.isPaired) syncManager.syncNow(includeLibrary = true)
        }
    }

    fun setAutoSyncForeground(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setSyncAutoForeground(enabled)
        }
    }

    fun setBackgroundSyncKeepAlive(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setSyncBackgroundKeepAlive(enabled)
        }
    }

    fun createAccount(optionalEmail: String) {
        viewModelScope.launch {
            syncManager.createAccount(optionalEmail)
        }
    }

    fun recoverAccount(code: String) {
        viewModelScope.launch {
            if (syncManager.recoverAccount(code)) {
                _events.tryEmit(SyncToastEvent.SyncCompleted)
            }
        }
    }

    fun syncAccountNow() {
        viewModelScope.launch {
            if (syncManager.syncAccountNow(silent = false)) {
                _events.tryEmit(SyncToastEvent.SyncCompleted)
            }
        }
    }

    fun signOutAccount() {
        viewModelScope.launch {
            syncManager.signOutAccount()
        }
    }

    fun storedRecoveryCode(): String? = syncManager.loadStoredRecoveryCode()

    fun dismissRevealedRecoveryCode() {
        syncManager.dismissRevealedRecoveryCode()
    }

    fun setPreferredCatalog(source: SyncCatalogSource) {
        viewModelScope.launch {
            preferencesManager.setSyncCatalogSource(source)
        }
    }

    fun setCustomServerBaseUrl(url: String?) {
        viewModelScope.launch {
            preferencesManager.setSyncCustomServerBaseUrl(url)
        }
    }

    fun addExistingMusicFolder(treeUri: Uri) {
        viewModelScope.launch {
            syncManager.addExistingMusicFolder(treeUri)
        }
    }

    fun removeExistingMusicFolder(uri: String) {
        viewModelScope.launch {
            syncManager.removeExistingMusicFolder(uri)
        }
    }

    fun rescanExistingFolders() {
        viewModelScope.launch {
            syncManager.rescanExistingFolders()
        }
    }

    fun startLiveJam() {
        viewModelScope.launch {
            if (syncManager.startLiveJam()) {
                _events.tryEmit(SyncToastEvent.JamStarted)
            }
        }
    }

    fun joinLiveJam() {
        viewModelScope.launch {
            if (syncManager.joinLiveJam()) {
                _events.tryEmit(SyncToastEvent.JamJoined)
            }
        }
    }

    fun takeOverJamHost() {
        viewModelScope.launch {
            if (syncManager.takeOverJamHost()) {
                _events.tryEmit(SyncToastEvent.JamStarted)
            }
        }
    }

    fun leaveLiveJam() {
        syncManager.leaveLiveJam()
    }

    fun stopLiveJam() {
        viewModelScope.launch {
            if (syncManager.stopLiveJam()) {
                _events.tryEmit(SyncToastEvent.JamStopped)
            }
        }
    }

    fun downloadJamTrack() {
        viewModelScope.launch {
            if (syncManager.downloadJamTrack(autoPlayWhenReady = true)) {
                _events.tryEmit(SyncToastEvent.DownloadEnqueued(1))
            }
        }
    }

    fun skipJamToSharedTrack() {
        viewModelScope.launch {
            syncManager.skipJamToSharedTrack()
        }
    }

    fun handoffFromPeer(item: PeerListeningItem) {
        viewModelScope.launch {
            val ok = syncManager.handoffFromPeer(item.deviceId, item.listening, item.matchedLocalTrackId)
            _events.tryEmit(if (ok) SyncToastEvent.ListenAlongStarted else SyncToastEvent.ListenAlongNotLocal)
        }
    }

    fun sendDeviceCommand(targetDeviceId: String, command: String) {
        viewModelScope.launch {
            syncManager.sendDeviceCommand(targetDeviceId, command)
        }
    }

    fun playHistoryItem(item: PeerHistoryItem) {
        viewModelScope.launch {
            if (item.matchedLocalTrackId != null) {
                syncManager.listenAlong(
                    SyncListeningState(
                        title = item.entry.title,
                        artist = item.entry.artist,
                        album = item.entry.album,
                        durationMs = item.entry.durationMs,
                        positionMs = 0L,
                        isPlaying = true
                    ),
                    matchedLocalTrackId = item.matchedLocalTrackId
                )
            } else {
                val ref = SyncedTrackRef(
                    title = item.entry.title,
                    artist = item.entry.artist,
                    album = item.entry.album,
                    durationMs = item.entry.durationMs
                )
                if (syncManager.downloadMissingTrack(ref)) {
                    _events.tryEmit(SyncToastEvent.DownloadEnqueued(1))
                }
            }
        }
    }

    fun clearError() {
        syncManager.clearError()
    }
}
