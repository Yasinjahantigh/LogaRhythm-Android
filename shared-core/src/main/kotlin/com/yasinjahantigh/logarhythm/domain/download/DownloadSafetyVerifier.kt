package com.yasinjahantigh.logarhythm.domain.download

import com.yasinjahantigh.logarhythm.domain.library.MetadataNormalizer
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import kotlin.math.abs

/**
 * Safety verification engine for audio downloads.
 * Prevents mismatched songs (e.g. "Khodaye Binahayat" when "Khodafez" was requested)
 * from being silently chosen, downloaded, or tagged onto disk.
 */
enum class DownloadMatchIssue {
    TITLE,
    ARTIST,
    DURATION,
    LOW_CONFIDENCE
}

/**
 * Detailed outcome of comparing one candidate against the requested track.
 * The UI uses this to tell the user which candidates look right and which
 * ones still need a manual check.
 */
data class DownloadMatchEvaluation(
    val isSafe: Boolean,
    val exactIdMatch: Boolean = false,
    val titleSimilarity: Double = 0.0,
    val titleMatched: Boolean = false,
    val artistChecked: Boolean = false,
    val artistSimilarity: Double = 1.0,
    val artistMatched: Boolean = true,
    val durationChecked: Boolean = false,
    val durationMatched: Boolean = true,
    val combinedScore: Double = 0.0
)

object DownloadSafetyVerifier {

    const val MIN_TITLE_SIMILARITY = 0.65
    const val MIN_ARTIST_SIMILARITY = 0.45
    const val MAX_DURATION_DIFFERENCE_MS = 25_000L

    /**
     * Checks if a candidate track is a safe match for the requested track.
     *
     * @param expectedSource The source of the requested track (e.g., DEEZER).
     * @param expectedTrackId The ID on the requested source.
     * @param expectedTitle The requested track title.
     * @param expectedArtist The requested track artist.
     * @param expectedDurationMs The requested track duration in ms (0 if unknown).
     * @param candidateSource The source of the candidate track (e.g., SAAVN, RADIOJAVAN).
     * @param candidateTrackId The candidate track's ID on candidateSource.
     * @param candidateTitle The candidate track's title.
     * @param candidateArtist The candidate track's artist.
     * @param candidateDurationMs The candidate track's duration in ms (0 if unknown).
     */
    fun isSafeMatch(
        expectedSource: DownloadSource,
        expectedTrackId: String?,
        expectedTitle: String,
        expectedArtist: String,
        expectedDurationMs: Long,
        candidateSource: DownloadSource,
        candidateTrackId: String?,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationMs: Long
    ): Boolean = evaluateMatch(
        expectedSource = expectedSource,
        expectedTrackId = expectedTrackId,
        expectedTitle = expectedTitle,
        expectedArtist = expectedArtist,
        expectedDurationMs = expectedDurationMs,
        candidateSource = candidateSource,
        candidateTrackId = candidateTrackId,
        candidateTitle = candidateTitle,
        candidateArtist = candidateArtist,
        candidateDurationMs = candidateDurationMs
    ).isSafe

