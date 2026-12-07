package com.yasinjahantigh.logarhythm.desktop.windows

import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.COM.COMUtils
import com.sun.jna.platform.win32.Guid.CLSID
import com.sun.jna.platform.win32.Guid.IID
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Color
import java.awt.RenderingHints
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.image.BufferedImage
import javax.swing.SwingUtilities
import javax.swing.Timer

/**
 * Adds native Windows Taskbar Thumbnail Toolbar buttons (Previous, Play/Pause, Next)
 * and taskbar playback progress via COM ITaskbarList3. Safely no-ops on non-Windows OS.
 */
class WindowsTaskbarMediaBridge(
    private val awtWindow: Window,
    private val onPrevious: () -> Unit,
    private val onTogglePlayPause: () -> Unit,
    private val onNext: () -> Unit
) {
    private var taskbarPtr: Pointer? = null
    private var hwnd: HWND? = null
    private var prevWndProc: Pointer? = null
    private var wndProcCallback: WndProcCallback? = null
    private var wmTaskbarButtonCreated: Int = 0
    private var initialized = false
    private var disposed = false
    private var buttonsAdded = false
    private var coInitialized = false

    private var lastIsPlaying: Boolean = false
    private var lastProgressFraction: Float = 0f
    private var lastHasTrack: Boolean = false
    private var lastAppliedPlaying: Boolean? = null
    private var lastAppliedHasTrack: Boolean? = null

    private var iconPrev: Pointer? = null
    private var iconPlay: Pointer? = null
    private var iconPause: Pointer? = null
    private var iconNext: Pointer? = null

    private var attachRetryTimer: Timer? = null
    private var thumbRetryTimer: Timer? = null
    private var attachAttempts = 0
    private var thumbAddAttempts = 0

    private val windowListener = object : WindowAdapter() {
        override fun windowOpened(e: WindowEvent?) {
            tryAttachOrAddButtons()
        }
    }

    private val componentListener = object : ComponentAdapter() {
        override fun componentShown(e: ComponentEvent?) {
            tryAttachOrAddButtons()
        }
    }

    private val hierarchyListener = HierarchyListener { ev ->
        if ((ev.changeFlags and HierarchyEvent.DISPLAYABILITY_CHANGED.toLong()) != 0L) {
            tryAttachOrAddButtons()
        }
    }

    fun attach() {
        if (!isWindows || disposed) return
        SwingUtilities.invokeLater {
            if (disposed) return@invokeLater
            awtWindow.removeWindowListener(windowListener)
            awtWindow.addWindowListener(windowListener)
            awtWindow.removeComponentListener(componentListener)
            awtWindow.addComponentListener(componentListener)
            awtWindow.removeHierarchyListener(hierarchyListener)
            awtWindow.addHierarchyListener(hierarchyListener)

            if (!tryAttachNow()) {
                scheduleAttachRetry()
            }
        }
    }

    private fun tryAttachOrAddButtons() {
        if (!isWindows || disposed) return
        SwingUtilities.invokeLater {
            if (disposed) return@invokeLater
            if (!initialized) {
                tryAttachNow()
            } else if (!buttonsAdded) {
                applyCurrentState()
            }
        }
    }

    private fun scheduleAttachRetry() {
        if (attachRetryTimer?.isRunning == true || disposed || initialized) return
        attachAttempts = 0
        attachRetryTimer = Timer(250) {
            attachAttempts++
            if (disposed || initialized || attachAttempts > 24) {
                attachRetryTimer?.stop()
                attachRetryTimer = null
                return@Timer
            }
            if (tryAttachNow()) {
                attachRetryTimer?.stop()
                attachRetryTimer = null
            }
        }.apply {
            isRepeats = true
            start()
        }
    }

    private fun scheduleThumbButtonRetry() {
        if (thumbRetryTimer?.isRunning == true || disposed || buttonsAdded) return
        thumbAddAttempts = 0
        thumbRetryTimer = Timer(350) {
            thumbAddAttempts++
            if (disposed || buttonsAdded || thumbAddAttempts > 18) {
                thumbRetryTimer?.stop()
                thumbRetryTimer = null
                return@Timer
            }
            applyCurrentState()
        }.apply {
            isRepeats = true
            start()
        }
    }

    private fun tryAttachNow(): Boolean {
        if (initialized || disposed) return initialized
        if (!awtWindow.isDisplayable) return false

        return runCatching {
            val winPtr = runCatching { Native.getWindowPointer(awtWindow) }.getOrNull() ?: return false
            val targetHwnd = HWND(winPtr)

            val comHr = Ole32.INSTANCE.CoInitializeEx(Pointer.NULL, Ole32.COINIT_APARTMENTTHREADED).toInt()
            // S_OK (0) or S_FALSE (1) means we owe a matching CoUninitialize on dispose; RPC_E_CHANGED_MODE (0x80010106) means already initialized with another mode.
            coInitialized = comHr == 0 || comHr == 1

            val tbRef = PointerByReference()
            val hrCreate = Ole32.INSTANCE.CoCreateInstance(
                CLSID_TASKBAR_LIST,
                Pointer.NULL,
                CLSCTX_INPROC_SERVER,
                IID_ITASKBAR_LIST3,
                tbRef
            )
            if (!COMUtils.SUCCEEDED(hrCreate) || tbRef.value == null) {
                return false
            }
            val tb = tbRef.value
            // ITaskbarList::HrInit (vtable index 3)
            if (comCall(tb, 3, tb) < 0) {
                comCall(tb, 2, tb)
                return false
            }

            wmTaskbarButtonCreated = User32Ext.INSTANCE.RegisterWindowMessageW("TaskbarButtonCreated")
            if (wmTaskbarButtonCreated != 0) {
                // Allow Explorer to deliver TaskbarButtonCreated even across UIPI boundaries.
                runCatching {
                    User32Ext.INSTANCE.ChangeWindowMessageFilterEx(targetHwnd, wmTaskbarButtonCreated, MSGFLT_ALLOW, Pointer.NULL)
                }
            }

            hwnd = targetHwnd
            taskbarPtr = tb
            iconPrev = createMediaHIcon(IconKind.PREVIOUS)
            iconPlay = createMediaHIcon(IconKind.PLAY)
            iconPause = createMediaHIcon(IconKind.PAUSE)
            iconNext = createMediaHIcon(IconKind.NEXT)

            val cb = WndProcCallback { h, msg, wParam, lParam ->
                if (wmTaskbarButtonCreated != 0 && msg == wmTaskbarButtonCreated) {
                    SwingUtilities.invokeLater {
                        if (!disposed) {
                            buttonsAdded = false
                            lastAppliedPlaying = null
                            lastAppliedHasTrack = null
                            applyCurrentState()
                        }
                    }
                } else if (msg == WM_COMMAND) {
                    val cmd = WindowsTaskbarThumbModel.decodeCommand(wParam.toLong())
                    if (cmd != null) {
                        SwingUtilities.invokeLater {
                            when (cmd) {
                                TaskbarMediaCommand.PREVIOUS -> onPrevious()
                                TaskbarMediaCommand.TOGGLE_PLAY_PAUSE -> onTogglePlayPause()
                                TaskbarMediaCommand.NEXT -> onNext()
                            }
                        }
                        return@WndProcCallback LRESULT(0)
                    }
                }
                val old = prevWndProc
                if (old != null) {
                    User32Ext.INSTANCE.CallWindowProcW(old, h, msg, wParam, lParam)
                } else {
                    User32.INSTANCE.DefWindowProc(h, msg, wParam, lParam)
                }
            }
            wndProcCallback = cb
            val previous = User32Ext.INSTANCE.SetWindowLongPtrW(targetHwnd, GWLP_WNDPROC, cb)
            if (previous == null) {
                // Subclassing failed; restore and bail cleanly rather than swallowing window messages.
                wndProcCallback = null
                comCall(tb, 2, tb)
                taskbarPtr = null
                hwnd = null
                destroyIcons()
                return false
            }
            prevWndProc = previous
            initialized = true

            applyCurrentState()
            if (!buttonsAdded) {
                scheduleThumbButtonRetry()
            }
            true
        }.getOrElse {
            false
        }
    }

    fun updatePlaybackState(isPlaying: Boolean, progressFraction: Float, hasTrack: Boolean) {
        if (!isWindows || disposed) return
        SwingUtilities.invokeLater {
            lastIsPlaying = isPlaying
            lastProgressFraction = progressFraction
            lastHasTrack = hasTrack
            if (!initialized) {
                tryAttachNow()
            }
            applyCurrentState()
        }
    }

    private fun applyCurrentState() {
        if (disposed) return
        val tb = taskbarPtr ?: return
        val targetHwnd = hwnd ?: return
        runCatching {
            val isPlaying = lastIsPlaying
            val hasTrack = lastHasTrack
            val progressFraction = lastProgressFraction

            val changedPlay = lastAppliedPlaying != isPlaying
            val changedTrack = lastAppliedHasTrack != hasTrack

            if (iconPrev == null) iconPrev = createMediaHIcon(IconKind.PREVIOUS)
            if (iconPlay == null) iconPlay = createMediaHIcon(IconKind.PLAY)
            if (iconPause == null) iconPause = createMediaHIcon(IconKind.PAUSE)
            if (iconNext == null) iconNext = createMediaHIcon(IconKind.NEXT)

            val buttons = buildThumbButtons(isPlaying, hasTrack)
            if (!buttonsAdded) {
                // ITaskbarList3::ThumbBarAddButtons (vtable index 15)
                val hr = comCall(tb, 15, tb, targetHwnd, buttons.size, buttons[0].pointer)
                if (hr >= 0) {
                    buttonsAdded = true
                    lastAppliedPlaying = isPlaying
                    lastAppliedHasTrack = hasTrack
                    thumbRetryTimer?.stop()
                    thumbRetryTimer = null
                } else {
                    scheduleThumbButtonRetry()
                }
            } else if (changedPlay || changedTrack) {
                // ITaskbarList3::ThumbBarUpdateButtons (vtable index 16)
                val hr = comCall(tb, 16, tb, targetHwnd, buttons.size, buttons[0].pointer)
                if (hr >= 0) {
                    lastAppliedPlaying = isPlaying
                    lastAppliedHasTrack = hasTrack
                }
            }

            // Taskbar progress indicator (index 9 = SetProgressValue, 10 = SetProgressState)
            if (!hasTrack) {
                comCall(tb, 10, tb, targetHwnd, TBPF_NOPROGRESS)
            } else {
                val state = if (isPlaying) TBPF_NORMAL else TBPF_PAUSED
                comCall(tb, 10, tb, targetHwnd, state)
                val completed = (progressFraction.coerceIn(0f, 1f) * 1000f).toLong()
                comCall(tb, 9, tb, targetHwnd, completed, 1000L)
            }
        }
    }

    fun dispose() {
        if (!isWindows) return
        disposed = true
        SwingUtilities.invokeLater {
            runCatching {
                attachRetryTimer?.stop()
                attachRetryTimer = null
                thumbRetryTimer?.stop()
                thumbRetryTimer = null
                awtWindow.removeWindowListener(windowListener)
                awtWindow.removeComponentListener(componentListener)
                awtWindow.removeHierarchyListener(hierarchyListener)

                val h = hwnd
                val old = prevWndProc
                if (h != null && old != null) {
                    User32Ext.INSTANCE.SetWindowLongPtrW(h, GWLP_WNDPROC, old)
                }
                prevWndProc = null
                wndProcCallback = null
                destroyIcons()
                taskbarPtr?.let { tb -> comCall(tb, 2, tb) }
                taskbarPtr = null
                hwnd = null
                buttonsAdded = false
                lastAppliedPlaying = null
                lastAppliedHasTrack = null
                initialized = false
                if (coInitialized) {
                    Ole32.INSTANCE.CoUninitialize()
                    coInitialized = false
                }
            }
        }
    }

    private fun destroyIcons() {
        listOfNotNull(iconPrev, iconPlay, iconPause, iconNext).forEach { ptr ->
            User32Ext.INSTANCE.DestroyIcon(ptr)
        }
        iconPrev = null
        iconPlay = null
        iconPause = null
        iconNext = null
    }

    private fun buildThumbButtons(isPlaying: Boolean, hasTrack: Boolean): Array<ThumbButton> {
        val arr = ThumbButton().toArray(3) as Array<ThumbButton>
        val flags = THBF_ENABLED
        setupButton(arr[0], WindowsTaskbarThumbModel.BTN_PREV_ID, iconPrev, "Previous", flags)
        setupButton(
            arr[1],
            WindowsTaskbarThumbModel.BTN_PLAY_ID,
            if (isPlaying) iconPause else iconPlay,
            if (isPlaying) "Pause" else if (hasTrack) "Play" else "Play / Pause",
            flags
        )
        setupButton(arr[2], WindowsTaskbarThumbModel.BTN_NEXT_ID, iconNext, "Next", flags)
        arr.forEach { it.write() }
        return arr
    }

    private fun setupButton(btn: ThumbButton, id: Int, icon: Pointer?, tip: String, flags: Int) {
        btn.dwMask = (if (icon != null) THB_ICON else 0) or THB_TOOLTIP or THB_FLAGS
        btn.iId = id
        btn.iBitmap = 0
        btn.hIcon = icon
        val chars = tip.take(259).toCharArray()
        btn.szTip.fill('\u0000')
        chars.copyInto(btn.szTip)
        btn.dwFlags = flags
    }

    private enum class IconKind { PREVIOUS, PLAY, PAUSE, NEXT }

    private fun createMediaHIcon(kind: IconKind): Pointer? {
        val size = runCatching { User32.INSTANCE.GetSystemMetrics(SM_CXSMICON).coerceIn(16, 32) }.getOrDefault(24)
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(248, 250, 252, 255)
        fun sx(v: Float) = (v * size / 24f).toInt()
        when (kind) {
            IconKind.PLAY -> {
                g.fillPolygon(intArrayOf(sx(7f), sx(7f), sx(19f)), intArrayOf(sx(5f), sx(19f), sx(12f)), 3)
            }
            IconKind.PAUSE -> {
                g.fillRoundRect(sx(6f), sx(5f), sx(4f).coerceAtLeast(2), sx(14f), 2, 2)
                g.fillRoundRect(sx(14f), sx(5f), sx(4f).coerceAtLeast(2), sx(14f), 2, 2)
            }
            IconKind.PREVIOUS -> {
                g.fillRect(sx(5f), sx(6f), sx(3f).coerceAtLeast(2), sx(12f))
                g.fillPolygon(intArrayOf(sx(18f), sx(18f), sx(9f)), intArrayOf(sx(6f), sx(18f), sx(12f)), 3)
            }
            IconKind.NEXT -> {
                g.fillPolygon(intArrayOf(sx(6f), sx(6f), sx(15f)), intArrayOf(sx(6f), sx(18f), sx(12f)), 3)
                g.fillRect(sx(16f), sx(6f), sx(3f).coerceAtLeast(2), sx(12f))
            }
        }
        g.dispose()

        val colorPixels = IntArray(size * size)
        img.getRGB(0, 0, size, size, colorPixels, 0, size)
        for (i in colorPixels.indices) {
            colorPixels[i] = WindowsTaskbarThumbModel.premultiplyArgb(colorPixels[i])
        }
        val maskBytes = ByteArray(((size + 31) / 32) * 4 * size) // all 0 => alpha channel in 32-bit HBITMAP

        val hBitmapColor = Gdi32Ext.INSTANCE.CreateBitmap(size, size, 1, 32, colorPixels) ?: return null
        val hBitmapMask = Gdi32Ext.INSTANCE.CreateBitmap(size, size, 1, 1, maskBytes) ?: run {
            Gdi32Ext.INSTANCE.DeleteObject(hBitmapColor)
            return null
        }
        val info = IconInfo().apply {
            fIcon = 1
            xHotspot = 0
            yHotspot = 0
            hbmMask = hBitmapMask
            hbmColor = hBitmapColor
        }
        val hIcon = User32Ext.INSTANCE.CreateIconIndirect(info)
        Gdi32Ext.INSTANCE.DeleteObject(hBitmapColor)
        Gdi32Ext.INSTANCE.DeleteObject(hBitmapMask)
        return hIcon
    }

    private fun comCall(obj: Pointer, vtableIndex: Int, vararg args: Any?): Int {
        val vtable = obj.getPointer(0)
        val fnPtr = vtable.getPointer(vtableIndex.toLong() * Native.POINTER_SIZE)
        return Function.getFunction(fnPtr, Function.ALT_CONVENTION).invokeInt(args)
    }

    @Structure.FieldOrder("dwMask", "iId", "iBitmap", "hIcon", "szTip", "dwFlags")
    class ThumbButton : Structure() {
        @JvmField var dwMask: Int = 0
        @JvmField var iId: Int = 0
        @JvmField var iBitmap: Int = 0
        @JvmField var hIcon: Pointer? = null
        @JvmField var szTip: CharArray = CharArray(260)
        @JvmField var dwFlags: Int = 0
    }

    @Structure.FieldOrder("fIcon", "xHotspot", "yHotspot", "hbmMask", "hbmColor")
    class IconInfo : Structure() {
        @JvmField var fIcon: Int = 1
        @JvmField var xHotspot: Int = 0
        @JvmField var yHotspot: Int = 0
        @JvmField var hbmMask: Pointer? = null
        @JvmField var hbmColor: Pointer? = null
    }

    fun interface WndProcCallback : Callback {
        fun callback(hwnd: HWND, uMsg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT
    }

    private interface User32Ext : StdCallLibrary {
        fun SetWindowLongPtrW(hWnd: HWND, nIndex: Int, dwNewLong: WndProcCallback): Pointer?
        fun SetWindowLongPtrW(hWnd: HWND, nIndex: Int, dwNewLong: Pointer): Pointer?
        fun CallWindowProcW(lpPrevWndFunc: Pointer, hWnd: HWND, Msg: Int, wParam: WPARAM, lParam: LPARAM): LRESULT
        fun RegisterWindowMessageW(lpString: CharArray): Int
        fun RegisterWindowMessageW(lpString: String): Int
        fun ChangeWindowMessageFilterEx(hwnd: HWND, message: Int, action: Int, pChangeFilterStruct: Pointer?): Boolean
        fun CreateIconIndirect(piconinfo: IconInfo): Pointer?
        fun DestroyIcon(hIcon: Pointer): Boolean

        companion object {
            val INSTANCE: User32Ext = Native.load("user32", User32Ext::class.java, com.sun.jna.win32.W32APIOptions.UNICODE_OPTIONS)
        }
    }

    private interface Gdi32Ext : StdCallLibrary {
        fun CreateBitmap(nWidth: Int, nHeight: Int, nPlanes: Int, nBitCount: Int, lpBits: Any?): Pointer?
        fun DeleteObject(ho: Pointer): Boolean

        companion object {
            val INSTANCE: Gdi32Ext = Native.load("gdi32", Gdi32Ext::class.java)
        }
    }

    companion object {
        private val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        private val CLSID_TASKBAR_LIST = CLSID("{56FDF344-FD6D-11D0-958A-006097C9A090}")
        private val IID_ITASKBAR_LIST3 = IID("{EA1AFB91-9E28-4B86-90E9-9E9F8A5EEFAF}")
        private const val CLSCTX_INPROC_SERVER = 1
        private const val GWLP_WNDPROC = -4
        private const val WM_COMMAND = 0x0111
        private const val MSGFLT_ALLOW = 1
        private const val SM_CXSMICON = 49
        private const val THB_ICON = 0x2
        private const val THB_TOOLTIP = 0x4
        private const val THB_FLAGS = 0x8
        private const val THBF_ENABLED = 0x0
        private const val TBPF_NOPROGRESS = 0
        private const val TBPF_NORMAL = 2
        private const val TBPF_PAUSED = 8
    }
}
