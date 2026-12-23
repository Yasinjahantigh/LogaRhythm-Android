package com.yasinjahantigh.logarhythm.desktop.ui

import java.awt.Window
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import javax.swing.SwingUtilities

/**
 * Attaches a native AWT file/folder drop target to the desktop window.
 * Returns a cleanup lambda that detaches the target cleanly on dispose.
 */
fun attachDesktopFileDropTarget(
    window: Window,
    onFilesDropped: (List<File>) -> Unit
): () -> Unit {
    val dropTarget = DropTarget(
        window,
        DnDConstants.ACTION_COPY,
        object : DropTargetAdapter() {
            override fun dragEnter(dtde: DropTargetDragEvent) {
                if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                } else {
                    dtde.rejectDrag()
                }
            }

            override fun dragOver(dtde: DropTargetDragEvent) {
                if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                } else {
                    dtde.rejectDrag()
                }
            }

            override fun drop(dtde: DropTargetDropEvent) {
                if (!dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    dtde.rejectDrop()
                    return
                }
                val accepted = runCatching {
                    dtde.acceptDrop(DnDConstants.ACTION_COPY)
                    @Suppress("UNCHECKED_CAST")
                    val files = (dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>)
                        ?.filterIsInstance<File>()
                        .orEmpty()
                    dtde.dropComplete(files.isNotEmpty())
                    if (files.isNotEmpty()) {
                        onFilesDropped(files)
                    }
                    true
                }.getOrElse {
                    runCatching { dtde.dropComplete(false) }
                    false
                }
                if (!accepted) {
                    runCatching { dtde.dropComplete(false) }
                }
            }
        },
        true
    )

    SwingUtilities.invokeLater {
        runCatching { window.dropTarget = dropTarget }
    }

    return {
        SwingUtilities.invokeLater {
            runCatching {
                if (window.dropTarget === dropTarget) {
                    window.dropTarget = null
                }
            }
        }
    }
}
