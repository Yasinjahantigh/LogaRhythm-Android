package com.yasinjahantigh.logarhythm.feature.lyrics

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.core.utils.LyricVideoAspect
import com.yasinjahantigh.logarhythm.core.utils.LyricVideoExportRequest
import com.yasinjahantigh.logarhythm.core.utils.LyricVideoExporter
import com.yasinjahantigh.logarhythm.core.utils.LyricVideoTheme
import com.yasinjahantigh.logarhythm.core.utils.TimeUtils
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lyric Video Clip Studio embedded inside [LyricCardShareDialog].
 * Users tap any start line and any end line (or tap twice for one line) with optional fine-tune slider,
 * preview both lyric transitions and the animated LogaRhythm outro, and export an MP4 with smooth audio fade-out.
 */
@Composable
internal fun LyricVideoExportPanel(
    track: Track,
    syncedLines: List<LyricLine>,
    fallbackPlainLines: List<String>,
    initialFocusIndex: Int,
    accentColor: Int,
    fontKey: String = "vazirmatn",
    customFontPath: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val totalMs = track.durationMs.coerceAtLeast(3_000L)

    val initialLineRange = remember(track.id, syncedLines.size) {
        LyricClipSelection.initialRange(syncedLines, initialFocusIndex)
    }
    val initialTimeRange = remember(track.id, initialLineRange) {
        val (s, e) = LyricClipSelection.toTimeRangeMs(syncedLines, initialLineRange, totalMs)
        s.toFloat()..e.toFloat()
    }

    var selectedLineRange by remember(track.id) { mutableStateOf(initialLineRange) }
    var awaitingEndTap by remember(track.id) { mutableStateOf(false) }
    var sliderRange by remember(track.id) { mutableStateOf(initialTimeRange) }
    var showFineTune by remember(track.id) { mutableStateOf(false) }
    var previewOutro by remember(track.id) { mutableStateOf(false) }
    var previewFraction by remember(track.id) { mutableFloatStateOf(0.35f) }

    var aspect by remember { mutableStateOf(LyricVideoAspect.STORY_9_16) }
    var theme by remember { mutableStateOf(LyricVideoTheme.GRADIENT) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportJob by remember { mutableStateOf<Job?>(null) }

    val startMs = sliderRange.start.toLong().coerceIn(0L, totalMs - LyricClipSelection.MIN_CLIP_DURATION_MS)
    val endMs = sliderRange.endInclusive.toLong().coerceIn(startMs + LyricClipSelection.MIN_CLIP_DURATION_MS, totalMs)
    val clipDurationMs = (endMs - startMs).coerceAtLeast(LyricClipSelection.MIN_CLIP_DURATION_MS)

    val lineListState = rememberLazyListState()
    LaunchedEffect(track.id) {
        if (syncedLines.isNotEmpty()) {
            lineListState.scrollToItem((initialFocusIndex - 1).coerceIn(0, syncedLines.lastIndex))
        }
    }

    val previewRequest = remember(track.id, startMs, endMs, aspect, theme, accentColor, fontKey, customFontPath) {
        LyricVideoExportRequest(
            track = track,
            startMs = startMs,
            endMs = endMs,
            syncedLines = syncedLines,
            fallbackPlainLines = fallbackPlainLines,
            aspect = aspect,
            theme = theme,
            accentColor = accentColor,
            fontKey = fontKey,
            customFontPath = customFontPath
        )
    }
    val previewBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = previewRequest,
        key2 = previewOutro,
        key3 = previewFraction
    ) {
        delay(90L)
        val samplePos = startMs + (clipDurationMs * previewFraction).toLong()
        val outroProg = if (previewOutro) 0.55f else 0f
        value = runCatching {
            withContext(Dispatchers.Default) {
                LyricVideoExporter.renderPreviewFrame(
                    context = context,
                    request = previewRequest,
                    songPosMs = samplePos,
                    outroPreviewProgress = outroProg
                ).asImageBitmap()
            }
        }.getOrNull() ?: value
    }

    fun startExport(saveToGallery: Boolean, shareAfter: Boolean) {
        if (isExporting) return
        isExporting = true
        exportProgress = 0.02f
        exportJob = scope.launch {
            try {
                val result = LyricVideoExporter.exportClip(
                    context = context,
                    request = previewRequest,
                    saveToGallery = saveToGallery,
                    onProgress = { p -> exportProgress = p }
                )
                if (saveToGallery && result.galleryUri != null) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.lyric_video_saved_gallery),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                if (shareAfter) {
                    LyricVideoExporter.launchShareVideoIntent(
                        context,
                        result.shareUri,
                        context.getString(R.string.lyric_video_share_title)
                    )
                    onDismiss()
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                // User cancelled export cleanly
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    context.getString(R.string.lyric_video_export_failed),
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isExporting = false
                exportJob = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lyric_video_export_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Live video frame thumbnail preview (tap to toggle between clip & outro preview)
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .aspectRatio(if (aspect == LyricVideoAspect.STORY_9_16) 9f / 16f else 1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !isExporting) { previewOutro = !previewOutro },
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxSize()
                    ) {}
                }
            }

            // Summary card + preview scrub + quick tools
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${TimeUtils.formatDuration(startMs)} – ${TimeUtils.formatDuration(endMs)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(
                                R.string.lyric_video_duration_badge,
                                TimeUtils.formatDuration(clipDurationMs)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = previewFraction,
                        onValueChange = {
                            previewOutro = false
                            previewFraction = it.coerceIn(0f, 1f)
                        },
                        enabled = !isExporting,
                        modifier = Modifier.height(24.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = previewOutro,
                            onClick = { previewOutro = !previewOutro },
                            enabled = !isExporting,
                            label = { Text(stringResource(R.string.lyric_video_preview_outro)) }
                        )
                        FilterChip(
                            selected = showFineTune,
                            onClick = { showFineTune = !showFineTune },
                            enabled = !isExporting,
                            leadingIcon = { Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(15.dp)) },
                            label = { Text(stringResource(R.string.lyric_video_fine_tune)) }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = showFineTune || syncedLines.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                RangeSlider(
                    value = sliderRange,
                    onValueChange = { next ->
                        val s = next.start.coerceIn(0f, (totalMs - LyricClipSelection.MIN_CLIP_DURATION_MS).toFloat())
                        val e = next.endInclusive.coerceIn(s + LyricClipSelection.MIN_CLIP_DURATION_MS, totalMs.toFloat())
                        sliderRange = s..e
                        if (syncedLines.isNotEmpty()) {
                            selectedLineRange = LyricClipSelection.matchingLineRange(syncedLines, s.toLong(), e.toLong())
                            awaitingEndTap = false
                        }
                    },
                    valueRange = 0f..totalMs.toFloat(),
                    enabled = !isExporting,
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("lyric_video_range_slider")
                )
            }
        }

        // Ultra-simple 2-tap lyric line picker (no mode switching)
        if (syncedLines.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        if (awaitingEndTap) R.string.lyric_video_tap_end_hint else R.string.lyric_video_range_hint
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (awaitingEndTap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        selectedLineRange = initialLineRange
                        awaitingEndTap = false
                        val (s, e) = LyricClipSelection.toTimeRangeMs(syncedLines, initialLineRange, totalMs)
                        sliderRange = s.toFloat()..e.toFloat()
                    },
                    enabled = !isExporting
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.lyric_video_reset_range))
                }
            }

            LazyColumn(
                state = lineListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 165.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(
                    items = syncedLines,
                    key = { idx, line -> "${line.timestampMs}_$idx" },
                    contentType = { _, _ -> "video_lyric_line" }
                ) { idx, line ->
                    val isStart = idx == selectedLineRange.first
                    val isEnd = idx == selectedLineRange.last
                    val inRange = idx in selectedLineRange
                    val border = when {
                        isStart || isEnd -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                        else -> null
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isStart || isEnd -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                            inRange -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = border,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isExporting) {
                                val (nextRange, nextAwait) = LyricClipSelection.onLineTap(
                                    currentRange = selectedLineRange,
                                    awaitingEnd = awaitingEndTap,
                                    tappedIndex = idx,
                                    lineCount = syncedLines.size
                                )
                                selectedLineRange = nextRange
                                awaitingEndTap = nextAwait
                                val (s, e) = LyricClipSelection.toTimeRangeMs(syncedLines, nextRange, totalMs)
                                sliderRange = s.toFloat()..e.toFloat()
                                previewOutro = false
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = TimeUtils.formatDuration(line.timestampMs),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isStart || isEnd) FontWeight.Bold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (inRange) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Format + Theme chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = aspect == LyricVideoAspect.STORY_9_16,
                onClick = { aspect = LyricVideoAspect.STORY_9_16 },
                enabled = !isExporting,
                label = { Text(stringResource(R.string.lyric_video_aspect_story)) },
                modifier = Modifier.testTag("lyric_video_aspect_9_16")
            )
            FilterChip(
                selected = aspect == LyricVideoAspect.SQUARE_1_1,
                onClick = { aspect = LyricVideoAspect.SQUARE_1_1 },
                enabled = !isExporting,
                label = { Text(stringResource(R.string.lyric_video_aspect_square)) },
                modifier = Modifier.testTag("lyric_video_aspect_1_1")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = theme == LyricVideoTheme.GRADIENT,
                onClick = { theme = LyricVideoTheme.GRADIENT },
                enabled = !isExporting,
                label = { Text(stringResource(R.string.lyric_video_theme_gradient)) },
                modifier = Modifier.testTag("lyric_video_theme_gradient")
            )
            FilterChip(
                selected = theme == LyricVideoTheme.DARK,
                onClick = { theme = LyricVideoTheme.DARK },
                enabled = !isExporting,
                label = { Text(stringResource(R.string.lyric_video_theme_dark)) },
                modifier = Modifier.testTag("lyric_video_theme_dark")
            )
            FilterChip(
                selected = theme == LyricVideoTheme.LIGHT,
                onClick = { theme = LyricVideoTheme.LIGHT },
                enabled = !isExporting,
                label = { Text(stringResource(R.string.lyric_video_theme_light)) },
                modifier = Modifier.testTag("lyric_video_theme_light")
            )
        }

        if (isExporting) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.lyric_video_rendering),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(exportProgress * 100).toInt().coerceIn(0, 100)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { exportProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                OutlinedButton(
                    onClick = { exportJob?.cancel() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("lyric_video_cancel_button")
                ) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { startExport(saveToGallery = true, shareAfter = false) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("lyric_video_save_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.lyric_video_save))
                }
                Button(
                    onClick = { startExport(saveToGallery = false, shareAfter = true) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("lyric_video_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.lyric_video_share))
                }
            }
        }
    }
}
