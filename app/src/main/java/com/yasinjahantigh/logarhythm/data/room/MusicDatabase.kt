package com.yasinjahantigh.logarhythm.data.room

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackEntity::class,
        PlayEventEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        LyricsEntity::class,
        LyricsOffsetEntity::class,
        ResumePositionEntity::class,
        DownloadEntity::class,
        DownloadCatalogEntity::class,
        FollowedArtistEntity::class,
        ArtistReleaseEntity::class,
        SavedQueueEntity::class,
        DeviceEqProfileEntity::class,
        SongMomentEntity::class,
        PlaySessionEntity::class,
        SyncPendingActionEntity::class,
        SyncCursorEntity::class,
        SyncEntityMappingEntity::class,
        SyncPendingCommandAckEntity::class,
        SyncAppliedTombstoneEntity::class
    ],
    version = 19,
    exportSchema = true
)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun downloadDao(): DownloadDao
    abstract fun downloadCatalogDao(): DownloadCatalogDao
    abstract fun artistFollowDao(): ArtistFollowDao
    abstract fun savedQueueDao(): SavedQueueDao
    abstract fun deviceEqDao(): DeviceEqDao
    abstract fun songMomentDao(): SongMomentDao
    abstract fun playSessionDao(): PlaySessionDao
    abstract fun syncPendingActionDao(): SyncPendingActionDao
    abstract fun syncProtocolStateDao(): SyncProtocolStateDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS play_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, trackId TEXT NOT NULL, timestamp INTEGER NOT NULL, durationMs INTEGER NOT NULL)")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS playlists (id TEXT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS playlist_tracks (playlistId TEXT NOT NULL, trackId TEXT NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(playlistId, trackId))")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS lyrics (trackId TEXT NOT NULL, content TEXT NOT NULL, isSynced INTEGER NOT NULL, PRIMARY KEY(trackId))")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN folder TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Preserve playlists, lyrics, and listening history when adding the MediaStore date. */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN dateAdded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE tracks SET dateAdded = dateModified WHERE dateAdded = 0")
            }
        }

        /** Adds skip tracking; every existing event was a completed play, so it defaults to 0. */
        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE play_events ADD COLUMN skipped INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Indices for the group-by / filter queries behind Library, Artist, Album and Stats, the
         * album-artist and file-path columns, per-song lyrics offsets and long-audio resume points.
         */
        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN albumArtist TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tracks ADD COLUMN filePath TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_artist ON tracks (artist)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_album ON tracks (album)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_folder ON tracks (folder)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_genre ON tracks (genre)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_dateAdded ON tracks (dateAdded)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_trackId ON play_events (trackId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_timestamp ON play_events (timestamp)")
                db.execSQL("CREATE TABLE IF NOT EXISTS lyrics_offsets (trackId TEXT NOT NULL, offsetMs INTEGER NOT NULL, PRIMARY KEY(trackId))")
                db.execSQL("CREATE TABLE IF NOT EXISTS resume_positions (trackId TEXT NOT NULL, positionMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(trackId))")
            }
        }

        /** Adds the music-download history; existing player data is untouched. */
        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS download_history (" +
                        "id TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, " +
                        "durationMs INTEGER NOT NULL, source TEXT NOT NULL, sourceUrl TEXT NOT NULL, " +
                        "videoId TEXT NOT NULL, quality TEXT NOT NULL, status TEXT NOT NULL, " +
                        "progress INTEGER NOT NULL, etaSeconds INTEGER NOT NULL, artworkUrl TEXT, " +
                        "mediaStoreId INTEGER, contentUri TEXT, filePath TEXT, fileSizeBytes INTEGER NOT NULL, " +
                        "errorKind TEXT, errorMessage TEXT, statusDetail TEXT, usedFallback INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_download_history_createdAt " +
                        "ON download_history (createdAt)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_download_history_status " +
                        "ON download_history (status)"
                )
            }
        }

        /** Release year, disc/track numbers and composer for sorting and the tag studio. */
        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN year INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN trackNumber INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN discNumber INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN composer TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_year ON tracks (year)")
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_history ADD COLUMN albumArtist TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_history ADD COLUMN trackNumber INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS download_catalog_cache (" +
                        "cacheKey TEXT NOT NULL, kind TEXT NOT NULL, title TEXT NOT NULL, " +
                        "subtitle TEXT NOT NULL, thumbnailUrl TEXT, payloadJson TEXT NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, PRIMARY KEY(cacheKey))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_download_catalog_cache_kind " +
                        "ON download_catalog_cache (kind)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_download_catalog_cache_updatedAt " +
                        "ON download_catalog_cache (updatedAt)"
                )
            }
        }

        val MIGRATION_11_12: Migration = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS followed_artists (" +
                        "artistKey TEXT NOT NULL, displayName TEXT NOT NULL, musicManArtistId TEXT, " +
                        "artworkUrl TEXT, knownTrackIdsJson TEXT NOT NULL, latestTrackTitle TEXT, " +
                        "lastCheckedAt INTEGER NOT NULL, followedAt INTEGER NOT NULL, PRIMARY KEY(artistKey))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_followed_artists_followedAt ON followed_artists (followedAt)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS artist_releases (" +
                        "releaseId TEXT NOT NULL, artistKey TEXT NOT NULL, artistName TEXT NOT NULL, " +
                        "title TEXT NOT NULL, album TEXT NOT NULL, artworkUrl TEXT, source TEXT NOT NULL, " +
                        "sourceUrl TEXT NOT NULL, durationMs INTEGER NOT NULL, discoveredAt INTEGER NOT NULL, " +
                        "isSeen INTEGER NOT NULL, PRIMARY KEY(releaseId))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_artist_releases_artistKey ON artist_releases (artistKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_artist_releases_discoveredAt ON artist_releases (discoveredAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_artist_releases_isSeen ON artist_releases (isSeen)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS saved_queues (" +
                        "queueId TEXT NOT NULL, name TEXT NOT NULL, trackIdsJson TEXT NOT NULL, " +
                        "currentIndex INTEGER NOT NULL, positionMs INTEGER NOT NULL, " +
                        "shuffle INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(queueId))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_saved_queues_updatedAt ON saved_queues (updatedAt)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS device_eq_profiles (" +
                        "deviceKey TEXT NOT NULL, deviceLabel TEXT NOT NULL, enabled INTEGER NOT NULL, " +
                        "presetIndex INTEGER NOT NULL, bandLevelsCsv TEXT NOT NULL, " +
                        "bassStrength INTEGER NOT NULL, virtualizerStrength INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, PRIMARY KEY(deviceKey))"
                )
            }
        }

        val MIGRATION_12_13: Migration = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS followed_artists_new (" +
                        "artistKey TEXT NOT NULL, displayName TEXT NOT NULL, " +
                        "artworkUrl TEXT, knownTrackIdsJson TEXT NOT NULL, latestTrackTitle TEXT, " +
                        "lastCheckedAt INTEGER NOT NULL, followedAt INTEGER NOT NULL, PRIMARY KEY(artistKey))"
                )
                db.execSQL(
                    "INSERT INTO followed_artists_new (artistKey, displayName, artworkUrl, knownTrackIdsJson, latestTrackTitle, lastCheckedAt, followedAt) " +
                        "SELECT artistKey, displayName, artworkUrl, knownTrackIdsJson, latestTrackTitle, lastCheckedAt, followedAt FROM followed_artists"
                )
                db.execSQL("DROP TABLE followed_artists")
                db.execSQL("ALTER TABLE followed_artists_new RENAME TO followed_artists")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_followed_artists_followedAt ON followed_artists (followedAt)")
            }
        }

        val MIGRATION_13_14: Migration = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS song_moments (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "trackId TEXT NOT NULL, timestampMs INTEGER NOT NULL, " +
                        "note TEXT NOT NULL, photoPath TEXT, createdAt INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_song_moments_trackId ON song_moments (trackId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_song_moments_createdAt ON song_moments (createdAt)")
            }
        }

        val MIGRATION_14_15: Migration = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN mood TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tracks ADD COLUMN vibe TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Recommendation listening sessions. Additive only: `play_events` keeps feeding statistics
         * exactly as before, so existing numbers do not change after the update.
         */
        val MIGRATION_15_16: Migration = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS play_sessions (" +
                        "eventId TEXT NOT NULL, revision INTEGER NOT NULL, localTrackId TEXT NOT NULL, " +
                        "trackKey TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, " +
                        "durationMs INTEGER NOT NULL, startedAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, " +
                        "activePlayMs INTEGER NOT NULL, completed INTEGER NOT NULL DEFAULT 0, " +
                        "endReason TEXT NOT NULL, source TEXT NOT NULL, recommendationId TEXT, " +
                        "isLocalOrigin INTEGER NOT NULL DEFAULT 1, uploadedAtMs INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(eventId))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_sessions_startedAtMs ON play_sessions (startedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_sessions_uploadedAtMs ON play_sessions (uploadedAtMs)")
            }
        }

        val MIGRATION_16_17: Migration = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_pending_actions (" +
                        "commandId TEXT NOT NULL, action TEXT NOT NULL, title TEXT NOT NULL, " +
                        "artist TEXT NOT NULL, album TEXT NOT NULL, durationMs INTEGER NOT NULL, " +
                        "positionMs INTEGER NOT NULL, createdAtMs INTEGER NOT NULL, PRIMARY KEY(commandId))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_pending_actions_createdAtMs ON sync_pending_actions (createdAtMs)")
            }
        }

        val MIGRATION_17_18: Migration = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_cursors (" +
                        "roomId TEXT NOT NULL, deviceId TEXT NOT NULL, cursor INTEGER NOT NULL, " +
                        "ackPending INTEGER NOT NULL, PRIMARY KEY(roomId, deviceId))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_entity_mappings (" +
                        "roomId TEXT NOT NULL, entityType TEXT NOT NULL, entityId TEXT NOT NULL, " +
                        "localEntityId TEXT NOT NULL, revision INTEGER, cursor INTEGER, " +
                        "PRIMARY KEY(roomId, entityType, entityId))"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_sync_entity_mappings_roomId_entityType_localEntityId " +
                        "ON sync_entity_mappings (roomId, entityType, localEntityId)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_pending_command_acks (" +
                        "roomId TEXT NOT NULL, commandId TEXT NOT NULL, targetDeviceId TEXT NOT NULL, " +
                        "outcome TEXT NOT NULL, detail TEXT, PRIMARY KEY(roomId, commandId))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_applied_tombstones (" +
                        "roomId TEXT NOT NULL, entityType TEXT NOT NULL, entityId TEXT NOT NULL, " +
                        "localEntityId TEXT, tombstoneId TEXT NOT NULL, cursor INTEGER NOT NULL, " +
                        "PRIMARY KEY(roomId, entityType, entityId))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_sync_applied_tombstones_roomId_entityType_localEntityId " +
                        "ON sync_applied_tombstones (roomId, entityType, localEntityId)"
                )
            }
        }

        /** Keeps the pre-sync lyric text beside the synced LRC so re-syncs use the full text. */
        val MIGRATION_18_19: Migration = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE track_lyrics ADD COLUMN originalContent TEXT")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16,
            MIGRATION_16_17,
            MIGRATION_17_18,
            MIGRATION_18_19
        )
    }
}
