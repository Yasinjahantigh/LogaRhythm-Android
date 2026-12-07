package com.yasinjahantigh.logarhythm.data.download

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.yasinjahantigh.logarhythm.BuildConfig
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.core.library.LibrarySync
import com.yasinjahantigh.logarhythm.data.analytics.AppLog
import com.yasinjahantigh.logarhythm.data.download.metadata.DeezerClient
import com.yasinjahantigh.logarhythm.data.download.metadata.MetadataResolver
import com.yasinjahantigh.logarhythm.data.download.saavn.SaavnClient
import com.yasinjahantigh.logarhythm.data.room.DownloadDao
import com.yasinjahantigh.logarhythm.data.sources.LrclibLyricsSource
import com.yasinjahantigh.logarhythm.data.download.TagEnrichStatus
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.download.DownloadErrorClassifier
import com.yasinjahantigh.logarhythm.domain.download.DownloadMetadataMerge
import com.yasinjahantigh.logarhythm.domain.download.DownloadPipelineException
import com.yasinjahantigh.logarhythm.domain.download.DownloadSafetyVerifier
import com.yasinjahantigh.logarhythm.domain.download.DownloadTitleParser
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchCategory
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.DownloadStatus
import com.yasinjahantigh.logarhythm.domain.model.DOWNLOAD_NETWORK_RETRY_DETAIL
import com.yasinjahantigh.logarhythm.domain.model.DOWNLOAD_SAVED_WITHOUT_TAGS_DETAIL
import com.yasinjahantigh.logarhythm.domain.model.DOWNLOAD_TAG_WRITE_FAILED_DETAIL
import com.yausername.youtubedl_android.YoutubeDL
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.abs

