package com.yasinjahantigh.logarhythm.desktop.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * LogaRhythm's signature palette: "Ink & Ember" + dynamic HSL album-art scheme generator
 * matching the Android application without any Android framework dependency.
 */
val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFF4B266),
    onPrimary = Color(0xFF3A2100),
    primaryContainer = Color(0xFF5E3A0C),
    onPrimaryContainer = Color(0xFFFFDDB5),
    inversePrimary = Color(0xFF8A4F00),

    secondary = Color(0xFFB9C8D6),
    onSecondary = Color(0xFF22323F),
    secondaryContainer = Color(0xFF33424F),
    onSecondaryContainer = Color(0xFFD5E4F3),

    tertiary = Color(0xFFA8CFB5),
    onTertiary = Color(0xFF123824),
    tertiaryContainer = Color(0xFF2C4F3A),
    onTertiaryContainer = Color(0xFFC3EBD0),

    background = Color(0xFF0E1013),
    onBackground = Color(0xFFE8E4DC),
    surface = Color(0xFF0E1013),
    onSurface = Color(0xFFE8E4DC),
    surfaceVariant = Color(0xFF3A3A3D),
    onSurfaceVariant = Color(0xFFC2BDB3),
    surfaceTint = Color(0xFFF4B266),
    inverseSurface = Color(0xFFE8E4DC),
    inverseOnSurface = Color(0xFF2F3033),

    surfaceDim = Color(0xFF0E1013),
    surfaceBright = Color(0xFF2A2D33),
    surfaceContainerLowest = Color(0xFF0A0C0E),
    surfaceContainerLow = Color(0xFF15181C),
    surfaceContainer = Color(0xFF191C21),
    surfaceContainerHigh = Color(0xFF202429),
    surfaceContainerHighest = Color(0xFF2A2E34),

    outline = Color(0xFF8C877E),
    outlineVariant = Color(0xFF3F3C37),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val OledColorScheme = DarkColorScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF242424),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF060606),
    surfaceContainer = Color(0xFF0B0B0B),
    surfaceContainerHigh = Color(0xFF121212),
    surfaceContainerHighest = Color(0xFF181818),
    surfaceVariant = Color(0xFF1F1F1F),
    outlineVariant = Color(0xFF2A2A2A),
    inverseSurface = Color(0xFFE8E4DC)
)

val LightColorScheme = lightColorScheme(
    primary = Color(0xFF8A4F00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDB5),
    onPrimaryContainer = Color(0xFF2C1700),
    inversePrimary = Color(0xFFF4B266),

    secondary = Color(0xFF4A6174),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE5FA),
    onSecondaryContainer = Color(0xFF041E30),

    tertiary = Color(0xFF3F6A50),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC1EFD0),
    onTertiaryContainer = Color(0xFF00210F),

    background = Color(0xFFFBF8F2),
    onBackground = Color(0xFF1D1B17),
    surface = Color(0xFFFBF8F2),
    onSurface = Color(0xFF1D1B17),
    surfaceVariant = Color(0xFFE9E2D3),
    onSurfaceVariant = Color(0xFF4C4639),
    surfaceTint = Color(0xFF8A4F00),
    inverseSurface = Color(0xFF32302B),
    inverseOnSurface = Color(0xFFF6F0E7),

    surfaceDim = Color(0xFFDDD9D1),
    surfaceBright = Color(0xFFFBF8F2),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F2EA),
    surfaceContainer = Color(0xFFF1ECE3),
    surfaceContainerHigh = Color(0xFFEBE6DC),
    surfaceContainerHighest = Color(0xFFE5E0D6),

    outline = Color(0xFF7E7667),
    outlineVariant = Color(0xFFD0C9B9),

    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val DefaultDesktopShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

