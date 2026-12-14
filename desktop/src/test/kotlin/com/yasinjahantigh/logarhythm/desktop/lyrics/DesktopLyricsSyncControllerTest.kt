package com.yasinjahantigh.logarhythm.desktop.lyrics

import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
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
    private lateinit var database: DesktopDatabase
    private lateinit var track: Track

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("logarhythm_lyrics_sync_test").toFile()
        database = DesktopDatabase(
            DesktopPaths(
                baseDataDir = File(tempRoot, "AppData"),
                defaultMusicBaseDir = File(tempRoot, "Music").apply { mkdirs() }
            )
        )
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
    fun generated_draft_is_stored_as_plain_text_with_tinyasr_generated_source() = runBlocking {
        val controller = DesktopLyricsSyncController(FakeLyricsSyncManager(), database)

        val generated = controller.generateLyricsFromAudio(track)

        assertTrue(generated)
        val record = database.getLyricsRecord(track.id)
        assertEquals("tinyasr_generated", record?.source)
        assertEquals("Hello world", record?.lyrics?.plainText)
        assertFalse(record?.lyrics?.isSynced == true)
    }

    private class FakeLyricsSyncManager(
        private val syncFailure: String? = null
    ) : LyricsSyncManager {
        override var isModelAvailable: Boolean = true
        override var isNativeEngineAvailable: Boolean = true
        override val modelPath: String? = "/tmp/tinyasr"
        override val downloadProgress: Flow<Float> = flowOf(1f)
        override val modelAvailability: Flow<Boolean> = flowOf(true)

        override suspend fun syncExistingLyrics(
            track: Track,
            plainTextLyrics: String,
            onProgress: (Float) -> Unit
        ): LyricsSyncResult {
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
                )
            )
        }

        override suspend fun generateLyricsFromAudio(
            track: Track,
            onProgress: (Float) -> Unit
        ): LyricsDraftResult {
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
        ): LyricsSyncResult = LyricsSyncResult.Failure("not_implemented")

        override suspend fun downloadModel(onProgress: (Float) -> Unit): Boolean {
            onProgress(1f)
            return true
        }
    }
}
