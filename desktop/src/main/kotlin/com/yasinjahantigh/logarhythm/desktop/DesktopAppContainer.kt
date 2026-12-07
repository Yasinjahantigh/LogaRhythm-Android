package com.yasinjahantigh.logarhythm.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsHttpClient
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsTranslationService
import com.yasinjahantigh.logarhythm.data.lyrics.TranslationCacheDir
import com.yasinjahantigh.logarhythm.data.sources.LrclibLyricsSource
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEdit
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEngines
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettings
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.desktop.download.DesktopDownloadManager
import com.yasinjahantigh.logarhythm.desktop.library.DesktopAudioScanner
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsManager
import com.yasinjahantigh.logarhythm.desktop.playback.DesktopPlaybackController
import com.yasinjahantigh.logarhythm.desktop.playback.HybridDesktopAudioEngine
import com.yasinjahantigh.logarhythm.desktop.sync.DesktopSyncManager
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopArtworkColorExtractor
import com.yasinjahantigh.logarhythm.desktop.windows.WindowsNativeFolderPicker
import com.yasinjahantigh.logarhythm.domain.download.DownloadMetadataMerge
import com.yasinjahantigh.logarhythm.domain.download.DownloadSafetyVerifier
import com.yasinjahantigh.logarhythm.domain.mix.DailyMixGenerator
import com.yasinjahantigh.logarhythm.domain.model.DailyMix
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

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

class DesktopAppContainer : Closeable {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val paths = DesktopPaths()
    val settingsStore = DesktopSettingsStore(paths)
    val database = DesktopDatabase(paths)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val scanner = DesktopAudioScanner(paths)
    val audioBackend = HybridDesktopAudioEngine()
    val playbackController = DesktopPlaybackController(audioBackend, database, settingsStore)

    val syncApiClient = SyncApiClient(
        baseClient = httpClient,
        platform = if (DesktopPaths.isWindows()) SyncPlatform.WINDOWS else SyncPlatform.LINUX,
        defaultAppVersion = APP_VERSION,
        defaultHitEndpoint = SyncApiClient.DEFAULT_HIT_ENDPOINT
    )
    private val syncServerConfigProvider = SyncServerConfigProvider {
        settingsStore.current.syncCustomServerBaseUrl
    }

    val lyricsManager = DesktopLyricsManager(
        database = database,
        settingsStore = settingsStore,
        syncApiClient = syncApiClient,
        syncServerConfigProvider = syncServerConfigProvider
    )
    val lyricsTranslationService = LyricsTranslationService(
        cacheDirProvider = TranslationCacheDir(File(paths.dataDir, "translations")),
        okHttpClient = httpClient
    )

    val downloadManager = DesktopDownloadManager(
        paths = paths,
        database = database,
        settingsStore = settingsStore,
        scanner = scanner,
        scope = scope,
        httpClient = httpClient,
        syncApiClient = syncApiClient,
        syncServerConfigProvider = syncServerConfigProvider
    )

