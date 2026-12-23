package com.yasinjahantigh.logarhythm.feature.queue

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.feature.library.LibraryEmptyHint
import com.yasinjahantigh.logarhythm.feature.player.PlayerViewModel
import com.yasinjahantigh.logarhythm.feature.playlist.CreatePlaylistDialog
import com.yasinjahantigh.logarhythm.feature.playlist.PlaylistViewModel
import com.yasinjahantigh.logarhythm.ui.components.formatCount
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Live structural state of one free-drag reorder gesture. Per-pixel offsets live in separate
 * [mutableFloatStateOf] holders so dragging never recomposes every visible row.
 */
private data class QueueDrag(
    val fromIndex: Int,
    val targetIndex: Int
)

/**
 * The playing queue, split the way people think about it: what already played (dimmed), what is
 * playing now, and what comes next. The list opens scrolled to the current song, so "what's
 * next" is on screen immediately instead of at the bottom of a long list.
 */
@Composable
fun QueueScreen(
    viewModel: PlayerViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    playlistViewModel: PlaylistViewModel = hiltViewModel()
) {
    BackHandler(onBack = onNavigateBack)

    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val queueIndex by viewModel.queueIndex.collectAsStateWithLifecycle()
    val savedQueues by viewModel.savedQueues.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val shuffle by viewModel.shuffle.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val listState = rememberLazyListState()
    val removedMsg = stringResource(R.string.queue_item_removed)
    val undoMsg = stringResource(R.string.queue_undo)
    var showSavePlaylistDialog by remember { mutableStateOf(false) }
    var showSaveSlotDialog by remember { mutableStateOf(false) }
    var showClearQueueDialog by remember { mutableStateOf(false) }
    var slotNameInput by remember { mutableStateOf("") }
    var showFilterBar by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }

    val filteredEntries = remember(queue, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) {
            queue.mapIndexed { idx, track -> idx to track }
        } else {
            buildList(queue.size) {
                queue.forEachIndexed { idx, track ->
                    if (track.title.lowercase().contains(q) ||
                        track.artist.lowercase().contains(q) ||
                        track.album.lowercase().contains(q)
                    ) {
                        add(idx to track)
                    }
                }
            }
        }
    }
    val isFiltering = filterQuery.isNotBlank()

    if (showClearQueueDialog) {
        AlertDialog(
            onDismissRequest = { showClearQueueDialog = false },
            title = { Text(stringResource(R.string.queue_clear_confirm_title)) },
            text = { Text(stringResource(R.string.queue_clear_confirm_msg, queue.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearQueueDialog = false
                        viewModel.clearQueue()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.queue_clear_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearQueueDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showSaveSlotDialog) {
        AlertDialog(
            onDismissRequest = { showSaveSlotDialog = false },
            title = { Text(stringResource(R.string.queue_save_slot_title)) },
            text = {
                OutlinedTextField(
                    value = slotNameInput,
                    onValueChange = { slotNameInput = it },
                    placeholder = { Text(stringResource(R.string.queue_save_slot_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = slotNameInput.trim().ifBlank { "Queue" }
                        showSaveSlotDialog = false
                        slotNameInput = ""
                        viewModel.saveCurrentQueueAsSlot(name) {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.queue_slot_saved, name)
                                )
                            }
                        }
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveSlotDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showSavePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showSavePlaylistDialog = false },
            onConfirm = { name ->
                showSavePlaylistDialog = false
                val trackIds = queue.map { it.id }
                playlistViewModel.createPlaylistWithTracks(name, trackIds) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.queue_saved_as_playlist, name)
                        )
                    }
                }
            }
        )
    }

    val currentIndex = remember(queue, queueIndex, currentTrack?.id) {
        if (queueIndex in queue.indices) {
            queueIndex
        } else {
            val id = currentTrack?.id ?: return@remember -1
            queue.indexOfFirst { it.id == id }
        }
    }

    // Open on the current song (one item of "played" context above it), once per queue screen.
    LaunchedEffect(currentIndex >= 0) {
        if (currentIndex > 0) listState.scrollToItem((currentIndex - 1).coerceAtLeast(0))
    }

    // ---- free-drag reorder ------------------------------------------------------------
    var listCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var drag by remember { mutableStateOf<QueueDrag?>(null) }
    val dragTotalDy = remember { mutableFloatStateOf(0f) }
    val dragFingerY = remember { mutableFloatStateOf(-1f) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val estRowPx = remember(density) { with(density) { 64.dp.toPx() } }
    val autoScrollEdgePx = remember(density) { with(density) { 72.dp.toPx() } }
    val autoScrollMaxStepPx = remember(density) { with(density) { 14.dp.toPx() } }

    /** Precise target: which visible row is under the finger (handles variable row heights). */
    fun indexAtViewportY(y: Float): Int {
        val visible = listState.layoutInfo.visibleItemsInfo
        if (visible.isEmpty()) return -1
        return visible.firstOrNull { y >= it.offset && y <= it.offset + it.size }?.index
            ?: if (y < visible.first().offset) visible.first().index else visible.last().index
    }

    // Smooth edge auto-scroll when dragging near the top or bottom of the queue viewport.
    LaunchedEffect(drag?.fromIndex) {
        if (drag == null) return@LaunchedEffect
        while (drag != null) {
            val finger = dragFingerY.floatValue
            val info = listState.layoutInfo
            val viewportHeight = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
            if (finger >= 0f && viewportHeight > autoScrollEdgePx * 2f) {
                val delta = when {
                    finger < autoScrollEdgePx -> {
                        val factor = ((autoScrollEdgePx - finger) / autoScrollEdgePx).coerceIn(0f, 1f)
                        -autoScrollMaxStepPx * factor
                    }
                    finger > viewportHeight - autoScrollEdgePx -> {
                        val factor = ((finger - (viewportHeight - autoScrollEdgePx)) / autoScrollEdgePx).coerceIn(0f, 1f)
                        autoScrollMaxStepPx * factor
                    }
                    else -> 0f
                }
                if (delta != 0f) {
                    val consumed = listState.scrollBy(delta)
                    if (consumed != 0f) {
                        val d = drag ?: break
                        val minTarget = currentIndex.coerceAtLeast(0)
                        val target = indexAtViewportY(finger)
                            .takeIf { it >= 0 }
                            ?.coerceIn(minTarget, queue.size - 1)
                        if (target != null && target != d.targetIndex) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            drag = d.copy(targetIndex = target)
                        }
                    }
                }
            }
            delay(16L)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("queue_screen"),
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("queue_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = stringResource(R.string.queue_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = stringResource(R.string.queue_track_count, queue.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (queue.isNotEmpty()) {
                    IconButton(onClick = { showFilterBar = !showFilterBar; if (!showFilterBar) filterQuery = "" }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.list_filter_action)
                        )
                    }
                    IconButton(
                        onClick = { showSavePlaylistDialog = true },
                        modifier = Modifier.testTag("queue_save_playlist_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.BookmarkAdd,
                            contentDescription = stringResource(R.string.queue_save_as_playlist)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (shuffle) viewModel.reshuffleQueue() else viewModel.toggleShuffle()
                        },
                        modifier = Modifier.testTag("queue_shuffle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = stringResource(R.string.cd_shuffle),
                            tint = if (shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showClearQueueDialog = true },
                        modifier = Modifier.testTag("queue_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ClearAll,
                            contentDescription = stringResource(R.string.queue_clear_action)
                        )
                    }
                }
            }

            if (queue.isNotEmpty() || savedQueues.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (queue.isNotEmpty()) {
                        AssistChip(
                            onClick = {
                                slotNameInput = ""
                                showSaveSlotDialog = true
                            },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(stringResource(R.string.queue_save_slot_action)) },
                            shape = CircleShape
                        )
                    }
                    savedQueues.forEach { slot ->
                        InputChip(
                            selected = false,
                            onClick = {
                                viewModel.loadSavedQueueSlot(slot) { ok ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(
                                                if (ok) R.string.queue_slot_loaded else R.string.queue_slot_empty,
                                                slot.name
                                            )
                                        )
                                    }
                                }
                            },
                            label = { Text(slot.name) },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.deleteSavedQueueSlot(slot.queueId)
                                        scope.launch {
                                            val result = snackbarHostState.showSnackbar(
                                                message = removedMsg,
                                                actionLabel = undoMsg,
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                viewModel.restoreSavedQueueSlot(slot)
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.btn_delete),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            shape = CircleShape
                        )
                    }
                }
            }

            if (showFilterBar && queue.isNotEmpty()) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text(stringResource(R.string.list_filter_hint)) },
                    singleLine = true,
                    trailingIcon = if (filterQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = null)
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (queue.isEmpty()) {
                LibraryEmptyHint(
                    text = stringResource(R.string.queue_empty),
                    icon = Icons.AutoMirrored.Filled.QueueMusic
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                            .onGloballyPositioned { listCoords = it }
                            .testTag("queue_list")
                    ) {
                        itemsIndexed(
                            items = filteredEntries,
                            key = { _, entry -> "${entry.second.id}_${entry.first}" },
                            contentType = { _, _ -> "queue_item" }
                        ) { _, (index, track) ->
                            Column {
                                // Section labels ride on the first row of each section when unfiltered.
                                if (!isFiltering && currentIndex > 0 && index == 0) {
                                    QueueSectionLabel(stringResource(R.string.queue_played))
                                }
                                if (!isFiltering && index == currentIndex) {
                                    QueueSectionLabel(stringResource(R.string.now_playing))
                                }
                                if (!isFiltering && currentIndex >= 0 && index == currentIndex + 1) {
                                    QueueSectionLabel(
                                        stringResource(R.string.queue_up_next) + " · " +
                                            formatCount(queue.size - currentIndex - 1)
                                    )
                                }
                                val activeDrag = drag
                                val markerTarget = activeDrag?.targetIndex
                                val markerFrom = activeDrag?.fromIndex
                                // The line sits where the row will land: before the target when
                                // dragging up, after it when dragging down.
                                val markerAbove = markerTarget != null && markerFrom != null &&
                                    markerTarget == index && markerTarget < markerFrom
                                val markerBelow = markerTarget != null && markerFrom != null &&
                                    markerTarget == index && markerTarget > markerFrom
                                if (markerAbove) QueueInsertionMarker()
                                QueueItem(
                                    track = track,
                                    isCurrent = index == currentIndex,
                                    isPlaying = isPlaying,
                                    isPlayed = currentIndex >= 0 && index < currentIndex,
                                    index = index,
                                    isDragging = activeDrag?.fromIndex == index,
                                    dragTranslationYProvider = { dragTotalDy.floatValue },
                                    toViewportY = { windowY ->
                                        windowY - (listCoords?.positionInWindow()?.y ?: 0f)
                                    },
                                    onDragStart = { from, fingerY ->
                                        dragTotalDy.floatValue = 0f
                                        dragFingerY.floatValue = fingerY ?: -1f
                                        drag = QueueDrag(
                                            fromIndex = from,
                                            targetIndex = from
                                        )
                                    },
                                    onDragDelta = { dy ->
                                        val d = drag ?: return@QueueItem
                                        val total = dragTotalDy.floatValue + dy
                                        dragTotalDy.floatValue = total
                                        val prevFinger = dragFingerY.floatValue
                                        val finger = if (prevFinger >= 0f) {
                                            (prevFinger + dy).also { dragFingerY.floatValue = it }
                                        } else null
                                        // History is immutable, so drops can never land inside it.
                                        val minTarget = currentIndex.coerceAtLeast(0)
                                        val target = if (finger != null) {
                                            indexAtViewportY(finger)
                                                .takeIf { it >= 0 }
                                                ?.coerceIn(minTarget, queue.size - 1)
                                        } else {
                                            // Coordinates not ready: estimate from row height.
                                            (d.fromIndex + (total / estRowPx).roundToInt())
                                                .coerceIn(minTarget, queue.size - 1)
                                        } ?: d.targetIndex
                                        if (target != d.targetIndex) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            drag = d.copy(targetIndex = target)
                                        }
                                    },
                                    onDragEnd = { commit ->
                                        val d = drag
                                        drag = null
                                        dragTotalDy.floatValue = 0f
                                        dragFingerY.floatValue = -1f
                                        if (commit && d != null && d.targetIndex != d.fromIndex) {
                                            viewModel.moveQueueItem(d.fromIndex, d.targetIndex)
                                        }
                                    },
                                    onClick = { viewModel.playQueueItem(index) },
                                    onDismiss = {
                                        val removed = viewModel.removeFromQueue(index)
                                        if (removed != null) {
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = removedMsg,
                                                    actionLabel = undoMsg,
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    viewModel.insertIntoQueue(index, removed)
                                                }
                                            }
                                        }
                                    }
                                )
                                if (markerBelow) QueueInsertionMarker()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueInsertionMarker() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp)
            .height(4.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.primary)
            .testTag("queue_insertion_marker")
    )
}

@Composable
private fun QueueSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
    )
}
