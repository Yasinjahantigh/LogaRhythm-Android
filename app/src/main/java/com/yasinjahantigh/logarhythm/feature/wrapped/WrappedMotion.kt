package com.yasinjahantigh.logarhythm.feature.wrapped

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedArchetype
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

object WrappedPalette {
    val Ink = Color(0xFF0E1013)
    val InkAmber = Color(0xFF3A2100)
    val Ember = Color(0xFFF4B266)
    val EmberDeep = Color(0xFFD9772E)
    val Sage = Color(0xFFA8CFB5)
    val Cream = Color(0xFFF6F1E9)
    val TealInk = Color(0xFF0B1A17)
    val TealDeep = Color(0xFF153730)
    val Oxblood = Color(0xFF2A0F0C)
    val OxbloodSoft = Color(0xFF4D1E16)
    val Midnight = Color(0xFF0D1020)
    val MidnightSoft = Color(0xFF1C2344)
    val SurfaceGlass = Color(0x26FFFFFF)
    val BorderGlass = Color(0x30FFFFFF)
    val MutedCream = Color(0xB8F6F1E9)

    fun accentFor(archetype: WrappedArchetype): Color = when (archetype) {
        WrappedArchetype.NIGHT_OWL -> Color(0xFF8FB4FF)
        WrappedArchetype.EARLY_BIRD -> Ember
        WrappedArchetype.LOYALIST -> Color(0xFFE97F62)
        WrappedArchetype.EXPLORER -> Sage
        WrappedArchetype.MARATHONER -> Color(0xFFD8B4FE)
        WrappedArchetype.STEADY -> Cream
    }

    fun backdropForChapter(index: Int): Pair<Color, Color> = when (index % 4) {
        0 -> Ink to InkAmber
        1 -> TealInk to TealDeep
        2 -> Oxblood to OxbloodSoft
        else -> Midnight to MidnightSoft
    }
}

val WrappedFaFontFamily = FontFamily(
    Font(R.font.vazirmatn_light, FontWeight.Light),
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_semibold, FontWeight.SemiBold),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

val WrappedDisplayEnFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Bold)
)

fun isReducedMotion(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

fun formatWrappedNumber(value: Number, isPersian: Boolean): String {
    val locale = if (isPersian) Locale("fa", "IR") else Locale.US
    return runCatching { NumberFormat.getIntegerInstance(locale).format(value) }
        .getOrDefault(value.toString())
}

fun formatWrappedHour(hour: Int, isPersian: Boolean): String {
    val h = hour.coerceIn(0, 23)
    val formatted = String.format(Locale.US, "%02d:00", h)
    return if (isPersian) formatted.map { ch -> if (ch in '0'..'9') ('۰' + (ch - '0')) else ch }.joinToString("") else formatted
}

/**
 * Builds the LogaRhythm signature waveform path from docs/icon.svg (scaled to given box).
 */
fun buildLogaRhythmWaveformPath(width: Float, height: Float): Path {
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

@Composable
fun DriftingWrappedBackdrop(
    topColor: Color,
    bottomColor: Color,
    accentGlow: Color,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val drift = if (reducedMotion) 0.5f else {
        val inf = rememberInfiniteTransition(label = "bg_drift")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(9000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "drift_val"
        )
        v
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(topColor, bottomColor, WrappedPalette.Ink),
                startY = 0f,
                endY = size.height
            )
        )
        val cx = size.width * (0.25f + 0.5f * drift)
        val cy = size.height * (0.18f + 0.14f * drift)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentGlow.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(cx, cy),
                radius = size.maxDimension * 0.65f
            ),
            center = Offset(cx, cy),
            radius = size.maxDimension * 0.65f
        )
        val cx2 = size.width * (0.85f - 0.5f * drift)
        val cy2 = size.height * (0.82f - 0.12f * drift)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(WrappedPalette.Sage.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(cx2, cy2),
                radius = size.maxDimension * 0.55f
            ),
            center = Offset(cx2, cy2),
            radius = size.maxDimension * 0.55f
        )
    }
}

@Composable
fun EmberParticlesLayer(
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    count: Int = 22
) {
    if (reducedMotion) return
    val seeds = remember(count) {
        val rng = Random(1405)
        List(count) {
            Triple(
                rng.nextFloat(),
                rng.nextFloat(),
                2f + rng.nextFloat() * 4.2f
            )
        }
    }
    val inf = rememberInfiniteTransition(label = "ember_rise")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing)),
        label = "ember_phase"
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        seeds.forEachIndexed { idx, (xFrac, yOffset, radius) ->
            val t = (phase + yOffset) % 1f
            val y = size.height * (1.05f - t * 1.15f)
            val sway = sin((t * 2f * PI + idx).toDouble()).toFloat() * 14f
            val alpha = sin((t * PI).toDouble()).toFloat().coerceIn(0f, 1f) * 0.45f
            drawCircle(
                color = if (idx % 3 == 0) WrappedPalette.Sage.copy(alpha = alpha * 0.8f) else WrappedPalette.Ember.copy(alpha = alpha),
                radius = radius,
                center = Offset(xFrac * size.width + sway, y)
            )
        }
    }
}

/**
 * Gently swaying sage "sabzeh" blades rising from the bottom edge in Jalali Nowruz mode.
 */
@Composable
fun SabzehBladesLayer(
    growth: Float,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val sway = if (reducedMotion) 0f else {
        val inf = rememberInfiniteTransition(label = "sabzeh_sway")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
            label = "sway_phase"
        )
        v
    }
    val blades = remember {
        val rng = Random(405)
        List(26) { i ->
            val x = (i + rng.nextFloat() * 0.7f) / 26f
            val h = 0.08f + rng.nextFloat() * 0.14f
            val bend = (rng.nextFloat() - 0.5f) * 48f
            Triple(x, h, bend)
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val g = growth.coerceIn(0f, 1f)
        if (g <= 0.01f) return@Canvas
        blades.forEachIndexed { idx, (xFrac, hFrac, bend) ->
            val baseX = xFrac * size.width
            val baseY = size.height + 6f
            val h = size.height * hFrac * g
            val dynamicBend = bend + sin((sway + idx * 0.55f).toDouble()).toFloat() * 14f
            val path = Path().apply {
                moveTo(baseX, baseY)
                quadraticTo(
                    baseX + dynamicBend * 0.45f,
                    baseY - h * 0.55f,
                    baseX + dynamicBend,
                    baseY - h
                )
            }
            drawPath(
                path = path,
                color = Nowruz.Sabz.copy(alpha = 0.42f + (idx % 3) * 0.18f),
                style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}
