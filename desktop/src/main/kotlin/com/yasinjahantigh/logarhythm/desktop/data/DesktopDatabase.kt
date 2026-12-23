package com.yasinjahantigh.logarhythm.desktop.data

import com.yasinjahantigh.logarhythm.domain.lyrics.LrcParser
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadQuality
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.DownloadStatus
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.playback.PlayEndReason
import com.yasinjahantigh.logarhythm.domain.playback.PlaySession
import com.yasinjahantigh.logarhythm.domain.playback.PlaySource
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.model.TrackPlayStat
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckOutcome
import com.yasinjahantigh.logarhythm.domain.sync.SyncIncrementalPullResponse
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlayEventDto
import com.yasinjahantigh.logarhythm.domain.sync.SyncTombstone
import com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.Closeable
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Statement

data class ScannedTrackRecord(
    val track: Track,
    val embeddedLyrics: String? = null,
    val isDownloaded: Boolean = false
)

data class DesktopSyncEntityMetadata(
    val entityId: String,
    val revision: Long? = null,
    val cursor: Long? = null
)

class DesktopDatabase(paths: DesktopPaths) : Closeable {

    private val lock = Any()
    private val connection: Connection

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _playlistTracks = MutableStateFlow<Map<Long, List<Track>>>(emptyMap())
    val playlistTracks: StateFlow<Map<Long, List<Track>>> = _playlistTracks.asStateFlow()

    private val _playStats = MutableStateFlow<Map<String, TrackPlayStat>>(emptyMap())
    val playStats: StateFlow<Map<String, TrackPlayStat>> = _playStats.asStateFlow()

    private val _playEvents = MutableStateFlow<List<PlayEvent>>(emptyList())
    val playEvents: StateFlow<List<PlayEvent>> = _playEvents.asStateFlow()

    private val _lyricsTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val lyricsTrackIds: StateFlow<Set<String>> = _lyricsTrackIds.asStateFlow()

    private val _downloadedUris = MutableStateFlow<Set<String>>(emptySet())
    val downloadedUris: StateFlow<Set<String>> = _downloadedUris.asStateFlow()

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    private val _syncedRemotePlayEvents = MutableStateFlow<List<SyncPlayEventDto>>(emptyList())
    val syncedRemotePlayEvents: StateFlow<List<SyncPlayEventDto>> = _syncedRemotePlayEvents.asStateFlow()

