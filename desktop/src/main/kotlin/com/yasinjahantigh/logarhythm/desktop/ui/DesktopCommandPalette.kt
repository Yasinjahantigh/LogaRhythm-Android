package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.core.utils.SearchUtils
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.DesktopNavDestination
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.domain.model.Track

private sealed class PaletteEntry {
    abstract val key: String
    abstract val title: String
    abstract val subtitle: String
    abstract val icon: ImageVector

    data class Action(
        override val key: String,
        override val title: String,
        override val subtitle: String,
        override val icon: ImageVector,
        val onRun: () -> Unit
    ) : PaletteEntry()

    data class PlaylistItem(
        override val key: String,
        override val title: String,
        override val subtitle: String,
        val playlistId: Long
    ) : PaletteEntry() {
        override val icon: ImageVector = Icons.AutoMirrored.Filled.QueueMusic
    }

    data class TrackItem(
        override val key: String,
        val track: Track
    ) : PaletteEntry() {
        override val title: String = track.title
        override val subtitle: String = "${track.artist} • ${track.album}"
        override val icon: ImageVector = Icons.Filled.MusicNote
    }
}

/**
 * Ctrl+K Command Palette overlay for instant keyboard navigation across screens, actions,
 * playlists, and local tracks on Desktop.
 */
