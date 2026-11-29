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
) {

    data class Outcome(
        val results: List<DownloadSearchResult>,
        val failure: DownloadErrorKind? = null
    )

    private data class SourceOutcome(
        val results: List<DownloadSearchResult>,
        val failure: DownloadErrorKind?
    )

    suspend fun search(query: String, sources: Set<DownloadSource>): Outcome = coroutineScope {
        val youtube = if (DownloadSource.YOUTUBE in sources) {
            async(Dispatchers.IO) { searchSource(DownloadSource.YOUTUBE, "ytsearch6:$query") }
        } else {
            null
        }
        val soundcloud = if (DownloadSource.SOUNDCLOUD in sources) {
            async(Dispatchers.IO) { searchSource(DownloadSource.SOUNDCLOUD, "scsearch6:$query") }
        } else {
            null
        }
        val bandcamp = if (DownloadSource.BANDCAMP in sources) {
            async(Dispatchers.IO) { searchSource(DownloadSource.BANDCAMP, "bcsearch5:$query") }
        } else {
            null
        }
        val yt = youtube?.await() ?: SourceOutcome(emptyList(), null)
        val sc = soundcloud?.await() ?: SourceOutcome(emptyList(), null)
        val bc = bandcamp?.await() ?: SourceOutcome(emptyList(), null)
        val failures = listOfNotNull(yt.failure, sc.failure, bc.failure)
        Outcome(
            results = yt.results + sc.results + bc.results,
            failure = when {
                failures.isEmpty() -> null
                failures.contains(DownloadErrorKind.NETWORK) -> DownloadErrorKind.NETWORK
                else -> yt.failure ?: sc.failure ?: bc.failure
            }
        )
    }

    suspend fun searchSoundCloud(query: String): List<DownloadSearchResult> =
        searchSoundCloudOutcome(query).results

    suspend fun searchSoundCloudOutcome(query: String): Outcome {
        val outcome = searchSource(DownloadSource.SOUNDCLOUD, "scsearch5:$query")
        return Outcome(results = outcome.results, failure = outcome.failure)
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
            SourceOutcome(emptyList(), DownloadErrorClassifier.classify(error.message, error))
        } catch (error: Exception) {
            AppLog.w("YtDlpSearch", "${source.raw} err: ${error.message}")
            SourceOutcome(emptyList(), DownloadErrorClassifier.classify(error.message, error))
        }
    }

    private companion object {
        const val SEARCH_TIMEOUT_MS = 25_000L
    }
}
