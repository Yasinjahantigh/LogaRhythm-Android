package com.yasinjahantigh.logarhythm.desktop.windows

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window
import javax.swing.SwingUtilities

/**
 * Syncs Windows 10/11 native window title bar light/dark mode with the app theme via DWM.
 * Safely no-ops on Linux/macOS and older Windows versions.
 */
object WindowsTitleBarTheming {

    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19

    private val isWindows: Boolean =
        System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)

    private interface DwmApi : StdCallLibrary {
        fun DwmSetWindowAttribute(
            hwnd: HWND,
            dwAttribute: Int,
            pvAttribute: Pointer,
            cbAttribute: Int
        ): Int

        companion object {
            val INSTANCE: DwmApi? by lazy {
                runCatching { Native.load("dwmapi", DwmApi::class.java) }.getOrNull()
            }
        }
    }

    fun applyDarkTitleBar(window: Window, dark: Boolean) {
        if (!isWindows) return
        SwingUtilities.invokeLater {
            runCatching {
                if (!window.isDisplayable) return@runCatching
                val ptr = Native.getComponentPointer(window) ?: return@runCatching
                val hwnd = HWND(ptr)
                val dwm = DwmApi.INSTANCE ?: return@runCatching
                val value = IntByReference(if (dark) 1 else 0)
                val hr = dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, value.pointer, 4)
                if (hr != 0) {
                    dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1, value.pointer, 4)
                }
            }
        }
    }
}
