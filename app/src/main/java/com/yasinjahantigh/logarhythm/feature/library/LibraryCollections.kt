package com.yasinjahantigh.logarhythm.feature.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.Album
import com.yasinjahantigh.logarhythm.domain.model.Artist
import com.yasinjahantigh.logarhythm.domain.model.Folder
import com.yasinjahantigh.logarhythm.domain.model.Genre
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage
import com.yasinjahantigh.logarhythm.ui.components.artBrushFor
import com.yasinjahantigh.logarhythm.ui.components.cleanMetaOrNull
import com.yasinjahantigh.logarhythm.ui.components.formatCount
import com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding

/** Friendly empty state shared by every library category. */
@Composable
fun LibraryEmptyHint(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/** Big square covers, two (or more) per row. The song count rides on the cover as a small badge. */
@Composable
fun AlbumsTabContent(
    albums: List<Album>,
    onAlbumClick: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (albums.isEmpty()) {
        LibraryEmptyHint(
            text = stringResource(R.string.empty_albums),
            icon = Icons.Filled.Album,
            modifier = modifier
        )
        return
    }
    val bottomPadding = LocalPlaybackBottomPadding.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = modifier.fillMaxSize().testTag("albums_grid"),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items(items = albums, key = { it.id }) { album ->
            val name = album.name.cleanMetaOrNull() ?: stringResource(R.string.unknown_album)
            val artist = album.artist.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onAlbumClick(album.name, album.artist) }
            ) {
                Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                    ArtworkImage(
                        uri = album.artworkUri,
                        fallbackKey = name,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(24.dp),
                        glyphSize = 44.sp,
                        contentDescription = stringResource(R.string.cd_album_item, name)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = formatCount(album.trackCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp)
                )
            }
        }
    }
}

private enum class ArtistSortMode { MOST_SONGS, NAME, MOST_ALBUMS }

/** Clean, decluttered Spotify/Apple Music-style artist list with dedicated sort, filter & fallback artwork. */
@Composable
fun ArtistsTabContent(
    artists: List<Artist>,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    artistPhotos: Map<String, String> = emptyMap(),
    fallbackArtworks: Map<String, String> = emptyMap(),
    onOpenSmartOrganizer: (() -> Unit)? = null
) {
    if (artists.isEmpty()) {
        LibraryEmptyHint(
            text = stringResource(R.string.empty_artists),
            icon = Icons.Filled.Person,
            modifier = modifier
        )
        return
    }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf(ArtistSortMode.MOST_SONGS) }
    var hideSingleTrack by rememberSaveable { mutableStateOf(false) }

    val displayedArtists = remember(artists, filterQuery, sortMode, hideSingleTrack) {
        val normQuery = com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(filterQuery.trim()).lowercase()
        val filtered = artists.filter { artist ->
            (!hideSingleTrack || artist.trackCount >= 2) &&
                (normQuery.isEmpty() || com.yasinjahantigh.logarhythm.core.utils.SearchUtils.normalize(artist.name).lowercase().contains(normQuery))
        }
        when (sortMode) {
            ArtistSortMode.MOST_SONGS -> filtered.sortedWith(
                compareByDescending<Artist> { it.trackCount }
                    .thenByDescending { it.albumCount }
                    .thenBy { it.name.lowercase() }
            )
            ArtistSortMode.NAME -> filtered.sortedBy { it.name.lowercase() }
            ArtistSortMode.MOST_ALBUMS -> filtered.sortedWith(
                compareByDescending<Artist> { it.albumCount }
                    .thenByDescending { it.trackCount }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    val bottomPadding = LocalPlaybackBottomPadding.current
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("artists_list"),
        contentPadding = PaddingValues(start = 16.dp, top = 6.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "artists_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text(stringResource(R.string.artists_filter_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (filterQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("artists_filter_field")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = sortMode == ArtistSortMode.MOST_SONGS,
                        onClick = { sortMode = ArtistSortMode.MOST_SONGS },
                        label = { Text(stringResource(R.string.artists_sort_most_songs)) }
                    )
                    FilterChip(
                        selected = sortMode == ArtistSortMode.NAME,
                        onClick = { sortMode = ArtistSortMode.NAME },
                        label = { Text(stringResource(R.string.artists_sort_name)) }
                    )
                    FilterChip(
                        selected = sortMode == ArtistSortMode.MOST_ALBUMS,
                        onClick = { sortMode = ArtistSortMode.MOST_ALBUMS },
                        label = { Text(stringResource(R.string.artists_sort_most_albums)) }
                    )
                    FilterChip(
                        selected = hideSingleTrack,
                        onClick = { hideSingleTrack = !hideSingleTrack },
                        label = { Text(stringResource(R.string.artists_filter_two_plus)) }
                    )
                }
            }
        }

        if (onOpenSmartOrganizer != null) {
            item(key = "artists_smart_organizer") {
                Surface(
                    onClick = onOpenSmartOrganizer,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tools_artist_organizer_banner_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.tools_artist_organizer_banner_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(items = displayedArtists, key = { it.id }) { artist ->
            val name = artist.name.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)
            val normKey = com.yasinjahantigh.logarhythm.data.radar.ReleaseRadarService.normalizeArtistKey(artist.name)
            val photoUri = artistPhotos[normKey] ?: fallbackArtworks[normKey]
            val metaText = if (artist.albumCount > 0) {
                stringResource(R.string.artist_metadata, artist.trackCount, artist.albumCount)
            } else {
                stringResource(R.string.album_track_count, artist.trackCount)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onArtistClick(artist.name) }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkImage(
                    uri = photoUri,
                    fallbackKey = name,
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                    glyphSize = 24.sp,
                    contentDescription = stringResource(R.string.cd_artist_item, name)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Genres as colourful tiles instead of a plain list: scannable at a glance. */
@Composable
fun GenresTabContent(
    genres: List<Genre>,
    onGenreClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (genres.isEmpty()) {
        LibraryEmptyHint(
            text = stringResource(R.string.empty_genres),
            icon = Icons.Filled.Category,
            modifier = modifier
        )
        return
    }
    val bottomPadding = LocalPlaybackBottomPadding.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        modifier = modifier.fillMaxSize().testTag("genres_list"),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items = genres, key = { it.id }) { genre ->
            val shape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.55f)
                    .clip(shape)
                    .background(artBrushFor(genre.name))
                    .clickable { onGenreClick(genre.name) }
                    .testTag("genre_item_${genre.name}")
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.2f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(64.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                ) {
                    Text(
                        text = genre.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.genre_track_count, genre.trackCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }
        }
    }
}

/** Folders keep a list (paths read better as rows), but with a calmer, tinted icon tile. */
@Composable
fun FoldersTabContent(
    folders: List<Folder>,
    onFolderClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (folders.isEmpty()) {
        LibraryEmptyHint(
            text = stringResource(R.string.empty_folders),
            icon = Icons.Filled.Folder,
            modifier = modifier
        )
        return
    }
    val bottomPadding = LocalPlaybackBottomPadding.current
    LazyColumn(
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = modifier.fillMaxSize().testTag("folders_list")
    ) {
        items(items = folders, key = { it.id }) { folder ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 1.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onFolderClick(folder.name) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = stringResource(R.string.cd_folder_item, folder.name),
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.folder_track_count, folder.trackCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
