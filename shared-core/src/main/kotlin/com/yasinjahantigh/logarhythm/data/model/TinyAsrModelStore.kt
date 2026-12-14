package com.yasinjahantigh.logarhythm.data.model

import com.yasinjahantigh.logarhythm.domain.model.TinyAsrModel
import java.io.File

/**
 * Where the downloaded tinyasr model files live on disk.
 *
 * The app decides the concrete directory (Android: app-private files dir; desktop: a
 * user-data folder), shared-core only needs to know the two file names and whether the
 * model is installed.
 */
interface TinyAsrModelStore {

    /** Directory that holds the downloaded model files. */
    val directory: File

    /** The gzip-compressed ASR model file (e.g. `en-fa.tzf.gz`). */
    fun asrFile(): File

    /** The gzip-compressed VAD model file (e.g. `silero_vad.onnx.gz`). */
    fun vadFile(): File

    /** True when both model files are present and non-empty. */
    fun isInstalled(): Boolean
}

/**
 * Default [TinyAsrModelStore] rooted at a directory, using the file names derived from the
 * pinned model URLs so the downloader and the engine always agree.
 */
class FileTinyAsrModelStore(
    override val directory: File,
    private val model: TinyAsrModel
) : TinyAsrModelStore {

    override fun asrFile(): File = File(directory, fileName(model.asrUrl))

    override fun vadFile(): File = File(directory, fileName(model.vadUrl))

    override fun isInstalled(): Boolean {
        val asr = asrFile()
        val vad = vadFile()
        return asr.isFile && asr.length() > 0L && vad.isFile && vad.length() > 0L
    }

    private fun fileName(url: String): String = url.substringAfterLast('/').substringAfterLast('\\')
}
