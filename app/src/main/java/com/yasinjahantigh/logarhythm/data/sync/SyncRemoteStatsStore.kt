package com.yasinjahantigh.logarhythm.data.sync

import android.content.Context
import com.yasinjahantigh.logarhythm.domain.sync.SyncPlayEventDto
import com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores deduplicated listening play events and synced-favorite preferences received from
 * paired devices so Android Statistics combine phone + desktop activity without mutating Room schemas.
 */
@Singleton
class SyncRemoteStatsStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val file = File(context.filesDir, "sync_remote_stats.json")
    private val lock = Any()

    private val _events = MutableStateFlow<List<SyncPlayEventDto>>(emptyList())
    val events: StateFlow<List<SyncPlayEventDto>> = _events.asStateFlow()

    private val dismissedFavoriteKeys = HashSet<String>()

    init {
        loadFromDisk()
    }

    fun mergeRemoteEvents(localDeviceId: String, incoming: List<SyncPlayEventDto>) {
        if (incoming.isEmpty()) return
        synchronized(lock) {
            val map = LinkedHashMap<String, SyncPlayEventDto>()
            for (e in _events.value) {
                if (e.sourceDeviceId != localDeviceId) {
                    map["${e.sourceDeviceId}:${e.timestamp}"] = e
                }
            }
            var changed = false
            for (e in incoming) {
                if (e.sourceDeviceId.isBlank() || e.sourceDeviceId == localDeviceId) continue
                if (e.title.isBlank() || e.timestamp <= 0L || e.listenedMs <= 0L) continue
                val key = "${e.sourceDeviceId}:${e.timestamp}"
                val prev = map[key]
                if (prev == null || e.listenedMs > prev.listenedMs || (!e.skipped && prev.skipped)) {
                    map[key] = e
                    changed = true
                }
            }
            if (!changed) return
            val sorted = map.values.sortedByDescending { it.timestamp }.take(2500)
            _events.value = sorted
            persistLocked(sorted)
        }
    }

    fun markFavoriteDismissed(artist: String, title: String) {
        val k = TrackKeyNormalizer.titleKey(artist, title)
        if (k.isBlank()) return
        synchronized(lock) {
            if (dismissedFavoriteKeys.add(k)) {
                persistLocked(_events.value)
            }
        }
    }

    fun clearFavoriteDismissed(artist: String, title: String) {
        val k = TrackKeyNormalizer.titleKey(artist, title)
        if (k.isBlank()) return
        synchronized(lock) {
            if (dismissedFavoriteKeys.remove(k)) {
                persistLocked(_events.value)
            }
        }
    }

    fun isFavoriteDismissed(artist: String, title: String): Boolean {
        val k = TrackKeyNormalizer.titleKey(artist, title)
        return synchronized(lock) { k in dismissedFavoriteKeys }
    }

    fun clearAll() {
        synchronized(lock) {
            _events.value = emptyList()
            dismissedFavoriteKeys.clear()
            runCatching { if (file.exists()) file.delete() }
        }
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!file.isFile) return
            runCatching {
                val obj = JSONObject(file.readText(Charsets.UTF_8))
                val evArr = obj.optJSONArray("events") ?: JSONArray()
                val loaded = ArrayList<SyncPlayEventDto>(evArr.length())
                for (i in 0 until evArr.length()) {
                    val item = evArr.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val src = item.optString("sourceDeviceId").trim()
                    val ts = item.optLong("timestamp", 0L)
                    val listened = item.optLong("listenedMs", 0L)
                    if (title.isBlank() || src.isBlank() || ts <= 0L || listened <= 0L) continue
                    loaded += SyncPlayEventDto(
                        sourceDeviceId = src,
                        title = title,
                        artist = item.optString("artist").trim(),
                        album = item.optString("album").trim(),
                        durationMs = item.optLong("durationMs", 0L).coerceAtLeast(0L),
                        timestamp = ts,
                        listenedMs = listened,
                        skipped = item.optBoolean("skipped", false)
                    )
                }
                _events.value = loaded.sortedByDescending { it.timestamp }
                val disArr = obj.optJSONArray("dismissedFavs") ?: JSONArray()
                for (i in 0 until disArr.length()) {
                    disArr.optString(i)?.trim()?.takeIf { it.isNotBlank() }?.let { dismissedFavoriteKeys += it }
                }
            }
        }
    }

    private fun persistLocked(events: List<SyncPlayEventDto>) {
        runCatching {
            val root = JSONObject().apply {
                put("events", JSONArray().apply {
                    for (e in events) {
                        put(JSONObject().apply {
                            put("sourceDeviceId", e.sourceDeviceId)
                            put("title", e.title)
                            put("artist", e.artist)
                            put("album", e.album)
                            put("durationMs", e.durationMs)
                            put("timestamp", e.timestamp)
                            put("listenedMs", e.listenedMs)
                            put("skipped", e.skipped)
                        })
                    }
                })
                put("dismissedFavs", JSONArray(dismissedFavoriteKeys.toList()))
            }
            val tmp = File(file.parentFile, "sync_remote_stats.json.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}
