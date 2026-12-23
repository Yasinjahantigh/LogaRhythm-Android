package com.yasinjahantigh.logarhythm.feature.player

import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage

/**
 * Slim header: collapse on the left, a live "Now playing" label (with the equaliser) and the
 * album in the middle, and one overflow menu on the right. Lyrics, queue, timer and audio output
 * live down in [PlayerQuickActions] where the thumb is; speed and other secondary tools live in the menu.
 */
@Composable
fun FullPlayerHeader(
    isPlaying: Boolean,
    subtitle: String?,
    isVinylMode: Boolean,
    onCollapse: () -> Unit,
    onToggleVinyl: () -> Unit,
    onStartRadio: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onSearchGoogleLyrics: () -> Unit,
    onOpenSongDetails: () -> Unit,
    onShareSong: () -> Unit,
    onEditSongDetails: () -> Unit,
    modifier: Modifier = Modifier,
    speedLabel: String? = null,
    onOpenSpeed: (() -> Unit)? = null,
    abLoopLabel: String? = null,
    onToggleAbLoop: () -> Unit = {},
    onOpenCarMode: () -> Unit = {},
    onHideSong: (() -> Unit)? = null,
    onDeleteSong: (() -> Unit)? = null,
    nextTrackTitle: String? = null,
    nextTrackArtworkUri: String? = null,
    showNextInHeader: Boolean = true,
    onOpenQueue: (() -> Unit)? = null,
    isFloatingModeActive: Boolean = false,
    onToggleFloatingMode: (() -> Unit)? = null,
    momentsCount: Int = 0,
    onOpenSongMoments: (() -> Unit)? = null
) {
    var showMoreMenu by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onCollapse,
            modifier = Modifier.size(42.dp).testTag("collapse_player_button")
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_collapse_player),
                tint = scheme.onSurface,
                modifier = Modifier.size(28.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .then(
                    if (showNextInHeader && !nextTrackTitle.isNullOrBlank() && onOpenQueue != null) {
                        Modifier.clickable(onClick = onOpenQueue)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showNextInHeader && !nextTrackTitle.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    ArtworkImage(
                        uri = nextTrackArtworkUri,
                        fallbackKey = nextTrackTitle,
                        shape = RoundedCornerShape(5.dp),
                        glyphSize = 9.sp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.player_up_next_label, nextTrackTitle),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = 2.dp)
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 2000,
                                spacing = MarqueeSpacing(36.dp),
                                velocity = 26.dp
                            )
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EqualizerVisualizer(
                        isPlaying = isPlaying,
                        barColor = scheme.primary,
                        maxHeight = 12.dp,
                        barCount = 4
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.now_playing),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onToggleFloatingMode != null) {
                IconButton(
                    onClick = onToggleFloatingMode,
                    modifier = Modifier.size(42.dp).testTag("player_floating_mode_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureInPictureAlt,
                        contentDescription = stringResource(R.string.floating_lyrics_action),
                        tint = if (isFloatingModeActive) scheme.primary else scheme.onSurface.copy(alpha = 0.80f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { showMoreMenu = true },
                    modifier = Modifier.size(42.dp).testTag("player_more_options_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.player_more_options),
                        tint = scheme.onSurface
                    )
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_add_to_playlist)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAddCheck, contentDescription = null) },
                    onClick = { showMoreMenu = false; onAddToPlaylist() }
                )
                if (onOpenSongMoments != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (momentsCount > 0) {
                                    "${stringResource(R.string.song_moments_title)} ($momentsCount)"
                                } else {
                                    stringResource(R.string.song_moments_title)
                                },
                                color = if (momentsCount > 0) scheme.primary else scheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.BookmarkAdd,
                                contentDescription = null,
                                tint = if (momentsCount > 0) scheme.primary else scheme.onSurfaceVariant
                            )
                        },
                        onClick = { showMoreMenu = false; onOpenSongMoments() },
                        modifier = Modifier.testTag("player_menu_song_moments")
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.player_menu_start_radio)) },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    onClick = { showMoreMenu = false; onStartRadio() }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            abLoopLabel ?: stringResource(R.string.player_ab_loop_action)
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Repeat, contentDescription = null) },
                    onClick = { showMoreMenu = false; onToggleAbLoop() }
                )
                HorizontalDivider(modifier = Modifier)
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.player_menu_equalizer)) },
                    leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null) },
                    onClick = { showMoreMenu = false; onOpenEqualizer() }
                )
                if (onOpenSpeed != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (speedLabel != null) {
                                    "${stringResource(R.string.player_menu_speed)} · $speedLabel"
                                } else {
                                    stringResource(R.string.player_menu_speed)
                                },
                                color = if (speedLabel != null) scheme.primary else scheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = if (speedLabel != null) scheme.primary else scheme.onSurfaceVariant
                            )
                        },
                        onClick = { showMoreMenu = false; onOpenSpeed() },
                        modifier = Modifier.testTag("player_menu_speed")
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(if (isVinylMode) R.string.player_style_artwork else R.string.player_style_vinyl)
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Album, contentDescription = null) },
                    onClick = { showMoreMenu = false; onToggleVinyl() },
                    modifier = Modifier.testTag("player_style_toggle")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.player_car_mode)) },
                    leadingIcon = { Icon(Icons.Default.DirectionsCar, contentDescription = null) },
                    onClick = { showMoreMenu = false; onOpenCarMode() }
                )
                if (onToggleFloatingMode != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isFloatingModeActive) {
                                    "${stringResource(R.string.floating_lyrics_action)} · ${stringResource(R.string.floating_lyrics_active_badge)}"
                                } else {
                                    stringResource(R.string.floating_lyrics_action)
                                },
                                color = if (isFloatingModeActive) scheme.primary else scheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.PictureInPictureAlt,
                                contentDescription = null,
                                tint = if (isFloatingModeActive) scheme.primary else scheme.onSurfaceVariant
                            )
                        },
                        onClick = { showMoreMenu = false; onToggleFloatingMode() },
                        modifier = Modifier.testTag("player_menu_floating_mode")
                    )
                }
                HorizontalDivider(modifier = Modifier)
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit_track_info)) },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = { showMoreMenu = false; onEditSongDetails() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_song_details)) },
                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                    onClick = { showMoreMenu = false; onOpenSongDetails() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_search_lyrics_google)) },
                    leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
                    onClick = { showMoreMenu = false; onSearchGoogleLyrics() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_share_song)) },
                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                    onClick = { showMoreMenu = false; onShareSong() }
                )
                if (onHideSong != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_hide_track)) },
                        leadingIcon = { Icon(Icons.Default.VisibilityOff, contentDescription = null) },
                        onClick = { showMoreMenu = false; onHideSong() },
                        modifier = Modifier.testTag("player_menu_hide_song")
                    )
                }
                if (onDeleteSong != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.player_menu_delete_device),
                                color = scheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = scheme.error
                            )
                        },
                        onClick = { showMoreMenu = false; onDeleteSong() },
                        modifier = Modifier.testTag("player_menu_delete_song")
                    )
                }
            }
            }
        }
    }
}
