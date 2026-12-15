package com.yasinjahantigh.logarhythm.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import com.yasinjahantigh.logarhythm.core.artwork.ArtworkVersionStore
import com.yasinjahantigh.logarhythm.core.utils.SearchUtils
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.room.DownloadDao
import com.yasinjahantigh.logarhythm.data.room.MusicDao
import com.yasinjahantigh.logarhythm.data.room.PlaylistDao
import com.yasinjahantigh.logarhythm.data.room.TrackEntity
import com.yasinjahantigh.logarhythm.data.sources.LocalMusicSource
import com.yasinjahantigh.logarhythm.data.tagger.AudioFileTagWriter
import com.yasinjahantigh.logarhythm.data.tagger.TagWriteOutcome
import com.yasinjahantigh.logarhythm.data.tagger.engine.TagEdit
import com.yasinjahantigh.logarhythm.domain.library.ArtistIndex
import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitConfig
import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitter
import com.yasinjahantigh.logarhythm.domain.library.MetadataNormalizer
import com.yasinjahantigh.logarhythm.domain.library.TagSuggestionCleaner
import com.yasinjahantigh.logarhythm.domain.model.Album
import com.yasinjahantigh.logarhythm.domain.model.Artist
import com.yasinjahantigh.logarhythm.domain.model.ArtistProfile
import com.yasinjahantigh.logarhythm.domain.model.Folder
import com.yasinjahantigh.logarhythm.domain.model.Genre
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.model.TrackEdit
import com.yasinjahantigh.logarhythm.domain.model.TrackEditFailure
import com.yasinjahantigh.logarhythm.domain.model.TrackEditResult
import com.yasinjahantigh.logarhythm.domain.model.TrackPlayStat
import com.yasinjahantigh.logarhythm.domain.repository.TrackRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext
import androidx.room.withTransaction
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class TrackRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localMusicSource: LocalMusicSource,
    private val musicDao: MusicDao,
    private val playlistDao: PlaylistDao,
    private val downloadDao: DownloadDao,
    private val musicDatabase: com.yasinjahantigh.logarhythm.data.room.MusicDatabase,
    private val preferencesManager: PreferencesManager,
    private val audioFileTagWriter: AudioFileTagWriter
) : TrackRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sharedPolicy = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L, replayExpirationMillis = 0L)

    private val allTracksShared: Flow<List<Track>> = combine(
        musicDao.getAllTracks().distinctUntilChanged(),
        preferencesManager.hiddenTrackIds
    ) { list, hiddenIds ->
        if (hiddenIds.isEmpty()) {
            list.map { it.toDomain() }
        } else {
            val result = ArrayList<Track>(list.size)
            for (i in list.indices) {
                val entity = list[i]
                if (entity.id !in hiddenIds) result.add(entity.toDomain())
            }
            result
        }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .shareIn(repoScope, sharedPolicy, replay = 1)

    override fun getAllTracks(): Flow<List<Track>> = allTracksShared

    override fun getHiddenTracks(): Flow<List<Track>> {
        return combine(musicDao.getAllTracks().distinctUntilChanged(), preferencesManager.hiddenTrackIds) { list, hiddenIds ->
            if (hiddenIds.isEmpty()) emptyList()
            else list.mapNotNull { entity -> if (entity.id in hiddenIds) entity.toDomain() else null }
        }.flowOn(Dispatchers.Default).distinctUntilChanged()
    }

    override fun getTrackById(id: String): Flow<Track?> {
        return musicDao.getTrackById(id).map { it?.toDomain() }.distinctUntilChanged()
    }

    override fun searchTracks(query: String): Flow<List<Track>> {
        val tokens = SearchUtils.prepareTokens(query)
        return getAllTracks().map { allTracks ->
            if (tokens.isEmpty()) allTracks
            else allTracks.filter { track ->
                val searchable = "${track.title} ${track.artist} ${track.album} ${track.genre}"
                SearchUtils.matchesPreparedTokens(searchable, tokens)
            }
        }.flowOn(Dispatchers.Default)
    }

    override fun searchAlbums(query: String): Flow<List<Album>> {
        val tokens = SearchUtils.prepareTokens(query)
        return getAlbums().map { allAlbums ->
            if (tokens.isEmpty()) allAlbums
            else allAlbums.filter { album ->
                val searchable = "${album.name} ${album.artist}"
                SearchUtils.matchesPreparedTokens(searchable, tokens)
            }
        }.flowOn(Dispatchers.Default)
    }

    override fun searchArtists(query: String): Flow<List<Artist>> {
        val tokens = SearchUtils.prepareTokens(query)
        return getArtists().map { allArtists ->
            if (tokens.isEmpty()) allArtists
            else allArtists.filter { artist ->
                SearchUtils.matchesPreparedTokens(artist.name, tokens)
            }
        }.flowOn(Dispatchers.Default)
    }

    override fun searchGenres(query: String): Flow<List<Genre>> {
        val tokens = SearchUtils.prepareTokens(query)
        return getGenres().map { allGenres ->
            if (tokens.isEmpty()) allGenres
            else allGenres.filter { genre ->
                SearchUtils.matchesPreparedTokens(genre.name, tokens)
            }
        }.flowOn(Dispatchers.Default)
    }

    private val albumsShared: Flow<List<Album>> = allTracksShared.map { tracks ->
        class AlbumAcc(
            val name: String,
            val artist: String,
            var trackCount: Int,
            var artworkUri: String?,
            var year: Int
        )
        val map = LinkedHashMap<Pair<String, String>, AlbumAcc>()
        for (i in tracks.indices) {
            val track = tracks[i]
            // The full album-artist string stays the grouping key: "A & B" is its own album
            // artist and must not collapse into either solo artist's discography.
            val artistKey = track.albumArtist.ifBlank { track.artist }
            val key = track.album to artistKey
            val existing = map[key]
            if (existing == null) {
                map[key] = AlbumAcc(track.album, artistKey, 1, track.artworkUri, track.year)
            } else {
                existing.trackCount++
                if (existing.artworkUri.isNullOrBlank() && !track.artworkUri.isNullOrBlank()) {
                    existing.artworkUri = track.artworkUri
                }
                if (track.year > existing.year) existing.year = track.year
            }
        }
        map.values.map {
            Album(
                id = "album:${it.name}:${it.artist}",
                name = it.name,
                artist = it.artist,
                trackCount = it.trackCount,
                artworkUri = it.artworkUri,
                year = it.year
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .shareIn(repoScope, sharedPolicy, replay = 1)

    override fun getAlbums(): Flow<List<Album>> = albumsShared

    private fun splitConfig(): Flow<ArtistSplitConfig> =
        combine(
            preferencesManager.splitArtists,
            preferencesManager.artistSeparators,
            preferencesManager.artistNeverSplit
        ) { enabled, raw, neverSplit ->
            if (enabled) {
                ArtistSplitConfig(
                    enabled = true,
                    separators = ArtistSplitter.parseSeparators(raw),
                    neverSplit = neverSplit
                )
            } else {
                ArtistSplitConfig.OFF
            }
        }.distinctUntilChanged()

    private val artistIndexShared: Flow<ArtistIndex> =
        splitConfig().flatMapLatest { config ->
            allTracksShared.map { tracks -> ArtistIndex.build(tracks, config) }
                .flowOn(Dispatchers.Default)
        }.shareIn(repoScope, sharedPolicy, replay = 1)

    private fun artistIndexFlow(): Flow<ArtistIndex> = artistIndexShared

    private val artistsShared: Flow<List<Artist>> =
        artistIndexShared.map { it.artists }.distinctUntilChanged().shareIn(repoScope, sharedPolicy, replay = 1)

    override fun getArtists(): Flow<List<Artist>> = artistsShared

    override fun getArtistProfile(artist: String): Flow<ArtistProfile?> =
        combine(artistIndexFlow(), getPlayStats()) { index, playStats ->
            index.profileOf(artist)?.let { profile ->
                profile.copy(topTracks = rankTopTracks(profile.tracks, playStats))
            }
        }

    private fun rankTopTracks(tracks: List<Track>, playStats: Map<String, TrackPlayStat>): List<Track> =
        tracks.sortedWith(
            compareByDescending<Track> { playStats[it.id]?.playCount ?: 0 }
                .thenByDescending { playStats[it.id]?.lastPlayedAt ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        ).take(5)

    private val playStatsShared: Flow<Map<String, TrackPlayStat>> =
        musicDao.getPlayStats()
            .distinctUntilChanged()
            .map { stats -> stats.associateBy { it.trackId } }
            .flowOn(Dispatchers.Default)
            .shareIn(repoScope, sharedPolicy, replay = 1)

    override fun getPlayStats(): Flow<Map<String, TrackPlayStat>> = playStatsShared

    private val favoriteTrackIdsShared: Flow<Set<String>> =
        playlistDao.observePlaylistTrackIds(Playlist.FAVORITES_ID)
            .distinctUntilChanged()
            .map { ids -> ids.toHashSet() as Set<String> }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()
            .shareIn(repoScope, sharedPolicy, replay = 1)

    override fun getFavoriteTrackIds(): Flow<Set<String>> = favoriteTrackIdsShared

    private val downloadedTrackUrisShared: Flow<Set<String>> =
        downloadDao.observeSavedContentUris()
            .distinctUntilChanged()
            .map { uris -> uris.filterTo(HashSet()) { it.isNotBlank() } as Set<String> }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()
            .shareIn(repoScope, sharedPolicy, replay = 1)

    override fun getDownloadedTrackUris(): Flow<Set<String>> = downloadedTrackUrisShared

    private val foldersShared: Flow<List<Folder>> = allTracksShared.map { tracks ->
        val byFolder = LinkedHashMap<String, Int>()
        for (i in tracks.indices) {
            val folder = tracks[i].folder
            if (folder.isNotBlank()) {
                byFolder[folder] = (byFolder[folder] ?: 0) + 1
            }
        }
        byFolder.entries.map {
            Folder(
                id = "folder:${it.key}",
                name = it.key,
                trackCount = it.value
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .shareIn(repoScope, sharedPolicy, replay = 1)

    override fun getFolders(): Flow<List<Folder>> = foldersShared

    private val genresShared: Flow<List<Genre>> = allTracksShared.map { tracks ->
        val byGenre = LinkedHashMap<String, Int>()
        for (i in tracks.indices) {
            val genre = tracks[i].genre
            if (genre.isNotBlank() && !genre.equals("Unknown Genre", ignoreCase = true)) {
                byGenre[genre] = (byGenre[genre] ?: 0) + 1
            }
        }
        byGenre.entries.map {
            Genre(
                id = "genre:${it.key}",
                name = it.key,
                trackCount = it.value
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .shareIn(repoScope, sharedPolicy, replay = 1)

    override fun getGenres(): Flow<List<Genre>> = genresShared

    override fun getTracksByAlbum(album: String, albumArtist: String): Flow<List<Track>> {
        return getAllTracks().map { tracks ->
            tracks.filter { it.album == album && it.albumArtist.ifBlank { it.artist } == albumArtist }
                .sortedWith(
                    compareBy<Track> { it.discNumber.coerceAtLeast(0) }
                        .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
                )
        }.flowOn(Dispatchers.Default)
    }

    override fun getTracksByArtist(artist: String): Flow<List<Track>> =
        artistIndexFlow().map { it.tracksOf(artist) }

    override fun getTracksByFolder(folder: String): Flow<List<Track>> {
        return getAllTracks().map { tracks ->
            tracks.filter { it.folder.equals(folder, ignoreCase = true) }
        }
    }

    override fun getTracksByGenre(genre: String): Flow<List<Track>> {
        return getAllTracks().map { tracks ->
            tracks.filter { it.genre.equals(genre, ignoreCase = true) }
        }
    }

    override fun getAlbumByName(album: String, albumArtist: String): Flow<Album?> {
        return getAlbums().map { list -> list.firstOrNull { it.name == album && it.artist == albumArtist } }
    }

    override fun getArtistByName(artist: String): Flow<Artist?> =
        artistIndexFlow().map { it.artistOf(artist) }

    override fun getGenreByName(genre: String): Flow<Genre?> {
        return getGenres().map { list -> list.firstOrNull { it.name.equals(genre, ignoreCase = true) } }
    }

    override suspend fun refreshTracks() = withContext(Dispatchers.IO) {
        val minSec = preferencesManager.minTrackLengthSec.first()
        val showSystemAudio = preferencesManager.showSystemAudio.first()
        // Turning system audio on drops the built-in folder defaults, but keeps exclusions
        // the user selected explicitly.
        val excludedFolders = if (showSystemAudio) {
            preferencesManager.customExcludedFolders.first()
        } else {
            preferencesManager.excludedFolders.first()
        }
        val whitelistMode = preferencesManager.folderWhitelistMode.first()
        val whitelistedFolders = preferencesManager.whitelistedFolders.first()
        val existing = musicDao.getTracksBySourceType(SourceType.LOCAL.prefix)
        val existingMap = existing.associateBy { it.id }
        val scanned = localMusicSource.scanTracks(
            minDurationMs = minSec * 1000L,
            excludedFolders = excludedFolders,
            showSystemAudio = showSystemAudio,
            whitelistMode = whitelistMode,
            whitelistedFolders = whitelistedFolders,
            existingById = existingMap
        )

        val toInsert = mutableListOf<TrackEntity>()
        val toUpdate = mutableListOf<TrackEntity>()
        val seenIds = mutableSetOf<String>()

        for (track in scanned) {
            seenIds.add(track.id)
            val current = existingMap[track.id]
            val newEntity = TrackEntity.fromDomain(track)

            if (current == null) {
                toInsert.add(newEntity)
            } else if (current != newEntity) {
                // If file timestamp hasn't changed externally, preserve user's manual edits
                // unless this rescan auto-cleaned placeholder/dirty tags or populated missing fields.
                if (current.dateModified == newEntity.dateModified && !isAutoCleanedUpgrade(current, newEntity)) {
                    val preservedEntity = newEntity.copy(
                        title = current.title,
                        artist = current.artist,
                        album = current.album,
                        genre = resolvePreservedGenre(current.genre, newEntity.genre),
                        albumArtist = current.albumArtist.ifBlank { newEntity.albumArtist },
                        year = if (current.year == 0 && newEntity.year > 0) newEntity.year else current.year,
                        trackNumber = if (current.trackNumber == 0 && newEntity.trackNumber > 0) newEntity.trackNumber else current.trackNumber,
                        discNumber = if (current.discNumber == 0 && newEntity.discNumber > 0) newEntity.discNumber else current.discNumber,
                        composer = current.composer.ifBlank { newEntity.composer }
                    )
                    if (current != preservedEntity) {
                        toUpdate.add(preservedEntity)
                    }
                } else {
                    toUpdate.add(newEntity)
                }
            }
        }

        // Tracker rows are part of the scan result too, so a module that is gone from disk is dropped
        // here like any other missing file.
        val toDeleteIds = existing.map { it.id }.filter { it !in seenIds }

        musicDao.syncLocalTracks(toInsert, toUpdate, toDeleteIds)
    }

    private fun isAutoCleanedUpgrade(current: TrackEntity, newEntity: TrackEntity): Boolean {
        val cleaned = TagSuggestionCleaner.clean(
            title = current.title,
            artist = current.artist,
            album = current.album,
            genre = current.genre,
            year = current.year,
            albumArtist = current.albumArtist
        )
        val upgradedPlaceholder =
            (MetadataNormalizer.isPlaceholderField(current.title) && !MetadataNormalizer.isPlaceholderField(newEntity.title)) ||
                (MetadataNormalizer.isPlaceholderField(current.artist) && !MetadataNormalizer.isPlaceholderField(newEntity.artist)) ||
                (MetadataNormalizer.isPlaceholderField(current.album) && !MetadataNormalizer.isPlaceholderField(newEntity.album))

        val matchesCleanedText =
            (current.title == newEntity.title ||
                MetadataNormalizer.normalizeForComparison(cleaned.title) == MetadataNormalizer.normalizeForComparison(newEntity.title)) &&
                (current.artist == newEntity.artist ||
                    MetadataNormalizer.normalizeForComparison(cleaned.artist) == MetadataNormalizer.normalizeForComparison(newEntity.artist)) &&
                (current.album == newEntity.album ||
                    MetadataNormalizer.normalizeForComparison(cleaned.album) == MetadataNormalizer.normalizeForComparison(newEntity.album))

        val textActuallyImproved =
            current.title != newEntity.title ||
                current.artist != newEntity.artist ||
                current.album != newEntity.album

        return upgradedPlaceholder || (textActuallyImproved && matchesCleanedText)
    }

    private fun resolvePreservedGenre(currentGenre: String, scannedGenre: String): String {
        val canonicalCurrent = MetadataNormalizer.canonicalizeGenre(currentGenre, "Unknown Genre")
        return if (MetadataNormalizer.isPlaceholderGenre(canonicalCurrent) && !MetadataNormalizer.isPlaceholderGenre(scannedGenre)) {
            scannedGenre
        } else {
            canonicalCurrent
        }
    }

    override suspend fun updateTrackMetadata(
        id: String,
        title: String,
        artist: String,
        album: String,
        genre: String
    ): Track? = withContext(Dispatchers.IO) {
        val existing = musicDao.getTrackByIdOnce(id) ?: return@withContext null
        val cleanTitle = title.trim().ifBlank { "Unknown Title" }
        val cleanArtist = artist.trim().ifBlank { "Unknown Artist" }
        val cleanAlbum = album.trim().ifBlank { "Unknown Album" }
        val cleanGenre = genre.trim().ifBlank { "Unknown Genre" }

        // Do not mutate Room until the physical file's embedded tags have been written
        // and read back. Remote/non-local tracks are not local file-tag targets.
        withContext(NonCancellable) {
            // Once the user-authorized file write begins, finish the file/Room commit pair
            // despite navigation or cancellation so the UI cannot leave stale Room metadata.
            val wroteAndVerified = audioFileTagWriter.writeTagsToFileAndMediaStore(
                track = existing.toDomain(), // diffed against the file's current values
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                genre = cleanGenre
            )
            if (!wroteAndVerified) return@withContext null

            musicDao.updateTrackMetadata(
                id = id,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                albumArtist = existing.albumArtist,
                genre = cleanGenre,
                year = existing.year,
                trackNumber = existing.trackNumber,
                discNumber = existing.discNumber,
                composer = existing.composer,
                mood = existing.mood,
                vibe = existing.vibe,
                dateModified = existing.dateModified
            )
            musicDao.getTrackByIdOnce(id)?.toDomain()
        }
    }

    override suspend fun updateTrackMoodVibe(id: String, mood: String, vibe: String, dateModified: Long) {
        musicDao.updateTrackMoodVibe(id = id, mood = mood, vibe = vibe, dateModified = dateModified)
    }

    override suspend fun updateTrackDetails(id: String, edit: TrackEdit): TrackEditResult =
        withContext(Dispatchers.IO) {
            val existing = musicDao.getTrackByIdOnce(id)
                ?: return@withContext TrackEditResult.Failure(TrackEditFailure.FAILED)
            if (!id.startsWith("local:")) {
                return@withContext TrackEditResult.Failure(TrackEditFailure.NOT_LOCAL)
            }

            val cleanTitle = edit.title.trim().ifBlank { "Unknown Title" }
            val cleanArtist = edit.artist.trim().ifBlank { "Unknown Artist" }
            val cleanAlbum = edit.album.trim().ifBlank { "Unknown Album" }
            val cleanAlbumArtist = edit.albumArtist.trim()
            val cleanGenre = edit.genre.trim().ifBlank { "Unknown Genre" }
            val cleanComposer = edit.composer.trim()
            val cleanMood = edit.mood.trim()
            val cleanVibe = edit.vibe.trim()

            fun textEdit(newValue: String, oldValue: String, placeholder: String): String? {
                val old = oldValue.trim()
                if (newValue == old) return null
                return if (newValue.equals(placeholder, ignoreCase = true)) "" else newValue
            }
            fun rawEdit(newValue: String, oldValue: String): String? =
                if (newValue == oldValue.trim()) null else newValue

            val year = edit.year.coerceAtLeast(0)
            val trackNumber = edit.trackNumber.coerceAtLeast(0)
            val discNumber = edit.discNumber.coerceAtLeast(0)
            val editArtwork = edit.artwork
            val artworkEdit: ByteArray? = when {
                edit.removeArtwork -> ByteArray(0)
                editArtwork != null && editArtwork.isNotEmpty() -> editArtwork
                else -> null
            }
            val tagEdit = TagEdit(
                title = textEdit(cleanTitle, existing.title, "Unknown Title"),
                artist = textEdit(cleanArtist, existing.artist, "Unknown Artist"),
                album = textEdit(cleanAlbum, existing.album, "Unknown Album"),
                albumArtist = rawEdit(cleanAlbumArtist, existing.albumArtist),
                genre = textEdit(cleanGenre, existing.genre, "Unknown Genre"),
                year = if (year == existing.year) null else year.takeIf { it > 0 }?.toString() ?: "",
                trackNumber = if (trackNumber == existing.trackNumber) null else trackNumber,
                discNumber = if (discNumber == existing.discNumber) null else discNumber,
                composer = rawEdit(cleanComposer, existing.composer),
                mood = rawEdit(cleanMood, existing.mood),
                vibe = rawEdit(cleanVibe, existing.vibe),
                artwork = artworkEdit,
                artworkMime = edit.artworkMime.takeIf { artworkEdit != null && artworkEdit.isNotEmpty() }
            )

            val outcome = if (tagEdit.isEmpty) {
                TagWriteOutcome.Success
            } else {
                withContext(NonCancellable) {
                    audioFileTagWriter.applyEdit(existing.toDomain(), tagEdit)
                }
            }
            when (outcome) {
                TagWriteOutcome.Success -> Unit
                is TagWriteOutcome.Unsupported ->
                    return@withContext TrackEditResult.Failure(TrackEditFailure.UNSUPPORTED, outcome.reason)
                TagWriteOutcome.Denied ->
                    return@withContext TrackEditResult.Failure(TrackEditFailure.DENIED)
                TagWriteOutcome.NoSpace ->
                    return@withContext TrackEditResult.Failure(TrackEditFailure.NO_SPACE)
                TagWriteOutcome.Failed ->
                    return@withContext TrackEditResult.Failure(TrackEditFailure.FAILED)
            }

            musicDao.updateTrackMetadata(
                id = id,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                albumArtist = cleanAlbumArtist,
                genre = cleanGenre,
                year = year,
                trackNumber = trackNumber,
                discNumber = discNumber,
                composer = cleanComposer,
                mood = cleanMood,
                vibe = cleanVibe,
                dateModified = System.currentTimeMillis() / 1000
            )
            ArtworkVersionStore.bump(existing.uri)
            musicDao.getTrackByIdOnce(id)?.toDomain()
                ?.let { TrackEditResult.Success(it) }
                ?: TrackEditResult.Failure(TrackEditFailure.FAILED)
        }

    /**
     * Delete through the MediaStore URI, not a stale DATA filesystem path. On modern
     * Android the platform can surface recoverable consent as a SecurityException;
     * callers receive false and the Room/playlist records are deliberately retained.
     */
    override suspend fun deleteTrack(track: Track): Boolean = withContext(Dispatchers.IO) {
        if (!track.id.startsWith("local:")) {
            if (track.filePath.isNotBlank()) {
                runCatching { File(track.filePath).delete() }
            }
            withContext(NonCancellable) {
                musicDatabase.withTransaction {
                    musicDao.deleteTracksByIds(listOf(track.id))
                    playlistDao.removeTrackFromAllPlaylists(track.id)
                }
            }
            return@withContext true
        }

        val mediaStoreId = track.id.removePrefix("local:").toLongOrNull() ?: return@withContext false
        val uri = runCatching { Uri.parse(track.uri) }.getOrNull()
            ?.takeIf {
                it.scheme.equals("content", ignoreCase = true) &&
                    it.authority.equals("media", ignoreCase = true)
            } ?: ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaStoreId)
        val file = if (track.filePath.isNotBlank()) File(track.filePath) else null

        try {
            if (file != null && file.exists()) {
                runCatching { file.delete() }
            }
            val rowsDeleted = runCatching { context.contentResolver.delete(uri, null, null) }.getOrDefault(0)

            val isGoneOrTrashed = runCatching {
                val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    arrayOf(MediaStore.Audio.Media._ID, MediaStore.MediaColumns.IS_TRASHED)
                } else {
                    arrayOf(MediaStore.Audio.Media._ID)
                }
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (!cursor.moveToFirst()) {
                        true
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val trashedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                        trashedIdx >= 0 && cursor.getInt(trashedIdx) == 1
                    } else {
                        false
                    }
                } ?: (file != null && !file.exists())
            }.getOrDefault(rowsDeleted > 0 || (file != null && !file.exists()))

            if (isGoneOrTrashed || rowsDeleted > 0 || (file != null && !file.exists())) {
                withContext(NonCancellable) {
                    musicDatabase.withTransaction {
                        musicDao.deleteTracksByIds(listOf(track.id))
                        playlistDao.removeTrackFromAllPlaylists(track.id)
                    }
                }
                return@withContext true
            }
            return@withContext false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            val fileGone = file != null && !file.exists()
            if (fileGone) {
                withContext(NonCancellable) {
                    musicDatabase.withTransaction {
                        musicDao.deleteTracksByIds(listOf(track.id))
                        playlistDao.removeTrackFromAllPlaylists(track.id)
                    }
                }
                return@withContext true
            }
            false
        }
    }

    override suspend fun deleteTracks(tracks: List<Track>): Int = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext 0
        var deletedCount = 0
        val deletedIds = mutableListOf<String>()

        for (track in tracks) {
            val ok = deleteTrack(track)
            if (ok) {
                deletedCount++
                deletedIds.add(track.id)
            }
        }
        if (deletedIds.isNotEmpty()) {
            withContext(NonCancellable) {
                musicDatabase.withTransaction {
                    musicDao.deleteTracksByIds(deletedIds)
                    playlistDao.removeTracksFromAllPlaylists(deletedIds)
                }
            }
        }
        deletedCount
    }

    override fun getAllDeviceFolderNames(): Flow<List<String>> =
        combine(
            musicDao.getAllFolders(),
            preferencesManager.excludedFolders
        ) { dbFolders, excluded ->
            val onDevice = localMusicSource.scanAllFolderNames()
            val all = (dbFolders.map { it.folder } + excluded + onDevice + LocalMusicSource.DEFAULT_EXCLUDED_FOLDERS)
                .filter { it.isNotBlank() }
                .distinct()
                .sortedWith(String.CASE_INSENSITIVE_ORDER)
            all
        }.flowOn(Dispatchers.IO)

    override suspend fun hideTrack(trackId: String) {
        preferencesManager.hideTrack(trackId)
    }

    override suspend fun unhideTrack(trackId: String) {
        preferencesManager.unhideTrack(trackId)
    }

    override suspend fun unhideAllTracks() {
        preferencesManager.unhideAllTracks()
    }

    override suspend fun excludeFolder(folder: String) {
        preferencesManager.excludeFolder(folder)
        refreshTracks()
    }
}
