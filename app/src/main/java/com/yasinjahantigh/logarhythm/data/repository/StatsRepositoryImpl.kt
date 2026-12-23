package com.yasinjahantigh.logarhythm.data.repository

import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.room.MusicDao
import com.yasinjahantigh.logarhythm.data.room.PlayEventEntity
import com.yasinjahantigh.logarhythm.data.sync.SyncRemoteStatsStore
import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitConfig
import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitter
import com.yasinjahantigh.logarhythm.domain.model.AlbumStat
import com.yasinjahantigh.logarhythm.domain.model.ArtistStat
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.StatsSortBy
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.model.TrackStat
import com.yasinjahantigh.logarhythm.domain.repository.StatsRepository
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlayEventDto
import com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StatsRepositoryImpl @Inject constructor(
    private val musicDao: MusicDao,
    private val preferencesManager: PreferencesManager,
    private val remoteStatsStore: SyncRemoteStatsStore
) : StatsRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        repoScope.launch(Dispatchers.IO) {
            repairMultiLoopPlayEvents()
        }
    }

    private val allPlayEventsShared: Flow<List<PlayEvent>> = musicDao.getAllPlayEvents()
        .distinctUntilChanged()
        .map { entities ->
            entities.map { entity ->
                PlayEvent(
                    id = entity.id,
                    trackId = entity.trackId,
                    timestamp = entity.timestamp,
                    listenedMs = entity.listenedMs,
                    skipped = entity.skipped
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .shareIn(repoScope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L, replayExpirationMillis = 0L), replay = 1)

    override suspend fun recordPlayEvent(event: PlayEvent) {
        musicDao.insertPlayEvent(
            PlayEventEntity(
                trackId = event.trackId,
                timestamp = event.timestamp,
                listenedMs = event.listenedMs,
                skipped = event.skipped
            )
        )
    }

    override suspend fun updatePlayEventListened(trackId: String, timestamp: Long, listenedMs: Long) {
        musicDao.updatePlayEventListened(trackId, timestamp, listenedMs)
    }

    override fun getPlayEventsForTrack(trackId: String): Flow<List<PlayEvent>> {
        return musicDao.getPlayEventsForTrack(trackId).map { entities ->
            entities.map { entity ->
                PlayEvent(
                    id = entity.id,
                    trackId = entity.trackId,
                    timestamp = entity.timestamp,
                    listenedMs = entity.listenedMs,
                    skipped = entity.skipped
                )
            }
        }
    }

    override fun getAllPlayEvents(): Flow<List<PlayEvent>> = allPlayEventsShared

    private fun List<SyncPlayEventDto>.inRange(since: Long, until: Long): List<SyncPlayEventDto> =
        filter { it.timestamp >= since && it.timestamp <= until }

    override fun getTotalListenTimeMs(sinceTimestamp: Long, untilTimestamp: Long): Flow<Long> {
        val localFlow = when {
            sinceTimestamp <= 0L && untilTimestamp == Long.MAX_VALUE -> musicDao.getTotalListenTimeMs()
            untilTimestamp == Long.MAX_VALUE -> musicDao.getTotalListenTimeMs(sinceTimestamp)
            else -> musicDao.getTotalListenTimeMsInRange(sinceTimestamp, untilTimestamp)
        }
        return combine(localFlow, remoteStatsStore.events) { localMs, remoteEvents ->
            val remoteMs = remoteEvents.inRange(sinceTimestamp, untilTimestamp).sumOf { it.listenedMs }
            localMs + remoteMs
        }
    }

    override fun getCompletedPlayCount(sinceTimestamp: Long, untilTimestamp: Long): Flow<Int> =
        combine(
            musicDao.getCompletedPlayCountInRange(sinceTimestamp, untilTimestamp),
            remoteStatsStore.events
        ) { localCount, remoteEvents ->
            val remoteCount = remoteEvents.inRange(sinceTimestamp, untilTimestamp).count { !it.skipped }
            localCount + remoteCount
        }

    override fun getPeakHour(sinceTimestamp: Long, untilTimestamp: Long): Flow<Int?> =
        combine(
            musicDao.getPlayTimestampsInRange(sinceTimestamp, untilTimestamp),
            remoteStatsStore.events
        ) { timestamps, remoteEvents ->
            val remoteTs = remoteEvents.inRange(sinceTimestamp, untilTimestamp).map { it.timestamp }
            val allTs = timestamps + remoteTs
            if (allTs.isEmpty()) return@combine null
            val counts = IntArray(24)
            val cal = java.util.Calendar.getInstance()
            for (ts in allTs) {
                cal.timeInMillis = ts
                counts[cal.get(java.util.Calendar.HOUR_OF_DAY)]++
            }
            var bestHour = 0
            for (h in 1 until 24) {
                if (counts[h] > counts[bestHour]) bestHour = h
            }
            bestHour
        }

    override fun getTopTracks(
        sinceTimestamp: Long,
        limit: Int,
        untilTimestamp: Long,
        sortBy: StatsSortBy
    ): Flow<List<TrackStat>> {
        val fetchLimit = limit * 2 + 25
        val source = when (sortBy) {
            StatsSortBy.PLAY_COUNT -> if (untilTimestamp == Long.MAX_VALUE) {
                musicDao.getTopTracks(sinceTimestamp, fetchLimit)
            } else {
                musicDao.getTopTracksInRange(sinceTimestamp, untilTimestamp, fetchLimit)
            }
            StatsSortBy.LISTEN_TIME -> if (untilTimestamp == Long.MAX_VALUE) {
                musicDao.getTopTracksByTime(sinceTimestamp, fetchLimit)
            } else {
                musicDao.getTopTracksInRangeByTime(sinceTimestamp, untilTimestamp, fetchLimit)
            }
        }
        return combine(source, remoteStatsStore.events, musicDao.getAllTracks()) { list, remoteEvents, allTracks ->
            val localByKey = LinkedHashMap<String, TrackStat>()
            for (query in list) {
                val track = Track(
                    id = query.id,
                    title = query.title,
                    artist = query.artist,
                    album = query.album,
                    durationMs = query.durationMs,
                    artworkUri = query.artworkUri,
                    sourceType = if (query.sourceType == SourceType.LOCAL.prefix) SourceType.LOCAL else SourceType.WEB,
                    uri = query.uri,
                    dateModified = query.dateModified,
                    dateAdded = query.dateAdded,
                    folder = query.folder,
                    genre = query.genre
                )
                val key = TrackKeyNormalizer.titleKey(track.artist, track.title)
                localByKey[key] = TrackStat(
                    track = track,
                    playCount = query.playCount,
                    totalListenTimeMs = query.totalListenedMs,
                    completedCount = query.completedCount,
                    skippedCount = query.skippedCount,
                    lastPlayedAt = query.lastPlayedAt
                )
            }
            val catalogByKey = allTracks.associateBy { TrackKeyNormalizer.titleKey(it.artist, it.title) }
            for (re in remoteEvents.inRange(sinceTimestamp, untilTimestamp)) {
                val key = TrackKeyNormalizer.titleKey(re.artist, re.title)
                if (key.isBlank()) continue
                val existing = localByKey[key]
                val addPlay = if (re.skipped) 0 else 1
                val addCompleted = if (!re.skipped && (re.durationMs <= 0L || re.listenedMs >= (re.durationMs * 0.8).toLong())) 1 else 0
                val addSkipped = if (re.skipped) 1 else 0
                if (existing != null) {
                    localByKey[key] = existing.copy(
                        playCount = existing.playCount + addPlay,
                        totalListenTimeMs = existing.totalListenTimeMs + if (re.skipped) 0L else re.listenedMs,
                        completedCount = existing.completedCount + addCompleted,
                        skippedCount = existing.skippedCount + addSkipped,
                        lastPlayedAt = maxOf(existing.lastPlayedAt, re.timestamp)
                    )
                } else {
                    val matched = catalogByKey[key]?.toDomain() ?: Track(
                        id = "remote:${re.sourceDeviceId}:${re.timestamp}",
                        title = re.title,
                        artist = re.artist,
                        album = re.album,
                        durationMs = re.durationMs,
                        artworkUri = null,
                        sourceType = SourceType.WEB,
                        uri = ""
                    )
                    localByKey[key] = TrackStat(
                        track = matched,
                        playCount = addPlay,
                        totalListenTimeMs = if (re.skipped) 0L else re.listenedMs,
                        completedCount = addCompleted,
                        skippedCount = addSkipped,
                        lastPlayedAt = re.timestamp
                    )
                }
            }
            val comparator = when (sortBy) {
                StatsSortBy.PLAY_COUNT -> compareByDescending<TrackStat> { it.playCount }.thenByDescending { it.totalListenTimeMs }
                StatsSortBy.LISTEN_TIME -> compareByDescending<TrackStat> { it.totalListenTimeMs }.thenByDescending { it.playCount }
            }
            localByKey.values.sortedWith(comparator).take(limit)
        }
    }

    override fun getTrackStat(trackId: String): Flow<TrackStat?> =
        musicDao.getTrackStat(trackId).map { query ->
            query?.let {
                TrackStat(
                    track = Track(
                        id = it.id,
                        title = it.title,
                        artist = it.artist,
                        album = it.album,
                        durationMs = it.durationMs,
                        artworkUri = it.artworkUri,
                        sourceType = if (it.sourceType == SourceType.LOCAL.prefix) SourceType.LOCAL else SourceType.WEB,
                        uri = it.uri,
                        dateModified = it.dateModified,
                        dateAdded = it.dateAdded,
                        folder = it.folder,
                        genre = it.genre
                    ),
                    playCount = it.playCount,
                    totalListenTimeMs = it.totalListenedMs,
                    completedCount = it.completedCount,
                    skippedCount = it.skippedCount,
                    lastPlayedAt = it.lastPlayedAt
                )
            }
        }

    override fun getTopArtists(
        sinceTimestamp: Long,
        limit: Int,
        untilTimestamp: Long,
        sortBy: StatsSortBy
    ): Flow<List<ArtistStat>> {
        val configFlow = combine(
            preferencesManager.splitArtists,
            preferencesManager.artistSeparators,
            preferencesManager.artistNeverSplit
        ) { enabled, raw, neverSplit ->
            if (enabled) {
                ArtistSplitConfig(
                    enabled = true,
                    separators = ArtistSplitter.parseSeparators(raw),
                    neverSplit = neverSplit
                )
            } else {
                ArtistSplitConfig.OFF
            }
        }
        val source = when (sortBy) {
            StatsSortBy.PLAY_COUNT -> if (untilTimestamp == Long.MAX_VALUE) {
                musicDao.getTopArtists(sinceTimestamp, limit * 3)
            } else {
                musicDao.getTopArtistsInRange(sinceTimestamp, untilTimestamp, limit * 3)
            }
            StatsSortBy.LISTEN_TIME -> if (untilTimestamp == Long.MAX_VALUE) {
                musicDao.getTopArtistsByTime(sinceTimestamp, limit * 3)
            } else {
                musicDao.getTopArtistsInRangeByTime(sinceTimestamp, untilTimestamp, limit * 3)
            }
        }
        return combine(source, configFlow, remoteStatsStore.events) { list, config, remoteEvents ->
            data class Acc(
                val name: String,
                var playCount: Int = 0,
                var listenedMs: Long = 0,
                var trackCount: Int = 0
            )
            val byName = LinkedHashMap<String, Acc>()
            for (query in list) {
                val names = if (config.enabled) config.namesOf(query.artist) else listOf(query.artist)
                for (name in names) {
                    val clean = name.trim()
                    if (clean.isBlank()) continue
                    val acc = byName.getOrPut(clean.lowercase()) { Acc(clean) }
                    acc.playCount += query.playCount
                    acc.listenedMs += query.totalListenedMs
                    acc.trackCount += query.trackCount
                }
            }
            for (re in remoteEvents.inRange(sinceTimestamp, untilTimestamp)) {
                val rawArtist = re.artist.trim()
                if (rawArtist.isBlank()) continue
                val names = if (config.enabled) config.namesOf(rawArtist) else listOf(rawArtist)
                val addPlay = if (re.skipped) 0 else 1
                for (name in names) {
                    val clean = name.trim()
                    if (clean.isBlank()) continue
                    val acc = byName.getOrPut(clean.lowercase()) { Acc(clean, trackCount = 1) }
                    acc.playCount += addPlay
                    acc.listenedMs += re.listenedMs
                }
            }
            val comparator = when (sortBy) {
                StatsSortBy.PLAY_COUNT -> compareByDescending<Acc> { it.playCount }.thenByDescending { it.listenedMs }
                StatsSortBy.LISTEN_TIME -> compareByDescending<Acc> { it.listenedMs }.thenByDescending { it.playCount }
            }
            byName.values
                .sortedWith(comparator)
                .take(limit)
                .map {
                    ArtistStat(
                        artist = it.name,
                        playCount = it.playCount,
                        totalListenTimeMs = it.listenedMs,
                        trackCount = it.trackCount.coerceAtLeast(1)
                    )
                }
        }
    }

    override fun getTopAlbums(
        sinceTimestamp: Long,
        limit: Int,
        untilTimestamp: Long,
        sortBy: StatsSortBy
    ): Flow<List<AlbumStat>> {
        val fetchLimit = limit * 2 + 15
        val source = when (sortBy) {
            StatsSortBy.PLAY_COUNT -> if (untilTimestamp == Long.MAX_VALUE) {
                musicDao.getTopAlbums(sinceTimestamp, fetchLimit)
            } else {
                musicDao.getTopAlbumsInRange(sinceTimestamp, untilTimestamp, fetchLimit)
            }
            StatsSortBy.LISTEN_TIME -> if (untilTimestamp == Long.MAX_VALUE) {
                musicDao.getTopAlbumsByTime(sinceTimestamp, fetchLimit)
            } else {
                musicDao.getTopAlbumsInRangeByTime(sinceTimestamp, untilTimestamp, fetchLimit)
            }
        }
        return combine(source, remoteStatsStore.events) { list, remoteEvents ->
            val byAlbum = LinkedHashMap<String, AlbumStat>()
            for (query in list) {
                val key = "${query.album.trim().lowercase()}|${query.artist.trim().lowercase()}"
                byAlbum[key] = AlbumStat(
                    album = query.album,
                    artist = query.artist,
                    artworkUri = query.artworkUri,
                    playCount = query.playCount,
                    totalListenTimeMs = query.totalListenedMs,
                    trackCount = query.trackCount
                )
            }
            for (re in remoteEvents.inRange(sinceTimestamp, untilTimestamp)) {
                val alb = re.album.trim()
                if (alb.isBlank()) continue
                val art = re.artist.trim()
                val key = "${alb.lowercase()}|${art.lowercase()}"
                val prev = byAlbum[key]
                val addPlay = if (re.skipped) 0 else 1
                if (prev != null) {
                    byAlbum[key] = prev.copy(
                        playCount = prev.playCount + addPlay,
                        totalListenTimeMs = prev.totalListenTimeMs + re.listenedMs
                    )
                } else {
                    byAlbum[key] = AlbumStat(
                        album = alb,
                        artist = art,
                        artworkUri = null,
                        playCount = addPlay,
                        totalListenTimeMs = re.listenedMs,
                        trackCount = 1
                    )
                }
            }
            val comparator = when (sortBy) {
                StatsSortBy.PLAY_COUNT -> compareByDescending<AlbumStat> { it.playCount }.thenByDescending { it.totalListenTimeMs }
                StatsSortBy.LISTEN_TIME -> compareByDescending<AlbumStat> { it.totalListenTimeMs }.thenByDescending { it.playCount }
            }
            byAlbum.values.sortedWith(comparator).take(limit)
        }
    }

    override fun getRecentlyPlayedTracks(limit: Int): Flow<List<Track>> {
        return musicDao.getRecentlyPlayedTracks(limit).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getMostPlayedTracks(limit: Int): Flow<List<Track>> {
        return musicDao.getMostPlayedTracks(limit).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    private suspend fun repairMultiLoopPlayEvents() {
        try {
            val tracks = musicDao.getAllTracksOnce().associateBy { it.id }
            val events = musicDao.getAllPlayEventsOnce()
            val newEventsToInsert = mutableListOf<PlayEventEntity>()

            for (event in events) {
                if (event.skipped) continue
                val track = tracks[event.trackId] ?: continue
                val dur = track.durationMs
                if (dur < 20_000L) continue

                // If listenedMs is significantly greater than duration (e.g. >= 1.8 * duration),
                // it accumulated multiple repeat plays into a single event due to the previous repeat bug.
                val playCount = (event.listenedMs / dur).toInt()
                if (playCount > 1) {
                    musicDao.updatePlayEventListenedById(event.id, dur)
                    for (i in 1 until playCount) {
                        val remainingMs = if (i == playCount - 1) {
                            (event.listenedMs - (i * dur)).coerceIn(
                                com.yasinjahantigh.logarhythm.domain.stats.ListenPolicy.playThresholdMs(dur),
                                dur
                            )
                        } else {
                            dur
                        }
                        newEventsToInsert.add(
                            PlayEventEntity(
                                trackId = event.trackId,
                                timestamp = event.timestamp + (i * dur),
                                listenedMs = remainingMs,
                                skipped = false
                            )
                        )
                    }
                }
            }

            if (newEventsToInsert.isNotEmpty()) {
                musicDao.insertPlayEvents(newEventsToInsert)
            }
        } catch (_: Exception) {
            // Defensive: do not fail repo initialization if repair encounters an issue
        }
    }
}
