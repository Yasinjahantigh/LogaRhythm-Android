package com.yasinjahantigh.logarhythm.desktop.windows

import com.yasinjahantigh.logarhythm.desktop.data.DesktopPaths
import java.io.File

/**
 * Adds LogaRhythm to the Windows "Open with" menu without stealing the default handler.
 *
 * Only a per-user ProgID plus `OpenWithProgids` entries are written (HKCU, no admin rights), so
 * Explorer keeps the user's chosen default player while still offering LogaRhythm for every
 * audio and tracker extension. Runs only for the packaged launcher, never for a Gradle run.
 */
object WindowsFileAssociations {

    private const val PROG_ID = "LogaRhythm.Track"

    private val EXTENSIONS = setOf(
        // Formats the desktop engines decode directly.
        "mp3", "flac", "m4a", "aac", "ogg", "opus", "wav",
        // Tracker modules rendered through IBXM.
        "mod", "xm", "s3m", "it", "mptm", "mtm", "stm", "669", "far", "ult", "okt",
        "ptm", "psm", "med", "dbm", "dmf", "dsm", "amf", "ams", "umx", "wow", "j2b", "mt2"
    )

    fun register(dataDir: File) {
        if (!DesktopPaths.isWindows()) return
        val exePath = packagedExecutable() ?: return
        val marker = File(dataDir, "file-associations.v1")
        if (marker.isFile && marker.readText().trim() == exePath) return

        runCatching {
            val script = File(dataDir, "file-associations.reg")
            script.writeText(buildScript(exePath), Charsets.UTF_8)
            val exitCode = try {
                ProcessBuilder("reg", "import", script.absolutePath)
                    .redirectErrorStream(true)
                    .start()
                    .waitFor()
            } finally {
                runCatching { script.delete() }
            }
            if (exitCode == 0) marker.writeText(exePath, Charsets.UTF_8)
        }
    }

    /** The jpackage launcher next to the running JVM, or null when started from an IDE/Gradle. */
    private fun packagedExecutable(): String? {
        val command = ProcessHandle.current().info().command().orElse("")
        val exe = File(command)
        if (!exe.name.equals("LogaRhythm.exe", ignoreCase = true)) return null
        if (!exe.isFile) return null
        return exe.absolutePath
    }

    private fun buildScript(exePath: String): String {
        val escapedExe = exePath.replace("\\", "\\\\")
        val builder = StringBuilder()
        val line: (String) -> Unit = { builder.append(it).append("\r\n") }
        line("Windows Registry Editor Version 5.00")
        line("")
        line("[HKEY_CURRENT_USER\\Software\\Classes\\$PROG_ID]")
        line("@=\"LogaRhythm audio file\"")
        line("")
        line("[HKEY_CURRENT_USER\\Software\\Classes\\$PROG_ID\\DefaultIcon]")
        line("@=\"\\\"$escapedExe\\\",0\"")
        line("")
        line("[HKEY_CURRENT_USER\\Software\\Classes\\$PROG_ID\\shell\\open\\command]")
        line("@=\"\\\"$escapedExe\\\" \\\"%1\\\"\"")
        line("")
        EXTENSIONS.forEach { extension ->
            line("[HKEY_CURRENT_USER\\Software\\Classes\\.$extension\\OpenWithProgids]")
            line("\"$PROG_ID\"=hex(0):")
            line("")
        }
        return builder.toString()
    }
}