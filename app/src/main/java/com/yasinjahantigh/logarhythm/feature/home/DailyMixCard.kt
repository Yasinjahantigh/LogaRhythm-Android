package com.yasinjahantigh.logarhythm.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.DailyMix
import com.yasinjahantigh.logarhythm.domain.model.MixTrackReason
import com.yasinjahantigh.logarhythm.domain.model.Track

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.style.TextAlign
import com.yasinjahantigh.logarhythm.core.utils.TimeUtils

@Composable
fun DailyMixCard(
    mix: DailyMix,
    onPlayMix: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = onPlayMix
) {
    val titleRes = when (mix.id) {
        "daily_mix_1" -> R.string.daily_mix_title_rotation
        "daily_mix_2" -> R.string.daily_mix_title_rediscover
        else -> R.string.daily_mix_title_discovery
    }
    val descriptionRes = when (mix.id) {
        "daily_mix_1" -> R.string.daily_mix_desc_rotation
        "daily_mix_2" -> R.string.daily_mix_desc_rediscover
        else -> R.string.daily_mix_desc_discovery
    }
    val displayTitle = stringResource(titleRes)
    val displayDescription = stringResource(descriptionRes)

    Card(
        modifier = modifier
            .width(236.dp)
            .clickable(onClick = onClick)
            .testTag("daily_mix_card_${mix.id}"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MixArtworkCollage(tracks = mix.tracks.take(4), modifier = Modifier.size(68.dp))
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                ) {
                    IconButton(
                        onClick = onPlayMix,
                        modifier = Modifier.testTag("play_mix_btn_${mix.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.daily_mix_play, displayTitle),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = displayDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(34.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.library_track_count, mix.tracks.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun MixArtworkCollage(tracks: List<Track>, modifier: Modifier = Modifier) {
    MixArtworkCollageFromUris(
        artworkUris = tracks.map { it.artworkUri },
        modifier = modifier
    )
}

@Composable
fun MixArtworkCollageFromUris(
    artworkUris: List<String?>,
    modifier: Modifier = Modifier,
    cornerRadius: androidx.compose.ui.unit.Dp = 16.dp
) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(cornerRadius)),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        repeat(2) { column ->
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                repeat(2) { row ->
                    val index = column * 2 + row
                    val uri = artworkUris.getOrNull(index)
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (!uri.isNullOrBlank()) {
                            AsyncImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                placeholder = painterResource(R.drawable.ic_music_placeholder),
                                error = painterResource(R.drawable.ic_music_placeholder)
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = if ((column + row) % 2 == 0)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (index == 0) Icons.Filled.AutoAwesome else Icons.Filled.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyMixDetailBottomSheet(
    mix: DailyMix,
    onDismiss: () -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onRebuildWithAi: () -> Unit = {},
    titleOverride: String? = null,
    descriptionOverride: String? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val titleRes = when (mix.id) {
        "daily_mix_1" -> R.string.daily_mix_title_rotation
        "daily_mix_2" -> R.string.daily_mix_title_rediscover
        else -> R.string.daily_mix_title_discovery
    }
    val descriptionRes = when (mix.id) {
        "daily_mix_1" -> R.string.daily_mix_desc_rotation
        "daily_mix_2" -> R.string.daily_mix_desc_rediscover
        else -> R.string.daily_mix_desc_discovery
    }
    val displayTitle = titleOverride?.takeIf { it.isNotBlank() } ?: stringResource(titleRes)
    val displayDescription = descriptionOverride ?: stringResource(descriptionRes)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            // Header info
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MixArtworkCollage(
                    tracks = mix.tracks.take(4),
                    modifier = Modifier.size(76.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = displayDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.library_track_count, mix.tracks.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Action buttons: Play All & Shuffle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onPlayAll()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.daily_mix_play_all))
                }

                FilledTonalButton(
                    onClick = {
                        onShufflePlay()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_shuffle))
                }
            }

            FilledTonalButton(
                onClick = {
                    onRebuildWithAi()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 8.dp)
                    .testTag("daily_mix_ai_rebuild")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.ai_mix_action))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Tracks list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                itemsIndexed(mix.tracks, key = { index, track -> "mix_${mix.id}_${track.id}_$index" }) { index, track ->
                    ListItem(
                        modifier = Modifier
                            .clickable {
                                onTrackClick(index)
                                onDismiss()
                            }
                            .padding(horizontal = 4.dp),
                        leadingContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(22.dp),
                                    textAlign = TextAlign.Center
                                )
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = track.artworkUri,
                                        contentDescription = null,
                                        placeholder = painterResource(R.drawable.ic_music_placeholder),
                                        error = painterResource(R.drawable.ic_music_placeholder),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        },
                        headlineContent = {
                            Text(
                                text = track.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supportingContent = {
                            val reason = mix.trackReasons[track.id]
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = track.artist,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (reason != null) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = mixTrackReasonLabel(reason),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        },
                        trailingContent = {
                            Text(
                                text = TimeUtils.formatDuration(track.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun mixTrackReasonLabel(reason: MixTrackReason): String = when (reason) {
    MixTrackReason.FAVORITE -> stringResource(R.string.daily_mix_reason_favorite)
    MixTrackReason.HEAVY_ROTATION -> stringResource(R.string.daily_mix_reason_rotation)
    MixTrackReason.ARTIST_AFFINITY -> stringResource(R.string.daily_mix_reason_artist)
    MixTrackReason.GENRE_MOOD_MATCH -> stringResource(R.string.daily_mix_reason_genre)
    MixTrackReason.REDISCOVER_GEM -> stringResource(R.string.daily_mix_reason_rediscover)
    MixTrackReason.FRESH_ADDITION -> stringResource(R.string.daily_mix_reason_fresh)
}