    /**
     * Compares a candidate against the requested track and keeps every partial result so the
     * UI can explain *why* a candidate is uncertain instead of silently rejecting it.
     */
    fun evaluateMatch(
        expectedSource: DownloadSource,
        expectedTrackId: String?,
        expectedTitle: String,
        expectedArtist: String,
        expectedDurationMs: Long,
        candidateSource: DownloadSource,
        candidateTrackId: String?,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationMs: Long
    ): DownloadMatchEvaluation {
        // 1. Exact ID match on the same source
        if (expectedSource == candidateSource &&
            !expectedTrackId.isNullOrBlank() &&
            !candidateTrackId.isNullOrBlank() &&
            cleanId(expectedTrackId) == cleanId(candidateTrackId)
        ) {
            return DownloadMatchEvaluation(
                isSafe = true,
                exactIdMatch = true,
                titleSimilarity = 1.0,
                titleMatched = true,
                combinedScore = 1.0
            )
        }

        // 2. Normalized Title Check
        val normExpectedTitle = normalize(expectedTitle)
        val normCandidateTitle = normalize(candidateTitle)
        if (normExpectedTitle.isBlank() || normCandidateTitle.isBlank()) {
            return DownloadMatchEvaluation(isSafe = false)
        }

        val titleSim = titleSimilarity(normExpectedTitle, normCandidateTitle)
        val titleMatched = titleSim >= MIN_TITLE_SIMILARITY

        // 3. Normalized Artist Check (if expected artist is known)
        val normExpectedArtist = normalize(expectedArtist)
        val isStreamingUploader = candidateSource == DownloadSource.YOUTUBE ||
            candidateSource == DownloadSource.SOUNDCLOUD
        val normCandidateArtist = cleanChannelName(normalize(candidateArtist), isStreamingUploader)
        val hasKnownExpectedArtist = normExpectedArtist.isNotBlank() &&
            !DownloadMetadataMerge.isPlaceholder(expectedArtist)
        val hasKnownCandidateArtist = normCandidateArtist.isNotBlank() &&
            !DownloadMetadataMerge.isPlaceholder(candidateArtist)

        var artistSim = 1.0
        val artistChecked = hasKnownExpectedArtist && hasKnownCandidateArtist
        if (artistChecked) {
            artistSim = artistSimilarity(normExpectedArtist, normCandidateArtist)
            // YouTube/SoundCloud uploaders are often record labels or music channels (e.g. "Avang Music")
            // while the track artist appears in the video/track title ("Shadmehr - Taghdir").
            if (artistSim < MIN_ARTIST_SIMILARITY && isStreamingUploader) {
                val artistInTitleSim = artistSimilarity(normExpectedArtist, normCandidateTitle)
                if (artistInTitleSim >= 0.65) {
                    artistSim = artistInTitleSim
                }
            }
        }
        val artistMatched = artistSim >= MIN_ARTIST_SIMILARITY

        // 4. Duration Check (if both durations are known and positive)
        val durationChecked = expectedDurationMs > 0L && candidateDurationMs > 0L
        val durationMatched = !durationChecked ||
            abs(expectedDurationMs - candidateDurationMs) <= MAX_DURATION_DIFFERENCE_MS

        // 5. Combined Confidence
        val combinedScore = (titleSim * 0.65) + (artistSim * 0.35)
        return DownloadMatchEvaluation(
            isSafe = titleMatched && artistMatched && durationMatched && combinedScore >= 0.60,
            titleSimilarity = titleSim,
            titleMatched = titleMatched,
            artistChecked = artistChecked,
            artistSimilarity = artistSim,
            artistMatched = artistMatched,
            durationChecked = durationChecked,
            durationMatched = durationMatched,
            combinedScore = combinedScore
        )
    }

    /**
     * Calculates score for ranking multiple safe matches.
     */
    fun matchScore(
        expectedTitle: String,
        expectedArtist: String,
        expectedDurationMs: Long,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationMs: Long,
        hasReadyAudio: Boolean = false
    ): Double {
        val normExpTitle = normalize(expectedTitle)
        val normCandTitle = normalize(candidateTitle)
        val titleSim = titleSimilarity(normExpTitle, normCandTitle)

        val normExpArtist = normalize(expectedArtist)
        val normCandArtist = normalize(candidateArtist)
        val artistSim = if (normExpArtist.isNotBlank() && normCandArtist.isNotBlank()) {
            artistSimilarity(normExpArtist, normCandArtist)
        } else 0.5

        val durationScore = if (expectedDurationMs > 0L && candidateDurationMs > 0L) {
            val diff = abs(expectedDurationMs - candidateDurationMs)
            (1.0 - (diff.toDouble() / MAX_DURATION_DIFFERENCE_MS)).coerceIn(0.0, 1.0)
        } else 0.5

        val readyBonus = if (hasReadyAudio) 0.05 else 0.0
        return (titleSim * 0.55) + (artistSim * 0.30) + (durationScore * 0.15) + readyBonus
    }

    /**
     * Selects the best candidate that strictly passes safety verification.
     * Returns null if no candidate passes verification.
     */
    fun <T> findBestMatch(
        expectedSource: DownloadSource,
        expectedTrackId: String?,
        expectedTitle: String,
        expectedArtist: String,
        expectedDurationMs: Long,
        candidates: List<T>,
        candidateSource: DownloadSource,
        trackIdExtractor: (T) -> String?,
        titleExtractor: (T) -> String,
        artistExtractor: (T) -> String,
        durationExtractor: (T) -> Long,
        hasReadyAudioExtractor: (T) -> Boolean = { false }
    ): T? = findRankedMatches(
        expectedSource = expectedSource,
        expectedTrackId = expectedTrackId,
        expectedTitle = expectedTitle,
        expectedArtist = expectedArtist,
        expectedDurationMs = expectedDurationMs,
        candidates = candidates,
        candidateSource = candidateSource,
        trackIdExtractor = trackIdExtractor,
        titleExtractor = titleExtractor,
        artistExtractor = artistExtractor,
        durationExtractor = durationExtractor,
        hasReadyAudioExtractor = hasReadyAudioExtractor
    ).firstOrNull()

