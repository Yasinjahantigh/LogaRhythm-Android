package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.domain.lyrics.EditableLyricLine
import com.yasinjahantigh.logarhythm.domain.lyrics.LrcEditorOps
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val DESKTOP_MAX_HISTORY = 50

@Composable
fun DesktopLrcEditorDialog(
    strings: DesktopStrings,
    lyrics: Lyrics,
    positionMsFlow: StateFlow<Long>,
    durationMsFlow: StateFlow<Long>,
    isPlayingFlow: StateFlow<Boolean>,
    playbackSpeedFlow: StateFlow<Float>,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSaveLines: (List<LyricLine>) -> Unit,
    onDismiss: () -> Unit
) {
    val currentPos by positionMsFlow.collectAsState()
    val totalDurationMs by durationMsFlow.collectAsState()
    val playing by isPlayingFlow.collectAsState()
    val speed by playbackSpeedFlow.collectAsState()

    var lines by remember(lyrics) { mutableStateOf(LrcEditorOps.fromLyrics(lyrics)) }
    val undoStack = remember(lyrics) { mutableStateListOf<List<EditableLyricLine>>() }
    val redoStack = remember(lyrics) { mutableStateListOf<List<EditableLyricLine>>() }
    var cascadeFollowing by remember { mutableStateOf(false) }
    var selectedIndex by remember(lyrics) { mutableIntStateOf(if (lines.isNotEmpty()) 0 else -1) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekDraftMs by remember { mutableFloatStateOf(0f) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val effectiveDurationMs = remember(totalDurationMs, lines) {
        val lastTs = (lines.maxOfOrNull { it.timestampMs } ?: 0L) + 5_000L
        maxOf(totalDurationMs, lastTs, 1_000L)
    }
    val activeIdx = remember(lines, currentPos) {
        LrcEditorOps.activeLineIndex(lines, currentPos)
    }

    fun applyEdit(next: List<EditableLyricLine>, recordHistory: Boolean = true) {
        if (next === lines) return
        if (recordHistory) {
            undoStack.add(lines)
            if (undoStack.size > DESKTOP_MAX_HISTORY) undoStack.removeAt(0)
            redoStack.clear()
        }
        lines = next
        if (selectedIndex >= lines.size) selectedIndex = lines.lastIndex
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(lines)
        lines = undoStack.removeAt(undoStack.lastIndex)
        if (selectedIndex >= lines.size) selectedIndex = lines.lastIndex
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(lines)
        lines = redoStack.removeAt(redoStack.lastIndex)
        if (selectedIndex >= lines.size) selectedIndex = lines.lastIndex
    }

    fun playFromTimestamp(tsMs: Long) {
        onSeekTo((tsMs - 500L).coerceAtLeast(0L))
        if (!playing) onTogglePlayPause()
    }

    fun scrollToIndex(index: Int) {
        if (index !in lines.indices) return
        scope.launch { listState.animateScrollToItem(index) }
    }

    LaunchedEffect(Unit) {
        val initial = LrcEditorOps.activeLineIndex(lines, currentPos)
        if (initial in lines.indices) {
            selectedIndex = initial
            listState.scrollToItem(initial)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .fillMaxHeight(0.88f)
                .widthIn(min = 520.dp, max = 820.dp)
                .heightIn(min = 420.dp, max = 720.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = strings.close)
                    }
                    Text(
                        text = strings.lyricsStudioTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { undo() },
                        enabled = undoStack.isNotEmpty()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = strings.lyricsStudioUndo)
                    }
                    IconButton(
                        onClick = { redo() },
                        enabled = redoStack.isNotEmpty()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = strings.lyricsStudioRedo)
                    }
                    IconButton(
                        onClick = { applyEdit(LrcEditorOps.sortByTimestamp(lines)) },
                        enabled = lines.size > 1
                    ) {
                        Icon(Icons.Filled.SwapVert, contentDescription = strings.lyricsStudioSort)
                    }
                    Button(
                        onClick = {
                            val cleaned = LrcEditorOps.toLyricLines(lines)
                            if (cleaned.isNotEmpty()) {
                                onSaveLines(cleaned)
                                onDismiss()
                            }
                        },
                        enabled = lines.any { it.text.isNotBlank() },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.lyricsStudioSave)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Transport bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledIconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = null
                                )
                            }
                            TextButton(onClick = { onSeekTo((currentPos - 2_000L).coerceAtLeast(0L)) }) {
                                Text("-2s", fontFamily = FontFamily.Monospace)
                            }
                            TextButton(onClick = { onSeekTo((currentPos + 2_000L).coerceAtMost(effectiveDurationMs)) }) {
                                Text("+2s", fontFamily = FontFamily.Monospace)
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "${LrcEditorOps.formatClockCs(currentPos)} / ${LrcEditorOps.formatClockSec(effectiveDurationMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FilterChip(
                                selected = abs(speed - 0.75f) < 0.05f,
                                onClick = {
                                    onSetPlaybackSpeed(if (abs(speed - 0.75f) < 0.05f) 1.0f else 0.75f)
                                },
                                label = {
                                    Text(
                                        text = if (abs(speed - 0.75f) < 0.05f) "0.75x" else "1.0x",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                        Slider(
                            value = if (isSeeking) seekDraftMs else currentPos.toFloat().coerceIn(0f, effectiveDurationMs.toFloat()),
                            onValueChange = {
                                isSeeking = true
                                seekDraftMs = it
                            },
                            onValueChangeFinished = {
                                onSeekTo(seekDraftMs.toLong())
                                isSeeking = false
                            },
                            valueRange = 0f..effectiveDurationMs.toFloat(),
                            modifier = Modifier.fillMaxWidth().height(24.dp)
                        )
                    }
                }

                // Cascade & global nudge bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = cascadeFollowing,
                        onClick = { cascadeFollowing = !cascadeFollowing },
                        label = { Text(strings.lyricsStudioCascade, style = MaterialTheme.typography.labelSmall) }
                    )
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { applyEdit(LrcEditorOps.shiftAll(lines, -200L)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(strings.lyricsStudioAllMinus, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { applyEdit(LrcEditorOps.shiftAll(lines, +200L)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(strings.lyricsStudioAllPlus, style = MaterialTheme.typography.labelSmall)
                    }
                    FilledTonalButton(
                        onClick = {
                            val nextId = LrcEditorOps.nextIdFor(lines)
                            val inserted = LrcEditorOps.insertLineAfter(lines, selectedIndex, currentPos, nextId)
                            applyEdit(inserted)
                            selectedIndex = if (selectedIndex < 0) 0 else (selectedIndex + 1).coerceAtMost(inserted.lastIndex)
                            scrollToIndex(selectedIndex)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.lyricsStudioAddLine, style = MaterialTheme.typography.labelSmall)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Lines list
                if (lines.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.lyricsStudioEmpty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = lines,
                            key = { _, line -> line.id },
                            contentType = { _, _ -> "desktop_studio_line" }
                        ) { idx, line ->
                            val isSelected = idx == selectedIndex
                            val isActive = idx == activeIdx
                            val border = when {
                                isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                isActive -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                else -> null
                            }
                            val bg = when {
                                isSelected -> MaterialTheme.colorScheme.surfaceContainerHighest
                                isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = bg,
                                border = border,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedIndex = idx }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isActive) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(20.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        Text(
                                            text = "[${LrcEditorOps.formatClockCs(line.timestampMs)}]",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = if (isSelected || isActive) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected || isActive) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        if (!isSelected) {
                                            Text(
                                                text = line.text.ifBlank { "—" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else {
                                            Spacer(Modifier.weight(1f))
                                            listOf(-500L to "-0.5s", -100L to "-0.1s", 100L to "+0.1s", 500L to "+0.5s").forEach { (delta, label) ->
                                                FilledTonalButton(
                                                    onClick = {
                                                        applyEdit(LrcEditorOps.nudgeLine(lines, idx, delta, cascadeFollowing))
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    modifier = Modifier.height(30.dp)
                                                ) {
                                                    Text(label, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                        IconButton(
                                            onClick = { playFromTimestamp(line.timestampMs) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = strings.lyricsStudioPlayFrom, modifier = Modifier.size(18.dp))
                                        }
                                        if (isSelected) {
                                            IconButton(
                                                onClick = {
                                                    applyEdit(LrcEditorOps.stampLine(lines, idx, currentPos, cascadeFollowing))
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Filled.MyLocation, contentDescription = strings.lyricsStudioStampNow, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    val nextId = LrcEditorOps.nextIdFor(lines)
                                                    applyEdit(LrcEditorOps.duplicateLine(lines, idx, nextId))
                                                    selectedIndex = idx + 1
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Filled.ContentCopy, contentDescription = strings.lyricsStudioDuplicate, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    val nextId = LrcEditorOps.nextIdFor(lines)
                                                    applyEdit(LrcEditorOps.insertLineAfter(lines, idx, line.timestampMs + 1_000L, nextId))
                                                    selectedIndex = idx + 1
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = strings.lyricsStudioInsertBelow, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { applyEdit(LrcEditorOps.deleteLine(lines, idx)) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = strings.lyricsStudioDelete,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (isSelected) {
                                        OutlinedTextField(
                                            value = line.text,
                                            onValueChange = { updated ->
                                                lines = LrcEditorOps.updateText(lines, idx, updated)
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom rapid Stamp & Next dock
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                val selectedLine = lines.getOrNull(selectedIndex)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                if (selectedIndex > 0) {
                                    selectedIndex--
                                    scrollToIndex(selectedIndex)
                                }
                            },
                            enabled = selectedIndex > 0
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null)
                        }
                        Button(
                            onClick = {
                                if (selectedIndex in lines.indices) {
                                    val updated = LrcEditorOps.stampLine(
                                        lines = lines,
                                        index = selectedIndex,
                                        positionMs = currentPos,
                                        cascadeFollowing = cascadeFollowing
                                    )
                                    applyEdit(updated)
                                    if (selectedIndex < lines.lastIndex) {
                                        selectedIndex++
                                        scrollToIndex(selectedIndex)
                                    }
                                }
                            },
                            enabled = selectedLine != null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = buildString {
                                    append(strings.lyricsStudioStampNext)
                                    val preview = selectedLine?.text?.takeIf { it.isNotBlank() }
                                    if (preview != null) {
                                        append(" — ")
                                        append(preview)
                                    }
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FilledTonalIconButton(
                            onClick = {
                                if (selectedIndex < lines.lastIndex) {
                                    selectedIndex++
                                    scrollToIndex(selectedIndex)
                                }
                            },
                            enabled = selectedIndex in 0 until lines.lastIndex
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                        }
                    }
                }
            }
        }
    }
}
