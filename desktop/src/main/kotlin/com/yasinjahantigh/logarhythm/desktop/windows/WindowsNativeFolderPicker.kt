package com.yasinjahantigh.logarhythm.desktop.windows

import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.COM.COMUtils
import com.sun.jna.platform.win32.Guid.CLSID
import com.sun.jna.platform.win32.Guid.IID
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinNT.HRESULT
import com.sun.jna.ptr.PointerByReference
import java.io.File
import java.util.concurrent.CountDownLatch
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.UIManager

/**
 * Opens the modern Windows Vista/10/11 IFileOpenDialog folder picker via JNA COM,
 * uses native Linux portals (`zenity` / `kdialog`) when available on Linux,
 * and falls back gracefully to Swing's JFileChooser with the system Look & Feel.
 */
object WindowsNativeFolderPicker {

    private val CLSID_FILE_OPEN_DIALOG = CLSID("{DC1C5A9C-E88A-4DDE-A5A1-60F82A20AEF7}")
    private val IID_IFILE_OPEN_DIALOG = IID("{D57C7288-D4AD-4768-BE02-9D969532D960}")
    private val IID_ISHELL_ITEM = IID("{43826D1E-E718-42EE-BC55-A1E261C37BFE}")
    private const val CLSCTX_INPROC_SERVER = 1
    private const val FOS_OVERWRITEPROMPT = 0x00000002
    private const val FOS_PICKFOLDERS = 0x00000020
    private const val FOS_FORCEFILESYSTEM = 0x00000040
    private const val FOS_PATHMUSTEXIST = 0x00000800
    private const val SIGDN_FILESYSPATH = -2147123200 // 0x80058000
    private const val HRESULT_CANCELLED = -2147023673 // 0x800704C7

    fun pickFolder(title: String, initialDirectory: String? = null, ownerHwnd: Pointer? = null): String? {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if (os.contains("win")) {
            val resultRef = arrayOfNulls<String>(1)
            val fallbackNeeded = booleanArrayOf(false)
            val latch = CountDownLatch(1)
            val thread = Thread {
                var comInit = false
                try {
                    val hrInit = Ole32.INSTANCE.CoInitializeEx(Pointer.NULL, Ole32.COINIT_APARTMENTTHREADED)
                    comInit = COMUtils.SUCCEEDED(hrInit)
                    resultRef[0] = showWin32FolderDialog(title, initialDirectory, ownerHwnd)
                } catch (_: Throwable) {
                    fallbackNeeded[0] = true
                } finally {
                    if (comInit) {
                        runCatching { Ole32.INSTANCE.CoUninitialize() }
                    }
                    latch.countDown()
                }
            }
            thread.isDaemon = true
            thread.name = "LogaRhythm-WinFolderPicker"
            thread.start()
            latch.await()
            if (!fallbackNeeded[0]) {
                return resultRef[0]
            }
        } else if (!os.contains("mac")) {
            pickLinuxNativeFolder(title, initialDirectory)?.let { return it }
        }
        return showSwingFallback(title, initialDirectory)
    }

    private fun pickLinuxNativeFolder(title: String, initialDirectory: String?): String? {
        val initDir = initialDirectory?.takeIf { File(it).isDirectory }?.let {
            if (it.endsWith("/")) it else "$it/"
        }
        // Try zenity (GTK/GNOME) first, then kdialog (KDE Plasma). Return null only if neither tool is installed.
        val zenityCmd = buildList {
            add("zenity")
            add("--file-selection")
            add("--directory")
            add("--title=$title")
            if (initDir != null) add("--filename=$initDir")
        }
        val zenityRes = runExternalPicker(zenityCmd)
        if (zenityRes.executed) return zenityRes.selectedPath

        val kdialogCmd = buildList {
            add("kdialog")
            add("--getexistingdirectory")
            add(initDir ?: System.getProperty("user.home", "."))
            add("--title")
            add(title)
        }
        val kdialogRes = runExternalPicker(kdialogCmd)
        if (kdialogRes.executed) return kdialogRes.selectedPath
        return null
    }

    private data class ExternalPickerResult(val executed: Boolean, val selectedPath: String?)

    private fun runExternalPicker(command: List<String>): ExternalPickerResult =
        runCatching {
            val proc = ProcessBuilder(command).redirectErrorStream(false).start()
            val out = proc.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
            val code = proc.waitFor()
            ExternalPickerResult(
                executed = true,
                selectedPath = if (code == 0 && out.isNotBlank()) out else null
            )
        }.getOrElse { ExternalPickerResult(executed = false, selectedPath = null) }

