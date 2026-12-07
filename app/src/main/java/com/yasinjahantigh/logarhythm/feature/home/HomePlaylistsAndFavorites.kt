package com.yasinjahantigh.logarhythm.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.Playlist
import com.yasinjahantigh.logarhythm.domain.model.Track

/**
 * Collapsible & dismissible Playlists shelf for HomeScreen so playlists are one tap away.
 */
@Composable
fun HomePlaylistsSection(
    playlists: List<Playlist>,
    minimized: Boolean,
    onToggleMinimized: () -> Unit,
    onHideSection: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onPlayPlaylist: (Long) -> Unit,
    onCreatePlaylist: () -> Unit,
    modifier: Modifier = Modifier,
    playlistArtworks: Map<Long, List<String>> = emptyMap()
) {
    val userPlaylists = remember(playlists) {
        playlists.filter { it.id != Playlist.FAVORITES_ID }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_playlists_section")
    ) {
        CollapsibleHomeSectionHeader(
            title = stringResource(R.string.home_playlists_title),
            count = userPlaylists.size,
            leadingIcon = Icons.AutoMirrored.Filled.QueueMusic,
            minimized = minimized,
            onToggleMinimized = onToggleMinimized,
            onHideSection = onHideSection,
            sectionKey = "playlists",
            extraAction = {
                IconButton(
                    onClick = onCreatePlaylist,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("home_playlists_create_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.home_create_playlist),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        )

        AnimatedVisibility(
            visible = !minimized,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (userPlaylists.isEmpty()) {
                Surface(
                    onClick = onCreatePlaylist,
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("home_playlists_empty_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_playlists_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.home_playlists_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("home_playlists_row")
                ) {
                    items(userPlaylists, key = { it.id }) { playlist ->
                        HomePlaylistCard(
                            playlist = playlist,
                            artworkUris = playlistArtworks[playlist.id].orEmpty(),
                            onClick = { onOpenPlaylist(playlist.id) },
                            onPlay = { onPlayPlaylist(playlist.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    artworkUris: List<String> = emptyList()
) {
    val scheme = MaterialTheme.colorScheme
    val paletteIndex = ((playlist.id % 3L).toInt() + 3) % 3
    val gradientColors = when (paletteIndex) {
        0 -> listOf(scheme.primaryContainer, scheme.secondaryContainer)
        1 -> listOf(scheme.secondaryContainer, scheme.tertiaryContainer)
        else -> listOf(scheme.tertiaryContainer, scheme.primaryContainer)
    }
    val iconTint = when (paletteIndex) {
        0 -> scheme.onPrimaryContainer
        1 -> scheme.onSecondaryContainer
        else -> scheme.onTertiaryContainer
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
            .width(156.dp)
            .testTag("home_playlist_card_${playlist.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(gradientColors))
            ) {
                if (artworkUris.isNotEmpty()) {
                    MixArtworkCollageFromUris(
                        artworkUris = artworkUris,
                        cornerRadius = 16.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = iconTint.copy(alpha = 0.85f),
                        modifier = Modifier
                            .size(40.dp)
                            .align(Alignment.Center)
                    )
                }
                if (playlist.trackCount > 0) {
                    FilledTonalIconButton(
                        onClick = onPlay,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = scheme.surface.copy(alpha = 0.88f),
                            contentColor = scheme.primary
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(48.dp)
                            .testTag("home_playlist_play_${playlist.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            Text(
                text = pluralStringResource(
                    id = R.plurals.tracks_count,
                    count = playlist.trackCount,
                    playlist.trackCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

/**
 * Collapsible & dismissible Favorite Songs shelf for HomeScreen.
 */
@Composable
fun HomeFavoritesSection(
    favoriteTracks: List<Track>,
    minimized: Boolean,
    onToggleMinimized: () -> Unit,
    onHideSection: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onShuffleFavorites: () -> Unit,
    onOpenFavoritesPlaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_favorites_section")
    ) {
        CollapsibleHomeSectionHeader(
            title = stringResource(R.string.home_favorites_title),
            count = favoriteTracks.size,
            leadingIcon = Icons.Filled.Favorite,
            minimized = minimized,
            onToggleMinimized = onToggleMinimized,
            onHideSection = onHideSection,
            sectionKey = "favorites",
            onTitleClick = if (favoriteTracks.isNotEmpty()) onOpenFavoritesPlaylist else null,
            extraAction = if (favoriteTracks.isNotEmpty() && !minimized) {
                {
                    IconButton(
                        onClick = onShuffleFavorites,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_favorites_shuffle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = stringResource(R.string.action_shuffle_all),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else null
        )

        AnimatedVisibility(
            visible = !minimized,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (favoriteTracks.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("home_favorites_empty_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_favorites_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.home_favorites_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("home_favorites_row")
                ) {
                    itemsIndexed(favoriteTracks, key = { _, track -> track.id }) { index, track ->
                        RecentlyPlayedCard(
                            track = track,
                            onClick = { onPlayTrack(favoriteTracks, index) },
                            tagPrefix = "home_favorites"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleHomeSectionHeader(
    title: String,
    count: Int,
    leadingIcon: ImageVector,
    minimized: Boolean,
    onToggleMinimized: () -> Unit,
    onHideSection: () -> Unit,
    sectionKey: String,
    onTitleClick: (() -> Unit)? = null,
    extraAction: (@Composable () -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onTitleClick ?: onToggleMinimized)
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .testTag("home_${sectionKey}_header"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (count > 0) {
                Surface(
                    shape = CircleShape,
                    color = scheme.surfaceContainerHigh
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (extraAction != null) {
            extraAction()
        }

        IconButton(
            onClick = onToggleMinimized,
            modifier = Modifier
                .size(48.dp)
                .testTag("home_${sectionKey}_collapse_button")
        ) {
            Icon(
                imageVector = if (minimized) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                contentDescription = stringResource(
                    if (minimized) R.string.home_section_expand_cd else R.string.home_section_collapse_cd
                ),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }

        IconButton(
            onClick = onHideSection,
            modifier = Modifier
                .size(48.dp)
                .testTag("home_${sectionKey}_hide_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.home_section_hide_cd),
                tint = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