    /**
     * All candidates that pass strict verification, ordered best-first. The downloader walks
     * this list so one broken/encrypted stream never aborts the whole fallback chain.
     */
    fun <T> findRankedMatches(
        expectedSource: DownloadSource,
        expectedTrackId: String?,
        expectedTitle: String,
        expectedArtist: String,
        expectedDurationMs: Long,
        candidates: List<T>,
        candidateSource: DownloadSource,
        trackIdExtractor: (T) -> String?,
        titleExtractor: (T) -> String,
        artistExtractor: (T) -> String,
        durationExtractor: (T) -> Long,
        hasReadyAudioExtractor: (T) -> Boolean = { false }
    ): List<T> {
        return candidates
            .filter { candidate ->
                isSafeMatch(
                    expectedSource = expectedSource,
                    expectedTrackId = expectedTrackId,
                    expectedTitle = expectedTitle,
                    expectedArtist = expectedArtist,
                    expectedDurationMs = expectedDurationMs,
                    candidateSource = candidateSource,
                    candidateTrackId = trackIdExtractor(candidate),
                    candidateTitle = titleExtractor(candidate),
                    candidateArtist = artistExtractor(candidate),
                    candidateDurationMs = durationExtractor(candidate)
                )
            }
            .map { candidate ->
                candidate to matchScore(
                    expectedTitle = expectedTitle,
                    expectedArtist = expectedArtist,
                    expectedDurationMs = expectedDurationMs,
                    candidateTitle = titleExtractor(candidate),
                    candidateArtist = artistExtractor(candidate),
                    candidateDurationMs = durationExtractor(candidate),
                    hasReadyAudio = hasReadyAudioExtractor(candidate)
                )
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    /**
     * Verifies that the downloaded audio outcome safely matches the requested download item
     * before writing ID3 tags and persisting to storage.
     *
     * Throws [DownloadPipelineException] if there is a mismatch.
     */
    fun verifyBeforeSaving(
        item: DownloadItem,
        candidateSource: DownloadSource?,
        candidateTrackId: String?,
        candidateTitle: String?,
        candidateArtist: String?,
        candidateDurationMs: Long
    ) {
        if (!candidateTitle.isNullOrBlank()) {
            val safe = isSafeMatch(
                expectedSource = item.source,
                expectedTrackId = item.videoId,
                expectedTitle = item.title,
                expectedArtist = item.artist,
                expectedDurationMs = item.durationMs,
                candidateSource = candidateSource ?: item.source,
                candidateTrackId = candidateTrackId,
                candidateTitle = candidateTitle,
                candidateArtist = candidateArtist.orEmpty(),
                candidateDurationMs = candidateDurationMs
            )
            if (!safe) {
                throw DownloadPipelineException(
                    DownloadErrorKind.CONTENT,
                    "Downloaded audio did not match the requested track: expected '${item.title}' by '${item.artist}', but got '$candidateTitle' by '${candidateArtist.orEmpty()}'"
                )
            }
        }
    }

    private fun normalize(text: String): String =
        MetadataNormalizer.normalizeForComparison(DownloadTitleParser.clean(text))

    private fun cleanId(id: String): String = id.trim().removePrefix("it_")

    fun titleSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val rawTokensA = a.split(' ').filter { it.isNotBlank() }
        val rawTokensB = b.split(' ').filter { it.isNotBlank() }
        if (rawTokensA.isEmpty() || rawTokensB.isEmpty()) return 0.0

        // Track numbers/bitrates glued to a word ("Rakab10", "Song2024") should still match
        // the clean title token ("Rakab", "Song") used by catalog metadata.
        val tokensA = rawTokensA.map(::stripTrailingDigits).filter { it.isNotBlank() }.toSet()
        val tokensB = rawTokensB.map(::stripTrailingDigits).filter { it.isNotBlank() }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0

        val intersection = tokensA.intersect(tokensB).size.toDouble()
        val union = tokensA.union(tokensB).size.toDouble()
        val jaccard = intersection / union

        val minSize = minOf(tokensA.size, tokensB.size).toDouble()
        val containment = intersection / minSize

        // Levenshtein-based similarity for single-token typo/transliteration tolerance
        if (tokensA.size == 1 && tokensB.size == 1) {
            val levSim = levenshteinSimilarity(tokensA.first(), tokensB.first())
            return maxOf(jaccard, levSim)
        }

        val fuzzyContainment = fuzzyTokenContainment(tokensA, tokensB)
        return maxOf(jaccard, containment * 0.85, fuzzyContainment * 0.85)
    }

    fun artistSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val tokensA = a.split(' ')
            .filter { it.isNotBlank() && it !in COLLABORATION_TOKENS }
            .map(::stripTrailingDigits)
            .filter { it.isNotBlank() }
            .toSet()
        val tokensB = b.split(' ')
            .filter { it.isNotBlank() && it !in COLLABORATION_TOKENS }
            .map(::stripTrailingDigits)
            .filter { it.isNotBlank() }
            .toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0

        val intersection = tokensA.intersect(tokensB).size.toDouble()
        val union = tokensA.union(tokensB).size.toDouble()
        val jaccard = intersection / union
        val containment = intersection / minOf(tokensA.size, tokensB.size).toDouble()
        val fuzzyContainment = fuzzyTokenContainment(tokensA, tokensB)
        return maxOf(jaccard, containment * 0.9, fuzzyContainment * 0.9)
    }

