package com.yasinjahantigh.logarhythm.data.download

import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource

data class ExternalSearchOutcome(
    val results: List<DownloadSearchResult>,
    val failure: DownloadErrorKind? = null
)

interface ExternalMusicSearchProvider {
    suspend fun search(query: String, sources: Set<DownloadSource>): ExternalSearchOutcome
    suspend fun searchSoundCloud(query: String): List<DownloadSearchResult>
    suspend fun searchSoundCloudOutcome(query: String): ExternalSearchOutcome
}
