package com.yasinjahantigh.logarhythm.data.repository

import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.room.MusicDao
import com.yasinjahantigh.logarhythm.data.sync.SyncApiClient
import com.yasinjahantigh.logarhythm.data.sync.SyncApiResult
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrapped
import com.yasinjahantigh.logarhythm.domain.wrapped.JalaliDate
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedComputer
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedEvent
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class WrappedBundle(
    val report: WrappedReport,
    val availableYears: List<Int>,
    val topTrackUri: String?,
    val community: CommunityWrapped?,
    val trackUrisByKey: Map<String, String> = emptyMap()
)

@Singleton
class WrappedRepository @Inject constructor(
    private val musicDao: MusicDao,
    private val preferencesManager: PreferencesManager,
    private val syncApiClient: SyncApiClient
) {
    suspend fun loadAvailableYears(
        calendar: WrappedCalendar,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Int> = withContext(Dispatchers.Default) {
        val timestamps = runCatching { musicDao.getAllPlayTimestamps() }.getOrDefault(emptyList())
        WrappedComputer.availableYears(timestamps, calendar, zoneId)
    }

    suspend fun buildWrapped(
        year: Int?,
        calendar: WrappedCalendar,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WrappedBundle = withContext(Dispatchers.Default) {
        val timestamps = runCatching { musicDao.getAllPlayTimestamps() }.getOrDefault(emptyList())
        val availableYears = WrappedComputer.availableYears(timestamps, calendar, zoneId)
        val targetYear = year?.takeIf { it in 1390..2200 } ?: JalaliDate.currentYear(calendar, zoneId = zoneId)
        val (startMs, endMs) = JalaliDate.yearBounds(targetYear, calendar, zoneId)

        val rows = runCatching { musicDao.getWrappedEventsInRange(startMs, endMs) }.getOrDefault(emptyList())
        val firstPlayed = runCatching { musicDao.getArtistFirstPlayed(endMs) }.getOrDefault(emptyList())
            .associate { it.artist to it.firstTs }

        val uriByTrackId = HashMap<String, String>(rows.size)
        val events = rows.map { row ->
            if (row.uri.isNotBlank()) uriByTrackId[row.trackId] = row.uri
            WrappedEvent(
                trackKey = row.trackId,
                title = row.title,
                artist = row.artist,
                album = row.album,
                durationMs = row.durationMs,
                artworkUri = row.artworkUri,
                timestamp = row.timestamp,
                listenedMs = row.listenedMs,
                skipped = row.skipped
            )
        }

        val report = WrappedComputer.compute(
            events = events,
            artistFirstSeen = firstPlayed,
            year = targetYear,
            calendar = calendar,
            zoneId = zoneId
        )
        val topTrackUri = report.topTracks.firstOrNull()?.trackKey?.let { uriByTrackId[it] }

        // Community stats are strictly optional and read-only; never block offline Wrapped.
        val community = fetchCommunityBestEffort(calendar, targetYear)

        WrappedBundle(
            report = report,
            availableYears = availableYears,
            topTrackUri = topTrackUri,
            community = community,
            trackUrisByKey = uriByTrackId
        )
    }

    private suspend fun fetchCommunityBestEffort(
        calendar: WrappedCalendar,
        year: Int
    ): CommunityWrapped? = runCatching {
        val syncPrefs = preferencesManager.syncPreferences.first()
        val baseUrl = syncApiClient.resolveBaseUrl(syncPrefs.customServerBaseUrl)
        when (val res = syncApiClient.fetchCommunityWrapped(baseUrl, calendar.key, year)) {
            is SyncApiResult.Success -> res.data.takeIf { it.listeners > 0 || it.totalPlays > 0 }
            is SyncApiResult.Failure -> null
        }
    }.getOrNull()
}
