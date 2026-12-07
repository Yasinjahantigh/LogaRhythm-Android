package com.yasinjahantigh.logarhythm.data.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.yasinjahantigh.logarhythm.domain.sync.ExistingMusicFolder
import com.yasinjahantigh.logarhythm.domain.sync.SyncTrackMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scans user-chosen existing music folders via Android's zero-permission Storage Access Framework
 * (`OpenDocumentTree`) so Sync detects tracks already downloaded on disk and skips duplicates.
 */
@Singleton
class ExistingMusicFolderScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun persistFolderAccess(treeUri: Uri): ExistingMusicFolder {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val displayName = resolveFolderDisplayName(treeUri)
        return ExistingMusicFolder(uri = treeUri.toString(), displayName = displayName)
    }

    fun releaseFolderAccess(uriString: String) {
        runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    suspend fun scanFolders(folders: List<ExistingMusicFolder>): List<SyncTrackMatcher.FolderFileEntry> =
        withContext(Dispatchers.IO) {
            if (folders.isEmpty()) return@withContext emptyList()
            val collected = ArrayList<SyncTrackMatcher.FolderFileEntry>()
            for (folder in folders) {
                if (collected.size >= MAX_SCANNED_FILES) break
                runCatching {
                    val treeUri = Uri.parse(folder.uri)
                    val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                    scanDirectory(
                        treeUri = treeUri,
                        documentId = rootDocId,
                        folderLabel = folder.displayName,
                        depth = 0,
                        out = collected
                    )
                }
            }
            collected
        }

    private fun scanDirectory(
        treeUri: Uri,
        documentId: String,
        folderLabel: String,
        depth: Int,
        out: MutableList<SyncTrackMatcher.FolderFileEntry>
    ) {
        if (depth > MAX_DEPTH || out.size >= MAX_SCANNED_FILES) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val subdirs = ArrayList<String>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext() && out.size < MAX_SCANNED_FILES) {
                val childId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth < MAX_DEPTH) subdirs.add(childId)
                } else if (isAudioFile(name, mime)) {
                    out.add(SyncTrackMatcher.FolderFileEntry(folderDisplayName = folderLabel, fileName = name))
                }
            }
        }
        for (subId in subdirs) {
            if (out.size >= MAX_SCANNED_FILES) break
            scanDirectory(treeUri, subId, folderLabel, depth + 1, out)
        }
    }

    private fun resolveFolderDisplayName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        val tail = docId.substringAfterLast(':', docId).substringAfterLast('/').trim()
        return tail.ifBlank { "Music" }
    }

    private fun isAudioFile(name: String, mime: String): Boolean {
        if (mime.startsWith("audio/", ignoreCase = true)) return true
        val lower = name.lowercase()
        return AUDIO_EXTENSIONS.any { lower.endsWith(it) }
    }

    private companion object {
        const val MAX_DEPTH = 3
        const val MAX_SCANNED_FILES = 3000
        val AUDIO_EXTENSIONS = listOf(".mp3", ".m4a", ".flac", ".ogg", ".opus", ".wav", ".aac", ".wma", ".aiff")
    }
}
