package com.yasinjahantigh.logarhythm.desktop.download

import com.yasinjahantigh.logarhythm.data.download.DirectWebDownloader
import com.yasinjahantigh.logarhythm.data.download.DownloadSearchService
import com.yasinjahantigh.logarhythm.data.download.DownloadSourceRouter
import com.yasinjahantigh.logarhythm.data.download.TagEnricher
import com.yasinjahantigh.logarhythm.data.download.metadata.DeezerClient
import com.yasinjahantigh.logarhythm.data.download.metadata.ItunesClient
import com.yasinjahantigh.logarhythm.data.download.metadata.MetadataResolver
import com.yasinjahantigh.logarhythm.data.download.metadata.MusicBrainzClient
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyImportResult
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyImportedPlaylist
import com.yasinjahantigh.logarhythm.data.download.metadata.SpotifyPlaylistClient
import com.yasinjahantigh.logarhythm.data.download.persian.PersianWebMusicClient
import com.yasinjahantigh.logarhythm.data.download.radiojavan.RadioJavanClient
import com.yasinjahantigh.logarhythm.data.download.radiojavan.RadioJavanDownloader
import com.yasinjahantigh.logarhythm.data.download.saavn.SaavnClient
import com.yasinjahantigh.logarhythm.data.download.saavn.SaavnDownloader
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.desktop.library.DesktopAudioScanner
import com.yasinjahantigh.logarhythm.domain.download.DownloadPipelineException
import com.yasinjahantigh.logarhythm.domain.download.DownloadSafetyVerifier
import com.yasinjahantigh.logarhythm.domain.download.DownloadTitleParser
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadQuality
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchCategory
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DesktopDownloadManager(
    private val paths: DesktopPaths,
    private val database: DesktopDatabase,
    private val settingsStore: DesktopSettingsStore,
    private val scanner: DesktopAudioScanner,
    private val scope: CoroutineScope,
    private val httpClient: OkHttpClient,
    syncApiClient: SyncApiClient,
    syncServerConfigProvider: SyncServerConfigProvider
) {
    val ytDlpManager = DesktopYtDlpManager(paths, httpClient)
    val itunesClient = ItunesClient(httpClient)
    val deezerClient = DeezerClient(httpClient)
    val musicBrainzClient = MusicBrainzClient(httpClient)
    val radioJavanClient = RadioJavanClient(httpClient)
    val persianWebClient = PersianWebMusicClient(httpClient)
    val saavnClient = SaavnClient(httpClient)
    val sourceRouter = DownloadSourceRouter(httpClient)

    private val searchService = DownloadSearchService(
        ytDlp = ytDlpManager,
        saavn = saavnClient,
        radioJavan = radioJavanClient,
        persianWeb = persianWebClient,
        deezer = deezerClient,
        itunes = itunesClient,
        sourceRouter = sourceRouter
    )

    private val radioJavanDownloader = RadioJavanDownloader(httpClient, radioJavanClient)
    private val saavnDownloader = SaavnDownloader(httpClient)
    private val directWebDownloader = DirectWebDownloader(httpClient)
    internal val metadataResolver = MetadataResolver(deezerClient, itunesClient, musicBrainzClient, radioJavanClient)
    private val tagEnricher = TagEnricher()
    val spotifyPlaylistClient = SpotifyPlaylistClient(httpClient, syncServerConfigProvider, syncApiClient)

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val downloadSemaphore = Semaphore(2)

    private val _spotifyPlaylist = MutableStateFlow<SpotifyImportedPlaylist?>(null)
    val spotifyPlaylist: StateFlow<SpotifyImportedPlaylist?> = _spotifyPlaylist.asStateFlow()

    private val _spotifyBusy = MutableStateFlow(false)
    val spotifyBusy: StateFlow<Boolean> = _spotifyBusy.asStateFlow()

    private val _spotifyError = MutableStateFlow<String?>(null)
    val spotifyError: StateFlow<String?> = _spotifyError.asStateFlow()

    fun searchFlow(
        query: String,
        source: DownloadSource? = null,
        category: DownloadSearchCategory = DownloadSearchCategory.ALL
    ): Flow<DownloadSearchService.Outcome> = searchService.searchFlow(query, source, category)

    suspend fun importSpotifyPlaylist(rawUrl: String): SpotifyImportResult {
        _spotifyBusy.value = true
        _spotifyError.value = null
        return when (val res = spotifyPlaylistClient.fetchPlaylist(rawUrl)) {
            is SpotifyImportResult.Success -> {
                _spotifyPlaylist.value = res.playlist
                _spotifyBusy.value = false
                res
            }
            is SpotifyImportResult.Failure -> {
                _spotifyError.value = res.detail ?: res.kind.name
                _spotifyBusy.value = false
                res
            }
        }
    }

    fun clearSpotifyPlaylist() {
        _spotifyPlaylist.value = null
        _spotifyError.value = null
    }

    fun enqueueDirectLink(rawUrl: String) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val lower = url.lowercase()
        val isYtDlpUrl = lower.contains("youtube.com") || lower.contains("youtu.be") ||
            lower.contains("soundcloud.com") || lower.contains("bandcamp.com")
        val source = when {
            lower.contains("soundcloud.com") -> DownloadSource.SOUNDCLOUD
            lower.contains("bandcamp.com") -> DownloadSource.BANDCAMP
            isYtDlpUrl -> DownloadSource.YOUTUBE
            else -> DownloadSource.WEB_DIRECT
        }
        val titleHint = url.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
            .ifBlank { "Online Track" }
        enqueue(
            DownloadSearchResult(
                id = "url_${UUID.randomUUID().toString().take(8)}",
                title = titleHint,
                artist = "",
                source = source,
                url = url,
                durationMs = 0L,
                thumbnailUrl = null,
                kind = DownloadResultKind.TRACK
            )
        )
    }

    fun enqueueSpotifyAll(playlist: SpotifyImportedPlaylist) {
        val isAlbum = playlist.type.equals("album", ignoreCase = true)
        val results = playlist.tracks.map { sp ->
            DownloadSearchResult(
                id = "sp_${sp.id}",
                title = sp.title,
                artist = sp.artist,
                source = DownloadSource.ITUNES,
                url = "https://music.apple.com/song/${sp.id}",
                durationMs = sp.durationMs,
                thumbnailUrl = sp.artworkUrl ?: if (isAlbum) playlist.artworkUrl else null,
                kind = DownloadResultKind.TRACK,
                album = sp.album
            )
        }
        results.forEach(::enqueue)
    }

    fun enqueue(result: DownloadSearchResult): String {
        val activeOrSaved = setOf(
            DownloadStatus.QUEUED,
            DownloadStatus.DOWNLOADING,
            DownloadStatus.SAVING,
            DownloadStatus.SAVED
        )
        val normTitle = result.title.trim().lowercase()
        val normArtist = result.artist.trim().lowercase()
        val existing = database.downloads.value.firstOrNull { item ->
            item.status in activeOrSaved && (
                (result.url.isNotBlank() && item.sourceUrl == result.url) ||
                    (normTitle.isNotEmpty() && item.title.trim().lowercase() == normTitle &&
                        item.artist.trim().lowercase() == normArtist)
                )
        }
        if (existing != null) return existing.id

        val id = "dl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = System.currentTimeMillis()
        val item = DownloadItem(
            id = id,
            title = result.title,
            artist = result.artist,
            album = result.album,
            albumArtist = result.albumArtist,
            trackNumber = result.trackNumber,
            durationMs = result.durationMs,
            source = result.source,
            sourceUrl = result.url,
            videoId = result.id,
            quality = DownloadQuality.BEST,
            status = DownloadStatus.QUEUED,
            progress = 0,
            etaSeconds = 0L,
            artworkUrl = result.thumbnailUrl,
            mediaStoreId = null,
            contentUri = null,
            filePath = null,
            fileSizeBytes = 0L,
            errorKind = null,
            errorMessage = null,
            statusDetail = null,
            usedFallback = false,
            createdAt = now,
            updatedAt = now
        )
        database.upsertDownload(item)
        launchDownloadJob(item)
        return id
    }

    fun retry(item: DownloadItem) {
        val updated = item.copy(
            status = DownloadStatus.QUEUED,
            progress = 0,
            errorKind = null,
            errorMessage = null,
            updatedAt = System.currentTimeMillis()
        )
        database.upsertDownload(updated)
        launchDownloadJob(updated)
    }

    fun retryAllFailed() {
        val failed = database.downloads.value.filter { it.status == DownloadStatus.FAILED }
        failed.forEach(::retry)
    }

    fun cancel(downloadId: String) {
        activeJobs.remove(downloadId)?.cancel()
        radioJavanDownloader.cancel(downloadId)
        saavnDownloader.cancel(downloadId)
        directWebDownloader.cancel(downloadId)
        val existing = database.downloads.value.firstOrNull { it.id == downloadId } ?: return
        if (existing.isActive) {
            database.upsertDownload(
                existing.copy(
                    status = DownloadStatus.CANCELLED,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private fun launchDownloadJob(initial: DownloadItem) {
        val job = scope.launch(Dispatchers.IO) {
            var current = initial
            val workspace = File(paths.dataDir, "dl-work-${initial.id}").apply { mkdirs() }
            try {
                downloadSemaphore.withPermit {
                    fun reportProgress(pct: Float, eta: Long, detail: String?) {
                        val p = pct.toInt().coerceIn(0, 99)
                        current = current.copy(
                            status = DownloadStatus.DOWNLOADING,
                            progress = p,
                            etaSeconds = eta,
                            statusDetail = detail,
                            updatedAt = System.currentTimeMillis()
                        )
                        database.upsertDownload(current)
                    }

                    reportProgress(1f, 0L, "Resolving source...")
                    var lastErr: Exception? = null
                    var resolvedPair: Pair<File, Boolean>? = null
                    for (attempt in 0..1) {
                        try {
                            resolvedPair = acquireAudioFile(current, workspace, ::reportProgress)
                            break
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (e: Exception) {
                            lastErr = e
                            val msg = e.message.orEmpty()
                            val transient = msg.contains("403") || msg.contains("429") ||
                                msg.contains("timeout", ignoreCase = true) ||
                                msg.contains("No downloadable audio", ignoreCase = true)
                            if (attempt == 0 && transient) {
                                reportProgress(2f, 0L, "Retrying backup source...")
                                delay(1_500L)
                            } else {
                                throw e
                            }
                        }
                    }
                    val (downloadedFile, usedFallback) = resolvedPair ?: throw (lastErr ?: IllegalStateException("Download failed"))

                    current = current.copy(
                    status = DownloadStatus.SAVING,
                    progress = 96,
                    statusDetail = "Tagging & saving...",
                    updatedAt = System.currentTimeMillis()
                )
                database.upsertDownload(current)

                val resolvedMeta = runCatching {
                    metadataResolver.resolve(current.title, current.artist, current.durationMs, replaceArtist = false)
                }.getOrNull()

                val finalTitle = resolvedMeta?.title?.takeIf { it.isNotBlank() } ?: current.title
                val finalArtist = resolvedMeta?.artist?.takeIf { it.isNotBlank() } ?: current.artist
                val finalAlbum = resolvedMeta?.album?.takeIf { it.isNotBlank() } ?: current.album
                val artUrl = resolvedMeta?.artworkUrl ?: current.artworkUrl
                val artBytes = artUrl?.let { fetchBytes(it) }

                runCatching {
                    tagEnricher.enrich(
                        file = downloadedFile,
                        title = finalTitle,
                        artist = finalArtist,
                        album = finalAlbum,
                        genre = resolvedMeta?.genre,
                        artwork = artBytes,
                        year = resolvedMeta?.year,
                        trackNumber = resolvedMeta?.trackNumber ?: current.trackNumber.takeIf { it > 0 },
                        discNumber = resolvedMeta?.discNumber,
                        composer = resolvedMeta?.composer
                    )
                }

                val targetDir = File(
                    settingsStore.current.downloadDirectory.ifBlank { paths.defaultDownloadsDir.absolutePath }
                ).apply { mkdirs() }

                val baseName = listOf(finalArtist, finalTitle).filter { it.isNotBlank() }.joinToString(" - ")
                    .ifBlank { finalTitle }
                val safeName = DownloadTitleParser.sanitizeFileName(baseName)
                val ext = downloadedFile.extension.ifBlank { "mp3" }
                var destFile = File(targetDir, "$safeName.$ext")
                var suffix = 2
                while (destFile.exists()) {
                    destFile = File(targetDir, "$safeName ($suffix).$ext")
                    suffix++
                }
                if (!downloadedFile.renameTo(destFile)) {
                    downloadedFile.copyTo(destFile, overwrite = true)
                    downloadedFile.delete()
                }

                // Ensure download directory is in scanned folders and register immediately
                val folderPath = targetDir.absolutePath
                if (folderPath !in settingsStore.current.musicFolders) {
                    settingsStore.update { it.copy(musicFolders = (it.musicFolders + folderPath).distinct()) }
                }
                val scanned = scanner.scanSingleFile(destFile, isDownloaded = true)
                database.upsertTrack(scanned)

                database.upsertDownload(
                    current.copy(
                        title = finalTitle,
                        artist = finalArtist,
                        album = finalAlbum,
                        status = DownloadStatus.SAVED,
                        progress = 100,
                        filePath = destFile.absolutePath,
                        fileSizeBytes = destFile.length(),
                        artworkUrl = artUrl,
                        usedFallback = usedFallback,
                        statusDetail = null,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                }
            } catch (c: CancellationException) {
                database.upsertDownload(
                    current.copy(
                        status = DownloadStatus.CANCELLED,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                throw c
            } catch (e: Exception) {
                val kind = (e as? DownloadPipelineException)?.kind ?: DownloadErrorKind.UNKNOWN
                database.upsertDownload(
                    current.copy(
                        status = DownloadStatus.FAILED,
                        errorKind = kind,
                        errorMessage = e.message ?: "Download failed",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } finally {
                activeJobs.remove(initial.id)
                runCatching { workspace.deleteRecursively() }
            }
        }
        activeJobs[initial.id] = job
    }

    private suspend fun acquireAudioFile(
        item: DownloadItem,
        workspace: File,
        onProgress: (Float, Long, String?) -> Unit
    ): Pair<File, Boolean> {
        when (item.source) {
            DownloadSource.WEB_DIRECT -> {
                val f = directWebDownloader.download(item.sourceUrl, item.id, workspace, onProgress)
                return f to false
            }
            DownloadSource.PERSIAN_WEB -> {
                val pw = runCatching {
                    directWebDownloader.download(item.sourceUrl, item.id, workspace, onProgress)
                }.getOrNull()
                if (pw != null) return pw to false
            }
            DownloadSource.RADIOJAVAN -> {
                val rj = runCatching {
                    radioJavanDownloader.download(item.videoId, item.sourceUrl, item.id, workspace, onProgress)
                }.getOrNull()
                if (rj != null) return rj to false
            }
            DownloadSource.SAAVN -> {
                val sv = runCatching {
                    saavnDownloader.download(item.sourceUrl, item.videoId, item.id, workspace, onProgress)
                }.getOrNull()
                if (sv != null) return sv to false
            }
            DownloadSource.YOUTUBE, DownloadSource.SOUNDCLOUD, DownloadSource.BANDCAMP -> {
                if (item.sourceUrl.startsWith("http")) {
                    val f = ytDlpManager.downloadAudio(item.sourceUrl, "${item.artist} - ${item.title}", workspace, onProgress)
                    return f to false
                }
            }
            DownloadSource.DEEZER, DownloadSource.ITUNES -> {
                // Resolved below via ranked direct audio mirrors then yt-dlp fallback
            }
        }

        // Cross-source audio resolution for catalog tracks (Deezer / iTunes / Spotify) and fallbacks
        val query = listOf(item.artist, item.title).filter { it.isNotBlank() }.joinToString(" ").trim()
        val rankedSources = sourceRouter.rankedAudioDownloadSources()
        for (src in rankedSources) {
            if (src == DownloadSource.RADIOJAVAN) {
                val cands = runCatching { radioJavanClient.search(query, 8) }.getOrDefault(emptyList())
                val best = DownloadSafetyVerifier.findBestMatch(
                    expectedSource = item.source,
                    expectedTrackId = item.videoId,
                    expectedTitle = item.title,
                    expectedArtist = item.artist,
                    expectedDurationMs = item.durationMs,
                    candidates = cands,
                    candidateSource = DownloadSource.RADIOJAVAN,
                    trackIdExtractor = { it.id },
                    titleExtractor = { it.title },
                    artistExtractor = { it.artist },
                    durationExtractor = { it.durationMs }
                )
                if (best != null) {
                    val f = runCatching {
                        radioJavanDownloader.download(best.id, best.url, item.id, workspace, onProgress)
                    }.getOrNull()
                    if (f != null) return f to (item.source != DownloadSource.DEEZER && item.source != DownloadSource.ITUNES)
                }
            } else if (src == DownloadSource.PERSIAN_WEB) {
                val cands = runCatching { persianWebClient.search(query, 8) }.getOrDefault(emptyList())
                val tNorm = item.title.lowercase().split(Regex("[^a-z0-9\u0600-\u06FF]+")).filter { it.length >= 2 }
                val best = DownloadSafetyVerifier.findBestMatch(
                    expectedSource = item.source,
                    expectedTrackId = item.videoId,
                    expectedTitle = item.title,
                    expectedArtist = item.artist,
                    expectedDurationMs = item.durationMs,
                    candidates = cands,
                    candidateSource = DownloadSource.PERSIAN_WEB,
                    trackIdExtractor = { it.id },
                    titleExtractor = { it.title },
                    artistExtractor = { it.artist },
                    durationExtractor = { it.durationMs }
                ) ?: cands.firstOrNull { cand ->
                    val hay = (cand.title + " " + cand.artist + " " + cand.url).lowercase()
                    tNorm.isNotEmpty() && tNorm.all { hay.contains(it) }
                }
                if (best != null) {
                    val f = runCatching {
                        directWebDownloader.download(best.url, item.id, workspace, onProgress)
                    }.getOrNull()
                    if (f != null) return f to (item.source != DownloadSource.DEEZER && item.source != DownloadSource.ITUNES)
                }
            } else if (src == DownloadSource.SAAVN) {
                val cands = runCatching { saavnClient.search(query, 8) }.getOrDefault(emptyList())
                val best = DownloadSafetyVerifier.findBestMatch(
                    expectedSource = item.source,
                    expectedTrackId = item.videoId,
                    expectedTitle = item.title,
                    expectedArtist = item.artist,
                    expectedDurationMs = item.durationMs,
                    candidates = cands,
                    candidateSource = DownloadSource.SAAVN,
                    trackIdExtractor = { it.id },
                    titleExtractor = { it.title },
                    artistExtractor = { it.artist },
                    durationExtractor = { it.durationMs }
                )
                if (best != null) {
                    val f = runCatching {
                        saavnDownloader.download(best.url, best.id, item.id, workspace, onProgress)
                    }.getOrNull()
                    if (f != null) return f to (item.source != DownloadSource.DEEZER && item.source != DownloadSource.ITUNES)
                }
            }
        }

        // Fallback to yt-dlp YouTube search (downloads yt-dlp.exe automatically on first need)
        ytDlpManager.ensureBinary { pct ->
            onProgress(pct * 0.15f, 0L, "Preparing yt-dlp... $pct%")
        }
        val ytOutcome = ytDlpManager.search(query, setOf(DownloadSource.YOUTUBE))
        val ytMatch = DownloadSafetyVerifier.findBestMatch(
            expectedSource = item.source,
            expectedTrackId = item.videoId,
            expectedTitle = item.title,
            expectedArtist = item.artist,
            expectedDurationMs = item.durationMs,
            candidates = ytOutcome.results,
            candidateSource = DownloadSource.YOUTUBE,
            trackIdExtractor = { it.id },
            titleExtractor = { it.title },
            artistExtractor = { it.artist },
            durationExtractor = { it.durationMs }
        ) ?: ytOutcome.results.firstOrNull()
            ?: throw DownloadPipelineException(
                DownloadErrorKind.CONTENT,
                "No downloadable audio source matched '${item.title}'."
            )

        val f = ytDlpManager.downloadAudio(ytMatch.url, "${item.artist} - ${item.title}", workspace, onProgress)
        return f to true
    }

    private fun fetchBytes(url: String): ByteArray? = runCatching {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.bytes()?.takeIf { it.isNotEmpty() && it.size <= 8 * 1024 * 1024 }
        }
    }.getOrNull()
}