@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val dao: DownloadDao,
    private val runtime: YtDlpRuntime,
    private val searchService: YtDlpSearchService,
    private val downloader: YtDlpDownloader,
    private val saavnClient: SaavnClient,
    private val saavnDownloader: com.yasinjahantigh.logarhythm.data.download.saavn.SaavnDownloader,
    private val radioJavanClient: com.yasinjahantigh.logarhythm.data.download.radiojavan.RadioJavanClient,
    private val radioJavanDownloader: com.yasinjahantigh.logarhythm.data.download.radiojavan.RadioJavanDownloader,
    private val metadataResolver: MetadataResolver,
    private val artworkLoader: ArtworkLoader,
    private val mp4Remuxer: Mp4Remuxer,
    private val tagEnricher: TagEnricher,
    private val mediaStoreSaver: MediaStoreSaver,
    private val workspace: DownloadWorkspace,
    private val notifications: DownloadNotifications,
    private val librarySync: LibrarySync,
    private val events: DownloadEvents,
    private val lrclibLyricsSource: LrclibLyricsSource,
    private val sourceRouter: DownloadSourceRouter,
    private val deezerClient: DeezerClient,
    private val directWebDownloader: DirectWebDownloader
) : CoroutineWorker(appContext, params) {

    private val downloadId: String
        get() = inputData.getString(EXTRA_ID).orEmpty()

    override suspend fun doWork(): Result {
        val id = downloadId
        if (id.isBlank()) return Result.failure()

        val entity = dao.getById(id) ?: return Result.success()
        if (entity.status == DownloadStatus.SAVED.raw || entity.status == DownloadStatus.CANCELLED.raw) {
            return Result.success()
        }
        val item = entity.toDomain()
        if (!BuildConfig.ENABLE_DOWNLOADER ||
            (item.source == DownloadSource.YOUTUBE && !BuildConfig.ENABLE_YOUTUBE_DOWNLOADER)
        ) {
            return fail(item, DownloadErrorKind.CONTENT, "Downloader source is disabled in this build.")
        }

        return try {
            executePipeline(item)
        } catch (cancelled: CancellationException) {
            downloader.cancel(id)
            saavnDownloader.cancel(id)
            radioJavanDownloader.cancel(id)
            directWebDownloader.cancel(id)
            markCancelled(id)
            throw cancelled
        } catch (_: YoutubeDL.CanceledException) {
            markCancelled(id)
            Result.success()
        } catch (error: Throwable) {
            val kind = (error as? DownloadPipelineException)?.kind
                ?: DownloadErrorClassifier.classify(error.message, error)
            fail(item, kind, error.message)
        }
    }

    private suspend fun markCancelled(id: String) {
        withContext(NonCancellable) {
            dao.markCancelledIfActive(id, now())
            workspace.cleanup(id)
        }
    }

    private suspend fun executePipeline(item: DownloadItem): Result {
        val id = item.id
        AppLog.i("Download", "Start id=$id source=${item.source} title=${item.title.take(50)}")
        updateForeground(item.title, 0, 0, DownloadStatus.QUEUED)
        dao.updateProgress(id, DownloadStatus.QUEUED.raw, 0, 0, null, now())

        if (item.source.usesYtDlp) {
            val initError = try {
                runtime.ensureReady()
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                error
            }
            if (initError != null) {
                val kind = (initError as? DownloadPipelineException)?.kind ?: DownloadErrorKind.RUNTIME
                return fail(item, kind, initError.message)
            }
        }

        workspace.prune()
        if (!workspace.hasRoom()) {
            return fail(item, DownloadErrorKind.STORAGE, null)
        }

        val parsed = DownloadTitleParser.parse(item.title, item.artist, item.artist)
        val initialTitle = item.title.ifBlank { parsed.second }
        val initialArtist = item.artist.ifBlank { parsed.first }

        val progressChannel = Channel<ProgressEvent>(Channel.CONFLATED)

        // Resolve metadata concurrently so audio streaming starts immediately without waiting.
        val (outcome, resolved) = coroutineScope {
            val progressJob = launch(Dispatchers.Default) {
                pumpProgress(id, initialTitle, progressChannel)
            }
            val metadataJob = async(Dispatchers.IO) {
                runCatching {
                    withTimeoutOrNull(8_000L) {
                        metadataResolver.resolve(parsed.second, parsed.first, item.durationMs)
                    }
                }.getOrNull()
            }

            val dlOutcome = try {
                performDownload(item, initialTitle, initialArtist, item.artworkUrl, progressChannel)
            } catch (cancelled: CancellationException) {
                metadataJob.cancel()
                stopProgressNow(progressChannel, progressJob)
                downloader.cancel(id)
                saavnDownloader.cancel(id)
                radioJavanDownloader.cancel(id)
                directWebDownloader.cancel(id)
                throw cancelled
            } catch (pipeline: DownloadPipelineException) {
                metadataJob.cancel()
                stopProgressAndJoin(progressChannel, progressJob)
                if (pipeline.kind == DownloadErrorKind.NETWORK && runAttemptCount < MAX_NETWORK_RETRIES) {
                    dao.updateProgress(
                        id,
                        DownloadStatus.QUEUED.raw,
                        0,
                        0,
                        DOWNLOAD_NETWORK_RETRY_DETAIL,
                        now()
                    )
                    updateForeground(item.title, 0, 0, DownloadStatus.QUEUED)
                    return@coroutineScope null to null
                }
                throw pipeline
            } catch (throwable: Throwable) {
                metadataJob.cancel()
                stopProgressNow(progressChannel, progressJob)
                throw throwable
            }

            stopProgressAndJoin(progressChannel, progressJob)
            dlOutcome to metadataJob.await()
        }

        if (outcome == null) return Result.retry()

        val finalTitle = resolved?.title ?: outcome.title
        val finalArtist = resolved?.artist ?: outcome.artist
        // Prefer canonical original album from metadata resolver (important for playlist imports like Spotify)
        val finalAlbum = resolved?.album?.takeIf { it.isNotBlank() } ?: item.album
        val finalArtwork = resolved?.artworkUrl ?: outcome.artworkUrl ?: item.artworkUrl
        val finalTrackNumber = item.trackNumber.takeIf { it > 0 } ?: resolved?.trackNumber

        return try {
            completeDownload(
                item = item,
                outcome = outcome.copy(
                    title = finalTitle,
                    artist = finalArtist,
                    artworkUrl = finalArtwork
                ),
                album = finalAlbum,
                genre = resolved?.genre,
                year = resolved?.year,
                trackNumber = finalTrackNumber,
                discNumber = resolved?.discNumber,
                composer = resolved?.composer
            )
        } catch (pipeline: DownloadPipelineException) {
            fail(item, pipeline.kind, pipeline.message)
        } catch (error: Exception) {
            fail(item, DownloadErrorClassifier.classify(error.message, error), error.message)
        }
    }

    private suspend fun performDownload(
        item: DownloadItem,
        title: String,
        artist: String,
        artwork: String?,
        channel: Channel<ProgressEvent>
    ): DownloadOutcome {
        val dir = workspace.dirFor(item.id)
        if (item.source == DownloadSource.WEB_DIRECT) {
            val file = directWebDownloader.download(
                downloadUrl = item.sourceUrl,
                downloadId = item.id,
                workspace = dir
            ) { progress, eta, line ->
                channel.trySend(ProgressEvent(progress, eta, line))
            }
            return DownloadOutcome(
                file = file,
                usedFallback = false,
                title = title,
                artist = artist,
                artworkUrl = artwork,
                candidateTrackId = item.videoId.ifBlank { item.id },
                candidateSource = DownloadSource.WEB_DIRECT,
                candidateTitle = title,
                candidateArtist = artist,
                candidateDurationMs = item.durationMs
            )
        }
        if (item.source == DownloadSource.RADIOJAVAN) {
            val started = System.nanoTime()
            try {
                val file = radioJavanDownloader.download(
                    songId = item.videoId,
                    sourceUrl = item.sourceUrl,
                    downloadId = item.id,
                    workspace = dir
                ) { progress, eta, line ->
                    channel.trySend(ProgressEvent(progress, eta, line))
                }
                sourceRouter.recordLatency(DownloadSource.RADIOJAVAN, (System.nanoTime() - started) / 1_000_000L, true)
                return DownloadOutcome(
                    file = file,
                    usedFallback = false,
                    title = title,
                    artist = artist,
                    artworkUrl = artwork,
                    candidateTrackId = item.videoId,
                    candidateSource = DownloadSource.RADIOJAVAN,
                    candidateTitle = title,
                    candidateArtist = artist,
                    candidateDurationMs = item.durationMs
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                sourceRouter.recordLatency(DownloadSource.RADIOJAVAN, 5_000L, false)
                AppLog.w("Download", "RadioJavan primary failed id=${item.id}, trying fallbacks: ${e.message}")
                tryFallbackDirectAndYtDlp(
                    expectedSource = DownloadSource.RADIOJAVAN,
                    expectedTrackId = item.videoId,
                    title = title,
                    artist = artist,
                    durationMs = item.durationMs,
                    artwork = artwork,
                    item = item,
                    dir = dir,
                    channel = channel,
                    rankedExclusions = setOf(DownloadSource.RADIOJAVAN)
                )?.let { return it }
                throw e
            }
        } else if (item.source == DownloadSource.DEEZER || item.source == DownloadSource.ITUNES) {
            // Strict ID lookup on Deezer if metadata needs confirmation
            val canonical = if (item.source == DownloadSource.DEEZER && item.videoId.isNotBlank()) {
                runCatching { deezerClient.lookupTrack(item.videoId) }.getOrNull()
            } else null

            val targetTitle = canonical?.title?.ifBlank { title } ?: title
            val targetArtist = canonical?.artist?.ifBlank { artist } ?: artist
            val targetDurationMs = if (canonical != null && canonical.durationMs > 0L) {
                canonical.durationMs
            } else {
                item.durationMs
            }
            val targetArtwork = canonical?.thumbnailUrl ?: artwork

            val enrichedItem = item.copy(durationMs = targetDurationMs)
            val query = "$targetTitle $targetArtist".trim()
            val orderedSources = sourceRouter.rankedAudioDownloadSources()
            val rankedFailure = AtomicFailureRef()
            tryDownloadFromRankedSources(
                sources = orderedSources,
                query = query,
                item = enrichedItem,
                title = targetTitle,
                artist = targetArtist,
                artwork = targetArtwork,
                dir = dir,
                channel = channel,
                markFallback = false,
                failureOut = rankedFailure
            )?.let { return it }

            val fallbackFailure = AtomicFailureRef()
            tryFallbackDirectAndYtDlp(
                expectedSource = item.source,
                expectedTrackId = item.videoId,
                title = targetTitle,
                artist = targetArtist,
                durationMs = targetDurationMs,
                artwork = targetArtwork,
                item = enrichedItem,
                dir = dir,
                channel = channel,
                rankedExclusions = orderedSources.toSet(),
                failureOut = fallbackFailure
            )?.let { return it }

            val failure = pickMostActionableFailure(rankedFailure.error, fallbackFailure.error)
            if (failure != null) throw failure

            if (!sourceRouter.isVpnActive()) {
                throw DownloadPipelineException(
                    DownloadErrorKind.NETWORK,
                    "No VPN active and no direct mirror found for '${item.title}'."
                )
            }

            throw DownloadPipelineException(
                DownloadErrorKind.CONTENT,
                "Could not find a verified audio source for '${item.title}' by '${item.artist}'."
            )
        } else if (item.source == DownloadSource.SAAVN) {
            val songId = item.videoId.ifBlank { "saavn_${item.id}" }
            val started = System.nanoTime()
            try {
                val file = saavnDownloader.download(
                    downloadUrl = item.sourceUrl,
                    songId = songId,
                    downloadId = item.id,
                    workspace = dir
                ) { progress, eta, line ->
                    channel.trySend(ProgressEvent(progress, eta, line))
                }
                sourceRouter.recordLatency(DownloadSource.SAAVN, (System.nanoTime() - started) / 1_000_000L, true)
                return DownloadOutcome(
                    file = file,
                    usedFallback = false,
                    title = title,
                    artist = artist,
                    artworkUrl = artwork,
                    candidateTrackId = songId,
                    candidateSource = DownloadSource.SAAVN,
                    candidateTitle = title,
                    candidateArtist = artist,
                    candidateDurationMs = item.durationMs
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                sourceRouter.recordLatency(DownloadSource.SAAVN, 5_000L, false)
                AppLog.w("Download", "Saavn primary failed id=${item.id}, trying fallbacks: ${e.message}")
                tryFallbackDirectAndYtDlp(
                    expectedSource = DownloadSource.SAAVN,
                    expectedTrackId = songId,
                    title = title,
                    artist = artist,
                    durationMs = item.durationMs,
                    artwork = artwork,
                    item = item,
                    dir = dir,
                    channel = channel,
                    rankedExclusions = setOf(DownloadSource.SAAVN)
                )?.let { return it }
                throw e
            }
        }

        val firstError = try {
            return DownloadOutcome(
                file = downloadWithYtDlpAndRecovery(item, item.sourceUrl, item.videoId, dir, channel),
                usedFallback = false,
                title = title,
                artist = artist,
                artworkUrl = artwork
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (canceled: YoutubeDL.CanceledException) {
            throw canceled
        } catch (pipeline: DownloadPipelineException) {
            AppLog.w("Download", "yt-dlp primary failed id=${item.id} src=${item.source} kind=${pipeline.kind}: ${pipeline.message}")
            pipeline
        }

        // yt-dlp can report an error after the audio file itself was written.
        downloader.findUsableFile(dir)?.let {
            return DownloadOutcome(it, false, title, artist, artwork)
        }

        // Fall back across direct sources (RadioJavan / Saavn) and SoundCloud even when
        // YouTube/SoundCloud hits network blocks/throttling.
        tryFallbackDirectAndYtDlp(
            expectedSource = item.source,
            expectedTrackId = item.videoId,
            title = title,
            artist = artist,
            durationMs = item.durationMs,
            artwork = artwork,
            item = item,
            dir = dir,
            channel = channel,
            rankedExclusions = emptySet(),
            allowSoundCloud = item.source != DownloadSource.SOUNDCLOUD,
            allowYouTube = false
        )?.let { return it }

        throw firstError
    }

    private suspend fun downloadWithYtDlpAndRecovery(
        item: DownloadItem,
        url: String,
        videoId: String,
        dir: File,
        channel: Channel<ProgressEvent>
    ): File {
        runtime.ensureReady()
        val firstError = try {
            return downloadOnce(item, url, videoId, dir, channel)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (canceled: YoutubeDL.CanceledException) {
            throw canceled
        } catch (pipeline: DownloadPipelineException) {
            pipeline
        }

        downloader.findUsableFile(dir)?.let { return it }

        if (DownloadErrorClassifier.isFormatUnavailableError(firstError.message)) {
            AppLog.i("Download", "Format unavailable id=${item.id}, retrying with default yt-dlp clients")
            try {
                return downloadOnce(item, url, videoId, dir, channel, useDefaultClients = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (canceled: YoutubeDL.CanceledException) {
                throw canceled
            } catch (retryErr: DownloadPipelineException) {
                downloader.findUsableFile(dir)?.let { return it }
                if (!DownloadErrorClassifier.isGenuineUpdateError(retryErr.kind, retryErr.message)) {
                    throw retryErr
                }
            }
        }

        if (DownloadErrorClassifier.isGenuineUpdateError(firstError.kind, firstError.message)) {
            AppLog.i("Download", "Site change detected id=${item.id}, verifying yt-dlp before retry")
            val updateState = runtime.updateAndVerify()
            try {
                return downloadOnce(item, url, videoId, dir, channel, useDefaultClients = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (canceled: YoutubeDL.CanceledException) {
                throw canceled
            } catch (retryErr: DownloadPipelineException) {
                downloader.findUsableFile(dir)?.let { return it }
                val runtimeVerifiedCurrent = updateState is YtdlpUpdateState.UpToDate ||
                    updateState is YtdlpUpdateState.Ready
                if (runtimeVerifiedCurrent &&
                    retryErr.kind == DownloadErrorKind.UPDATE &&
                    !DownloadErrorClassifier.isBotOrSignInError(retryErr.message)
                ) {
                    // yt-dlp is confirmed current; never tell the user to update an already up-to-date binary.
                    throw DownloadPipelineException(DownloadErrorKind.CONTENT, retryErr.message ?: "Download failed", retryErr.cause)
                }
                if (updateState is YtdlpUpdateState.Failed && updateState.kind == DownloadErrorKind.NETWORK) {
                    throw DownloadPipelineException(DownloadErrorKind.NETWORK, retryErr.message ?: "Download failed", retryErr.cause)
                }
                throw retryErr
            }
        }
        throw firstError
    }

    private suspend fun tryFallbackDirectAndYtDlp(
        expectedSource: DownloadSource,
        expectedTrackId: String?,
        title: String,
        artist: String,
        durationMs: Long,
        artwork: String?,
        item: DownloadItem,
        dir: File,
        channel: Channel<ProgressEvent>,
        rankedExclusions: Set<DownloadSource>,
        allowSoundCloud: Boolean = true,
        allowYouTube: Boolean = BuildConfig.ENABLE_YOUTUBE_DOWNLOADER,
        failureOut: AtomicFailureRef? = null
    ): DownloadOutcome? {
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (query.isBlank()) return null

        val rankedFallbackSources = sourceRouter.rankedAudioDownloadSources()
            .filterNot { it in rankedExclusions }
        if (rankedFallbackSources.isNotEmpty()) {
            tryDownloadFromRankedSources(
                sources = rankedFallbackSources,
                query = query,
                item = item,
                title = title,
                artist = artist,
                artwork = artwork,
                dir = dir,
                channel = channel,
                markFallback = true,
                failureOut = failureOut
            )?.let { return it }
        }

        if (allowSoundCloud) {
            runCatching { runtime.ensureReady() }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val kind = (err as? DownloadPipelineException)?.kind
                        ?: DownloadErrorClassifier.classify(err.message, err)
                    failureOut?.record(DownloadPipelineException(kind, err.message ?: "SoundCloud runtime failed", err))
                }
            val scOutcome = try {
                searchService.searchSoundCloudOutcome(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                ExternalSearchOutcome(emptyList(), DownloadErrorClassifier.classify(err.message, err))
            }
            val scFailure = scOutcome.failure
            if (scFailure != null && scOutcome.results.isEmpty()) {
                failureOut?.record(DownloadPipelineException(scFailure, "SoundCloud search failed (${scFailure.raw})"))
            }
            val scMatch = DownloadSafetyVerifier.findBestMatch(
                expectedSource = DownloadSource.SOUNDCLOUD,
                expectedTrackId = null,
                expectedTitle = title,
                expectedArtist = artist,
                expectedDurationMs = durationMs,
                candidates = scOutcome.results,
                candidateSource = DownloadSource.SOUNDCLOUD,
                trackIdExtractor = { it.id },
                titleExtractor = { it.title },
                artistExtractor = { it.artist },
                durationExtractor = { it.durationMs }
            )
            if (scMatch != null) {
                AppLog.i("Download", "Fallback SoundCloud match id=${item.id} -> ${scMatch.id} (${scMatch.title})")
                runCatching {
                    val file = downloadWithYtDlpAndRecovery(item, scMatch.url, scMatch.id, dir, channel)
                    dao.markFallback(item.id, true, FALLBACK_DETAIL, now())
                    return DownloadOutcome(
                        file = file,
                        usedFallback = true,
                        title = title,
                        artist = artist,
                        artworkUrl = scMatch.thumbnailUrl ?: artwork,
                        candidateTrackId = scMatch.id,
                        candidateSource = DownloadSource.SOUNDCLOUD,
                        candidateTitle = scMatch.title,
                        candidateArtist = scMatch.artist,
                        candidateDurationMs = scMatch.durationMs
                    )
                }.onFailure { err ->
                    if (err is CancellationException || err is YoutubeDL.CanceledException) throw err
                    AppLog.w("Download", "SoundCloud fallback failed id=${item.id}: ${err.message}")
                    val kind = (err as? DownloadPipelineException)?.kind
                        ?: DownloadErrorClassifier.classify(err.message, err)
                    failureOut?.record(DownloadPipelineException(kind, err.message ?: "SoundCloud download failed", err))
                }
            }
        }

        if (allowYouTube && BuildConfig.ENABLE_YOUTUBE_DOWNLOADER) {
            runCatching { runtime.ensureReady() }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val kind = (err as? DownloadPipelineException)?.kind
                        ?: DownloadErrorClassifier.classify(err.message, err)
                    failureOut?.record(DownloadPipelineException(kind, err.message ?: "YouTube runtime failed", err))
                }
            val ytOutcome = try {
                searchService.search(query, setOf(DownloadSource.YOUTUBE))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                ExternalSearchOutcome(emptyList(), DownloadErrorClassifier.classify(err.message, err))
            }
            val ytFailure = ytOutcome.failure
            if (ytFailure != null && ytOutcome.results.isEmpty()) {
                failureOut?.record(DownloadPipelineException(ytFailure, "YouTube search failed (${ytFailure.raw})"))
            }
            val ytMatch = DownloadSafetyVerifier.findBestMatch(
                expectedSource = expectedSource,
                expectedTrackId = expectedTrackId,
                expectedTitle = title,
                expectedArtist = artist,
                expectedDurationMs = durationMs,
                candidates = ytOutcome.results,
                candidateSource = DownloadSource.YOUTUBE,
                trackIdExtractor = { it.id },
                titleExtractor = { it.title },
                artistExtractor = { it.artist },
                durationExtractor = { it.durationMs }
            )
            if (ytMatch != null) {
                AppLog.i("Download", "Fallback YouTube match id=${item.id} -> ${ytMatch.id} (${ytMatch.title})")
                runCatching {
                    val file = downloadWithYtDlpAndRecovery(item, ytMatch.url, ytMatch.id, dir, channel)
                    dao.markFallback(item.id, true, "fallback_youtube", now())
                    return DownloadOutcome(
                        file = file,
                        usedFallback = true,
                        title = title,
                        artist = artist,
                        artworkUrl = ytMatch.thumbnailUrl ?: artwork,
                        candidateTrackId = ytMatch.id,
                        candidateSource = DownloadSource.YOUTUBE,
                        candidateTitle = ytMatch.title,
                        candidateArtist = ytMatch.artist,
                        candidateDurationMs = ytMatch.durationMs
                    )
                }.onFailure { err ->
                    if (err is CancellationException || err is YoutubeDL.CanceledException) throw err
                    AppLog.w("Download", "YouTube fallback failed id=${item.id}: ${err.message}")
                    val kind = (err as? DownloadPipelineException)?.kind
                        ?: DownloadErrorClassifier.classify(err.message, err)
                    failureOut?.record(DownloadPipelineException(kind, err.message ?: "YouTube download failed", err))
                }
            }
        }

        return null
    }

    private suspend fun tryDownloadFromRankedSources(
        sources: List<DownloadSource>,
        query: String,
        item: DownloadItem,
        title: String,
        artist: String,
        artwork: String?,
        dir: File,
        channel: Channel<ProgressEvent>,
        markFallback: Boolean,
        failureOut: AtomicFailureRef? = null
    ): DownloadOutcome? {
        for (source in sources) {
            val started = System.nanoTime()
            when (source) {
                DownloadSource.SAAVN -> {
                    val saavnCandidates = runCatching {
                        saavnClient.search(query, 5)
                    }.getOrNull().orEmpty()

                    val saavnMatch = DownloadSafetyVerifier.findBestMatch(
                        expectedSource = item.source,
                        expectedTrackId = item.videoId,
                        expectedTitle = title,
                        expectedArtist = artist,
                        expectedDurationMs = item.durationMs,
                        candidates = saavnCandidates,
                        candidateSource = DownloadSource.SAAVN,
                        trackIdExtractor = { it.id },
                        titleExtractor = { it.title },
                        artistExtractor = { it.artist },
                        durationExtractor = { it.durationMs }
                    ) ?: continue

                    try {
                        val file = saavnDownloader.download(
                            downloadUrl = saavnMatch.url,
                            songId = saavnMatch.id,
                            downloadId = item.id,
                            workspace = dir
                        ) { progress, eta, line ->
                            channel.trySend(ProgressEvent(progress, eta, line))
                        }
                        sourceRouter.recordLatency(DownloadSource.SAAVN, (System.nanoTime() - started) / 1_000_000L, true)
                        return DownloadOutcome(
                            file = file,
                            usedFallback = markFallback,
                            title = title,
                            artist = artist,
                            artworkUrl = artwork,
                            candidateTrackId = saavnMatch.id,
                            candidateSource = DownloadSource.SAAVN,
                            candidateTitle = saavnMatch.title,
                            candidateArtist = saavnMatch.artist,
                            candidateDurationMs = saavnMatch.durationMs
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (err: Exception) {
                        sourceRouter.recordLatency(DownloadSource.SAAVN, 5_000L, false)
                        AppLog.w("Download", "Ranked Saavn failed id=${item.id}: ${err.message}")
                        val kind = (err as? DownloadPipelineException)?.kind
                            ?: DownloadErrorClassifier.classify(err.message, err)
                        failureOut?.record(DownloadPipelineException(kind, err.message ?: "Saavn failed", err))
                    }
                }
                DownloadSource.RADIOJAVAN -> {
                    val rjCandidates = runCatching {
                        radioJavanClient.search(query, 5)
                    }.getOrNull().orEmpty()

                    val rjMatch = DownloadSafetyVerifier.findBestMatch(
                        expectedSource = item.source,
                        expectedTrackId = item.videoId,
                        expectedTitle = title,
                        expectedArtist = artist,
                        expectedDurationMs = item.durationMs,
                        candidates = rjCandidates,
                        candidateSource = DownloadSource.RADIOJAVAN,
                        trackIdExtractor = { it.id },
                        titleExtractor = { it.title },
                        artistExtractor = { it.artist },
                        durationExtractor = { it.durationMs }
                    ) ?: continue

                    try {
                        val file = radioJavanDownloader.download(
                            songId = rjMatch.id,
                            sourceUrl = rjMatch.url,
                            downloadId = item.id,
                            workspace = dir
                        ) { progress, eta, line ->
                            channel.trySend(ProgressEvent(progress, eta, line))
                        }
                        sourceRouter.recordLatency(DownloadSource.RADIOJAVAN, (System.nanoTime() - started) / 1_000_000L, true)
                        return DownloadOutcome(
                            file = file,
                            usedFallback = markFallback,
                            title = title,
                            artist = artist,
                            artworkUrl = artwork,
                            candidateTrackId = rjMatch.id,
                            candidateSource = DownloadSource.RADIOJAVAN,
                            candidateTitle = rjMatch.title,
                            candidateArtist = rjMatch.artist,
                            candidateDurationMs = rjMatch.durationMs
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (err: Exception) {
                        sourceRouter.recordLatency(DownloadSource.RADIOJAVAN, 5_000L, false)
                        AppLog.w("Download", "Ranked RadioJavan failed id=${item.id}: ${err.message}")
                        val kind = (err as? DownloadPipelineException)?.kind
                            ?: DownloadErrorClassifier.classify(err.message, err)
                        failureOut?.record(DownloadPipelineException(kind, err.message ?: "RadioJavan failed", err))
                    }
                }
                else -> Unit
            }
        }
        return null
    }

    private suspend fun downloadOnce(
        item: DownloadItem,
        url: String,
        videoId: String,
        dir: File,
        channel: Channel<ProgressEvent>,
        useDefaultClients: Boolean = false
    ): File {
        val abr = item.quality.prefValue.toIntOrNull()?.takeIf { it > 0 }
        return try {
            downloader.download(url, videoId, item.id, dir, abr, useDefaultClients) { p, e, line ->
                channel.trySend(ProgressEvent(p, e, line))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (canceled: YoutubeDL.CanceledException) {
            throw canceled
        } catch (error: Exception) {
            throw error as? DownloadPipelineException
                ?: DownloadPipelineException(
                    DownloadErrorClassifier.classify(error.message, error),
                    error.message ?: "Download failed",
                    error
                )
        }
    }

    private suspend fun findSoundCloudMatch(
        title: String,
        artist: String,
        durationMs: Long
    ): DownloadSearchResult? {
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null
        val results = try {
            searchService.searchSoundCloud(query)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        return DownloadSafetyVerifier.findBestMatch(
            expectedSource = DownloadSource.SOUNDCLOUD,
            expectedTrackId = null,
            expectedTitle = title,
            expectedArtist = artist,
            expectedDurationMs = durationMs,
            candidates = results,
            candidateSource = DownloadSource.SOUNDCLOUD,
            trackIdExtractor = { it.id },
            titleExtractor = { it.title },
            artistExtractor = { it.artist },
            durationExtractor = { it.durationMs }
        )
    }

    private suspend fun completeDownload(
        item: DownloadItem,
        outcome: DownloadOutcome,
        album: String,
        genre: String?,
        year: String?,
        trackNumber: Int?,
        discNumber: Int?,
        composer: String?
    ): Result {
        val id = item.id

        // Critical safety verification: never silently save a mismatched song!
        try {
            DownloadSafetyVerifier.verifyBeforeSaving(
                item = item,
                candidateSource = outcome.candidateSource,
                candidateTrackId = outcome.candidateTrackId,
                candidateTitle = outcome.candidateTitle,
                candidateArtist = outcome.candidateArtist,
                candidateDurationMs = outcome.candidateDurationMs
            )
        } catch (mismatch: DownloadPipelineException) {
            AppLog.w("Download", "Safety verifier rejected id=$id: ${mismatch.message}")
            throw mismatch
        }

        updateForeground(outcome.title, 100, 0, DownloadStatus.SAVING)
        dao.updateProgress(id, DownloadStatus.SAVING.raw, 100, 0, null, now())
        dao.updateMetadata(id, outcome.title, outcome.artist, album, outcome.artworkUrl, now())

        val audioFile = mp4Remuxer.normalize(outcome.file)
        val artworkBytes = artworkLoader.load(outcome.artworkUrl)
        val autoLyrics = fetchAutoLyrics(outcome.title, outcome.artist, album, item.durationMs)
        val tagOutcome = tagEnricher.enrich(
            file = audioFile,
            title = outcome.title,
            artist = outcome.artist,
            album = album.ifBlank { null },
            genre = genre,
            artwork = artworkBytes,
            year = year,
            trackNumber = trackNumber,
            discNumber = discNumber,
            composer = composer,
            lyrics = autoLyrics
        )
        val tagDetail = when (tagOutcome.status) {
            TagEnrichStatus.UNSUPPORTED -> DOWNLOAD_SAVED_WITHOUT_TAGS_DETAIL
            TagEnrichStatus.FAILED -> DOWNLOAD_TAG_WRITE_FAILED_DETAIL
            else -> null
        }
        val saved = mediaStoreSaver.save(audioFile, outcome.title, outcome.artist, album)

        withContext(NonCancellable) {
            dao.markSaved(
                id = id,
                mediaStoreId = saved.mediaStoreId,
                uri = saved.contentUri,
                path = saved.filePath,
                size = saved.sizeBytes,
                artwork = outcome.artworkUrl,
                detail = tagDetail ?: if (outcome.usedFallback) FALLBACK_DETAIL else null,
                now = now()
            )
            AppLog.i(
                "Download",
                "Saved id=$id src=${outcome.candidateSource ?: item.source} fallback=${outcome.usedFallback} bytes=${saved.sizeBytes} tag=${tagOutcome.status}"
            )
            notifications.notifyFinished(id, outcome.title, true, null)
            events.emitSaved(
                DownloadSavedEvent(
                    title = outcome.title,
                    usedFallback = outcome.usedFallback,
                    mediaStoreId = saved.mediaStoreId,
                    downloadId = id
                )
            )
            workspace.cleanup(id)
        }

        librarySync.requestRefresh(force = true)
        return Result.success()
    }

    private suspend fun fetchAutoLyrics(
        title: String,
        artist: String,
        album: String,
        durationMs: Long
    ): String? = withTimeoutOrNull(4_500L) {
        try {
            val result = lrclibLyricsSource.search(
                LyricsQuery(
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs
                )
            )
            val best = result.candidates.firstOrNull { it.isSynced }
                ?: result.candidates.firstOrNull()
                ?: return@withTimeoutOrNull null
            LrcParser.format(best.lyrics).takeIf { it.isNotBlank() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun pumpProgress(
        id: String,
        title: String,
        channel: Channel<ProgressEvent>
    ) {
        var status = DownloadStatus.QUEUED
        var lastProgress = -1
        var lastWriteAt = 0L

        for (event in channel) {
            val nextStatus = statusFor(event, status)
            val progress = if (event.progress >= 0f) {
                event.progress.toInt().coerceIn(0, 100)
            } else {
                lastProgress.coerceAtLeast(0)
            }
            val statusChanged = nextStatus != status
            status = nextStatus
            if (!statusChanged && progress == lastProgress) continue
            val now = System.currentTimeMillis()
            if (!statusChanged && now - lastWriteAt < PROGRESS_WRITE_INTERVAL_MS) continue

            lastProgress = progress
            lastWriteAt = now
            val detail = event.line.takeIf { it.isNotBlank() }?.take(90)
            dao.updateProgress(
                id = id,
                status = status.raw,
                progress = progress,
                eta = event.etaSeconds,
                detail = detail,
                now = now
            )
            updateForeground(title, progress, event.etaSeconds, status)
        }
    }

    private fun stopProgressNow(channel: Channel<ProgressEvent>, job: Job) {
        channel.close()
        job.cancel()
    }

    private suspend fun stopProgressAndJoin(channel: Channel<ProgressEvent>, job: Job) {
        channel.close()
        job.cancelAndJoin()
    }

    private fun statusFor(event: ProgressEvent, current: DownloadStatus): DownloadStatus {
        val line = event.line.lowercase()
        return if (event.progress > 0f || line.contains("[download]") || line.contains("[crawl]")) {
            DownloadStatus.DOWNLOADING
        } else {
            current
        }
    }

    private suspend fun updateForeground(
        title: String,
        progress: Int,
        etaSeconds: Long,
        status: DownloadStatus
    ) {
        runCatching {
            setForeground(
                notifications.foregroundInfo(downloadId, title, progress, etaSeconds, status)
            )
        }
    }

    private suspend fun fail(
        item: DownloadItem,
        kind: DownloadErrorKind,
        message: String?
    ): Result {
        AppLog.e("Download", "Failed id=${item.id} source=${item.source} kind=${kind.raw} msg=${message.orEmpty().take(240)}")
        withContext(NonCancellable) {
            dao.markFailed(item.id, kind.raw, message?.take(500), null, now())
            notifications.notifyFinished(item.id, item.title, false, friendlyError(kind, message))
            if (kind != DownloadErrorKind.NETWORK) workspace.cleanup(item.id)
        }
        return Result.failure()
    }

    private fun friendlyError(kind: DownloadErrorKind, rawMessage: String?): String = applicationContext.getString(
        when (kind) {
            DownloadErrorKind.NETWORK -> R.string.download_error_network_message
            DownloadErrorKind.STORAGE -> R.string.download_error_storage
            DownloadErrorKind.RUNTIME -> R.string.download_error_runtime
            DownloadErrorKind.UPDATE -> if (DownloadErrorClassifier.isBotOrSignInError(rawMessage)) {
                R.string.download_error_bot_check
            } else {
                R.string.download_error_update
            }
            else -> R.string.download_error_content
        }
    )

    private fun pickMostActionableFailure(
        first: DownloadPipelineException?,
        second: DownloadPipelineException?
    ): DownloadPipelineException? =
        listOfNotNull(first, second).maxByOrNull { failurePriority(it.kind) }

    private class AtomicFailureRef {
        var error: DownloadPipelineException? = null
            private set

        fun record(candidate: DownloadPipelineException) {
            val current = error
            if (current == null || failurePriority(candidate.kind) > failurePriority(current.kind)) {
                error = candidate
            }
        }
    }

    companion object {
        const val EXTRA_ID = "download_id"
        const val WORK_TAG = "download"
        private const val FALLBACK_DETAIL = "fallback_soundcloud"
        private const val MAX_NETWORK_RETRIES = 2
        private const val PROGRESS_WRITE_INTERVAL_MS = 600L
        private const val MIN_FALLBACK_SIMILARITY = 0.45
        private const val FALLBACK_DURATION_TOLERANCE_MS = 20_000L

        private fun failurePriority(kind: DownloadErrorKind): Int = when (kind) {
            DownloadErrorKind.NETWORK -> 5
            DownloadErrorKind.UPDATE -> 4
            DownloadErrorKind.RUNTIME -> 3
            DownloadErrorKind.STORAGE -> 2
            DownloadErrorKind.CONTENT -> 1
            else -> 0
        }
    }
}

private data class ProgressEvent(
    val progress: Float,
    val etaSeconds: Long,
    val line: String
)

private data class DownloadOutcome(
    val file: File,
    val usedFallback: Boolean,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val candidateTrackId: String? = null,
    val candidateSource: DownloadSource? = null,
    val candidateTitle: String? = null,
    val candidateArtist: String? = null,
    val candidateDurationMs: Long = 0L
)

private fun now(): Long = System.currentTimeMillis()
