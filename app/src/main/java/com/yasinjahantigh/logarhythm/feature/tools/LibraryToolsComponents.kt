package com.yasinjahantigh.logarhythm.feature.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage

/** Track row component extracted from LibraryToolsScreen.kt. */
@Composable
internal fun TrackRow(
    track: com.yasinjahantigh.logarhythm.domain.model.Track,
    current: com.yasinjahantigh.logarhythm.domain.model.Track?,
    isPlaying: Boolean,
    onPlay: (com.yasinjahantigh.logarhythm.domain.model.Track) -> Unit,
    onMenu: (com.yasinjahantigh.logarhythm.domain.model.Track) -> Unit,
    onPlayNext: (com.yasinjahantigh.logarhythm.domain.model.Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val isCurrent = current?.id == track.id
    com.yasinjahantigh.logarhythm.feature.library.TrackListItem(
        track = track,
        onClick = { onPlay(track) },
        isCurrentTrack = isCurrent,
        isPlaying = isCurrent && isPlaying,
        onMenuClick = { onMenu(track) },
        onPlayNext = { onPlayNext(track) },
        modifier = modifier
    )
}

/** Tag fix suggestion card extracted from LibraryToolsScreen.kt. */
@Composable
internal fun TagSuggestionCard(
    suggestion: TagFixSuggestion,
    isAi: Boolean,
    saving: Boolean,
    reSearching: Boolean,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .then(modifier)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(
                    uri = suggestion.artworkUrl ?: suggestion.track.artworkUri,
                    fallbackKey = suggestion.tags.title,
                    modifier = Modifier.size(54.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentDescription = suggestion.tags.title
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isAi) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = suggestion.tags.title,
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = suggestion.tags.artist,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
