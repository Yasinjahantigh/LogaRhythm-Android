package com.yasinjahantigh.logarhythm.desktop.ui.wrapped

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateDraw
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font as PlatformFont
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopFonts
import com.yasinjahantigh.logarhythm.domain.wrapped.JalaliDate
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Exact mirror of Android `Nowruz` tokens from `WrappedTheme.kt`. */
private object NowruzPreview {
    val Firouzeh = Color(0xFF14B8A6)
    val Saffron = Color(0xFFF5A524)
    val Anar = Color(0xFFD7263D)
    val Indigo = Color(0xFF17174A)
    val Sabz = Color(0xFF6BBF59)
    val Paper = Color(0xFFF8F0DE)
    val Ink = Color(0xFF0E1013)
    val Rose = Color(0xFFF27BA0)
    val Violet = Color(0xFF7B5CE0)
    val Sky = Color(0xFF6FA8FF)

    data class Spec(val bg: Color, val ink: Color, val accent: Color)
}

private fun faNum(n: Number): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("fa-IR")).format(n)

private fun faHour(h: Int): String =
    String.format(Locale.US, "%02d:00", h).map { ch -> if (ch in '0'..'9') ('۰' + (ch - '0')) else ch }.joinToString("")

private fun lh(size: TextUnit): TextUnit = (size.value * 1.12f).sp

private fun khatamPath(center: Offset, r: Float, innerRatio: Float = 1f): Path {
    val path = Path()
    val inner = r * 0.72f * innerRatio
    for (i in 0 until 16) {
        val ang = (i * 22.5f - 90f) * (PI / 180f).toFloat()
        val rad = if (i % 2 == 0) r else inner
        val p = Offset(center.x + cos(ang) * rad, center.y + sin(ang) * rad)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    return path
}

private object KhatamShapePreview : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = Offset(size.width / 2f, size.height / 2f)
        return Outline.Generic(khatamPath(c, minOf(size.width, size.height) / 2f))
    }
}

