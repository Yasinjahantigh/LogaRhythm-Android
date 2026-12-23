package com.yasinjahantigh.logarhythm.feature.wrapped

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrapped
import com.yasinjahantigh.logarhythm.domain.wrapped.JalaliDate
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedNarrative
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedReport
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedTrackStat
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

enum class WrappedChapter {
    OPENING,
    FIRST_TRACK,
    TOTAL_MINUTES,
    SEASONS,
    CLOCK,
    TOP_ARTIST_GUESS,
    TOP_ARTISTS,
    TOP_SONG_VINYL,
    TOP_SONGS,
    TOP_ALBUM,
    HABITS,
    MUSICAL_ACTS,
    PERSONALITY,
    SUMMARY_POSTER
}

// ───────────────────────────── Shared primitives ─────────────────────────────

@Composable
private fun rememberReveal(
    active: Boolean,
    reducedMotion: Boolean,
    durationMs: Int = 900,
    delayMs: Int = 0
): Animatable<Float, AnimationVector1D> {
    val a = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(active, reducedMotion) {
        if (!active) return@LaunchedEffect
        if (reducedMotion) {
            a.snapTo(1f)
            return@LaunchedEffect
        }
        a.snapTo(0f)
        if (delayMs > 0) delay(delayMs.toLong())
        a.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
    }
    return a
}

@Composable
private fun PersepolisFrame(
    spec: Nowruz.Spec,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(spec.bg)
    ) {
        // Subtle ambient architectural glow
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(spec.accent.copy(alpha = if (spec.isLight) 0.08f else 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.48f),
                    radius = size.minDimension * 0.85f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.48f),
                radius = size.minDimension * 0.85f
            )
        }
        content()
    }
}

@Composable
private fun ChapterHeader(
    kicker: String,
    indexText: String,
    spec: Nowruz.Spec,
    isPersian: Boolean,
    accented: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = kicker,
            fontFamily = Nowruz.body(isPersian),
            fontSize = 12.sp,
            fontWeight = if (accented) FontWeight.SemiBold else FontWeight.Medium,
            color = if (accented) spec.accent2 else spec.muted
        )
        Text(
            text = indexText,
            fontFamily = Nowruz.body(isPersian),
            fontSize = 12.sp,
            color = spec.muted
        )
    }
}

@Composable
private fun FramedArtwork(
    uri: String?,
    spec: Nowruz.Spec,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    Box(
        modifier = modifier
            .border(1.dp, spec.line, shape)
            .padding(6.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF2D261C), Color(0xFF161410), Color(0xFF24303F))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.MusicNote,
            contentDescription = null,
            tint = spec.accent.copy(alpha = 0.72f),
            modifier = Modifier.size(34.dp)
        )
        if (!uri.isNullOrBlank()) {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun lh(size: TextUnit): TextUnit = (size.value * 1.18f).sp

private fun fmtYear(year: Int, isPersian: Boolean): String =
    formatWrappedNumber(year, isPersian).replace("٬", "").replace(",", "")

private fun fmtIndex(pos: Int, total: Int, isPersian: Boolean): String {
    val a = formatWrappedNumber(pos, isPersian).let { if (pos < 10) (if (isPersian) "۰$it" else "0$it") else it }
    val b = formatWrappedNumber(total, isPersian).let { if (total < 10) (if (isPersian) "۰$it" else "0$it") else it }
    return "$a / $b"
}

// ───────────────────────────── 1 · Opening ─────────────────────────────

@Composable
fun WrappedOpeningChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.OPENING)
    val wave = rememberReveal(active, reducedMotion, durationMs = 1500, delayMs = 150)
    val textIn = rememberReveal(active, reducedMotion, durationMs = 800, delayMs = 200)

    PersepolisFrame(spec) {
        MerlonHairlineBorder(color = spec.accent, topYDp = 88f, bottomInsetDp = 86f)
        PersepolisLotusLayer(
            color = spec.accent,
            reducedMotion = reducedMotion,
            radiusFraction = 0.34f,
            verticalBias = 0.56f
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 112.dp, start = 26.dp, end = 26.dp, bottom = 98.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = fmtYear(report.year, isPersian),
                fontFamily = Nowruz.display(isPersian),
                fontSize = 96.sp,
                fontWeight = FontWeight.Light,
                lineHeight = lh(96.sp),
                color = spec.fg,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    alpha = textIn.value
                    translationY = (1f - textIn.value) * 18f
                }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = narrative.openingLead,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 12.sp,
                color = spec.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = textIn.value }
            )

            Spacer(Modifier.weight(1f))

            // Hairline LogaRhythm waveform slicing gently across the lotus center
            Canvas(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .height(82.dp)
            ) {
                val full = buildLogaRhythmWaveformPath(size.width * 0.96f, size.height)
                val measure = PathMeasure().apply { setPath(full, false) }
                val seg = Path()
                measure.getSegment(0f, measure.length * wave.value, seg, true)
                translate(left = size.width * 0.02f) {
                    drawLine(
                        color = spec.accent.copy(alpha = 0.25f),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 1.2f
                    )
                    drawPath(
                        path = seg,
                        color = spec.accent,
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Verified Saadi Shirazi couplet + attribution beneath
            Text(
                text = narrative.openingPoem,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 28.sp,
                color = spec.fg.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = textIn.value
                    translationY = (1f - textIn.value) * 14f
                }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = narrative.openingPoet,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = spec.accent,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = textIn.value }
            )
            Spacer(Modifier.height(10.dp))
            if (report.isInProgress) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = spec.chip,
                    border = BorderStroke(1.dp, spec.line)
                ) {
                    Text(
                        text = stringResource(R.string.wrapped_so_far),
                        fontFamily = Nowruz.body(isPersian),
                        fontSize = 11.sp,
                        color = spec.accent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

// ───────────────────────────── 2 · First Track of the Year ─────────────────────────────

@Composable
fun WrappedFirstTrackChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.FIRST_TRACK)
    val track = report.firstTrackOfYear ?: return
    val enter = rememberReveal(active, reducedMotion, durationMs = 750)

    val dateLabel = remember(report.firstTrackTimestamp, report.calendar, isPersian) {
        val ts = report.firstTrackTimestamp ?: return@remember null
        val dt = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())
        val (month, day) = if (report.calendar == WrappedCalendar.JALALI) {
            val j = JalaliDate.toJalali(dt.toLocalDate())
            j.month to j.day
        } else {
            dt.monthValue to dt.dayOfMonth
        }
        val mName = JalaliDate.monthName(month, report.calendar, isPersian)
        val hh = formatWrappedHour(dt.hour, isPersian).take(2)
        val mm = String.format(java.util.Locale.US, "%02d", dt.minute).let { s ->
            if (isPersian) s.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("") else s
        }
        if (isPersian) "${formatWrappedNumber(day, true)} $mName · ساعت $hh:$mm"
        else "$mName $day · $hh:$mm"
    }

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 24.dp, end = 24.dp, bottom = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChapterHeader(stringResource(R.string.wrapped_first_track_kicker), pageIndexText, spec, isPersian)
            Spacer(Modifier.height(22.dp))
            if (dateLabel != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = spec.chip,
                    border = BorderStroke(1.dp, spec.line),
                    modifier = Modifier.graphicsLayer { alpha = enter.value }
                ) {
                    Text(
                        text = dateLabel,
                        fontFamily = Nowruz.body(isPersian),
                        fontSize = 12.sp,
                        color = spec.accent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            FramedArtwork(
                uri = track.artworkUri,
                spec = spec,
                modifier = Modifier
                    .size(210.dp)
                    .graphicsLayer {
                        val s = 0.92f + 0.08f * enter.value
                        scaleX = s; scaleY = s
                        alpha = enter.value
                    }
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = track.title.ifBlank { "—" },
                fontFamily = Nowruz.display(isPersian),
                fontSize = 30.sp,
                fontWeight = FontWeight.Medium,
                color = spec.fg,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = enter.value }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = track.artist,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 14.sp,
                color = spec.muted,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = narrative.firstTrackCaption,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 13.sp,
                lineHeight = 22.sp,
                color = spec.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .graphicsLayer { alpha = enter.value }
            )
        }
    }
}

