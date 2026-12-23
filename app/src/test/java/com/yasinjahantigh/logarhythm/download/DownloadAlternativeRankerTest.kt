package com.yasinjahantigh.logarhythm.download

import com.yasinjahantigh.logarhythm.domain.download.DownloadAlternativeRanker
import com.yasinjahantigh.logarhythm.domain.download.DownloadMatchConfidence
import com.yasinjahantigh.logarhythm.domain.download.DownloadMatchIssue
import com.yasinjahantigh.logarhythm.domain.download.DownloadSafetyVerifier
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadAlternativeRankerTest {

    private fun candidate(
        id: String,
        title: String,
        artist: String,
        durationMs: Long = 210_000L,
        source: DownloadSource = DownloadSource.YOUTUBE,
        url: String = "https://example.com/$id"
    ) = DownloadSearchResult(
        id = id,
        title = title,
        artist = artist,
        source = source,
        url = url,
        durationMs = durationMs,
        thumbnailUrl = null
    )

    private fun rank(candidates: List<DownloadSearchResult>) = DownloadAlternativeRanker.rank(
        expectedSource = DownloadSource.DEEZER,
        expectedTrackId = "14389201",
        expectedTitle = "Khodafez",
        expectedArtist = "Mehrad Hidden",
        expectedDurationMs = 210_000L,
        candidates = candidates
    )

    @Test
    fun rank_putsLikelyCorrectFirstAndKeepsUncertainCandidatesVisible() {
        val ranked = rank(
            listOf(
                candidate(
                    id = "short",
                    title = "Khodafez",
                    artist = "Mehrad Hidden",
                    durationMs = 45_000L,
                    source = DownloadSource.SOUNDCLOUD
                ),
                candidate(
                    id = "right",
                    title = "Mehrad Hidden - Khodafez (Official Audio)",
                    artist = "Avang Music",
                    durationMs = 212_000L,
                    source = DownloadSource.YOUTUBE
                ),
                candidate(
                    id = "other_artist",
                    title = "Khodafez",
                    artist = "Kourosh Yaghmaei",
                    durationMs = 210_000L,
                    source = DownloadSource.SAAVN
                )
            )
        )

        assertEquals(listOf("right", "short", "other_artist"), ranked.map { it.result.id })
        assertEquals(DownloadMatchConfidence.LIKELY_CORRECT, ranked[0].confidence)
        assertTrue(ranked[0].issues.isEmpty())

        assertEquals(DownloadMatchConfidence.NEEDS_REVIEW, ranked[1].confidence)
        assertTrue(ranked[1].issues.contains(DownloadMatchIssue.DURATION))

        assertEquals(DownloadMatchConfidence.NEEDS_REVIEW, ranked[2].confidence)
        assertTrue(ranked[2].issues.contains(DownloadMatchIssue.ARTIST))
        assertFalse(ranked[2].isLikelyCorrect)
    }

    @Test
    fun rank_excludesUnrelatedSongsAndDuplicateUrls() {
        val ranked = rank(
            listOf(
                candidate(
                    id = "dup_a",
                    title = "Khodafez",
                    artist = "Mehrad Hidden",
                    url = "https://example.com/same"
                ),
                candidate(
                    id = "dup_b",
                    title = "Khodafez",
                    artist = "Mehrad Hidden",
                    url = "https://example.com/same"
                ),
                candidate(
                    id = "wrong",
                    title = "Khodaye Binahayat",
                    artist = "Farhad Mehrad"
                )
            )
        )

        assertEquals(1, ranked.size)
        assertEquals("dup_a", ranked.first().result.id)
    }

    @Test
    fun findRankedMatches_returnsEveryVerifiedCandidateBestFirst() {
        val matches = DownloadSafetyVerifier.findRankedMatches(
            expectedSource = DownloadSource.DEEZER,
            expectedTrackId = "14389201",
            expectedTitle = "Khodafez",
            expectedArtist = "Mehrad Hidden",
            expectedDurationMs = 210_000L,
            candidates = listOf(
                candidate(
                    id = "live",
                    title = "Khodafez (Live)",
                    artist = "Mehrad Hidden",
                    durationMs = 214_000L
                ),
                candidate(
                    id = "exact",
                    title = "Khodafez",
                    artist = "Mehrad Hidden",
                    durationMs = 210_000L
                ),
                candidate(
                    id = "wrong",
                    title = "Khodaye Binahayat",
                    artist = "Farhad Mehrad",
                    durationMs = 210_000L
                )
            ),
            candidateSource = DownloadSource.YOUTUBE,
            trackIdExtractor = { it.id },
            titleExtractor = { it.title },
            artistExtractor = { it.artist },
            durationExtractor = { it.durationMs }
        )

        assertEquals(listOf("exact", "live"), matches.map { it.id })
    }
}
