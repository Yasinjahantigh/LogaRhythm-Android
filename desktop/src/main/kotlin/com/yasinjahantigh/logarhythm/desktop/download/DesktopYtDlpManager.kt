package com.yasinjahantigh.logarhythm.desktop.download

import com.yasinjahantigh.logarhythm.data.download.ExternalMusicSearchProvider
import com.yasinjahantigh.logarhythm.data.download.ExternalSearchOutcome
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.domain.download.DownloadPipelineException
import com.yasinjahantigh.logarhythm.domain.download.DownloadTitleParser
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class YtDlpStatus {
    NOT_INSTALLED,
    DOWNLOADING_BINARY,
    READY
}

/**
 * Manages on-demand download of the official `yt-dlp.exe` binary on Windows (or `yt-dlp` on Linux/macOS)
 * and wraps search & audio download invocations cleanly.
 */
class DesktopYtDlpManager(
    private val paths: DesktopPaths,
    baseClient: OkHttpClient
) : ExternalMusicSearchProvider {

    private val client = baseClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val installMutex = Mutex()
    private val _status = MutableStateFlow(
        if (paths.ytDlpExecutable.isFile && paths.ytDlpExecutable.length() > 100_000L) {
            YtDlpStatus.READY
        } else {
            YtDlpStatus.NOT_INSTALLED
        }
    )
    val status: StateFlow<YtDlpStatus> = _status.asStateFlow()

    suspend fun ensureBinary(onProgress: (Int) -> Unit = {}): File = withContext(Dispatchers.IO) {
        val exe = paths.ytDlpExecutable
        if (exe.isFile && exe.length() > 100_000L) {
            _status.value = YtDlpStatus.READY
            return@withContext exe
        }
        installMutex.withLock {
            if (exe.isFile && exe.length() > 100_000L) {
                _status.value = YtDlpStatus.READY
                return@withLock exe
            }
            _status.value = YtDlpStatus.DOWNLOADING_BINARY
            paths.binDir.mkdirs()
            val url = if (DesktopPaths.isWindows()) {
                "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe"
            } else {
                "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp"
            }
            val tmp = File(paths.binDir, "${exe.name}.part")
            tmp.delete()
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "LogaRhythm-Desktop/1.0")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw DownloadPipelineException(
                            DownloadErrorKind.NETWORK,
                            "Failed to download yt-dlp (HTTP ${resp.code})."
                        )
                    }
                    val body = resp.body ?: throw DownloadPipelineException(
                        DownloadErrorKind.NETWORK,
                        "Empty yt-dlp download response."
                    )
                    val total = body.contentLength()
                    var written = 0L
                    body.byteStream().use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                written += n
                                if (total > 0L) {
                                    onProgress(((written * 100L) / total).toInt().coerceIn(0, 100))
                                }
                            }
                        }
                    }
                }
                if (!DesktopPaths.isWindows()) {
                    runCatching { tmp.setExecutable(true) }
                }
                exe.delete()
                if (!tmp.renameTo(exe)) {
                    tmp.copyTo(exe, overwrite = true)
                    tmp.delete()
                }
                _status.value = YtDlpStatus.READY
                exe
            } catch (c: CancellationException) {
                tmp.delete()
                _status.value = YtDlpStatus.NOT_INSTALLED
                throw c
            } catch (e: Exception) {
                tmp.delete()
                _status.value = YtDlpStatus.NOT_INSTALLED
                if (e is DownloadPipelineException) throw e
                throw DownloadPipelineException(DownloadErrorKind.RUNTIME, e.message ?: "yt-dlp install failed", e)
            }
        }
    }

    override suspend fun search(query: String, sources: Set<DownloadSource>): ExternalSearchOutcome =
        withContext(Dispatchers.IO) {
            if (!paths.ytDlpExecutable.isFile) {
                return@withContext ExternalSearchOutcome(emptyList(), null)
            }
            val src = sources.firstOrNull() ?: DownloadSource.YOUTUBE
            val prefix = if (src == DownloadSource.SOUNDCLOUD) "scsearch8:" else "ytsearch8:"
            runSearch(prefix + query, src)
        }

    override suspend fun searchSoundCloud(query: String): List<DownloadSearchResult> =
        searchSoundCloudOutcome(query).results

    override suspend fun searchSoundCloudOutcome(query: String): ExternalSearchOutcome =
        withContext(Dispatchers.IO) {
            if (!paths.ytDlpExecutable.isFile) {
                return@withContext ExternalSearchOutcome(emptyList(), null)
            }
            runSearch("scsearch8:$query", DownloadSource.SOUNDCLOUD)
        }

    private fun runSearch(searchTerm: String, source: DownloadSource): ExternalSearchOutcome {
        return try {
            val pb = ProcessBuilder(
                paths.ytDlpExecutable.absolutePath,
                "--dump-json",
                "--flat-playlist",
                "--no-warnings",
                searchTerm
            )
            pb.redirectErrorStream(false)
            val proc = pb.start()
            val stdout = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
            proc.waitFor(20, TimeUnit.SECONDS)
            if (proc.isAlive) proc.destroyForcibly()

            val results = stdout.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("{") }
                .mapNotNull { line ->
                    runCatching {
                        val obj = JSONObject(line)
                        val id = obj.optString("id").trim().ifBlank { return@runCatching null }
                        val rawTitle = obj.optString("title").trim().ifBlank { return@runCatching null }
                        val uploader = obj.optString("uploader").ifBlank { obj.optString("channel") }
                        val (artist, title) = DownloadTitleParser.parse(rawTitle, uploader)
                        val durationSec = obj.optDouble("duration", 0.0)
                        val durationMs = if (durationSec > 0) (durationSec * 1000.0).toLong() else 0L
                        val url = obj.optString("webpage_url").ifBlank { obj.optString("url") }
                            .ifBlank {
                                if (source == DownloadSource.YOUTUBE) "https://www.youtube.com/watch?v=$id"
                                else return@runCatching null
                            }
                        val thumb = obj.optString("thumbnail").takeIf { it.startsWith("http") }
                        DownloadSearchResult(
                            id = id,
                            title = title.ifBlank { rawTitle },
                            artist = artist.ifBlank { uploader },
                            source = source,
                            url = url,
                            durationMs = durationMs,
                            thumbnailUrl = thumb,
                            kind = DownloadResultKind.TRACK
                        )
                    }.getOrNull()
                }
                .toList()
            ExternalSearchOutcome(results, null)
        } catch (e: IOException) {
            ExternalSearchOutcome(emptyList(), DownloadErrorKind.NETWORK)
        } catch (_: Exception) {
            ExternalSearchOutcome(emptyList(), DownloadErrorKind.RUNTIME)
        }
    }

    suspend fun downloadAudio(
        url: String,
        outputBaseName: String,
        workspace: File,
        onProgress: (Float, Long, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val exe = ensureBinary { pct ->
            onProgress(pct * 0.15f, 0L, "Downloading yt-dlp... $pct%")
        }
        workspace.mkdirs()
        val safeBase = DownloadTitleParser.sanitizeFileName(outputBaseName.ifBlank { "track" })
        val template = File(workspace, "$safeBase.%(ext)s").absolutePath
        val pb = ProcessBuilder(
            exe.absolutePath,
            "--no-playlist",
            "--newline",
            "-f", "bestaudio[ext=m4a]/bestaudio[ext=mp3]/bestaudio/best",
            "-o", template,
            url
        )
        pb.redirectErrorStream(true)
        val proc = pb.start()
        val progressRegex = Regex("""(\d+(?:\.\d+)?)%""")
        val lines = ArrayList<String>()
        try {
            proc.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    lines += line
                    val m = progressRegex.find(line)
                    if (m != null) {
                        val pct = m.groupValues[1].toFloatOrNull()?.coerceIn(0f, 100f) ?: 0f
                        onProgress(pct, 0L, line)
                    }
                }
            }
            val code = proc.waitFor()
            if (code != 0) {
                val tail = lines.takeLast(3).joinToString(" | ")
                val kind = com.yasinjahantigh.logarhythm.domain.download.DownloadErrorClassifier.classify(tail)
                val finalKind = if (kind == DownloadErrorKind.UPDATE &&
                    !com.yasinjahantigh.logarhythm.domain.download.DownloadErrorClassifier.isBotOrSignInError(tail)
                ) {
                    DownloadErrorKind.CONTENT
                } else if (kind == DownloadErrorKind.UNKNOWN) {
                    DownloadErrorKind.NETWORK
                } else {
                    kind
                }
                throw DownloadPipelineException(
                    finalKind,
                    tail.ifBlank { "yt-dlp exited with code $code" }
                )
            }
        } catch (c: CancellationException) {
            proc.destroyForcibly()
            throw c
        }

        val produced = workspace.listFiles()
            ?.filter { it.isFile && it.nameWithoutExtension == safeBase && !it.name.endsWith(".part") }
            ?.maxByOrNull { it.lastModified() }
            ?: throw DownloadPipelineException(DownloadErrorKind.CONTENT, "yt-dlp produced no audio file.")
        produced
    }
}
