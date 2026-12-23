package com.yasinjahantigh.logarhythm.domain.download

import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource

enum class DownloadMatchConfidence {
    /** Passes title, artist and length checks — safe to download without asking again. */
    LIKELY_CORRECT,

    /** Looks related but fails at least one check; the user must confirm it manually. */
    NEEDS_REVIEW
}

data class RankedDownloadAlternative(
    val result: DownloadSearchResult,
    val score: Double,
    val confidence: DownloadMatchConfidence,
    val issues: List<DownloadMatchIssue> = emptyList()
) {
    val isLikelyCorrect: Boolean get() = confidence == DownloadMatchConfidence.LIKELY_CORRECT
}

/**
 * Ranks every version of a track returned by all download sources. Unlike the automatic
 * downloader (which only accepts strictly verified matches), this keeps partially matching
 * candidates so the user can decide which version is the right one.
 */
object DownloadAlternativeRanker {

    fun rank(
        expectedSource: DownloadSource,
        expectedTrackId: String?,
        expectedTitle: String,
        expectedArtist: String,
        expectedDurationMs: Long,
        candidates: List<DownloadSearchResult>,
        limit: Int = 20
    ): List<RankedDownloadAlternative> {
        if (candidates.isEmpty() || expectedTitle.isBlank()) return emptyList()

        val seenUrls = HashSet<String>()
        val seenSourceIds = HashSet<String>()
        val evaluated = ArrayList<Pair<DownloadSearchResult, DownloadMatchEvaluation>>(candidates.size)
        for (candidate in candidates) {
            if (candidate.url.isBlank() || candidate.title.isBlank()) continue
            val sameSourceAndId = candidate.source == expectedSource &&
                !expectedTrackId.isNullOrBlank() &&
                candidate.id == expectedTrackId
            if (sameSourceAndId) continue
            val urlKey = candidate.url.trim().lowercase()
            val sourceIdKey = "${candidate.source.raw}:${candidate.id}"
            if (!seenUrls.add(urlKey)) continue
            if (candidate.id.isNotBlank() && !seenSourceIds.add(sourceIdKey)) continue

            val evaluation = DownloadSafetyVerifier.evaluateMatch(
                expectedSource = expectedSource,
                expectedTrackId = expectedTrackId,
                expectedTitle = expectedTitle,
                expectedArtist = expectedArtist,
                expectedDurationMs = expectedDurationMs,
                candidateSource = candidate.source,
                candidateTrackId = candidate.id,
                candidateTitle = candidate.title,
                candidateArtist = candidate.artist,
                candidateDurationMs = candidate.durationMs
            )
            if (evaluation.isSafe || isRelevant(evaluation, expectedArtist)) {
                evaluated += candidate to evaluation
            }
        }

        return evaluated
            .sortedWith(
                compareByDescending<Pair<DownloadSearchResult, DownloadMatchEvaluation>> {
                    it.second.isSafe
                }.thenByDescending { it.second.combinedScore }
            )
            .take(limit)
            .map { (candidate, evaluation) ->
                RankedDownloadAlternative(
                    result = candidate,
                    score = evaluation.combinedScore,
                    confidence = if (evaluation.isSafe) {
                        DownloadMatchConfidence.LIKELY_CORRECT
                    } else {
                        DownloadMatchConfidence.NEEDS_REVIEW
                    },
                    issues = issuesFor(evaluation)
                )
            }
    }

    private fun isRelevant(evaluation: DownloadMatchEvaluation, expectedArtist: String): Boolean {
        if (evaluation.exactIdMatch) return true
        if (evaluation.titleSimilarity >= MIN_RELEVANT_TITLE_SIMILARITY) return true
        return expectedArtist.isNotBlank() &&
            evaluation.artistChecked &&
            evaluation.artistSimilarity >= MIN_RELEVANT_ARTIST_SIMILARITY
    }

    private fun issuesFor(evaluation: DownloadMatchEvaluation): List<DownloadMatchIssue> {
        if (evaluation.exactIdMatch || evaluation.isSafe) return emptyList()
        return buildList {
            if (!evaluation.titleMatched) add(DownloadMatchIssue.TITLE)
            if (evaluation.artistChecked && !evaluation.artistMatched) {
                add(DownloadMatchIssue.ARTIST)
            }
            if (evaluation.durationChecked && !evaluation.durationMatched) {
                add(DownloadMatchIssue.DURATION)
            }
            if (isEmpty()) add(DownloadMatchIssue.LOW_CONFIDENCE)
        }
    }

    private const val MIN_RELEVANT_TITLE_SIMILARITY = 0.25
    private const val MIN_RELEVANT_ARTIST_SIMILARITY = 0.50
}
