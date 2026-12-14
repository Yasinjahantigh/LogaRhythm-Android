package com.yasinjahantigh.logarhythm.data.model

import com.yasinjahantigh.logarhythm.domain.download.DownloadPipelineException
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrModel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class ModelDownloaderTest {
    private lateinit var server: MockWebServer
    private lateinit var targetDir: File
    private val progressLog = mutableListOf<Float>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        targetDir = createTempDir()
        urlValidator = { }
        progressLog.clear()
    }

    @After
    fun tearDown() {
        server.shutdown()
        urlValidator = ::validatePublicHttpUrl
        targetDir.deleteRecursively()
    }

    @Test
    fun `happy path downloads both files and verifies them`() = runBlocking {
        val asrBytes = ByteArray(12_345) { (it % 251).toByte() }
        val vadBytes = ByteArray(6_789) { (it % 173 + 1).toByte() }
        server.enqueue(MockResponse().setBody(bufferOf(asrBytes)))
        server.enqueue(MockResponse().setBody(bufferOf(vadBytes)))
        val model = testModel(asrBytes, vadBytes, asrSize = asrBytes.size.toLong(), vadSize = vadBytes.size.toLong())

        val result = ModelDownloader(OkHttpClient()).download(model, targetDir) { fraction, _ -> progressLog.add(fraction) }

        assertEquals(targetDir, result)
        val asrFile = File(targetDir, "en-fa.tzf.gz")
        val vadFile = File(targetDir, "silero_vad.onnx.gz")
        assertTrue(asrFile.exists())
        assertTrue(vadFile.exists())
        assertArrayEquals(asrBytes, asrFile.readBytes())
        assertArrayEquals(vadBytes, vadFile.readBytes())
        assertNull(targetDir.listFiles()?.firstOrNull { it.name.endsWith(".part") })
        assertTrue(progressLog.isNotEmpty())
        assertEquals(1f, progressLog.last(), 0.001f)
    }

    @Test
    fun `checksum mismatch cleans up and fails`() = runBlocking {
        val asrBytes = ByteArray(12_345) { (it % 251).toByte() }
        val vadBytes = ByteArray(6_789) { (it % 173 + 1).toByte() }
        val model = testModel(asrBytes, vadBytes, asrSize = asrBytes.size.toLong(), vadSize = vadBytes.size.toLong())
        server.enqueue(MockResponse().setBody(bufferOf(ByteArray(12_345) { 0x42 })))
        server.enqueue(MockResponse().setBody(bufferOf(vadBytes)))

        val thrown = runCatching {
            ModelDownloader(OkHttpClient()).download(model, targetDir) { _, _ -> }
        }.exceptionOrNull() as DownloadPipelineException

        assertNotNull(thrown)
        assertEquals(DownloadErrorKind.CONTENT, thrown!!.kind)
        assertEquals(0, targetDir.listFiles()?.size ?: 0)
    }

    @Test
    fun `size mismatch fails before installing anything`() = runBlocking {
        val asrBytes = ByteArray(1_000) { (it % 251).toByte() }
        val vadBytes = ByteArray(6_789) { (it % 173 + 1).toByte() }
        val model = testModel(asrBytes, vadBytes, asrSize = 2_000L, vadSize = vadBytes.size.toLong())
        server.enqueue(MockResponse().setBody(bufferOf(asrBytes)))
        server.enqueue(MockResponse().setBody(bufferOf(vadBytes)))

        val thrown = runCatching {
            ModelDownloader(OkHttpClient()).download(model, targetDir) { _, _ -> }
        }.exceptionOrNull() as DownloadPipelineException

        assertNotNull(thrown)
        assertEquals(DownloadErrorKind.CONTENT, thrown!!.kind)
        assertEquals(0, targetDir.listFiles()?.size ?: 0)
    }

    @Test
    fun `http 404 is rejected as content failure`() = runBlocking {
        val asrBytes = ByteArray(512) { 7 }
        val vadBytes = ByteArray(512) { 9 }
        val model = testModel(asrBytes, vadBytes, asrSize = asrBytes.size.toLong(), vadSize = vadBytes.size.toLong())
        server.enqueue(MockResponse().setResponseCode(404))

        val thrown = runCatching {
            ModelDownloader(OkHttpClient()).download(model, targetDir) { _, _ -> }
        }.exceptionOrNull() as DownloadPipelineException

        assertNotNull(thrown)
        assertEquals(DownloadErrorKind.CONTENT, thrown!!.kind)
    }

    @Test
    fun `http 500 is rejected as network failure`() = runBlocking {
        val asrBytes = ByteArray(512) { 7 }
        val vadBytes = ByteArray(512) { 9 }
        val model = testModel(asrBytes, vadBytes, asrSize = asrBytes.size.toLong(), vadSize = vadBytes.size.toLong())
        server.enqueue(MockResponse().setResponseCode(500))

        val thrown = runCatching {
            ModelDownloader(OkHttpClient()).download(model, targetDir) { _, _ -> }
        }.exceptionOrNull() as DownloadPipelineException

        assertNotNull(thrown)
        assertEquals(DownloadErrorKind.NETWORK, thrown!!.kind)
    }

    @Test
    fun `cancel without a running call is a no-op`() {
        val downloader = ModelDownloader(OkHttpClient())
        downloader.cancel("test")
        downloader.cancel("never-started")
    }

    @Test
    fun `plain http non-https URL is rejected`() {
        val thrown = runCatching { validatePublicHttpUrl("http://example.com/model.gz") }.exceptionOrNull() as? DownloadPipelineException
        assertNotNull(thrown)
        assertEquals(DownloadErrorKind.CONTENT, thrown!!.kind)
    }

    @Test
    fun `localhost URL is rejected`() {
        val thrown = runCatching { validatePublicHttpUrl("https://localhost/model.gz") }.exceptionOrNull() as? DownloadPipelineException
        assertNotNull(thrown)
        assertEquals(DownloadErrorKind.CONTENT, thrown!!.kind)
    }

    @Test
    fun `loopback URL is rejected`() {
        val thrown = runCatching { validatePublicHttpUrl("https://127.0.0.1/model.gz") }.exceptionOrNull() as? DownloadPipelineException
        assertNotNull(thrown)
        assertEquals(DownloadErrorKind.CONTENT, thrown!!.kind)
    }

    private fun testModel(
        asrBytes: ByteArray,
        vadBytes: ByteArray,
        asrSize: Long,
        vadSize: Long
    ): TinyAsrModel = TinyAsrModel(
        id = "test",
        languages = listOf("en", "fa"),
        displayName = "test",
        asrUrl = server.url("/en-fa.tzf.gz").toString(),
        vadUrl = server.url("/silero_vad.onnx.gz").toString(),
        asrSizeBytes = asrSize,
        vadSizeBytes = vadSize,
        asrSha256 = sha256Hex(asrBytes),
        vadSha256 = sha256Hex(vadBytes),
        tinyasrVersion = 8,
        modelCommitSha = "deadbeef",
        license = "GPL-3.0"
    )

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it) }

    private fun bufferOf(bytes: ByteArray): Buffer = Buffer().apply { write(bytes) }

    private fun createTempDir(): File {
        val dir = File(File(System.getProperty("java.io.tmpdir")), "model-download-test-" + System.nanoTime())
        dir.mkdirs()
        return dir
    }
}