private fun DrawScope.drawKhatam(center: Offset, r: Float, color: Color, strokeWidth: Float = 0f, rotationDeg: Float = 0f) {
    rotateDraw(degrees = rotationDeg, pivot = center) {
        val p = khatamPath(center, r)
        if (strokeWidth <= 0f) drawPath(p, color) else drawPath(p, color, style = Stroke(strokeWidth, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawGirih(color: Color, tile: Float = 190f, rotationDeg: Float = 0f, strokeWidth: Float = 2.5f) {
    val cols = (size.width / tile).toInt() + 2
    val rows = (size.height / tile).toInt() + 2
    for (row in 0..rows) {
        for (col in 0..cols) {
            val offsetX = if (row % 2 == 0) 0f else tile / 2f
            val c = Offset(col * tile + offsetX, row * tile * 0.86f)
            drawKhatam(c, tile * 0.46f, color, strokeWidth, rotationDeg)
        }
    }
}

private fun DrawScope.drawSunburst(
    center: Offset,
    inner: Float,
    maxLen: Float,
    values: List<Float>,
    color: Color,
    peakIndex: Int,
    peakColor: Color,
    strokeWidth: Float
) {
    val n = values.size
    for (i in 0 until n) {
        val ang = ((i.toFloat() / n) * 360f - 90f) * (PI / 180f).toFloat()
        val isPeak = i == peakIndex
        val len = inner * 0.10f + maxLen * values[i].coerceIn(0f, 1f) + if (isPeak) maxLen * 0.12f else 0f
        val p1 = Offset(center.x + cos(ang) * inner, center.y + sin(ang) * inner)
        val p2 = Offset(center.x + cos(ang) * (inner + len), center.y + sin(ang) * (inner + len))
        drawLine(
            color = if (isPeak) peakColor else color,
            start = p1,
            end = p2,
            strokeWidth = if (isPeak) strokeWidth * 1.35f else strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

private fun buildWaveformPath(width: Float, height: Float): Path {
    val sx = width / 64f
    val sy = height / 44f
    fun x(v: Float) = (v - 22f) * sx
    fun y(v: Float) = (v - 32f) * sy
    return Path().apply {
        moveTo(x(22f), y(54f))
        cubicTo(x(27f), y(54f), x(27f), y(43f), x(32f), y(43f))
        cubicTo(x(37f), y(43f), x(37f), y(66f), x(42f), y(66f))
        cubicTo(x(47f), y(66f), x(47f), y(32f), x(53f), y(32f))
        cubicTo(x(59f), y(32f), x(59f), y(76f), x(65f), y(76f))
        cubicTo(x(71f), y(76f), x(71f), y(44f), x(76f), y(44f))
        cubicTo(x(81f), y(44f), x(81f), y(55f), x(86f), y(55f))
    }
}

private fun loadAndroidFont(fileName: String, identity: String, weight: FontWeight): FontFamily {
    val candidates = listOf(
        File("../app/src/main/res/font/$fileName"),
        File("app/src/main/res/font/$fileName")
    )
    val file = candidates.firstOrNull { it.exists() }
        ?: error("Font file not found: $fileName (cwd=${File(".").absolutePath})")
    return FontFamily(PlatformFont(identity = identity, data = file.readBytes(), weight = weight))
}

class DesktopWrappedPreviewTest {

    @OptIn(ExperimentalComposeUiApi::class)
    private fun renderFrame(fileName: String, content: @Composable () -> Unit) {
        val outDir = File("build/wrapped-preview").apply { mkdirs() }
        // Exact 430dp x 860dp Android viewport rendered at 2x (860x1720 PNG)
        val scene = ImageComposeScene(width = 860, height = 1720, density = Density(2f)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                content()
            }
        }
        try {
            val image = scene.render(nanoTime = 1_000_000_000L)
            val data = image.encodeToData(EncodedImageFormat.PNG)
                ?: error("Failed to encode PNG for $fileName")
            File(outDir, fileName).writeBytes(data.bytes)
        } finally {
            scene.close()
        }
    }

    @Composable
    private fun PosterFrame(
        spec: NowruzPreview.Spec,
        activeIndex: Int,
        totalSteps: Int = 8,
        bodyFont: FontFamily,
        content: @Composable BoxScope.() -> Unit
    ) {
        Box(modifier = Modifier.fillMaxSize().background(spec.bg)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawGirih(color = spec.ink.copy(alpha = 0.07f), tile = 190f)
            }
            content()
            // Adaptive top chrome matching WrappedScreen.kt
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(totalSteps) { i ->
                        val fill = when {
                            i < activeIndex -> 1f
                            i == activeIndex -> 0.65f
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(spec.ink.copy(alpha = 0.24f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fill)
                                    .fillMaxHeight()
                                    .background(spec.ink)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = spec.ink.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${faNum(1405).replace("٬", "")} ▾",
                            color = spec.ink,
                            fontFamily = bodyFont,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Settings, contentDescription = null, tint = spec.ink, modifier = Modifier.size(22.dp))
                        Icon(Icons.Filled.Close, contentDescription = null, tint = spec.ink, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun Kicker(text: String, spec: NowruzPreview.Spec, bodyFont: FontFamily) {
        Surface(shape = RoundedCornerShape(999.dp), color = spec.ink.copy(alpha = 0.12f)) {
            Text(
                text = text,
                fontFamily = bodyFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = spec.ink,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }

    @Composable
    private fun Sticker(
        text: String,
        bg: Color,
        fg: Color,
        displayFont: FontFamily,
        rotation: Float = -6f,
        size: TextUnit = 18.sp,
        boldBody: Boolean = false
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bg,
            modifier = Modifier.rotate(rotation)
        ) {
            Text(
                text = text,
                fontFamily = displayFont,
                fontWeight = if (boldBody) FontWeight.Bold else FontWeight.Normal,
                fontSize = size,
                color = fg,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }

    @Composable
    private fun ArtPlaceholder(
        shape: Shape,
        tint: Color,
        modifier: Modifier = Modifier
    ) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(Brush.linearGradient(listOf(NowruzPreview.Indigo, tint.copy(alpha = 0.65f)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                tint = NowruzPreview.Paper.copy(alpha = 0.85f),
                modifier = Modifier.size(44.dp)
            )
        }
    }

    @Test
    fun renderNowruzPosterPreviews() {
        val displayFa = loadAndroidFont("lalezar.ttf", "lalezar", FontWeight.Normal)
        val displayEn = loadAndroidFont("space_grotesk.ttf", "space_grotesk", FontWeight.Bold)
        val bodyFa = DesktopFonts.Vazirmatn

        // 1 · Opening (Indigo, Sabzeh, giant ۱۴۰۵, Saffron waveform, تا امروز sticker)
        run {
            val spec = NowruzPreview.Spec(NowruzPreview.Indigo, NowruzPreview.Paper, NowruzPreview.Saffron)
            renderFrame("wrapped_v2_01_opening.png") {
                PosterFrame(spec, 0, bodyFont = bodyFa) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rng = Random(405)
                        repeat(26) { idx ->
                            val x = (idx + rng.nextFloat() * 0.7f) / 26f * size.width
                            val h = size.height * (0.08f + rng.nextFloat() * 0.14f)
                            val bend = (rng.nextFloat() - 0.5f) * 48f
                            val path = Path().apply {
                                moveTo(x, size.height + 6f)
                                quadraticTo(x + bend * 0.45f, size.height - h * 0.55f, x + bend, size.height - h)
                            }
                            drawPath(
                                path,
                                color = NowruzPreview.Sabz.copy(alpha = 0.42f + (idx % 3) * 0.18f),
                                style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.fillMaxSize().padding(top = 120.dp, start = 28.dp, end = 28.dp, bottom = 52.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Kicker("سالِ موسیقیِ من", spec, bodyFa)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "۱۴۰۵",
                            fontFamily = displayFa,
                            fontSize = 132.sp,
                            lineHeight = lh(132.sp),
                            color = spec.ink,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Sticker("تا امروز", spec.accent, NowruzPreview.Ink, displayFa, rotation = -5f, size = 18.sp)
                        Spacer(Modifier.weight(1f))
                        Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
                            val full = buildWaveformPath(size.width * 0.96f, size.height)
                            translate(left = size.width * 0.02f) {
                                drawPath(
                                    path = full,
                                    brush = Brush.horizontalGradient(
                                        listOf(spec.accent, NowruzPreview.Rose, NowruzPreview.Firouzeh)
                                    ),
                                    style = Stroke(width = 30f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "هر ریتم، هر نیمه‌شب، هر تکرارِ دوست‌داشتنی.",
                            fontFamily = bodyFa,
                            fontSize = 16.sp,
                            color = spec.ink.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(162.dp))
                    }
                }
            }
        }

        // 2 · Total Minutes (Saffron, giant Ink disc -> Anar disc with Paper ۱۸٬۴۲۰ + stat chips + Anar sticker)
        run {
            val spec = NowruzPreview.Spec(NowruzPreview.Saffron, NowruzPreview.Ink, NowruzPreview.Anar)
            renderFrame("wrapped_v2_02_minutes.png") {
                PosterFrame(spec, 1, bodyFont = bodyFa) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(top = 114.dp, start = 24.dp, end = 24.dp, bottom = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Kicker("مجموع زمان شنیدن", spec, bodyFa)
                        Spacer(Modifier.weight(1f))
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = size.minDimension / 2f
                                drawCircle(spec.accent, radius = r)
                                drawKhatam(center, r * 1.04f, spec.ink.copy(alpha = 0.18f), strokeWidth = 4f, rotationDeg = 22f)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = faNum(18420),
                                    fontFamily = displayFa,
                                    fontSize = 86.sp,
                                    lineHeight = lh(86.sp),
                                    color = NowruzPreview.Paper,
                                    maxLines = 1
                                )
                                Text(
                                    text = "دقیقه",
                                    fontFamily = displayFa,
                                    fontSize = 34.sp,
                                    color = spec.bg
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                faNum(12) to "روز",
                                faNum(19) to "ساعت",
                                faNum(4120) to "پخش"
                            ).forEach { (v, l) ->
                                Surface(shape = RoundedCornerShape(16.dp), color = spec.ink) {
                                    Column(
                                        Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(v, fontFamily = displayFa, fontSize = 26.sp, color = spec.bg, maxLines = 1)
                                        Text(l, fontFamily = bodyFa, fontSize = 11.sp, color = spec.bg.copy(alpha = 0.85f))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Sticker(
                            text = "بیشتر از ${faNum(92)}٪ شنونده‌های لوگاریتم",
                            bg = NowruzPreview.Paper,
                            fg = NowruzPreview.Ink,
                            displayFont = bodyFa,
                            rotation = -2f,
                            size = 14.sp,
                            boldBody = true
                        )
                    }
                }
            }
        }

        // 3 · Monthly Rhythm (Firouzeh, giant Ink مهر, 12 flat bars with Anar peak)
        run {
            val spec = NowruzPreview.Spec(NowruzPreview.Firouzeh, NowruzPreview.Ink, NowruzPreview.Anar)
            val monthly = listOf(1200, 2100, 1800, 1400, 1650, 1900, 2600, 1750, 1520, 980, 820, 700)
            val maxV = monthly.max().toFloat()
            renderFrame("wrapped_v2_03_months.png") {
                PosterFrame(spec, 2, bodyFont = bodyFa) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(top = 118.dp, start = 22.dp, end = 22.dp, bottom = 52.dp)
                    ) {
                        Kicker("ریتم ماهانه تو", spec, bodyFa)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "مهر، ماهِ اوجِ تو",
                            fontFamily = displayFa,
                            fontSize = 48.sp,
                            lineHeight = lh(48.sp),
                            color = spec.ink
                        )
                        Spacer(Modifier.weight(1f))
                        Row(
                            modifier = Modifier.fillMaxWidth().height(340.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            monthly.forEachIndexed { idx, mins ->
                                val isPeak = idx == 6
                                val frac = (mins / maxV).coerceIn(0.08f, 1f)
                                Column(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    if (isPeak) {
                                        Box(Modifier.size(22.dp).clip(KhatamShapePreview).background(spec.accent))
                                        Spacer(Modifier.height(6.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(frac * 0.85f)
                                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                            .background(if (isPeak) spec.accent else NowruzPreview.Paper)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        JalaliDate.monthName(idx + 1, WrappedCalendar.JALALI, true).take(3),
                                        fontFamily = bodyFa,
                                        fontSize = 10.sp,
                                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium,
                                        color = spec.ink,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4 · Clock Sunburst (Indigo, 24h sunburst with Anar peak, Saffron rays, giant ۲۳:۰۰, جغد شب sticker)
        run {
            val spec = NowruzPreview.Spec(NowruzPreview.Indigo, NowruzPreview.Paper, NowruzPreview.Saffron)
            val hist = List(24) { h -> if (h in 21..23 || h in 0..2) 220 + h * 4 else 40 + (h * 7) % 60 }
            val maxH = hist.max().toFloat()
            val values = hist.map { it / maxH }
            renderFrame("wrapped_v2_04_clock.png") {
                PosterFrame(spec, 3, bodyFont = bodyFa) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(top = 114.dp, start = 20.dp, end = 20.dp, bottom = 52.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Kicker("ساعت شنیدن تو", spec, bodyFa)
                        Spacer(Modifier.weight(1f))
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawSunburst(
                                    center = center,
                                    inner = size.minDimension * 0.22f,
                                    maxLen = size.minDimension * 0.25f,
                                    values = values,
                                    color = spec.accent,
                                    peakIndex = 23,
                                    peakColor = NowruzPreview.Anar,
                                    strokeWidth = size.minDimension * 0.026f
                                )
                                drawCircle(spec.ink, radius = size.minDimension * 0.19f)
                            }
                            Text(
                                text = faHour(23),
                                fontFamily = displayFa,
                                fontSize = 46.sp,
                                color = spec.bg,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "ساعتِ اوجِ تو",
                            fontFamily = bodyFa,
                            fontSize = 15.sp,
                            color = spec.ink.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.weight(1f))
                        Sticker("جغد شب", spec.accent, NowruzPreview.Ink, displayFa, rotation = -5f, size = 34.sp)
                    }
                }
            }
        }

        // 5 · Top Artist Reveal (Anar, Khatam-masked medallion with Saffron star, محمدرضا شجریان, plays sticker)
        run {
            val spec = NowruzPreview.Spec(NowruzPreview.Anar, NowruzPreview.Paper, NowruzPreview.Saffron)
            renderFrame("wrapped_v2_05_artist.png") {
                PosterFrame(spec, 4, bodyFont = bodyFa) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(top = 114.dp, start = 24.dp, end = 24.dp, bottom = 52.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Kicker("هنرمندِ سالِ تو…", spec, bodyFa)
                        Spacer(Modifier.weight(1f))
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(340.dp)) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawKhatam(center, size.minDimension / 2f, spec.accent, rotationDeg = 12f)
                            }
                            ArtPlaceholder(
                                shape = KhatamShapePreview,
                                tint = spec.accent,
                                modifier = Modifier.size(286.dp)
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = "محمدرضا شجریان",
                            fontFamily = displayFa,
                            fontSize = 52.sp,
                            lineHeight = lh(52.sp),
                            color = spec.ink,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(14.dp))
                        Sticker(
                            text = "${faNum(3200)} دقیقه — ${faNum(620)} پخش",
                            bg = spec.accent,
                            fg = NowruzPreview.Ink,
                            displayFont = bodyFa,
                            rotation = -3f,
                            size = 16.sp,
                            boldBody = true
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // 6 · Top Song Vinyl (Firouzeh, Ink vinyl + Saffron label + tonearm + Khatam plays sticker)
        run {
            val spec = NowruzPreview.Spec(NowruzPreview.Firouzeh, NowruzPreview.Paper, NowruzPreview.Saffron)
            renderFrame("wrapped_v2_06_vinyl.png") {
                PosterFrame(spec, 5, bodyFont = bodyFa) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(top = 114.dp, bottom = 52.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Kicker("آهنگ اولِ روی تکرار", spec, bodyFa)
                        Spacer(Modifier.height(34.dp))
                        Box(modifier = Modifier.size(330.dp), contentAlignment = Alignment.Center) {
                            Box(modifier = Modifier.size(310.dp), contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(NowruzPreview.Ink, radius = size.minDimension / 2f)
                                    for (i in 1..9) {
                                        drawCircle(
                                            Color.White.copy(alpha = 0.08f),
                                            radius = size.minDimension * (0.24f + i * 0.026f),
                                            style = Stroke(width = 1.6f)
                                        )
                                    }
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.12f),
                                        startAngle = -30f,
                                        sweepAngle = 40f,
                                        useCenter = true,
                                        topLeft = Offset.Zero,
                                        size = size
                                    )
                                }
                                ArtPlaceholder(
                                    shape = CircleShape,
                                    tint = spec.accent,
                                    modifier = Modifier.size(128.dp).border(3.dp, spec.accent, CircleShape)
                                )
                                Box(Modifier.size(14.dp).clip(CircleShape).background(spec.bg))
                            }
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val pivot = Offset(size.width * 0.92f, size.height * 0.06f)
                                rotateDraw(degrees = 2f, pivot = pivot) {
                                    drawLine(spec.ink, pivot, Offset(pivot.x - 22f, pivot.y + size.height * 0.5f), strokeWidth = 9f, cap = StrokeCap.Round)
                                    drawCircle(spec.accent, radius = 15f, center = pivot)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .offset(x = (-6).dp, y = 6.dp)
                                    .size(108.dp)
                                    .rotate(-12f)
                                    .clip(KhatamShapePreview)
                                    .background(spec.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(faNum(142), fontFamily = displayFa, fontSize = 32.sp, color = NowruzPreview.Ink)
                                    Text("پخش", fontFamily = bodyFa, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NowruzPreview.Ink)
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "مرغ سحر",
                            fontFamily = displayFa,
                            fontSize = 48.sp,
                            lineHeight = lh(48.sp),
                            color = spec.ink,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "محمدرضا شجریان",
                            fontFamily = bodyFa,
                            fontSize = 18.sp,
                            color = spec.ink.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        // 7 · Personality Trading Card (Sky field + Paper trading card with Ink border + concentric rings + heat-strip)
        run {
            val spec = NowruzPreview.Spec(NowruzPreview.Sky, NowruzPreview.Ink, NowruzPreview.Paper)
            renderFrame("wrapped_v2_07_personality.png") {
                PosterFrame(spec, 6, bodyFont = bodyFa) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(top = 110.dp, start = 26.dp, end = 26.dp, bottom = 44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Kicker("حال‌وهوای موسیقی تو", spec, bodyFa)
                        Spacer(Modifier.weight(1f))
                        Surface(
                            shape = RoundedCornerShape(32.dp),
                            color = NowruzPreview.Paper,
                            shadowElevation = 14.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.75f)
                                .rotate(-2f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(2.5.dp, NowruzPreview.Ink, RoundedCornerShape(24.dp))
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val rng = Random(18420L + 4120 * 31L)
                                    val cx = size.width / 2f
                                    val cy = size.height * 0.36f
                                    for (ring in 1..7) {
                                        val baseR = size.minDimension * (0.07f + ring * 0.058f)
                                        val path = Path()
                                        val pts = 80
                                        for (i in 0..pts) {
                                            val th = (i.toFloat() / pts) * 2f * PI
                                            val wob = sin(th * (3 + ring % 4) + rng.nextFloat() * 0.1f) * (9f + ring * 2.4f)
                                            val r = baseR + wob.toFloat()
                                            val x = cx + cos(th).toFloat() * r
                                            val y = cy + sin(th).toFloat() * r
                                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                        }
                                        path.close()
                                        drawPath(path, spec.bg.copy(alpha = 0.95f - ring * 0.08f), style = Stroke(width = 6f))
                                    }
                                    // holographic sheen
                                    val sx = size.width * 0.52f
                                    drawRect(
                                        brush = Brush.linearGradient(
                                            colors = listOf(Color.Transparent, NowruzPreview.Rose.copy(alpha = 0.28f), NowruzPreview.Sky.copy(alpha = 0.28f), Color.Transparent),
                                            start = Offset(sx - 160f, 0f),
                                            end = Offset(sx + 160f, size.height)
                                        )
                                    )
                                }
                                Column(
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "جغد شب",
                                        fontFamily = displayFa,
                                        fontSize = 50.sp,
                                        lineHeight = lh(50.sp),
                                        color = NowruzPreview.Ink,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "با تاریک شدن هوا زنده می‌شوی و نیمه‌شب‌ها را با موسیقی پر می‌کنی.",
                                        fontFamily = bodyFa,
                                        fontSize = 14.sp,
                                        color = NowruzPreview.Ink.copy(alpha = 0.78f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
                            val cols = 53; val rows = 7; val gap = 3.2f
                            val cw = (size.width - gap * (cols - 1)) / cols
                            val ch = (size.height - gap * (rows - 1)) / rows
                            val rng = Random(77)
                            for (c in 0 until cols) {
                                for (r in 0 until rows) {
                                    val v = rng.nextFloat()
                                    val col = if (v < 0.25f) NowruzPreview.Ink.copy(alpha = 0.14f)
                                    else NowruzPreview.Ink.copy(alpha = 0.35f + v * 0.65f)
                                    drawRoundRect(col, Offset(c * (cw + gap), r * (ch + gap)), Size(cw, ch), androidx.compose.ui.geometry.CornerRadius(2.5f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8 · Shareable Summary Poster (Indigo framing Paper poster card with Khatam corners)
        run {
            val spec = NowruzPreview.Spec(NowruzPreview.Indigo, NowruzPreview.Paper, NowruzPreview.Saffron)
            val accent = NowruzPreview.Sky
            renderFrame("wrapped_v2_08_poster.png") {
                PosterFrame(spec, 7, bodyFont = bodyFa) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(top = 104.dp, start = 22.dp, end = 22.dp, bottom = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(30.dp))
                                .background(NowruzPreview.Paper)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawKhatam(Offset(0f, 0f), size.width * 0.30f, NowruzPreview.Saffron.copy(alpha = 0.55f))
                                drawKhatam(Offset(size.width, size.height), size.width * 0.22f, accent.copy(alpha = 0.42f))
                                drawKhatam(Offset(size.width, 0f), size.width * 0.12f, NowruzPreview.Ink.copy(alpha = 0.10f), strokeWidth = 4f)
                            }
                            Column(
                                modifier = Modifier.fillMaxSize().padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "لوگاریتم — ۱۴۰۵",
                                    fontFamily = displayFa,
                                    fontSize = 26.sp,
                                    color = NowruzPreview.Ink
                                )
                                Spacer(Modifier.height(14.dp))
                                ArtPlaceholder(
                                    shape = RoundedCornerShape(22.dp),
                                    tint = accent,
                                    modifier = Modifier
                                        .fillMaxWidth(0.60f)
                                        .aspectRatio(1f)
                                        .border(3.dp, NowruzPreview.Ink, RoundedCornerShape(22.dp))
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = faNum(18420),
                                    fontFamily = displayFa,
                                    fontSize = 76.sp,
                                    lineHeight = lh(76.sp),
                                    color = NowruzPreview.Ink,
                                    maxLines = 1
                                )
                                Text(
                                    text = "دقیقه · جغد شب",
                                    fontFamily = bodyFa,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NowruzPreview.Ink.copy(alpha = 0.80f)
                                )
                                Spacer(Modifier.weight(1f))
                                listOf(
                                    "مرغ سحر — محمدرضا شجریان",
                                    "بهار دلنشین — غلامحسین بنان",
                                    "نوا — حسین علیزاده"
                                ).forEachIndexed { i, line ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            faNum(i + 1),
                                            fontFamily = displayFa,
                                            fontSize = 22.sp,
                                            color = NowruzPreview.Anar,
                                            modifier = Modifier.width(30.dp)
                                        )
                                        Text(
                                            line,
                                            fontFamily = bodyFa,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NowruzPreview.Ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "LogaRhythm",
                                    fontFamily = displayEn,
                                    fontSize = 13.sp,
                                    letterSpacing = 3.sp,
                                    color = NowruzPreview.Ink.copy(alpha = 0.62f)
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {},
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NowruzPreview.Saffron,
                                    contentColor = NowruzPreview.Ink
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("اشتراک پوستر", fontFamily = bodyFa, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = {}, shape = RoundedCornerShape(16.dp)) {
                                Icon(Icons.Filled.Download, contentDescription = null, tint = NowruzPreview.Paper, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("ذخیره تصویر", fontFamily = bodyFa, color = NowruzPreview.Paper)
                            }
                        }
                    }
                }
            }
        }
    }
}
