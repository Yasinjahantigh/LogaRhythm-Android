package com.yasinjahantigh.logarhythm.desktop.windows

enum class TaskbarMediaCommand {
    PREVIOUS,
    TOGGLE_PLAY_PAUSE,
    NEXT
}

/** Pure JVM helpers for Windows Taskbar thumbnail toolbar command decoding and pixel premultiplication. */
object WindowsTaskbarThumbModel {
    const val THBN_CLICKED = 0x1800
    const val BTN_PREV_ID = 1001
    const val BTN_PLAY_ID = 1002
    const val BTN_NEXT_ID = 1003

    fun decodeCommand(wParam: Long): TaskbarMediaCommand? {
        val hi = ((wParam ushr 16) and 0xFFFFL).toInt()
        if (hi != THBN_CLICKED) return null
        return when ((wParam and 0xFFFFL).toInt()) {
            BTN_PREV_ID -> TaskbarMediaCommand.PREVIOUS
            BTN_PLAY_ID -> TaskbarMediaCommand.TOGGLE_PLAY_PAUSE
            BTN_NEXT_ID -> TaskbarMediaCommand.NEXT
            else -> null
        }
    }

    /** Windows 32-bit HICON / alpha-blended bitmaps expect premultiplied ARGB pixels. */
    fun premultiplyArgb(argb: Int): Int {
        val a = (argb ushr 24) and 0xFF
        if (a == 0) return 0
        if (a == 255) return argb
        val r = (((argb ushr 16) and 0xFF) * a + 127) / 255
        val g = (((argb ushr 8) and 0xFF) * a + 127) / 255
        val b = ((argb and 0xFF) * a + 127) / 255
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
