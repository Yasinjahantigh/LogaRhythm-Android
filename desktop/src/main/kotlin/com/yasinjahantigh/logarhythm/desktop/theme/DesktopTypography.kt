package com.yasinjahantigh.logarhythm.desktop.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import java.util.concurrent.ConcurrentHashMap

private val RoomyLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

private val fontFamilyCache = ConcurrentHashMap<String, Pair<FontFamily, FontFamily>>()

private fun loadResourceFontBytes(resourcePath: String): ByteArray? =
    DesktopFonts::class.java.getResourceAsStream(resourcePath)?.use { it.readBytes() }

private fun loadFontOrNull(
    resourcePath: String,
    weight: FontWeight
): androidx.compose.ui.text.font.Font? {
    val bytes = loadResourceFontBytes(resourcePath) ?: return null
    return Font(
        identity = "$resourcePath:${weight.weight}",
        data = bytes,
        weight = weight
    )
}

object DesktopFonts {
    val Vazirmatn: FontFamily by lazy {
        val loaded = listOfNotNull(
            loadFontOrNull("/fonts/vazirmatn_light.ttf", FontWeight.Light),
            loadFontOrNull("/fonts/vazirmatn_regular.ttf", FontWeight.Normal),
            loadFontOrNull("/fonts/vazirmatn_medium.ttf", FontWeight.Medium),
            loadFontOrNull("/fonts/vazirmatn_semibold.ttf", FontWeight.SemiBold),
            loadFontOrNull("/fonts/vazirmatn_bold.ttf", FontWeight.Bold)
        )
        if (loaded.isEmpty()) FontFamily.SansSerif else FontFamily(loaded)
    }

    private fun pairedFamily(
        latinPath: String,
        persianRegularPath: String,
        persianBoldPath: String
    ): Pair<FontFamily, FontFamily> {
        val regFonts = listOfNotNull(
            loadFontOrNull(latinPath, FontWeight.Normal),
            loadFontOrNull(persianRegularPath, FontWeight.Normal),
            loadFontOrNull(persianRegularPath, FontWeight.Medium)
        )
        val boldFonts = listOfNotNull(
            loadFontOrNull(latinPath, FontWeight.Bold),
            loadFontOrNull(persianBoldPath, FontWeight.Bold),
            loadFontOrNull(persianBoldPath, FontWeight.SemiBold)
        )
        val reg = if (regFonts.isEmpty()) Vazirmatn else FontFamily(regFonts)
        val bold = if (boldFonts.isEmpty()) Vazirmatn else FontFamily(boldFonts)
        return reg to bold
    }

    fun resolveFamilies(appFont: String): Pair<FontFamily, FontFamily> {
        val key = normalizeFontKey(appFont)
        if (key == "system") return FontFamily.Default to FontFamily.Default
        if (key == "vazirmatn") return Vazirmatn to Vazirmatn
        return fontFamilyCache.getOrPut(key) {
            when (key) {
                "jakarta_vazir" -> pairedFamily(
                    "/fonts/plus_jakarta_sans.ttf",
                    "/fonts/vazirmatn_regular.ttf",
                    "/fonts/vazirmatn_bold.ttf"
                )
                "space_kufi" -> pairedFamily(
                    "/fonts/space_grotesk.ttf",
                    "/fonts/noto_kufi_arabic.ttf",
                    "/fonts/noto_kufi_arabic.ttf"
                )
                "playfair_naskh" -> pairedFamily(
                    "/fonts/playfair_display.ttf",
                    "/fonts/noto_naskh_arabic.ttf",
                    "/fonts/noto_naskh_arabic.ttf"
                )
                "mono" -> pairedFamily(
                    "/fonts/jetbrains_mono.ttf",
                    "/fonts/vazirmatn_regular.ttf",
                    "/fonts/vazirmatn_bold.ttf"
                )
                "lalezar_jakarta" -> pairedFamily(
                    "/fonts/plus_jakarta_sans.ttf",
                    "/fonts/vazirmatn_medium.ttf",
                    "/fonts/lalezar.ttf"
                )
                else -> Vazirmatn to Vazirmatn
            }
        }
    }

    fun normalizeFontKey(raw: String): String = when (raw) {
        "default" -> "vazirmatn"
        "sans" -> "jakarta_vazir"
        "serif" -> "playfair_naskh"
        "mono_lalezar" -> "mono"
        else -> raw
    }
}

private fun desktopStyle(
    weight: FontWeight,
    size: Int,
    line: Int,
    family: FontFamily
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
    lineHeightStyle = RoomyLineHeight
)

fun desktopTypographyForFont(appFont: String = "vazirmatn"): Typography {
    val (regular, bold) = DesktopFonts.resolveFamilies(appFont)
    return Typography(
        displayLarge = desktopStyle(FontWeight.Bold, 44, 54, bold),
        displayMedium = desktopStyle(FontWeight.Bold, 36, 46, bold),
        displaySmall = desktopStyle(FontWeight.Bold, 28, 38, bold),
        headlineLarge = desktopStyle(FontWeight.Bold, 26, 36, bold),
        headlineMedium = desktopStyle(FontWeight.Bold, 22, 30, bold),
        headlineSmall = desktopStyle(FontWeight.SemiBold, 19, 27, bold),
        titleLarge = desktopStyle(FontWeight.Bold, 18, 26, bold),
        titleMedium = desktopStyle(FontWeight.Medium, 15, 22, regular),
        titleSmall = desktopStyle(FontWeight.Medium, 13, 20, regular),
        bodyLarge = desktopStyle(FontWeight.Normal, 15, 23, regular),
        bodyMedium = desktopStyle(FontWeight.Normal, 13, 20, regular),
        bodySmall = desktopStyle(FontWeight.Normal, 12, 17, regular),
        labelLarge = desktopStyle(FontWeight.Medium, 13, 18, regular),
        labelMedium = desktopStyle(FontWeight.Medium, 12, 16, regular),
        labelSmall = desktopStyle(FontWeight.Medium, 11, 15, regular)
    )
}

@Composable
fun LogaRhythmDesktopTheme(
    themeMode: String = "dark",
    themeStyle: String = "ink_ember",
    themePresetId: String = DesktopThemePresets.DEFAULT_ID,
    cornerRoundness: String = "standard",
    appFont: String = "vazirmatn",
    isRtl: Boolean = false,
    seedArtworkColor: Color? = null,
    customAccentColor: Color = Color(0xFFF4B266),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    val selectedPreset = remember(themeStyle, themePresetId) {
        if (themeStyle == "preset") DesktopThemePresets.byId(themePresetId) else null
    }
    val effectiveDark = when (themeStyle) {
        "oled" -> true
        "preset" -> selectedPreset?.isDark ?: true
        else -> darkTheme
    }
    val colorScheme = remember(
        themeStyle,
        selectedPreset,
        effectiveDark,
        seedArtworkColor,
        customAccentColor
    ) {
        val fallback = if (effectiveDark) DarkColorScheme else LightColorScheme
        when (themeStyle) {
            "oled" -> OledColorScheme
            "preset" -> selectedPreset?.toColorScheme() ?: fallback
            "album_art" -> seedArtworkColor?.let { generateDynamicSchemeFromSeed(it, effectiveDark) } ?: fallback
            "custom" -> generateDynamicSchemeFromSeed(customAccentColor, effectiveDark)
            else -> fallback
        }
    }
    val typography = remember(appFont) { desktopTypographyForFont(appFont) }
    val shapes = remember(cornerRoundness) { getDesktopShapes(cornerRoundness) }
    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
