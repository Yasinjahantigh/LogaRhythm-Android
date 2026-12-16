package com.yasinjahantigh.logarhythm.core.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import java.io.File
import kotlin.math.abs

/**
 * Tracker modules ship without cover art, so a small generated cover keeps the player and the
 * notification from looking empty. The artwork is deterministic: the same file always gets the
 * same colours, which makes it recognisable in lists.
 */
internal object TrackerArtwork {

    private const val SIZE = 640

    fun create(
        context: Context,
        title: String,
        formatLabel: String,
        seed: String
    ): String? = runCatching {
        val dir = File(context.cacheDir, "incoming-art").apply { mkdirs() }
        val file = File(dir, "tracker-${Integer.toHexString(seed.hashCode())}-${formatLabel.lowercase()}.png")
        if (file.isFile && file.length() > 0L) return@runCatching Uri.fromFile(file).toString()

        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val hue = (abs(seed.hashCode()) % 360).toFloat()
        val top = Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.32f))
        val bottom = Color.HSVToColor(floatArrayOf((hue + 42f) % 360f, 0.72f, 0.62f))

        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, SIZE.toFloat(), SIZE.toFloat(),
                top, bottom, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), background)

        // Thin pattern rows: a quiet nod to the tracker pattern editor.
        val row = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 26
            strokeWidth = 2f
        }
        var y = 42f
        var step = 34f
        while (y < SIZE - 42f) {
            canvas.drawLine(40f, y, SIZE - 40f, y, row)
            y += step
            step = if (step > 34f) 34f else step + 6f
        }

        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 232
            textSize = 190f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        canvas.drawText(formatLabel.uppercase(), SIZE / 2f, SIZE / 2f + 44f, label)

        val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 205
            textSize = 34f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val oneLine = title.replace('\n', ' ').trim().ifEmpty { formatLabel }
        val clipped = if (oneLine.length > 34) oneLine.take(33) + "…" else oneLine
        canvas.drawText(clipped, SIZE / 2f, SIZE - 64f, caption)

        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        Uri.fromFile(file).toString()
    }.getOrNull()
}