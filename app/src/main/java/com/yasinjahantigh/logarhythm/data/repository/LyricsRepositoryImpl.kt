package com.yasinjahantigh.logarhythm.data.repository

import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsCircuitBreaker
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsSearchResult
import com.yasinjahantigh.logarhythm.data.lyrics.OnlineLyricsSearchEngine
import com.yasinjahantigh.logarhythm.data.lyrics.OnlineLyricsSource
import com.yasinjahantigh.logarhythm.data.room.LyricsDao
import com.yasinjahantigh.logarhythm.data.room.LyricsEntity
import com.yasinjahantigh.logarhythm.data.sources.CustomLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.GeniusLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.KugouLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.LocalFileLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.LrclibLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.LyricsOvhLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.NeteaseLyricsSource
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMatchScore
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMatchScorer
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMismatch
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceTestResult
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsTextNormalizer
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.LyricSearchMatch
import com.yasinjahantigh.logarhythm.domain.repository.LyricsRepository
import com.yasinjahantigh.logarhythm.domain.repository.OnlineLyricSearchHit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves lyrics from the Room cache, embedded/local .lrc data, then online providers raced in
 * parallel under a hard deadline. A confident synced result wins; plain results need a stronger
 * metadata match. Manual choices are locked and never replaced by cache refreshes.
 */