// ───────────────────────────── 3 · Total Minutes (Travertine Daylight) ─────────────────────────────

@Composable
fun WrappedTotalMinutesChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    community: CommunityWrapped?,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.TOTAL_MINUTES)
    val counter = rememberReveal(active, reducedMotion, durationMs = 1500)
    val shown = (report.totalMinutes * counter.value).toLong()
    val days = report.totalMinutes / 1440L
    val hours = (report.totalMinutes % 1440L) / 60L
    val pct = community?.takeIf { it.listeners >= 25 }?.percentiles?.percentileFor(report.totalMinutes)

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 24.dp, end = 24.dp, bottom = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChapterHeader(stringResource(R.string.wrapped_minutes_kicker), pageIndexText, spec, isPersian, accented = true)
            Spacer(Modifier.weight(1f))
            Text(
                text = formatWrappedNumber(shown, isPersian),
                fontFamily = Nowruz.display(isPersian),
                fontSize = 78.sp,
                fontWeight = FontWeight.Light,
                lineHeight = lh(78.sp),
                color = spec.fg,
                maxLines = 1
            )
            Text(
                text = stringResource(R.string.wrapped_minutes_unit),
                fontFamily = Nowruz.body(isPersian),
                fontSize = 18.sp,
                fontWeight = FontWeight.Light,
                color = spec.accent2
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = narrative.minutesScaleLine,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 13.sp,
                lineHeight = 22.sp,
                color = spec.muted,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))
            CuneiformDiamondDivider(lineColor = spec.line, accentColor = spec.accent)
            Spacer(Modifier.height(20.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                StatCell(formatWrappedNumber(days, isPersian), stringResource(R.string.wrapped_unit_days), spec, isPersian, Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(44.dp).background(spec.line))
                StatCell(formatWrappedNumber(hours, isPersian), stringResource(R.string.wrapped_unit_hours), spec, isPersian, Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(44.dp).background(spec.line))
                StatCell(formatWrappedNumber(report.plays, isPersian), stringResource(R.string.wrapped_unit_plays), spec, isPersian, Modifier.weight(1f))
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "${stringResource(R.string.wrapped_unique_tracks, formatWrappedNumber(report.distinctTracks, isPersian))} · ${stringResource(R.string.wrapped_unique_artists, formatWrappedNumber(report.distinctArtists, isPersian))}",
                fontFamily = Nowruz.body(isPersian),
                fontSize = 12.sp,
                color = spec.muted
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = narrative.minutesDiversityLine,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 12.sp,
                color = spec.fg.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(1f))
            if (pct != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = spec.chip,
                    border = BorderStroke(1.dp, spec.line)
                ) {
                    Text(
                        text = stringResource(R.string.wrapped_percentile_badge, formatWrappedNumber(pct, isPersian)),
                        fontFamily = Nowruz.body(isPersian),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = spec.accent2,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, spec: Nowruz.Spec, isPersian: Boolean, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontFamily = Nowruz.display(isPersian), fontSize = 26.sp, fontWeight = FontWeight.Light, color = spec.fg, maxLines = 1)
        Text(label, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted)
    }
}