    val syncManager = DesktopSyncManager(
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

    private val dailyMixGenerator = DailyMixGenerator()
    private val artworkCache = ConcurrentHashMap<String, ImageBitmap>()
    private val onlineCoverCache = ConcurrentHashMap<String, String>()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _seedArtworkColor = MutableStateFlow<Color?>(null)
    val seedArtworkColor: StateFlow<Color?> = _seedArtworkColor.asStateFlow()

    private val _snackMessage = MutableStateFlow<String?>(null)
    val snackMessage: StateFlow<String?> = _snackMessage.asStateFlow()

    val visibleTracks: StateFlow<List<Track>> = combine(
        database.tracks,
        settingsStore.settings
    ) { all, cfg ->
        val hidden = cfg.hiddenTrackIds.toSet()
        if (hidden.isEmpty()) all else all.filterNot { it.id in hidden }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val hiddenTracks: StateFlow<List<Track>> = combine(
        database.tracks,
        settingsStore.settings
    ) { all, cfg ->
        val hidden = cfg.hiddenTrackIds.toSet()
        if (hidden.isEmpty()) emptyList() else all.filter { it.id in hidden }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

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
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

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
                tasteModel = tasteModel
            )
            if (mixTracks.isEmpty()) null
            else DesktopSmartMixEntry(
                type = type,
                tracks = mixTracks,
                artworkUris = SmartMixBuilder.artworkOf(mixTracks, 4)
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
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
        rescanMusicFolders()
    }

    fun showSnack(message: String) {
        _snackMessage.value = message
    }

    fun clearSnack() {
        _snackMessage.value = null
    }

    fun rescanMusicFolders() {
        if (_isScanning.value) return
        scope.launch {
            _isScanning.value = true
            try {
                val cfg = settingsStore.current
                val records = scanner.scanFolders(
                    folders = cfg.musicFolders,
                    downloadDirectory = cfg.downloadDirectory,
                    excludedFolders = cfg.excludedFolders.toSet(),
                    folderWhitelistMode = cfg.folderWhitelistMode,
                    whitelistedFolders = cfg.whitelistedFolders.toSet(),
                    minTrackDurationSec = cfg.minTrackDurationSec
                )
                withContext(Dispatchers.IO) {
                    database.replaceScannedTracks(records)
                }
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun addMusicFolder(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        val dir = File(clean)
        if (!dir.isDirectory) return
        val abs = dir.absolutePath
        settingsStore.update { st ->
            st.copy(
                musicFolders = (st.musicFolders + abs).distinct(),
                excludedFolders = st.excludedFolders.filterNot { it.equals(abs, ignoreCase = DesktopPaths.isWindows()) }
            )
        }
        rescanMusicFolders()
    }

    fun removeMusicFolder(path: String) {
        settingsStore.update { st ->
            st.copy(musicFolders = st.musicFolders.filterNot { it == path })
        }
        rescanMusicFolders()
    }

    fun excludeFolder(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        val abs = File(clean).let { f -> if (f.exists()) runCatching { f.canonicalPath }.getOrElse { f.absolutePath } else clean }
        settingsStore.update { st ->
            st.copy(excludedFolders = (st.excludedFolders + abs).distinct())
        }
        rescanMusicFolders()
    }

    fun unexcludeFolder(path: String) {
        settingsStore.update { st ->
            st.copy(excludedFolders = st.excludedFolders.filterNot { it.equals(path, ignoreCase = DesktopPaths.isWindows()) })
        }
        rescanMusicFolders()
    }

    fun setFolderWhitelistMode(enabled: Boolean) {
        settingsStore.update { st -> st.copy(folderWhitelistMode = enabled) }
        rescanMusicFolders()
    }

    fun toggleWhitelistedFolder(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        settingsStore.update { st ->
            val exists = st.whitelistedFolders.any { it.equals(clean, ignoreCase = DesktopPaths.isWindows()) }
            val next = if (exists) {
                st.whitelistedFolders.filterNot { it.equals(clean, ignoreCase = DesktopPaths.isWindows()) }
            } else {
                st.whitelistedFolders + clean
            }
            st.copy(whitelistedFolders = next.distinct())
        }
        rescanMusicFolders()
    }

    fun hideTrack(trackId: String) {
        settingsStore.update { st ->
            st.copy(hiddenTrackIds = (st.hiddenTrackIds + trackId).distinct())
        }
    }

    fun unhideTrack(trackId: String) {
        settingsStore.update { st ->
            st.copy(hiddenTrackIds = st.hiddenTrackIds.filterNot { it == trackId })
        }
    }

    fun setMinTrackDurationSec(seconds: Int) {
        settingsStore.update { st -> st.copy(minTrackDurationSec = seconds.coerceAtLeast(0)) }
        rescanMusicFolders()
    }

    fun setDownloadDirectory(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        val dir = File(clean).apply { mkdirs() }
        settingsStore.update { st ->
            st.copy(
                downloadDirectory = dir.absolutePath,
                musicFolders = (st.musicFolders + dir.absolutePath).distinct()
            )
        }
        rescanMusicFolders()
    }

    fun updateSettings(transform: (DesktopSettings) -> DesktopSettings) {
        settingsStore.update(transform)
    }

    suspend fun loadArtworkBitmap(uriOrPath: String?): ImageBitmap? {
        val key = uriOrPath?.trim()?.takeIf { it.isNotBlank() } ?: return null
        artworkCache[key]?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val bytes: ByteArray? = when {
                    key.startsWith("http://", ignoreCase = true) || key.startsWith("https://", ignoreCase = true) -> {
                        val req = Request.Builder().url(key).get().build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) resp.body?.bytes() else null
                        }
                    }
                    else -> {
                        val file = DesktopArtworkColorExtractor.resolveLocalFile(key)
                        if (file != null && file.isFile) file.readBytes() else null
                    }
                }
                if (bytes == null || bytes.isEmpty()) return@runCatching null
                val skiaDecoded = runCatching {
                    org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
                }.getOrNull()
                skiaDecoded ?: ImageIO.read(ByteArrayInputStream(bytes))?.toComposeImageBitmap()
            }.getOrNull()
        } ?: return null
        if (artworkCache.size > 400) artworkCache.clear()
        artworkCache[key] = loaded
        return loaded
    }

    suspend fun fetchOnlineArtworkUrl(artist: String, title: String, album: String = ""): String? {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val cleanAlbum = album.trim()
        if (cleanTitle.isBlank()) return null
        val cacheKey = "${cleanArtist.lowercase()}|${cleanTitle.lowercase()}|${cleanAlbum.lowercase()}"
        onlineCoverCache[cacheKey]?.let { return it }

        val found = withContext(Dispatchers.IO) {
            runCatching {
                val query = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
                val encoded = URLEncoder.encode(query, "UTF-8")
                val req = Request.Builder()
                    .url("https://itunes.apple.com/search?term=$encoded&entity=song&limit=8")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val body = resp.body?.string().orEmpty()
                    val arr = JSONObject(body).optJSONArray("results") ?: return@runCatching null
                    var bestUrl: String? = null
                    var bestScore = 0.0
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val cTitle = obj.optString("trackName").trim()
                        val cArtist = obj.optString("artistName").trim()
                        val cAlbum = obj.optString("collectionName").trim()
                        val art = obj.optString("artworkUrl100")
                            .trim()
                            .takeIf { it.startsWith("https://") }
                            ?.replace("100x100", "600x600")
                            ?: continue
                        val titleSim = DownloadSafetyVerifier.titleSimilarity(
                            DownloadMetadataMerge.normalize(cleanTitle),
                            DownloadMetadataMerge.normalize(cTitle)
                        )
                        if (titleSim < 0.72) continue
                        val artistSim = if (cleanArtist.isBlank()) 0.7 else DownloadSafetyVerifier.artistSimilarity(
                            DownloadMetadataMerge.normalize(cleanArtist),
                            DownloadMetadataMerge.normalize(cArtist)
                        )
                        if (cleanArtist.isNotBlank() && artistSim < 0.60) continue
                        val albumBonus = if (cleanAlbum.isNotBlank() && DownloadMetadataMerge.similarity(cleanAlbum, cAlbum) >= 0.6) 0.15 else 0.0
                        val score = titleSim * 0.6 + artistSim * 0.4 + albumBonus
                        if (score > bestScore) {
                            bestScore = score
                            bestUrl = art
                        }
                    }
                    bestUrl
                }
            }.getOrNull()
        }
        if (!found.isNullOrBlank()) {
            onlineCoverCache[cacheKey] = found
        }
        return found
    }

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
            val rescanned = scanner.scanSingleFile(source, isDownloaded = track.uri in database.downloadedUris.value)
            database.upsertTrack(rescanned)
            playbackController.updateTrackMetadata(rescanned.track)
            if (!edit.lyrics.isNullOrBlank()) {
                val parsed = com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser.parse(edit.lyrics!!)
                database.saveLyrics(
                    trackId = rescanned.track.id,
                    lrcText = if (parsed.isSynced) edit.lyrics else null,
                    plainText = parsed.plainText ?: if (!parsed.isSynced) edit.lyrics else null,
                    source = "embedded",
                    offsetMs = 0L
                )
                val lyrRaw = edit.lyrics!!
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
        runCatching { scope.cancel() }
        runCatching { database.close() }
    }

    companion object {
        const val APP_VERSION = "2.2.6"
    }
}
