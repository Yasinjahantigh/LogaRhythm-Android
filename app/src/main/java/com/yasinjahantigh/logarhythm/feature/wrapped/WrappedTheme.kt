package com.yasinjahantigh.logarhythm.feature.wrapped

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedArchetype

/**
 * "Persepolis (تختِ جمشید)" minimal design tokens.
 * Carved dark limestone, deep basalt, warm travertine daylight, burnished Achaemenid gold,
 * and muted lapis — alternating dark/light for Vernal Equinox duality.
 */
object Nowruz {
    val Obsidian = Color(0xFF141311)
    val Basalt = Color(0xFF100F0D)
    val Travertine = Color(0xFFEFEADF)
    val Gold = Color(0xFFD6B36E)
    val GoldDark = Color(0xFF8F6E2E)
    val Lapis = Color(0xFF8FA8C6)
    val LapisDark = Color(0xFF405D7C)
    val Copper = Color(0xFFC8957E)
    val Ink = Color(0xFF1C1A16)
    val Paper = Color(0xFFEFEADF)

    // Legacy aliases retained so any shared helper compiles cleanly
    val Indigo = Obsidian
    val Saffron = Gold
    val Sabz = Color(0xFF7CA97A)
    val Firouzeh = Lapis
    val Anar = Copper

    data class Spec(
        val bg: Color,
        val fg: Color,
        val muted: Color,
        val line: Color,
        val chip: Color,
        val pill: Color,
        val accent: Color,
        val accent2: Color,
        val isLight: Boolean
    )

    private val Primary = Spec(
        bg = Obsidian,
        fg = Travertine,
        muted = Travertine.copy(alpha = 0.58f),
        line = Gold.copy(alpha = 0.22f),
        chip = Gold.copy(alpha = 0.06f),
        pill = Color(0xD6141311),
        accent = Gold,
        accent2 = Lapis,
        isLight = false
    )

    private val Alt = Spec(
        bg = Basalt,
        fg = Travertine,
        muted = Travertine.copy(alpha = 0.58f),
        line = Gold.copy(alpha = 0.18f),
        chip = Lapis.copy(alpha = 0.08f),
        pill = Color(0xD6100F0D),
        accent = Gold,
        accent2 = Lapis,
        isLight = false
    )

    private val Contrast = Spec(
        bg = Travertine,
        fg = Ink,
        muted = Ink.copy(alpha = 0.62f),
        line = Ink.copy(alpha = 0.14f),
        chip = GoldDark.copy(alpha = 0.08f),
        pill = Color(0xE6EFEADF),
        accent = GoldDark,
        accent2 = LapisDark,
        isLight = true
    )

    fun specFor(chapter: WrappedChapter, @Suppress("UNUSED_PARAMETER") archetype: WrappedArchetype = WrappedArchetype.STEADY): Spec = when (chapter) {
        WrappedChapter.OPENING -> Primary
        WrappedChapter.FIRST_TRACK -> Alt
        WrappedChapter.TOTAL_MINUTES -> Contrast
        WrappedChapter.SEASONS -> Primary
        WrappedChapter.CLOCK -> Alt
        WrappedChapter.TOP_ARTIST_GUESS -> Primary
        WrappedChapter.TOP_ARTISTS -> Contrast
        WrappedChapter.TOP_SONG_VINYL -> Alt
        WrappedChapter.TOP_SONGS -> Primary
        WrappedChapter.TOP_ALBUM -> Contrast
        WrappedChapter.HABITS -> Alt
        WrappedChapter.MUSICAL_ACTS -> Primary
        WrappedChapter.PERSONALITY -> Alt
        WrappedChapter.SUMMARY_POSTER -> Primary
    }

    /** Clean modern Persian typography (Vazirmatn — zero cartoon display fonts). */
    val DisplayFa: FontFamily = WrappedFaFontFamily

    /** Clean modern Latin display typography. */
    val DisplayEn: FontFamily = FontFamily(
        Font(R.font.space_grotesk, FontWeight.Normal),
        Font(R.font.space_grotesk, FontWeight.Medium),
        Font(R.font.space_grotesk, FontWeight.Bold)
    )

    fun display(isPersian: Boolean): FontFamily = if (isPersian) WrappedFaFontFamily else DisplayEn
    fun body(isPersian: Boolean): FontFamily = if (isPersian) WrappedFaFontFamily else WrappedDisplayEnFontFamily
}
