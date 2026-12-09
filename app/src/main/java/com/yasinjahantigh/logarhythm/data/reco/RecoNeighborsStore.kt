package com.yasinjahantigh.logarhythm.data.reco

import android.content.Context
import com.yasinjahantigh.logarhythm.domain.reco.CohortSignals
import com.yasinjahantigh.logarhythm.domain.reco.RecoApiClient
import com.yasinjahantigh.logarhythm.domain.reco.RecoResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * File-backed cache of the small neighbour slice. The bundle never lives in memory as a whole
 * catalogue; the file is read once, parsed into maps, and only the seeded rows are ever consulted.
 */
@Singleton
class RecoNeighborsStore @Inject constructor(
    @ApplicationContext context: Context,
    private val api: RecoApiClient,
    private val preferencesManager: com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
) {
    private val file = File(context.filesDir, "reco_neighbors.json")
    private val lock = Any()

    @Volatile
    private var cached: CohortSignals = CohortSignals.EMPTY

    @Volatile
    private var loadedMtime = -1L

    @Volatile
    private var lastRefreshAtMs = 0L

    /** Synchronous read used by scoring paths; falls back to the last good copy. */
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
        val baseUrl = api.resolveBaseUrl(
            runCatching { preferencesManager.syncPreferences.first().customServerBaseUrl }.getOrNull()
        )
        when (val result = api.fetchNeighbors(baseUrl, trackKeys)) {
            is RecoResult.Success -> {
                lastRefreshAtMs = now
                if (result.value.isEmpty) return@withContext false
                synchronized(lock) {
                    runCatching {
                        val tmp = File(file.parentFile, "reco_neighbors.json.tmp")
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