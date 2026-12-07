package com.yasinjahantigh.logarhythm.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.R

/**
 * Artist action pill with optional photo badge and about-artist navigation.
 * Extracted from FullPlayerScreen.kt.
 */
@Composable
fun ArtistActionPill(
    artistName: String,
    artistPhotoUri: String?,
    showArtistBadge: Boolean,
    textStyle: TextStyle,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(vertical = 2.dp)
    ) {
        if (showArtistBadge) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(scheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                if (!artistPhotoUri.isNullOrBlank()) {
                    com.yasinjahantigh.logarhythm.ui.components.ArtworkImage(
                        uri = artistPhotoUri,
                        fallbackKey = artistName,
                        shape = androidx.compose.foundation.shape.CircleShape,
                        glyphSize = 10.sp,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = artistName,
            style = textStyle,
            color = scheme.primary.copy(alpha = 0.94f),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (onClick != null) {
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.player_about_artist),
                tint = scheme.primary.copy(alpha = 0.72f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
