package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings
import com.yasinjahantigh.logarhythm.desktop.lyrics.DesktopLyricsState
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsInstrumentalDetector
import kotlin.math.abs

@Composable
fun AmbientKaraokeStage(
    container: DesktopAppContainer,
    artworkUri: String?,
    title: String,
    artist: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    ambientColor: androidx.compose.ui.graphics.Color,
    lyricsState: DesktopLyricsState,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    strings: DesktopStrings,
) {
    val lyr = lyricsState.lyrics

    Column(
        modifier = Modifier.fillMaxSize().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 1100.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp)
        ) {
            Column(
                modifier = Modifier.weight(0.7f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DesktopArtwork(
                    container = container,
                    uriOrPath = artworkUri,
                    contentDescription = title,
                    modifier = Modifier.size(290.dp).shadow(28.dp, MaterialTheme.shapes.large, ambientColor = ambientColor),
                    shape = MaterialTheme.shapes.large,
                    iconSize = 72.dp
                )
                Spacer(Modifier.height(18.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center, maxLines = 2)
                if (artist.isNotBlank()) {
                    Text(artist, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center, maxLines = 1)
                }
            }

            Box(modifier = Modifier.weight(1.25f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                if (lyr != null && lyr.isSynced && lyr.lines.isNotEmpty()) {
                    val effectivePos = positionMs + lyr.offsetMs
                    val activeIdx by remember(effectivePos, lyr.lines) {
                        derivedStateOf {
                            var found = -1
                            for (i in lyr.lines.indices) {
                                if (lyr.lines[i].timestampMs <= effectivePos) found = i else break
                            }
                            found
                        }
                    }
                    val listState = rememberLazyListState()
                    LaunchedEffect(activeIdx) {
                        if (activeIdx >= 0) {
                            val vpH = listState.layoutInfo.viewportSize.height
                            runCatching { listState.animateScrollToItem(activeIdx, scrollOffset = if (vpH > 0) -(vpH / 3) else -140) }
                        }
                    }
                    val activeGap = LyricsInstrumentalDetector.findActiveGap(
                        lines = lyr.lines,
                        activeIndex = activeIdx,
                        effectivePosMs = effectivePos,
                        trackDurationMs = durationMs.coerceAtLeast(1L)
                    )
                    androidx.compose.foundation.lazy.LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 120.dp, horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxSize().verticalFadeMask()
                    ) {
                        item(key = "amb_intro_break") {
                            InstrumentalBreakSlot(
                                visible = activeGap?.slotIndex == -1,
                                progress = activeGap?.progress ?: 0f,
                                contentDescription = strings.lyricsInstrumental
                            )
                        }
                        itemsIndexed(lyr.lines, key = { i, ln -> "amb_${i}_${ln.timestampMs}" }) { idx, line ->
                            val isActive = idx == activeIdx
                            val dist = if (activeIdx < 0) 2 else abs(idx - activeIdx)
                            val alpha by animateFloatAsState(
                                targetValue = when {
                                    isActive -> 1f
                                    dist == 1 -> 0.52f
                                    else -> 0.24f
                                },
                                animationSpec = tween(320)
                            )
                            val scale by animateFloatAsState(
                                targetValue = if (isActive) 1.08f else 0.94f,
                                animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 260f)
                            )
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = line.text.ifBlank { "♪" },
                                    fontSize = if (isActive) 34.sp else 23.sp,
                                    lineHeight = if (isActive) 46.sp else 34.sp,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                            this.alpha = alpha
                                        }
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { onSeek((line.timestampMs - lyr.offsetMs).coerceAtLeast(0L)) }
                                        .padding(vertical = 6.dp)
                                )
                                InstrumentalBreakSlot(
                                    visible = activeGap?.slotIndex == idx,
                                    progress = activeGap?.progress ?: 0f,
                                    contentDescription = strings.lyricsInstrumental
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = lyr?.plainText?.takeIf { it.isNotBlank() } ?: strings.lyricsNotFound,
                        fontSize = 24.sp,
                        lineHeight = 40.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.verticalFadeMask().verticalScroll(rememberScrollState()).padding(24.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Filled.SkipPrevious, null, tint = Color.White)
            }
            FilledIconButton(onClick = onTogglePlayPause) {
                Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Filled.SkipNext, null, tint = Color.White)
            }
            DesktopSlimSlider(
                value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { onSeek((it * durationMs).toLong()) },
                modifier = Modifier.weight(1f)
            )
            Text(
                "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

internal fun Modifier.verticalFadeMask(): Modifier =
    this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.07f to Color.Black,
                    0.90f to Color.Black,
                    1.0f to Color.Transparent
                ),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
            )
        }

@Composable
internal fun InstrumentalBreakSlot(
    visible: Boolean,
    progress: Float,
    contentDescription: String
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 14.dp)
                .testTag("desktop_lyrics_instrumental_indicator"),
            contentAlignment = Alignment.Center
        ) {
            val primary = MaterialTheme.colorScheme.primary
            val infinite = rememberInfiniteTransition(label = "desktop_instrumental_interlude")
            val noteFloat by infinite.animateFloat(
                initialValue = -3f,
                targetValue = 3f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "desktop_note_float"
            )
            val noteScale by infinite.animateFloat(
                initialValue = 0.94f,
                targetValue = 1.09f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "desktop_note_scale"
            )
            val dotPhase by infinite.animateFloat(
                initialValue = 0f,
                targetValue = (2.0 * kotlin.math.PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1500, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "desktop_dot_phase"
            )
            Surface(
                shape = CircleShape,
                color = primary.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = contentDescription,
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
                                        scaleX = dotScale
                                        scaleY = dotScale
                                        alpha = dotAlpha
                                    }
                                    .clip(CircleShape)
                                    .background(primary)
                            )
                        }
                    }
                }
            }
        }
    }
}