    /**
     * Compares the shortest token set against the longest one with fuzzy (Levenshtein) token
     * matching. Only strong token matches count, so "Khodafez" still never matches "Khodaye".
     */
    private fun fuzzyTokenContainment(tokensA: Set<String>, tokensB: Set<String>): Double {
        val shorter = if (tokensA.size <= tokensB.size) tokensA else tokensB
        val longer = if (tokensA.size <= tokensB.size) tokensB else tokensA
        if (shorter.isEmpty() || longer.isEmpty()) return 0.0
        var total = 0.0
        for (token in shorter) {
            if (token in longer) {
                total += 1.0
                continue
            }
            if (token.length < MIN_FUZZY_TOKEN_LENGTH) continue
            var best = 0.0
            for (other in longer) {
                if (other.length < MIN_FUZZY_TOKEN_LENGTH) continue
                val similarity = levenshteinSimilarity(token, other)
                if (similarity > best) best = similarity
            }
            if (best >= MIN_FUZZY_TOKEN_SIMILARITY) total += best
        }
        return total / shorter.size
    }

    private fun stripTrailingDigits(token: String): String {
        var end = token.length
        while (end > 0 && token[end - 1].isDigit()) end--
        val removed = token.length - end
        return if (removed in 1..3 && end >= 3) token.substring(0, end) else token
    }

    private fun cleanChannelName(normArtist: String, isStreamingUploader: Boolean): String {
        if (!isStreamingUploader || normArtist.isBlank()) return normArtist
        val tokens = normArtist.split(' ')
            .filter { it.isNotBlank() && it !in CHANNEL_NOISE_TOKENS }
        return if (tokens.isEmpty()) normArtist else tokens.joinToString(" ")
    }

    private val COLLABORATION_TOKENS = setOf("feat", "ft", "featuring", "with", "and", "x", "vs", "و")
    private val CHANNEL_NOISE_TOKENS = setOf("topic", "vevo", "official", "channel", "music", "records")
    private const val MIN_FUZZY_TOKEN_LENGTH = 4
    private const val MIN_FUZZY_TOKEN_SIMILARITY = 0.80

    private fun levenshteinSimilarity(s1: String, s2: String): Double {
        val maxLen = maxOf(s1.length, s2.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(s1, s2)
        return (maxLen - dist).toDouble() / maxLen
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = IntArray(s2.length + 1) { it }
        for (i in 1..s1.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..s2.length) {
                val temp = dp[j]
                dp[j] = if (s1[i - 1] == s2[j - 1]) prev else minOf(prev, dp[j], dp[j - 1]) + 1
                prev = temp
            }
        }
        return dp[s2.length]
    }
}
