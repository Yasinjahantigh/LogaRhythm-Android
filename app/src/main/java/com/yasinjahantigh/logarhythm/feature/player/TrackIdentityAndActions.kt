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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.playback.AudioOutputState
import com.yasinjahantigh.logarhythm.ui.components.cleanMetaOrNull

/**
 * Track identity and actions row with title, artist pill, format badge, and action buttons.
 * Extracted from FullPlayerScreen.kt.
 */
@Composable
fun TrackIdentityAndActions(
    track: Track?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    audioOutputState: AudioOutputState = AudioOutputState(),
    onOpenAudioOutput: (() -> Unit)? = null,
    showFormatBadge: Boolean = true,
    showArtistBadge: Boolean = true,
    artistPhotoUri: String? = null,
    onOpenAboutArtist: (() -> Unit)? = null
) {
    val displayTitle = track?.title.cleanMetaOrNull() ?: stringResource(R.string.unknown_title)
    val displayArtist = track?.artist.cleanMetaOrNull() ?: stringResource(R.string.unknown_artist)
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = 2400,
                    spacing = MarqueeSpacing(48.dp),
                    velocity = 28.dp
                )
            )
            Spacer(modifier = Modifier.height(3.dp))
            ArtistActionPill(
                artistName = displayArtist,
                artistPhotoUri = artistPhotoUri,
                showArtistBadge = showArtistBadge,
                textStyle = MaterialTheme.typography.titleMedium,
                onClick = if (track != null) onOpenAboutArtist else null,
                modifier = Modifier.testTag("player_about_artist_pill")
            )
            if (showFormatBadge) {
                Spacer(modifier = Modifier.height(2.dp))
                TrackFormatLabel(track)
            }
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
