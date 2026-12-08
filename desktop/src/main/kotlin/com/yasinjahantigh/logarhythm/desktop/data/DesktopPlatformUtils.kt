package com.yasinjahantigh.logarhythm.desktop.data

import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.InetAddress

/**
 * Cross-platform desktop utilities for Windows and Linux ergonomics.
 */
object DesktopPlatformUtils {

    fun osFallbackDeviceName(): String = when {
        DesktopPaths.isWindows() -> "Windows PC"
        System.getProperty("os.name").orEmpty().lowercase().contains("mac") -> "Mac"
        else -> "Linux PC"
    }

    fun defaultDeviceName(): String =
        runCatching { InetAddress.getLocalHost().hostName?.takeIf { it.isNotBlank() } }.getOrNull()
            ?: osFallbackDeviceName()

    fun openDirectoryInFileManager(dir: File): Boolean {
        val target = if (dir.isFile) dir.parentFile ?: dir else dir
        if (!target.exists()) target.mkdirs()
        return openPathNative(target, selectFile = null)
    }

    fun revealFileInFileManager(file: File): Boolean {
        val parent = file.parentFile
        if (!file.exists() && parent != null) {
            return openDirectoryInFileManager(parent)
        }
        return openPathNative(parent ?: file, selectFile = file.takeIf { it.isFile })
    }

    private fun openPathNative(directory: File, selectFile: File?): Boolean {
        val isWin = DesktopPaths.isWindows()
        if (isWin) {
            val cmd = if (selectFile != null) {
                listOf("explorer.exe", "/select,${selectFile.absolutePath}")
            } else {
                listOf("explorer.exe", directory.absolutePath)
            }
            if (runCatching { ProcessBuilder(cmd).start() }.isSuccess) return true
        } else {
            val target = directory.takeIf { it.exists() } ?: return false
            if (runCatching { ProcessBuilder("xdg-open", target.absolutePath).start() }.isSuccess) return true
        }
        return runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(directory)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun copyToClipboard(text: String): Boolean = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        true
    }.getOrDefault(false)
}
