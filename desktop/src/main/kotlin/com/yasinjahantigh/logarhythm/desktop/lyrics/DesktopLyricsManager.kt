package com.yasinjahantigh.logarhythm.desktop.lyrics

import com.yasinjahantigh.logarhythm.data.lyrics.CustomLyricsUrlProvider
import com.yasinjahantigh.logarhythm.data.lyrics.LyricsHttpClient
import com.yasinjahantigh.logarhythm.data.lyrics.OnlineLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.CustomLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.GeniusLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.KugouLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.LrclibLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.LyricsOvhLyricsSource
import com.yasinjahantigh.logarhythm.data.sources.NeteaseLyricsSource
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.data.sync.SyncServerConfigProvider
import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMatchScorer
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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

    private val _state = MutableStateFlow(DesktopLyricsState())
    val state: StateFlow<DesktopLyricsState> = _state.asStateFlow()

    suspend fun loadForTrack(track: Track?, forceOnline: Boolean = false) {
        if (track == null) {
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
        val cached = withContext(Dispatchers.IO) { database.getLyrics(trackId) }
        if (cached != null && !forceOnline) {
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

        val fetchedCandidates = fetchOnlineCandidates(query)
        val ranked = fetchedCandidates
            .map { cand -> cand to LyricsMatchScorer.match(query, cand) }
            .sortedWith(
                compareByDescending<Pair<LyricsCandidate, com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMatchScore>> {
                    it.second.confident
                }.thenByDescending { it.first.isSynced }
                    .thenByDescending { it.second.total }
            )

        val best = ranked.firstOrNull { it.second.confident }?.first
            ?: ranked.firstOrNull()?.first

        val resolvedLyrics: Lyrics?
        val resolvedSource: String
        if (best != null) {
            resolvedLyrics = best.lyrics
            resolvedSource = best.sourceName
        } else {
            val crowd = lookupCrowdsourced(query)
            if (crowd != null) {
                resolvedLyrics = crowd
                resolvedSource = "community"
            } else {
                resolvedLyrics = null
                resolvedSource = ""
            }
        }

        if (resolvedLyrics != null) {
            val existingOffset = cached?.offsetMs ?: resolvedLyrics.offsetMs
            val lrcText = if (resolvedLyrics.isSynced) {
                resolvedLyrics.lines.joinToString("\n") { line ->
                    val mm = (line.timestampMs / 60_000L).toString().padStart(2, '0')
                    val ss = ((line.timestampMs % 60_000L) / 1000L).toString().padStart(2, '0')
                    val xx = ((line.timestampMs % 1000L) / 10L).toString().padStart(2, '0')
                    "[$mm:$ss.$xx]${line.text}"
                }
            } else null

            withContext(Dispatchers.IO) {
                database.saveLyrics(
                    trackId = trackId,
                    lrcText = lrcText,
                    plainText = resolvedLyrics.plainText ?: resolvedLyrics.lines.joinToString("\n") { it.text },
                    source = resolvedSource,
                    offsetMs = existingOffset
                )
            }
            val saved = withContext(Dispatchers.IO) { database.getLyrics(trackId) } ?: resolvedLyrics
            _state.value = DesktopLyricsState(
                trackId = trackId,
                lyrics = saved,
                isLoading = false,
                candidates = ranked.map { it.first }
            )
        } else {
            _state.value = DesktopLyricsState(
                trackId = trackId,
                lyrics = cached,
                isLoading = false,
                candidates = emptyList(),
                error = "not_found"
            )
        }
    }

    suspend fun selectCandidate(track: Track, candidate: LyricsCandidate) {
        val lrcText = if (candidate.lyrics.isSynced) {
            candidate.lyrics.lines.joinToString("\n") { line ->
                val mm = (line.timestampMs / 60_000L).toString().padStart(2, '0')
                val ss = ((line.timestampMs % 60_000L) / 1000L).toString().padStart(2, '0')
                val xx = ((line.timestampMs % 1000L) / 10L).toString().padStart(2, '0')
                "[$mm:$ss.$xx]${line.text}"
            }
        } else null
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

    private suspend fun lookupCrowdsourced(query: LyricsQuery): Lyrics? {
        if (!settingsStore.current.lyricsCrowdsourceEnabled) return null
        val client = syncApiClient ?: return null
        val customUrl = syncServerConfigProvider?.getCustomBaseUrl() ?: settingsStore.current.syncCustomServerBaseUrl
        val baseUrl = client.resolveBaseUrl(customUrl)
        val res = withTimeoutOrNull(3_500L) {
            client.lookupCrowdsourcedLyrics(baseUrl, query.title, query.artist, query.durationMs)
        } as? SyncApiResult.Success ?: return null
        val entry = res.data ?: return null
        val parsed = LrcParser.parse(entry.lrcContent)
        return parsed.takeIf { !it.isEmpty }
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

    private suspend fun fetchOnlineCandidates(query: LyricsQuery): List<LyricsCandidate> = coroutineScope {
        sources.map { src ->
            async(Dispatchers.IO) {
                try {
                    withTimeoutOrNull(9_000L) { src.search(query) }?.candidates.orEmpty()
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }.awaitAll().flatten()
    }
}