// ───────────────────────────── 4 · Seasons & Anthems ─────────────────────────────

@Composable
fun WrappedSeasonsChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.SEASONS)
    val grow = rememberReveal(active, reducedMotion, durationMs = 1200)
    val maxVal = (report.monthlyMinutes.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val peakName = JalaliDate.monthName(report.peakMonth, report.calendar, isPersian)
    val isJalali = report.calendar == WrappedCalendar.JALALI

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 22.dp, end = 22.dp, bottom = 92.dp)
        ) {
            ChapterHeader(stringResource(R.string.wrapped_months_kicker), pageIndexText, spec, isPersian)
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.wrapped_months_peak, peakName),
                fontFamily = Nowruz.display(isPersian),
                fontSize = 28.sp,
                fontWeight = FontWeight.Light,
                color = spec.fg
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = narrative.seasonStoryLine,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 12.sp,
                lineHeight = 20.sp,
                color = spec.muted
            )

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                report.monthlyMinutes.forEachIndexed { idx, mins ->
                    val isPeak = (idx + 1) == report.peakMonth && mins > 0L
                    val frac = (mins.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f)
                    val t = ((grow.value * 1.4f) - idx * 0.04f).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (isPeak) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .graphicsLayer { alpha = t }
                                    .clip(CircleShape)
                                    .background(spec.accent)
                            )
                            Spacer(Modifier.height(5.dp))
                        }
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .fillMaxHeight(frac * t * 0.80f)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isPeak) spec.accent else spec.accent2.copy(alpha = 0.45f))
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = JalaliDate.monthName(idx + 1, report.calendar, isPersian).take(3),
                            fontFamily = Nowruz.body(isPersian),
                            fontSize = 10.sp,
                            fontWeight = if (isPeak) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isPeak) spec.accent else spec.muted,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(spec.line))
            Spacer(Modifier.height(10.dp))

            // 4-Season Anthem 2x2 grid
            val seasonLabels = if (isJalali) {
                listOf(
                    stringResource(R.string.wrapped_seasons_anthem_spring),
                    stringResource(R.string.wrapped_seasons_anthem_summer),
                    stringResource(R.string.wrapped_seasons_anthem_autumn),
                    stringResource(R.string.wrapped_seasons_anthem_winter)
                )
            } else {
                (1..4).map { stringResource(R.string.wrapped_seasons_anthem_q, formatWrappedNumber(it, isPersian)) }
            }
            val peakSeason = (report.peakMonth - 1) / 3
            val seasons = report.seasonTopTracks
            if (seasons.any { it != null }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0..1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            for (col in 0..1) {
                                val sIdx = row * 2 + col
                                val tr = seasons.getOrNull(sIdx)
                                val isPeakSeason = sIdx == peakSeason && tr != null
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = spec.chip,
                                    border = BorderStroke(1.dp, if (isPeakSeason) spec.accent.copy(alpha = 0.65f) else spec.line),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Text(
                                            text = seasonLabels[sIdx],
                                            fontFamily = Nowruz.body(isPersian),
                                            fontSize = 11.sp,
                                            color = if (isPeakSeason) spec.accent else spec.muted
                                        )
                                        Text(
                                            text = tr?.title ?: "—",
                                            fontFamily = Nowruz.body(isPersian),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = spec.fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────────── 5 · Clock & Weekday Astrolabe ─────────────────────────────

@Composable
fun WrappedClockChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.CLOCK)
    val sweep = rememberReveal(active, reducedMotion, durationMs = 1300)
    val maxH = (report.hourHistogram.maxOrNull() ?: 1).coerceAtLeast(1)
    val values = report.hourHistogram.map { it.toFloat() / maxH }
    val dayLetters = if (report.calendar == WrappedCalendar.JALALI) {
        if (isPersian) listOf("ش", "ی", "د", "س", "چ", "پ", "ج") else listOf("S", "S", "M", "T", "W", "T", "F")
    } else {
        if (isPersian) listOf("د", "س", "چ", "پ", "ج", "ش", "ی") else listOf("M", "T", "W", "T", "F", "S", "S")
    }
    val maxW = (report.weekdayMinutes.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val peakDow = report.weekdayMinutes.indices.maxByOrNull { report.weekdayMinutes[it] } ?: 0

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 22.dp, end = 22.dp, bottom = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChapterHeader(stringResource(R.string.wrapped_clock_kicker), pageIndexText, spec, isPersian)
            Spacer(Modifier.weight(1f))
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(252.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawMinimalAstrolabe(
                        center = center,
                        innerR = size.minDimension * 0.28f,
                        maxRayLen = size.minDimension * 0.16f,
                        values = values,
                        peakIndex = report.peakHour,
                        accentColor = spec.accent,
                        secondaryColor = spec.accent2,
                        lineColor = spec.line,
                        progress = sweep.value
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatWrappedHour(report.peakHour, isPersian),
                        fontFamily = Nowruz.display(isPersian),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Light,
                        color = spec.fg,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(R.string.wrapped_clock_peak_label),
                        fontFamily = Nowruz.body(isPersian),
                        fontSize = 11.sp,
                        color = spec.accent
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = narrative.clockTimeBandLine,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 13.sp,
                lineHeight = 22.sp,
                color = spec.muted,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(1f))

            // 7-day hairline mini-bar card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = spec.chip,
                border = BorderStroke(1.dp, spec.line),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.wrapped_weekday_peak_label), fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted)
                        Text(narrative.weekdayInsight, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        report.weekdayMinutes.forEachIndexed { idx, mins ->
                            val isPeak = idx == peakDow && mins > 0L
                            val frac = (mins.toFloat() / maxW.toFloat()).coerceIn(0.18f, 1f)
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom, modifier = Modifier.fillMaxHeight()) {
                                Box(
                                    modifier = Modifier
                                        .width(8.dp)
                                        .fillMaxHeight(frac * 0.65f)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (isPeak) spec.accent else spec.line)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    dayLetters.getOrElse(idx) { "" },
                                    fontFamily = Nowruz.body(isPersian),
                                    fontSize = 11.sp,
                                    color = if (isPeak) spec.accent else spec.muted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────────── 6 · Top 5 Artists (Travertine Daylight) ─────────────────────────────

@Composable
fun WrappedTopArtistsChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.TOP_ARTISTS)
    val prog = rememberReveal(active, reducedMotion, durationMs = 1100)
    val maxMs = (report.topArtists.maxOfOrNull { it.listenedMs } ?: 1L).coerceAtLeast(1L)

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 24.dp, end = 24.dp, bottom = 92.dp)
        ) {
            ChapterHeader(stringResource(R.string.wrapped_top_artists_title), pageIndexText, spec, isPersian, accented = true)
            Spacer(Modifier.height(14.dp))
            Text(
                text = narrative.artistLoyaltyLine,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 14.sp,
                lineHeight = 23.sp,
                color = spec.fg
            )
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                report.topArtists.take(5).forEachIndexed { idx, ar ->
                    val sharePct = if (report.totalListenMs > 0L) ((ar.listenedMs.toDouble() / report.totalListenMs) * 100.0).toInt() else 0
                    val p = ((prog.value * 1.5f) - idx * 0.12f).coerceIn(0f, 1f)
                    val first = idx == 0
                    Column(modifier = Modifier.graphicsLayer { alpha = p }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = (if (isPersian) "۰" else "0") + formatWrappedNumber(idx + 1, isPersian),
                                    fontFamily = Nowruz.display(isPersian),
                                    fontSize = 12.sp,
                                    fontWeight = if (first) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (first) spec.accent2 else spec.muted,
                                    modifier = Modifier.width(30.dp)
                                )
                                Text(
                                    text = ar.artist,
                                    fontFamily = Nowruz.body(isPersian),
                                    fontSize = if (first) 16.sp else 14.sp,
                                    fontWeight = if (first) FontWeight.SemiBold else FontWeight.Normal,
                                    color = spec.fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${formatWrappedNumber(ar.listenedMinutes, isPersian)} · ${formatWrappedNumber(sharePct, isPersian)}٪",
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 12.sp,
                                color = spec.muted
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(spec.line)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((ar.listenedMs.toFloat() / maxMs).coerceIn(0.08f, 1f) * p)
                                    .fillMaxHeight()
                                    .background(if (first) spec.accent2 else spec.accent.copy(alpha = 0.72f))
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

// ───────────────────────────── 7 · Interactive Guess → Top Artist Reveal ─────────────────────────────

@Composable
fun WrappedTopArtistGuessChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean,
    revealed: Boolean,
    onReveal: (guessedRight: Boolean?) -> Unit,
    guessedRight: Boolean?
) {
    val spec = Nowruz.specFor(WrappedChapter.TOP_ARTIST_GUESS)
    val top = report.topArtists.firstOrNull() ?: return
    val options = remember(report.topArtists) {
        report.topArtists.take(3).sortedBy { abs(it.artist.hashCode()) }
    }
    val canGuess = options.size >= 3
    val sharePct = if (report.totalListenMs > 0L) ((top.listenedMs.toDouble() / report.totalListenMs) * 100.0).toInt() else 0

    // Auto-reveal if user has fewer than 3 artists
    LaunchedEffect(active, canGuess) {
        if (active && !canGuess && !revealed) {
            onReveal(null)
        }
    }

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 24.dp, end = 24.dp, bottom = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChapterHeader(stringResource(R.string.wrapped_top_artist_of, fmtYear(report.year, isPersian)), pageIndexText, spec, isPersian)
            Spacer(Modifier.weight(1f))

            AnimatedContent(
                targetState = revealed || !canGuess,
                transitionSpec = { fadeIn(tween(380)) togetherWith fadeOut(tween(240)) },
                label = "guess_reveal"
            ) { isShown ->
                if (!isShown) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = spec.chip,
                            border = BorderStroke(1.dp, spec.line)
                        ) {
                            Text(
                                text = stringResource(R.string.wrapped_guess_kicker),
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 12.sp,
                                color = spec.accent,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.wrapped_guess_title),
                            fontFamily = Nowruz.display(isPersian),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Light,
                            color = spec.fg,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        options.forEachIndexed { idx, ar ->
                            Surface(
                                onClick = { onReveal(ar.artist == top.artist) },
                                shape = RoundedCornerShape(16.dp),
                                color = spec.chip,
                                border = BorderStroke(1.dp, spec.line),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = ar.artist,
                                        fontFamily = Nowruz.body(isPersian),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = spec.fg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = (if (isPersian) "۰" else "0") + formatWrappedNumber(idx + 1, isPersian),
                                        fontFamily = Nowruz.body(isPersian),
                                        fontSize = 12.sp,
                                        color = spec.muted
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.wrapped_guess_skip),
                            fontFamily = Nowruz.body(isPersian),
                            fontSize = 12.sp,
                            color = spec.muted,
                            modifier = Modifier
                                .clickable { onReveal(null) }
                                .padding(8.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val badgeText = when (guessedRight) {
                            true -> stringResource(R.string.wrapped_guess_right)
                            false -> stringResource(R.string.wrapped_guess_close)
                            null -> stringResource(R.string.wrapped_top_artist_of, fmtYear(report.year, isPersian))
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = spec.chip,
                            border = BorderStroke(1.dp, spec.accent.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = badgeText,
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 12.sp,
                                color = spec.accent,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                            )
                        }
                        Spacer(Modifier.height(22.dp))
                        FramedArtwork(
                            uri = top.artworkUri,
                            spec = spec,
                            modifier = Modifier.size(196.dp)
                        )
                        Spacer(Modifier.height(22.dp))
                        Text(
                            text = top.artist,
                            fontFamily = Nowruz.display(isPersian),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Medium,
                            color = spec.fg,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = narrative.artistLoyaltyLine,
                            fontFamily = Nowruz.body(isPersian),
                            fontSize = 13.sp,
                            lineHeight = 22.sp,
                            color = spec.accent,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "${formatWrappedNumber(top.listenedMinutes, isPersian)} ${stringResource(R.string.wrapped_minutes_unit)} · ${formatWrappedNumber(top.plays, isPersian)} ${stringResource(R.string.wrapped_unit_plays)} · ${formatWrappedNumber(sharePct, isPersian)}٪",
                            fontFamily = Nowruz.body(isPersian),
                            fontSize = 12.sp,
                            color = spec.muted
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))
        }
    }
}

// ───────────────────────────── 8 · Spinning Vinyl + Obsession Day ─────────────────────────────

@Composable
fun WrappedTopSongVinylChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    isMuted: Boolean,
    @Suppress("UNUSED_PARAMETER") active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.TOP_SONG_VINYL)
    val track = report.topTracks.firstOrNull() ?: return
    val spin = if (reducedMotion || isMuted) 0f else {
        val inf = rememberInfiniteTransition(label = "vinyl_spin")
        val v by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(18_000, easing = LinearEasing)), label = "deg")
        v
    }
    val obsession = report.topTrackObsessionDay

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 24.dp, end = 24.dp, bottom = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChapterHeader(stringResource(R.string.wrapped_top_song_kicker), pageIndexText, spec, isPersian)
            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(246.dp)
                    .graphicsLayer { rotationZ = spin },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(Color(0xFF171614), radius = size.minDimension / 2f)
                    for (i in 1..10) {
                        drawCircle(
                            Color.White.copy(alpha = 0.045f),
                            radius = size.minDimension * (0.24f + i * 0.024f),
                            style = Stroke(width = 1.2f)
                        )
                    }
                    drawArc(
                        color = Color.White.copy(alpha = 0.07f),
                        startAngle = -35f,
                        sweepAngle = 42f,
                        useCenter = true,
                        topLeft = Offset.Zero,
                        size = size
                    )
                }
                Box(
                    modifier = Modifier
                        .size(102.dp)
                        .clip(CircleShape)
                        .border(1.dp, spec.accent.copy(alpha = 0.8f), CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF2D261C), Color(0xFF141311)))),
                    contentAlignment = Alignment.Center
                ) {
                    if (!track.artworkUri.isNullOrBlank()) {
                        AsyncImage(
                            model = track.artworkUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(spec.bg)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    )
                }
            }

            Spacer(Modifier.height(26.dp))
            Text(
                text = track.title.ifBlank { "—" },
                fontFamily = Nowruz.display(isPersian),
                fontSize = 30.sp,
                fontWeight = FontWeight.Medium,
                color = spec.fg,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = track.artist,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 14.sp,
                color = spec.muted
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = narrative.topSongStoryLine,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 12.sp,
                lineHeight = 20.sp,
                color = spec.muted,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(1f))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = spec.chip,
                    border = BorderStroke(1.dp, spec.line),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(formatWrappedNumber(track.plays, isPersian), fontFamily = Nowruz.display(isPersian), fontSize = 20.sp, fontWeight = FontWeight.Light, color = spec.accent)
                        Text(stringResource(R.string.wrapped_unit_plays), fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted)
                    }
                }
                if (obsession != null) {
                    val mName = JalaliDate.monthName(obsession.month, report.calendar, isPersian)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = spec.chip,
                        border = BorderStroke(1.dp, spec.line),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${formatWrappedNumber(obsession.plays, isPersian)}×", fontFamily = Nowruz.display(isPersian), fontSize = 20.sp, fontWeight = FontWeight.Light, color = spec.fg)
                            Text(
                                stringResource(R.string.wrapped_obsession_label, "${formatWrappedNumber(obsession.day, isPersian)} $mName"),
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 11.sp,
                                color = spec.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────────── 9 · Clickable Top 5 Songs ─────────────────────────────

@Composable
fun WrappedTopSongsChapter(
    report: WrappedReport,
    pageIndexText: String,
    activeTrackTitle: String?,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean,
    onPreviewTrack: (WrappedTrackStat) -> Unit
) {
    val spec = Nowruz.specFor(WrappedChapter.TOP_SONGS)
    val listIn = rememberReveal(active, reducedMotion, durationMs = 1000)

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 22.dp, end = 22.dp, bottom = 92.dp)
        ) {
            ChapterHeader(stringResource(R.string.wrapped_top_songs_title), pageIndexText, spec, isPersian)
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.wrapped_top_songs_hint),
                fontFamily = Nowruz.body(isPersian),
                fontSize = 12.sp,
                color = spec.muted
            )
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                report.topTracks.take(5).forEachIndexed { idx, tr ->
                    val p = ((listIn.value * 1.45f) - idx * 0.12f).coerceIn(0f, 1f)
                    val isSelected = activeTrackTitle == tr.title
                    Surface(
                        onClick = { onPreviewTrack(tr) },
                        shape = RoundedCornerShape(14.dp),
                        color = spec.chip,
                        border = BorderStroke(1.dp, if (isSelected) spec.accent else spec.line),
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = p; translationY = (1f - p) * 16f }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = (if (isPersian) "۰" else "0") + formatWrappedNumber(idx + 1, isPersian),
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 12.sp,
                                fontWeight = if (idx == 0 || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (idx == 0 || isSelected) spec.accent else spec.muted,
                                modifier = Modifier.width(26.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(spec.line),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = spec.accent, modifier = Modifier.size(16.dp))
                                if (!tr.artworkUri.isNullOrBlank()) {
                                    AsyncImage(model = tr.artworkUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr.title, fontFamily = Nowruz.body(isPersian), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = spec.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(tr.artist, fontFamily = Nowruz.body(isPersian), fontSize = 12.sp, color = spec.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                text = "${formatWrappedNumber(tr.plays, isPersian)}×",
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 12.sp,
                                color = if (isSelected) spec.accent else spec.muted
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

// ───────────────────────────── 10 · Top Album (Travertine Daylight) ─────────────────────────────

@Composable
fun WrappedTopAlbumChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.TOP_ALBUM)
    val album = report.topAlbum ?: return
    val enter = rememberReveal(active, reducedMotion, durationMs = 800)
    val compPct = (report.topAlbumCompletionRate * 100f).toInt().coerceIn(0, 100)

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 24.dp, end = 24.dp, bottom = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChapterHeader(stringResource(R.string.wrapped_album_kicker), pageIndexText, spec, isPersian, accented = true)
            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(width = 240.dp, height = 200.dp)
                    .graphicsLayer { alpha = enter.value },
                contentAlignment = Alignment.Center
            ) {
                // Peeking matte disc
                Box(
                    modifier = Modifier
                        .offset(x = (if (isPersian) (-34).dp else 34.dp))
                        .size(174.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF282622), Color(0xFF141311))))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                )
                // Album sleeve
                Box(
                    modifier = Modifier
                        .offset(x = (if (isPersian) 18.dp else (-18).dp))
                        .size(188.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF2D261C), Color(0xFF161410), Color(0xFF24303F))))
                        .border(1.dp, spec.line, RoundedCornerShape(14.dp))
                        .padding(16.dp)
                ) {
                    if (!album.artworkUri.isNullOrBlank()) {
                        AsyncImage(model = album.artworkUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.wrapped_album_kicker), fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = Nowruz.Gold.copy(alpha = 0.8f))
                            Column {
                                Text(album.album, fontFamily = Nowruz.body(isPersian), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Nowruz.Travertine, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(album.artist, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = Nowruz.Travertine.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = album.album,
                fontFamily = Nowruz.display(isPersian),
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                color = spec.fg,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(album.artist, fontFamily = Nowruz.body(isPersian), fontSize = 13.sp, color = spec.muted)
            Spacer(Modifier.height(10.dp))
            Text(
                text = narrative.albumStoryLine,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 13.sp,
                lineHeight = 22.sp,
                color = spec.muted,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(1f))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(shape = RoundedCornerShape(14.dp), color = spec.chip, border = BorderStroke(1.dp, spec.line), modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${formatWrappedNumber(compPct, isPersian)}٪", fontFamily = Nowruz.display(isPersian), fontSize = 24.sp, fontWeight = FontWeight.Light, color = spec.accent2)
                        Text(stringResource(R.string.wrapped_album_completion), fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted)
                    }
                }
                Surface(shape = RoundedCornerShape(14.dp), color = spec.chip, border = BorderStroke(1.dp, spec.line), modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(formatWrappedNumber(album.listenedMs / 60_000L, isPersian), fontFamily = Nowruz.display(isPersian), fontSize = 24.sp, fontWeight = FontWeight.Light, color = spec.fg)
                        Text(stringResource(R.string.wrapped_minutes_unit), fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted)
                    }
                }
            }
        }
    }
}

