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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shared online lyrics racing, scoring, mismatch filtering, and crowdsourced fallback engine
 * used by both Android and Desktop.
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
        val crowdDeferred = if (syncApiClient != null && !crowdsourceBaseUrl.isNullOrBlank()) {
            async {
                val res = withTimeoutOrNull(3_500L) {
                    syncApiClient.lookupCrowdsourcedLyrics(
                        baseUrl = crowdsourceBaseUrl,
                        title = query.title,
                        artist = query.artist,
                        durationMs = query.durationMs
                    )
                } as? SyncApiResult.Success ?: return@async null
                val entry = res.data ?: return@async null
                val parsed = LrcParser.parse(entry.lrcContent)
                if (parsed.isEmpty || (parsed.isSynced && LyricsMismatch.isLikely(parsed.lines, query.durationMs))) {
                    null
                } else {
                    BestMatch(lyrics = parsed, providerId = "community", sourceName = "community")
                }
            }
        } else null

        if (providers.isEmpty()) {
            return@coroutineScope crowdDeferred?.await()
        }

        val results = raceProviders(providers, query, stopOnConfidentSynced = true)
        val scored = results.flatMap { (_, result) ->
            result.candidates.map { candidate -> candidate to LyricsMatchScorer.match(query, candidate) }
        }.filter { (candidate, match) ->
            !candidate.lyrics.isEmpty && match.confident &&
                !(candidate.isSynced && LyricsMismatch.isLikely(candidate.lyrics.lines, query.durationMs))
        }

        val bestSynced = scored.filter { it.first.isSynced }.maxByOrNull { it.second.total }
        val bestPlain = scored.filter { !it.first.isSynced }.maxByOrNull { it.second.total }
        val best = bestSynced ?: bestPlain
        if (best != null) {
            crowdDeferred?.cancel()
            BestMatch(
                lyrics = best.first.lyrics,
                providerId = best.first.providerId,
                sourceName = best.first.sourceName,
                candidates = scored
                    .sortedWith(
                        compareByDescending<Pair<LyricsCandidate, LyricsMatchScore>> { it.first.isSynced }
                            .thenByDescending { it.second.total }
                    )
                    .map { it.first }
            )
        } else {
            crowdDeferred?.await()
        }
    }

    suspend fun searchCandidates(
        providers: List<OnlineLyricsSource>,
        query: LyricsQuery,
        maxCandidates: Int = 30
    ): List<LyricsCandidate> {
        if (providers.isEmpty()) return emptyList()
        val results = raceProviders(providers, query, stopOnConfidentSynced = false)
        val scored = results.flatMap { (_, result) ->
            result.candidates.map { candidate -> candidate to LyricsMatchScorer.match(query, candidate) }
        }.filter { (candidate, match) ->
            !candidate.lyrics.isEmpty && match.total > 0
        }

        val seen = HashSet<String>()
        return scored
            .sortedWith(
                compareByDescending<Pair<LyricsCandidate, LyricsMatchScore>> { if (it.first.isSynced) 1 else 0 }
                    .thenByDescending { it.second.total }
            )
            .map { it.first }
            .filter { candidate ->
                val key = buildString {
                    append(candidate.providerId).append('|')
                    append(LyricsTextNormalizer.normalize(candidate.trackName)).append('|')
                    append(LyricsTextNormalizer.normalize(candidate.artistName)).append('|')
                    append(candidate.isSynced)
                }
                seen.add(key)
            }
            .take(maxCandidates)
    }

    suspend fun raceProviders(
        providers: List<OnlineLyricsSource>,
        query: LyricsQuery,
        stopOnConfidentSynced: Boolean
    ): List<Pair<OnlineLyricsSource, LyricsSearchResult>> = supervisorScope {
        val jobs = providers.map { provider ->
            provider to async {
                if (circuitBreaker.isOpen(provider.id)) {
                    return@async LyricsSearchResult(
                        status = LyricsSourceStatus.BLOCKED,
                        detail = "Temporarily skipped after failures"
                    )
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
                result
            }
        }

        val results = ArrayList<Pair<OnlineLyricsSource, LyricsSearchResult>>(providers.size)
        val deadline = System.currentTimeMillis() + totalBudgetMs
        for ((provider, deferred) in jobs) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0L) {
                deferred.cancel()
                continue
            }
            val result = withTimeoutOrNull(remaining) { deferred.await() }
            if (result == null) {
                deferred.cancel()
                continue
            }
            results += provider to result
            if (stopOnConfidentSynced && result.candidates.any { candidate ->
                    candidate.isSynced &&
                        LyricsMatchScorer.match(query, candidate).confident &&
                        !LyricsMismatch.isLikely(candidate.lyrics.lines, query.durationMs)
                }
            ) {
                jobs.forEach { (_, job) -> job.cancel() }
                break
            }
        }
        results
    }
}
