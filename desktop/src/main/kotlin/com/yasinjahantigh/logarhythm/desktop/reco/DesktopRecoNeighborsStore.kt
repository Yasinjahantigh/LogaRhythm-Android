package com.yasinjahantigh.logarhythm.desktop.reco

import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.domain.reco.CohortSignals
import com.yasinjahantigh.logarhythm.domain.reco.RecoApiClient
import com.yasinjahantigh.logarhythm.domain.reco.RecoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** File-backed neighbour slice for the desktop engine; same contract as the Android store. */
class DesktopRecoNeighborsStore(
    private val paths: DesktopPaths,
    private val api: RecoApiClient,
    private val settingsStore: DesktopSettingsStore
) {
    private val file = File(paths.dataDir, "reco_neighbors.json")
    private val lock = Any()

    @Volatile
    private var cached: CohortSignals = CohortSignals.EMPTY

    @Volatile
    private var loadedMtime = -1L

    @Volatile
    private var lastRefreshAtMs = 0L

    fun signals(): CohortSignals {
        synchronized(lock) {
            val mtime = if (file.isFile) file.lastModified() else 0L
            if (mtime != loadedMtime) {
                cached = runCatching { CohortSignals.parse(file.readText(Charsets.UTF_8)) }
                    .getOrNull() ?: CohortSignals.EMPTY
                loadedMtime = mtime
            }
            return cached
        }
    }

    suspend fun refresh(trackKeys: List<String>, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (trackKeys.isEmpty()) return@withContext false
        val now = System.currentTimeMillis()
        if (!force && now - lastRefreshAtMs < REFRESH_INTERVAL_MS && !signals().isEmpty) return@withContext false
        val baseUrl = api.resolveBaseUrl(settingsStore.current.syncCustomServerBaseUrl)
        when (val result = api.fetchNeighbors(baseUrl, trackKeys)) {
            is RecoResult.Success -> {
                lastRefreshAtMs = now
                if (result.value.isEmpty) return@withContext false
                synchronized(lock) {
                    runCatching {
                        val tmp = File(paths.dataDir, "reco_neighbors.json.tmp")
                        tmp.writeText(result.value.toJsonString(), Charsets.UTF_8)
                        if (!tmp.renameTo(file)) {
                            tmp.copyTo(file, overwrite = true)
                            tmp.delete()
                        }
                    }
                    cached = result.value
                    loadedMtime = file.lastModified()
                }
                true
            }

            is RecoResult.Failure -> false
        }
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 12L * 60L * 60L * 1000L
    }
}