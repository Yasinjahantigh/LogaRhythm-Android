package com.yasinjahantigh.logarhythm.domain.lyrics

import com.yasinjahantigh.logarhythm.data.audio.PcmExtractor
import com.yasinjahantigh.logarhythm.data.model.FileTinyAsrModelStore
import com.yasinjahantigh.logarhythm.data.model.ModelDownloader
import com.yasinjahantigh.logarhythm.data.model.TinyAsrModelStore
import com.yasinjahantigh.logarhythm.domain.model.NativeSegment
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsr
import com.yasinjahantigh.logarhythm.domain.model.NativeTinyAsrProvider
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrManifest
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class LyricsSyncManagerImplTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun gzip(raw: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(raw) }
        return out.toByteArray()
    }

    private fun modelStore(): TinyAsrModelStore {
        val dir = temp.newFolder("model")
        val model = TinyAsrManifest.EN_FA
        val store = FileTinyAsrModelStore(dir, model)
        store.asrFile().writeBytes(gzip(ByteArray(64) { 1 }))
        store.vadFile().writeBytes(gzip(ByteArray(32) { 2 }))
        return store
    }

    private fun manager(segments: List<NativeSegment>): LyricsSyncManagerImpl = LyricsSyncManagerImpl(
        modelDownloader = ModelDownloader(OkHttpClient()),
        pcmExtractor = object : PcmExtractor {
            override suspend fun extractFullPcm(track: Track): FloatArray = FloatArray(320) { 0.1f }
            override suspend fun extractPcmRange(track: Track, startMs: Long, durationMs: Long?): FloatArray? =
                FloatArray(320)
        },
        modelStore = modelStore(),
        nativeProvider = object : NativeTinyAsrProvider {
            override fun isAvailable(): Boolean = true
            override fun provide(): NativeTinyAsr = NativeTinyAsr { _, _, _, _, _, _ -> segments }
        }
    )

    private fun track(): Track = Track(
        id = "local:1",
        title = "Test",
        artist = "Artist",
        album = "Album",
        durationMs = 2_000L,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "file:///tmp/test.mp3"
    )

    @Test
    fun `syncExistingLyrics removes section headers from the generated lrc`() = runBlocking {
        val segments = listOf(
            NativeSegment("hello", 0.0, 0.4),
            NativeSegment("world", 0.4, 0.8),
            NativeSegment("again", 1.5, 1.9)
        )
        val result = manager(segments).syncExistingLyrics(track(), "[Verse]\nhello world\n[Chorus]\nagain")

        assertTrue(result is LyricsSyncResult.Success)
        val success = result as LyricsSyncResult.Success
        assertFalse(success.approximate)
        assertEquals(
            listOf("hello world", "again"),
            success.result.lines.map { it.originalText }
        )
        val parsed = LrcParser.parse(success.lrcContent)
        assertEquals(
            listOf("hello world", "again"),
            parsed.lines.map { it.text }
        )
    }

    @Test
    fun `syncExistingLyrics saves an approximate sync when the transcript timeline covers misheard lines`() = runBlocking {
        val segments = listOf(
            NativeSegment("hello", 0.0, 0.2),
            NativeSegment("zzzzz", 0.3, 0.5),
            NativeSegment("qqqqq", 0.6, 0.8),
            NativeSegment("xxxxx", 0.9, 1.1),
            NativeSegment("vvvvv", 1.2, 1.4),
            NativeSegment("bbbbb", 1.5, 1.7)
        )
        val result = manager(segments).syncExistingLyrics(
            track(),
            "hello world\nfoo bar\nbaz qux\nnope nope"
        )

        assertTrue(result is LyricsSyncResult.Success)
        val success = result as LyricsSyncResult.Success
        assertTrue(success.approximate)
        assertEquals(4, success.result.lines.size)
        assertEquals(
            listOf("hello world", "foo bar", "baz qux", "nope nope"),
            success.result.lines.map { it.originalText }
        )
        val parsed = LrcParser.parse(success.lrcContent)
        assertEquals(4, parsed.lines.size)
        val timestamps = parsed.lines.map { it.timestampMs }
        assertEquals(timestamps.sorted(), timestamps)
    }

    @Test
    fun `syncExistingLyrics fails instead of returning blank lrc when no line matches`() = runBlocking {
        val result = manager(listOf(NativeSegment("unrelated", 0.0, 0.4)))
            .syncExistingLyrics(track(), "hello world")

        assertTrue(result is LyricsSyncResult.Failure)
        assertEquals(LyricsSyncErrors.NO_ALIGNMENT, (result as LyricsSyncResult.Failure).error)
    }

    @Test
    fun `syncExistingLyrics rejects an alignment with too little confident text`() = runBlocking {
        val result = manager(listOf(NativeSegment("hello", 0.0, 0.4))).syncExistingLyrics(
            track(),
            "hello world\nfoo bar\nbaz qux\nnope nope"
        )

        assertTrue(result is LyricsSyncResult.Failure)
        assertEquals(LyricsSyncErrors.LOW_CONFIDENCE, (result as LyricsSyncResult.Failure).error)
    }

    @Test
    fun `syncExistingLyrics drops website boilerplate and section headers`() = runBlocking {
        val segments = listOf(
            NativeSegment("hello", 0.0, 0.4),
            NativeSegment("world", 0.4, 0.8),
            NativeSegment("again", 1.5, 1.9)
        )
        val result = manager(segments).syncExistingLyrics(
            track(),
            "متن آهنگ «Test» از Artist\n[قسمت 1: خواننده]\nhello world\n[همخوان: خواننده]\nagain"
        )

        assertTrue(result is LyricsSyncResult.Success)
        val success = result as LyricsSyncResult.Success
        assertEquals(
            listOf("hello world", "again"),
            success.result.lines.map { it.originalText }
        )
        assertFalse(success.lrcContent.contains("متن آهنگ"))
        assertFalse(success.lrcContent.contains("خواننده"))
    }

    @Test
    fun `syncExistingLyrics accepts approximate sync when two strong anchors exist despite sparse transcript`() = runBlocking {
        // 10 lines, only 2 lines recognized strongly (20% positioned, < 40% coverage, < 10 speech tokens)
        val segments = listOf(
            NativeSegment("hello", 0.0, 0.2),
            NativeSegment("world", 0.2, 0.4),
            NativeSegment("final", 8.0, 8.3),
            NativeSegment("line", 8.3, 8.6)
        )
        val lyrics = (listOf("hello world") + List(8) { "unrecognized verse $it" } + listOf("final line"))
            .joinToString("\n")
        val result = manager(segments).syncExistingLyrics(track().copy(durationMs = 10_000L), lyrics)

        assertTrue(result is LyricsSyncResult.Success)
        val success = result as LyricsSyncResult.Success
        assertTrue(success.approximate)
        assertEquals(10, LrcParser.parse(success.lrcContent).lines.size)
    }

    @Test
    fun `syncExistingLyrics surfaces native loadError when engine is unavailable`() = runBlocking {
        val managerWithLoadError = LyricsSyncManagerImpl(
            modelDownloader = ModelDownloader(OkHttpClient()),
            pcmExtractor = object : PcmExtractor {
                override suspend fun extractFullPcm(track: Track): FloatArray = FloatArray(320) { 0.1f }
                override suspend fun extractPcmRange(track: Track, startMs: Long, durationMs: Long?): FloatArray? =
                    FloatArray(320)
            },
            modelStore = modelStore(),
            nativeProvider = object : NativeTinyAsrProvider {
                override fun isAvailable(): Boolean = false
                override fun provide(): NativeTinyAsr? = null
                override fun loadError(): String = "Failed to load tinyasr.dll: missing dependency"
            }
        )

        val result = managerWithLoadError.syncExistingLyrics(track(), "hello world")
        assertTrue(result is LyricsSyncResult.Failure)
        assertEquals(
            "Failed to load tinyasr.dll: missing dependency",
            (result as LyricsSyncResult.Failure).error
        )
    }
}
