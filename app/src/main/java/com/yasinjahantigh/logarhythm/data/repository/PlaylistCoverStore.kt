package com.yasinjahantigh.logarhythm.data.repository

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight local store for custom playlist cover images.
 * Mirrors [ArtistPhotoRepository]: cropped JPEGs in `filesDir/playlist_covers` plus a small JSON
 * index, so custom covers require zero Room schema migrations and update everywhere immediately.
 */
@Singleton
class PlaylistCoverStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val indexFile: File
        get() = File(context.filesDir, "playlist_covers_index.json")

    private val coversDir: File
        get() = File(context.filesDir, "playlist_covers").apply { mkdirs() }

    private val entries = LinkedHashMap<Long, String>()

    private val _covers = MutableStateFlow<Map<Long, String>>(emptyMap())
    val covers: StateFlow<Map<Long, String>> = _covers.asStateFlow()

    init {
        scope.launch { loadFromDisk() }
    }

    fun coverFor(playlistId: Long): String? = _covers.value[playlistId]

    suspend fun setCoverBytes(playlistId: Long, jpegBytes: ByteArray): String? = withContext(Dispatchers.IO) {
        if (playlistId <= 0L || jpegBytes.isEmpty()) return@withContext null
        val file = File(coversDir, "playlist_${playlistId}_${System.currentTimeMillis()}.jpg")
        runCatching {
            coversDir.listFiles { f -> f.name.startsWith("playlist_${playlistId}_") }?.forEach { it.delete() }
            file.writeBytes(jpegBytes)
            val uri = Uri.fromFile(file).toString()
            mutex.withLock {
                if (entries.isEmpty()) loadFromDiskLocked()
                entries[playlistId] = uri
                saveToDiskLocked()
                _covers.value = entries.toMap()
            }
            uri
        }.getOrNull()
    }

    suspend fun clearCover(playlistId: Long) = withContext(Dispatchers.IO) {
        coversDir.listFiles { f -> f.name.startsWith("playlist_${playlistId}_") }?.forEach { it.delete() }
        mutex.withLock {
            if (entries.isEmpty()) loadFromDiskLocked()
            if (entries.remove(playlistId) != null) {
                saveToDiskLocked()
                _covers.value = entries.toMap()
            }
        }
    }

    private suspend fun loadFromDisk() {
        mutex.withLock {
            loadFromDiskLocked()
            _covers.value = entries.toMap()
        }
    }

    private fun loadFromDiskLocked() {
        if (!indexFile.isFile) return
        runCatching {
            val json = JSONObject(indexFile.readText(Charsets.UTF_8))
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull() ?: continue
                val uri = json.optString(k).trim()
                if (uri.isNotBlank()) {
                    val filePath = runCatching { Uri.parse(uri).path }.getOrNull()
                    if (filePath == null || File(filePath).isFile) {
                        entries[id] = uri
                    }
                }
            }
        }
    }

    private fun saveToDiskLocked() {
        runCatching {
            val json = JSONObject()
            entries.forEach { (id, uri) -> json.put(id.toString(), uri) }
            indexFile.writeText(json.toString(), Charsets.UTF_8)
        }
    }
}