fun getDesktopShapes(cornerRoundness: String): Shapes = when (cornerRoundness) {
    "soft" -> Shapes(
        extraSmall = RoundedCornerShape(12.dp),
        small = RoundedCornerShape(18.dp),
        medium = RoundedCornerShape(26.dp),
        large = RoundedCornerShape(36.dp),
        extraLarge = RoundedCornerShape(48.dp)
    )
    "sharp" -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(10.dp),
        large = RoundedCornerShape(14.dp),
        extraLarge = RoundedCornerShape(18.dp)
    )
    else -> DefaultDesktopShapes
}

private fun tone(hue: Float, saturation: Float, lightness: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255),
        green = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255),
        blue = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
    )
}

internal fun rgbToHsl(argb: Int): FloatArray {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = max(r, max(g, b))
    val min = min(r, min(g, b))
    val d = max - min
    val l = (max + min) / 2f
    val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
    val h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    return floatArrayOf((h + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

fun generateDynamicSchemeFromSeed(seed: Color, isDark: Boolean): ColorScheme {
    val hsl = rgbToHsl(seed.toArgb())
    val hue = hsl[0]
    val sat = hsl[1].coerceIn(0.32f, 0.85f)
    val secondaryHue = hue
    val tertiaryHue = (hue + 36f) % 360f

    return if (isDark) {
        val accentSat = sat.coerceIn(0.42f, 0.84f)
        val primary = tone(hue, accentSat, 0.76f)
        val surface = tone(hue, 0.06f, 0.065f)
        darkColorScheme(
            primary = primary,
            onPrimary = tone(hue, accentSat, 0.10f),
            primaryContainer = tone(hue, (accentSat * 0.55f).coerceIn(0.22f, 0.45f), 0.22f),
            onPrimaryContainer = tone(hue, accentSat, 0.92f),
            secondary = tone(secondaryHue, accentSat * 0.65f, 0.78f),
            onSecondary = tone(secondaryHue, accentSat * 0.50f, 0.12f),
            secondaryContainer = tone(secondaryHue, (accentSat * 0.30f).coerceIn(0.12f, 0.32f), 0.20f),
            onSecondaryContainer = Color(0xFFF0F0F2),
            tertiary = tone(tertiaryHue, accentSat * 0.55f, 0.76f),
            onTertiary = tone(tertiaryHue, accentSat * 0.45f, 0.14f),
            tertiaryContainer = tone(tertiaryHue, (accentSat * 0.30f).coerceIn(0.12f, 0.32f), 0.22f),
            onTertiaryContainer = Color(0xFFF0F0F2),
            surface = surface,
            background = surface,
            onSurface = Color(0xFFF2F2F4),
            onBackground = Color(0xFFF2F2F4),
            surfaceVariant = tone(hue, 0.08f, 0.17f),
            onSurfaceVariant = Color(0xFFB8BCC2),
            surfaceTint = primary,
            surfaceDim = surface,
            surfaceBright = tone(hue, 0.07f, 0.18f),
            surfaceContainerLowest = tone(hue, 0.05f, 0.04f),
            surfaceContainerLow = tone(hue, 0.06f, 0.085f),
            surfaceContainer = tone(hue, 0.06f, 0.11f),
            surfaceContainerHigh = tone(hue, 0.07f, 0.14f),
            surfaceContainerHighest = tone(hue, 0.08f, 0.175f),
            outline = tone(hue, 0.06f, 0.48f),
            outlineVariant = tone(hue, 0.06f, 0.24f)
        )
    } else {
        val primary = tone(hue, sat, 0.38f)
        val surface = tone(hue, 0.08f, 0.98f)
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = tone(hue, sat, 0.88f),
            onPrimaryContainer = tone(hue, sat, 0.14f),
            secondary = tone(secondaryHue, sat * 0.55f, 0.40f),
            onSecondary = Color.White,
            secondaryContainer = tone(secondaryHue, sat * 0.32f, 0.90f),
            onSecondaryContainer = tone(secondaryHue, sat * 0.45f, 0.16f),
            tertiary = tone(tertiaryHue, sat * 0.45f, 0.38f),
            onTertiary = Color.White,
            tertiaryContainer = tone(tertiaryHue, sat * 0.32f, 0.90f),
            onTertiaryContainer = tone(tertiaryHue, sat * 0.45f, 0.16f),
            surface = surface,
            background = surface,
            onSurface = Color(0xFF1B1B1B),
            onBackground = Color(0xFF1B1B17),
            surfaceVariant = tone(hue, 0.10f, 0.90f),
            onSurfaceVariant = Color(0xFF444746),
            surfaceTint = primary,
            surfaceDim = tone(hue, 0.06f, 0.87f),
            surfaceBright = surface,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = tone(hue, 0.08f, 0.96f),
            surfaceContainer = tone(hue, 0.08f, 0.94f),
            surfaceContainerHigh = tone(hue, 0.08f, 0.92f),
            surfaceContainerHighest = tone(hue, 0.08f, 0.90f),
            outline = tone(hue, 0.06f, 0.46f),
            outlineVariant = tone(hue, 0.08f, 0.82f)
        )
    }
}

fun ColorScheme.withBlackSurfaces(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF242424),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF060606),
    surfaceContainer = Color(0xFF0B0B0B),
    surfaceContainerHigh = Color(0xFF121212),
    surfaceContainerHighest = Color(0xFF181818),
    surfaceVariant = Color(0xFF1F1F1F),
    outlineVariant = Color(0xFF2A2A2A)
)

