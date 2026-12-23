package com.yasinjahantigh.logarhythm.data.repository

import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.room.PlaylistDao
import com.yasinjahantigh.logarhythm.data.room.PlaylistEntity
import com.yasinjahantigh.logarhythm.data.room.PlaylistTrackEntity
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.PlaylistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistRepositoryImpl private constructor(
    private val playlistDao: PlaylistDao,
    private val preferencesManager: PreferencesManager?,
    private val coverStore: PlaylistCoverStore?,
    @Suppress("UNUSED_PARAMETER") marker: Int
) : PlaylistRepository {
    @Inject
    constructor(
        playlistDao: PlaylistDao,
        preferencesManager: PreferencesManager,
        coverStore: PlaylistCoverStore
    ) : this(playlistDao, preferencesManager, coverStore, 0)

    constructor(playlistDao: PlaylistDao) : this(playlistDao, null, null, 0)

    init {
        CoroutineScope(Dispatchers.IO).launch {
            ensureFavoritesPlaylist()
        }
    }

    private suspend fun ensureFavoritesPlaylist() {
        playlistDao.insertPlaylist(
            PlaylistEntity(
                id = Playlist.FAVORITES_ID,
                name = Playlist.FAVORITES_NAME,
                isBuiltIn = true
            )
        )
    }

    override fun getAllPlaylists(): Flow<List<Playlist>> {
        return playlistDao.getAllPlaylists().map { list ->
            list.map { it.toDomain() }
        }
    }

    override fun getPlaylistById(playlistId: Long): Flow<Playlist?> {
        return playlistDao.getPlaylistById(playlistId).map { it?.toDomain() }
    }

    override fun getPlaylistTracks(playlistId: Long): Flow<List<Track>> {
        return playlistDao.getPlaylistTracks(playlistId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun createPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return@withContext -1L
        playlistDao.insertPlaylist(PlaylistEntity(name = trimmed))
    }

    override suspend fun renamePlaylist(playlistId: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isNotBlank() && playlistId != Playlist.FAVORITES_ID) {
            playlistDao.renamePlaylist(playlistId, trimmed)
        }
    }

    override suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        if (playlistId != Playlist.FAVORITES_ID) {
            val name = playlistDao.getPlaylistById(playlistId).first()?.name
            playlistDao.deletePlaylist(playlistId)
            coverStore?.clearCover(playlistId)
            if (!name.isNullOrBlank()) {
                preferencesManager?.addPendingDeletedPlaylist(name)
            }
        }
    }

    override suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
        ensureFavoritesPlaylist()
        playlistDao.prependPlaylistTracks(playlistId, listOf(trackId))
    }

    override suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
        playlistDao.deletePlaylistTrack(playlistId, trackId)
    }

    override suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<String>) =
        withContext(Dispatchers.IO) {
            if (trackIds.isEmpty()) return@withContext
            ensureFavoritesPlaylist()
            playlistDao.prependPlaylistTracks(playlistId, trackIds)
        }

    override suspend fun reorderPlaylistTracks(
        playlistId: Long,
        fromIndex: Int,
        toIndex: Int
    ) = withContext(Dispatchers.IO) {
        playlistDao.reorderPlaylist(playlistId, fromIndex, toIndex)
    }

    override fun isTrackFavorite(trackId: String): Flow<Boolean> {
        return playlistDao.isTrackInPlaylist(Playlist.FAVORITES_ID, trackId)
    }

    override suspend fun toggleFavorite(trackId: String) = withContext(Dispatchers.IO) {
        ensureFavoritesPlaylist()
        val isFav = playlistDao.isTrackInPlaylist(Playlist.FAVORITES_ID, trackId).first()
        if (isFav) {
            val removed = playlistDao.getPlaylistTracks(Playlist.FAVORITES_ID).first().firstOrNull { it.id == trackId }
            playlistDao.deletePlaylistTrack(Playlist.FAVORITES_ID, trackId)
            if (removed != null) {
                preferencesManager?.addPendingUnfavoritedKey(removed.artist, removed.title)
            }
        } else {
            playlistDao.prependPlaylistTracks(Playlist.FAVORITES_ID, listOf(trackId))
        }
    }

    override suspend fun addFavorites(trackIds: List<String>) = withContext(Dispatchers.IO) {
        if (trackIds.isEmpty()) return@withContext
        ensureFavoritesPlaylist()
        playlistDao.prependPlaylistTracks(Playlist.FAVORITES_ID, trackIds)
    }

    override fun getAllPlaylistArtworkUris(): Flow<Map<Long, List<String>>> {
        val trackArtFlow = playlistDao.getAllPlaylistArtworkRows().map { rows ->
            rows.groupBy { it.playlistId }
                .mapValues { (_, items) ->
                    items.map { it.artworkUri }.distinct().take(4)
                }
        }
        val customFlow = coverStore?.covers ?: return trackArtFlow
        return combine(trackArtFlow, customFlow) { trackArt, custom ->
            if (custom.isEmpty()) {
                trackArt
            } else {
                val merged = trackArt.toMutableMap()
                custom.forEach { (id, uri) -> merged[id] = listOf(uri) }
                merged
            }
        }
    }
}
