package com.yasinjahantigh.logarhythm.data.model

import com.yasinjahantigh.logarhythm.domain.download.DownloadPipelineException
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.TinyAsrModel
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
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Test seam: tests override this with a no-op to exercise the local MockWebServer over plain HTTP. */
internal var urlValidator: (String) -> Unit = ::validatePublicHttpUrl

private const val BUFFER_BYTES = 64 * 1024
private const val USER_AGENT = "LogaRhythm-ModelDownloader/1.0"

internal fun validatePublicHttpUrl(rawUrl: String) {
    val uri = runCatching { URI(rawUrl.trim()) }.getOrNull()
        ?: throw DownloadPipelineException(DownloadErrorKind.CONTENT, "Invalid model URL.")
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    if (scheme != "https") {
        throw DownloadPipelineException(
            DownloadErrorKind.CONTENT,
            "Only https model links are allowed."
        )
    }
    val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
    if (host.isBlank() || host == "localhost" || host.endsWith(".local")) {
        throw DownloadPipelineException(
            DownloadErrorKind.CONTENT,
            "Private host links are blocked."
        )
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
        throw DownloadPipelineException(
            DownloadErrorKind.CONTENT,
            "Private network links are blocked."
        )
    }
}

/**
 * Downloads a pinned tinyasr model for the local lyrics-sync engine.
 *
 * Flow per model: HTTPS to a pinned URL -> stream into `.part` -> verify bytes and SHA-256 ->
 * atomic rename into [targetDir]. Downloads are always user-triggered (the caller's button is the
 * gate); Wi-Fi guidance and progress display are the UI's job. Stale `.part` files from a killed
 * run are discarded so a retry always starts cleanly.
 */
@Singleton
class ModelDownloader @Inject constructor(
    client: OkHttpClient
) {
    private val modelClient = client.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val runningCalls = ConcurrentHashMap<String, okhttp3.Call>()

    /**
     * Downloads [model] into [targetDir]. Returns the model directory containing both files.
     * Throws [DownloadPipelineException] (or [CancellationException]) on failure.
     */
    suspend fun download(
        model: TinyAsrModel,
        targetDir: File,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        urlValidator(model.asrUrl)
        urlValidator(model.vadUrl)

        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw DownloadPipelineException(
                DownloadErrorKind.STORAGE,
                "Cannot create model directory: ${targetDir.absolutePath}"
            )
        }

        // usableSpace is unreliable on some Android builds (returns 0); only enforce when known.
        val required = model.totalSizeBytes
        val usable = targetDir.usableSpace
        if (usable > 0 && usable < required * 11 / 10) {
            throw DownloadPipelineException(
                DownloadErrorKind.STORAGE,
                "Not enough free space: $required bytes needed, $usable available."
            )
        }

        val steps = listOf(
            Step(model.asrUrl.substringAfterLast('/'), model.asrUrl, model.asrSizeBytes, model.asrSha256),
            Step(model.vadUrl.substringAfterLast('/'), model.vadUrl, model.vadSizeBytes, model.vadSha256)
        )

        var completed = 0L
        try {
            for (i in steps.indices) {
                val step = steps[i]
                onProgress(
                    (completed.toFloat() / required).coerceIn(0f, 0.99f),
                    "[model ${model.id}] step ${i + 1}/${steps.size}"
                )

                val part = File(targetDir, step.fileName + ".part")
                part.delete()
                val bytes = downloadOne(step, targetDir, model.id) { written ->
                    val ratio = (completed + written).toFloat() / required
                    onProgress(ratio.coerceIn(0f, 0.99f), "[model ${model.id}] downloading ${step.fileName}")
                }

                if (bytes != step.expectedSize) {
                    part.delete()
                    throw DownloadPipelineException(
                        DownloadErrorKind.CONTENT,
                        "Size mismatch for ${step.fileName}: got $bytes bytes, expected ${step.expectedSize}."
                    )
                }
                val digest = sha256Hex(part)
                if (!digest.equals(step.sha256, ignoreCase = true)) {
                    part.delete()
                    throw DownloadPipelineException(
                        DownloadErrorKind.CONTENT,
                        "Checksum failed for ${step.fileName}: got $digest, expected ${step.sha256}."
                    )
                }

                val target = File(targetDir, step.fileName)
                target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                completed += bytes
            }
        } catch (cancelled: CancellationException) {
            targetDir.listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
            throw cancelled
        } catch (pipeline: DownloadPipelineException) {
            targetDir.listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
            throw pipeline
        } catch (error: IOException) {
            targetDir.listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
            throw DownloadPipelineException(
                DownloadErrorKind.NETWORK,
                error.message ?: "Model download failed.",
                error
            )
        }

        onProgress(1f, "[model ${model.id}] installed")
        targetDir
    }

    fun cancel(modelId: String) {
        runningCalls.remove(modelId)?.cancel()
    }

    private data class Step(
        val fileName: String,
        val url: String,
        val expectedSize: Long,
        val sha256: String
    )

    private suspend fun downloadOne(
        step: Step,
        targetDir: File,
        modelId: String,
        onBytes: (Long) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val target = File(targetDir, step.fileName + ".part")
        val request = Request.Builder()
            .url(step.url)
            .header("Accept", "*/*")
            .header("User-Agent", USER_AGENT)
            .build()
        val call = modelClient.newCall(request)
        runningCalls[modelId] = call
        try {
            call.execute().use { response ->
                urlValidator(response.request.url.toString())
                if (!response.isSuccessful) {
                    val kind = if (response.code >= 500 || response.code == 429) {
                        DownloadErrorKind.NETWORK
                    } else {
                        DownloadErrorKind.CONTENT
                    }
                    throw DownloadPipelineException(
                        kind,
                        "Model download failed (HTTP ${response.code})."
                    )
                }
                val body = response.body
                    ?: throw DownloadPipelineException(
                        DownloadErrorKind.CONTENT,
                        "Server returned an empty file."
                    )

                var written = 0L
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            written += read
                            if (written > step.expectedSize * 2) {
                                target.delete()
                                throw DownloadPipelineException(
                                    DownloadErrorKind.CONTENT,
                                    "${step.fileName} exceeded its expected size."
                                )
                            }
                            output.write(buffer, 0, read)
                            onBytes(written)
                        }
                    }
                }

                if (written <= 0L) {
                    target.delete()
                    throw DownloadPipelineException(
                        DownloadErrorKind.CONTENT,
                        "Server returned an empty file."
                    )
                }
                written
            }
        } catch (cancelled: CancellationException) {
            target.delete()
            throw cancelled
        } catch (pipeline: DownloadPipelineException) {
            target.delete()
            throw pipeline
        } catch (error: IOException) {
            target.delete()
            throw DownloadPipelineException(
                DownloadErrorKind.NETWORK,
                error.message ?: "Model download failed.",
                error
            )
        } finally {
            runningCalls.remove(modelId)
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02X".format(it) }
    }
}
