package com.yasinjahantigh.logarhythm.desktop.data

import java.io.File

class DesktopPaths(
    baseDataDir: File = defaultDataDir(),
    defaultMusicBaseDir: File = defaultSystemMusicDir()
) {
    val dataDir: File = baseDataDir.apply { mkdirs() }
    val dbFile: File = File(dataDir, "logarhythm.db")
    val settingsFile: File = File(dataDir, "settings.json")
    val artworkCacheDir: File = File(dataDir, "artwork-cache").apply { mkdirs() }
    val translationCacheDir: File = File(dataDir, "lyrics-translations").apply { mkdirs() }
    val binDir: File = File(dataDir, "bin").apply { mkdirs() }
    val ytDlpExecutable: File = File(
        binDir,
        if (isWindows()) "yt-dlp.exe" else "yt-dlp"
    )
    val defaultMusicDir: File = defaultMusicBaseDir
    val defaultDownloadsDir: File = File(defaultMusicBaseDir, "LogaRhythm Downloads")

    companion object {
        fun isWindows(): Boolean =
            System.getProperty("os.name").orEmpty().lowercase().contains("win")

        fun defaultDataDir(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val home = File(System.getProperty("user.home", "."))
            return when {
                os.contains("win") -> {
                    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                    if (appData != null) File(appData, "LogaRhythm") else File(home, "AppData/Roaming/LogaRhythm")
                }
                os.contains("mac") -> File(home, "Library/Application Support/LogaRhythm")
                else -> {
                    val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                    if (xdg != null) File(xdg, "LogaRhythm") else File(home, ".local/share/LogaRhythm")
                }
            }
        }

        fun defaultSystemMusicDir(): File {
            val home = File(System.getProperty("user.home", "."))
            return File(home, "Music")
        }
    }
}
