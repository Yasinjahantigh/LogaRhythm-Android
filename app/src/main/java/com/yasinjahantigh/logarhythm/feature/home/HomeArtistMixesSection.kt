package com.yasinjahantigh.logarhythm.feature.home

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.mix.ArtistMix
import com.yasinjahantigh.logarhythm.domain.mix.ArtistMixKind
import java.util.Locale

@Composable
fun HomeArtistMixesSection(
    mixes: List<ArtistMix>,
    artistPhotos: Map<String, String>,
    onMixClick: (ArtistMix) -> Unit,
    onPlayMix: (ArtistMix) -> Unit,
    modifier: Modifier = Modifier
) {
    if (mixes.isEmpty()) return
    Column(modifier = modifier) {
        HomeSectionHeader(title = stringResource(R.string.home_made_for_you))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag("artist_mixes_row")
        ) {
            items(mixes, key = { it.id }) { mix ->
                val photoUri = artistPhotos[mix.artistName.trim().lowercase(Locale.ROOT)]
                    ?: mix.artworkUris.firstOrNull()
                ArtistMixCard(
                    mix = mix,
                    coverUri = photoUri,
                    onClick = { onMixClick(mix) },
                    onPlayClick = { onPlayMix(mix) }
                )
            }
        }
    }
}

@Composable
private fun ArtistMixCard(
    mix: ArtistMix,
    coverUri: String?,
    onClick: () -> Unit,
    onPlayClick: () -> Unit
) {
    val isRadio = mix.kind == ArtistMixKind.RADIO
    val accent = if (isRadio) Color(0xFF00BFA5) else Color(0xFFFFB74D)
    val badgeText = stringResource(if (isRadio) R.string.artist_mix_badge_radio else R.string.artist_mix_badge_this_is)
    val titleText = if (isRadio) {
        stringResource(R.string.artist_mix_radio_title, mix.artistName)
    } else {
        stringResource(R.string.artist_mix_this_is_title, mix.artistName)
    }
    val subtitleText = if (isRadio && mix.subtitleArtists.isNotEmpty()) {
        stringResource(R.string.artist_mix_radio_subtitle, mix.subtitleArtists.joinToString(", "))
    } else {
        stringResource(R.string.artist_mix_this_is_subtitle, mix.artistName)
    }

    Column(
        modifier = Modifier
            .width(158.dp)
            .clickable(onClick = onClick)
            .testTag("artist_mix_card_${mix.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        if (isRadio) listOf(Color(0xFF102A28), Color(0xFF1C3F3B))
                        else listOf(Color(0xFF2B2118), Color(0xFF3E2E1D))
                    )
                )
        ) {
            if (!coverUri.isNullOrBlank()) {
                AsyncImage(
                    model = coverUri,
                    contentDescription = titleText,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (isRadio) Icons.Filled.Radio else Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = accent.copy(alpha = 0.65f),
                    modifier = Modifier
                        .size(48.dp)
                        .align(Alignment.Center)
                )
            }

            // Spotify-like dark vignette for sharp badge & artist title legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.48f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    ),
                    color = Color(0xFF111111),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = mix.artistName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Surface(
                    shape = CircleShape,
                    color = accent,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(34.dp)
                        .clickable(onClick = onPlayClick)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.btn_play),
                            tint = Color(0xFF111111),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = titleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