// ───────────────────────────── 11 · Habits & 52-Week Heatmap ─────────────────────────────

@Composable
fun WrappedHabitsChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.HABITS)
    val fill = rememberReveal(active, reducedMotion, durationMs = 1200)
    val maxDay = (report.dailyHeatMinutes.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val bd = report.biggestDay

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 22.dp, end = 22.dp, bottom = 92.dp)
        ) {
            ChapterHeader(stringResource(R.string.wrapped_habits_kicker), pageIndexText, spec, isPersian)
            Spacer(Modifier.height(12.dp))
            Text(
                text = narrative.habitsSummaryLine,
                fontFamily = Nowruz.body(isPersian),
                fontSize = 13.sp,
                lineHeight = 22.sp,
                color = spec.fg
            )
            Spacer(Modifier.height(20.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MinimalHabitCard(
                    value = formatWrappedNumber(report.longestStreakDays, isPersian),
                    unit = stringResource(R.string.wrapped_unit_days),
                    label = stringResource(R.string.wrapped_habit_streak),
                    valueColor = spec.accent,
                    spec = spec,
                    isPersian = isPersian,
                    modifier = Modifier.weight(1f)
                )
                MinimalHabitCard(
                    value = formatWrappedNumber(report.longestSessionMinutes, isPersian),
                    unit = stringResource(R.string.wrapped_minutes_unit),
                    label = stringResource(R.string.wrapped_habit_session),
                    valueColor = spec.fg,
                    spec = spec,
                    isPersian = isPersian,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MinimalHabitCard(
                    value = if (bd != null) "${formatWrappedNumber(bd.day, isPersian)} ${JalaliDate.monthName(bd.month, report.calendar, isPersian)}" else "—",
                    unit = if (bd != null) "${formatWrappedNumber(bd.minutes, isPersian)} ${stringResource(R.string.wrapped_minutes_unit)}" else "",
                    label = stringResource(R.string.wrapped_habit_biggest_day),
                    valueColor = spec.fg,
                    spec = spec,
                    isPersian = isPersian,
                    modifier = Modifier.weight(1f)
                )
                MinimalHabitCard(
                    value = "${formatWrappedNumber((report.completionRate * 100f).toInt(), isPersian)}٪",
                    unit = "",
                    label = stringResource(R.string.wrapped_habit_completion),
                    valueColor = spec.accent2,
                    spec = spec,
                    isPersian = isPersian,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = spec.chip,
                border = BorderStroke(1.dp, spec.line),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.wrapped_habit_new_artists), fontFamily = Nowruz.body(isPersian), fontSize = 12.sp, color = spec.muted)
                    Text(
                        formatWrappedNumber(report.newArtistsDiscovered, isPersian),
                        fontFamily = Nowruz.display(isPersian),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Light,
                        color = spec.accent
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // 52-week dot heatmap
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
            ) {
                val cols = 53
                val rows = 7
                val gap = 3.5f
                val cw = (size.width - gap * (cols - 1)) / cols
                val ch = (size.height - gap * (rows - 1)) / rows
                val total = report.dailyHeatMinutes.size
                val visible = (total * fill.value).toInt()
                for (i in 0 until total) {
                    val c = i / 7
                    val r = i % 7
                    if (c >= cols) break
                    val m = report.dailyHeatMinutes[i]
                    val col = if (i >= visible || m <= 0L) {
                        Color.White.copy(alpha = 0.06f)
                    } else {
                        val ratio = (m.toFloat() / maxDay).coerceIn(0f, 1f)
                        if (ratio > 0.68f) spec.accent else spec.accent2.copy(alpha = 0.30f + ratio * 0.65f)
                    }
                    drawRoundRect(
                        color = col,
                        topLeft = Offset(c * (cw + gap), r * (ch + gap)),
                        size = Size(cw, ch),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MinimalHabitCard(
    value: String,
    unit: String,
    label: String,
    valueColor: Color,
    spec: Nowruz.Spec,
    isPersian: Boolean,
    modifier: Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = spec.chip,
        border = BorderStroke(1.dp, spec.line),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(value, fontFamily = Nowruz.display(isPersian), fontSize = 22.sp, fontWeight = FontWeight.Light, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (unit.isNotBlank()) {
                Text(unit, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted, maxLines = 1)
            }
        }
    }
}

// ───────────────────────────── 12 · 3 Musical Acts Timeline ─────────────────────────────

@Composable
fun WrappedMusicalActsChapter(
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.MUSICAL_ACTS)
    val enter = rememberReveal(active, reducedMotion, durationMs = 1000)

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 24.dp, end = 24.dp, bottom = 92.dp)
        ) {
            ChapterHeader(stringResource(R.string.wrapped_acts_kicker), pageIndexText, spec, isPersian)
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.wrapped_acts_title),
                fontFamily = Nowruz.display(isPersian),
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
                color = spec.fg
            )
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                narrative.actNarratives.forEachIndexed { i, act ->
                    val dotColor = when (i) {
                        0 -> spec.accent2
                        1 -> Nowruz.Copper
                        else -> spec.accent
                    }
                    val p = ((enter.value * 1.4f) - i * 0.16f).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = p; translationY = (1f - p) * 18f },
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 5.dp)) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                            if (i < narrative.actNarratives.lastIndex) {
                                Box(Modifier.width(1.dp).height(64.dp).background(spec.line))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(act.periodLabel, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = if (i == narrative.actNarratives.lastIndex) spec.accent else spec.muted)
                            Spacer(Modifier.height(2.dp))
                            Text(act.title, fontFamily = Nowruz.body(isPersian), fontSize = 17.sp, fontWeight = FontWeight.Medium, color = spec.fg)
                            Spacer(Modifier.height(4.dp))
                            Text(act.summary, fontFamily = Nowruz.body(isPersian), fontSize = 12.sp, lineHeight = 20.sp, color = spec.muted)
                            Spacer(Modifier.height(3.dp))
                            Text(act.metaLine, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = dotColor)
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

// ───────────────────────────── 13 · Personality Aura & Community ─────────────────────────────

@Composable
fun WrappedPersonalityChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    pageIndexText: String,
    isPersian: Boolean,
    reducedMotion: Boolean,
    active: Boolean
) {
    val spec = Nowruz.specFor(WrappedChapter.PERSONALITY)
    val enter = rememberReveal(active, reducedMotion, durationMs = 900)

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 104.dp, start = 24.dp, end = 24.dp, bottom = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChapterHeader(stringResource(R.string.wrapped_personality_kicker), pageIndexText, spec, isPersian)
            Spacer(Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = spec.chip,
                border = BorderStroke(1.dp, spec.line),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(370.dp)
                    .graphicsLayer {
                        alpha = enter.value
                        scaleX = 0.96f + 0.04f * enter.value
                        scaleY = 0.96f + 0.04f * enter.value
                    }
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Subtle warm gold & lapis aura glow
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(spec.accent.copy(alpha = 0.22f), Color.Transparent),
                                center = Offset(size.width * 0.8f, size.height * 0.16f),
                                radius = size.minDimension * 0.7f
                            ),
                            center = Offset(size.width * 0.8f, size.height * 0.16f),
                            radius = size.minDimension * 0.7f
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(spec.accent2.copy(alpha = 0.20f), Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.52f),
                                radius = size.minDimension * 0.65f
                            ),
                            center = Offset(size.width * 0.18f, size.height * 0.52f),
                            radius = size.minDimension * 0.65f
                        )
                        drawPersepolisLotus(
                            center = Offset(size.width / 2f, size.height * 0.40f),
                            radius = size.minDimension * 0.20f,
                            color = spec.accent,
                            petals = 12,
                            strokePx = 1.4f
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.wrapped_brand_persepolis), fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted)
                            Text(fmtYear(report.year, isPersian), fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = spec.muted)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = narrative.archetypeTitle,
                                fontFamily = Nowruz.display(isPersian),
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Light,
                                color = spec.fg,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = narrative.archetypePortrait,
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 13.sp,
                                lineHeight = 22.sp,
                                color = spec.muted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            val communityLine = narrative.communityLine
            if (communityLine != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = spec.chip,
                    border = BorderStroke(1.dp, spec.line),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = communityLine,
                        fontFamily = Nowruz.body(isPersian),
                        fontSize = 12.sp,
                        color = spec.accent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

// ───────────────────────────── 14 · Collector Poster (Day / Night Toggle) ─────────────────────────────

@Composable
fun WrappedSummaryPosterChapter(
    report: WrappedReport,
    narrative: WrappedNarrative,
    isPersian: Boolean,
    onShare: () -> Unit,
    onSave: () -> Unit,
    posterModifier: Modifier = Modifier
) {
    val spec = Nowruz.specFor(WrappedChapter.SUMMARY_POSTER)
    var lightPoster by remember { mutableStateOf(true) }

    val cardBg = if (lightPoster) Nowruz.Travertine else Nowruz.Basalt
    val cardFg = if (lightPoster) Nowruz.Ink else Nowruz.Travertine
    val cardMuted = cardFg.copy(alpha = 0.62f)
    val cardLine = cardFg.copy(alpha = 0.14f)
    val sealColor = if (lightPoster) Nowruz.GoldDark else Nowruz.Gold

    PersepolisFrame(spec) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 98.dp, start = 22.dp, end = 22.dp, bottom = 86.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.wrapped_brand_persepolis), fontFamily = Nowruz.body(isPersian), fontSize = 12.sp, color = spec.muted)
                Surface(
                    onClick = { lightPoster = !lightPoster },
                    shape = RoundedCornerShape(999.dp),
                    color = spec.chip,
                    border = BorderStroke(1.dp, spec.line)
                ) {
                    Text(
                        text = stringResource(if (lightPoster) R.string.wrapped_poster_night else R.string.wrapped_poster_day),
                        fontFamily = Nowruz.body(isPersian),
                        fontSize = 11.sp,
                        color = spec.fg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            Box(
                modifier = posterModifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(26.dp))
                    .background(cardBg)
                    .border(1.dp, cardLine, RoundedCornerShape(26.dp))
            ) {
                // Engraved corner Persepolis Lotus seal
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawPersepolisLotus(
                        center = Offset(size.width * 0.08f, size.height * 0.94f),
                        radius = size.minDimension * 0.24f,
                        color = sealColor.copy(alpha = 0.22f),
                        petals = 12,
                        strokePx = 1.4f
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = stringResource(R.string.wrapped_poster_title, fmtYear(report.year, isPersian)),
                            fontFamily = Nowruz.body(isPersian),
                            fontSize = 12.sp,
                            color = cardMuted
                        )
                        Text(fmtYear(report.year, isPersian), fontFamily = Nowruz.body(isPersian), fontSize = 12.sp, color = cardMuted)
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF2D261C), Color(0xFF161410))))
                                .border(1.dp, sealColor.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            val artUri = report.topTracks.firstOrNull()?.artworkUri ?: report.topArtists.firstOrNull()?.artworkUri
                            if (!artUri.isNullOrBlank()) {
                                AsyncImage(model = artUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Box(Modifier.size(20.dp).clip(CircleShape).border(1.dp, Nowruz.Gold, CircleShape))
                            }
                        }
                        Column {
                            Text(
                                text = formatWrappedNumber(report.totalMinutes, isPersian),
                                fontFamily = Nowruz.display(isPersian),
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Light,
                                lineHeight = lh(36.sp),
                                color = cardFg
                            )
                            Text(
                                text = "${stringResource(R.string.wrapped_minutes_unit)} · ${narrative.archetypeTitle}",
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 12.sp,
                                color = cardMuted
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(cardLine))
                    Spacer(Modifier.height(14.dp))

                    Text(stringResource(R.string.wrapped_poster_top_tracks), fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = cardMuted)
                    Spacer(Modifier.height(8.dp))
                    report.topTracks.take(3).forEachIndexed { idx, tr ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (if (isPersian) "۰" else "0") + formatWrappedNumber(idx + 1, isPersian),
                                fontFamily = Nowruz.body(isPersian),
                                fontSize = 11.sp,
                                color = sealColor,
                                modifier = Modifier.width(26.dp)
                            )
                            Text(tr.title, fontFamily = Nowruz.body(isPersian), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = cardFg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(tr.artist, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = cardMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    Text(
                        text = narrative.closingPoem,
                        fontFamily = Nowruz.body(isPersian),
                        fontSize = 11.sp,
                        lineHeight = 18.sp,
                        color = cardMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(cardLine))
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            report.topArtists.firstOrNull()?.artist.orEmpty(),
                            fontFamily = Nowruz.body(isPersian),
                            fontSize = 11.sp,
                            color = cardMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("LogaRhythm", fontFamily = Nowruz.DisplayEn, fontSize = 11.sp, letterSpacing = 2.sp, color = cardMuted)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(containerColor = Nowruz.Gold, contentColor = Nowruz.Ink),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wrapped_share), fontFamily = Nowruz.body(isPersian), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onSave,
                    border = BorderStroke(1.dp, spec.line),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = spec.fg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wrapped_save), fontFamily = Nowruz.body(isPersian), fontSize = 12.sp, color = spec.fg)
                }
            }
        }
    }
}