data class CuratedThemePreset(
    val id: String,
    val labelKey: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val surfaceHex: Long,
    val isDark: Boolean,
    val amoled: Boolean = false
) {
    fun toColorScheme(): ColorScheme {
        val base = generateDynamicSchemeFromSeed(Color(primaryHex), isDark = isDark)
        val tinted = base.copy(
            secondary = Color(secondaryHex),
            surface = Color(surfaceHex),
            background = Color(surfaceHex)
        )
        return if (amoled) tinted.withBlackSurfaces() else tinted
    }
}

object DesktopThemePresets {
    const val DEFAULT_ID = "midnight_emerald"

    val all: List<CuratedThemePreset> = listOf(
        CuratedThemePreset("midnight_emerald", "midnight_emerald", 0xFF34D399, 0xFF6EE7B7, 0xFF0B1110, true),
        CuratedThemePreset("sunset_ember", "sunset_ember", 0xFFFF784F, 0xFFFBBF24, 0xFF140D0B, true),
        CuratedThemePreset("oceanic_abyss", "oceanic_abyss", 0xFF38BDF8, 0xFF818CF8, 0xFF0A111A, true),
        CuratedThemePreset("cyber_neon", "cyber_neon", 0xFFE879F9, 0xFF22D3EE, 0xFF000000, true, amoled = true),
        CuratedThemePreset("nord_frost", "nord_frost", 0xFF88C0D0, 0xFF81A1C1, 0xFF12161E, true),
        CuratedThemePreset("velvet_violet", "velvet_violet", 0xFFA78BFA, 0xFFF472B6, 0xFF110D18, true),
        CuratedThemePreset("rose_quartz", "rose_quartz", 0xFFFB7185, 0xFFFDA4AF, 0xFF160E11, true),
        CuratedThemePreset("mocha_espresso", "mocha_espresso", 0xFFD9A066, 0xFFC48B52, 0xFF15110E, true),
        CuratedThemePreset("sakura_daylight", "sakura_daylight", 0xFFD64576, 0xFF8B5CF6, 0xFFFFF7F9, false),
        CuratedThemePreset("solar_paper", "solar_paper", 0xFFB45309, 0xFF0F766E, 0xFFFDF8EE, false)
    )

    fun byId(id: String?): CuratedThemePreset =
        all.firstOrNull { it.id == id } ?: all.first()
}

object DesktopArtworkColorExtractor {
    private val cache = ConcurrentHashMap<String, Color>()

