package com.yasinjahantigh.logarhythm.feature.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R

/**
 * Favorite button with animated container and heart scale.
 * Extracted from FullPlayerScreen.kt.
 */
@Composable
fun FavoriteButton(
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val favoriteContainerState = animateColorAsState(
        targetValue = if (isFavorite) scheme.primary.copy(alpha = 0.20f) else scheme.onSurface.copy(alpha = 0.08f),
        animationSpec = androidx.compose.animation.core.tween(250),
        label = "favorite_container"
    )
    val heartScaleState = animateFloatAsState(
        targetValue = if (isFavorite) 1.16f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 400f),
        label = "favorite_scale"
    )
    IconButton(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            onToggleFavorite()
        },
        modifier = modifier
            .size(48.dp)
            .drawBehind {
                drawCircle(color = favoriteContainerState.value, radius = 21.dp.toPx())
            }
            .testTag("player_favorite_button")
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = stringResource(if (isFavorite) R.string.cd_unfavorite else R.string.cd_favorite),
            tint = if (isFavorite) scheme.primary else scheme.onSurface.copy(alpha = 0.78f),
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer {
                    val s = heartScaleState.value
                    scaleX = s
                    scaleY = s
                }
        )
    }
}

/**
 * Audio output button showing the active output kind.
 * Extracted from FullPlayerScreen.kt.
 */
@Composable
fun AudioOutputButton(
    audioOutputState: com.yasinjahantigh.logarhythm.playback.AudioOutputState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val isExternal = audioOutputState.activeKind != com.yasinjahantigh.logarhythm.playback.AudioOutputKind.SPEAKER
    val containerState = animateColorAsState(
        targetValue = if (isExternal) scheme.primary.copy(alpha = 0.16f) else scheme.onSurface.copy(alpha = 0.08f),
        animationSpec = androidx.compose.animation.core.tween(250),
        label = "audio_output_container"
    )
    IconButton(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = modifier
            .size(48.dp)
            .drawBehind {
                drawCircle(color = containerState.value, radius = 21.dp.toPx())
            }
            .testTag("player_audio_output_button")
    ) {
        Icon(
            imageVector = audioOutputState.activeKind.icon(),
            contentDescription = stringResource(R.string.cd_audio_output_switcher),
            tint = if (isExternal) scheme.primary else scheme.onSurface.copy(alpha = 0.78f),
            modifier = Modifier.size(20.dp)
        )
    }
}
