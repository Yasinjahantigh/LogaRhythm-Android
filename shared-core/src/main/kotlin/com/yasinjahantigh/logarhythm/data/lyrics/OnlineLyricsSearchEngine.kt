package com.yasinjahantigh.logarhythm.data.lyrics

import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMatchScore
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMatchScorer
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsMismatch
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsQuery
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSourceStatus
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsTextNormalizer
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.LyricsCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shared online lyrics racing, scoring, mismatch filtering, and crowdsourced lookup engine
 * used by both Android and Desktop. Confidently synced web-provider lyrics are preferred;
 * community lyrics are queried in parallel and used when providers have no synced match or
 * fail to find the song.
 */
class OnlineLyricsSearchEngine(
    private val circuitBreaker: LyricsCircuitBreaker,
    private val syncApiClient: SyncApiClient? = null,
    private val providerTimeoutMs: Long = 6_000L,
    private val totalBudgetMs: Long = 7_000L
) {
    data class BestMatch(
        val lyrics: Lyrics,
        val providerId: String,
        val sourceName: String,
        val candidates: List<LyricsCandidate> = emptyList()
    )

    suspend fun findBestMatch(
        providers: List<OnlineLyricsSource>,
        query: LyricsQuery,
        crowdsourceBaseUrl: String? = null
    ): BestMatch? = coroutineScope {
        val communityDeferred = if (syncApiClient != null && !crowdsourceBaseUrl.isNullOrBlank()) {
            async { findCommunityCandidate(query, crowdsourceBaseUrl) }
        } else null
        val providerDeferred = if (providers.isEmpty()) null else async {
            raceProviders(providers, query, stopOnConfidentSynced = true)
        }

        // Both lookups run concurrently. Providers race in the background so a miss or timeout
        // falls back without paying the latency twice, but a confidently synced web-provider
        // result always wins over community lyrics.
        val scored = if (providerDeferred == null) {
            emptyList()
        } else {
            scoreResults(query, providerDeferred.await())
        }
        val community = communityDeferred?.await()
        val communityCandidate = community?.first
        val bestProviderSynced = scored.firstOrNull { it.first.isSynced }
        val bestProvider = scored.firstOrNull()?.first

        val winner: LyricsCandidate = when {
            bestProviderSynced != null -> bestProviderSynced.first
            communityCandidate?.isSynced == true -> communityCandidate
            bestProvider != null -> bestProvider
            communityCandidate != null -> communityCandidate
            else -> return@coroutineScope null
        }

        val finalLyrics = maybeScaleForSpeedVariant(winner, query)

        val candidates = (listOfNotNull(community) + scored)
            .sortedWith(candidatePriority)
            .map { it.first }
        BestMatch(
            lyrics = finalLyrics,
            providerId = winner.providerId,
            sourceName = winner.sourceName,
            candidates = candidates
        )
    }

    /** Scales synced LRC timestamps to match Slowed & Reverb / Sped Up playback lengths. */
    internal fun maybeScaleForSpeedVariant(candidate: LyricsCandidate, query: LyricsQuery): Lyrics {
        if (!candidate.isSynced || !LyricsTextNormalizer.isSpeedVariant(query.title)) {
            return candidate.lyrics
        }
        val candDur = candidate.durationMs
        val targetDur = query.durationMs
        if (candDur <= 0L || targetDur <= 0L) return candidate.lyrics
        val ratio = (targetDur.toDouble() / candDur.toDouble()).coerceIn(0.65, 1.55)
        if (kotlin.math.abs(ratio - 1.0) < 0.04) return candidate.lyrics
        val scaledLines = candidate.lyrics.lines.map { line ->
            if (line.timestampMs >= 0L) {
                line.copy(timestampMs = (line.timestampMs * ratio).toLong())
            } else line
        }
        return candidate.lyrics.copy(lines = scaledLines)
    }

    /** Scores and validates provider candidates, best first (synced before plain). */
    private fun scoreResults(
        query: LyricsQuery,
        results: List<Pair<OnlineLyricsSource, LyricsSearchResult>>
    ): List<Pair<LyricsCandidate, LyricsMatchScore>> {
        val isVariant = LyricsTextNormalizer.isSpeedVariant(query.title)
        return results.flatMap { (_, result) ->
            result.candidates.map { candidate -> candidate to LyricsMatchScorer.match(query, candidate) }
        }.filter { (candidate, match) ->
            !candidate.lyrics.isEmpty && match.confident &&
                (isVariant || !(candidate.isSynced && LyricsMismatch.isLikely(candidate.lyrics.lines, query.durationMs)))
        }.sortedWith(
            compareByDescending<Pair<LyricsCandidate, LyricsMatchScore>> { it.first.isSynced }
                .thenByDescending { it.second.total }
        )
    }

    suspend fun searchCandidates(
        providers: List<OnlineLyricsSource>,
        query: LyricsQuery,
        maxCandidates: Int = 30,
        crowdsourceBaseUrl: String? = null
    ): List<LyricsCandidate> = coroutineScope {
        val communityDeferred = if (syncApiClient != null && !crowdsourceBaseUrl.isNullOrBlank()) {
            async { findCommunityCandidate(query, crowdsourceBaseUrl) }
        } else null
        val providerDeferred = if (providers.isEmpty()) null else async {
            raceProviders(providers, query, stopOnConfidentSynced = false)
        }

        val communityScored = communityDeferred?.await()?.let { listOf(it) }.orEmpty()
        val providerResults = providerDeferred?.await().orEmpty()
        val providerScored = providerResults.flatMap { (_, result) ->
            result.candidates.map { candidate -> candidate to LyricsMatchScorer.match(query, candidate) }
        }
        val scored = communityScored + providerScored
            .filterNot { (candidate, _) ->
                communityScored.any { (community, _) -> sameLyrics(community, candidate) }
            }
            .filter { (candidate, match) ->
                !candidate.lyrics.isEmpty && match.total > 0
            }

        val seen = HashSet<String>()
        scored
            .sortedWith(candidatePriority)
            .map { it.first }
            .filter { candidate ->
                val key = buildString {
                    append(LyricsTextNormalizer.normalize(candidate.trackName)).append('|')
                    append(LyricsTextNormalizer.normalize(candidate.artistName)).append('|')
                    append(candidate.isSynced).append('|')
                    append(
                        candidate.lyrics.lines
                            .joinToString("\n") { "${it.timestampMs}:${it.text}" }
                            .hashCode()
                    )
                }
                seen.add(key)
            }
            .take(maxCandidates)
    }

    private suspend fun findCommunityCandidate(
        query: LyricsQuery,
        crowdsourceBaseUrl: String
    ): Pair<LyricsCandidate, LyricsMatchScore>? {
        val client = syncApiClient ?: return null
        val response = withTimeoutOrNull(COMMUNITY_TIMEOUT_MS) {
            client.lookupCrowdsourcedLyrics(
                baseUrl = crowdsourceBaseUrl,
                title = query.title,
                artist = query.artist,
                durationMs = query.durationMs
            )
        } as? SyncApiResult.Success ?: return null
        val entry = response.data ?: return null
        val parsed = LrcParser.parse(entry.lrcContent)
        if (parsed.isEmpty) return null

        val candidate = LyricsCandidate(
            id = "community:${LyricsTextNormalizer.normalize(entry.title)}:${LyricsTextNormalizer.normalize(entry.artist)}",
            trackName = entry.title.ifBlank { query.title },
            artistName = entry.artist.ifBlank { query.artist },
            albumName = entry.album,
            durationMs = entry.durationMs,
            isSynced = parsed.isSynced,
            sourceName = "Community",
            lyrics = parsed,
            providerId = COMMUNITY_PROVIDER_ID
        )
        val match = LyricsMatchScorer.match(query, candidate)
        if (!match.confident) return null
        if (parsed.isSynced && LyricsMismatch.isLikely(parsed.lines, query.durationMs)) return null
        return candidate to match
    }

    private fun sameLyrics(a: LyricsCandidate, b: LyricsCandidate): Boolean {
        if (a.isSynced != b.isSynced || a.lyrics.lines.size != b.lyrics.lines.size) return false
        if (LyricsTextNormalizer.normalize(a.trackName) != LyricsTextNormalizer.normalize(b.trackName)) return false
        return a.lyrics.lines.zip(b.lyrics.lines).all { (left, right) ->
            left.timestampMs == right.timestampMs && left.text.trim() == right.text.trim()
        }
    }

    suspend fun raceProviders(
        providers: List<OnlineLyricsSource>,
        query: LyricsQuery,
        stopOnConfidentSynced: Boolean
    ): List<Pair<OnlineLyricsSource, LyricsSearchResult>> = supervisorScope {
        if (providers.isEmpty()) return@supervisorScope emptyList()
        val channel = Channel<Pair<OnlineLyricsSource, LyricsSearchResult>>(Channel.UNLIMITED)
        val jobs = providers.map { provider ->
            launch {
                if (circuitBreaker.isOpen(provider.id)) {
                    channel.trySend(
                        provider to LyricsSearchResult(
                            status = LyricsSourceStatus.BLOCKED,
                            detail = "Temporarily skipped after failures"
                        )
                    )
                    return@launch
                }
                val result = try {
                    withTimeout(providerTimeoutMs) { provider.search(query) }
                } catch (_: TimeoutCancellationException) {
                    LyricsSearchResult(status = LyricsSourceStatus.TIMEOUT)
                } catch (cancelled: CancellationException) {
                    circuitBreaker.recordCancellation(provider.id)
                    throw cancelled
                } catch (error: Exception) {
                    LyricsSearchResult(status = LyricsSourceStatus.ERROR, detail = error.message)
                }
                if (result.status == LyricsSourceStatus.OK || result.status == LyricsSourceStatus.EMPTY) {
                    circuitBreaker.recordSuccess(provider.id)
                } else {
                    circuitBreaker.recordFailure(provider.id)
                }
                channel.trySend(provider to result)
            }
        }

        val results = ArrayList<Pair<OnlineLyricsSource, LyricsSearchResult>>(providers.size)
        val deadline = System.currentTimeMillis() + totalBudgetMs
        try {
            for (i in jobs.indices) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) {
                    break
                }
                val item = withTimeoutOrNull(remaining) { channel.receive() } ?: break
                results += item
                val (_, result) = item
                if (stopOnConfidentSynced && result.candidates.any { candidate ->
                        candidate.isSynced &&
                            LyricsMatchScorer.match(query, candidate).confident &&
                            !LyricsMismatch.isLikely(candidate.lyrics.lines, query.durationMs)
                    }
                ) {
                    break
                }
            }
        } finally {
            jobs.forEach { it.cancel() }
            channel.close()
        }
        results
    }

    private companion object {
        const val COMMUNITY_PROVIDER_ID = "community"
        const val COMMUNITY_TIMEOUT_MS = 3_500L

        /**
         * Synced lyrics first; within synced results, web providers outrank community synced
         * lyrics. Plain community text stays ahead of plain provider text as a fallback.
         */
        val candidatePriority =
            compareByDescending<Pair<LyricsCandidate, LyricsMatchScore>> { it.first.isSynced }
                .thenBy {
                    it.first.isSynced && it.first.providerId == COMMUNITY_PROVIDER_ID
                }
                .thenByDescending { it.first.providerId == COMMUNITY_PROVIDER_ID }
                .thenByDescending { it.second.total }
    }
}
