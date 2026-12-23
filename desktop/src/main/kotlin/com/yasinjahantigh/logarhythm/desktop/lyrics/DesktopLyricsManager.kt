package com.yasinjahantigh.logarhythm.desktop.lyrics

import com.yasinjahantigh.logarhythm.data.lyrics.CustomLyricsUrlProvider
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsCircuitBreaker
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsHttpClient
import com.yasinjahantigh.logarhythm.data.lyrics.OnlineLyricsSearchEngine
import com.yasinjahantigh.logarhythm.data.lyrics.OnlineLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.CustomLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.GeniusLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.KugouLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.LrclibLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.LyricsOvhLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.NeteaseLyricsSource
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

data class DesktopLyricsState(
    val trackId: String? = null,
    val lyrics: Lyrics? = null,
    val isLoading: Boolean = false,
    val candidates: List<LyricsCandidate> = emptyList(),
    val error: String? = null
)

class DesktopLyricsManager(
    private val database: DesktopDatabase,
    private val settingsStore: DesktopSettingsStore,
    private val syncApiClient: SyncApiClient? = null,
    private val syncServerConfigProvider: SyncServerConfigProvider? = null
) {
    private val http = LyricsHttpClient()
    private val urlProvider = CustomLyricsUrlProvider {
        settingsStore.current.customLyricsUrl.takeIf { it.startsWith("https://") }
    }
    private val sources: List<OnlineLyricsSource> = listOf(
        LrclibLyricsSource(http),
        GeniusLyricsSource(http),
        KugouLyricsSource(http),
        NeteaseLyricsSource(http),
        LyricsOvhLyricsSource(http),
        CustomLyricsSource(http, urlProvider)
    )
    private val circuitBreaker = LyricsCircuitBreaker()
    private val searchEngine = OnlineLyricsSearchEngine(
        circuitBreaker = circuitBreaker,
        syncApiClient = syncApiClient,
        providerTimeoutMs = 6_000L,
        totalBudgetMs = 7_000L
    )

    private val _state = MutableStateFlow(DesktopLyricsState())
    val state: StateFlow<DesktopLyricsState> = _state.asStateFlow()
    private val loadGeneration = AtomicLong(0L)

    suspend fun loadForTrack(track: Track?, forceOnline: Boolean = false) {
        if (track == null) {
            loadGeneration.incrementAndGet()
            _state.value = DesktopLyricsState()
            return
        }
        loadForQuery(
            trackId = track.id,
            query = LyricsQuery(
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs
            ),
            forceOnline = forceOnline
        )
    }

    suspend fun loadForRemoteMetadata(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
        forceOnline: Boolean = false
    ) {
        if (title.isBlank()) return
        val remoteId = "remote:${com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer.titleKey(artist, title)}"
        if (!forceOnline && _state.value.trackId == remoteId && _state.value.lyrics != null) return
        loadForQuery(
            trackId = remoteId,
            query = LyricsQuery(title = title, artist = artist, album = album, durationMs = durationMs),
            forceOnline = forceOnline
        )
    }

    private suspend fun loadForQuery(trackId: String, query: LyricsQuery, forceOnline: Boolean) {
        val gen = loadGeneration.incrementAndGet()
        val record = withContext(Dispatchers.IO) { database.getLyricsRecord(trackId) }
        if (loadGeneration.get() != gen) return
        if (record?.isDeleted == true && !forceOnline) {
            _state.value = DesktopLyricsState(trackId = trackId, lyrics = null, isLoading = false)
            return
        }
        val cached = record?.lyrics
        val isUserWork = record != null && (record.isManual || record.isOnDeviceResult)
        val isFresh = record != null && (
            isUserWork ||
                (record.updatedAtMs > 0L && System.currentTimeMillis() - record.updatedAtMs < CACHE_TTL_MS)
            )
        if (cached != null && !forceOnline && (isUserWork || (cached.isSynced && isFresh))) {
            _state.value = DesktopLyricsState(
                trackId = trackId,
                lyrics = cached,
                isLoading = false
            )
            return
        }

        _state.value = DesktopLyricsState(
            trackId = trackId,
            lyrics = cached,
            isLoading = true
        )

        val crowdUrl = if (settingsStore.current.lyricsCrowdsourceEnabled && syncApiClient != null) {
            val customUrl = syncServerConfigProvider?.getCustomBaseUrl() ?: settingsStore.current.syncCustomServerBaseUrl
            syncApiClient.resolveBaseUrl(customUrl)
        } else null

        val match = searchEngine.findBestMatch(
            providers = sources,
            query = query,
            crowdsourceBaseUrl = crowdUrl
        )
        if (loadGeneration.get() != gen) return

        if (match != null && (match.lyrics.isSynced || cached == null)) {
            val existingOffset = cached?.offsetMs ?: match.lyrics.offsetMs
            val lrcText = formatLrcLines(match.lyrics)

            withContext(Dispatchers.IO) {
                database.saveLyrics(
                    trackId = trackId,
                    lrcText = lrcText,
                    plainText = match.lyrics.plainText ?: match.lyrics.lines.joinToString("\n") { it.text },
                    source = match.sourceName,
                    offsetMs = existingOffset
                )
            }
            val saved = withContext(Dispatchers.IO) { database.getLyrics(trackId) } ?: match.lyrics
            if (loadGeneration.get() != gen) return
            _state.value = DesktopLyricsState(
                trackId = trackId,
                lyrics = saved,
                isLoading = false,
                candidates = match.candidates
            )
        } else if (cached != null && !forceOnline) {
            _state.value = DesktopLyricsState(
                trackId = trackId,
                lyrics = cached,
                isLoading = false
            )
        } else {
            val allCandidates = if (forceOnline) {
                searchEngine.searchCandidates(sources, query, crowdsourceBaseUrl = crowdUrl)
            } else emptyList()
            if (loadGeneration.get() != gen) return
            _state.value = DesktopLyricsState(
                trackId = trackId,
                lyrics = cached,
                isLoading = false,
                candidates = allCandidates,
                error = "not_found"
            )
        }
    }

    suspend fun selectCandidate(track: Track, candidate: LyricsCandidate) {
        val lrcText = formatLrcLines(candidate.lyrics)
        withContext(Dispatchers.IO) {
            database.saveLyrics(
                trackId = track.id,
                lrcText = lrcText,
                plainText = candidate.lyrics.plainText ?: candidate.lyrics.lines.joinToString("\n") { it.text },
                source = candidate.sourceName,
                offsetMs = 0L
            )
        }
        val saved = withContext(Dispatchers.IO) { database.getLyrics(track.id) } ?: candidate.lyrics
        _state.value = _state.value.copy(lyrics = saved, error = null)
        val raw = lrcText ?: candidate.lyrics.plainText.orEmpty()
        if (raw.isNotBlank()) {
            contributeLyrics(track, raw, candidate.lyrics.isSynced)
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1000L

        fun formatLrcLines(lyrics: Lyrics): String? {
            if (!lyrics.isSynced || lyrics.lines.isEmpty()) return null
            return LrcParser.formatLines(lyrics.lines)
        }

        fun toEditableText(lyrics: Lyrics?): String {
            if (lyrics == null || lyrics.isEmpty) return ""
            return formatLrcLines(lyrics) ?: lyrics.plainText.orEmpty()
        }
    }

    suspend fun adjustOffset(trackId: String, deltaMs: Long) {
        val current = _state.value.lyrics ?: return
        val next = (current.offsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
        withContext(Dispatchers.IO) { database.updateLyricsOffset(trackId, next) }
        _state.value = _state.value.copy(lyrics = current.copy(offsetMs = next))
    }

    suspend fun resetOffset(trackId: String) {
        val current = _state.value.lyrics ?: return
        withContext(Dispatchers.IO) { database.updateLyricsOffset(trackId, 0L) }
        _state.value = _state.value.copy(lyrics = current.copy(offsetMs = 0L))
    }

    suspend fun saveTimestampedLines(track: Track, lines: List<LyricLine>) {
        val lrc = LrcParser.formatLines(lines)
        if (lrc.isBlank()) return
        val plainText = lines
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        withContext(Dispatchers.IO) {
            database.saveLyrics(
                trackId = track.id,
                lrcText = lrc,
                plainText = plainText,
                source = "user_manual",
                offsetMs = 0L
            )
        }
        val saved = withContext(Dispatchers.IO) { database.getLyrics(track.id) }
        if (saved != null) {
            _state.value = _state.value.copy(trackId = track.id, lyrics = saved, error = null)
        }
        contributeLyrics(track, lrc, synced = true)
    }

    suspend fun contributeLyrics(track: Track, lrcContent: String, synced: Boolean) {
        if (!settingsStore.current.lyricsCrowdsourceEnabled || lrcContent.isBlank()) return
        val client = syncApiClient ?: return
        val customUrl = syncServerConfigProvider?.getCustomBaseUrl() ?: settingsStore.current.syncCustomServerBaseUrl
        val baseUrl = client.resolveBaseUrl(customUrl)
        runCatching {
            client.contributeLyrics(
                baseUrl = baseUrl,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                lrcContent = lrcContent,
                synced = synced
            )
        }
    }

    suspend fun requestLyrics(track: Track): Result<Int> {
        if (!settingsStore.current.lyricsCrowdsourceEnabled || track.title.isBlank()) {
            return Result.failure(IllegalStateException("Lyrics requests disabled"))
        }
        val client = syncApiClient ?: return Result.failure(IllegalStateException("No client"))
        val customUrl = syncServerConfigProvider?.getCustomBaseUrl() ?: settingsStore.current.syncCustomServerBaseUrl
        val baseUrl = client.resolveBaseUrl(customUrl)
        val res = client.requestLyrics(baseUrl, track.title, track.artist, track.album, track.durationMs)
        return when (res) {
            is com.yasinjahantigh.logarhythm.data.sync.SyncApiResult.Success -> {
                val key = com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer.titleKey(track.artist, track.title)
                if (res.data.status != "available") {
                    settingsStore.update { cur ->
                        if (key in cur.lyricsRequestedKeys) cur
                        else cur.copy(lyricsRequestedKeys = cur.lyricsRequestedKeys + key)
                    }
                }
                Result.success(res.data.requestCount)
            }
            is com.yasinjahantigh.logarhythm.data.sync.SyncApiResult.Failure -> {
                Result.failure(IllegalStateException(res.detail ?: res.kind.name))
            }
        }
    }
}
