package com.yasinjahantigh.logarhythm.domain.repository

import com.yasinjahantigh.logarhythm.domain.model.AlbumStat
import com.yasinjahantigh.logarhythm.domain.model.ArtistStat
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.StatsSortBy
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.model.TrackStat
import kotlinx.coroutines.flow.Flow

interface StatsRepository {
    suspend fun recordPlayEvent(event: PlayEvent)
    /** Corrects a provisional event's listened time once the track has actually finished or been left. */
    suspend fun updatePlayEventListened(trackId: String, timestamp: Long, listenedMs: Long)

    fun getPlayEventsForTrack(trackId: String): Flow<List<PlayEvent>>

    fun getAllPlayEvents(): Flow<List<PlayEvent>>

    fun getTotalListenTimeMs(sinceTimestamp: Long = 0L, untilTimestamp: Long = Long.MAX_VALUE): Flow<Long>

    fun getCompletedPlayCount(sinceTimestamp: Long = 0L, untilTimestamp: Long = Long.MAX_VALUE): Flow<Int>

    fun getPeakHour(sinceTimestamp: Long = 0L, untilTimestamp: Long = Long.MAX_VALUE): Flow<Int?>

    fun getTopTracks(
        sinceTimestamp: Long = 0L,
        limit: Int = 50,
        untilTimestamp: Long = Long.MAX_VALUE,
        sortBy: StatsSortBy = StatsSortBy.PLAY_COUNT
    ): Flow<List<TrackStat>>

    fun getTrackStat(trackId: String): Flow<TrackStat?> = kotlinx.coroutines.flow.flowOf(null)

    fun getTopArtists(
        sinceTimestamp: Long = 0L,
        limit: Int = 50,
        untilTimestamp: Long = Long.MAX_VALUE,
        sortBy: StatsSortBy = StatsSortBy.PLAY_COUNT
    ): Flow<List<ArtistStat>>

    fun getTopAlbums(
        sinceTimestamp: Long = 0L,
        limit: Int = 50,
        untilTimestamp: Long = Long.MAX_VALUE,
        sortBy: StatsSortBy = StatsSortBy.PLAY_COUNT
    ): Flow<List<AlbumStat>>

    fun getRecentlyPlayedTracks(limit: Int = 20): Flow<List<Track>>

    fun getMostPlayedTracks(limit: Int = 20): Flow<List<Track>>
}
