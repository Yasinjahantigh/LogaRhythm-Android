package com.yasinjahantigh.logarhythm.data.download

import com.yasinjahantigh.logarhythm.core.logging.SharedLog
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class SourceRoutingStatus(
    val isVpnActive: Boolean = false,
    val fastestSource: DownloadSource = DownloadSource.DEEZER,
    val measuredLatenciesMs: Map<DownloadSource, Long> = emptyMap(),
    val isBenchmarking: Boolean = false
)

/**
 * Dynamically ranks download & search sources based on live VPN state and measured latency:
 * - VPN OFF: Uses RadioJavan / Saavn / Deezer / yt-dlp in default order.
 * - VPN ON: Probes fast HTTP sources concurrently and tracks live observed latencies so the
 *   fastest reachable source on the user's current tunnel is used first.
 */
@Singleton
class DownloadSourceRouter @Inject constructor(
    private val vpnStateProvider: VpnStateProvider,
    baseClient: OkHttpClient
) {
    constructor(baseClient: OkHttpClient) : this(JvmVpnStateProvider, baseClient)

    private val probeClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(PROBE_TIMEOUT_MS + 400L, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val probeMutex = Mutex()
    private val latencyMs = ConcurrentHashMap<DownloadSource, Long>()
    private val failedSources = ConcurrentHashMap<DownloadSource, Long>()

    @Volatile
    private var lastBenchmarkedAtMs: Long = 0L

    @Volatile
    private var lastVpnState: Boolean? = null

    private val _status = MutableStateFlow(SourceRoutingStatus())
    val status: StateFlow<SourceRoutingStatus> = _status.asStateFlow()

    /**
     * Checks whether traffic is currently routed through an active VPN transport.
     */
    fun isVpnActive(): Boolean = vpnStateProvider.isVpnActive()

    /**
     * Records observed real-world latency from an actual search or download call so routing
     * adapts continuously without requiring extra probe traffic.
     */
    fun recordLatency(source: DownloadSource, elapsedMs: Long, succeeded: Boolean) {
        val vpnNow = isVpnActive()
        resetCacheIfVpnChanged(vpnNow)
        val clamped = elapsedMs.coerceIn(20L, 15_000L)
        if (succeeded) {
            failedSources.remove(source)
            latencyMs.compute(source) { _, prev ->
                if (prev == null) clamped else ((prev * 0.45) + (clamped * 0.55)).toLong()
            }
        } else {
            failedSources[source] = System.currentTimeMillis()
            latencyMs[source] = FAILED_PENALTY_MS
            SharedLog.w("DownloadRouter", "Marked source degraded: ${source.raw} (vpn=$vpnNow)")
        }
        publishStatus(vpnNow, isBenchmarking = false)
    }

    /**
     * Runs a fast parallel latency probe across direct HTTP sources when VPN is active.
     * When VPN is OFF, skips probing.
     */
    suspend fun ensureFreshRanking(force: Boolean = false) {
        val vpnNow = isVpnActive()
        resetCacheIfVpnChanged(vpnNow)
        if (!vpnNow) {
            publishStatus(isVpnActive = false, isBenchmarking = false)
            return
        }

        val now = System.currentTimeMillis()
        if (!force && now - lastBenchmarkedAtMs < BENCHMARK_TTL_MS && latencyMs.isNotEmpty()) {
            publishStatus(isVpnActive = true, isBenchmarking = false)
            return
        }

        probeMutex.withLock {
            val recheckNow = System.currentTimeMillis()
            if (!force && recheckNow - lastBenchmarkedAtMs < BENCHMARK_TTL_MS && latencyMs.isNotEmpty()) {
                publishStatus(isVpnActive = true, isBenchmarking = false)
                return
            }

            publishStatus(isVpnActive = true, isBenchmarking = true)
            val targets = listOf(
                DownloadSource.SAAVN to "https://saavn.sumit.co/api/search/songs?query=a&limit=1",
                DownloadSource.DEEZER to "https://api.deezer.com/chart/0/tracks?limit=1",
                DownloadSource.RADIOJAVAN to "https://api.radiojavan.com/api2/search?query=a",
                DownloadSource.PERSIAN_WEB to "https://alismusic.ir/"
            )

            withContext(Dispatchers.IO) {
                coroutineScope {
                    targets.map { (source, url) ->
                        async {
                            val measured = probeEndpoint(url)
                            if (measured != null) {
                                failedSources.remove(source)
                                latencyMs[source] = measured
                            } else {
                                failedSources[source] = System.currentTimeMillis()
                                latencyMs[source] = FAILED_PENALTY_MS
                            }
                        }
                    }.awaitAll()
                }
            }
            lastBenchmarkedAtMs = System.currentTimeMillis()
            publishStatus(isVpnActive = true, isBenchmarking = false)
        }
    }

    /**
     * Bucket order for DownloadSearchService result presentation.
     * - VPN OFF -> RadioJavan, Deezer, Saavn, yt-dlp.
     * - VPN ON  -> fastest measured fast-API bucket first, followed by "ytdlp".
     */
    suspend fun rankedSearchBuckets(): List<String> {
        val vpnNow = isVpnActive()
        resetCacheIfVpnChanged(vpnNow)
        if (!vpnNow) {
            publishStatus(isVpnActive = false, isBenchmarking = false)
            return NO_VPN_SEARCH_BUCKETS
        }

        if (latencyMs.isEmpty() || System.currentTimeMillis() - lastBenchmarkedAtMs >= BENCHMARK_TTL_MS) {
            withTimeoutOrNull(PROBE_TIMEOUT_MS + 500L) {
                ensureFreshRanking(force = false)
            }
        }

        val primarySources = sortByMeasuredSpeed(
            candidates = listOf(
                DownloadSource.DEEZER,
                DownloadSource.ITUNES,
                DownloadSource.RADIOJAVAN
            ),
            vpnActive = true
        )
        return primarySources.map { it.raw } + listOf(
            DownloadSource.PERSIAN_WEB.raw,
            "ytdlp",
            DownloadSource.SAAVN.raw
        )
    }

    /**
     * Ordered list of direct audio-capable sources for DownloadWorker mirror resolution
     * (used for Deezer tracks and cross-source fallbacks).
     * - VPN OFF -> RadioJavan, Saavn.
     * - VPN ON  -> Fastest reachable audio source first (Saavn / RadioJavan).
     */
    suspend fun rankedAudioDownloadSources(): List<DownloadSource> {
        val vpnNow = isVpnActive()
        resetCacheIfVpnChanged(vpnNow)
        if (!vpnNow) {
            publishStatus(isVpnActive = false, isBenchmarking = false)
            return NO_VPN_AUDIO_SOURCES
        }

        if (latencyMs.isEmpty() || System.currentTimeMillis() - lastBenchmarkedAtMs >= BENCHMARK_TTL_MS) {
            withTimeoutOrNull(PROBE_TIMEOUT_MS + 500L) {
                ensureFreshRanking(force = false)
            }
        }

        return sortByMeasuredSpeed(
            candidates = listOf(
                DownloadSource.SAAVN,
                DownloadSource.RADIOJAVAN,
                DownloadSource.PERSIAN_WEB
            ),
            vpnActive = true
        )
    }

    /**
     * Returns true if [candidate] should replace [existing] when deduplicating tracks
     * from multiple sources (e.g., in Artist Online tab).
     */
    fun isPreferredOver(candidate: DownloadSource, existing: DownloadSource): Boolean {
        if (candidate == existing) return false
        val vpnNow = isVpnActive()
        if (!vpnNow) {
            return candidate == DownloadSource.RADIOJAVAN && existing != DownloadSource.RADIOJAVAN
        }
        val candScore = effectiveLatency(candidate)
        val existScore = effectiveLatency(existing)
        return candScore + 80L < existScore
    }

    internal fun sortByMeasuredSpeed(
        candidates: List<DownloadSource>,
        vpnActive: Boolean
    ): List<DownloadSource> {
        if (!vpnActive) {
            return candidates.sortedBy { source ->
                when (source) {
                    DownloadSource.RADIOJAVAN -> 0
                    DownloadSource.DEEZER -> 1
                    DownloadSource.PERSIAN_WEB -> 2
                    DownloadSource.SAAVN -> 3
                    else -> 4
                }
            }
        }
        return candidates.sortedBy { effectiveLatency(it) }
    }

    private fun effectiveLatency(source: DownloadSource): Long {
        val failedAt = failedSources[source]
        if (failedAt != null && System.currentTimeMillis() - failedAt < FAILURE_COOLDOWN_MS) {
            return FAILED_PENALTY_MS
        }
        return latencyMs[source] ?: DEFAULT_VPN_PRIOR_MS[source] ?: 1_500L
    }

    private fun resetCacheIfVpnChanged(vpnNow: Boolean) {
        val prev = lastVpnState
        if (prev != null && prev != vpnNow) {
            SharedLog.i("DownloadRouter", "VPN changed $prev -> $vpnNow; clearing latency cache")
            latencyMs.clear()
            failedSources.clear()
            lastBenchmarkedAtMs = 0L
        }
        lastVpnState = vpnNow
    }

    private fun publishStatus(isVpnActive: Boolean, isBenchmarking: Boolean) {
        val fastest = if (!isVpnActive) {
            DownloadSource.RADIOJAVAN
        } else {
            sortByMeasuredSpeed(
                listOf(
                    DownloadSource.SAAVN,
                    DownloadSource.RADIOJAVAN,
                    DownloadSource.DEEZER
                ),
                vpnActive = true
            ).firstOrNull() ?: DownloadSource.DEEZER
        }
        _status.value = SourceRoutingStatus(
            isVpnActive = isVpnActive,
            fastestSource = fastest,
            measuredLatenciesMs = latencyMs.toMap().filterValues { it < FAILED_PENALTY_MS },
            isBenchmarking = isBenchmarking
        )
    }

    private suspend fun probeEndpoint(url: String): Long? = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
        val started = System.nanoTime()
        try {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) LogaRhythm/1.0")
                .header("Accept", "application/json")
                .build()
            probeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withTimeoutOrNull null
                // Drain a small prefix to ensure response bytes actually arrive through the tunnel.
                response.body?.source()?.request(64L)
                val elapsed = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                elapsed
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val PROBE_TIMEOUT_MS = 2_600L
        private const val BENCHMARK_TTL_MS = 5 * 60 * 1000L
        private const val FAILURE_COOLDOWN_MS = 90 * 1000L
        private const val FAILED_PENALTY_MS = 30_000L

        private val NO_VPN_SEARCH_BUCKETS = listOf("itunes", "deezer", "radiojavan", "persian_web", "ytdlp", "saavn")
        private val NO_VPN_AUDIO_SOURCES = listOf(
            DownloadSource.RADIOJAVAN,
            DownloadSource.PERSIAN_WEB,
            DownloadSource.SAAVN
        )

        // Reasonable defaults before the first VPN probe finishes (overridden by live timings).
        // JioSaavn is intentionally deprioritized to avoid irrelevant catalog matches.
        private val DEFAULT_VPN_PRIOR_MS = mapOf(
            DownloadSource.DEEZER to 420L,
            DownloadSource.ITUNES to 460L,
            DownloadSource.RADIOJAVAN to 500L,
            DownloadSource.PERSIAN_WEB to 620L,
            DownloadSource.SAAVN to 1_400L
        )
    }
}
