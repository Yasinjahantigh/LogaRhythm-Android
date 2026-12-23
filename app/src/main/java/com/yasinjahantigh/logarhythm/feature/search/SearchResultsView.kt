package com.yasinjahantigh.logarhythm.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.Album
import com.yasinjahantigh.logarhythm.domain.model.Artist
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.LyricSearchMatch
import com.yasinjahantigh.logarhythm.domain.repository.OnlineLyricSearchHit
import com.yasinjahantigh.logarhythm.feature.library.TrackListItem
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage
import com.yasinjahantigh.logarhythm.ui.components.cleanMetaOrNull

private enum class SearchCategoryFilter { ALL, SONGS, ALBUMS, ARTISTS, LYRICS }

@Composable
fun SearchResultsView(
    query: String,
    results: SearchResults,
    onTrackClick: (Track) -> Unit,
    onAlbumClick: (String, String) -> Unit,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    currentTrackId: String? = null,
    isPlaying: Boolean = false,
    onClearQuery: () -> Unit = {},
    onSearchOnline: ((String) -> Unit)? = null,
    onTrackMenuClick: ((Track) -> Unit)? = null,
    onTrackPlayNext: ((Track) -> Unit)? = null,
    onLyricMatchClick: ((LyricSearchMatch) -> Unit)? = null,
    onlineLyricHits: List<OnlineLyricSearchHit> = emptyList(),
    searchingOnlineLyrics: Boolean = false,
    onSearchOnlineLyrics: (() -> Unit)? = null
) {
    if (results.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (results.isEmpty && onlineLyricHits.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.search_no_results, query),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text(
                    text = stringResource(
                        if (onSearchOnline != null) R.string.search_online_download_hint else R.string.search_no_results_hint
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                if (onSearchOnline != null && query.isNotBlank()) {
                    Button(
                        onClick = { onSearchOnline(query.trim()) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("search_online_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.search_online_download_cta, query.trim()))
                    }
                }
                if (onSearchOnlineLyrics != null && query.trim().length >= 3) {
                    OutlinedButton(
                        onClick = onSearchOnlineLyrics,
                        enabled = !searchingOnlineLyrics,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("search_online_lyrics_button")
                    ) {
                        if (searchingOnlineLyrics) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Lyrics, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.search_lyrics_online_cta))
                    }
                }
                OutlinedButton(
                    onClick = onClearQuery,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.testTag("search_clear_from_empty_button")
                ) {
                    Text(stringResource(R.string.search_clear_query_action))
                }
            }
        }
    } else {
        val bottomPadding = com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding.current
        var selectedFilter by remember(query) { mutableStateOf(SearchCategoryFilter.ALL) }
        val nonEmptyCategories = listOf(
            results.songs.isNotEmpty(),
            results.albums.isNotEmpty(),
            results.artists.isNotEmpty(),
            results.lyricMatches.isNotEmpty()
        ).count { it }
        val showSongs = results.songs.isNotEmpty() && (selectedFilter == SearchCategoryFilter.ALL || selectedFilter == SearchCategoryFilter.SONGS)
        val showAlbums = results.albums.isNotEmpty() && (selectedFilter == SearchCategoryFilter.ALL || selectedFilter == SearchCategoryFilter.ALBUMS)
        val showArtists = results.artists.isNotEmpty() && (selectedFilter == SearchCategoryFilter.ALL || selectedFilter == SearchCategoryFilter.ARTISTS)
        val showLyrics = results.lyricMatches.isNotEmpty() && (selectedFilter == SearchCategoryFilter.ALL || selectedFilter == SearchCategoryFilter.LYRICS)

        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
            modifier = modifier.fillMaxSize().testTag("search_results_list")
        ) {
            if (nonEmptyCategories >= 2) {
                item(key = "filter_chips", contentType = "filter_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "chip_all") {
                            FilterChip(
                                selected = selectedFilter == SearchCategoryFilter.ALL,
                                onClick = { selectedFilter = SearchCategoryFilter.ALL },
                                label = { Text(stringResource(R.string.filter_all)) }
                            )
                        }
                        if (results.songs.isNotEmpty()) {
                            item(key = "chip_songs") {
                                FilterChip(
                                    selected = selectedFilter == SearchCategoryFilter.SONGS,
                                    onClick = { selectedFilter = SearchCategoryFilter.SONGS },
                                    label = { Text("${stringResource(R.string.search_section_songs)} (${results.songs.size})") }
                                )
                            }
                        }
                        if (results.albums.isNotEmpty()) {
                            item(key = "chip_albums") {
                                FilterChip(
                                    selected = selectedFilter == SearchCategoryFilter.ALBUMS,
                                    onClick = { selectedFilter = SearchCategoryFilter.ALBUMS },
                                    label = { Text("${stringResource(R.string.search_section_albums)} (${results.albums.size})") }
                                )
                            }
                        }
                        if (results.artists.isNotEmpty()) {
                            item(key = "chip_artists") {
                                FilterChip(
                                    selected = selectedFilter == SearchCategoryFilter.ARTISTS,
                                    onClick = { selectedFilter = SearchCategoryFilter.ARTISTS },
                                    label = { Text("${stringResource(R.string.search_section_artists)} (${results.artists.size})") }
                                )
                            }
                        }
                        if (results.lyricMatches.isNotEmpty()) {
                            item(key = "chip_lyrics") {
                                FilterChip(
                                    selected = selectedFilter == SearchCategoryFilter.LYRICS,
                                    onClick = { selectedFilter = SearchCategoryFilter.LYRICS },
                                    label = { Text("${stringResource(R.string.search_section_lyrics)} (${results.lyricMatches.size})") }
                                )
                            }
                        }
                    }
                }
            }
            if (showSongs) {
                item(key = "header_songs", contentType = "section_header") {
                    SectionHeader(
                        title = stringResource(R.string.search_section_songs),
                        count = results.songs.size
                    )
                }
                items(
                    items = results.songs,
                    key = { "song_${it.id}" },
                    contentType = { "track_row" }
                ) { track ->
                    TrackListItem(
                        track = track,
                        onClick = { onTrackClick(track) },
                        isCurrentTrack = track.id == currentTrackId,
                        isPlaying = isPlaying,
                        onMenuClick = onTrackMenuClick?.let { { it(track) } },
                        onPlayNext = onTrackPlayNext?.let { { it(track) } }
                    )
                }
            }

            if (showAlbums) {
                item(key = "header_albums", contentType = "section_header") {
                    SectionHeader(
                        title = stringResource(R.string.search_section_albums),
                        count = results.albums.size
                    )
                }
                items(
                    items = results.albums,
                    key = { "album_${it.id}" },
                    contentType = { "album_row" }
                ) { album ->
                    AlbumSearchItem(album = album, onClick = { onAlbumClick(album.name, album.artist) })
                }
            }

            if (showArtists) {
                item(key = "header_artists", contentType = "section_header") {
                    SectionHeader(
                        title = stringResource(R.string.search_section_artists),
                        count = results.artists.size
                    )
                }
                items(
                    items = results.artists,
                    key = { "artist_${it.id}" },
                    contentType = { "artist_row" }
                ) { artist ->
                    ArtistSearchItem(artist = artist, onClick = { onArtistClick(artist.name) })
                }
            }

            if (showLyrics) {
                item(key = "header_lyrics", contentType = "section_header") {
                    SectionHeader(
                        title = stringResource(R.string.search_section_lyrics),
                        count = results.lyricMatches.size
                    )
                }
                items(
                    items = results.lyricMatches,
                    key = { "lyric_${it.track.id}" },
                    contentType = { "lyric_row" }
                ) { match ->
                    LyricMatchItem(
                        match = match,
                        onClick = {
                            if (onLyricMatchClick != null) onLyricMatchClick(match)
                            else onTrackClick(match.track)
                        }
                    )
                }
            }

            if (onlineLyricHits.isNotEmpty()) {
                item(key = "header_online_lyrics", contentType = "section_header") {
                    SectionHeader(
                        title = stringResource(R.string.search_section_online_lyrics),
                        count = onlineLyricHits.size
                    )
                }
                items(
                    items = onlineLyricHits,
                    key = { "online_lyric_${it.artist}_${it.title}" }
                ) { hit ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSearchOnline?.invoke("${hit.artist} ${hit.title}".trim()) }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = hit.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = hit.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "\"${hit.matchedLine}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (onSearchOnline != null) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = stringResource(R.string.search_online_download_cta, hit.title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricMatchItem(
    match: LyricSearchMatch,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            uri = match.track.artworkUri,
            fallbackKey = match.track.title,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = match.track.title.cleanMetaOrNull() ?: stringResource(R.string.unknown_title),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = match.track.artist.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "\"${match.matchedLine}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "($count)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AlbumSearchItem(album: Album, onClick: () -> Unit) {
    val displayAlbum = album.name.cleanMetaOrNull() ?: stringResource(R.string.unknown_album)
    val displayArtist = album.artist.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            uri = album.artworkUri,
            fallbackKey = displayAlbum,
            modifier = Modifier.size(48.dp),
            shape = MaterialTheme.shapes.extraSmall,
            contentDescription = stringResource(R.string.cd_artwork, displayAlbum)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayAlbum,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.search_album_metadata, displayArtist, album.trackCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ArtistSearchItem(artist: Artist, onClick: () -> Unit) {
    val displayArtist = artist.name.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayArtist,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.artist_metadata, artist.trackCount, artist.albumCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
