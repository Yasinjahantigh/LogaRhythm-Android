package com.yasinjahantigh.logarhythm.feature.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatLineSpacing
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R

/**
 * Lyrics line spacing dialog extracted from LyricsView.kt.
 */
@Composable
fun LyricsLineSpacingDialog(
    currentSpacingDp: Float,
    onSpacingChange: (Float) -> Unit,
    onDismiss: () -> Unit,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier
) {
    var localSpacing by remember(currentSpacingDp) { mutableFloatStateOf(currentSpacingDp) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("lyrics_line_spacing_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FormatLineSpacing,
                    contentDescription = null,
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.lyrics_line_spacing_title),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val presets = listOf(
                        6f to R.string.lyrics_line_spacing_compact,
                        14f to R.string.lyrics_line_spacing_normal,
                        24f to R.string.lyrics_line_spacing_spacious
                    )
                    presets.forEach { (presetDp, labelRes) ->
                        val selected = kotlin.math.abs(localSpacing - presetDp) <= 2.5f
                        FilterChip(
                            selected = selected,
                            onClick = {
                                localSpacing = presetDp
                                onSpacingChange(presetDp)
                            },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Slider(
                    value = localSpacing,
                    onValueChange = {
                        localSpacing = it
                        onSpacingChange(it)
                    },
                    valueRange = 4f..32f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lyrics_line_spacing_slider")
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_close))
            }
        }
    )
}
