package com.yasinjahantigh.logarhythm.data.download

import com.yasinjahantigh.logarhythm.domain.download.DownloadAlternativeRanker
import com.yasinjahantigh.logarhythm.domain.download.RankedDownloadAlternative
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchCategory
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds every downloadable version of a failed track across all real audio sources.
 * Strong matches and uncertain uploads are both returned so the user can pick the right one.
 */
@Singleton
class DownloadAlternativesFinder @Inject constructor(
    private val searchService: DownloadSearchService
) {

    suspend fun findAlternatives(item: DownloadItem): List<RankedDownloadAlternative> {
        val queries = buildQueries(item)
        if (queries.isEmpty()) return emptyList()

        val results = coroutineScope {
            val jobs = buildList {
                for (query in queries) {
                    for (source in ALTERNATIVE_SOURCES) {
                        add(
                            async(Dispatchers.IO) {
                                searchSource(query, source)
                            }
                        )
                    }
                }
            }
            jobs.awaitAll().flatten()
        }

        return DownloadAlternativeRanker.rank(
            expectedSource = item.source,
            expectedTrackId = item.videoId,
            expectedTitle = item.title,
            expectedArtist = item.artist,
            expectedDurationMs = item.durationMs,
            candidates = results
        )
    }

    private suspend fun searchSource(
        query: String,
        source: DownloadSource
    ): List<DownloadSearchResult> {
        return try {
            withTimeoutOrNull(SOURCE_TIMEOUT_MS) {
                searchService.search(
                    query = query,
                    source = source,
                    category = DownloadSearchCategory.TRACK
                ).results
            }.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun buildQueries(item: DownloadItem): List<String> {
        val title = item.title.trim()
        val artist = item.artist.trim()
        if (title.isBlank()) return emptyList()
        val primary = when {
            artist.isBlank() -> title
            title.contains(artist, ignoreCase = true) -> title
            else -> "$title $artist"
        }
        return listOf(primary, title)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    private companion object {
        const val SOURCE_TIMEOUT_MS = 28_000L
        val ALTERNATIVE_SOURCES = listOf(
            DownloadSource.YOUTUBE,
            DownloadSource.SOUNDCLOUD,
            DownloadSource.SAAVN,
            DownloadSource.RADIOJAVAN,
            DownloadSource.BANDCAMP
        )
    }
}