    fun resolveLocalFile(uriOrPath: String): File? {
        val raw = uriOrPath.trim()
        if (raw.isBlank()) return null
        if (raw.startsWith("file:", ignoreCase = true)) {
            return runCatching { File(java.net.URI(raw)) }.getOrNull()
                ?: runCatching {
                    File(raw.removePrefix("file:///").removePrefix("file:/"))
                }.getOrNull()
        }
        return File(raw)
    }

    fun extractFromUriOrPath(uriOrPath: String?): Color? {
        val raw = uriOrPath?.trim()?.takeIf { it.isNotBlank() } ?: return null
        cache[raw]?.let { return it }
        val file = resolveLocalFile(raw) ?: return null
        if (!file.isFile) return null
        val extracted = runCatching {
            val img = ImageIO.read(file)
            if (img != null) {
                extractDominantColor(img)
            } else {
                extractDominantColorFromBytes(file.readBytes())
            }
        }.getOrNull() ?: return null
        if (cache.size > 256) cache.clear()
        cache[raw] = extracted
        return extracted
    }

    private fun extractDominantColorFromBytes(bytes: ByteArray): Color? {
        val skiaImg = runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes) }.getOrNull() ?: return null
        return try {
            val w = skiaImg.width.coerceAtLeast(1)
            val h = skiaImg.height.coerceAtLeast(1)
            val bmp = org.jetbrains.skia.Bitmap()
            bmp.allocN32Pixels(w, h)
            if (!skiaImg.readPixels(bmp, 0, 0)) return null
            val stepX = (w / 24).coerceAtLeast(1)
            val stepY = (h / 24).coerceAtLeast(1)
            val buckets = HashMap<Int, Pair<Double, Int>>()
            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val argb = bmp.getColor(x, y)
                    val a = (argb ushr 24) and 0xFF
                    if (a >= 128) {
                        val hsl = rgbToHsl(argb)
                        val sat = hsl[1]
                        val light = hsl[2]
                        if (light in 0.08f..0.92f) {
                            val hueBucket = ((hsl[0] / 15f).toInt()) and 0x1F
                            val satBucket = ((sat * 4f).toInt()).coerceIn(0, 3)
                            val key = (hueBucket shl 2) or satBucket
                            val weight = 0.25 + sat * 2.2 - abs(light - 0.5f) * 0.6
                            val prev = buckets[key]
                            buckets[key] = if (prev == null) weight to argb else (prev.first + weight) to prev.second
                        }
                    }
                    x += stepX
                }
                y += stepY
            }
            val best = buckets.maxByOrNull { it.value.first }?.value?.second ?: return null
            Color(best)
        } finally {
            skiaImg.close()
        }
    }

    fun extractDominantColor(image: BufferedImage): Color? {
        val w = image.width.coerceAtLeast(1)
        val h = image.height.coerceAtLeast(1)
        val stepX = (w / 24).coerceAtLeast(1)
        val stepY = (h / 24).coerceAtLeast(1)
        val buckets = HashMap<Int, Pair<Double, Int>>()

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val argb = image.getRGB(x, y)
                val a = (argb ushr 24) and 0xFF
                if (a >= 128) {
                    val hsl = rgbToHsl(argb)
                    val sat = hsl[1]
                    val light = hsl[2]
                    if (light in 0.08f..0.92f) {
                        val hueBucket = ((hsl[0] / 15f).toInt()) and 0x1F
                        val satBucket = ((sat * 4f).toInt()).coerceIn(0, 3)
                        val key = (hueBucket shl 2) or satBucket
                        val weight = 0.25 + sat * 2.2 - abs(light - 0.5f) * 0.6
                        val prev = buckets[key]
                        buckets[key] = if (prev == null) weight to argb else (prev.first + weight) to prev.second
                    }
                }
                x += stepX
            }
            y += stepY
        }
        val best = buckets.maxByOrNull { it.value.first }?.value?.second ?: return null
        return Color(best)
    }
}
