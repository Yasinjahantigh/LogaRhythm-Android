package com.yasinjahantigh.logarhythm.feature.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R

/**
 * Instrumental interlude indicator extracted from LyricsView.kt.
 * Shows an animated music note + dot wave during instrumental breaks.
 */
@Composable
fun InstrumentalInterludeIndicator(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "instrumental_interlude")
    val noteFloat by infinite.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "note_float"
    )
    val noteScale by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "note_scale"
    )
    val dotPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dot_phase"
    )

    val primary = androidx.compose.material3.MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp, horizontal = 14.dp)
            .testTag("lyrics_instrumental_indicator"),
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = primary.copy(alpha = 0.14f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = stringResource(R.string.lyrics_instrumental_cd),
                    tint = primary,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            translationY = noteFloat
                            scaleX = noteScale
                            scaleY = noteScale
                        }
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { i ->
                        val wave = (kotlin.math.sin((dotPhase - i * 0.9f).toDouble()).toFloat() + 1f) * 0.5f
                        val dotProgressBoost = ((progress * 3f - i).coerceIn(0f, 1f)) * 0.35f
                        val dotAlpha = (0.35f + wave * 0.45f + dotProgressBoost).coerceIn(0.25f, 1f)
                        val dotScale = 0.78f + wave * 0.36f
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .graphicsLayer {
                                    alpha = dotAlpha
                                    scaleX = dotScale
                                    scaleY = dotScale
                                    translationY = -wave * 4f
                                }
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(primary)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Instrumental interlude slot that expands only during the exact instrumental moment.
 */
@Composable
fun InstrumentalInterludeSlot(
    visible: Boolean,
    progress: Float,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            expandFrom = Alignment.CenterVertically
        ) + fadeIn(animationSpec = tween(320)),
        exit = shrinkVertically(
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.CenterVertically
        ) + fadeOut(animationSpec = tween(240))
    ) {
        InstrumentalInterludeIndicator(progress = progress, modifier = modifier)
    }
}
