package com.yasinjahantigh.logarhythm.data.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.room.withTransaction
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.room.ArtistFollowDao
import com.yasinjahantigh.logarhythm.data.room.FollowedArtistEntity
import com.yasinjahantigh.logarhythm.data.room.LyricsDao
import com.yasinjahantigh.logarhythm.data.room.LyricsEntity
import com.yasinjahantigh.logarhythm.data.room.LyricsOffsetEntity
import com.yasinjahantigh.logarhythm.data.room.MusicDao
import com.yasinjahantigh.logarhythm.data.room.MusicDatabase
import com.yasinjahantigh.logarhythm.data.room.PlayEventEntity
import com.yasinjahantigh.logarhythm.data.room.PlaylistDao
import com.yasinjahantigh.logarhythm.data.room.PlaylistEntity
import com.yasinjahantigh.logarhythm.data.room.PlaylistTrackEntity
import com.yasinjahantigh.logarhythm.data.room.ResumePositionEntity
import com.yasinjahantigh.logarhythm.data.room.SongMomentDao
import com.yasinjahantigh.logarhythm.data.room.SongMomentEntity
import com.yasinjahantigh.logarhythm.data.room.TrackEntity
import com.yasinjahantigh.logarhythm.domain.library.DuplicateFinder
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import javax.inject.Inject
import javax.inject.Singleton

data class BackupSummary(
    val playlists: Int,
    val playEvents: Int,
    val lyrics: Int,
    val skippedSongs: Int = 0
)

internal fun resolveBackupTrackId(
    backupId: String,
    backupMetadataKey: String,
    idToMetadataKey: Map<String, String>,
    metadataKeyToId: Map<String, String>
): String? = metadataKeyToId[backupMetadataKey]
    ?: backupId.takeIf { idToMetadataKey[it] == backupMetadataKey }

