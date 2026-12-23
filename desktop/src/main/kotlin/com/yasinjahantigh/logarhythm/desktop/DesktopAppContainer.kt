package com.yasinjahantigh.logarhythm.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsHttpClient
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsTranslationService
import com.yasinjahantigh.logarhythm.data.lyrics.TranslationCacheDir
import com.yasinjahantigh.logarhythm.data.audio.DesktopPcmExtractor
import com.yasinjahantigh.logarhythm.data.audio.DesktopTinyAsrBinding
import com.yasinjahantigh.logarhythm.data.model.FileTinyAsrModelStore
import com.yasinjahantigh.logarhythm.data.model.ModelDownloader
import com.yasinjahantigh.logarhythm.data.sources.LrclibLyricsSource
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEdit
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEngines
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettings
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.desktop.download.DesktopDownloadManager
import com.yasinjahantigh.logarhythm.desktop.library.DesktopAudioScanner
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsManager
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsSyncController
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopPlaybackController
import com.yasinjahantigh.logarhythm.desktop.playback.HybridDesktopAudioEngine
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncManager
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopArtworkColorExtractor
import com.yasinjahantigh.logarhythm.desktop.update.DesktopUpdateManager
import com.yasinjahantigh.logarhythm.desktop.windows.WindowsNativeFolderPicker
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncManager
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncManagerImpl
import com.yasinjahantigh.logarhythm.domain.mix.DailyMixGenerator
import com.yasinjahantigh.logarhythm.domain.model.DailyMix
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsr
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsrProvider
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrManifest
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.smart.SmartMixBuilder
import com.yasinjahantigh.logarhythm.domain.smart.SmartMixType
import com.yasinjahantigh.logarhythm.domain.smart.UserTasteModel
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.Closeable
import java.io.File
import java.util.concurrent.TimeUnit

enum class DesktopNavDestination {
    HOME,
    LIBRARY,
    SMART_MIXES,
    STATS,
    DOWNLOADS,
    SYNC,
    SETTINGS
}

data class DesktopSmartMixEntry(
    val type: SmartMixType,
    val tracks: List<Track>,
    val artworkUris: List<String>
)