    private fun showWin32FolderDialog(title: String, initialDirectory: String?, ownerHwnd: Pointer?): String? {
        val dlgRef = PointerByReference()
        val hrCreate = Ole32.INSTANCE.CoCreateInstance(
            CLSID_FILE_OPEN_DIALOG,
            Pointer.NULL,
            CLSCTX_INPROC_SERVER,
            IID_IFILE_OPEN_DIALOG,
            dlgRef
        )
        if (!COMUtils.SUCCEEDED(hrCreate)) {
            error("CoCreateInstance(FileOpenDialog) failed: $hrCreate")
        }
        val dlg = dlgRef.value ?: error("Null FileOpenDialog pointer")
        try {
            // IFileDialog::GetOptions (vtable index 10)
            val optionsRef = com.sun.jna.ptr.IntByReference()
            comCall(dlg, 10, dlg, optionsRef)
            val newOpts = optionsRef.value or FOS_PICKFOLDERS or FOS_FORCEFILESYSTEM or FOS_PATHMUSTEXIST or FOS_OVERWRITEPROMPT
            // IFileDialog::SetOptions (vtable index 9)
            comCall(dlg, 9, dlg, newOpts)
            // IFileDialog::SetTitle (vtable index 17)
            comCall(dlg, 17, dlg, WString(title))

            // Best-effort initial folder via SHCreateItemFromParsingName
            if (!initialDirectory.isNullOrBlank() && File(initialDirectory).isDirectory) {
                runCatching {
                    val shellItemRef = PointerByReference()
                    val shCreate = Function.getFunction("shell32", "SHCreateItemFromParsingName")
                    val hrItem = shCreate.invokeInt(
                        arrayOf(WString(initialDirectory), Pointer.NULL, IID_ISHELL_ITEM.pointer, shellItemRef)
                    )
                    if (hrItem >= 0 && shellItemRef.value != null) {
                        val folderItem = shellItemRef.value
                        // IFileDialog::SetFolder (vtable index 12)
                        comCall(dlg, 12, dlg, folderItem)
                        releaseCom(folderItem)
                    }
                }
            }

            // IModalWindow::Show (vtable index 3)
            val hrShow = comCall(dlg, 3, dlg, ownerHwnd ?: Pointer.NULL)
            if (hrShow == HRESULT_CANCELLED || hrShow < 0) {
                return null
            }

            // IFileDialog::GetResult (vtable index 20)
            val itemRef = PointerByReference()
            val hrResult = comCall(dlg, 20, dlg, itemRef)
            if (hrResult < 0 || itemRef.value == null) return null
            val item = itemRef.value
            try {
                // IShellItem::GetDisplayName (vtable index 5)
                val pszRef = PointerByReference()
                val hrName = comCall(item, 5, item, SIGDN_FILESYSPATH, pszRef)
                if (hrName < 0 || pszRef.value == null) return null
                val psz = pszRef.value
                return try {
                    psz.getWideString(0)?.takeIf { it.isNotBlank() }
                } finally {
                    Ole32.INSTANCE.CoTaskMemFree(psz)
                }
            } finally {
                releaseCom(item)
            }
        } finally {
            releaseCom(dlg)
        }
    }

    private fun comCall(obj: Pointer, vtableIndex: Int, vararg args: Any?): Int {
        val vtable = obj.getPointer(0)
        val fnPtr = vtable.getPointer(vtableIndex.toLong() * Native.POINTER_SIZE)
        return Function.getFunction(fnPtr, Function.ALT_CONVENTION).invokeInt(args)
    }

    private fun releaseCom(obj: Pointer?) {
        if (obj != null && obj != Pointer.NULL) {
            runCatching { comCall(obj, 2, obj) }
        }
    }

    private fun showSwingFallback(title: String, initialDirectory: String?): String? {
        var chosen: String? = null
        runCatching {
            SwingUtilities.invokeAndWait {
                runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
                val chooser = JFileChooser().apply {
                    dialogTitle = title
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                    isAcceptAllFileFilterUsed = false
                    val initial = initialDirectory?.let(::File)
                    if (initial != null && initial.isDirectory) currentDirectory = initial
                }
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    chosen = chooser.selectedFile?.absolutePath
                }
            }
        }
        return chosen
    }
}
