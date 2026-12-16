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
 * Shared online lyrics racing, scoring, mismatch filtering, and crowdsourced lookup engine
 * used by both Android and Desktop. Community/synced lyrics stored in Cloudflare are queried
 * first in parallel with web providers and win whenever they pass the same confidence checks.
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

        // Community lyrics are the preferred primary source. Providers still race in the
        // background so a miss or timeout falls back without paying the latency twice.
        val community = communityDeferred?.await()
        if (community != null) {
            val candidate = community.first
            // Synced community lyrics are the best thing we can return: stop the providers and
            // use them right away. Plain community text is still preferred over nothing, but a
            // confidently synced provider result is better for a sync-first experience, so keep
            // waiting for the providers that are already in flight.
            if (candidate.isSynced || providerDeferred == null) {
                providerDeferred?.cancel()
                return@coroutineScope BestMatch(
                    lyrics = candidate.lyrics,
                    providerId = candidate.providerId,
                    sourceName = candidate.sourceName,
                    candidates = listOf(candidate)
                )
            }
        }

        if (providerDeferred == null) return@coroutineScope null

        val scored = scoreResults(query, providerDeferred.await())
        val bestSynced = scored.firstOrNull { it.first.isSynced }
        val best = bestSynced ?: scored.firstOrNull()
        if (best == null) {
            return@coroutineScope community?.first?.let { candidate ->
                BestMatch(
                    lyrics = candidate.lyrics,
                    providerId = candidate.providerId,
                    sourceName = candidate.sourceName,
                    candidates = listOf(candidate)
                )
            }
        }

        val candidates = (listOfNotNull(community?.first) + scored.map { it.first })
            .sortedByDescending { it.isSynced }
        BestMatch(
            lyrics = best.first.lyrics,
            providerId = best.first.providerId,
            sourceName = best.first.sourceName,
            candidates = candidates
        )
    }

    /** Scores and validates provider candidates, best first (synced before plain). */
    private fun scoreResults(
        query: LyricsQuery,
        results: List<Pair<OnlineLyricsSource, LyricsSearchResult>>
    ): List<Pair<LyricsCandidate, LyricsMatchScore>> =
        results.flatMap { (_, result) ->
            result.candidates.map { candidate -> candidate to LyricsMatchScorer.match(query, candidate) }
        }.filter { (candidate, match) ->
            !candidate.lyrics.isEmpty && match.confident &&
                !(candidate.isSynced && LyricsMismatch.isLikely(candidate.lyrics.lines, query.durationMs))
        }.sortedWith(
            compareByDescending<Pair<LyricsCandidate, LyricsMatchScore>> { it.first.isSynced }
                .thenByDescending { it.second.total }
        )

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
            .sortedWith(
                compareByDescending<Pair<LyricsCandidate, LyricsMatchScore>> {
                    it.first.providerId == COMMUNITY_PROVIDER_ID && it.first.isSynced
                }
                    .thenByDescending { it.first.isSynced }
                    .thenByDescending { it.first.providerId == COMMUNITY_PROVIDER_ID }
                    .thenByDescending { it.second.total }
            )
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

    private companion object {
        const val COMMUNITY_PROVIDER_ID = "community"
        const val COMMUNITY_TIMEOUT_MS = 3_500L
    }
}
