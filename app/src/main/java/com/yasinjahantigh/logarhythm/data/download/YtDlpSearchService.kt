package com.yasinjahantigh.logarhythm.data.download

import com.yasinjahantigh.logarhythm.data.analytics.AppLog
import com.yasinjahantigh.logarhythm.domain.download.DownloadCommand
import com.yasinjahantigh.logarhythm.domain.download.DownloadErrorClassifier
import com.yasinjahantigh.logarhythm.domain.download.DownloadPipelineException
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YtDlpSearchService @Inject constructor(
    private val runtime: YtDlpRuntime,
    private val cookies: DownloadCookies
) : ExternalMusicSearchProvider {

    private data class SourceOutcome(
        val results: List<DownloadSearchResult>,
        val failure: DownloadErrorKind?
    )

    override suspend fun search(query: String, sources: Set<DownloadSource>): ExternalSearchOutcome = coroutineScope {
        val youtube = if (DownloadSource.YOUTUBE in sources) {
            async(Dispatchers.IO) { searchSource(DownloadSource.YOUTUBE, "ytsearch15:$query") }
        } else {
            null
        }
        val soundcloud = if (DownloadSource.SOUNDCLOUD in sources) {
            async(Dispatchers.IO) { searchSource(DownloadSource.SOUNDCLOUD, "scsearch15:$query") }
        } else {
            null
        }
        val bandcamp = if (DownloadSource.BANDCAMP in sources) {
            async(Dispatchers.IO) { searchSource(DownloadSource.BANDCAMP, "bcsearch8:$query") }
        } else {
            null
        }
        val yt = youtube?.await() ?: SourceOutcome(emptyList(), null)
        val sc = soundcloud?.await() ?: SourceOutcome(emptyList(), null)
        val bc = bandcamp?.await() ?: SourceOutcome(emptyList(), null)
        val failures = listOfNotNull(yt.failure, sc.failure, bc.failure)
        ExternalSearchOutcome(
            results = yt.results + sc.results + bc.results,
            failure = when {
                failures.isEmpty() -> null
                failures.contains(DownloadErrorKind.NETWORK) -> DownloadErrorKind.NETWORK
                else -> yt.failure ?: sc.failure ?: bc.failure
            }
        )
    }

    override suspend fun searchSoundCloud(query: String): List<DownloadSearchResult> =
        searchSoundCloudOutcome(query).results

    override suspend fun searchSoundCloudOutcome(query: String): ExternalSearchOutcome {
        val outcome = searchSource(DownloadSource.SOUNDCLOUD, "scsearch15:$query")
        return ExternalSearchOutcome(results = outcome.results, failure = outcome.failure)
    }

    private suspend fun searchSource(source: DownloadSource, expression: String): SourceOutcome {
        val processId = "search-${source.raw}-${UUID.randomUUID()}"
        return try {
            val response = cookies.withTempCookieFile { cookiePath ->
                val request = YoutubeDLRequest(expression).apply {
                    DownloadCommand.searchOptions(cookiePath).forEach { (option, argument) ->
                        if (argument == null) addOption(option) else addOption(option, argument)
                    }
                }
                runtime.engineUse {
                    runtime.executeWithTimeout(SEARCH_TIMEOUT_MS, processId) {
                        YoutubeDL.getInstance().execute(request, processId)
                    }
                }
            }
            val parsed = SearchJsonParser.parse(source, response.out)
            AppLog.i("YtDlpSearch", "${source.raw} '$expression' -> ${parsed.size}")
            SourceOutcome(parsed, null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (pipeline: DownloadPipelineException) {
            AppLog.w("YtDlpSearch", "${source.raw} pipeline err=${pipeline.kind.raw}: ${pipeline.message}")
            SourceOutcome(emptyList(), pipeline.kind)
        } catch (error: YoutubeDLException) {
            AppLog.w("YtDlpSearch", "${source.raw} yt-dlp err: ${error.message}")
            val classified = DownloadErrorClassifier.classify(error.message, error)
            val resolvedKind = if (classified == DownloadErrorKind.UPDATE &&
                !DownloadErrorClassifier.isBotOrSignInError(error.message) &&
                (runtime.updateState.value is YtdlpUpdateState.UpToDate || runtime.updateState.value is YtdlpUpdateState.Ready)
            ) {
                DownloadErrorKind.CONTENT
            } else {
                classified
            }
            SourceOutcome(emptyList(), resolvedKind)
        } catch (error: Exception) {
            AppLog.w("YtDlpSearch", "${source.raw} err: ${error.message}")
            val classified = DownloadErrorClassifier.classify(error.message, error)
            val resolvedKind = if (classified == DownloadErrorKind.UPDATE &&
                !DownloadErrorClassifier.isBotOrSignInError(error.message) &&
                (runtime.updateState.value is YtdlpUpdateState.UpToDate || runtime.updateState.value is YtdlpUpdateState.Ready)
            ) {
                DownloadErrorKind.CONTENT
            } else {
                classified
            }
            SourceOutcome(emptyList(), resolvedKind)
        }
    }

    private companion object {
        const val SEARCH_TIMEOUT_MS = 25_000L
    }
}
