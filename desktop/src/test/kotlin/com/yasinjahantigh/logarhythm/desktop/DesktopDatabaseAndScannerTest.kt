package com.yasinjahantigh.logarhythm.desktop

import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSyncEntityMetadata
import com.yasinjahantigh.logarhythm.domain.sync.SyncCommandAckOutcome
import com.yasinjahantigh.logarhythm.domain.sync.SyncIncrementalPullResponse
import com.yasinjahantigh.logarhythm.domain.sync.SyncTombstone
import com.yasinjahantigh.logarhythm.desktop.library.DesktopAudioScanner
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadQuality
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.DownloadStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class DesktopDatabaseAndScannerTest {

    private lateinit var tempRoot: File
    private lateinit var musicDir: File
    private lateinit var downloadDir: File
    private lateinit var paths: DesktopPaths
    private lateinit var database: DesktopDatabase
    private lateinit var scanner: DesktopAudioScanner

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("logarhythm_desktop_test").toFile()
        musicDir = File(tempRoot, "Music").apply { mkdirs() }
        downloadDir = File(tempRoot, "Music/Downloads").apply { mkdirs() }
        paths = DesktopPaths(
            baseDataDir = File(tempRoot, "AppData"),
            defaultMusicBaseDir = musicDir
        )
        database = DesktopDatabase(paths)
        scanner = DesktopAudioScanner(paths)
    }

    @After
    fun tearDown() {
        database.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun scans_wav_with_sidecar_lrc_and_persists_in_sqlite() = runBlocking {
        val wavFile = File(musicDir, "Nights - Electric Echo.wav")
        writePcmWav(wavFile, sampleRate = 8000, durationMs = 1500)
        File(musicDir, "Nights - Electric Echo.lrc").writeText("[00:00.50]First line\n[00:01.00]Second line")
        File(musicDir, "cover.jpg").writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))

        val dlWav = File(downloadDir, "Daft - Voyager.wav")
        writePcmWav(dlWav, sampleRate = 8000, durationMs = 1000)

        val scanned = scanner.scanFolders(listOf(musicDir.absolutePath), downloadDir.absolutePath)
        assertEquals(2, scanned.records.size)
        database.replaceScannedTracks(scanned.records)

        val tracks = database.tracks.value
        assertEquals(2, tracks.size)
        val echo = tracks.first { it.title == "Electric Echo" }
        assertEquals("Nights", echo.artist)
        assertTrue(echo.durationMs in 1300L..1700L)
        assertNotNull(echo.artworkUri)
        assertTrue(echo.id in database.lyricsTrackIds.value)

        val voyager = tracks.first { it.title == "Voyager" }
        assertTrue(voyager.uri in database.downloadedUris.value)

        val lyrics = database.getLyrics(echo.id)
        assertNotNull(lyrics)
        assertTrue(lyrics!!.isSynced)
        assertEquals(2, lyrics.lines.size)

        database.updateLyricsOffset(echo.id, 500L)
        assertEquals(500L, database.getLyrics(echo.id)?.offsetMs)
    }

    @Test
    fun unavailable_music_root_preserves_previously_scanned_tracks() = runBlocking {
        val wavFile = File(musicDir, "Artist - Existing Song.wav")
        writePcmWav(wavFile, sampleRate = 8000, durationMs = 1500)
        database.replaceScannedTracks(scanner.scanFolders(listOf(musicDir.absolutePath)).records)
        val existingTrack = database.tracks.value.single()

        musicDir.deleteRecursively()
        val partialScan = scanner.scanFolders(listOf(musicDir.absolutePath))
        assertEquals(setOf(musicDir.canonicalPath), partialScan.unavailableRoots)
        database.replaceScannedTracks(partialScan.records, partialScan.unavailableRoots)

        assertEquals(listOf(existingTrack.id), database.tracks.value.map { it.id })
    }

    @Test
    fun empty_whitelist_excludes_all_tracks_when_whitelist_mode_is_enabled() = runBlocking {
        val wavFile = File(musicDir, "Artist - Not Allowed.wav")
        writePcmWav(wavFile, sampleRate = 8000, durationMs = 1500)

        val scanned = scanner.scanFolders(
            folders = listOf(musicDir.absolutePath),
            folderWhitelistMode = true,
            whitelistedFolders = emptySet()
        )

        assertTrue(scanned.records.isEmpty())
    }

    @Test
    fun persists_sync_entity_identity_for_tracks_and_playlists() = runBlocking {
        writePcmWav(File(musicDir, "Artist - Entity Song.wav"), sampleRate = 8000, durationMs = 1500)
        val record = scanner.scanFolders(listOf(musicDir.absolutePath)).records.single()
        database.replaceScannedTracks(listOf(record))
        val playlistId = database.createPlaylist("Entity Mix")

        database.setTrackSyncMetadata(
            record.track.id,
            DesktopSyncEntityMetadata("server-track-1", revision = 4L, cursor = 12L)
        )
        database.setPlaylistSyncMetadata(
            playlistId,
            DesktopSyncEntityMetadata("server-playlist-1", revision = 2L, cursor = 15L)
        )

        assertEquals("server-track-1", database.trackSyncMetadata(record.track.id)?.entityId)
        assertEquals(4L, database.trackSyncMetadata(record.track.id)?.revision)
        assertEquals(record.track.id, database.findTrackIdBySyncEntityId("server-track-1"))
        assertEquals("server-playlist-1", database.playlistSyncMetadata(playlistId)?.entityId)
        assertEquals(playlistId, database.findPlaylistIdBySyncEntityId("server-playlist-1"))
        assertEquals(mapOf(record.track.id to "server-track-1"), database.trackSyncEntityIds())
    }

    @Test
    fun stores_sync_cursors_independently_per_room_and_device_and_never_rewinds() {
        database.applySyncDeltaAndAdvanceCursor("room-a", "device-a", SyncIncrementalPullResponse(12L))
        val rewindRejected = runCatching {
            database.applySyncDeltaAndAdvanceCursor("room-a", "device-a", SyncIncrementalPullResponse(8L))
        }.isFailure
        assertTrue(rewindRejected)
        database.applySyncDeltaAndAdvanceCursor("room-a", "device-b", SyncIncrementalPullResponse(3L))
        database.applySyncDeltaAndAdvanceCursor("room-b", "device-a", SyncIncrementalPullResponse(5L))

        assertEquals(12L, database.syncCursor("room-a", "device-a"))
        assertEquals(3L, database.syncCursor("room-a", "device-b"))
        assertEquals(5L, database.syncCursor("room-b", "device-a"))
        assertEquals(0L, database.syncCursor("room-b", "device-b"))
    }

    @Test
    fun applies_track_and_playlist_tombstones_before_advancing_cursor() = runBlocking {
        writePcmWav(File(musicDir, "Artist - Deleted Song.wav"), sampleRate = 8000, durationMs = 1500)
        writePcmWav(File(musicDir, "Artist - Kept Song.wav"), sampleRate = 8000, durationMs = 1500)
        val records = scanner.scanFolders(listOf(musicDir.absolutePath)).records
        database.replaceScannedTracks(records)
        val deletedTrack = records.first { it.track.title == "Deleted Song" }.track
        val keptTrack = records.first { it.track.title == "Kept Song" }.track
        database.setTrackSyncMetadata(deletedTrack.id, DesktopSyncEntityMetadata("track-deleted"))
        database.setTrackSyncMetadata(keptTrack.id, DesktopSyncEntityMetadata("track-kept"))
        database.setFavorite(deletedTrack.id, true)
        val deletedPlaylistId = database.createPlaylist("Deleted Mix")
        database.addTrackToPlaylist(deletedPlaylistId, deletedTrack.id)
        database.setPlaylistSyncMetadata(deletedPlaylistId, DesktopSyncEntityMetadata("playlist-deleted"))

        database.applySyncDeltaAndAdvanceCursor(
            roomId = "room-a",
            deviceId = "device-a",
            delta = SyncIncrementalPullResponse(
                nextCursor = 8L,
                tombstones = listOf(
                    SyncTombstone("track", "track-deleted", "device-a", 7L, "tomb-track", 7L),
                    SyncTombstone("playlist", "playlist-deleted", "device-a", 8L, "tomb-playlist", 8L)
                )
            )
        )

        assertEquals(listOf(keptTrack.id), database.tracks.value.map { it.id })
        assertTrue(database.favoriteIds.value.isEmpty())
        assertTrue(database.playlists.value.isEmpty())
        assertEquals(8L, database.syncCursor("room-a", "device-a"))
    }

    @Test
    fun invalid_favorite_tombstone_does_not_advance_cursor_or_delete_track() = runBlocking {
        writePcmWav(File(musicDir, "Artist - Favorite Song.wav"), sampleRate = 8000, durationMs = 1500)
        val record = scanner.scanFolders(listOf(musicDir.absolutePath)).records.single()
        database.replaceScannedTracks(listOf(record))
        database.setTrackSyncMetadata(record.track.id, DesktopSyncEntityMetadata("track-favorite"))

        val rejected = runCatching {
            database.applySyncDeltaAndAdvanceCursor(
                "room-a",
                "device-a",
                SyncIncrementalPullResponse(
                    nextCursor = 5L,
                    tombstones = listOf(
                        SyncTombstone("favorite", "track-favorite", "device-a", 5L, "bad-favorite", 5L)
                    )
                )
            )
        }.isFailure

        assertTrue(rejected)
        assertEquals(0L, database.syncCursor("room-a", "device-a"))
        assertEquals(listOf(record.track.id), database.tracks.value.map { it.id })
    }

    @Test
    fun full_snapshot_removes_stale_catalog_rows_and_replaces_favorite_state() = runBlocking {
        writePcmWav(File(musicDir, "Artist - Keep Song.wav"), sampleRate = 8000, durationMs = 1500)
        writePcmWav(File(musicDir, "Artist - Stale Song.wav"), sampleRate = 8000, durationMs = 1500)
        val records = scanner.scanFolders(listOf(musicDir.absolutePath)).records
        database.replaceScannedTracks(records)
        val keep = records.first { it.track.title == "Keep Song" }.track
        val stale = records.first { it.track.title == "Stale Song" }.track
        database.setTrackSyncMetadata(keep.id, DesktopSyncEntityMetadata("track-keep"))
        database.setTrackSyncMetadata(stale.id, DesktopSyncEntityMetadata("track-stale"))
        database.setFavorite(stale.id, true)
        val keepPlaylist = database.createPlaylist("Keep Mix")
        val stalePlaylist = database.createPlaylist("Stale Mix")
        database.setPlaylistSyncMetadata(keepPlaylist, DesktopSyncEntityMetadata("playlist-keep"))
        database.setPlaylistSyncMetadata(stalePlaylist, DesktopSyncEntityMetadata("playlist-stale"))

        database.applySyncDeltaAndAdvanceCursor(
            roomId = "room-a",
            deviceId = "device-a",
            delta = SyncIncrementalPullResponse(nextCursor = 10L, fullSnapshotRequired = true),
            fullSnapshotTrackEntityIds = setOf("track-keep"),
            fullSnapshotPlaylistEntityIds = setOf("playlist-keep"),
            fullSnapshotFavoriteEntityIds = setOf("track-keep")
        )

        assertEquals(listOf(keep.id), database.tracks.value.map { it.id })
        assertEquals(listOf(keepPlaylist), database.playlists.value.map { it.id })
        assertEquals(setOf(keep.id), database.favoriteIds.value)
        assertEquals(10L, database.syncCursor("room-a", "device-a"))
    }

    @Test
    fun persists_sync_command_receipts_for_ack_retries() {
        database.storeSyncCommandReceipt("room-a", "device-a", "cmd-1", SyncCommandAckOutcome.APPLIED)

        assertEquals(
            SyncCommandAckOutcome.APPLIED,
            database.syncCommandReceipt("room-a", "device-a", "cmd-1")
        )
        assertNull(database.syncCommandReceipt("room-a", "device-a", "cmd-2"))
    }

    @Test
    fun manages_favorites_playlists_play_stats_and_downloads() {
        val wav = File(musicDir, "Artist A - Song One.wav")
        writePcmWav(wav, sampleRate = 8000, durationMs = 2000)
        val rec = scanner.scanSingleFile(wav)
        database.upsertTrack(rec)
        val trackId = rec.track.id

        assertTrue(database.toggleFavorite(trackId))
        assertTrue(trackId in database.favoriteIds.value)
        assertFalse(database.toggleFavorite(trackId))
        assertFalse(trackId in database.favoriteIds.value)

        val pid = database.createPlaylist("Focus")
        database.addTrackToPlaylist(pid, trackId)
        assertEquals(1, database.playlists.value.first { it.id == pid }.trackCount)
        assertEquals(listOf(trackId), database.playlistTracks.value[pid]?.map { it.id })
        database.removeTrackFromPlaylist(pid, trackId)
        assertEquals(0, database.playlists.value.first { it.id == pid }.trackCount)
        database.deletePlaylist(pid)
        assertNull(database.playlists.value.firstOrNull { it.id == pid })

        database.recordPlayEvent(trackId, listenedMs = 1900L, skipped = false)
        database.recordPlayEvent(trackId, listenedMs = 200L, skipped = true)
        assertEquals(1, database.playStats.value[trackId]?.playCount)
        assertEquals(2, database.playEvents.value.size)

        val dl = DownloadItem(
            id = "dl_1",
            title = "Song",
            artist = "Artist",
            album = "Album",
            durationMs = 120_000L,
            source = DownloadSource.RADIOJAVAN,
            sourceUrl = "https://example.com/song",
            videoId = "v1",
            quality = DownloadQuality.BEST,
            status = DownloadStatus.SAVED,
            progress = 100,
            etaSeconds = 0L,
            artworkUrl = null,
            mediaStoreId = null,
            contentUri = null,
            filePath = wav.absolutePath,
            fileSizeBytes = wav.length(),
            errorKind = null,
            errorMessage = null,
            statusDetail = null,
            usedFallback = false,
            createdAt = 1L,
            updatedAt = 2L
        )
        database.upsertDownload(dl)
        assertEquals(1, database.downloads.value.size)
        database.clearFinishedDownloads()
        assertEquals(0, database.downloads.value.size)
    }

    private fun writePcmWav(file: File, sampleRate: Int, durationMs: Int) {
        val numSamples = (sampleRate * durationMs) / 1000
        val dataBytes = numSamples * 2
        val buf = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataBytes)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(1) // Mono
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2)
        buf.putShort(2)
        buf.putShort(16)
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataBytes)
        buf.put(ByteArray(dataBytes))
        file.writeBytes(buf.array())
    }
}
