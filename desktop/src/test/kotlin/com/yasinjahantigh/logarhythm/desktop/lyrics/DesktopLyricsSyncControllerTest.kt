package com.yasinjahantigh.logarhythm.desktop.lyrics

import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsDraft
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsDraftResult
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncManager
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsSyncResult
import com.yasinjahantigh.logarhythm.domain.lyrics.SpeechToken
import com.yasinjahantigh.logarhythm.domain.lyrics.SpeechTranscript
import com.yasinjahantigh.logarhythm.domain.lyrics.SyncedLine
import com.yasinjahantigh.logarhythm.domain.lyrics.SyncedLyricsResult
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopLyricsSyncControllerTest {

    private lateinit var tempRoot: File
    private lateinit var paths: DesktopPaths
    private lateinit var database: DesktopDatabase
    private lateinit var track: Track

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("logarhythm_lyrics_sync_test").toFile()
        paths = DesktopPaths(
            baseDataDir = File(tempRoot, "AppData"),
            defaultMusicBaseDir = File(tempRoot, "Music").apply { mkdirs() }
        )
        database = DesktopDatabase(paths)
        track = Track(
            id = "local:1",
            title = "Electric Echo",
            artist = "Nights",
            album = "Signal",
            durationMs = 180_000L,
            artworkUri = null,
            sourceType = SourceType.LOCAL,
            uri = File(tempRoot, "Music/echo.mp3").absolutePath,
            filePath = File(tempRoot, "Music/echo.mp3").absolutePath
        )
    }

    @After
    fun tearDown() {
        database.close()
        tempRoot.deleteRecursively()
    }

    @Test
    fun sync_without_existing_text_reports_no_text_and_saves_nothing() = runBlocking {
        val controller = DesktopLyricsSyncController(FakeLyricsSyncManager(), database)

        val synced = controller.syncExistingLyrics(track)

        assertFalse(synced)
        assertEquals("no_text", controller.state.value.message)
        assertNull(database.getLyricsRecord(track.id))
        assertFalse(controller.state.value.isRunning)
    }

    @Test
    fun successful_sync_persists_lrc_with_tinyasr_sync_source() = runBlocking {
        database.saveLyrics(track.id, lrcText = null, plainText = "First line\nSecond line", source = "lrclib")
        var notifiedTrack: Track? = null
        val controller = DesktopLyricsSyncController(
            FakeLyricsSyncManager(),
            database,
            onLyricsSaved = { notifiedTrack = it }
        )

        val synced = controller.syncExistingLyrics(track)

        assertTrue(synced)
        assertEquals(track, notifiedTrack)
        val record = database.getLyricsRecord(track.id)
        assertEquals("tinyasr_sync", record?.source)
        assertTrue(record?.lyrics?.isSynced == true)
        assertEquals(2, record?.lyrics?.lines?.size)
        assertEquals("First line", record?.lyrics?.lines?.first()?.text)
        assertEquals(0L, record?.lyrics?.lines?.first()?.timestampMs)
        assertNull(controller.state.value.message)
        assertFalse(controller.state.value.isRunning)
    }

    @Test
    fun approximate_sync_persists_lrc_and_surfaces_notice() = runBlocking {
        database.saveLyrics(track.id, lrcText = null, plainText = "First line\nSecond line", source = "lrclib")
        val controller = DesktopLyricsSyncController(
            FakeLyricsSyncManager(approximate = true),
            database
        )

        val synced = controller.syncExistingLyrics(track)

        assertTrue(synced)
        assertEquals("approximate_saved", controller.state.value.message)
        val record = database.getLyricsRecord(track.id)
        assertEquals("tinyasr_sync", record?.source)
        assertTrue(record?.lyrics?.isSynced == true)
        assertEquals(2, record?.lyrics?.lines?.size)
    }

    @Test
    fun failed_sync_surfaces_the_error_message() = runBlocking {
        database.saveLyrics(track.id, lrcText = null, plainText = "First line", source = "lrclib")
        val controller = DesktopLyricsSyncController(
            FakeLyricsSyncManager(syncFailure = "engine_missing"),
            database
        )

        val synced = controller.syncExistingLyrics(track)

        assertFalse(synced)
        assertEquals("engine_missing", controller.state.value.message)
    }

    @Test
    fun download_and_sync_skips_download_when_model_is_ready() = runBlocking {
        database.saveLyrics(track.id, lrcText = null, plainText = "First line", source = "lrclib")
        val manager = FakeLyricsSyncManager(initialModelAvailable = true)
        val controller = DesktopLyricsSyncController(manager, database)

        assertTrue(controller.downloadModelAndSync(track))
        assertEquals(0, manager.downloadCount)
        assertEquals(1, manager.syncCount)
    }

    @Test
    fun download_and_sync_downloads_missing_model_before_syncing() = runBlocking {
        database.saveLyrics(track.id, lrcText = null, plainText = "First line", source = "lrclib")
        val manager = FakeLyricsSyncManager(initialModelAvailable = false)
        val controller = DesktopLyricsSyncController(manager, database)

        assertTrue(controller.downloadModelAndSync(track))
        assertEquals(1, manager.downloadCount)
        assertEquals(1, manager.syncCount)
    }

    @Test
    fun failed_download_does_not_start_sync() = runBlocking {
        database.saveLyrics(track.id, lrcText = null, plainText = "First line", source = "lrclib")
        val manager = FakeLyricsSyncManager(initialModelAvailable = false, downloadResult = false)
        val controller = DesktopLyricsSyncController(manager, database)

        assertFalse(controller.downloadModelAndSync(track))
        assertEquals(1, manager.downloadCount)
        assertEquals(0, manager.syncCount)
        assertEquals("download_failed", controller.state.value.message)
        assertFalse(database.getLyricsRecord(track.id)?.lyrics?.isSynced == true)
    }

    @Test
    fun generated_draft_is_aligned_and_stored_with_tinyasr_generated_source() = runBlocking {
        val manager = FakeLyricsSyncManager()
        val controller = DesktopLyricsSyncController(manager, database)

        val generated = controller.generateLyricsFromAudio(track)

        assertTrue(generated)
        assertEquals(1, manager.reAlignCount)
        val record = database.getLyricsRecord(track.id)
        assertEquals("tinyasr_generated", record?.source)
        assertTrue(record?.lyrics?.isSynced == true)
        assertEquals(listOf("Hello world"), record?.lyrics?.lines?.map { it.text })
        assertEquals("Hello world", record?.storedPlainText)
    }

    @Test
    fun generate_downloads_missing_model_before_transcribing() = runBlocking {
        val manager = FakeLyricsSyncManager(initialModelAvailable = false)
        val controller = DesktopLyricsSyncController(manager, database)

        assertTrue(controller.generateLyricsFromAudio(track))
        assertEquals(1, manager.downloadCount)
        assertEquals(1, manager.generateCount)
        assertTrue(controller.state.value.isModelAvailable)
    }

    @Test
    fun failed_generate_download_does_not_transcribe_or_save() = runBlocking {
        val manager = FakeLyricsSyncManager(initialModelAvailable = false, downloadResult = false)
        val controller = DesktopLyricsSyncController(manager, database)

        assertFalse(controller.generateLyricsFromAudio(track))
        assertEquals(0, manager.generateCount)
        assertEquals("download_failed", controller.state.value.message)
        assertNull(database.getLyricsRecord(track.id))
    }

    @Test
    fun generate_does_not_overwrite_existing_lyrics() = runBlocking {
        database.saveLyrics(track.id, lrcText = null, plainText = "My lyrics", source = "user_manual")
        val manager = FakeLyricsSyncManager()
        val controller = DesktopLyricsSyncController(manager, database)

        assertFalse(controller.generateLyricsFromAudio(track))
        assertEquals(0, manager.generateCount)
        assertEquals("already_has_lyrics", controller.state.value.message)
        assertEquals("My lyrics", database.getLyricsRecord(track.id)?.storedPlainText)
    }

    @Test
    fun generated_fallback_uses_plain_text_when_realign_fails() = runBlocking {
        val controller = DesktopLyricsSyncController(
            FakeLyricsSyncManager(reAlignFailure = "not_implemented"),
            database
        )

        assertTrue(controller.generateLyricsFromAudio(track))
        val record = database.getLyricsRecord(track.id)
        assertEquals("tinyasr_generated", record?.source)
        assertFalse(record?.lyrics?.isSynced == true)
        assertEquals("Hello world", record?.lyrics?.plainText)
    }

    @Test
    fun sync_reuses_stored_plain_text_instead_of_truncated_lrc() = runBlocking {
        database.saveLyrics(
            track.id,
            lrcText = "[00:00.00]First line",
            plainText = "First line\nSecond line",
            source = "lrclib"
        )
        val manager = FakeLyricsSyncManager()
        val controller = DesktopLyricsSyncController(manager, database)

        assertTrue(controller.syncExistingLyrics(track))
        assertEquals("First line\nSecond line", manager.lastSyncPlainText)
    }

    @Test
    fun successful_sync_offers_locally_synced_lyrics_for_anonymous_sharing() = runBlocking {
        database.saveLyrics(track.id, lrcText = null, plainText = "First line\nSecond line", source = "lrclib")
        var shared: Triple<Track, String, Boolean>? = null
        val controller = DesktopLyricsSyncController(
            FakeLyricsSyncManager(),
            database,
            onLyricsShareable = { t, lrc, synced -> shared = Triple(t, lrc, synced) }
        )

        assertTrue(controller.syncExistingLyrics(track))

        assertEquals(track, shared?.first)
        assertTrue(shared?.second?.contains("[00:00.00]First line") == true)
        assertEquals(true, shared?.third)
    }

    @Test
    fun generated_draft_offers_result_for_anonymous_sharing() = runBlocking {
        var shared: Triple<Track, String, Boolean>? = null
        val controller = DesktopLyricsSyncController(
            FakeLyricsSyncManager(),
            database,
            onLyricsShareable = { t, lrc, synced -> shared = Triple(t, lrc, synced) }
        )

        assertTrue(controller.generateLyricsFromAudio(track))

        assertEquals(track, shared?.first)
        assertTrue(shared?.second?.isNotBlank() == true)
        assertEquals(true, shared?.third)
    }

    @Test
    fun stored_on_device_generation_is_not_replaced_by_online_lookup() = runBlocking {
        database.saveLyrics(
            track.id,
            lrcText = "[00:00.21]Hello world",
            plainText = "Hello world",
            source = "tinyasr_generated"
        )
        val manager = com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsManager(
            database,
            DesktopSettingsStore(paths)
        )

        manager.loadForTrack(track)

        assertEquals("tinyasr_generated", manager.state.value.lyrics?.source)
        assertEquals(listOf("Hello world"), manager.state.value.lyrics?.lines?.map { it.text })
    }

    private class FakeLyricsSyncManager(
        private val syncFailure: String? = null,
        initialModelAvailable: Boolean = true,
        private val downloadResult: Boolean = true,
        private val reAlignFailure: String? = null,
        private val approximate: Boolean = false
    ) : LyricsSyncManager {
        override var isModelAvailable: Boolean = initialModelAvailable
        override var isNativeEngineAvailable: Boolean = true
        override val modelPath: String? = "/tmp/tinyasr"
        override val downloadProgress: Flow<Float> = flowOf(1f)
        override val modelAvailability: Flow<Boolean> = flowOf(initialModelAvailable)
        var downloadCount: Int = 0
            private set
        var syncCount: Int = 0
            private set
        var generateCount: Int = 0
            private set
        var reAlignCount: Int = 0
            private set
        var lastSyncPlainText: String? = null
            private set

        override suspend fun syncExistingLyrics(
            track: Track,
            plainTextLyrics: String,
            onProgress: (Float) -> Unit
        ): LyricsSyncResult {
            syncCount++
            lastSyncPlainText = plainTextLyrics
            onProgress(0.5f)
            syncFailure?.let { return LyricsSyncResult.Failure(it) }
            val lines = plainTextLyrics.lines().filter { it.isNotBlank() }
            return LyricsSyncResult.Success(
                lrcContent = lines.joinToString("\n") { "[00:00.00]$it" },
                result = SyncedLyricsResult(
                    lines = lines.mapIndexed { index, text ->
                        SyncedLine(
                            lineIndex = index,
                            originalText = text,
                            startMs = 0L,
                            endMs = 1_000L,
                            matchedTokens = 2,
                            textTokens = 2,
                            coverage = 1.0,
                            reviewRequired = false
                        )
                    },
                    plainText = plainTextLyrics,
                    totalTextTokens = lines.size * 2,
                    matchedTokenCount = lines.size * 2,
                    totalSpeechTokens = lines.size * 2,
                    unmappedSpeechTokens = 0,
                    engine = "tinyasr",
                    durationMs = 1_000L,
                    warnings = emptyList()
                ),
                approximate = approximate
            )
        }

        override suspend fun generateLyricsFromAudio(
            track: Track,
            onProgress: (Float) -> Unit
        ): LyricsDraftResult {
            generateCount++
            onProgress(1f)
            return LyricsDraftResult.Success(
                draft = LyricsDraft(
                    lines = listOf("Hello world"),
                    transcript = SpeechTranscript(
                        tokens = listOf(SpeechToken("Hello", 0L, 500L), SpeechToken("world", 500L, 1_000L)),
                        language = "en",
                        engine = "tinyasr"
                    ),
                    language = "en",
                    engine = "tinyasr",
                    durationMs = 1_000L
                ),
                transcriptText = "Hello world"
            )
        }

        override suspend fun reAlignDraft(
            track: Track,
            draft: LyricsDraft,
            onProgress: (Float) -> Unit
        ): LyricsSyncResult {
            reAlignCount++
            reAlignFailure?.let { return LyricsSyncResult.Failure(it) }
            val lrc = draft.lines.joinToString("\n") { "[00:00.21]$it" }
            return LyricsSyncResult.Success(
                lrcContent = lrc,
                result = SyncedLyricsResult(
                    lines = draft.lines.mapIndexed { index, text ->
                        SyncedLine(
                            lineIndex = index,
                            originalText = text,
                            startMs = 211L,
                            endMs = 1_211L,
                            matchedTokens = 2,
                            textTokens = 2,
                            coverage = 1.0,
                            reviewRequired = false
                        )
                    },
                    plainText = draft.lines.joinToString("\n"),
                    totalTextTokens = 4,
                    matchedTokenCount = 4,
                    totalSpeechTokens = 4,
                    unmappedSpeechTokens = 0,
                    engine = "tinyasr",
                    durationMs = 1_000L,
                    warnings = emptyList()
                )
            )
        }

        override suspend fun downloadModel(onProgress: (Float) -> Unit): Boolean {
            downloadCount++
            onProgress(1f)
            if (downloadResult) isModelAvailable = true
            return downloadResult
        }
    }
}
