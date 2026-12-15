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
    fun `syncExistingLyrics keeps section headers in the generated lrc`() = runBlocking {
        val segments = listOf(
            NativeSegment("hello", 0.0, 0.4),
            NativeSegment("world", 0.4, 0.8),
            NativeSegment("again", 1.5, 1.9)
        )
        val result = manager(segments).syncExistingLyrics(track(), "[Verse]\nhello world\n[Chorus]\nagain")

        assertTrue(result is LyricsSyncResult.Success)
        val success = result as LyricsSyncResult.Success
        assertEquals(
            listOf("[Verse]", "hello world", "[Chorus]", "again"),
            success.result.lines.map { it.originalText }
        )
        val parsed = LrcParser.parse(success.lrcContent)
        assertEquals(
            listOf("[Verse]", "hello world", "[Chorus]", "again"),
            parsed.lines.map { it.text }
        )
    }

    @Test
    fun `syncExistingLyrics fails instead of returning blank lrc when no line matches`() = runBlocking {
        val result = manager(listOf(NativeSegment("unrelated", 0.0, 0.4)))
            .syncExistingLyrics(track(), "hello world")

        assertTrue(result is LyricsSyncResult.Failure)
    }
}
