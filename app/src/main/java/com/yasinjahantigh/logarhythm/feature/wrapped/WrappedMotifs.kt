package com.yasinjahantigh.logarhythm.feature.wrapped

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateDraw
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the engraved 12-petal Persepolis Lotus Rosette (گلِ لوتوس دوازده‌پرِ تخت‌جمشید).
 * Twelve symmetric petals naturally echo the twelve months of the solar year.
 */
fun DrawScope.drawPersepolisLotus(
    center: Offset,
    radius: Float,
    color: Color,
    petals: Int = 12,
    strokePx: Float = 1.6f,
    rotationDeg: Float = 0f
) {
    rotateDraw(degrees = rotationDeg, pivot = center) {
        drawCircle(color.copy(alpha = 0.24f), radius = radius * 1.12f, center = center, style = Stroke(strokePx))
        drawCircle(
            color.copy(alpha = 0.16f),
            radius = radius * 1.02f,
            center = center,
            style = Stroke(strokePx, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f)))
        )

        val innerStart = radius * 0.20f
        val petalLen = radius * 0.96f
        val petalWid = radius * 0.22f
        val petalPath = Path().apply {
            moveTo(center.x, center.y - innerStart)
            cubicTo(
                center.x - petalWid, center.y - radius * 0.56f,
                center.x - petalWid * 0.72f, center.y - petalLen * 0.86f,
                center.x, center.y - petalLen
            )
            cubicTo(
                center.x + petalWid * 0.72f, center.y - petalLen * 0.86f,
                center.x + petalWid, center.y - radius * 0.56f,
                center.x, center.y - innerStart
            )
            close()
        }

        val step = 360f / petals
        for (i in 0 until petals) {
            rotateDraw(degrees = i * step, pivot = center) {
                drawPath(petalPath, color.copy(alpha = 0.42f), style = Stroke(strokePx))
            }
        }

        drawCircle(color.copy(alpha = 0.56f), radius = innerStart, center = center, style = Stroke(strokePx))
        drawCircle(color.copy(alpha = 0.72f), radius = radius * 0.08f, center = center)
    }
}

/**
 * Whisper-thin stepped Achaemenid merlon (کنگره پله‌ای هخامنشی) horizontal rule.
 */
fun DrawScope.drawAchaemenidMerlon(
    y: Float,
    color: Color,
    stepPx: Float = 28f,
    heightPx: Float = 6f,
    strokePx: Float = 1.2f
) {
    val path = Path().apply {
        moveTo(0f, y)
        var x = 0f
        while (x < size.width) {
            lineTo(x, y - heightPx)
            lineTo(x + stepPx * 0.35f, y - heightPx)
            lineTo(x + stepPx * 0.35f, y - heightPx * 2f)
            lineTo(x + stepPx * 0.65f, y - heightPx * 2f)
            lineTo(x + stepPx * 0.65f, y - heightPx)
            lineTo(x + stepPx, y - heightPx)
            lineTo(x + stepPx, y)
            x += stepPx
            lineTo(x + stepPx * 0.55f, y)
            x += stepPx * 0.55f
        }
    }
    drawPath(path, color = color, style = Stroke(strokePx))
}

@Composable
fun PersepolisLotusLayer(
    color: Color,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    radiusFraction: Float = 0.36f,
    verticalBias: Float = 0.54f
) {
    val rot = if (reducedMotion) 0f else {
        val inf = rememberInfiniteTransition(label = "lotus_spin")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(64_000, easing = LinearEasing), RepeatMode.Restart),
            label = "lotus_rot"
        )
        v
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val c = Offset(size.width / 2f, size.height * verticalBias)
        drawPersepolisLotus(
            center = c,
            radius = size.minDimension * radiusFraction,
            color = color,
            petals = 12,
            strokePx = 1.5f,
            rotationDeg = rot
        )
    }
}

@Composable
fun MerlonHairlineBorder(
    color: Color,
    modifier: Modifier = Modifier,
    topYDp: Float = 90f,
    bottomInsetDp: Float = 0f
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val topY = topYDp * density
        drawAchaemenidMerlon(y = topY, color = color.copy(alpha = 0.16f), stepPx = 14f * density, heightPx = 3f * density, strokePx = 1f * density)
        if (bottomInsetDp > 0f) {
            val botY = size.height - bottomInsetDp * density
            drawAchaemenidMerlon(y = botY, color = color.copy(alpha = 0.20f), stepPx = 16f * density, heightPx = 4f * density, strokePx = 1f * density)
        }
    }
}

/**
 * Centered 3-diamond cuneiform-inspired architectural divider.
 */
@Composable
fun CuneiformDiamondDivider(
    lineColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(lineColor))
        Box(Modifier.size(7.dp).rotate(45f).border(1.dp, accentColor))
        Box(Modifier.size(5.dp).rotate(45f).background(accentColor))
        Box(Modifier.size(7.dp).rotate(45f).border(1.dp, accentColor))
        Box(Modifier.weight(1f).height(1.dp).background(lineColor))
    }
}

/**
 * Minimal 24-hour orbital astrolabe dial with subtle Persepolis dotted inner ring.
 */
fun DrawScope.drawMinimalAstrolabe(
    center: Offset,
    innerR: Float,
    maxRayLen: Float,
    values: List<Float>,
    peakIndex: Int,
    accentColor: Color,
    secondaryColor: Color,
    lineColor: Color,
    progress: Float
) {
    drawCircle(lineColor, radius = innerR + maxRayLen + 14f, center = center, style = Stroke(1.4f))
    drawCircle(
        accentColor.copy(alpha = 0.20f),
        radius = innerR + maxRayLen * 0.78f,
        center = center,
        style = Stroke(1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 9f)))
    )
    drawCircle(lineColor, radius = innerR, center = center, style = Stroke(1.6f))

    val n = values.size
    for (i in 0 until n) {
        val ang = ((i.toFloat() / n) * 360f - 90f) * (PI / 180f).toFloat()
        val isPeak = i == peakIndex
        val isNight = i >= 20 || i <= 1
        val len = (10f + maxRayLen * values[i].coerceIn(0f, 1f)) * progress
        val p1 = Offset(center.x + cos(ang) * (innerR + 6f), center.y + sin(ang) * (innerR + 6f))
        val p2 = Offset(center.x + cos(ang) * (innerR + 6f + len), center.y + sin(ang) * (innerR + 6f + len))
        val col = when {
            isPeak -> accentColor
            isNight -> secondaryColor.copy(alpha = 0.72f)
            else -> lineColor.copy(alpha = 0.85f)
        }
        drawLine(
            color = col,
            start = p1,
            end = p2,
            strokeWidth = if (isPeak) 5f else 2.6f,
            cap = StrokeCap.Round
        )
        if (isPeak && progress > 0.7f) {
            drawCircle(accentColor, radius = 6.5f, center = p2)
        }
    }
}

fun rectOf(size: Size): Rect = Rect(Offset.Zero, size)
