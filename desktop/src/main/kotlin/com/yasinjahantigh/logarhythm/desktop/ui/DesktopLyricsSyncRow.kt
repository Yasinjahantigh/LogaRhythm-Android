package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsSyncState

/**
 * On-device lyrics-sync controls shown in the full-player lyrics tab.
 *
 * "Sync" aligns the existing plain lyrics with the audio; "Generate" transcribes a track that has
 * no lyrics at all. Both paths download the model when it is missing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopLyricsSyncRow(
    strings: DesktopStrings,
    state: DesktopLyricsSyncState,
    hasPlainLyrics: Boolean,
    hasLyrics: Boolean,
    enabled: Boolean,
    onSync: () -> Unit,
    onGenerate: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onSync,
                enabled = enabled && !state.isRunning && hasPlainLyrics,
                modifier = Modifier.testTag("lyrics_sync_button")
            ) {
                if (state.isRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (state.isModelAvailable) strings.lyricsSyncAction else strings.lyricsSyncPromptConfirmDownload)
            }
            OutlinedButton(
                onClick = onGenerate,
                enabled = enabled && !state.isRunning && !hasLyrics,
                modifier = Modifier.testTag("lyrics_generate_button")
            ) {
                Icon(Icons.Filled.GraphicEq, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (state.isModelAvailable) strings.lyricsGenerateAction
                    else strings.lyricsGenerateDownloadAction
                )
            }
        }

        if (state.isRunning) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth().testTag("lyrics_sync_progress")
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = strings.lyricsSyncRunning,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
    }
}

/** Maps a [DesktopLyricsSyncState] message key onto a user-facing label. */
@Composable
fun lyricsSyncMessageText(strings: DesktopStrings, message: String): String = when {
    message.isBlank() -> ""
    message == "no_text" -> strings.lyricsSyncNoText
    message == "download_failed" -> strings.lyricsSyncDownloadFailed
    message == "not_found" -> strings.lyricsNotFound
    message == "already_has_lyrics" -> strings.lyricsSyncAlreadyHasLyrics
    message == "no_speech" -> strings.lyricsSyncNoSpeech
    message == "approximate_saved" -> strings.lyricsSyncApproximateSaved
    message == "low_confidence" -> strings.lyricsSyncLowConfidence
    message == "no_alignment" -> strings.lyricsSyncNoAlignment
    message == "decode_failed" -> strings.lyricsSyncDecodeFailed
    else -> strings.lyricsSyncFailed.replace("%s", message)
}
