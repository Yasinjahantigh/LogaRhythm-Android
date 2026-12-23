package com.yasinjahantigh.logarhythm.desktop.ui.wrapped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer
import com.yasinjahantigh.logarhythm.domain.wrapped.JalaliDate
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedArchetype
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedComputer
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedEvent
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Ink = Color(0xFF0E1013)
private val InkAmber = Color(0xFF3A2100)
private val Ember = Color(0xFFF4B266)
private val EmberDeep = Color(0xFFD9772E)
private val Sage = Color(0xFFA8CFB5)
private val Cream = Color(0xFFF6F1E9)
private val MutedCream = Color(0xB8F6F1E9)
private val Glass = Color(0x22FFFFFF)

private fun fmtNum(n: Number, isFa: Boolean): String = runCatching {
    NumberFormat.getIntegerInstance(if (isFa) Locale("fa", "IR") else Locale.US).format(n)
}.getOrDefault(n.toString())

@Composable
fun DesktopWrappedDialog(
    container: DesktopAppContainer,
    onDismiss: () -> Unit
) {
    val settings by container.settingsStore.settings.collectAsState()
    val tracks by container.database.tracks.collectAsState()
    val localEvents by container.database.playEvents.collectAsState()
    val remoteEvents by container.database.syncedRemotePlayEvents.collectAsState()

    var showSetup by remember { mutableStateOf(!settings.wrappedSetupDone) }
    var calendar by remember(settings.wrappedCalendar) { mutableStateOf(WrappedCalendar.fromKey(settings.wrappedCalendar)) }
    var language by remember(settings.wrappedLanguage) { mutableStateOf(settings.wrappedLanguage) }
    var selectedYear by remember(calendar) { mutableStateOf(JalaliDate.currentYear(calendar)) }
    var page by remember { mutableStateOf(0) }

    val isFa = when (language) {
        "fa" -> true
        "en" -> false
        else -> settings.language.startsWith("fa", ignoreCase = true)
    }

    val report by produceState<WrappedReport?>(null, tracks, localEvents, remoteEvents, calendar, selectedYear) {
        value = withContext(Dispatchers.Default) {
            val byId = tracks.associateBy { it.id }
            val byKey = tracks.associateBy { TrackKeyNormalizer.titleKey(it.artist, it.title) }
            val all = ArrayList<WrappedEvent>(localEvents.size + remoteEvents.size)
            for (ev in localEvents) {
                val t = byId[ev.trackId] ?: continue
                all += WrappedEvent(
                    trackKey = t.id,
                    title = t.title,
                    artist = t.artist,
                    album = t.album,
                    durationMs = t.durationMs,
                    artworkUri = t.artworkUri,
                    timestamp = ev.timestamp,
                    listenedMs = ev.listenedMs,
                    skipped = ev.skipped
                )
            }
            for (re in remoteEvents) {
                val key = TrackKeyNormalizer.titleKey(re.artist, re.title)
                val t = byKey[key]
                all += WrappedEvent(
                    trackKey = key,
                    title = re.title,
                    artist = re.artist,
                    album = re.album,
                    durationMs = t?.durationMs ?: 0L,
                    artworkUri = t?.artworkUri,
                    timestamp = re.timestamp,
                    listenedMs = re.listenedMs,
                    skipped = re.skipped
                )
            }
            val firstSeen = all.filter { !it.skipped && it.artist.isNotBlank() }
                .groupBy { it.artist }
                .mapValues { (_, list) -> list.minOf { it.timestamp } }
            WrappedComputer.compute(all, firstSeen, selectedYear, calendar)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val inf = rememberInfiniteTransition(label = "dw_drift")
        val drift by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "d")

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Ink,
            border = BorderStroke(1.dp, Ember.copy(alpha = 0.25f)),
            modifier = Modifier
                .width(620.dp)
                .height(660.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(Brush.verticalGradient(listOf(Ink, InkAmber.copy(alpha = 0.7f), Ink)))
                    drawCircle(
                        Brush.radialGradient(listOf(Ember.copy(alpha = 0.20f), Color.Transparent)),
                        radius = size.maxDimension * 0.55f,
                        center = Offset(size.width * (0.25f + 0.5f * drift), size.height * 0.22f)
                    )
                }

                // Top bar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isFa) "لوگاریتم · ${fmtNum(selectedYear, true)}" else "LogaRhythm · $selectedYear",
                            color = Ember,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        if (!showSetup) {
                            Surface(
                                shape = CircleShape,
                                color = Glass,
                                modifier = Modifier.clickable {
                                    selectedYear = selectedYear - 1
                                    page = 0
                                }
                            ) {
                                Text("−1", color = Cream, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                    }
                    Row {
                        IconButton(onClick = { showSetup = !showSetup }) {
                            Icon(Icons.Filled.Settings, contentDescription = null, tint = Cream)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = Cream)
                        }
                    }
                }

                if (showSetup) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (isFa) "شخصی‌سازی داستان" else "Personalize your story",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Cream
                        )
                        Spacer(Modifier.height(22.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            DesktopChoiceCard(if (isFa) "شمسی (پیش‌فرض)" else "Jalali (Default)", calendar == WrappedCalendar.JALALI, { calendar = WrappedCalendar.JALALI }, Modifier.weight(1f))
                            DesktopChoiceCard(if (isFa) "میلادی" else "Gregorian", calendar == WrappedCalendar.GREGORIAN, { calendar = WrappedCalendar.GREGORIAN }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            DesktopChoiceCard(if (isFa) "فارسی" else "فارسی", language == "fa", { language = "fa" }, Modifier.weight(1f))
                            DesktopChoiceCard("English", language == "en", { language = "en" }, Modifier.weight(1f))
                            DesktopChoiceCard(if (isFa) "اپ" else "App", language == "app", { language = "app" }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(26.dp))
                        Button(
                            onClick = {
                                container.settingsStore.update {
                                    it.copy(wrappedCalendar = calendar.key, wrappedLanguage = language, wrappedSetupDone = true)
                                }
                                selectedYear = JalaliDate.currentYear(calendar)
                                showSetup = false
                                page = 0
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Ember, contentColor = Ink),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(if (isFa) "شروع داستان" else "Begin Story", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val r = report
                    if (r == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (isFa) "در حال آماده‌سازی..." else "Preparing your story...", color = Cream)
                        }
                    } else if (!r.hasEnoughData) {
                        Column(Modifier.fillMaxSize().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(if (isFa) "به گوش دادن ادامه بده" else "Keep listening", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Cream)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                if (isFa) "برای باز شدن داستان ${fmtNum(r.year, true)} حداقل ۱۰ آهنگ گوش بده."
                                else "Play at least 10 tracks in ${r.year} to unlock your story.",
                                color = MutedCream,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        val totalPages = 6
                        val anim = remember { Animatable(0f) }
                        LaunchedEffect(page) { anim.snapTo(0f); anim.animateTo(1f, tween(1300, easing = FastOutSlowInEasing)) }

                        Box(Modifier.fillMaxSize().padding(top = 64.dp, bottom = 72.dp, start = 36.dp, end = 36.dp), contentAlignment = Alignment.Center) {
                            when (page) {
                                0 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Canvas(Modifier.width(180.dp).height(100.dp)) {
                                        val sx = size.width / 64f
                                        val sy = size.height / 44f
                                        fun x(v: Float) = (v - 22f) * sx
                                        fun y(v: Float) = (v - 32f) * sy
                                        val p = Path().apply {
                                            moveTo(x(22f), y(54f))
                                            cubicTo(x(27f), y(54f), x(27f), y(43f), x(32f), y(43f))
                                            cubicTo(x(37f), y(43f), x(37f), y(66f), x(42f), y(66f))
                                            cubicTo(x(47f), y(66f), x(47f), y(32f), x(53f), y(32f))
                                            cubicTo(x(59f), y(32f), x(59f), y(76f), x(65f), y(76f))
                                            cubicTo(x(71f), y(76f), x(71f), y(44f), x(76f), y(44f))
                                            cubicTo(x(81f), y(44f), x(81f), y(55f), x(86f), y(55f))
                                        }
                                        val seg = Path()
                                        PathMeasure().apply { setPath(p, false); getSegment(0f, length * anim.value, seg, true) }
                                        drawPath(seg, Brush.horizontalGradient(listOf(Ember, EmberDeep, Sage)), style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                    Spacer(Modifier.height(26.dp))
                                    Text(
                                        if (isFa) "سالِ موسیقیِ من · ${fmtNum(r.year, true)}" else "Your ${r.year} in Music",
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Cream,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        if (isFa) "هر ریتم، هر نیمه‌شب، هر تکرار." else "Every rhythm, every late night, every repeat.",
                                        color = MutedCream
                                    )
                                }
                                1 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (isFa) "مجموع زمان شنیدن" else "Total listening time", color = Sage, fontSize = 15.sp)
                                    Spacer(Modifier.height(12.dp))
                                    Text(fmtNum((r.totalMinutes * anim.value).toLong(), isFa), fontSize = 68.sp, fontWeight = FontWeight.Bold, color = Ember)
                                    Text(if (isFa) "دقیقه" else "minutes", fontSize = 20.sp, color = Cream)
                                    Spacer(Modifier.height(18.dp))
                                    Text(
                                        if (isFa) "${fmtNum(r.plays, true)} پخش · ${fmtNum(r.distinctArtists, true)} هنرمند"
                                        else "${r.plays} plays · ${r.distinctArtists} artists",
                                        color = MutedCream
                                    )
                                }
                                2 -> {
                                    val maxM = (r.monthlyMinutes.maxOrNull() ?: 1L).coerceAtLeast(1L)
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            if (isFa) "${JalaliDate.monthName(r.peakMonth, r.calendar, true)}، ماهِ اوجِ تو"
                                            else "${JalaliDate.monthName(r.peakMonth, r.calendar, false)} was your peak month",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Cream
                                        )
                                        Spacer(Modifier.height(28.dp))
                                        Row(Modifier.fillMaxWidth().height(200.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                                            r.monthlyMinutes.forEachIndexed { idx, m ->
                                                val isPeak = idx + 1 == r.peakMonth && m > 0L
                                                val frac = (m.toFloat() / maxM).coerceIn(0.05f, 1f) * anim.value
                                                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                                    Box(Modifier.fillMaxWidth().fillMaxHeight(frac * 0.85f).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(if (isPeak) Ember else Sage.copy(alpha = 0.65f)))
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(JalaliDate.monthName(idx + 1, r.calendar, isFa).take(3), fontSize = 10.sp, color = if (isPeak) Ember else MutedCream, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                                3 -> Column(Modifier.fillMaxWidth()) {
                                    Text(if (isFa) "۵ هنرمند برتر تو" else "Top 5 Artists", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Cream)
                                    Spacer(Modifier.height(18.dp))
                                    r.topArtists.forEachIndexed { i, ar ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).graphicsLayer { alpha = anim.value }, verticalAlignment = Alignment.CenterVertically) {
                                            Text(fmtNum(i + 1, isFa), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (i == 0) Ember else Sage, modifier = Modifier.width(34.dp))
                                            Text(ar.artist, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Cream, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${fmtNum(ar.listenedMinutes, isFa)} min", color = MutedCream, fontSize = 13.sp)
                                        }
                                    }
                                }
                                4 -> Column(Modifier.fillMaxWidth()) {
                                    Text(if (isFa) "۵ آهنگ برتر تو" else "Top 5 Tracks", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Cream)
                                    Spacer(Modifier.height(18.dp))
                                    r.topTracks.forEachIndexed { i, tr ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).graphicsLayer { alpha = anim.value }, verticalAlignment = Alignment.CenterVertically) {
                                            Text(fmtNum(i + 1, isFa), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (i == 0) Ember else Sage, modifier = Modifier.width(34.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(tr.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Cream, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(tr.artist, fontSize = 12.sp, color = MutedCream, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text("${fmtNum(tr.plays, isFa)}×", color = Ember, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    val maxDay = (r.dailyHeatMinutes.maxOrNull() ?: 1L).coerceAtLeast(1L)
                                    Canvas(Modifier.fillMaxWidth().height(84.dp)) {
                                        val cols = 53; val rows = 7; val gap = 3f
                                        val cw = (size.width - gap * (cols - 1)) / cols
                                        val ch = (size.height - gap * (rows - 1)) / rows
                                        val vis = (r.dailyHeatMinutes.size * anim.value).toInt()
                                        for (i in r.dailyHeatMinutes.indices) {
                                            val c = i / 7; val rw = i % 7
                                            if (c >= cols) break
                                            val m = r.dailyHeatMinutes[i]
                                            val col = if (i >= vis || m <= 0L) Color.White.copy(alpha = 0.08f) else Ember.copy(alpha = (0.3f + 0.7f * m / maxDay).coerceIn(0.3f, 1f))
                                            drawRoundRect(col, Offset(c * (cw + gap), rw * (ch + gap)), Size(cw, ch), CornerRadius(2f, 2f))
                                        }
                                    }
                                    Spacer(Modifier.height(24.dp))
                                    val title = when (r.archetype) {
                                        WrappedArchetype.NIGHT_OWL -> if (isFa) "جغد شب" else "Night Owl"
                                        WrappedArchetype.EARLY_BIRD -> if (isFa) "سحرخیز" else "Early Bird"
                                        WrappedArchetype.LOYALIST -> if (isFa) "وفادار واقعی" else "True Loyalist"
                                        WrappedArchetype.EXPLORER -> if (isFa) "کاشف صدا" else "Sound Explorer"
                                        WrappedArchetype.MARATHONER -> if (isFa) "شنونده ماراتن" else "Marathon Listener"
                                        WrappedArchetype.STEADY -> if (isFa) "ریتم پایدار" else "Steady Rhythm"
                                    }
                                    Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ember)
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        if (isFa) "طولانی‌ترین زنجیره: ${fmtNum(r.longestStreakDays, true)} روز"
                                        else "Longest streak: ${r.longestStreakDays} days",
                                        color = MutedCream
                                    )
                                }
                            }
                        }

                        // Footer navigation
                        Row(
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { if (page > 0) page-- }, enabled = page > 0) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = if (page > 0) Cream else Color.White.copy(alpha = 0.25f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(totalPages) { i ->
                                    Box(Modifier.size(if (i == page) 10.dp else 6.dp).clip(CircleShape).background(if (i == page) Ember else Color.White.copy(alpha = 0.3f)))
                                }
                            }
                            IconButton(onClick = { if (page < totalPages - 1) page++ }, enabled = page < totalPages - 1) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = if (page < totalPages - 1) Cream else Color.White.copy(alpha = 0.25f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopChoiceCard(title: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) Ember.copy(alpha = 0.22f) else Glass,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) Ember else Color.White.copy(alpha = 0.16f)),
        modifier = modifier
    ) {
        Box(Modifier.padding(vertical = 14.dp, horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(title, color = Cream, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
        }
    }
}
