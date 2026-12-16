package com.yasinjahantigh.logarhythm.desktop.openwith

import com.yasinjahantigh.logarhythm.data.audio.TrackerWavRenderer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import com.yasinjahantigh.logarhythm.desktop.library.DesktopAudioScanner
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * Turns a file handed over by Windows ("Open with LogaRhythm") into a playable track.
 *
 * Tracker modules are rendered to a cached WAV because the normal desktop engines only decode
 * MP3/M4A/AAC/WAV/FLAC/OGG. Everything else goes through the regular library scanner so tags and
 * embedded artwork behave exactly like a track that came from a music folder.
 */
class DesktopIncomingAudio(
    private val paths: DesktopPaths,
    private val scanner: DesktopAudioScanner,
    private val trackerArtistLabel: (String) -> String = { "$it tracker module" }
) {

    data class Opened(
        val sourceFile: File,
        val track: Track,
        val isTracker: Boolean,
        val canAddToLibrary: Boolean
    )

    private val trackerDir = File(paths.dataDir, "tracker-renders").apply { mkdirs() }
    private val artworkDir = File(paths.dataDir, "tracker-art").apply { mkdirs() }

    /** Returns null when the file is not something LogaRhythm can play. */
    suspend fun inspect(file: File): Opened? = withContext(Dispatchers.IO) {
        if (!file.isFile) return@withContext null
        val extension = file.extension.lowercase()
        runCatching {
            when {
                extension in TrackerWavRenderer.EXTENSIONS -> openTracker(file)
                extension in DesktopAudioScanner.SUPPORTED_EXTENSIONS -> openAudio(file)
                else -> null
            }
        }.getOrNull()
    }

    private fun openAudio(file: File): Opened {
        val record = scanner.scanSingleFile(file)
        return Opened(
            sourceFile = file,
            track = record.track,
            isTracker = false,
            canAddToLibrary = true
        )
    }

    private fun openTracker(file: File): Opened? {
        val bytes = file.readBounded(TrackerWavRenderer.MAX_MODULE_BYTES) ?: return null
        if (bytes.isEmpty()) return null

        val label = TrackerWavRenderer.formatLabel(file.name)
        val stamp = Integer.toHexString(file.absolutePath.lowercase().hashCode())
        val wav = File(trackerDir, "tracker-$stamp.wav")
        val rendered = TrackerWavRenderer.render(bytes, wav, file.nameWithoutExtension)

        val artwork = createArtwork(
            title = rendered.title,
            label = label,
            seed = file.absolutePath.lowercase()
        )
        pruneTrackerRenders()

        val track = Track(
            id = "tracker:$stamp",
            title = rendered.title,
            artist = trackerArtistLabel(label),
            album = "",
            durationMs = rendered.durationMs,
            artworkUri = artwork,
            sourceType = SourceType.LOCAL,
            uri = wav.toURI().toString(),
            filePath = wav.absolutePath,
            folder = file.parentFile?.name.orEmpty()
        )
        return Opened(
            sourceFile = file,
            track = track,
            isTracker = true,
            canAddToLibrary = false
        )
    }

    /**
     * Copies the file into `Music/LogaRhythm` so it survives the dialog. Tracker modules never
     * reach this path (they are only played), matching how Android handles them.
     */
    suspend fun importToLibrary(opened: Opened): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(paths.defaultMusicDir, "LogaRhythm").apply { mkdirs() }
            val target = uniqueTarget(dir, opened.sourceFile.name)
            opened.sourceFile.copyTo(target, overwrite = false)
            target
        }.getOrNull()
    }

    private fun uniqueTarget(dir: File, name: String): File {
        val base = name.substringBeforeLast('.')
        val extension = name.substringAfterLast('.', "")
        var candidate = File(dir, name)
        var index = 2
        while (candidate.exists()) {
            val suffix = if (extension.isEmpty()) "" else ".$extension"
            candidate = File(dir, "$base ($index)$suffix")
            index++
        }
        return candidate
    }

    private fun File.readBounded(limit: Int): ByteArray? {
        if (length() <= 0L || length() > limit) return null
        return readBytes()
    }

    private fun pruneTrackerRenders() {
        val cutoff = System.currentTimeMillis() - RENDER_RETENTION_MS
        trackerDir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) runCatching { file.delete() }
        }
    }

    private fun createArtwork(title: String, label: String, seed: String): String? = runCatching {
        val file = File(artworkDir, "tracker-${Integer.toHexString(seed.hashCode())}-${label.lowercase()}.png")
        if (file.isFile && file.length() > 0L) return@runCatching file.absolutePath

        val size = 640
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            val hue = (abs(seed.hashCode()) % 360) / 360f
            val top = Color.getHSBColor(hue, 0.55f, 0.32f)
            val bottom = Color.getHSBColor((hue + 0.12f) % 1f, 0.72f, 0.62f)
            g.paint = GradientPaint(0f, 0f, top, size.toFloat(), size.toFloat(), bottom)
            g.fillRect(0, 0, size, size)

            g.color = Color(255, 255, 255, 26)
            g.stroke = BasicStroke(2f)
            var y = 42
            var step = 34
            while (y < size - 42) {
                g.drawLine(40, y, size - 40, y)
                y += step
                step = if (step > 34) 34 else step + 6
            }

            g.color = Color(255, 255, 255, 232)
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 190)
            val labelWidth = g.fontMetrics.stringWidth(label)
            g.drawString(label, (size - labelWidth) / 2, size / 2 + 60)

            g.color = Color(255, 255, 255, 205)
            g.font = Font(Font.SANS_SERIF, Font.PLAIN, 34)
            val oneLine = title.replace('\n', ' ').trim().ifEmpty { label }
            val clipped = if (oneLine.length > 34) oneLine.take(33) + "…" else oneLine
            val titleWidth = g.fontMetrics.stringWidth(clipped)
            g.drawString(clipped, (size - titleWidth) / 2, size - 56)
        } finally {
            g.dispose()
        }
        ImageIO.write(image, "png", file)
        file.absolutePath
    }.getOrNull()

    private companion object {
        const val RENDER_RETENTION_MS = 6L * 60L * 60L * 1000L
    }
}