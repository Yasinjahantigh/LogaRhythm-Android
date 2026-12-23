package com.yasinjahantigh.logarhythm.feature.wrapped

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityPercentiles
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrapped
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrappedArtist
import com.yasinjahantigh.logarhythm.domain.wrapped.CommunityWrappedTrack
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedArchetype
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedArtistStat
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedBiggestDay
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedReport
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedStoryteller
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedTrackStat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class WrappedChaptersScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun fakeReport() = WrappedReport(
        year = 1405,
        calendar = WrappedCalendar.JALALI,
        isInProgress = true,
        totalMinutes = 18420L,
        totalListenMs = 18420L * 60_000L,
        plays = 4120,
        distinctTracks = 620,
        distinctArtists = 84,
        topTracks = listOf(
            WrappedTrackStat("1", "Morgh e Sahar", "Mohammadreza Shajarian", "Dastgah", null, 142, 680L * 60_000L),
            WrappedTrackStat("2", "Bahar Delneshin", "Gholamhossein Banan", "Golha", null, 98, 490L * 60_000L),
            WrappedTrackStat("3", "Nava", "Hossein Alizadeh", "Neynava", null, 74, 410L * 60_000L),
            WrappedTrackStat("4", "Delbar", "Alireza Ghorbani", "Ruzegar", null, 61, 310L * 60_000L),
            WrappedTrackStat("5", "Ey Iran", "Homayoun Shajarian", "Khorasan", null, 55, 290L * 60_000L)
        ),
        topArtists = listOf(
            WrappedArtistStat("Mohammadreza Shajarian", null, 620, 3200L * 60_000L),
            WrappedArtistStat("Gholamhossein Banan", null, 340, 1800L * 60_000L),
            WrappedArtistStat("Alireza Ghorbani", null, 280, 1400L * 60_000L),
            WrappedArtistStat("Hossein Alizadeh", null, 220, 1100L * 60_000L),
            WrappedArtistStat("Kayhan Kalhor", null, 190, 960L * 60_000L)
        ),
        topAlbum = null,
        monthlyMinutes = listOf(1200, 2100, 1800, 1400, 1650, 1900, 2600, 1750, 1520, 980, 820, 700),
        peakMonth = 7,
        hourHistogram = List(24) { h -> if (h in 21..23 || h in 0..2) 220 + h * 4 else 40 + (h * 7) % 60 },
        peakHour = 23,
        weekdayMinutes = listOf(2200, 2600, 2400, 2500, 2700, 3100, 2920),
        longestStreakDays = 28,
        longestSessionMinutes = 215,
        biggestDay = WrappedBiggestDay(1405, 7, 14, 340),
        firstTrackOfYear = null,
        newArtistsDiscovered = 19,
        completionRate = 0.87f,
        skipRate = 0.13f,
        archetype = WrappedArchetype.NIGHT_OWL,
        dailyHeatMinutes = List(365) { i -> ((i * 37) % 180).toLong() },
        hasEnoughData = true
    )

    private fun fakeCommunity() = CommunityWrapped(
        calendar = "jalali",
        year = 1405,
        listeners = 128,
        totalMinutes = 840_000L,
        totalPlays = 192_000L,
        monthlyMinutes = List(12) { 70_000L },
        topTracks = listOf(CommunityWrappedTrack("Mohammadreza Shajarian", "Morgh e Sahar", 4200, 1)),
        topArtists = listOf(CommunityWrappedArtist("Mohammadreza Shajarian", 18000)),
        percentiles = CommunityPercentiles(2000, 5000, 12000, 17000, 30000),
        generatedAtMs = 0L
    )

    private fun saveChapter(
        fileName: String,
        isPersian: Boolean,
        chapter: WrappedChapter
    ) {
        val report = fakeReport()
        val community = fakeCommunity()
        val locale = if (isPersian) Locale("fa", "IR") else Locale.US
        val dir = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val base = LocalContext.current
            val cfg = Configuration(base.resources.configuration).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
            val localized = base.createConfigurationContext(cfg)
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalLayoutDirection provides dir
            ) {
                val spec = Nowruz.specFor(chapter, report.archetype)
                val narrative = WrappedStoryteller.compose(report, community, isPersian)
                Box(modifier = Modifier.fillMaxSize()) {
                    when (chapter) {
                        WrappedChapter.OPENING -> WrappedOpeningChapter(report, narrative, isPersian, reducedMotion = true, active = true)
                        WrappedChapter.TOTAL_MINUTES -> WrappedTotalMinutesChapter(report, narrative, community, "03 / 14", isPersian, reducedMotion = true, active = true)
                        WrappedChapter.TOP_SONG_VINYL -> WrappedTopSongVinylChapter(report, narrative, "08 / 14", isPersian, reducedMotion = true, isMuted = true, active = true)
                        WrappedChapter.PERSONALITY -> WrappedPersonalityChapter(report, narrative, "13 / 14", isPersian, reducedMotion = true, active = true)
                        else -> WrappedSeasonsChapter(report, narrative, "04 / 14", isPersian, reducedMotion = true, active = true)
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(10_000L)
        composeRule.waitForIdle()
        runCatching {
            val bmp = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val outDir = File("build/wrapped-shots").apply { mkdirs() }
            FileOutputStream(File(outDir, "$fileName.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 95, it)
            }
        }
    }

    @Test
    fun renderOpeningFa() = saveChapter("opening_fa", true, WrappedChapter.OPENING)

    @Test
    fun renderTotalMinutesFa() = saveChapter("total_minutes_fa", true, WrappedChapter.TOTAL_MINUTES)

    @Test
    fun renderTopSongVinylEn() = saveChapter("top_song_vinyl_en", false, WrappedChapter.TOP_SONG_VINYL)

    @Test
    fun renderPersonalityFa() = saveChapter("personality_fa", true, WrappedChapter.PERSONALITY)
}
