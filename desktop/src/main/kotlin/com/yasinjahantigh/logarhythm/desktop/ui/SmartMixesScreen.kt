package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.smart.SmartMixBuilder
import com.yasinjahantigh.logarhythm.domain.smart.SmartMixType

private data class SelectedMixView(
    val title: String,
    val tracks: List<Track>
)

@Composable
fun SmartMixesScreen(
    container: DesktopAppContainer,
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val dailyMixes by container.dailyMixes.collectAsState()
    val smartMixes by container.smartMixEntries.collectAsState()
    val favoriteIds by container.database.favoriteIds.collectAsState()
    val playlists by container.database.playlists.collectAsState()
    val currentTrack by container.playbackController.currentTrack.collectAsState()
    val isPlaying by container.playbackController.isPlaying.collectAsState()

    var selectedMix by remember { mutableStateOf<SelectedMixView?>(null) }
    var playlistTargetTrack by remember { mutableStateOf<Track?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape && selectedMix != null) {
                    selectedMix = null
                    true
                } else false
            }
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        val activeMix = selectedMix
        if (activeMix != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(onClick = { selectedMix = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(activeMix.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(strings.mixTrackCount(activeMix.tracks.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { container.playbackController.play(activeMix.tracks, 0) }) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.playAll)
                }
                FilledTonalButton(onClick = { container.playbackController.play(activeMix.tracks.shuffled(), 0) }) {
                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.shufflePlay)
                }
            }
            Spacer(Modifier.height(14.dp))
            TrackCollectionList(
                container = container,
                tracks = activeMix.tracks,
                favoriteIds = favoriteIds,
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                emptyText = strings.emptyMixesHint,
                onOpenAddToPlaylist = { playlistTargetTrack = it }
            )
        } else if (dailyMixes.isEmpty() && smartMixes.isEmpty()) {
            DesktopEmptyStateCard(
                icon = Icons.Filled.AutoAwesome,
                title = strings.smartMixesTitle,
                body = strings.emptyMixesHint
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 215.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (dailyMixes.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = strings.dailyMixesTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    itemsIndexed(dailyMixes, key = { _, m -> m.id }) { idx, mix ->
                        val title = strings.dailyMixTitles.getOrElse(idx) { "Daily Mix ${idx + 1}" }
                        val arts = SmartMixBuilder.artworkOf(mix.tracks, 4)
                        MixGridCard(
                            container = container,
                            title = title,
                            subtitle = strings.mixTrackCount(mix.tracks.size),
                            artworkUris = arts,
                            onClick = { selectedMix = SelectedMixView(title, mix.tracks) },
                            onPlay = { container.playbackController.play(mix.tracks, 0) }
                        )
                    }
                }

                if (smartMixes.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.smartMixesTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(smartMixes, key = { it.type.raw }) { entry ->
                        val title = smartMixLabel(entry.type, strings)
                        MixGridCard(
                            container = container,
                            title = title,
                            subtitle = strings.mixTrackCount(entry.tracks.size),
                            artworkUris = entry.artworkUris,
                            onClick = { selectedMix = SelectedMixView(title, entry.tracks) },
                            onPlay = { container.playbackController.play(entry.tracks, 0) }
                        )
                    }
                }
            }
        }
    }

    playlistTargetTrack?.let { target ->
        AddToPlaylistDialog(
            playlists = playlists,
            track = target,
            onAddToPlaylist = { pid -> container.database.addTrackToPlaylist(pid, target.id) },
            onCreateAndAdd = { name ->
                val pid = container.database.createPlaylist(name)
                container.database.addTrackToPlaylist(pid, target.id)
            },
            onDismiss = { playlistTargetTrack = null }
        )
    }
}

@Composable
private fun MixGridCard(
    container: DesktopAppContainer,
    title: String,
    subtitle: String,
    artworkUris: List<String>,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (hovered) 0.45f else 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interaction)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                DesktopMixCollage(
                    container = container,
                    artworkUris = artworkUris,
                    modifier = Modifier.fillMaxSize(),
                    shape = MaterialTheme.shapes.small
                )
                if (hovered) {
                    FilledIconButton(
                        onClick = onPlay,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(40.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal fun smartMixLabel(type: SmartMixType, strings: DesktopStrings): String = when (type) {
    SmartMixType.FOR_YOU -> strings.mixForYou
    SmartMixType.TIME_OF_DAY_VIBE -> strings.mixTimeOfDay
    SmartMixType.HIDDEN_GEMS -> strings.mixHiddenGems
    SmartMixType.UNPLAYED_FRESH -> strings.mixUnplayedFresh
    SmartMixType.REDISCOVER -> strings.mixRediscover
    SmartMixType.NO_SKIP_FLOW -> strings.mixNoSkipFlow
    SmartMixType.RECENTLY_ADDED -> strings.mixRecentlyAdded
    SmartMixType.RECENTLY_PLAYED -> strings.mixRecentlyPlayed
    SmartMixType.MOST_PLAYED -> strings.mixMostPlayed
    SmartMixType.FORGOTTEN_FAVORITES -> strings.mixForgottenFavorites
    SmartMixType.NO_LYRICS -> strings.mixNoLyrics
    SmartMixType.LONG_SONGS -> strings.mixLongSongs
    SmartMixType.DOWNLOADED -> strings.mixDownloaded
}
