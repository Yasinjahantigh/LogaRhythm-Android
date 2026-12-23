package com.yasinjahantigh.logarhythm.data.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.yasinjahantigh.logarhythm.domain.model.TrackPlayStat
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun getAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE sourceType = :sourceType")
    suspend fun getTracksBySourceType(sourceType: String): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    fun getTrackById(id: String): Flow<TrackEntity?>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackByIdOnce(id: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIdsOnce(ids: List<String>): List<TrackEntity>

    @Query("""
        SELECT * FROM tracks 
        WHERE title LIKE '%' || :query || '%' 
           OR artist LIKE '%' || :query || '%' 
           OR album LIKE '%' || :query || '%'
           OR genre LIKE '%' || :query || '%'
           OR REPLACE(REPLACE(title, 'ي', 'ی'), 'ك', 'ک') LIKE '%' || :normalizedQuery || '%'
           OR REPLACE(REPLACE(artist, 'ي', 'ی'), 'ك', 'ک') LIKE '%' || :normalizedQuery || '%'
           OR REPLACE(REPLACE(album, 'ي', 'ی'), 'ك', 'ک') LIKE '%' || :normalizedQuery || '%'
           OR REPLACE(REPLACE(genre, 'ي', 'ی'), 'ك', 'ک') LIKE '%' || :normalizedQuery || '%'
        ORDER BY title COLLATE NOCASE ASC
    """)
    fun searchTracks(query: String, normalizedQuery: String): Flow<List<TrackEntity>>

    @Query("""
        SELECT album, COALESCE(NULLIF(albumArtist, ''), artist) AS artist, COUNT(*) AS trackCount, MIN(artworkUri) AS artworkUri
        FROM tracks
        GROUP BY album, COALESCE(NULLIF(albumArtist, ''), artist)
        HAVING album LIKE '%' || :query || '%'
           OR COALESCE(NULLIF(albumArtist, ''), artist) LIKE '%' || :query || '%'
           OR REPLACE(REPLACE(album, 'ي', 'ی'), 'ك', 'ک') LIKE '%' || :normalizedQuery || '%'
           OR REPLACE(REPLACE(COALESCE(NULLIF(albumArtist, ''), artist), 'ي', 'ی'), 'ك', 'ک') LIKE '%' || :normalizedQuery || '%'
        ORDER BY album COLLATE NOCASE ASC
    """)
    fun searchAlbums(query: String, normalizedQuery: String): Flow<List<AlbumQueryResult>>

    @Query("""
        SELECT artist, COUNT(*) AS trackCount, COUNT(DISTINCT album) AS albumCount 
        FROM tracks 
        WHERE artist LIKE '%' || :query || '%'
           OR REPLACE(REPLACE(artist, 'ي', 'ی'), 'ك', 'ک') LIKE '%' || :normalizedQuery || '%'
        GROUP BY artist 
        ORDER BY artist COLLATE NOCASE ASC
    """)
    fun searchArtists(query: String, normalizedQuery: String): Flow<List<ArtistQueryResult>>

    @Query("""
        SELECT genre, COUNT(*) AS trackCount 
        FROM tracks 
        WHERE genre != '' AND (
            genre LIKE '%' || :query || '%'
            OR REPLACE(REPLACE(genre, 'ي', 'ی'), 'ك', 'ک') LIKE '%' || :normalizedQuery || '%'
        )
        GROUP BY genre 
        ORDER BY genre COLLATE NOCASE ASC
    """)
    fun searchGenres(query: String, normalizedQuery: String): Flow<List<GenreQueryResult>>

    @Query("""
        SELECT album, COALESCE(NULLIF(albumArtist, ''), artist) AS artist, COUNT(*) AS trackCount, MIN(artworkUri) AS artworkUri 
        FROM tracks 
        GROUP BY album, COALESCE(NULLIF(albumArtist, ''), artist) 
        ORDER BY album COLLATE NOCASE ASC
    """)
    fun getAllAlbums(): Flow<List<AlbumQueryResult>>

    @Query("""
        SELECT artist, COUNT(*) AS trackCount, COUNT(DISTINCT album) AS albumCount 
        FROM tracks 
        GROUP BY artist 
        ORDER BY artist COLLATE NOCASE ASC
    """)
    fun getAllArtists(): Flow<List<ArtistQueryResult>>

    @Query("""
        SELECT folder, COUNT(*) AS trackCount 
        FROM tracks 
        WHERE folder != '' 
        GROUP BY folder 
        ORDER BY folder COLLATE NOCASE ASC
    """)
    fun getAllFolders(): Flow<List<FolderQueryResult>>

    @Query("SELECT * FROM tracks WHERE album = :album AND COALESCE(NULLIF(albumArtist, ''), artist) = :albumArtist ORDER BY discNumber, CASE WHEN trackNumber > 0 THEN trackNumber ELSE 2147483647 END, title COLLATE NOCASE ASC")
    fun getTracksByAlbum(album: String, albumArtist: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE artist = :artist ORDER BY title COLLATE NOCASE ASC")
    fun getTracksByArtist(artist: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE folder = :folder ORDER BY title COLLATE NOCASE ASC")
    fun getTracksByFolder(folder: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE genre = :genre ORDER BY title COLLATE NOCASE ASC")
    fun getTracksByGenre(genre: String): Flow<List<TrackEntity>>

    @Query("""
        SELECT album, COALESCE(NULLIF(albumArtist, ''), artist) AS artist, COUNT(*) AS trackCount, MIN(artworkUri) AS artworkUri 
        FROM tracks 
        WHERE album = :album AND COALESCE(NULLIF(albumArtist, ''), artist) = :albumArtist
        GROUP BY album, COALESCE(NULLIF(albumArtist, ''), artist) 
        LIMIT 1
    """)
    fun getAlbumByName(album: String, albumArtist: String): Flow<AlbumQueryResult?>

    @Query("""
        SELECT artist, COUNT(*) AS trackCount, COUNT(DISTINCT album) AS albumCount 
        FROM tracks 
        WHERE artist = :artist 
        GROUP BY artist 
        LIMIT 1
    """)
    fun getArtistByName(artist: String): Flow<ArtistQueryResult?>

    @Query("""
        SELECT genre, COUNT(*) AS trackCount 
        FROM tracks 
        WHERE genre = :genre 
        GROUP BY genre 
        LIMIT 1
    """)
    fun getGenreByName(genre: String): Flow<GenreQueryResult?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<TrackEntity>)

    @Update
    suspend fun updateTracks(tracks: List<TrackEntity>)

    @Query(
        "UPDATE tracks SET title = :title, artist = :artist, album = :album, albumArtist = :albumArtist, " +
            "genre = :genre, year = :year, trackNumber = :trackNumber, discNumber = :discNumber, " +
            "composer = :composer, mood = :mood, vibe = :vibe, dateModified = :dateModified WHERE id = :id"
    )
    suspend fun updateTrackMetadata(
        id: String,
        title: String,
        artist: String,
        album: String,
        albumArtist: String,
        genre: String,
        year: Int,
        trackNumber: Int,
        discNumber: Int,
        composer: String,
        mood: String = "",
        vibe: String = "",
        dateModified: Long
    )

    @Query("UPDATE tracks SET mood = :mood, vibe = :vibe, dateModified = :dateModified WHERE id = :id")
    suspend fun updateTrackMoodVibe(id: String, mood: String, vibe: String, dateModified: Long)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteTracksByIds(ids: List<String>)

    /** Apply a completed scan atomically so a database error cannot leave a half-synced library. */
    @Transaction
    suspend fun syncLocalTracks(
        toInsert: List<TrackEntity>,
        toUpdate: List<TrackEntity>,
        toDeleteIds: List<String>
    ) {
        if (toInsert.isNotEmpty()) insertTracks(toInsert)
        if (toUpdate.isNotEmpty()) updateTracks(toUpdate)
        if (toDeleteIds.isNotEmpty()) deleteTracksByIds(toDeleteIds)
    }

    @Query("SELECT * FROM play_events WHERE trackId = :trackId ORDER BY timestamp DESC")
    fun getPlayEventsForTrack(trackId: String): Flow<List<PlayEventEntity>>

    @Query("SELECT * FROM play_events ORDER BY timestamp DESC")
    fun getAllPlayEvents(): Flow<List<PlayEventEntity>>

    @Insert
    suspend fun insertPlayEvent(event: PlayEventEntity)

    /** Replaces the provisional listened time recorded at the play threshold with the final total. */
    @Query("UPDATE play_events SET listenedMs = :listenedMs WHERE trackId = :trackId AND timestamp = :timestamp AND skipped = 0")
    suspend fun updatePlayEventListened(trackId: String, timestamp: Long, listenedMs: Long)

    @Query("UPDATE play_events SET listenedMs = :listenedMs WHERE id = :id")
    suspend fun updatePlayEventListenedById(id: Long, listenedMs: Long)

    @Query("SELECT COALESCE(SUM(listenedMs), 0) FROM play_events")
    fun getTotalListenTimeMs(): Flow<Long>

    @Query("SELECT COALESCE(SUM(listenedMs), 0) FROM play_events WHERE timestamp >= :sinceTimestamp")
    fun getTotalListenTimeMs(sinceTimestamp: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(listenedMs), 0) FROM play_events WHERE timestamp >= :sinceTimestamp AND timestamp <= :untilTimestamp")
    fun getTotalListenTimeMsInRange(sinceTimestamp: Long, untilTimestamp: Long): Flow<Long>

    @Query("SELECT COUNT(*) FROM play_events WHERE timestamp >= :sinceTimestamp AND timestamp <= :untilTimestamp AND skipped = 0")
    fun getCompletedPlayCountInRange(sinceTimestamp: Long, untilTimestamp: Long): Flow<Int>

    @Query("SELECT timestamp FROM play_events WHERE timestamp >= :sinceTimestamp AND timestamp <= :untilTimestamp AND skipped = 0")
    fun getPlayTimestampsInRange(sinceTimestamp: Long, untilTimestamp: Long): Flow<List<Long>>

    /** Completed plays per track; used for library sorting, artist top tracks and smart mixes. */
    @Query("""
        SELECT trackId, COUNT(*) AS playCount, MAX(timestamp) AS lastPlayedAt
        FROM play_events
        WHERE skipped = 0
        GROUP BY trackId
    """)
    fun getPlayStats(): Flow<List<TrackPlayStat>>

    @Query("""
        SELECT t.id, t.title, t.artist, t.album, t.durationMs, t.artworkUri, t.sourceType, t.uri, t.dateModified, t.folder, t.genre, t.dateAdded,
               SUM(CASE WHEN pe.skipped = 0 THEN 1 ELSE 0 END) AS playCount,
               COALESCE(SUM(CASE WHEN pe.skipped = 0 THEN pe.listenedMs ELSE 0 END), 0) AS totalListenedMs,
               SUM(CASE WHEN pe.skipped = 0 AND (t.durationMs <= 0 OR pe.listenedMs >= CAST(t.durationMs * 0.8 AS INTEGER)) THEN 1 ELSE 0 END) AS completedCount,
               SUM(CASE WHEN pe.skipped = 1 THEN 1 ELSE 0 END) AS skippedCount,
               COALESCE(MAX(pe.timestamp), 0) AS lastPlayedAt
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp
        GROUP BY pe.trackId
        HAVING playCount > 0
        ORDER BY playCount DESC, totalListenedMs DESC
        LIMIT :limit
    """)
    fun getTopTracks(sinceTimestamp: Long, limit: Int = 50): Flow<List<TrackStatQueryResult>>

    @Query("""
        SELECT t.id, t.title, t.artist, t.album, t.durationMs, t.artworkUri, t.sourceType, t.uri, t.dateModified, t.folder, t.genre, t.dateAdded,
               SUM(CASE WHEN pe.skipped = 0 THEN 1 ELSE 0 END) AS playCount,
               COALESCE(SUM(CASE WHEN pe.skipped = 0 THEN pe.listenedMs ELSE 0 END), 0) AS totalListenedMs,
               SUM(CASE WHEN pe.skipped = 0 AND (t.durationMs <= 0 OR pe.listenedMs >= CAST(t.durationMs * 0.8 AS INTEGER)) THEN 1 ELSE 0 END) AS completedCount,
               SUM(CASE WHEN pe.skipped = 1 THEN 1 ELSE 0 END) AS skippedCount,
               COALESCE(MAX(pe.timestamp), 0) AS lastPlayedAt
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.timestamp <= :untilTimestamp
        GROUP BY pe.trackId
        HAVING playCount > 0
        ORDER BY playCount DESC, totalListenedMs DESC
        LIMIT :limit
    """)
    fun getTopTracksInRange(sinceTimestamp: Long, untilTimestamp: Long, limit: Int = 50): Flow<List<TrackStatQueryResult>>

    @Query("""
        SELECT t.id, t.title, t.artist, t.album, t.durationMs, t.artworkUri, t.sourceType, t.uri, t.dateModified, t.folder, t.genre, t.dateAdded,
               SUM(CASE WHEN pe.skipped = 0 THEN 1 ELSE 0 END) AS playCount,
               COALESCE(SUM(CASE WHEN pe.skipped = 0 THEN pe.listenedMs ELSE 0 END), 0) AS totalListenedMs,
               SUM(CASE WHEN pe.skipped = 0 AND (t.durationMs <= 0 OR pe.listenedMs >= CAST(t.durationMs * 0.8 AS INTEGER)) THEN 1 ELSE 0 END) AS completedCount,
               SUM(CASE WHEN pe.skipped = 1 THEN 1 ELSE 0 END) AS skippedCount,
               COALESCE(MAX(pe.timestamp), 0) AS lastPlayedAt
        FROM tracks t
        LEFT JOIN play_events pe ON pe.trackId = t.id
        WHERE t.id = :trackId
        GROUP BY t.id
        LIMIT 1
    """)
    fun getTrackStat(trackId: String): Flow<TrackStatQueryResult?>

    @Query("""
        SELECT t.artist,
               COUNT(pe.id) AS playCount,
               COALESCE(SUM(pe.listenedMs), 0) AS totalListenedMs,
               COUNT(DISTINCT t.id) AS trackCount
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.skipped = 0 AND t.artist != ''
        GROUP BY t.artist
        ORDER BY playCount DESC, totalListenedMs DESC
        LIMIT :limit
    """)
    fun getTopArtists(sinceTimestamp: Long, limit: Int = 50): Flow<List<ArtistStatQueryResult>>

    @Query("""
        SELECT t.artist,
               COUNT(pe.id) AS playCount,
               COALESCE(SUM(pe.listenedMs), 0) AS totalListenedMs,
               COUNT(DISTINCT t.id) AS trackCount
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.timestamp <= :untilTimestamp AND pe.skipped = 0 AND t.artist != ''
        GROUP BY t.artist
        ORDER BY playCount DESC, totalListenedMs DESC
        LIMIT :limit
    """)
    fun getTopArtistsInRange(sinceTimestamp: Long, untilTimestamp: Long, limit: Int = 50): Flow<List<ArtistStatQueryResult>>

    @Query("""
        SELECT t.album,
               COALESCE(NULLIF(t.albumArtist, ''), t.artist) AS artist,
               MIN(t.artworkUri) AS artworkUri,
               COUNT(pe.id) AS playCount,
               COALESCE(SUM(pe.listenedMs), 0) AS totalListenedMs,
               COUNT(DISTINCT t.id) AS trackCount
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.skipped = 0 AND t.album != ''
        GROUP BY t.album, COALESCE(NULLIF(t.albumArtist, ''), t.artist)
        ORDER BY playCount DESC, totalListenedMs DESC
        LIMIT :limit
    """)
    fun getTopAlbums(sinceTimestamp: Long, limit: Int = 50): Flow<List<AlbumStatQueryResult>>

    @Query("""
        SELECT t.album,
               COALESCE(NULLIF(t.albumArtist, ''), t.artist) AS artist,
               MIN(t.artworkUri) AS artworkUri,
               COUNT(pe.id) AS playCount,
               COALESCE(SUM(pe.listenedMs), 0) AS totalListenedMs,
               COUNT(DISTINCT t.id) AS trackCount
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.timestamp <= :untilTimestamp AND pe.skipped = 0 AND t.album != ''
        GROUP BY t.album, COALESCE(NULLIF(t.albumArtist, ''), t.artist)
        ORDER BY playCount DESC, totalListenedMs DESC
        LIMIT :limit
    """)
    fun getTopAlbumsInRange(sinceTimestamp: Long, untilTimestamp: Long, limit: Int = 50): Flow<List<AlbumStatQueryResult>>

    @Query("""
        SELECT t.id, t.title, t.artist, t.album, t.durationMs, t.artworkUri, t.sourceType, t.uri, t.dateModified, t.folder, t.genre, t.dateAdded,
               SUM(CASE WHEN pe.skipped = 0 THEN 1 ELSE 0 END) AS playCount,
               COALESCE(SUM(CASE WHEN pe.skipped = 0 THEN pe.listenedMs ELSE 0 END), 0) AS totalListenedMs,
               SUM(CASE WHEN pe.skipped = 0 AND (t.durationMs <= 0 OR pe.listenedMs >= CAST(t.durationMs * 0.8 AS INTEGER)) THEN 1 ELSE 0 END) AS completedCount,
               SUM(CASE WHEN pe.skipped = 1 THEN 1 ELSE 0 END) AS skippedCount,
               COALESCE(MAX(pe.timestamp), 0) AS lastPlayedAt
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp
        GROUP BY pe.trackId
        HAVING playCount > 0
        ORDER BY totalListenedMs DESC, playCount DESC
        LIMIT :limit
    """)
    fun getTopTracksByTime(sinceTimestamp: Long, limit: Int = 50): Flow<List<TrackStatQueryResult>>

    @Query("""
        SELECT t.id, t.title, t.artist, t.album, t.durationMs, t.artworkUri, t.sourceType, t.uri, t.dateModified, t.folder, t.genre, t.dateAdded,
               SUM(CASE WHEN pe.skipped = 0 THEN 1 ELSE 0 END) AS playCount,
               COALESCE(SUM(CASE WHEN pe.skipped = 0 THEN pe.listenedMs ELSE 0 END), 0) AS totalListenedMs,
               SUM(CASE WHEN pe.skipped = 0 AND (t.durationMs <= 0 OR pe.listenedMs >= CAST(t.durationMs * 0.8 AS INTEGER)) THEN 1 ELSE 0 END) AS completedCount,
               SUM(CASE WHEN pe.skipped = 1 THEN 1 ELSE 0 END) AS skippedCount,
               COALESCE(MAX(pe.timestamp), 0) AS lastPlayedAt
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.timestamp <= :untilTimestamp
        GROUP BY pe.trackId
        HAVING playCount > 0
        ORDER BY totalListenedMs DESC, playCount DESC
        LIMIT :limit
    """)
    fun getTopTracksInRangeByTime(sinceTimestamp: Long, untilTimestamp: Long, limit: Int = 50): Flow<List<TrackStatQueryResult>>

    @Query("""
        SELECT t.artist,
               COUNT(pe.id) AS playCount,
               COALESCE(SUM(pe.listenedMs), 0) AS totalListenedMs,
               COUNT(DISTINCT t.id) AS trackCount
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.skipped = 0 AND t.artist != ''
        GROUP BY t.artist
        ORDER BY totalListenedMs DESC, playCount DESC
        LIMIT :limit
    """)
    fun getTopArtistsByTime(sinceTimestamp: Long, limit: Int = 50): Flow<List<ArtistStatQueryResult>>

    @Query("""
        SELECT t.artist,
               COUNT(pe.id) AS playCount,
               COALESCE(SUM(pe.listenedMs), 0) AS totalListenedMs,
               COUNT(DISTINCT t.id) AS trackCount
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.timestamp <= :untilTimestamp AND pe.skipped = 0 AND t.artist != ''
        GROUP BY t.artist
        ORDER BY totalListenedMs DESC, playCount DESC
        LIMIT :limit
    """)
    fun getTopArtistsInRangeByTime(sinceTimestamp: Long, untilTimestamp: Long, limit: Int = 50): Flow<List<ArtistStatQueryResult>>

    @Query("""
        SELECT t.album,
               COALESCE(NULLIF(t.albumArtist, ''), t.artist) AS artist,
               MIN(t.artworkUri) AS artworkUri,
               COUNT(pe.id) AS playCount,
               COALESCE(SUM(pe.listenedMs), 0) AS totalListenedMs,
               COUNT(DISTINCT t.id) AS trackCount
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.skipped = 0 AND t.album != ''
        GROUP BY t.album, COALESCE(NULLIF(t.albumArtist, ''), t.artist)
        ORDER BY totalListenedMs DESC, playCount DESC
        LIMIT :limit
    """)
    fun getTopAlbumsByTime(sinceTimestamp: Long, limit: Int = 50): Flow<List<AlbumStatQueryResult>>

    @Query("""
        SELECT t.album,
               COALESCE(NULLIF(t.albumArtist, ''), t.artist) AS artist,
               MIN(t.artworkUri) AS artworkUri,
               COUNT(pe.id) AS playCount,
               COALESCE(SUM(pe.listenedMs), 0) AS totalListenedMs,
               COUNT(DISTINCT t.id) AS trackCount
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.timestamp <= :untilTimestamp AND pe.skipped = 0 AND t.album != ''
        GROUP BY t.album, COALESCE(NULLIF(t.albumArtist, ''), t.artist)
        ORDER BY totalListenedMs DESC, playCount DESC
        LIMIT :limit
    """)
    fun getTopAlbumsInRangeByTime(sinceTimestamp: Long, untilTimestamp: Long, limit: Int = 50): Flow<List<AlbumStatQueryResult>>

    @Query("""
        SELECT t.*
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.skipped = 0
        GROUP BY pe.trackId
        ORDER BY MAX(pe.timestamp) DESC
        LIMIT :limit
    """)
    fun getRecentlyPlayedTracks(limit: Int = 20): Flow<List<TrackEntity>>

    @Query("""
        SELECT t.*
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.skipped = 0
        GROUP BY pe.trackId
        ORDER BY COUNT(pe.id) DESC, SUM(pe.listenedMs) DESC
        LIMIT :limit
    """)
    fun getMostPlayedTracks(limit: Int = 20): Flow<List<TrackEntity>>

    // ---- one-shot reads used by backup/restore, duplicates and playback helpers ----

    @Query("SELECT * FROM tracks")
    suspend fun getAllTracksOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks ORDER BY dateAdded DESC, title COLLATE NOCASE ASC LIMIT :limit")
    suspend fun getNewestTracksOnce(limit: Int): List<TrackEntity>

    @Query("SELECT * FROM play_events")
    suspend fun getAllPlayEventsOnce(): List<PlayEventEntity>

    @Insert
    suspend fun insertPlayEvents(events: List<PlayEventEntity>)

    @Query("SELECT * FROM resume_positions")
    suspend fun getAllResumePositionsOnce(): List<ResumePositionEntity>

    @Query("SELECT * FROM resume_positions WHERE trackId = :trackId")
    suspend fun getResumePosition(trackId: String): ResumePositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResumePosition(entity: ResumePositionEntity)

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun countTracks(): Int

    @Query("DELETE FROM resume_positions WHERE trackId = :trackId")
    suspend fun clearResumePosition(trackId: String)

    // ---- Nowruz / Yearly Wrapped (read-only queries, zero schema migration) ----

    data class WrappedEventRow(
        val trackId: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val artworkUri: String?,
        val uri: String,
        val timestamp: Long,
        val listenedMs: Long,
        val skipped: Boolean
    )

    data class ArtistFirstPlayRow(
        val artist: String,
        val firstTs: Long
    )

    @Query("""
        SELECT t.id AS trackId,
               t.title,
               t.artist,
               t.album,
               t.durationMs,
               t.artworkUri,
               t.uri,
               pe.timestamp,
               pe.listenedMs,
               pe.skipped
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp >= :sinceTimestamp AND pe.timestamp < :untilTimestamp
        ORDER BY pe.timestamp ASC
    """)
    suspend fun getWrappedEventsInRange(sinceTimestamp: Long, untilTimestamp: Long): List<WrappedEventRow>

    @Query("""
        SELECT t.artist AS artist, MIN(pe.timestamp) AS firstTs
        FROM play_events pe
        INNER JOIN tracks t ON pe.trackId = t.id
        WHERE pe.timestamp < :untilTimestamp AND pe.skipped = 0 AND t.artist != ''
        GROUP BY t.artist
    """)
    suspend fun getArtistFirstPlayed(untilTimestamp: Long): List<ArtistFirstPlayRow>

    @Query("SELECT timestamp FROM play_events WHERE skipped = 0")
    suspend fun getAllPlayTimestamps(): List<Long>
}