@Composable
fun DesktopCommandPaletteOverlay(
    container: DesktopAppContainer,
    onDismiss: () -> Unit,
    onNavigate: (DesktopNavDestination) -> Unit,
    onOpenFullPlayer: () -> Unit,
    onToggleFloatingWindow: () -> Unit,
    onOpenPlaylist: ((Long) -> Unit)? = null
) {
    val strings = LocalDesktopStrings.current
    val tracks by container.visibleTracks.collectAsState()
    val playlists by container.database.playlists.collectAsState()
    val focusRequester = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    var selectedIdx by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    val actions = remember(strings, tracks.size) {
        listOf(
            PaletteEntry.Action("act_shuffle", strings.shufflePlay, "Play", Icons.Filled.Shuffle) {
                if (tracks.isNotEmpty()) container.playbackController.play(tracks.shuffled(), 0)
            },
            PaletteEntry.Action("act_toggle_shuffle", strings.shufflePlay, "Ctrl+S", Icons.Filled.Shuffle) {
                container.playbackController.toggleShuffle()
            },
            PaletteEntry.Action("act_repeat", "Cycle Repeat Mode", "Playback", Icons.Filled.Repeat) {
                container.playbackController.cycleRepeatMode()
            },
            PaletteEntry.Action("act_mute", "${strings.volume} (Mute / Unmute)", "Ctrl+M", Icons.AutoMirrored.Filled.VolumeOff) {
                container.playbackController.toggleMute()
            },
            PaletteEntry.Action("act_full", "Full Player", "Ctrl+L", Icons.Filled.OpenInFull, onOpenFullPlayer),
            PaletteEntry.Action("act_float", strings.floatingWindowLabel, "Window", Icons.Filled.PictureInPictureAlt, onToggleFloatingWindow),
            PaletteEntry.Action("act_rescan", strings.rescanFolders, "Library", Icons.Filled.Refresh) {
                container.rescanMusicFolders { count -> strings.scanCompleteMessage(count) }
            },
            PaletteEntry.Action("nav_home", strings.navHome, "Ctrl+1", Icons.Filled.Home) { onNavigate(DesktopNavDestination.HOME) },
            PaletteEntry.Action("nav_lib", strings.navLibrary, "Ctrl+2", Icons.Filled.LibraryMusic) { onNavigate(DesktopNavDestination.LIBRARY) },
            PaletteEntry.Action("nav_mix", strings.navSmartMixes, "Ctrl+3", Icons.Filled.AutoAwesome) { onNavigate(DesktopNavDestination.SMART_MIXES) },
            PaletteEntry.Action("nav_stats", strings.navStats, "Ctrl+4", Icons.Filled.BarChart) { onNavigate(DesktopNavDestination.STATS) },
            PaletteEntry.Action("nav_dl", strings.navDownloads, "Ctrl+5", Icons.Filled.CloudDownload) { onNavigate(DesktopNavDestination.DOWNLOADS) },
            PaletteEntry.Action("nav_sync", strings.navSync, "Ctrl+6", Icons.Filled.Sync) { onNavigate(DesktopNavDestination.SYNC) },
            PaletteEntry.Action("nav_settings", strings.navSettings, "Ctrl+7", Icons.Filled.Settings) { onNavigate(DesktopNavDestination.SETTINGS) }
        )
    }

    val entries = remember(query, actions, playlists, tracks) {
        val norm = SearchUtils.normalize(query).lowercase()
        val matchedActions = if (norm.isEmpty()) actions.take(8) else actions.filter {
            SearchUtils.normalize(it.title).lowercase().contains(norm) ||
                SearchUtils.normalize(it.subtitle).lowercase().contains(norm)
        }
        val matchedPlaylists = if (onOpenPlaylist == null) emptyList() else {
            val base = if (norm.isEmpty()) playlists.take(3) else playlists.filter {
                SearchUtils.normalize(it.name).lowercase().contains(norm)
            }.take(5)
            base.map { pl ->
                PaletteEntry.PlaylistItem(
                    key = "pl_${pl.id}",
                    title = pl.name,
                    subtitle = strings.tabPlaylists,
                    playlistId = pl.id
                )
            }
        }
        val matchedTracks = if (norm.isEmpty()) emptyList() else {
            tracks.asSequence()
                .filter {
                    SearchUtils.normalize(it.title).lowercase().contains(norm) ||
                        SearchUtils.normalize(it.artist).lowercase().contains(norm) ||
                        SearchUtils.normalize(it.album).lowercase().contains(norm)
                }
                .take(12)
                .map { PaletteEntry.TrackItem(key = "tr_${it.id}", track = it) }
                .toList()
        }
        matchedTracks + matchedPlaylists + matchedActions
    }

    LaunchedEffect(entries.size) {
        selectedIdx = if (entries.isEmpty()) 0 else selectedIdx.coerceIn(0, entries.lastIndex)
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    fun executeEntry(entry: PaletteEntry) {
        onDismiss()
        when (entry) {
            is PaletteEntry.Action -> entry.onRun()
            is PaletteEntry.PlaylistItem -> onOpenPlaylist?.invoke(entry.playlistId)
            is PaletteEntry.TrackItem -> {
                val idx = tracks.indexOfFirst { it.id == entry.track.id }
                if (idx >= 0) container.playbackController.play(tracks, idx)
                else container.playbackController.playTrack(entry.track)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 18.dp,
            modifier = Modifier
                .padding(top = 84.dp)
                .fillMaxWidth(0.62f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        selectedIdx = 0
                    },
                    placeholder = { Text("${strings.searchPlaceholder} (Ctrl+K)") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (ev.key) {
                                Key.Escape -> { onDismiss(); true }
                                Key.DirectionDown -> {
                                    if (entries.isNotEmpty()) selectedIdx = (selectedIdx + 1) % entries.size
                                    true
                                }
                                Key.DirectionUp -> {
                                    if (entries.isNotEmpty()) selectedIdx = (selectedIdx - 1 + entries.size) % entries.size
                                    true
                                }
                                Key.Enter, Key.NumPadEnter -> {
                                    entries.getOrNull(selectedIdx)?.let(::executeEntry)
                                    true
                                }
                                else -> false
                            }
                        }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Spacer(Modifier.height(6.dp))
                if (entries.isEmpty()) {
                    Text(
                        text = strings.noSearchResults,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(entries, key = { _, e -> e.key }) { idx, entry ->
                            val isSelected = idx == selectedIdx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        else Color.Transparent
                                    )
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { executeEntry(entry) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = entry.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (entry is PaletteEntry.TrackItem) {
                                    IconButton(
                                        onClick = {
                                            container.playbackController.playNextInQueue(entry.track)
                                            onDismiss()
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                            contentDescription = strings.playNextInQueue,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
