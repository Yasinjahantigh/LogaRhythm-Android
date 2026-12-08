package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.domain.library.MoodVibePresets
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackTagEditorDialog(
    strings: DesktopStrings,
    track: Track,
    initialLyrics: String,
    onSave: suspend (title: String, artist: String, album: String, mood: String, vibe: String, lyrics: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var mood by remember(track.id) { mutableStateOf(track.mood) }
    var vibe by remember(track.id) { mutableStateOf(track.vibe) }
    var lyricsText by remember(track.id, initialLyrics) { mutableStateOf(initialLyrics) }
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(strings.editTagsTitle) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.widthIn(min = 460.dp).verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.tagTitleLabel) }, singleLine = true, enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text(strings.tagArtistLabel) }, singleLine = true, enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text(strings.tagAlbumLabel) }, singleLine = true, enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mood, onValueChange = { mood = it }, label = { Text(strings.tagMoodLabel) }, singleLine = true, enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoodVibePresets.MOODS.take(8).forEach { chip ->
                        FilterChip(selected = mood.equals(chip, ignoreCase = true), onClick = { if (!isSaving) mood = if (mood == chip) "" else chip }, label = { Text(chip) })
                    }
                }
                OutlinedTextField(value = vibe, onValueChange = { vibe = it }, label = { Text(strings.tagVibeLabel) }, singleLine = true, enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoodVibePresets.VIBES.take(8).forEach { chip ->
                        FilterChip(selected = vibe.equals(chip, ignoreCase = true), onClick = { if (!isSaving) vibe = if (vibe == chip) "" else chip }, label = { Text(chip) })
                    }
                }
                OutlinedTextField(
                    value = lyricsText,
                    onValueChange = { lyricsText = it },
                    label = { Text(strings.tagLyricsLabel) },
                    enabled = !isSaving,
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSaving) return@Button
                    isSaving = true
                    scope.launch {
                        try {
                            onSave(
                                title.trim(),
                                artist.trim(),
                                album.trim(),
                                mood.trim(),
                                vibe.trim(),
                                lyricsText.trim().takeIf { it.isNotBlank() }
                            )
                        } finally {
                            isSaving = false
                        }
                    }
                },
                enabled = title.isNotBlank() && !isSaving
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(strings.savingTags)
                } else {
                    Text(strings.save)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text(strings.cancel) }
        }
    )
}