@Singleton
class LyricsRepositoryImpl @Inject constructor(
    private val lyricsDao: LyricsDao,
    private val localFileLyricsSource: LocalFileLyricsSource,
    private val lrclib: LrclibLyricsSource,
    private val netease: NeteaseLyricsSource,
    private val kugou: KugouLyricsSource,
    private val lyricsOvh: LyricsOvhLyricsSource,
    private val genius: GeniusLyricsSource,
    private val custom: CustomLyricsSource,
    private val circuitBreaker: LyricsCircuitBreaker,
    private val preferencesManager: PreferencesManager,
    private val syncApiClient: SyncApiClient
) : LyricsRepository {

    private val crowdsourceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val searchEngine = OnlineLyricsSearchEngine(
        circuitBreaker = circuitBreaker,
        syncApiClient = syncApiClient,
        providerTimeoutMs = PROVIDER_TIMEOUT_MS,
        totalBudgetMs = TOTAL_BUDGET_MS
    )

    private suspend fun crowdsourceBaseUrl(): String? {
        val prefs = runCatching { preferencesManager.syncPreferences.first() }.getOrNull() ?: return null
        if (!prefs.lyricsCrowdsourceEnabled) return null
        return syncApiClient.resolveBaseUrl(prefs.customServerBaseUrl)
    }

    private fun contributeAnonymouslyIfAllowed(track: Track, rawContent: String, source: String) {
        val isShareable = source == "user_manual" ||
            source == "user_clipboard" ||
            source == "imported_file" ||
            source.startsWith("manual") ||
            // Locally aligned or transcribed lyrics are valuable user work; share them so
            // other users can get synced lyrics without running speech recognition again.
            source.startsWith("tinyasr_")
        if (!isShareable || track.title.isBlank() || rawContent.isBlank()) return
        crowdsourceScope.launch {
            val baseUrl = crowdsourceBaseUrl() ?: return@launch
            val parsed = LrcParser.parse(rawContent)
            runCatching {
                syncApiClient.contributeLyrics(
                    baseUrl = baseUrl,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    lrcContent = rawContent,
                    synced = parsed.isSynced
                )
            }
        }
    }

    override fun getLyrics(track: Track): Flow<Lyrics?> {
        return lyricsDao.getLyricsForTrack(track.id).map { entity ->
            if (entity == null || entity.source == "deleted" || entity.content.isBlank()) {
                null
            } else {
                LrcParser.parse(entity.content).copy(source = entity.source)
            }
        }.flowOn(Dispatchers.Default)
    }

    override suspend fun loadLyrics(track: Track): Lyrics? = withContext(Dispatchers.IO) {
        val cached = lyricsDao.getLyricsForTrackOnce(track.id)
        if (cached?.source == "deleted") return@withContext null

        val cachedLyrics = cached?.takeIf { it.content.isNotBlank() }?.let {
            LrcParser.parse(it.content).copy(source = it.source).takeIf { parsed -> !parsed.isEmpty }
        }
        val isManual = cached != null && (
            cached.source.startsWith("manual") ||
            cached.source == "user_manual" ||
            cached.source == "user_clipboard" ||
            cached.source == "imported_file"
        )
        // On-device sync/transcription is user work, not a provider cache: keep it even when it
        // is an unsynced draft so an automatic online lookup cannot replace it.
        val isOnDeviceResult = cached != null && cached.source.startsWith("tinyasr_")
        // Manual/imported/on-device lyrics or already synced fresh cache wins immediately
        if (cachedLyrics != null && (isManual || isOnDeviceResult || (cachedLyrics.isSynced && isFresh(cached)))) {
            return@withContext cachedLyrics
        }

        // Companion .lrc file or embedded synced lyrics also win immediately
        val local = localFileLyricsSource.getLyrics(track)
        if (local != null && !local.isEmpty && local.isSynced) {
            cacheLyrics(track.id, local, local.source ?: "companion")
            return@withContext local
        }

        // If cached/local lyrics are plain/static, prioritize searching online for SYNCED lyrics!
        val online = searchBest(track)
        if (online != null) {
            if (online.lyrics.isSynced || (cachedLyrics == null && local == null)) {
                cacheLyrics(track.id, online.lyrics, online.providerId)
                return@withContext online.lyrics.copy(source = online.providerId)
            }
        } else {
            com.yasinjahantigh.logarhythm.data.analytics.AppLog.d(
                "LyricsRepo",
                "No online lyrics match for title=${track.title.take(40)} dur=${track.durationMs}"
            )
        }

        // Fall back to local embedded plain lyrics or stale cached lyrics
        if (local != null && !local.isEmpty) {
            cacheLyrics(track.id, local, local.source ?: "embedded")
            return@withContext local
        }

        cachedLyrics
    }

    override suspend fun fetchOnlineLyrics(track: Track): Lyrics? = withContext(Dispatchers.IO) {
        val found = searchBest(track) ?: return@withContext null
        cacheLyrics(track.id, found.lyrics, found.providerId)
        found.lyrics.copy(source = found.providerId)
    }

    override suspend fun searchLyricsCandidates(
        title: String,
        artist: String,
        album: String,
        durationMs: Long
    ): List<LyricsCandidate> = withContext(Dispatchers.IO) {
        val query = LyricsQuery(title, artist, album, durationMs)
        val providers = enabledProviders()
        searchEngine.searchCandidates(
            providers = providers,
            query = query,
            maxCandidates = MAX_CANDIDATES,
            crowdsourceBaseUrl = crowdsourceBaseUrl()
        )
    }

    override suspend fun saveCandidate(track: Track, candidate: LyricsCandidate): Boolean =
        withContext(Dispatchers.IO) {
            val content = formatLyricsToLrc(candidate.lyrics).trim()
            if (content.isBlank()) return@withContext false
            val source = "manual:${candidate.providerId}"
            lyricsDao.insertLyrics(
                LyricsEntity(
                    trackId = track.id,
                    content = content,
                    isSynced = candidate.lyrics.isSynced,
                    source = source,
                    updatedAt = System.currentTimeMillis()
                )
            )
            localFileLyricsSource.saveEmbeddedLyrics(track, content)
            contributeAnonymouslyIfAllowed(track, content, source)
            true
        }

    override suspend fun testLyricsSources(
        title: String,
        artist: String
    ): List<LyricsSourceTestResult> = withContext(Dispatchers.IO) {
        val query = LyricsQuery(title, artist)
        coroutineScope {
            enabledProviders().map { provider ->
                async {
                    circuitBreaker.reset(provider.id)
                    val started = System.currentTimeMillis()
                    val result = try {
                        withTimeout(PROVIDER_TIMEOUT_MS) { provider.search(query) }
                    } catch (timeout: TimeoutCancellationException) {
                        LyricsSearchResult(status = LyricsSourceStatus.TIMEOUT)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        LyricsSearchResult(status = LyricsSourceStatus.ERROR, detail = error.message)
                    }
                    if (result.status == LyricsSourceStatus.OK || result.status == LyricsSourceStatus.EMPTY) {
                        circuitBreaker.recordSuccess(provider.id)
                    } else {
                        circuitBreaker.recordFailure(provider.id)
                    }
                    LyricsSourceTestResult(
                        id = provider.id,
                        displayName = provider.displayName,
                        status = result.status,
                        latencyMs = System.currentTimeMillis() - started,
                        candidateCount = result.candidates.size,
                        detail = result.detail
                    )
                }
            }.awaitAll()
        }
    }

    override suspend fun saveLyrics(track: Track, content: String, source: String): Boolean =
        withContext(Dispatchers.IO) {
            val cleanContent = content.trim()
            if (cleanContent.isBlank()) return@withContext false
            val parsed = LrcParser.parse(cleanContent)
            lyricsDao.insertLyrics(
                LyricsEntity(
                    trackId = track.id,
                    content = cleanContent,
                    isSynced = parsed.isSynced,
                    source = source,
                    updatedAt = System.currentTimeMillis()
                )
            )
            val savedEmbedded = localFileLyricsSource.saveEmbeddedLyrics(track, cleanContent)
            contributeAnonymouslyIfAllowed(track, cleanContent, source)
            savedEmbedded
        }

    override suspend fun saveSyncedLyrics(
        track: Track,
        lrcContent: String,
        originalText: String,
        source: String
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanContent = lrcContent.trim()
        if (cleanContent.isBlank()) return@withContext false
        val previous = lyricsDao.getLyricsForTrackOnce(track.id)
        val previousOriginal = previous?.originalContent?.takeIf { it.isNotBlank() }
        val candidateOriginal = originalText.trim().takeIf { it.isNotBlank() }
        // Manual lyric edits clear this field. Preferring the fuller text here only protects
        // against an older truncated sync becoming the permanent source for later attempts.
        val original = if (candidateOriginal != null &&
            (previousOriginal == null || candidateOriginal.length > previousOriginal.length)
        ) candidateOriginal else previousOriginal
        val parsed = LrcParser.parse(cleanContent)
        lyricsDao.insertLyrics(
            LyricsEntity(
                trackId = track.id,
                content = cleanContent,
                isSynced = parsed.isSynced,
                source = source,
                updatedAt = System.currentTimeMillis(),
                originalContent = original
            )
        )
        // The plain pre-sync text remains in originalContent even though the audio tag now
        // contains the timed LRC, so a later sync never reuses a truncated result as its input.
        localFileLyricsSource.saveEmbeddedLyrics(track, cleanContent)
        contributeAnonymouslyIfAllowed(track, cleanContent, source)
        true
    }

    override suspend fun loadSyncSourceText(track: Track): String = withContext(Dispatchers.IO) {
        val cached = lyricsDao.getLyricsForTrackOnce(track.id)
        if (cached?.source == "deleted") return@withContext ""
        cached?.originalContent?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        // Old builds did not retain the plain input. Aligning their already-truncated LRC again
        // would only reproduce the same missing lines, so ask for the complete text instead.
        if (cached?.source == "tinyasr_sync") return@withContext ""
        val lyrics = loadLyrics(track) ?: return@withContext ""
        lyrics.plainText?.takeIf { it.isNotBlank() }
            ?: lyrics.lines.joinToString("\n") { it.text }
    }

    override suspend fun deleteLyrics(trackId: String) = withContext(Dispatchers.IO) {
        lyricsDao.insertLyrics(
            LyricsEntity(
                trackId = trackId,
                content = "",
                isSynced = false,
                source = "deleted",
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun deleteLyrics(track: Track, removeFromFile: Boolean): Boolean = withContext(Dispatchers.IO) {
        lyricsDao.insertLyrics(
            LyricsEntity(
                trackId = track.id,
                content = "",
                isSynced = false,
                source = "deleted",
                updatedAt = System.currentTimeMillis()
            )
        )
        localFileLyricsSource.deleteCompanionLrc(track)
        if (!removeFromFile) return@withContext false
        localFileLyricsSource.clearEmbeddedLyrics(track).isSuccess
    }

    override fun getOffset(trackId: String): Flow<Long> =
        lyricsDao.getOffset(trackId).map { it ?: 0L }

    override suspend fun setOffset(trackId: String, offsetMs: Long) = withContext(Dispatchers.IO) {
        if (offsetMs == 0L) lyricsDao.clearOffset(trackId)
        else lyricsDao.setOffset(com.yasinjahantigh.logarhythm.data.room.LyricsOffsetEntity(trackId, offsetMs))
    }

    override fun getHiddenTrackIds(): Flow<List<String>> = lyricsDao.getHiddenTrackIds()

    override suspend fun resetLyricsToDefault(trackId: String) = withContext(Dispatchers.IO) {
        lyricsDao.deleteLyricsForTrack(trackId)
    }

    // ---- online lookup ---------------------------------------------------------------------

    private data class OnlineHit(val lyrics: Lyrics, val providerId: String)

    private suspend fun enabledProviders(): List<OnlineLyricsSource> {
        val prefs = preferencesManager.lyricsSourcePreferencesNow()
        return buildList {
            if (prefs.lrclib) add(lrclib)
            if (prefs.netease) add(netease)
            if (prefs.kugou) add(kugou)
            if (prefs.lyricsOvh) add(lyricsOvh)
            if (prefs.genius) add(genius)
            if (prefs.customUsable) add(custom)
        }
    }

    private suspend fun searchBest(track: Track): OnlineHit? {
        val providers = enabledProviders()
        val query = LyricsQuery(track.title, track.artist, track.album, track.durationMs)
        val best = searchEngine.findBestMatch(
            providers = providers,
            query = query,
            crowdsourceBaseUrl = crowdsourceBaseUrl()
        ) ?: return null
        return OnlineHit(best.lyrics, best.providerId)
    }

    private fun isFresh(entity: LyricsEntity): Boolean {
        if (entity.source.startsWith("manual") ||
            entity.source == "user_manual" ||
            entity.source == "user_clipboard" ||
            entity.source == "imported_file" ||
            // On-device results are user work, not a provider cache: never expire them.
            entity.source.startsWith("tinyasr_")
        ) return true
        if (entity.updatedAt <= 0L) return false
        return System.currentTimeMillis() - entity.updatedAt < CACHE_TTL_MS
    }

    private suspend fun cacheLyrics(trackId: String, lyrics: Lyrics, source: String) {
        val raw = formatLyricsToLrc(lyrics)
        lyricsDao.insertLyrics(
            LyricsEntity(
                trackId = trackId,
                content = raw,
                isSynced = lyrics.isSynced,
                source = source,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun formatLyricsToLrc(lyrics: Lyrics): String = LrcParser.format(lyrics)

    override suspend fun searchTracksByLyrics(
        query: String,
        allTracks: List<Track>,
        limit: Int
    ): List<LyricSearchMatch> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.length < 3 || allTracks.isEmpty()) return@withContext emptyList()
        val normNeedle = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(needle).lowercase()
        if (normNeedle.isBlank()) return@withContext emptyList()

        val trackById = allTracks.associateBy { it.id }
        val matches = ArrayList<LyricSearchMatch>()
        val seenTrackIds = HashSet<String>()

        // 1. Search cached lyrics in Room DB
        val dbHits = runCatching { lyricsDao.searchLyrics(needle, limit * 2) }.getOrDefault(emptyList())
        for (entity in dbHits) {
            if (matches.size >= limit) break
            val track = trackById[entity.trackId] ?: continue
            val parsed = LrcParser.parse(entity.content)
            val lineHit = parsed.lines.firstOrNull { line ->
                com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(line.text).lowercase().contains(normNeedle)
            }
            if (lineHit != null && seenTrackIds.add(track.id)) {
                matches.add(
                    LyricSearchMatch(
                        track = track,
                        matchedLine = lineHit.text.trim(),
                        timestampMs = lineHit.timestampMs.takeIf { parsed.isSynced && it >= 0L }
                    )
                )
            }
        }

        // 2. Scan companion .lrc files next to audio files for tracks not yet indexed in Room
        if (matches.size < limit) {
            var scanned = 0
            for (track in allTracks) {
                if (matches.size >= limit || scanned >= 150) break
                if (track.id in seenTrackIds) continue
                val path = track.filePath
                if (path.isBlank() || !path.contains('.')) continue
                val lrcFile = java.io.File(path.substringBeforeLast('.') + ".lrc")
                if (!lrcFile.isFile || !lrcFile.canRead()) continue
                scanned++
                val content = runCatching { lrcFile.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                if (!com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(content).lowercase().contains(normNeedle)) continue
                val parsed = LrcParser.parse(content)
                val lineHit = parsed.lines.firstOrNull { line ->
                    com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(line.text).lowercase().contains(normNeedle)
                }
                if (lineHit != null && seenTrackIds.add(track.id)) {
                    matches.add(
                        LyricSearchMatch(
                            track = track,
                            matchedLine = lineHit.text.trim(),
                            timestampMs = lineHit.timestampMs.takeIf { parsed.isSynced && it >= 0L }
                        )
                    )
                }
            }
        }

        matches
    }

    override suspend fun searchOnlineByLyrics(
        query: String,
        limit: Int
    ): List<OnlineLyricSearchHit> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.length < 3) return@withContext emptyList()
        val normNeedle = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(needle).lowercase()
        val result = runCatching {
            lrclib.search(com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery(title = needle, artist = ""))
        }.getOrNull() ?: return@withContext emptyList()
        result.candidates
            .mapNotNull { candidate ->
                val line = candidate.lyrics.lines.firstOrNull {
                    com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(it.text).lowercase().contains(normNeedle)
                } ?: candidate.lyrics.lines.firstOrNull() ?: return@mapNotNull null
                OnlineLyricSearchHit(
                    title = candidate.trackName,
                    artist = candidate.artistName,
                    matchedLine = line.text.trim(),
                    sourceName = candidate.sourceName
                )
            }
            .distinctBy { "${it.artist.lowercase()}|${it.title.lowercase()}" }
            .take(limit)
    }

    private companion object {
        const val PROVIDER_TIMEOUT_MS = 6_000L
        const val TOTAL_BUDGET_MS = 7_000L
        const val CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_CANDIDATES = 30
    }
}