/**
 * One-file backup of everything that cannot be re-created from the music files: playlists,
 * favourites, listening history, edited / hidden lyrics, lyrics offsets, long-audio resume
 * points, song moments (notes + photos), Mood/Vibe tags, followed artists and the visible
 * appearance settings. Songs are stored by a small reference (id + title + artist + duration)
 * and matched to the library again on restore, so a backup also works on a different phone
 * where MediaStore ids differ. Streaming JSON via the platform's own parser keeps it
 * dependency-free and light on RAM.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val musicDao: MusicDao,
    private val playlistDao: PlaylistDao,
    private val lyricsDao: LyricsDao,
    private val songMomentDao: SongMomentDao,
    private val artistFollowDao: ArtistFollowDao,
    private val preferencesManager: PreferencesManager
) {
    private data class Ref(val id: String, val title: String, val artist: String, val durationMs: Long)

    private fun refKey(title: String, artist: String, durationMs: Long): String =
        DuplicateFinder.normalize(title) + "|" + DuplicateFinder.normalize(artist) + "|" + (durationMs / 2000L)

    private fun photoBytes(path: String?): ByteArray? = path
        ?.takeIf { it.isNotBlank() }
        ?.let { p -> runCatching { File(p).takeIf { it.isFile }?.readBytes() }.getOrNull() }
        ?.takeIf { it.isNotEmpty() }

    /** Restores a base64 moment photo into app storage and returns the new absolute path. */
    private fun writePhoto(encoded: String): String? = runCatching {
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        val dir = File(context.filesDir, "song_moments").apply { mkdirs() }
        val dest = File(dir, "moment_restored_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}.jpg")
        dest.writeBytes(bytes)
        dest.absolutePath
    }.getOrNull()

    // ------------------------------------------------------------------------------ export

    suspend fun export(uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val tracks = musicDao.getAllTracksOnce().associateBy { it.id }
            val playlists = playlistDao.getAllPlaylistEntitiesOnce()
            val playlistTracks = playlistDao.getAllPlaylistTracksOnce().groupBy { it.playlistId }
            val events = musicDao.getAllPlayEventsOnce()
            val lyrics = lyricsDao.getAllLyricsOnce().filter { it.source.startsWith("user") || it.source == "companion_file" || it.source == "deleted" }
            val offsets = lyricsDao.getAllOffsetsOnce()
            val resumes = musicDao.getAllResumePositionsOnce()
            val moments = songMomentDao.getAllOnce()
            val artists = artistFollowDao.getFollowedOnce()
            val tagged = tracks.values.filter { it.mood.isNotBlank() || it.vibe.isNotBlank() }

            // Build the song table first so every section can point at it by index.
            val index = LinkedHashMap<String, Int>()
            fun idx(id: String): Int? = if (tracks.containsKey(id)) index.getOrPut(id) { index.size } else null
            playlistTracks.values.flatten().forEach { idx(it.trackId) }
            events.forEach { idx(it.trackId) }
            lyrics.forEach { idx(it.trackId) }
            offsets.forEach { idx(it.trackId) }
            resumes.forEach { idx(it.trackId) }
            moments.forEach { idx(it.trackId) }
            tagged.forEach { idx(it.id) }

            val output = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Cannot open backup file")
            JsonWriter(OutputStreamWriter(output, Charsets.UTF_8)).use { w ->
                w.setIndent("")
                w.beginObject()
                w.name("format").value("logarhythm-backup")
                w.name("version").value(2)
                w.name("createdAt").value(System.currentTimeMillis())

                w.name("songs").beginArray()
                for (id in index.keys) {
                    val t = tracks.getValue(id)
                    w.beginObject()
                    w.name("id").value(t.id)
                    w.name("t").value(t.title)
                    w.name("a").value(t.artist)
                    w.name("d").value(t.durationMs)
                    w.endObject()
                }
                w.endArray()

                w.name("playlists").beginArray()
                for (p in playlists) {
                    w.beginObject()
                    w.name("name").value(p.name)
                    w.name("builtIn").value(p.isBuiltIn)
                    w.name("tracks").beginArray()
                    playlistTracks[p.id].orEmpty().sortedBy { it.orderIndex }
                        .forEach { pt -> idx(pt.trackId)?.let { w.value(it.toLong()) } }
                    w.endArray()
                    w.endObject()
                }
                w.endArray()

                w.name("events").beginArray()
                for (e in events) {
                    val i = idx(e.trackId) ?: continue
                    w.beginArray()
                    w.value(i.toLong()); w.value(e.timestamp); w.value(e.listenedMs); w.value(if (e.skipped) 1L else 0L)
                    w.endArray()
                }
                w.endArray()

                w.name("lyrics").beginArray()
                for (l in lyrics) {
                    val i = idx(l.trackId) ?: continue
                    w.beginObject()
                    w.name("i").value(i.toLong())
                    w.name("content").value(l.content)
                    w.name("synced").value(l.isSynced)
                    w.name("source").value(l.source)
                    w.endObject()
                }
                w.endArray()

                w.name("offsets").beginArray()
                for (o in offsets) {
                    val i = idx(o.trackId) ?: continue
                    w.beginArray(); w.value(i.toLong()); w.value(o.offsetMs); w.endArray()
                }
                w.endArray()

                w.name("resume").beginArray()
                for (r in resumes) {
                    val i = idx(r.trackId) ?: continue
                    w.beginArray(); w.value(i.toLong()); w.value(r.positionMs); w.endArray()
                }
                w.endArray()

                w.name("moments").beginArray()
                for (m in moments) {
                    val i = idx(m.trackId) ?: continue
                    w.beginObject()
                    w.name("i").value(i.toLong())
                    w.name("ts").value(m.timestampMs)
                    w.name("note").value(m.note)
                    w.name("created").value(m.createdAt)
                    photoBytes(m.photoPath)?.let { bytes ->
                        w.name("photo").value(Base64.encodeToString(bytes, Base64.NO_WRAP))
                    }
                    w.endObject()
                }
                w.endArray()

                w.name("tags").beginArray()
                for (t in tagged) {
                    val i = idx(t.id) ?: continue
                    w.beginObject()
                    w.name("i").value(i.toLong())
                    w.name("mood").value(t.mood)
                    w.name("vibe").value(t.vibe)
                    w.endObject()
                }
                w.endArray()

                w.name("artists").beginArray()
                for (a in artists) {
                    w.beginObject()
                    w.name("key").value(a.artistKey)
                    w.name("name").value(a.displayName)
                    a.artworkUrl?.let { w.name("art").value(it) }
                    w.name("known").value(a.knownTrackIdsJson)
                    a.latestTrackTitle?.let { w.name("latest").value(it) }
                    w.name("checked").value(a.lastCheckedAt)
                    w.name("followed").value(a.followedAt)
                    w.endObject()
                }
                w.endArray()

                w.name("settings").beginObject()
                w.name("themeMode").value(preferencesManager.themeMode.first())
                w.name("themeStyle").value(preferencesManager.themeStyle.first())
                w.name("themePresetId").value(preferencesManager.themePresetId.first())
                w.name("appFont").value(preferencesManager.appFont.first())
                w.name("privateSession").value(preferencesManager.privateSession.first())
                w.name("excludedFolders").beginArray()
                preferencesManager.excludedFolders.first().sorted().forEach { w.value(it) }
                w.endArray()
                w.endObject()
                w.endObject()
            }
            BackupSummary(playlists.count { !it.isBuiltIn || playlistTracks[it.id].orEmpty().isNotEmpty() }, events.size, lyrics.size)
        }
    }

    // ------------------------------------------------------------------------------ restore

    private class Parsed {
        class MomentRow(val i: Int, val ts: Long, val note: String, val created: Long, val photo: String?)
        val songs = ArrayList<Ref>()
        val playlists = ArrayList<Triple<String, Boolean, List<Int>>>()
        val events = ArrayList<LongArray>()
        val lyrics = ArrayList<Pair<Int, LyricsEntity>>()
        val offsets = ArrayList<LongArray>()
        val resume = ArrayList<LongArray>()
        val moments = ArrayList<MomentRow>()
        val tags = ArrayList<Triple<Int, String, String>>()
        val artists = ArrayList<FollowedArtistEntity>()
        var themeMode: String? = null
        var themeStyle: String? = null
        var themePresetId: String? = null
        var appFont: String? = null
        var privateSession: Boolean? = null
        var excludedFolders: List<String>? = null
    }

    suspend fun restore(uri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = context.contentResolver.openInputStream(uri)?.use { input ->
                parse(JsonReader(InputStreamReader(input, Charsets.UTF_8)))
            } ?: error("Cannot open backup file")

            val library = musicDao.getAllTracksOnce()
            val byKey = HashMap<String, TrackEntity>()
            val idToMetadataKey = library.associate { it.id to refKey(it.title, it.artist, it.durationMs) }
            library.forEach { byKey.putIfAbsent(refKey(it.title, it.artist, it.durationMs), it) }
            val metadataKeyToId = byKey.mapValues { it.value.id }
            val resolved: List<String?> = parsed.songs.map { ref ->
                val metadataKey = refKey(ref.title, ref.artist, ref.durationMs)
                resolveBackupTrackId(
                    backupId = ref.id,
                    backupMetadataKey = metadataKey,
                    idToMetadataKey = idToMetadataKey,
                    metadataKeyToId = metadataKeyToId
                )
            }
            fun at(i: Int): String? = resolved.getOrNull(i)

            var playlistCount = 0
            var eventCount = 0
            var lyricsCount = 0
            database.withTransaction {
                val existingPlaylists = playlistDao.getAllPlaylistEntitiesOnce()
                for ((name, builtIn, refs) in parsed.playlists) {
                    val targetId: Long = if (builtIn) {
                        playlistDao.insertPlaylist(PlaylistEntity(id = Playlist.FAVORITES_ID, name = Playlist.FAVORITES_NAME, isBuiltIn = true))
                        Playlist.FAVORITES_ID
                    } else {
                        existingPlaylists.firstOrNull { !it.isBuiltIn && it.name.equals(name, ignoreCase = true) }?.id
                            ?: playlistDao.insertPlaylist(PlaylistEntity(name = name))
                    }
                    val present = playlistDao.getPlaylistTrackIds(targetId).toHashSet()
                    var order = (playlistDao.getMaxOrderIndex(targetId) ?: -1) + 1
                    val rows = ArrayList<PlaylistTrackEntity>()
                    for (ref in refs) {
                        val id = at(ref) ?: continue
                        if (present.add(id)) rows += PlaylistTrackEntity(playlistId = targetId, trackId = id, orderIndex = order++)
                    }
                    if (rows.isNotEmpty()) playlistDao.insertPlaylistTracks(rows)
                    playlistCount++
                }

                val known = musicDao.getAllPlayEventsOnce().mapTo(HashSet()) { it.trackId + "@" + it.timestamp }
                val newEvents = ArrayList<PlayEventEntity>()
                for (e in parsed.events) {
                    val id = at(e[0].toInt()) ?: continue
                    if (known.add(id + "@" + e[1])) {
                        newEvents += PlayEventEntity(trackId = id, timestamp = e[1], listenedMs = e[2], skipped = e[3] == 1L)
                    }
                }
                newEvents.chunked(500).forEach { musicDao.insertPlayEvents(it) }
                eventCount = newEvents.size

                for ((ref, entity) in parsed.lyrics) {
                    val id = at(ref) ?: continue
                    lyricsDao.insertLyrics(entity.copy(trackId = id))
                    lyricsCount++
                }
                for (o in parsed.offsets) at(o[0].toInt())?.let { lyricsDao.setOffset(LyricsOffsetEntity(it, o[1])) }
                for (r in parsed.resume) {
                    at(r[0].toInt())?.let { musicDao.upsertResumePosition(ResumePositionEntity(it, r[1], System.currentTimeMillis())) }
                }

                val knownMoments = songMomentDao.getAllOnce()
                    .mapTo(HashSet()) { it.trackId + "@" + it.timestampMs + "@" + it.createdAt }
                for (m in parsed.moments) {
                    val id = at(m.i) ?: continue
                    if (!knownMoments.add(id + "@" + m.ts + "@" + m.created)) continue
                    songMomentDao.insert(
                        SongMomentEntity(
                            trackId = id,
                            timestampMs = m.ts,
                            note = m.note,
                            photoPath = m.photo?.let { writePhoto(it) },
                            createdAt = m.created
                        )
                    )
                }

                for ((refIndex, mood, vibe) in parsed.tags) {
                    val id = at(refIndex) ?: continue
                    if (mood.isBlank() && vibe.isBlank()) continue
                    musicDao.updateTrackMoodVibe(id, mood, vibe, System.currentTimeMillis())
                }

                parsed.artists.forEach { artistFollowDao.upsertArtist(it) }
            }

            parsed.themeMode?.let { preferencesManager.setThemeMode(it) }
            parsed.themeStyle?.let { preferencesManager.setThemeStyle(it) }
            parsed.themePresetId?.let { preferencesManager.setThemePresetId(it) }
            parsed.appFont?.let { preferencesManager.setAppFont(it) }
            parsed.privateSession?.let { preferencesManager.setPrivateSession(it) }
            parsed.excludedFolders?.let { preferencesManager.setExcludedFolders(it.toSet()) }
            BackupSummary(playlistCount, eventCount, lyricsCount, skippedSongs = resolved.count { it == null })
        }
    }

    private fun parse(r: JsonReader): Parsed {
        val out = Parsed()
        r.beginObject()
        var recognised = false
        while (r.hasNext()) {
            when (r.nextName()) {
                "format" -> recognised = r.nextString() == "logarhythm-backup"
                "songs" -> r.readArray {
                    var id = ""; var t = ""; var a = ""; var d = 0L
                    r.readObject { name ->
                        when (name) { "id" -> id = nextString(); "t" -> t = nextString(); "a" -> a = nextString(); "d" -> d = nextLong(); else -> skipValue() }
                    }
                    out.songs += Ref(id, t, a, d)
                }
                "playlists" -> r.readArray {
                    var name = ""; var builtIn = false; val refs = ArrayList<Int>()
                    r.readObject { key ->
                        when (key) {
                            "name" -> name = nextString()
                            "builtIn" -> builtIn = nextBoolean()
                            "tracks" -> { beginArray(); while (hasNext()) refs += nextInt(); endArray() }
                            else -> skipValue()
                        }
                    }
                    out.playlists += Triple(name, builtIn, refs)
                }
                "events" -> r.readArray { out.events += r.readLongRow() }
                "lyrics" -> r.readArray {
                    var i = -1; var content = ""; var synced = false; var source = "user_manual"
                    r.readObject { key ->
                        when (key) { "i" -> i = nextInt(); "content" -> content = nextString(); "synced" -> synced = nextBoolean(); "source" -> source = nextString(); else -> skipValue() }
                    }
                    out.lyrics += Pair(i, LyricsEntity(trackId = "", content = content, isSynced = synced, source = source))
                }
                "offsets" -> r.readArray { out.offsets += r.readLongRow() }
                "resume" -> r.readArray { out.resume += r.readLongRow() }
                "moments" -> r.readArray {
                    var i = -1; var ts = 0L; var note = ""; var created = 0L; var photo: String? = null
                    r.readObject { key ->
                        when (key) {
                            "i" -> i = nextInt()
                            "ts" -> ts = nextLong()
                            "note" -> note = nextString()
                            "created" -> created = nextLong()
                            "photo" -> photo = if (peek() == JsonToken.NULL) { nextNull(); null } else nextString()
                            else -> skipValue()
                        }
                    }
                    if (i >= 0) out.moments += Parsed.MomentRow(i, ts, note, created, photo)
                }
                "tags" -> r.readArray {
                    var i = -1; var mood = ""; var vibe = ""
                    r.readObject { key ->
                        when (key) {
                            "i" -> i = nextInt()
                            "mood" -> mood = nextString()
                            "vibe" -> vibe = nextString()
                            else -> skipValue()
                        }
                    }
                    if (i >= 0) out.tags += Triple(i, mood, vibe)
                }
                "artists" -> r.readArray {
                    var key = ""; var display = ""; var art: String? = null
                    var known = "[]"; var latest: String? = null; var checked = 0L; var followed = 0L
                    r.readObject { field ->
                        when (field) {
                            "key" -> key = nextString()
                            "name" -> display = nextString()
                            "art" -> art = if (peek() == JsonToken.NULL) { nextNull(); null } else nextString()
                            "known" -> known = nextString()
                            "latest" -> latest = if (peek() == JsonToken.NULL) { nextNull(); null } else nextString()
                            "checked" -> checked = nextLong()
                            "followed" -> followed = nextLong()
                            else -> skipValue()
                        }
                    }
                    if (key.isNotBlank()) {
                        out.artists += FollowedArtistEntity(key, display, art, known, latest, checked, followed)
                    }
                }
                "settings" -> r.readObject { field ->
                    when (field) {
                        "themeMode" -> out.themeMode = nextString()
                        "themeStyle" -> out.themeStyle = nextString()
                        "themePresetId" -> out.themePresetId = nextString()
                        "appFont" -> out.appFont = nextString()
                        "privateSession" -> out.privateSession = nextBoolean()
                        "excludedFolders" -> {
                            val folders = ArrayList<String>()
                            beginArray(); while (hasNext()) folders += nextString(); endArray()
                            out.excludedFolders = folders
                        }
                        else -> skipValue()
                    }
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        require(recognised) { "Not a LogaRhythm backup" }
        return out
    }

    private inline fun JsonReader.readArray(item: () -> Unit) {
        beginArray(); while (hasNext()) item(); endArray()
    }

    private inline fun JsonReader.readObject(entry: JsonReader.(String) -> Unit) {
        beginObject(); while (hasNext()) entry(nextName()); endObject()
    }

    private fun JsonReader.readLongRow(): LongArray {
        val values = ArrayList<Long>(4)
        beginArray()
        while (hasNext()) values += if (peek() == JsonToken.NULL) { nextNull(); 0L } else nextLong()
        endArray()
        return LongArray(maxOf(4, values.size)) { values.getOrElse(it) { 0L } }
    }
}
