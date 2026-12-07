package com.yasinjahantigh.logarhythm.data.datastore

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.yasinjahantigh.logarhythm.domain.sync.ExistingMusicFolder

/** Pure helpers extracted from PreferencesManager.kt for existing music folder serialization. */
object ExistingMusicFolderSerializer {
    private const val MAX_FOLDERS = 20

    fun parseExistingMusicFolders(context: Context, raw: String?): List<ExistingMusicFolder> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val uri = obj.optString("uri").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = obj.optString("name").trim().ifBlank { "Music" }
                ExistingMusicFolder(uri = uri, displayName = name)
            }
        }.getOrDefault(emptyList())
    }

    fun serializeExistingMusicFolders(folders: List<ExistingMusicFolder>): String {
        val arr = JSONArray()
        for (folder in folders.take(MAX_FOLDERS)) {
            arr.put(JSONObject().apply {
                put("uri", folder.uri)
                put("name", folder.displayName)
            })
        }
        return arr.toString()
    }
}