    init {
        paths.dataDir.mkdirs()
        connection = DriverManager.getConnection("jdbc:sqlite:${paths.dbFile.absolutePath}")
        synchronized(lock) {
            connection.createStatement().use { st ->
                st.execute("PRAGMA journal_mode=WAL;")
                st.execute("PRAGMA foreign_keys=ON;")
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS tracks (
                        id TEXT PRIMARY KEY,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        album_artist TEXT NOT NULL DEFAULT '',
                        genre TEXT NOT NULL DEFAULT '',
                        duration_ms INTEGER NOT NULL DEFAULT 0,
                        file_path TEXT NOT NULL UNIQUE,
                        uri TEXT NOT NULL,
                        artwork_uri TEXT,
                        folder TEXT NOT NULL DEFAULT '',
                        date_added INTEGER NOT NULL DEFAULT 0,
                        date_modified INTEGER NOT NULL DEFAULT 0,
                        year INTEGER NOT NULL DEFAULT 0,
                        track_number INTEGER NOT NULL DEFAULT 0,
                        disc_number INTEGER NOT NULL DEFAULT 0,
                        composer TEXT NOT NULL DEFAULT '',
                        mood TEXT NOT NULL DEFAULT '',
                        vibe TEXT NOT NULL DEFAULT '',
                        is_downloaded INTEGER NOT NULL DEFAULT 0
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS favorites (
                        track_id TEXT PRIMARY KEY,
                        created_at INTEGER NOT NULL
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS playlists (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL UNIQUE,
                        created_at INTEGER NOT NULL
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_tracks (
                        playlist_id INTEGER NOT NULL,
                        track_id TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        PRIMARY KEY (playlist_id, track_id),
                        FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS play_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        track_id TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        listened_ms INTEGER NOT NULL,
                        skipped INTEGER NOT NULL DEFAULT 0
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS play_sessions (
                        event_id TEXT PRIMARY KEY,
                        revision INTEGER NOT NULL DEFAULT 1,
                        track_id TEXT NOT NULL,
                        track_key TEXT NOT NULL DEFAULT '',
                        title TEXT NOT NULL DEFAULT '',
                        artist TEXT NOT NULL DEFAULT '',
                        album TEXT NOT NULL DEFAULT '',
                        duration_ms INTEGER NOT NULL DEFAULT 0,
                        started_at_ms INTEGER NOT NULL,
                        updated_at_ms INTEGER NOT NULL,
                        active_play_ms INTEGER NOT NULL DEFAULT 0,
                        completed INTEGER NOT NULL DEFAULT 0,
                        end_reason TEXT NOT NULL DEFAULT 'unknown',
                        source TEXT NOT NULL DEFAULT 'unknown',
                        recommendation_id TEXT,
                        is_local_origin INTEGER NOT NULL DEFAULT 1,
                        uploaded_at_ms INTEGER NOT NULL DEFAULT 0
                    );
                    """.trimIndent()
                )
                st.execute(
                    "CREATE INDEX IF NOT EXISTS idx_play_sessions_pending ON play_sessions(uploaded_at_ms, started_at_ms)"
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS lyrics_cache (
                        track_id TEXT PRIMARY KEY,
                        lrc_text TEXT,
                        plain_text TEXT,
                        source TEXT,
                        offset_ms INTEGER NOT NULL DEFAULT 0,
                        updated_at INTEGER NOT NULL
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS synced_play_events (
                        event_key TEXT PRIMARY KEY,
                        source_device_id TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL DEFAULT '',
                        duration_ms INTEGER NOT NULL DEFAULT 0,
                        timestamp INTEGER NOT NULL,
                        listened_ms INTEGER NOT NULL,
                        skipped INTEGER NOT NULL DEFAULT 0
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS download_history (
                        id TEXT PRIMARY KEY,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        album_artist TEXT NOT NULL DEFAULT '',
                        track_number INTEGER NOT NULL DEFAULT 0,
                        duration_ms INTEGER NOT NULL DEFAULT 0,
                        source TEXT NOT NULL,
                        source_url TEXT NOT NULL,
                        video_id TEXT NOT NULL,
                        status TEXT NOT NULL,
                        progress INTEGER NOT NULL DEFAULT 0,
                        eta_seconds INTEGER NOT NULL DEFAULT 0,
                        artwork_url TEXT,
                        file_path TEXT,
                        file_size_bytes INTEGER NOT NULL DEFAULT 0,
                        error_kind TEXT,
                        error_message TEXT,
                        status_detail TEXT,
                        used_fallback INTEGER NOT NULL DEFAULT 0,
                        created_at INTEGER NOT NULL,
                        updated_at INTEGER NOT NULL
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS sync_entity_metadata (
                        entity_type TEXT NOT NULL,
                        local_id TEXT NOT NULL,
                        entity_id TEXT NOT NULL,
                        revision INTEGER,
                        cursor INTEGER,
                        PRIMARY KEY (entity_type, local_id)
                    );
                    """.trimIndent()
                )
                st.execute(
                    "CREATE INDEX IF NOT EXISTS idx_sync_entity_metadata_entity ON sync_entity_metadata(entity_type, entity_id)"
                )
                st.execute(
                    "CREATE INDEX IF NOT EXISTS idx_play_events_timestamp ON play_events(timestamp DESC)"
                )
                st.execute(
                    "CREATE INDEX IF NOT EXISTS idx_play_events_track_id ON play_events(track_id)"
                )
                st.execute(
                    "CREATE INDEX IF NOT EXISTS idx_playlist_tracks_playlist_id ON playlist_tracks(playlist_id, position)"
                )
                st.execute(
                    "CREATE INDEX IF NOT EXISTS idx_download_history_created_at ON download_history(created_at DESC)"
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS sync_cursors (
                        room_id TEXT NOT NULL,
                        device_id TEXT NOT NULL,
                        cursor INTEGER NOT NULL,
                        PRIMARY KEY (room_id, device_id)
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS sync_command_receipts (
                        room_id TEXT NOT NULL,
                        device_id TEXT NOT NULL,
                        command_id TEXT NOT NULL,
                        outcome TEXT NOT NULL,
                        recorded_at_ms INTEGER NOT NULL,
                        PRIMARY KEY (room_id, device_id, command_id)
                    );
                    """.trimIndent()
                )
            }
            listOf(
                "ALTER TABLE tracks ADD COLUMN mood TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE tracks ADD COLUMN vibe TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE play_events ADD COLUMN title TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE play_events ADD COLUMN artist TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE play_events ADD COLUMN album TEXT NOT NULL DEFAULT ''",
                "ALTER TABLE play_events ADD COLUMN duration_ms INTEGER NOT NULL DEFAULT 0"
            ).forEach { ddl ->
                connection.createStatement().use { st -> runCatching { st.execute(ddl) } }
            }
            refreshAllLocked()
        }
    }

    fun replaceScannedTracks(
        records: List<ScannedTrackRecord>,
        preserveExistingUnderRoots: Set<String> = emptySet()
    ) {
        synchronized(lock) {
            val prevAutoCommit = connection.autoCommit
            connection.autoCommit = false
            try {
                val preservedRecords = _tracks.value
                    .filter { track -> preserveExistingUnderRoots.any { root -> isUnderPath(track.filePath, root) } }
                    .map { track ->
                        ScannedTrackRecord(
                            track = track,
                            isDownloaded = track.uri in _downloadedUris.value
                        )
                    }
                val recordsByPath = LinkedHashMap<String, ScannedTrackRecord>()
                (records + preservedRecords).forEach { record ->
                    recordsByPath.putIfAbsent(record.track.filePath, record)
                }
                val recordsToWrite = recordsByPath.values.toList()
                val existingDownloaded = HashSet<String>()
                connection.createStatement().use { st ->
                    st.executeQuery("SELECT file_path FROM tracks WHERE is_downloaded = 1").use { rs ->
                        while (rs.next()) existingDownloaded += rs.getString(1)
                    }
                    st.execute("DELETE FROM tracks")
                }

                connection.prepareStatement(
                    """
                    INSERT OR REPLACE INTO tracks (
                        id, title, artist, album, album_artist, genre, duration_ms,
                        file_path, uri, artwork_uri, folder, date_added, date_modified,
                        year, track_number, disc_number, composer, mood, vibe, is_downloaded
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent()
                ).use { ps ->
                    for (rec in recordsToWrite) {
                        val t = rec.track
                        ps.setString(1, t.id)
                        ps.setString(2, t.title)
                        ps.setString(3, t.artist)
                        ps.setString(4, t.album)
                        ps.setString(5, t.albumArtist)
                        ps.setString(6, t.genre)
                        ps.setLong(7, t.durationMs)
                        ps.setString(8, t.filePath)
                        ps.setString(9, t.uri)
                        ps.setString(10, t.artworkUri)
                        ps.setString(11, t.folder)
                        ps.setLong(12, t.dateAdded)
                        ps.setLong(13, t.dateModified)
                        ps.setInt(14, t.year)
                        ps.setInt(15, t.trackNumber)
                        ps.setInt(16, t.discNumber)
                        ps.setString(17, t.composer)
                        ps.setString(18, t.mood)
                        ps.setString(19, t.vibe)
                        ps.setInt(20, if (rec.isDownloaded || t.filePath in existingDownloaded) 1 else 0)
                        ps.addBatch()
                    }
                    ps.executeBatch()
                }

                // Seed lyrics_cache from embedded/sidecar lyrics if no user-cached entry exists
                val now = System.currentTimeMillis()
                connection.prepareStatement(
                    """
                    INSERT OR IGNORE INTO lyrics_cache (track_id, lrc_text, plain_text, source, offset_ms, updated_at)
                    VALUES (?, ?, ?, ?, 0, ?)
                    """.trimIndent()
                ).use { ps ->
                    var added = 0
                    for (rec in recordsToWrite) {
                        val raw = rec.embeddedLyrics?.takeIf { it.isNotBlank() } ?: continue
                        val parsed = LrcParser.parse(raw)
                        if (parsed.isEmpty) continue
                        ps.setString(1, rec.track.id)
                        ps.setString(2, if (parsed.isSynced) raw else null)
                        ps.setString(3, parsed.plainText ?: if (!parsed.isSynced) raw else null)
                        ps.setString(4, "embedded")
                        ps.setLong(5, now)
                        ps.addBatch()
                        added++
                    }
                    if (added > 0) ps.executeBatch()
                }

                connection.commit()
            } catch (t: Throwable) {
                runCatching { connection.rollback() }
                throw t
            } finally {
                connection.autoCommit = prevAutoCommit
            }
            refreshAllLocked()
        }
    }

    private fun isUnderPath(candidate: String, root: String): Boolean {
        val normalizedCandidate = runCatching { File(candidate).canonicalPath }.getOrElse { File(candidate).absolutePath }
        val normalizedRoot = runCatching { File(root).canonicalPath }.getOrElse { File(root).absolutePath }
        return normalizedCandidate.equals(normalizedRoot, ignoreCase = DesktopPaths.isWindows()) ||
            normalizedCandidate.startsWith(
                normalizedRoot.trimEnd(File.separatorChar) + File.separator,
                ignoreCase = DesktopPaths.isWindows()
            )
    }

    fun upsertTrack(record: ScannedTrackRecord) {
        synchronized(lock) {
            val t = record.track
            connection.prepareStatement(
                """
                INSERT OR REPLACE INTO tracks (
                    id, title, artist, album, album_artist, genre, duration_ms,
                    file_path, uri, artwork_uri, folder, date_added, date_modified,
                    year, track_number, disc_number, composer, mood, vibe, is_downloaded
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, t.id)
                ps.setString(2, t.title)
                ps.setString(3, t.artist)
                ps.setString(4, t.album)
                ps.setString(5, t.albumArtist)
                ps.setString(6, t.genre)
                ps.setLong(7, t.durationMs)
                ps.setString(8, t.filePath)
                ps.setString(9, t.uri)
                ps.setString(10, t.artworkUri)
                ps.setString(11, t.folder)
                ps.setLong(12, t.dateAdded)
                ps.setLong(13, t.dateModified)
                ps.setInt(14, t.year)
                ps.setInt(15, t.trackNumber)
                ps.setInt(16, t.discNumber)
                ps.setString(17, t.composer)
                ps.setString(18, t.mood)
                ps.setString(19, t.vibe)
                ps.setInt(20, if (record.isDownloaded) 1 else 0)
                ps.executeUpdate()
            }
            val hasEmbeddedLyrics = !record.embeddedLyrics.isNullOrBlank()
            record.embeddedLyrics?.takeIf { it.isNotBlank() }?.let { raw ->
                val parsed = LrcParser.parse(raw)
                if (!parsed.isEmpty) {
                    connection.prepareStatement(
                        """
                        INSERT OR IGNORE INTO lyrics_cache (track_id, lrc_text, plain_text, source, offset_ms, updated_at)
                        VALUES (?, ?, ?, ?, 0, ?)
                        """.trimIndent()
                    ).use { ps ->
                        ps.setString(1, t.id)
                        ps.setString(2, if (parsed.isSynced) raw else null)
                        ps.setString(3, parsed.plainText ?: if (!parsed.isSynced) raw else null)
                        ps.setString(4, "embedded")
                        ps.setLong(5, System.currentTimeMillis())
                        ps.executeUpdate()
                    }
                }
            }
            refreshTracksLocked()
            if (hasEmbeddedLyrics) refreshLyricsIdsLocked()
        }
    }

    fun updateTrackMoodVibe(trackId: String, mood: String, vibe: String, dateModified: Long) {
        synchronized(lock) {
            connection.prepareStatement(
                "UPDATE tracks SET mood = ?, vibe = ?, date_modified = ? WHERE id = ?"
            ).use { ps ->
                ps.setString(1, mood)
                ps.setString(2, vibe)
                ps.setLong(3, dateModified)
                ps.setString(4, trackId)
                ps.executeUpdate()
            }
            refreshTracksLocked()
            refreshPlaylistsLocked()
        }
    }

    fun toggleFavorite(trackId: String): Boolean {
        synchronized(lock) {
            val exists = connection.prepareStatement("SELECT 1 FROM favorites WHERE track_id = ?").use { ps ->
                ps.setString(1, trackId)
                ps.executeQuery().use { it.next() }
            }
            if (exists) {
                connection.prepareStatement("DELETE FROM favorites WHERE track_id = ?").use { ps ->
                    ps.setString(1, trackId)
                    ps.executeUpdate()
                }
            } else {
                connection.prepareStatement("INSERT OR REPLACE INTO favorites (track_id, created_at) VALUES (?, ?)").use { ps ->
                    ps.setString(1, trackId)
                    ps.setLong(2, System.currentTimeMillis())
                    ps.executeUpdate()
                }
            }
            refreshFavoritesLocked()
            return !exists
        }
    }

    fun setFavorite(trackId: String, favorite: Boolean) {
        synchronized(lock) {
            if (favorite) {
                connection.prepareStatement("INSERT OR IGNORE INTO favorites (track_id, created_at) VALUES (?, ?)").use { ps ->
                    ps.setString(1, trackId)
                    ps.setLong(2, System.currentTimeMillis())
                    ps.executeUpdate()
                }
            } else {
                connection.prepareStatement("DELETE FROM favorites WHERE track_id = ?").use { ps ->
                    ps.setString(1, trackId)
                    ps.executeUpdate()
                }
            }
            refreshFavoritesLocked()
        }
    }

    fun trackSyncMetadata(trackId: String): DesktopSyncEntityMetadata? =
        syncEntityMetadata(SYNC_TRACK_TYPE, trackId)

    fun playlistSyncMetadata(playlistId: Long): DesktopSyncEntityMetadata? =
        syncEntityMetadata(SYNC_PLAYLIST_TYPE, playlistId.toString())

    fun setTrackSyncMetadata(trackId: String, metadata: DesktopSyncEntityMetadata) =
        setSyncEntityMetadata(SYNC_TRACK_TYPE, trackId, metadata)

    fun setPlaylistSyncMetadata(playlistId: Long, metadata: DesktopSyncEntityMetadata) =
        setSyncEntityMetadata(SYNC_PLAYLIST_TYPE, playlistId.toString(), metadata)

    fun trackSyncEntityIds(): Map<String, String> = synchronized(lock) {
        val result = LinkedHashMap<String, String>()
        connection.prepareStatement(
            "SELECT local_id, entity_id FROM sync_entity_metadata WHERE entity_type = ? ORDER BY local_id"
        ).use { ps ->
            ps.setString(1, SYNC_TRACK_TYPE)
            ps.executeQuery().use { rs ->
                while (rs.next()) result[rs.getString("local_id")] = rs.getString("entity_id")
            }
        }
        result
    }

    fun findTrackIdBySyncEntityId(entityId: String): String? =
        findLocalIdBySyncEntityId(SYNC_TRACK_TYPE, entityId)

    fun findPlaylistIdBySyncEntityId(entityId: String): Long? =
        findLocalIdBySyncEntityId(SYNC_PLAYLIST_TYPE, entityId)?.toLongOrNull()

    fun syncCursor(roomId: String, deviceId: String): Long = synchronized(lock) {
        connection.prepareStatement(
            "SELECT cursor FROM sync_cursors WHERE room_id = ? AND device_id = ?"
        ).use { ps ->
            ps.setString(1, roomId)
            ps.setString(2, deviceId)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 0L }
        }
    }

    fun applySyncDeltaAndAdvanceCursor(
        roomId: String,
        deviceId: String,
        delta: SyncIncrementalPullResponse,
        fullSnapshotTrackEntityIds: Set<String>? = null,
        fullSnapshotPlaylistEntityIds: Set<String>? = null,
        fullSnapshotFavoriteEntityIds: Set<String>? = null
    ) {
        require(roomId.isNotBlank())
        require(deviceId.isNotBlank())
        require(delta.nextCursor in 0..com.yasinjahantigh.logarhythm.domain.sync.SyncProtocol.MAX_SAFE_INTEGER)
        synchronized(lock) {
            val previousAutoCommit = connection.autoCommit
            connection.autoCommit = false
            try {
                val currentCursor = querySyncCursorLocked(roomId, deviceId)
                require(delta.nextCursor >= currentCursor) {
                    "Sync cursor cannot move backwards from $currentCursor to ${delta.nextCursor}."
                }
                for (tombstone in delta.tombstones) {
                    require(tombstone.cursor <= delta.nextCursor) {
                        "Tombstone cursor ${tombstone.cursor} is beyond next cursor ${delta.nextCursor}."
                    }
                    if (tombstone.cursor <= currentCursor) continue
                    applyTombstoneLocked(tombstone)
                }

                if (delta.fullSnapshotRequired) {
                    fullSnapshotTrackEntityIds?.let(::removeTracksOutsideSnapshotLocked)
                    fullSnapshotPlaylistEntityIds?.let(::removePlaylistsOutsideSnapshotLocked)
                    fullSnapshotFavoriteEntityIds?.let(::replaceSnapshotFavoritesLocked)
                }

                connection.prepareStatement(
                    """
                    INSERT INTO sync_cursors (room_id, device_id, cursor) VALUES (?, ?, ?)
                    ON CONFLICT(room_id, device_id) DO UPDATE SET cursor = excluded.cursor
                    """.trimIndent()
                ).use { ps ->
                    ps.setString(1, roomId)
                    ps.setString(2, deviceId)
                    ps.setLong(3, delta.nextCursor)
                    ps.executeUpdate()
                }
                connection.commit()
            } catch (error: Throwable) {
                runCatching { connection.rollback() }
                throw error
            } finally {
                connection.autoCommit = previousAutoCommit
            }
            refreshAllLocked()
        }
    }

    private fun querySyncCursorLocked(roomId: String, deviceId: String): Long =
        connection.prepareStatement(
            "SELECT cursor FROM sync_cursors WHERE room_id = ? AND device_id = ?"
        ).use { ps ->
            ps.setString(1, roomId)
            ps.setString(2, deviceId)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 0L }
        }

    private fun applyTombstoneLocked(tombstone: SyncTombstone) {
        require(tombstone.entityId.isNotBlank())
        require(tombstone.cursor >= 0L)
        when (tombstone.entityType.lowercase()) {
            SYNC_TRACK_TYPE -> {
                val localIds = localIdsForEntityLocked(SYNC_TRACK_TYPE, tombstone.entityId)
                localIds.forEach(::deleteTrackLocalIdLocked)
            }
            SYNC_PLAYLIST_TYPE -> {
                val localIds = localIdsForEntityLocked(SYNC_PLAYLIST_TYPE, tombstone.entityId)
                localIds.mapNotNull { it.toLongOrNull() }.forEach { localId ->
                    connection.prepareStatement("DELETE FROM playlists WHERE id = ?").use { ps ->
                        ps.setLong(1, localId)
                        ps.executeUpdate()
                    }
                }
                deleteSyncEntityMetadataLocked(SYNC_PLAYLIST_TYPE, tombstone.entityId)
            }
            "favorite" -> throw IllegalArgumentException("Favorite tombstones are invalid; favorites use versioned state.")
            else -> throw IllegalArgumentException("Unsupported sync tombstone type: ${tombstone.entityType}")
        }
    }

    private fun localIdsForEntityLocked(entityType: String, entityId: String): List<String> =
        connection.prepareStatement(
            "SELECT local_id FROM sync_entity_metadata WHERE entity_type = ? AND entity_id = ?"
        ).use { ps ->
            ps.setString(1, entityType)
            ps.setString(2, entityId)
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }

    private fun deleteTrackLocalIdLocked(trackId: String) {
        listOf(
            "DELETE FROM playlist_tracks WHERE track_id = ?",
            "DELETE FROM favorites WHERE track_id = ?",
            "DELETE FROM lyrics_cache WHERE track_id = ?",
            "DELETE FROM play_events WHERE track_id = ?",
            "DELETE FROM play_sessions WHERE track_id = ?",
            "DELETE FROM tracks WHERE id = ?"
        ).forEach { sql ->
            connection.prepareStatement(sql).use { ps ->
                ps.setString(1, trackId)
                ps.executeUpdate()
            }
        }
        connection.prepareStatement(
            "DELETE FROM sync_entity_metadata WHERE entity_type = ? AND local_id = ?"
        ).use { ps ->
            ps.setString(1, SYNC_TRACK_TYPE)
            ps.setString(2, trackId)
            ps.executeUpdate()
        }
    }

    private fun deleteSyncEntityMetadataLocked(entityType: String, entityId: String) {
        connection.prepareStatement(
            "DELETE FROM sync_entity_metadata WHERE entity_type = ? AND entity_id = ?"
        ).use { ps ->
            ps.setString(1, entityType)
            ps.setString(2, entityId)
            ps.executeUpdate()
        }
    }

    private fun removeTracksOutsideSnapshotLocked(snapshotEntityIds: Set<String>) {
        val mapped = connection.prepareStatement(
            "SELECT local_id, entity_id FROM sync_entity_metadata WHERE entity_type = ?"
        ).use { ps ->
            ps.setString(1, SYNC_TRACK_TYPE)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getString("local_id") to rs.getString("entity_id")) }
            }
        }
        mapped.filterNot { (_, entityId) -> entityId in snapshotEntityIds }
            .forEach { (localId, _) -> deleteTrackLocalIdLocked(localId) }
    }

    private fun removePlaylistsOutsideSnapshotLocked(snapshotEntityIds: Set<String>) {
        val mapped = connection.prepareStatement(
            "SELECT local_id, entity_id FROM sync_entity_metadata WHERE entity_type = ?"
        ).use { ps ->
            ps.setString(1, SYNC_PLAYLIST_TYPE)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getString("local_id") to rs.getString("entity_id")) }
            }
        }
        mapped.filterNot { (_, entityId) -> entityId in snapshotEntityIds }.forEach { (localId, _) ->
            localId.toLongOrNull()?.let { playlistId ->
                connection.prepareStatement("DELETE FROM playlists WHERE id = ?").use { ps ->
                    ps.setLong(1, playlistId)
                    ps.executeUpdate()
                }
            }
            connection.prepareStatement(
                "DELETE FROM sync_entity_metadata WHERE entity_type = ? AND local_id = ?"
            ).use { ps ->
                ps.setString(1, SYNC_PLAYLIST_TYPE)
                ps.setString(2, localId)
                ps.executeUpdate()
            }
        }
    }

    private fun replaceSnapshotFavoritesLocked(favoriteEntityIds: Set<String>) {
        val localTracks = connection.prepareStatement(
            "SELECT local_id, entity_id FROM sync_entity_metadata WHERE entity_type = ?"
        ).use { ps ->
            ps.setString(1, SYNC_TRACK_TYPE)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getString("local_id") to rs.getString("entity_id")) }
            }
        }
        for ((localId, entityId) in localTracks) {
            if (entityId in favoriteEntityIds) {
                connection.prepareStatement(
                    "INSERT OR IGNORE INTO favorites (track_id, created_at) VALUES (?, ?)"
                ).use { ps ->
                    ps.setString(1, localId)
                    ps.setLong(2, System.currentTimeMillis())
                    ps.executeUpdate()
                }
            } else {
                connection.prepareStatement("DELETE FROM favorites WHERE track_id = ?").use { ps ->
                    ps.setString(1, localId)
                    ps.executeUpdate()
                }
            }
        }
    }

    fun syncCommandReceipt(
        roomId: String,
        deviceId: String,
        commandId: String
    ): SyncCommandAckOutcome? = synchronized(lock) {
        connection.prepareStatement(
            """
            SELECT outcome FROM sync_command_receipts
            WHERE room_id = ? AND device_id = ? AND command_id = ?
            """.trimIndent()
        ).use { ps ->
            ps.setString(1, roomId)
            ps.setString(2, deviceId)
            ps.setString(3, commandId)
            ps.executeQuery().use { rs ->
                if (!rs.next()) return@synchronized null
                SyncCommandAckOutcome.fromWire(rs.getString("outcome"))
            }
        }
    }

    fun storeSyncCommandReceipt(
        roomId: String,
        deviceId: String,
        commandId: String,
        outcome: SyncCommandAckOutcome
    ) {
        require(roomId.isNotBlank())
        require(deviceId.isNotBlank())
        require(commandId.isNotBlank())
        synchronized(lock) {
            connection.prepareStatement(
                """
                INSERT OR IGNORE INTO sync_command_receipts
                    (room_id, device_id, command_id, outcome, recorded_at_ms)
                VALUES (?, ?, ?, ?, ?)
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, roomId)
                ps.setString(2, deviceId)
                ps.setString(3, commandId)
                ps.setString(4, outcome.wireValue)
                ps.setLong(5, System.currentTimeMillis())
                ps.executeUpdate()
            }
        }
    }

    private fun syncEntityMetadata(entityType: String, localId: String): DesktopSyncEntityMetadata? =
        synchronized(lock) {
            connection.prepareStatement(
                """
                SELECT entity_id, revision, cursor FROM sync_entity_metadata
                WHERE entity_type = ? AND local_id = ?
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, entityType)
                ps.setString(2, localId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return@synchronized null
                    DesktopSyncEntityMetadata(
                        entityId = rs.getString("entity_id"),
                        revision = rs.getLong("revision").let { if (rs.wasNull()) null else it },
                        cursor = rs.getLong("cursor").let { if (rs.wasNull()) null else it }
                    )
                }
            }
        }

    private fun setSyncEntityMetadata(
        entityType: String,
        localId: String,
        metadata: DesktopSyncEntityMetadata
    ) {
        require(localId.isNotBlank())
        require(metadata.entityId.isNotBlank())
        require(metadata.revision == null || metadata.revision >= 0L)
        require(metadata.cursor == null || metadata.cursor >= 0L)
        synchronized(lock) {
            connection.prepareStatement(
                """
                INSERT INTO sync_entity_metadata (entity_type, local_id, entity_id, revision, cursor)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(entity_type, local_id) DO UPDATE SET
                    entity_id = excluded.entity_id,
                    revision = excluded.revision,
                    cursor = excluded.cursor
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, entityType)
                ps.setString(2, localId)
                ps.setString(3, metadata.entityId)
                metadata.revision?.let { ps.setLong(4, it) } ?: ps.setNull(4, java.sql.Types.BIGINT)
                metadata.cursor?.let { ps.setLong(5, it) } ?: ps.setNull(5, java.sql.Types.BIGINT)
                ps.executeUpdate()
            }
        }
    }

    private fun findLocalIdBySyncEntityId(entityType: String, entityId: String): String? =
        synchronized(lock) {
            connection.prepareStatement(
                """
                SELECT local_id FROM sync_entity_metadata
                WHERE entity_type = ? AND entity_id = ?
                ORDER BY local_id LIMIT 1
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, entityType)
                ps.setString(2, entityId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            }
        }

    private companion object {
        const val SYNC_TRACK_TYPE = "track"
        const val SYNC_PLAYLIST_TYPE = "playlist"
    }

    fun createPlaylist(name: String): Long {
        val clean = name.trim()
        require(clean.isNotBlank()) { "Playlist name cannot be blank" }
        synchronized(lock) {
            connection.prepareStatement("SELECT id FROM playlists WHERE lower(name) = lower(?)").use { ps ->
                ps.setString(1, clean)
                ps.executeQuery().use { rs ->
                    if (rs.next()) return rs.getLong(1)
                }
            }
            val id = connection.prepareStatement(
                "INSERT INTO playlists (name, created_at) VALUES (?, ?)",
                Statement.RETURN_GENERATED_KEYS
            ).use { ps ->
                ps.setString(1, clean)
                ps.setLong(2, System.currentTimeMillis())
                ps.executeUpdate()
                ps.generatedKeys.use { keys -> if (keys.next()) keys.getLong(1) else 0L }
            }
            refreshPlaylistsLocked()
            return id
        }
    }

    fun deletePlaylist(playlistId: Long) {
        synchronized(lock) {
            connection.prepareStatement("DELETE FROM playlists WHERE id = ?").use { ps ->
                ps.setLong(1, playlistId)
                ps.executeUpdate()
            }
            refreshPlaylistsLocked()
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        synchronized(lock) {
            val nextPos = connection.prepareStatement(
                "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlist_id = ?"
            ).use { ps ->
                ps.setLong(1, playlistId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }
            connection.prepareStatement(
                "INSERT OR IGNORE INTO playlist_tracks (playlist_id, track_id, position) VALUES (?, ?, ?)"
            ).use { ps ->
                ps.setLong(1, playlistId)
                ps.setString(2, trackId)
                ps.setInt(3, nextPos)
                ps.executeUpdate()
            }
            refreshPlaylistsLocked()
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        synchronized(lock) {
            connection.prepareStatement("DELETE FROM playlist_tracks WHERE playlist_id = ? AND track_id = ?").use { ps ->
                ps.setLong(1, playlistId)
                ps.setString(2, trackId)
                ps.executeUpdate()
            }
            refreshPlaylistsLocked()
        }
    }

    fun recordPlayEvent(
        trackId: String,
        listenedMs: Long,
        skipped: Boolean,
        timestamp: Long = System.currentTimeMillis(),
        title: String = "",
        artist: String = "",
        album: String = "",
        durationMs: Long = 0L
    ) {
        synchronized(lock) {
            val fallback = _tracks.value.firstOrNull { it.id == trackId }
            val resolvedTitle = title.ifBlank { fallback?.title.orEmpty() }
            val resolvedArtist = artist.ifBlank { fallback?.artist.orEmpty() }
            val resolvedAlbum = album.ifBlank { fallback?.album.orEmpty() }
            val resolvedDur = if (durationMs > 0L) durationMs else (fallback?.durationMs ?: 0L)
            connection.prepareStatement(
                "INSERT INTO play_events (track_id, timestamp, listened_ms, skipped, title, artist, album, duration_ms) VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
            ).use { ps ->
                ps.setString(1, trackId)
                ps.setLong(2, timestamp)
                ps.setLong(3, listenedMs.coerceAtLeast(0L))
                ps.setInt(4, if (skipped) 1 else 0)
                ps.setString(5, resolvedTitle)
                ps.setString(6, resolvedArtist)
                ps.setString(7, resolvedAlbum)
                ps.setLong(8, resolvedDur.coerceAtLeast(0L))
                ps.executeUpdate()
            }
            refreshPlayEventsLocked()
        }
    }

    // ---- Recommendation listening sessions (additive; stats keep using play_events) ----------

    fun upsertPlaySession(session: PlaySession) {
        synchronized(lock) {
            connection.prepareStatement(
                """
                INSERT INTO play_sessions (
                    event_id, revision, track_id, track_key, title, artist, album, duration_ms,
                    started_at_ms, updated_at_ms, active_play_ms, completed, end_reason, source,
                    recommendation_id, is_local_origin, uploaded_at_ms
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                ON CONFLICT(event_id) DO UPDATE SET
                    revision = excluded.revision,
                    track_key = excluded.track_key,
                    title = excluded.title,
                    artist = excluded.artist,
                    album = excluded.album,
                    duration_ms = excluded.duration_ms,
                    updated_at_ms = excluded.updated_at_ms,
                    active_play_ms = excluded.active_play_ms,
                    completed = excluded.completed,
                    end_reason = excluded.end_reason,
                    source = excluded.source,
                    recommendation_id = excluded.recommendation_id
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, session.eventId)
                ps.setInt(2, session.revision)
                ps.setString(3, session.localTrackId)
                ps.setString(4, session.trackKey)
                ps.setString(5, session.title)
                ps.setString(6, session.artist)
                ps.setString(7, session.album)
                ps.setLong(8, session.durationMs.coerceAtLeast(0L))
                ps.setLong(9, session.startedAtMs)
                ps.setLong(10, session.updatedAtMs)
                ps.setLong(11, session.activePlayMs.coerceAtLeast(0L))
                ps.setInt(12, if (session.completed) 1 else 0)
                ps.setString(13, session.endReason.raw)
                ps.setString(14, session.source.raw)
                ps.setString(15, session.recommendationId)
                ps.setInt(16, if (session.isLocalOrigin) 1 else 0)
                ps.executeUpdate()
            }
        }
    }

    fun pendingPlaySessions(sinceMs: Long, limit: Int = 200): List<PlaySession> {
        val out = ArrayList<PlaySession>(limit)
        synchronized(lock) {
            connection.prepareStatement(
                """
                SELECT event_id, revision, track_id, track_key, title, artist, album, duration_ms,
                       started_at_ms, updated_at_ms, active_play_ms, completed, end_reason, source,
                       recommendation_id, is_local_origin
                FROM play_sessions
                WHERE uploaded_at_ms = 0 AND is_local_origin = 1 AND started_at_ms >= ? AND end_reason != 'ongoing'
                ORDER BY started_at_ms ASC LIMIT ?
                """.trimIndent()
            ).use { ps ->
                ps.setLong(1, sinceMs)
                ps.setInt(2, limit)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        out += PlaySession(
                            eventId = rs.getString("event_id"),
                            revision = rs.getInt("revision"),
                            localTrackId = rs.getString("track_id"),
                            trackKey = rs.getString("track_key").orEmpty(),
                            title = rs.getString("title").orEmpty(),
                            artist = rs.getString("artist").orEmpty(),
                            album = rs.getString("album").orEmpty(),
                            durationMs = rs.getLong("duration_ms"),
                            startedAtMs = rs.getLong("started_at_ms"),
                            updatedAtMs = rs.getLong("updated_at_ms"),
                            activePlayMs = rs.getLong("active_play_ms"),
                            completed = rs.getInt("completed") == 1,
                            endReason = PlayEndReason.fromRaw(rs.getString("end_reason")),
                            source = PlaySource.fromRaw(rs.getString("source")),
                            recommendationId = rs.getString("recommendation_id"),
                            isLocalOrigin = rs.getInt("is_local_origin") == 1
                        )
                    }
                }
            }
        }
        return out
    }

    fun markPlaySessionsUploaded(eventIds: Collection<String>, uploadedAtMs: Long = System.currentTimeMillis()) {
        if (eventIds.isEmpty()) return
        synchronized(lock) {
            val prevAutoCommit = connection.autoCommit
            connection.autoCommit = false
            try {
                connection.prepareStatement("UPDATE play_sessions SET uploaded_at_ms = ? WHERE event_id = ?").use { ps ->
                    for (id in eventIds) {
                        ps.setLong(1, uploadedAtMs)
                        ps.setString(2, id)
                        ps.addBatch()
                    }
                    ps.executeBatch()
                }
                connection.commit()
            } catch (_: Exception) {
                runCatching { connection.rollback() }
            } finally {
                connection.autoCommit = prevAutoCommit
            }
        }
    }

    fun deletePendingPlaySessions() {
        synchronized(lock) {
            connection.createStatement().use { st -> st.execute("DELETE FROM play_sessions WHERE uploaded_at_ms = 0") }
        }
    }

    fun pruneUploadedPlaySessions(cutoffMs: Long): Int {
        synchronized(lock) {
            return connection.prepareStatement(
                "DELETE FROM play_sessions WHERE uploaded_at_ms > 0 AND updated_at_ms < ?"
            ).use { ps ->
                ps.setLong(1, cutoffMs)
                ps.executeUpdate()
            }
        }
    }


    data class CachedLyricsRecord(
        val lyrics: Lyrics?,
        val source: String?,
        val updatedAtMs: Long,
        /** Plain text stored alongside timed LRC so re-syncs never align a truncated result. */
        val storedPlainText: String? = null
    ) {
        val isDeleted: Boolean get() = source == "deleted"
        val isManual: Boolean
            get() = source != null && (
                source.startsWith("manual") ||
                    source == "user_manual" ||
                    source == "user_clipboard" ||
                    source == "imported_file"
                )
        /** On-device sync/transcription results are user work, not an expiring provider cache. */
        val isOnDeviceResult: Boolean
            get() = source != null && source.startsWith("tinyasr_")
    }

    fun getLyricsRecord(trackId: String): CachedLyricsRecord? {
        synchronized(lock) {
            return connection.prepareStatement(
                "SELECT lrc_text, plain_text, source, offset_ms, updated_at FROM lyrics_cache WHERE track_id = ?"
            ).use { ps ->
                ps.setString(1, trackId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return@use null
                    val lrc = rs.getString("lrc_text")
                    val plain = rs.getString("plain_text")
                    val source = rs.getString("source")
                    val offset = rs.getLong("offset_ms")
                    val updatedAt = rs.getLong("updated_at")
                    if (source == "deleted") {
                        return@use CachedLyricsRecord(lyrics = null, source = source, updatedAtMs = updatedAt)
                    }
                    val parsed = if (!lrc.isNullOrBlank()) {
                        LrcParser.parse(lrc)
                    } else {
                        Lyrics(plainText = plain, isSynced = false)
                    }
                    val resolved = parsed.copy(
                        offsetMs = offset,
                        source = source
                    ).takeUnless { it.isEmpty }
                    CachedLyricsRecord(
                        lyrics = resolved,
                        source = source,
                        updatedAtMs = updatedAt,
                        storedPlainText = plain?.takeIf { it.isNotBlank() }
                    )
                }
            }
        }
    }

    fun getLyrics(trackId: String): Lyrics? = getLyricsRecord(trackId)?.lyrics

    fun saveLyrics(trackId: String, lrcText: String?, plainText: String?, source: String?, offsetMs: Long = 0L) {
        synchronized(lock) {
            connection.prepareStatement(
                """
                INSERT OR REPLACE INTO lyrics_cache (track_id, lrc_text, plain_text, source, offset_ms, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, trackId)
                ps.setString(2, lrcText)
                ps.setString(3, plainText)
                ps.setString(4, source)
                ps.setLong(5, offsetMs)
                ps.setLong(6, System.currentTimeMillis())
                ps.executeUpdate()
            }
            refreshLyricsIdsLocked()
        }
    }

    fun updateLyricsOffset(trackId: String, offsetMs: Long) {
        synchronized(lock) {
            connection.prepareStatement("UPDATE lyrics_cache SET offset_ms = ?, updated_at = ? WHERE track_id = ?").use { ps ->
                ps.setLong(1, offsetMs)
                ps.setLong(2, System.currentTimeMillis())
                ps.setString(3, trackId)
                ps.executeUpdate()
            }
        }
    }

    fun upsertDownload(item: DownloadItem) {
        synchronized(lock) {
            connection.prepareStatement(
                """
                INSERT OR REPLACE INTO download_history (
                    id, title, artist, album, album_artist, track_number, duration_ms,
                    source, source_url, video_id, status, progress, eta_seconds,
                    artwork_url, file_path, file_size_bytes, error_kind, error_message,
                    status_detail, used_fallback, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            ).use { ps ->
                ps.setString(1, item.id)
                ps.setString(2, item.title)
                ps.setString(3, item.artist)
                ps.setString(4, item.album)
                ps.setString(5, item.albumArtist)
                ps.setInt(6, item.trackNumber)
                ps.setLong(7, item.durationMs)
                ps.setString(8, item.source.raw)
                ps.setString(9, item.sourceUrl)
                ps.setString(10, item.videoId)
                ps.setString(11, item.status.raw)
                ps.setInt(12, item.progress)
                ps.setLong(13, item.etaSeconds)
                ps.setString(14, item.artworkUrl)
                ps.setString(15, item.filePath)
                ps.setLong(16, item.fileSizeBytes)
                ps.setString(17, item.errorKind?.raw)
                ps.setString(18, item.errorMessage)
                ps.setString(19, item.statusDetail)
                ps.setInt(20, if (item.usedFallback) 1 else 0)
                ps.setLong(21, item.createdAt)
                ps.setLong(22, item.updatedAt)
                ps.executeUpdate()
            }
            refreshDownloadsLocked()
        }
    }

    fun clearFinishedDownloads() {
        synchronized(lock) {
            connection.createStatement().use { st ->
                st.execute("DELETE FROM download_history WHERE status IN ('saved', 'failed', 'cancelled')")
            }
            refreshDownloadsLocked()
        }
    }

    private fun refreshAllLocked() {
        refreshTracksLocked()
        refreshFavoritesLocked()
        refreshPlaylistsLocked()
        refreshPlayEventsLocked()
        refreshSyncedRemotePlayEventsLocked()
        refreshLyricsIdsLocked()
        refreshDownloadsLocked()
    }

    private fun refreshTracksLocked() {
        val list = ArrayList<Track>()
        val downloaded = HashSet<String>()
        connection.createStatement().use { st ->
            st.executeQuery("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC").use { rs ->
                while (rs.next()) {
                    val uri = rs.getString("uri")
                    val track = Track(
                        id = rs.getString("id"),
                        title = rs.getString("title"),
                        artist = rs.getString("artist"),
                        album = rs.getString("album"),
                        durationMs = rs.getLong("duration_ms"),
                        artworkUri = rs.getString("artwork_uri"),
                        sourceType = SourceType.LOCAL,
                        uri = uri,
                        dateModified = rs.getLong("date_modified"),
                        folder = rs.getString("folder"),
                        genre = rs.getString("genre"),
                        dateAdded = rs.getLong("date_added"),
                        albumArtist = rs.getString("album_artist"),
                        filePath = rs.getString("file_path"),
                        year = rs.getInt("year"),
                        trackNumber = rs.getInt("track_number"),
                        discNumber = rs.getInt("disc_number"),
                        composer = rs.getString("composer"),
                        mood = runCatching { rs.getString("mood") }.getOrDefault(""),
                        vibe = runCatching { rs.getString("vibe") }.getOrDefault("")
                    )
                    list.add(track)
                    if (rs.getInt("is_downloaded") == 1) downloaded.add(uri)
                }
            }
        }
        _tracks.value = list
        _downloadedUris.value = downloaded
    }

    private fun refreshFavoritesLocked() {
        val ids = HashSet<String>()
        connection.createStatement().use { st ->
            st.executeQuery("SELECT track_id FROM favorites").use { rs ->
                while (rs.next()) ids.add(rs.getString(1))
            }
        }
        _favoriteIds.value = ids
    }

    private fun refreshPlaylistsLocked() {
        val tracksById = _tracks.value.associateBy { it.id }
        val playlistMap = LinkedHashMap<Long, MutableList<Track>>()
        val playlists = ArrayList<Playlist>()
        connection.createStatement().use { st ->
            st.executeQuery("SELECT id, name, created_at FROM playlists ORDER BY created_at DESC").use { rs ->
                while (rs.next()) {
                    val id = rs.getLong("id")
                    playlists += Playlist(
                        id = id,
                        name = rs.getString("name"),
                        trackCount = 0,
                        createdAt = rs.getLong("created_at"),
                        isBuiltIn = false
                    )
                    playlistMap[id] = ArrayList()
                }
            }
            st.executeQuery("SELECT playlist_id, track_id FROM playlist_tracks ORDER BY position ASC").use { rs ->
                while (rs.next()) {
                    val pid = rs.getLong("playlist_id")
                    val tid = rs.getString("track_id")
                    val track = tracksById[tid] ?: continue
                    playlistMap[pid]?.add(track)
                }
            }
        }
        _playlistTracks.value = playlistMap
        _playlists.value = playlists.map { pl ->
            pl.copy(trackCount = playlistMap[pl.id]?.size ?: 0)
        }
    }

    private fun refreshPlayEventsLocked() {
        val events = ArrayList<PlayEvent>()
        val counts = HashMap<String, Int>()
        val lastPlayed = HashMap<String, Long>()
        connection.createStatement().use { st ->
            st.executeQuery("SELECT id, track_id, timestamp, listened_ms, skipped FROM play_events ORDER BY timestamp DESC LIMIT 5000").use { rs ->
                while (rs.next()) {
                    val trackId = rs.getString("track_id")
                    val ts = rs.getLong("timestamp")
                    val skipped = rs.getInt("skipped") == 1
                    events += PlayEvent(
                        id = rs.getLong("id"),
                        trackId = trackId,
                        timestamp = ts,
                        listenedMs = rs.getLong("listened_ms"),
                        skipped = skipped
                    )
                    if (!skipped) {
                        counts[trackId] = (counts[trackId] ?: 0) + 1
                        val prev = lastPlayed[trackId]
                        if (prev == null || ts > prev) lastPlayed[trackId] = ts
                    }
                }
            }
        }
        val stats = counts.mapValues { (id, count) ->
            TrackPlayStat(trackId = id, playCount = count, lastPlayedAt = lastPlayed[id] ?: 0L)
        }
        _playEvents.value = events
        _playStats.value = stats
    }

    fun buildLocalSyncPlayEvents(localDeviceId: String, limit: Int = 1000): List<SyncPlayEventDto> {
        val tracksById = _tracks.value.associateBy { it.id }
        val metaMap = HashMap<Long, Triple<String, String, Long>>()
        synchronized(lock) {
            connection.createStatement().use { st ->
                runCatching {
                    st.executeQuery("SELECT id, title, artist, duration_ms FROM play_events ORDER BY timestamp DESC LIMIT $limit").use { rs ->
                        while (rs.next()) {
                            val t = rs.getString("title").orEmpty()
                            if (t.isNotBlank()) {
                                metaMap[rs.getLong("id")] = Triple(t, rs.getString("artist").orEmpty(), rs.getLong("duration_ms"))
                            }
                        }
                    }
                }
            }
        }
        return _playEvents.value
            .asSequence()
            .filter { it.timestamp > 0L && it.listenedMs > 0L }
            .take(limit)
            .mapNotNull { ev ->
                val tr = tracksById[ev.trackId]
                val stored = metaMap[ev.id]
                val title = tr?.title ?: stored?.first ?: return@mapNotNull null
                val artist = tr?.artist ?: stored?.second.orEmpty()
                val dur = tr?.durationMs ?: stored?.third ?: 0L
                SyncPlayEventDto(
                    sourceDeviceId = localDeviceId,
                    title = title,
                    artist = artist,
                    album = tr?.album.orEmpty(),
                    durationMs = dur,
                    timestamp = ev.timestamp,
                    listenedMs = ev.listenedMs,
                    skipped = ev.skipped
                )
            }
            .toList()
    }

    fun mergeRemotePlayEvents(localDeviceId: String, incoming: List<SyncPlayEventDto>) {
        if (incoming.isEmpty()) return
        synchronized(lock) {
            val prevAutoCommit = connection.autoCommit
            connection.autoCommit = false
            var anyMutated = false
            try {
                var queued = false
                connection.prepareStatement(
                    """
                    INSERT INTO synced_play_events (
                        event_key, source_device_id, title, artist, album, duration_ms, timestamp, listened_ms, skipped
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(event_key) DO UPDATE SET
                        listened_ms = MAX(synced_play_events.listened_ms, excluded.listened_ms),
                        skipped = MIN(synced_play_events.skipped, excluded.skipped)
                    WHERE excluded.listened_ms > synced_play_events.listened_ms
                       OR excluded.skipped < synced_play_events.skipped
                    """.trimIndent()
                ).use { ps ->
                    val dedupIncoming = LinkedHashMap<Pair<Long, String>, SyncPlayEventDto>(incoming.size)
                    for (e in incoming) {
                        if (e.sourceDeviceId.isBlank() || e.sourceDeviceId == localDeviceId) continue
                        if (e.title.isBlank() || e.timestamp <= 0L || e.listenedMs <= 0L) continue
                        val eventKey = (e.timestamp / 1000L) to TrackKeyNormalizer.titleKey(e.artist, e.title)
                        val existing = dedupIncoming[eventKey]
                        if (existing == null) {
                            dedupIncoming[eventKey] = e
                        } else {
                            dedupIncoming[eventKey] = existing.copy(
                                listenedMs = maxOf(existing.listenedMs, e.listenedMs),
                                skipped = existing.skipped && e.skipped
                            )
                        }
                    }
                    for (e in dedupIncoming.values) {
                        ps.setString(1, "${e.sourceDeviceId}:${e.timestamp}")
                        ps.setString(2, e.sourceDeviceId)
                        ps.setString(3, e.title)
                        ps.setString(4, e.artist)
                        ps.setString(5, e.album)
                        ps.setLong(6, e.durationMs)
                        ps.setLong(7, e.timestamp)
                        ps.setLong(8, e.listenedMs)
                        ps.setInt(9, if (e.skipped) 1 else 0)
                        ps.addBatch()
                        queued = true
                    }
                    if (queued) {
                        val counts = ps.executeBatch()
                        anyMutated = counts.any { it != 0 }
                    }
                }
                connection.commit()
            } catch (t: Throwable) {
                runCatching { connection.rollback() }
                throw t
            } finally {
                connection.autoCommit = prevAutoCommit
            }
            if (anyMutated) refreshSyncedRemotePlayEventsLocked()
        }
    }

    fun clearSyncedRemotePlayEvents() {
        synchronized(lock) {
            connection.createStatement().use { st -> st.execute("DELETE FROM synced_play_events") }
            refreshSyncedRemotePlayEventsLocked()
        }
    }

    private fun refreshSyncedRemotePlayEventsLocked() {
        val list = ArrayList<SyncPlayEventDto>()
        connection.createStatement().use { st ->
            st.executeQuery(
                "SELECT source_device_id, title, artist, album, duration_ms, timestamp, listened_ms, skipped FROM synced_play_events ORDER BY timestamp DESC LIMIT 2500"
            ).use { rs ->
                while (rs.next()) {
                    list += SyncPlayEventDto(
                        sourceDeviceId = rs.getString("source_device_id"),
                        title = rs.getString("title"),
                        artist = rs.getString("artist"),
                        album = rs.getString("album"),
                        durationMs = rs.getLong("duration_ms"),
                        timestamp = rs.getLong("timestamp"),
                        listenedMs = rs.getLong("listened_ms"),
                        skipped = rs.getInt("skipped") == 1
                    )
                }
            }
        }
        _syncedRemotePlayEvents.value = list
    }

    private fun refreshLyricsIdsLocked() {
        val ids = HashSet<String>()
        connection.createStatement().use { st ->
            st.executeQuery("SELECT track_id FROM lyrics_cache WHERE lrc_text IS NOT NULL OR plain_text IS NOT NULL").use { rs ->
                while (rs.next()) ids.add(rs.getString(1))
            }
        }
        _lyricsTrackIds.value = ids
    }

    private fun refreshDownloadsLocked() {
        val list = ArrayList<DownloadItem>()
        connection.createStatement().use { st ->
            st.executeQuery("SELECT * FROM download_history ORDER BY created_at DESC LIMIT 200").use { rs ->
                while (rs.next()) {
                    list += DownloadItem(
                        id = rs.getString("id"),
                        title = rs.getString("title"),
                        artist = rs.getString("artist"),
                        album = rs.getString("album"),
                        albumArtist = rs.getString("album_artist"),
                        trackNumber = rs.getInt("track_number"),
                        durationMs = rs.getLong("duration_ms"),
                        source = DownloadSource.fromRaw(rs.getString("source")),
                        sourceUrl = rs.getString("source_url"),
                        videoId = rs.getString("video_id"),
                        quality = DownloadQuality.BEST,
                        status = DownloadStatus.fromRaw(rs.getString("status")),
                        progress = rs.getInt("progress"),
                        etaSeconds = rs.getLong("eta_seconds"),
                        artworkUrl = rs.getString("artwork_url"),
                        mediaStoreId = null,
                        contentUri = rs.getString("file_path")?.let { java.io.File(it).toURI().toString() },
                        filePath = rs.getString("file_path"),
                        fileSizeBytes = rs.getLong("file_size_bytes"),
                        errorKind = DownloadErrorKind.fromRaw(rs.getString("error_kind")),
                        errorMessage = rs.getString("error_message"),
                        statusDetail = rs.getString("status_detail"),
                        usedFallback = rs.getInt("used_fallback") == 1,
                        createdAt = rs.getLong("created_at"),
                        updatedAt = rs.getLong("updated_at")
                    )
                }
            }
        }
        _downloads.value = list
    }

    override fun close() {
        synchronized(lock) {
            runCatching { connection.close() }
        }
    }
}