data class DesktopSnackEvent(
    val id: Long = System.nanoTime(),
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

class DesktopAppContainer : Closeable {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val paths = DesktopPaths()
    val settingsStore = DesktopSettingsStore(paths)
    val database = DesktopDatabase(paths)

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val artworkLoader: DesktopArtworkLoader by lazy {
        DesktopArtworkLoader(httpClient)
    }

    val updateManager: DesktopUpdateManager by lazy {
        DesktopUpdateManager(scope, paths, httpClient, APP_VERSION)
    }

    val scanner = DesktopAudioScanner(paths)
    val audioBackend = HybridDesktopAudioEngine()
    val playbackController = DesktopPlaybackController(audioBackend, database, settingsStore).also { controller ->
        controller.restoreSavedQueue(database.tracks.value)
    }

    val syncApiClient: SyncApiClient by lazy {
        SyncApiClient(
            baseClient = httpClient,
            platform = if (DesktopPaths.isWindows()) SyncPlatform.WINDOWS else SyncPlatform.LINUX,
            defaultAppVersion = APP_VERSION,
            defaultHitEndpoint = SyncApiClient.DEFAULT_HIT_ENDPOINT
        )
    }
    private val syncServerConfigProvider = SyncServerConfigProvider {
        settingsStore.current.syncCustomServerBaseUrl
    }

    val lyricsManager: DesktopLyricsManager by lazy {
        DesktopLyricsManager(
            database = database,
            settingsStore = settingsStore,
            syncApiClient = syncApiClient,
            syncServerConfigProvider = syncServerConfigProvider
        )
    }

    val lyricsTranslationService: LyricsTranslationService by lazy {
        LyricsTranslationService(
            cacheDirProvider = TranslationCacheDir(File(paths.dataDir, "translations")),
            okHttpClient = httpClient
        )
    }

    /** On-device TinyASR model store (downloaded once, kept in the app data directory). */
    val tinyAsrModelStore: FileTinyAsrModelStore by lazy {
        FileTinyAsrModelStore(File(paths.dataDir, "tinyasr"), TinyAsrManifest.EN_FA)
    }

    /** On-device lyrics synchronization pipeline (model download, align, generate). */
    val lyricsSyncManager: LyricsSyncManager by lazy {
        LyricsSyncManagerImpl(
            modelDownloader = ModelDownloader(httpClient),
            pcmExtractor = DesktopPcmExtractor(),
            modelStore = tinyAsrModelStore,
            nativeProvider = object : NativeTinyAsrProvider {
                override fun isAvailable(): Boolean = DesktopTinyAsrBinding.isAvailable()
                override fun provide(): NativeTinyAsr? =
                    if (DesktopTinyAsrBinding.isAvailable()) DesktopTinyAsrBinding() else null
                override fun loadError(): String? = DesktopTinyAsrBinding.getLoadError()
            }
        )
    }

    val lyricsSyncController: DesktopLyricsSyncController by lazy {
        DesktopLyricsSyncController(
            syncManager = lyricsSyncManager,
            database = database,
            onLyricsSaved = { track -> lyricsManager.loadForTrack(track, forceOnline = false) },
            onLyricsShareable = { track, lrc, synced ->
                lyricsManager.contributeLyrics(track, lrc, synced)
            }
        )
    }

    val downloadManager: DesktopDownloadManager by lazy {
        DesktopDownloadManager(
            paths = paths,
            database = database,
            settingsStore = settingsStore,
            scanner = scanner,
            scope = scope,
            httpClient = httpClient,
            syncApiClient = syncApiClient,
            syncServerConfigProvider = syncServerConfigProvider
        )
    }

    val syncManager: DesktopSyncManager by lazy {
        DesktopSyncManager(
            apiClient = syncApiClient,
            database = database,
            settingsStore = settingsStore,
            playbackController = playbackController,
            downloadManager = downloadManager,
            scope = scope,
            appVersion = APP_VERSION,
            metadataResolver = downloadManager.metadataResolver,
            lrclibLyricsSource = LrclibLyricsSource(LyricsHttpClient())
        )
    }

    val recoApiClient = com.yasinjahantigh.logarhythm.domain.reco.RecoApiClient(httpClient)

    val recoNeighborsStore by lazy {
        com.yasinjahantigh.logarhythm.desktop.reco.DesktopRecoNeighborsStore(paths, recoApiClient, settingsStore)
    }

    private val recoManager by lazy {
        com.yasinjahantigh.logarhythm.desktop.reco.DesktopRecoManager(
            database = database,
            settingsStore = settingsStore,
            api = recoApiClient,
            scope = scope
        )
    }

    private val dailyMixGenerator by lazy { DailyMixGenerator() }

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()
    private val rescanMutex = Mutex()

    private val _seedArtworkColor = MutableStateFlow<Color?>(null)
    val seedArtworkColor: StateFlow<Color?> = _seedArtworkColor.asStateFlow()

    private val _snackEvent = MutableStateFlow<DesktopSnackEvent?>(null)
    val snackEvent: StateFlow<DesktopSnackEvent?> = _snackEvent.asStateFlow()

    val visibleTracks: StateFlow<List<Track>> = combine(
        database.tracks,
        settingsStore.settings.map { it.hiddenTrackIds }.distinctUntilChanged()
    ) { all, hiddenList ->
        if (hiddenList.isEmpty()) all
        else {
            val hidden = hiddenList.toHashSet()
            all.filterNot { it.id in hidden }
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val hiddenTracks: StateFlow<List<Track>> = combine(
        database.tracks,
        settingsStore.settings.map { it.hiddenTrackIds }.distinctUntilChanged()
    ) { all, hiddenList ->
        if (hiddenList.isEmpty()) emptyList()
        else {
            val hidden = hiddenList.toHashSet()
            all.filter { it.id in hidden }
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val dailyMixes: StateFlow<List<DailyMix>> = combine(
        visibleTracks,
        database.playEvents,
        database.favoriteIds
    ) { tracks, events, favs ->
        if (tracks.isEmpty()) emptyList()
        else dailyMixGenerator.generateMixes(
            allTracks = tracks,
            playEvents = events,
            favoriteTrackIds = favs
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val smartMixEntries: StateFlow<List<DesktopSmartMixEntry>> = combine(
        visibleTracks,
        database.playStats,
        database.playEvents,
        database.favoriteIds,
        database.downloadedUris,
        database.lyricsTrackIds
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val tracks = values[0] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val playStats = values[1] as Map<String, com.yasinjahantigh.logarhythm.domain.model.TrackPlayStat>
        @Suppress("UNCHECKED_CAST")
        val playEvents = values[2] as List<com.yasinjahantigh.logarhythm.domain.model.PlayEvent>
        @Suppress("UNCHECKED_CAST")
        val favoriteIds = values[3] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val downloadedUris = values[4] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val lyricsIds = values[5] as Set<String>

        if (tracks.isEmpty()) return@combine emptyList()
val now = System.currentTimeMillis()
        val tasteModel = UserTasteModel.build(tracks, playEvents, favoriteIds, nowMs = now)
        val cohort = recoNeighborsStore.signals()
        SmartMixType.entries.mapNotNull { type ->
            val mixTracks = SmartMixBuilder.build(
                type = type,
                tracks = tracks,
                playStats = playStats,
                favoriteIds = favoriteIds,
                downloadedUris = downloadedUris,
                lyricsTrackIds = lyricsIds,
                now = now,
                playEvents = playEvents,
tasteModel = tasteModel,
                cohort = cohort
            )
            if (mixTracks.isEmpty()) null
            else DesktopSmartMixEntry(
                type = type,
                tracks = mixTracks,
                artworkUris = SmartMixBuilder.artworkOf(mixTracks, 4)
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    init {
        scope.launch {
            settingsStore.persistenceError
                .filterNotNull()
                .distinctUntilChanged()
                .collect { showSnack(it) }
        }
        scope.launch {
            playbackController.currentTrack
                .map { it?.id to it?.artworkUri }
                .distinctUntilChanged()
                .collect { (trackId, artUri) ->
                    val current = playbackController.currentTrack.value
                    _seedArtworkColor.value = withContext(Dispatchers.IO) {
                        DesktopArtworkColorExtractor.extractFromUriOrPath(artUri)
                    }
                    if (current != null && current.id == trackId) {
                        lyricsManager.loadForTrack(current, forceOnline = false)
                    } else if (trackId == null) {
                        lyricsManager.loadForTrack(null)
                    }
                }
        }
        rescanMusicFolders(completionMessage = null)
        recoManager.start()
scope.launch {
            // Warm the small collective slice for the library we actually own (wait for the first scan).
            val tracks = database.tracks.first { it.isNotEmpty() }
            val events = database.playEvents.value
            val keys = com.yasinjahantigh.logarhythm.domain.reco.CohortRanker.seedKeys(events, tracks, limit = 60)
            if (keys.isNotEmpty()) runCatching { recoNeighborsStore.refresh(keys) }
        }
    }

    fun setRecoContributionEnabled(enabled: Boolean) {
        scope.launch { recoManager.setEnabled(enabled) }
    }

    fun showSnack(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        _snackEvent.value = DesktopSnackEvent(
            message = message,
            actionLabel = actionLabel,
            onAction = onAction
        )
    }

    fun clearSnack() {
        _snackEvent.value = null
    }

    fun rescanMusicFolders(completionMessage: ((Int) -> String)? = null) {
        scope.launch {
            rescanMutex.withLock {
                _isScanning.value = true
                try {
                    val cfg = settingsStore.current
                    val ignoreCase = com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths.isWindows()
                    val existingTracksByPath = database.tracks.value.associateBy { track ->
                        val raw = track.filePath.ifBlank { return@associateBy "" }
                        val canonical = runCatching { File(raw).canonicalPath }.getOrElse { raw }
                        if (ignoreCase) canonical.lowercase() else canonical
                    }.filterKeys { it.isNotEmpty() }
                    val result = scanner.scanFolders(
                        folders = cfg.musicFolders,
                        downloadDirectory = cfg.downloadDirectory,
                        excludedFolders = cfg.excludedFolders.toSet(),
                        folderWhitelistMode = cfg.folderWhitelistMode,
                        whitelistedFolders = cfg.whitelistedFolders.toSet(),
                        minTrackDurationSec = cfg.minTrackDurationSec,
                        existingTracksByPath = existingTracksByPath
                    )
                    withContext(Dispatchers.IO) {
                        database.replaceScannedTracks(result.records, result.unavailableRoots)
                    }
                    playbackController.restoreSavedQueue(database.tracks.value)
                    completionMessage?.let { msgBuilder ->
                        showSnack(msgBuilder(result.records.size))
                    }
                } finally {
                    _isScanning.value = false
                }
            }
        }
    }

    fun addMusicFolder(path: String, completionMessage: ((Int) -> String)? = null) {
        val clean = path.trim()
        if (clean.isBlank()) return
        val dir = File(clean)
        if (!dir.isDirectory) return
        val abs = dir.absolutePath
        if (!saveSettings { st ->
            st.copy(
                musicFolders = (st.musicFolders + abs).distinct(),
                excludedFolders = st.excludedFolders.filterNot { it.equals(abs, ignoreCase = DesktopPaths.isWindows()) }
            )
        }) return
        rescanMusicFolders(completionMessage = completionMessage)
    }

    fun removeMusicFolder(path: String) {
        if (!saveSettings { st ->
            st.copy(musicFolders = st.musicFolders.filterNot { it == path })
        }) return
        rescanMusicFolders()
    }

    fun excludeFolder(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        val abs = File(clean).let { f -> if (f.exists()) runCatching { f.canonicalPath }.getOrElse { f.absolutePath } else clean }
        if (!saveSettings { st ->
            st.copy(excludedFolders = (st.excludedFolders + abs).distinct())
        }) return
        rescanMusicFolders()
    }

    fun unexcludeFolder(path: String) {
        if (!saveSettings { st ->
            st.copy(excludedFolders = st.excludedFolders.filterNot { it.equals(path, ignoreCase = DesktopPaths.isWindows()) })
        }) return
        rescanMusicFolders()
    }

    fun setFolderWhitelistMode(enabled: Boolean) {
        if (!saveSettings { st -> st.copy(folderWhitelistMode = enabled) }) return
        rescanMusicFolders()
    }

    fun toggleWhitelistedFolder(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        if (!saveSettings { st ->
            val exists = st.whitelistedFolders.any { it.equals(clean, ignoreCase = DesktopPaths.isWindows()) }
            val next = if (exists) {
                st.whitelistedFolders.filterNot { it.equals(clean, ignoreCase = DesktopPaths.isWindows()) }
            } else {
                st.whitelistedFolders + clean
            }
            st.copy(whitelistedFolders = next.distinct())
        }) return
        rescanMusicFolders()
    }

    fun hideTrack(trackId: String) {
        saveSettings { st ->
            st.copy(hiddenTrackIds = (st.hiddenTrackIds + trackId).distinct())
        }
    }

    fun unhideTrack(trackId: String) {
        saveSettings { st ->
            st.copy(hiddenTrackIds = st.hiddenTrackIds.filterNot { it == trackId })
        }
    }

    fun setMinTrackDurationSec(seconds: Int) {
        if (!saveSettings { st -> st.copy(minTrackDurationSec = seconds.coerceAtLeast(0)) }) return
        rescanMusicFolders()
    }

    fun setDownloadDirectory(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        val dir = File(clean).apply { mkdirs() }
        if (!saveSettings { st ->
            st.copy(
                downloadDirectory = dir.absolutePath,
                musicFolders = (st.musicFolders + dir.absolutePath).distinct()
            )
        }) return
        rescanMusicFolders()
    }

    fun updateSettings(transform: (DesktopSettings) -> DesktopSettings) {
        saveSettings(transform)
    }

    private fun saveSettings(transform: (DesktopSettings) -> DesktopSettings): Boolean =
        settingsStore.update(transform)

    suspend fun loadArtworkBitmap(
        uriOrPath: String?,
        maxDimPx: Int = DesktopArtworkLoader.SizeBucket.CARD.maxDimPx
    ): ImageBitmap? = artworkLoader.loadBitmap(uriOrPath, maxDimPx)

    suspend fun fetchOnlineArtworkUrl(artist: String, title: String, album: String = ""): String? =
        artworkLoader.fetchOnlineArtworkUrl(artist, title, album)

    suspend fun editTrackTags(track: Track, edit: TagEdit): Boolean = withContext(Dispatchers.IO) {
        val source = File(track.filePath)
        if (!source.isFile) return@withContext false
        val engine = TagEngines.detect(source) ?: return@withContext false
        val tmp = File(source.parentFile, "${source.nameWithoutExtension}.tmp.${source.extension}")
        try {
            engine.rewrite(source, tmp, edit)
            if (!tmp.isFile || tmp.length() == 0L) return@withContext false
            if (!tmp.renameTo(source)) {
                tmp.copyTo(source, overwrite = true)
                tmp.delete()
            }
            artworkLoader.invalidate(track.artworkUri)
            val rescanned = scanner.scanSingleFile(source, isDownloaded = track.uri in database.downloadedUris.value)
            artworkLoader.invalidate(rescanned.track.artworkUri)
            database.upsertTrack(rescanned)
            playbackController.updateTrackMetadata(rescanned.track)
            if (!edit.lyrics.isNullOrBlank()) {
                val lyrRaw = edit.lyrics!!
                val parsed = LrcParser.parse(lyrRaw)
                database.saveLyrics(
                    trackId = rescanned.track.id,
                    lrcText = if (parsed.isSynced) lyrRaw else null,
                    plainText = parsed.plainText ?: if (!parsed.isSynced) lyrRaw else null,
                    source = "embedded",
                    offsetMs = 0L
                )
                lyricsManager.loadForTrack(rescanned.track, forceOnline = false)
                scope.launch { lyricsManager.contributeLyrics(rescanned.track, lyrRaw, parsed.isSynced) }
            }
            true
        } catch (_: Throwable) {
            runCatching { tmp.delete() }
            false
        }
    }

    suspend fun pickDirectoryDialog(title: String): String? = withContext(Dispatchers.IO) {
        WindowsNativeFolderPicker.pickFolder(
            title = title,
            initialDirectory = settingsStore.current.downloadDirectory
        )
    }

    override fun close() {
        runCatching { playbackController.release() }
        runCatching { artworkLoader.clear() }
        runCatching { scope.cancel() }
        runCatching { database.close() }
        runCatching {
            httpClient.dispatcher.executorService.shutdown()
            httpClient.connectionPool.evictAll()
        }
    }

    companion object {
        const val APP_VERSION = "3.0.0"
    }
}
