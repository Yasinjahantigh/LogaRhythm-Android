package com.yasinjahantigh.logarhythm.data.download

import com.yasinjahantigh.logarhythm.core.logging.SharedLog
import com.yasinjahantigh.logarhythm.domain.download.DownloadPipelineException
import com.yasinjahantigh.logarhythm.domain.download.DownloadTitleParser
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads direct audio URLs discovered via the in-app Web Music Browser.
 * Enforces scheme/host safety checks, size bounds, HTML-page rejection, and real audio probing.
 */
@Singleton
class DirectWebDownloader @Inject constructor(
    client: OkHttpClient,
    private val audioFileValidator: AudioFileValidator
) {
    constructor(client: OkHttpClient) : this(client, JvmAudioFileValidator)
    private val audioClient = client.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.MINUTES)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val runningCalls = ConcurrentHashMap<String, okhttp3.Call>()

    suspend fun download(
        downloadUrl: String,
        downloadId: String,
        workspace: File,
        onProgress: (Float, Long, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        validatePublicHttpUrl(downloadUrl)

        val safeName = DownloadTitleParser.sanitizeFileName(downloadId.ifBlank { "web_audio" })
        val target = File(workspace, "$safeName.part")
        target.delete()

        try {
            val contentType = downloadTo(target, downloadUrl, downloadId, onProgress)

            if (looksLikeHtmlDocument(target)) {
                target.delete()
                throw DownloadPipelineException(
                    DownloadErrorKind.CONTENT,
                    "The selected link returned a web page instead of an audio file."
                )
            }
            if (!audioFileValidator.isUsable(target)) {
                target.delete()
                throw DownloadPipelineException(
                    DownloadErrorKind.CONTENT,
                    "The downloaded file is not playable audio."
                )
            }

            val extension = resolveExtension(target, downloadUrl, contentType)
            val result = File(workspace, "$safeName.$extension")
            result.delete()
            if (!target.renameTo(result)) {
                target.copyTo(result, overwrite = true)
                target.delete()
            }
            result
        } catch (cancelled: CancellationException) {
            target.delete()
            throw cancelled
        } catch (error: DownloadPipelineException) {
            target.delete()
            throw error
        }
    }

    fun cancel(downloadId: String) {
        runningCalls.remove(downloadId)?.cancel()
    }

    private suspend fun downloadTo(
        target: File,
        url: String,
        downloadId: String,
        onProgress: (Float, Long, String) -> Unit
    ): String? {
        val originReferer = runCatching {
            val parsed = URI(url)
            if (!parsed.scheme.isNullOrBlank() && !parsed.host.isNullOrBlank()) {
                "${parsed.scheme}://${parsed.host}/"
            } else null
        }.getOrNull()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "audio/*,*/*")
            .header("User-Agent", BROWSER_USER_AGENT)
            .apply {
                if (originReferer != null) header("Referer", originReferer)
            }
            .build()
        val call = audioClient.newCall(request)
        runningCalls[downloadId] = call
        try {
            call.execute().use { response ->
                // Validate final redirected host too so open redirects cannot target private networks.
                validatePublicHttpUrl(response.request.url.toString())

                if (!response.isSuccessful) {
                    val kind = if (response.code >= 500 || response.code == 429) {
                        DownloadErrorKind.NETWORK
                    } else {
                        DownloadErrorKind.CONTENT
                    }
                    throw DownloadPipelineException(
                        kind,
                        "Web download failed (HTTP ${response.code})."
                    ).also {
                        SharedLog.w("WebDirect", "HTTP ${response.code} id=$downloadId")
                    }
                }

                val contentType = response.header("Content-Type")?.lowercase(Locale.ROOT)
                if (contentType != null && (contentType.contains("text/html") || contentType.contains("application/xhtml"))) {
                    throw DownloadPipelineException(
                        DownloadErrorKind.CONTENT,
                        "The selected link returned an HTML page instead of audio."
                    )
                }

                val body = response.body
                    ?: throw DownloadPipelineException(
                        DownloadErrorKind.CONTENT,
                        "Server returned an empty file."
                    )
                val expected = body.contentLength().takeIf { it > 0 }
                if (expected != null && expected > MAX_FILE_BYTES) {
                    throw DownloadPipelineException(
                        DownloadErrorKind.STORAGE,
                        "Audio file exceeds the 120 MB safety limit."
                    )
                }

                onProgress(0f, 0L, "[download] Web")
                var written = 0L
                var lastPercent = -1
                val startedAt = System.nanoTime() / 1_000_000L

                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            written += read
                            if (written > MAX_FILE_BYTES) {
                                throw DownloadPipelineException(
                                    DownloadErrorKind.STORAGE,
                                    "Audio file exceeds the 120 MB safety limit."
                                )
                            }
                            output.write(buffer, 0, read)
                            if (expected != null && expected > 0L) {
                                val percent = (written * 100 / expected).toInt().coerceIn(0, 99)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    val elapsed = ((System.nanoTime() / 1_000_000L) - startedAt).coerceAtLeast(1L)
                                    val remaining = (expected - written).coerceAtLeast(0L)
                                    val eta = (remaining * elapsed / written.coerceAtLeast(1L)) / 1000L
                                    onProgress(percent.toFloat(), eta, "[download] $percent%")
                                }
                            }
                        }
                    }
                }

                if (written <= 0L) {
                    throw DownloadPipelineException(
                        DownloadErrorKind.CONTENT,
                        "Server returned an empty file."
                    )
                }
                return contentType
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (pipeline: DownloadPipelineException) {
            throw pipeline
        } catch (error: IOException) {
            throw DownloadPipelineException(
                DownloadErrorKind.NETWORK,
                error.message ?: "Direct web download failed.",
                error
            )
        } finally {
            runningCalls.remove(downloadId)
        }
    }

    private fun looksLikeHtmlDocument(file: File): Boolean {
        val buf = ByteArray(128)
        val count = runCatching { file.inputStream().use { it.read(buf) } }.getOrDefault(0)
        if (count <= 0) return false
        val head = String(buf, 0, count, Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
        return head.startsWith("<!doctype html") || head.startsWith("<html") || head.startsWith("<?xml")
    }

    private fun resolveExtension(file: File, url: String, contentType: String?): String {
        val urlExt = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (urlExt in AUDIO_EXTENSIONS) return urlExt

        if (contentType != null) {
            when {
                contentType.contains("mpeg") || contentType.contains("mp3") -> return "mp3"
                contentType.contains("mp4") || contentType.contains("m4a") -> return "m4a"
                contentType.contains("flac") -> return "flac"
                contentType.contains("ogg") -> return "ogg"
                contentType.contains("opus") -> return "opus"
                contentType.contains("aac") -> return "aac"
                contentType.contains("webm") -> return "webm"
            }
        }

        val header = ByteArray(12)
        val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
        if (read >= 4) {
            val magic = { start: Int, end: Int -> String(header, start, end - start, Charsets.ISO_8859_1) }
            when {
                magic(0, 4) == "fLaC" -> return "flac"
                magic(0, 4) == "OggS" -> return "ogg"
                read >= 8 && magic(4, 8) == "ftyp" -> return "m4a"
                magic(0, 3) == "ID3" -> return "mp3"
                header[0] == 0xFF.toByte() && (header[1].toInt() and 0xE0) == 0xE0 -> return "mp3"
            }
        }
        return "mp3"
    }

    companion object {
        private const val BUFFER_BYTES = 64 * 1024
        private const val MAX_FILE_BYTES = 120L * 1024L * 1024L
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "webm")

        fun isAudioUrl(rawUrl: String): Boolean {
            val lower = rawUrl.trim().lowercase(Locale.ROOT)
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
            val pathOnly = lower.substringBefore('?').substringBefore('#')
            val ext = pathOnly.substringAfterLast('.', "")
            return ext in AUDIO_EXTENSIONS || ext == "wav"
        }

        fun validatePublicHttpUrl(rawUrl: String) {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull()
                ?: throw DownloadPipelineException(DownloadErrorKind.CONTENT, "Invalid audio URL.")
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") {
                throw DownloadPipelineException(DownloadErrorKind.CONTENT, "Only http/https audio links are allowed.")
            }
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            if (host.isBlank() || host == "localhost" || host.endsWith(".local")) {
                throw DownloadPipelineException(DownloadErrorKind.CONTENT, "Private host links are blocked.")
            }
            val blocked = runCatching {
                InetAddress.getAllByName(host).any { addr ->
                    addr.isAnyLocalAddress ||
                        addr.isLoopbackAddress ||
                        addr.isLinkLocalAddress ||
                        addr.isSiteLocalAddress ||
                        addr.isMulticastAddress
                }
            }.getOrDefault(false)
            if (blocked) {
                throw DownloadPipelineException(DownloadErrorKind.CONTENT, "Private network links are blocked.")
            }
        }
    }
}
