package com.yasinjahantigh.logarhythm.feature.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R

/** Lyrics, sleep timer, audio output devices and queue controls in one clean Material 3 dock. */
@Composable
fun PlayerQuickActions(
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    timerLabel: String?,
    onOpenTimer: () -> Unit,
    outputIcon: ImageVector,
    outputLabel: String,
    outputActive: Boolean,
    onOpenAudioOutput: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    showOutputAction: Boolean = true,
    compact: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.56f),
        tonalElevation = 2.dp,
        border = BorderStroke(0.75.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            QuickAction(
                icon = Icons.Default.Lyrics,
                label = stringResource(R.string.player_action_lyrics),
                active = showLyrics,
                onClick = onToggleLyrics,
                compact = compact,
                modifier = Modifier.weight(1f).testTag("player_lyrics_toggle_button")
            )
            QuickAction(
                icon = Icons.Default.Bedtime,
                label = timerLabel ?: stringResource(R.string.player_action_timer),
                active = timerLabel != null,
                onClick = onOpenTimer,
                compact = compact,
                modifier = Modifier.weight(1f).testTag("player_sleep_timer_button")
            )
            if (showOutputAction) {
                QuickAction(
                    icon = outputIcon,
                    label = outputLabel,
                    active = outputActive,
                    onClick = onOpenAudioOutput,
                    compact = compact,
                    modifier = Modifier.weight(1f).testTag("player_audio_output_button")
                )
            }
            QuickAction(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                label = stringResource(R.string.player_action_queue),
                active = false,
                onClick = onOpenQueue,
                compact = compact,
                modifier = Modifier.weight(1f).testTag("player_queue_button")
            )
        }
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (active) scheme.primary.copy(alpha = 0.16f) else scheme.primary.copy(alpha = 0f),
        label = "quick_action_container"
    )
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) 1.03f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.65f, stiffness = 360f),
        label = "quick_action_scale"
    )
    val tint = if (active) scheme.primary else scheme.onSurface.copy(alpha = 0.72f)
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = if (compact) 36.dp else 42.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(vertical = if (compact) 4.dp else 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(if (compact) 18.dp else 19.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.basicMarquee(
                iterations = Int.MAX_VALUE,
                initialDelayMillis = 1500,
                spacing = MarqueeSpacing(16.dp)
            )
        )
    }
}
