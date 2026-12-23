package com.yasinjahantigh.logarhythm.feature.player

import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage
import com.yasinjahantigh.logarhythm.ui.components.cleanMetaOrNull

/**
 * Compact song row shown above lyrics (portrait), so the song is never anonymous.
 * Extracted from FullPlayerScreen.kt.
 */
@Composable
fun CompactTrackRow(
    track: com.yasinjahantigh.logarhythm.domain.model.Track?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    audioOutputState: com.yasinjahantigh.logarhythm.playback.AudioOutputState = com.yasinjahantigh.logarhythm.playback.AudioOutputState(),
    onOpenAudioOutput: (() -> Unit)? = null,
    artistPhotoUri: String? = null,
    showArtistBadge: Boolean = true,
    onOpenAboutArtist: (() -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val title = track?.title?.cleanMetaOrNull() ?: stringResource(R.string.unknown_title)
    val artist = track?.artist?.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)
    val artworkSize = if (compact) 44.dp else 56.dp
    val artworkRadius = if (compact) 12.dp else 16.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            uri = track?.artworkUri,
            fallbackKey = title,
            modifier = Modifier.size(artworkSize),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(artworkRadius),
            contentDescription = stringResource(R.string.cd_artwork, title)
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = if (compact) 10.dp else 14.dp)) {
            Text(
                text = title,
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            ArtistActionPill(
                artistName = artist,
                artistPhotoUri = artistPhotoUri,
                showArtistBadge = showArtistBadge,
                textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                onClick = if (track != null) onOpenAboutArtist else null
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onOpenAudioOutput != null) {
                AudioOutputButton(audioOutputState = audioOutputState, onClick = onOpenAudioOutput)
            }
            FavoriteButton(isFavorite = isFavorite, onToggleFavorite = onToggleFavorite)
        }
    }
}
