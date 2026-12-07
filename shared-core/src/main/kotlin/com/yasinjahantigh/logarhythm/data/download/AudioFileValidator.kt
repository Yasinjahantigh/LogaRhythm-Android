package com.yasinjahantigh.logarhythm.data.download

import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEngines
import java.io.File

fun interface AudioFileValidator {
    fun isUsable(file: File): Boolean
}

object JvmAudioFileValidator : AudioFileValidator {
    private const val MIN_BYTES = 32 * 1024L

    override fun isUsable(file: File): Boolean {
        if (!file.isFile || file.length() < MIN_BYTES) return false
        if (TagEngines.detect(file) != null) return true
        val header = ByteArray(12)
        val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
        if (read < 4) return false
        val riff = String(header, 0, 4, Charsets.ISO_8859_1)
        if (riff == "RIFF" && read >= 12 && String(header, 8, 4, Charsets.ISO_8859_1) == "WAVE") {
            return true
        }
        // ADTS AAC frame sync or MP3 frame sync without ID3
        return header[0] == 0xFF.toByte() && (header[1].toInt() and 0xE0) == 0xE0
    }
}
