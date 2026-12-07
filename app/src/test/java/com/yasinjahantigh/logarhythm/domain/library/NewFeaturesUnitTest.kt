package com.yasinjahantigh.logarhythm.domain.library

import com.yasinjahantigh.logarhythm.core.utils.LyricSelectionBudget
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsInstrumentalDetector
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.PlayEvent
import com.yasinjahantigh.logarhythm.domain.model.SourceType
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.smart.ListeningTimeSlot
import com.yasinjahantigh.logarhythm.domain.smart.UserTasteEngine
import com.yasinjahantigh.logarhythm.domain.smart.UserTasteModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesUnitTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        genre: String = "Pop",
        durationMs: Long = 200_000L,
        folder: String = "Music",
        filePath: String = "/storage/$folder/$id.mp3"
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUri = null,
        sourceType = SourceType.LOCAL,
        uri = "content://media/$id",
        folder = folder,
        genre = genre,
        filePath = filePath
    )

    @Test
    fun duplicateFinder_detectsMultiSourceAndFileSizeAndPicksHighestQuality() {
        val t1 = track(
            id = "local:1",
            title = "Gole Yakh [320]",
            artist = "Kourosh Yaghmaei",
            durationMs = 240_000L,
            folder = "Downloads",
            filePath = "/storage/Downloads/gole_yakh_320.mp3"
        )
        val t2 = track(
            id = "local:2",
            title = "Gole Yakh (Official Audio) - RadioJavan",
            artist = "Kourosh Yaghmaei",
            durationMs = 242_500L,
            folder = "Downloads",
            filePath = "/storage/Downloads/gole_yakh_128.mp3"
        )
        val t3 = track(
            id = "local:3",
            title = "Track 09",
            artist = "Unknown Artist",
            durationMs = 195_000L,
            folder = "Telegram"
        )
        val t4 = track(
            id = "local:4",
            title = "Completely Renamed Copy",
            artist = "Some Channel",
            durationMs = 195_800L,
            folder = "Music"
        )

        val sizes = mapOf(
            "local:1" to 9_600_000L, // ~320 kbps
            "local:2" to 3_800_000L, // ~128 kbps
            "local:3" to 5_120_000L,
            "local:4" to 5_124_000L
        )
        val fingerprints = mapOf(
            "local:3" to "audio_fp_same_1",
            "local:4" to "audio_fp_same_1"
        )

        val groups = DuplicateFinder.find(listOf(t1, t2, t3, t4), fileSizes = sizes, audioFingerprints = fingerprints)
        assertEquals(2, groups.size)

        val goleGroup = groups.first { g -> g.tracks.any { it.id == "local:1" } }
        assertEquals(2, goleGroup.tracks.size)
        assertEquals("local:1", goleGroup.recommendedKeepId)
        assertEquals(DuplicateMatchReason.MULTI_SOURCE, goleGroup.reason)

        val audioGroup = groups.first { g -> g.tracks.any { it.id == "local:3" } }
        assertEquals(2, audioGroup.tracks.size)
        assertEquals(DuplicateMatchReason.IDENTICAL_AUDIO, audioGroup.reason)

        val extras = DuplicateFinder.extraDuplicatesToRemove(groups)
        assertEquals(2, extras.size)
        assertTrue(extras.any { it.id == "local:2" })
    }

    @Test
    fun lyricsInstrumentalDetector_showsOnlyDuringExactGapAndNeverBeforeOrAfter() {
        val lines = listOf(
            LyricLine(timestampMs = 6_000L, text = "First line"),
            LyricLine(timestampMs = 10_000L, text = "Before break"),
            LyricLine(timestampMs = 22_000L, text = "After break"),
            LyricLine(timestampMs = 25_000L, text = "Quick next line")
        )

        // During intro (before line 0 at 6s): active
        val introGap = LyricsInstrumentalDetector.findActiveGap(lines, activeIndex = -1, effectivePosMs = 3_000L)
        assertNotNull(introGap)
        assertEquals(-1, introGap!!.slotIndex)

        // While singing line 1 at 10.5s: NOT in break yet
        assertNull(LyricsInstrumentalDetector.findActiveGap(lines, activeIndex = 1, effectivePosMs = 10_500L))

        // Inside instrumental break between 10s and 22s (e.g., at 16s): active on slot 1
        val midGap = LyricsInstrumentalDetector.findActiveGap(lines, activeIndex = 1, effectivePosMs = 16_000L)
        assertNotNull(midGap)
        assertEquals(1, midGap!!.slotIndex)

        // Passed the break (at 22.5s on line 2): ZERO trace
        assertNull(LyricsInstrumentalDetector.findActiveGap(lines, activeIndex = 2, effectivePosMs = 22_500L))

        // Short gap between line 2 (22s) and line 3 (25s): never triggers
        assertNull(LyricsInstrumentalDetector.findActiveGap(lines, activeIndex = 2, effectivePosMs = 24_000L))

        // Outro instrumental after final line (25s) when track duration is 45s
        assertNull(
            LyricsInstrumentalDetector.findActiveGap(
                lines,
                activeIndex = 3,
                effectivePosMs = 26_000L,
                trackDurationMs = 45_000L
            )
        )
        val outroGap = LyricsInstrumentalDetector.findActiveGap(
            lines,
            activeIndex = 3,
            effectivePosMs = 38_000L,
            trackDurationMs = 45_000L
        )
        assertNotNull(outroGap)
        assertEquals(-2, outroGap!!.slotIndex)
    }

    @Test
    fun lyricsInstrumentalDetector_requiresMoreThanFourSecondsOfSilence() {
        val shortLines = listOf(
            LyricLine(timestampMs = 4_500L, text = "Short intro"),
            LyricLine(timestampMs = 10_000L, text = ""),
            LyricLine(timestampMs = 13_800L, text = "Hello"),
            LyricLine(timestampMs = 19_500L, text = "Medium gap"),
            LyricLine(timestampMs = 30_000L, text = "Final")
        )
        // Intro gap = 4_500 - 350 - 300 = 3_850ms <= 4s -> null
        assertNull(LyricsInstrumentalDetector.findActiveGap(shortLines, activeIndex = -1, effectivePosMs = 2_000L))

        // Explicit blank marker lasting 3_450ms <= 4s -> null
        assertNull(LyricsInstrumentalDetector.findActiveGap(shortLines, activeIndex = 1, effectivePosMs = 11_500L))

        // Natural gap: "Hello" (5 chars -> 2_000ms est singing -> ends 15_800L), next line 19_500 (breakEnd 19_150) -> 3_350ms silence <= 4s -> null
        assertNull(LyricsInstrumentalDetector.findActiveGap(shortLines, activeIndex = 2, effectivePosMs = 17_500L))

        // Outro lasting 3s after "Final" (2_000ms singing -> ends 32_000L, trackDuration 35_000L -> 2_650ms <= 4s) -> null
        assertNull(LyricsInstrumentalDetector.findActiveGap(shortLines, activeIndex = 4, effectivePosMs = 33_500L, trackDurationMs = 35_000L))

        val longLines = listOf(
            LyricLine(timestampMs = 5_000L, text = "First line"),
            LyricLine(timestampMs = 10_000L, text = "[Instrumental]"),
            LyricLine(timestampMs = 15_000L, text = "Second")
        )
        // Intro 5_000 -> 4_350ms > 4s -> active
        assertNotNull(LyricsInstrumentalDetector.findActiveGap(longLines, activeIndex = -1, effectivePosMs = 2_500L))
        // Explicit marker 10_000..14_650 = 4_650ms > 4s -> active
        assertNotNull(LyricsInstrumentalDetector.findActiveGap(longLines, activeIndex = 1, effectivePosMs = 12_000L))
    }

    @Test
    fun uiVisibilityPreferences_allOptionalSectionsEnabledByDefault() {
        val defaults = com.yasinjahantigh.logarhythm.data.datastore.UiVisibilityPreferences()
        assertFalse(defaults.playerShowFormatBadge)
        assertFalse(defaults.playerShowSeekButtons)
        assertTrue(defaults.playerWaveformSeekbar)
        assertTrue(defaults.playerShowOutputButton)
        assertTrue(defaults.playerShowUpNextHeader)
        assertTrue(defaults.playerShowQuickActions)
        assertTrue(defaults.homeShowRightNow)
        assertTrue(defaults.homeShowQuickPicks)
        assertTrue(defaults.homeShowQuickActions)
        assertTrue(defaults.homeShowPlaylists)
        assertTrue(defaults.homeShowFavorites)
        assertTrue(defaults.homeShowJumpBackIn)
        assertTrue(defaults.homeShowDailyMixes)
        assertTrue(defaults.homeShowMoods)
        assertTrue(defaults.homeShowStatsBanner)
        assertTrue(defaults.showMicroTips)
        assertFalse(defaults.showArtistPortraitBadges)
    }

    @Test
    fun userTasteEngine_learnsRealCompletionsSkipsTimeOfDayAndHiddenGems() {
        val hourMs = 3_600_000L
        val dayMs = 24L * hourMs
        // Fixed reference: 22:00 UTC (NIGHT slot with utcOffsetMs = 0)
        val nowMs = 100L * dayMs + 22L * hourMs

        val lovedTrack = track("t1", "Shab", artist = "Shadmehr", genre = "Persian Pop", durationMs = 200_000L)
        val unplayedSameArtist = track("t2", "Taghdir", artist = "Shadmehr", genre = "Persian Pop", durationMs = 210_000L)
        val skippedTrack = track("t3", "Annoying", artist = "SkipArtist", genre = "Noise", durationMs = 200_000L)
        val morningTrack = track("t4", "Sobh", artist = "MorningBand", genre = "Acoustic", durationMs = 200_000L)
        val nightTrack = track("t5", "Mahtab", artist = "NightArtist", genre = "Ambient", durationMs = 200_000L)

        val library = listOf(lovedTrack, unplayedSameArtist, skippedTrack, morningTrack, nightTrack)
        val events = listOf(
            // Completed plays of lovedTrack 3 days ago
            PlayEvent(trackId = "t1", timestamp = nowMs - 3 * dayMs, listenedMs = 195_000L, skipped = false),
            PlayEvent(trackId = "t1", timestamp = nowMs - 4 * dayMs, listenedMs = 198_000L, skipped = false),
            PlayEvent(trackId = "t1", timestamp = nowMs - 5 * dayMs, listenedMs = 190_000L, skipped = false),
            // Habitually skipped track
            PlayEvent(trackId = "t3", timestamp = nowMs - 2 * dayMs, listenedMs = 10_000L, skipped = true),
            PlayEvent(trackId = "t3", timestamp = nowMs - 3 * dayMs, listenedMs = 15_000L, skipped = true),
            PlayEvent(trackId = "t3", timestamp = nowMs - 4 * dayMs, listenedMs = 8_000L, skipped = true),
            // Morning plays (08:00 UTC)
            PlayEvent(trackId = "t4", timestamp = 97L * dayMs + 8L * hourMs, listenedMs = 195_000L, skipped = false),
            PlayEvent(trackId = "t4", timestamp = 98L * dayMs + 9L * hourMs, listenedMs = 195_000L, skipped = false),
            // Night plays (23:00 UTC)
            PlayEvent(trackId = "t5", timestamp = 97L * dayMs + 23L * hourMs, listenedMs = 195_000L, skipped = false),
            PlayEvent(trackId = "t5", timestamp = 98L * dayMs + 22L * hourMs, listenedMs = 195_000L, skipped = false)
        )

        val model = UserTasteModel.build(
            tracks = library,
            events = events,
            favoriteIds = setOf("t1"),
            nowMs = nowMs,
            utcOffsetMs = 0
        )

        // Habitually skipped track is excluded from For You
        val forYou = UserTasteEngine.buildForYou(library, model)
        assertTrue(forYou.none { it.id == "t3" })
        assertEquals("t1", forYou.first().id)

        // Night time-of-day vibe ranks nightTrack above morningTrack
        val nightMix = UserTasteEngine.buildTimeOfDayVibe(library, model, slot = ListeningTimeSlot.NIGHT)
        val nightIdx = nightMix.indexOfFirst { it.id == "t5" }
        val morningIdx = nightMix.indexOfFirst { it.id == "t4" }
        assertTrue("Expected nightTrack ($nightIdx) ranked above morningTrack ($morningIdx)", nightIdx in 0 until morningIdx)

        // Hidden gems surfaces unplayed track by loved artist ("t2") at the top!
        val gems = UserTasteEngine.buildHiddenGems(library, model)
        assertEquals("t2", gems.first().id)
        assertTrue(gems.none { it.id == "t1" }) // t1 has 3 completed plays -> not a hidden gem
        assertTrue(gems.none { it.id == "t3" }) // skipped -> excluded
    }

    @Test
    fun lyricSelectionBudget_adaptsLineCountToVerseLengthAndAlwaysAllowsFirstLine() {
        // Short couplets (10 chars + 24 weight = 34 each) -> allows 10 lines (> old 5-line cap!)
        val shortCouplets = List(12) { "Short line" }
        val selectedShort = mutableSetOf<Int>()
        for (i in shortCouplets.indices) {
            if (LyricSelectionBudget.canAdd(shortCouplets, selectedShort, i)) {
                selectedShort.add(i)
            }
        }
        assertTrue("Short couplets should allow > 5 lines, got ${selectedShort.size}", selectedShort.size >= 8)

        // Long rap/prose lines (120 chars + 24 = 144 each) -> caps at 2 lines (288 <= 340, 3rd = 432 > 340)
        val longLines = List(6) { "A".repeat(120) }
        val selectedLong = mutableSetOf<Int>()
        for (i in longLines.indices) {
            if (LyricSelectionBudget.canAdd(longLines, selectedLong, i)) {
                selectedLong.add(i)
            }
        }
        assertEquals(2, selectedLong.size)

        // Even a single mega-line exceeding MAX_WEIGHTED_CHARS is always allowed as the first line
        val megaLines = listOf("X".repeat(500), "Second")
        assertTrue(LyricSelectionBudget.canAdd(megaLines, emptySet(), 0))
        assertFalse(LyricSelectionBudget.canAdd(megaLines, setOf(0), 1))
    }

    @Test
    fun userTasteEngine_buildsUnplayedFreshRediscoverAndNoSkipFlow() {
        val dayMs = 24L * 3_600_000L
        val nowMs = 200L * dayMs

        val favoriteRecent = track("t_recent", "Recent Hit", artist = "Shadmehr", genre = "Pop", durationMs = 200_000L)
        val unplayedFavArtist = track("t_unplayed_fav", "Fresh Song", artist = "Shadmehr", genre = "Pop", durationMs = 200_000L)
        val unplayedOther = track("t_unplayed_other", "Other Song", artist = "Random", genre = "Jazz", durationMs = 200_000L)
        val oldLoved = track("t_old_loved", "Old Classic", artist = "Ebi", genre = "Pop", durationMs = 200_000L)
        val skippedOften = track("t_skipped", "Skip Me", artist = "Skipper", genre = "Rock", durationMs = 200_000L)

        val library = listOf(favoriteRecent, unplayedFavArtist, unplayedOther, oldLoved, skippedOften)
        val events = listOf(
            // Recent high-completion plays of favoriteRecent
            PlayEvent(trackId = "t_recent", timestamp = nowMs - 1 * dayMs, listenedMs = 198_000L, skipped = false),
            PlayEvent(trackId = "t_recent", timestamp = nowMs - 2 * dayMs, listenedMs = 195_000L, skipped = false),
            PlayEvent(trackId = "t_recent", timestamp = nowMs - 3 * dayMs, listenedMs = 196_000L, skipped = false),
            // Loved track from 35 days ago (Rediscover candidate)
            PlayEvent(trackId = "t_old_loved", timestamp = nowMs - 35 * dayMs, listenedMs = 195_000L, skipped = false),
            PlayEvent(trackId = "t_old_loved", timestamp = nowMs - 40 * dayMs, listenedMs = 192_000L, skipped = false),
            // Frequently skipped track
            PlayEvent(trackId = "t_skipped", timestamp = nowMs - 2 * dayMs, listenedMs = 15_000L, skipped = true),
            PlayEvent(trackId = "t_skipped", timestamp = nowMs - 4 * dayMs, listenedMs = 10_000L, skipped = true)
        )

        val model = UserTasteModel.build(
            tracks = library,
            events = events,
            favoriteIds = setOf("t_recent", "t_old_loved"),
            nowMs = nowMs,
            utcOffsetMs = 0
        )

        // 1. UNPLAYED_FRESH: only unplayed tracks, with loved artist ranked first
        val unplayed = UserTasteEngine.buildUnplayedFresh(library, model)
        assertEquals(2, unplayed.size)
        assertEquals("t_unplayed_fav", unplayed.first().id)

        // 2. REDISCOVER: surfaces oldLoved (35 days ago), excludes recent and skipped
        val rediscover = UserTasteEngine.buildRediscover(library, model)
        assertTrue(rediscover.any { it.id == "t_old_loved" })
        assertTrue(rediscover.none { it.id == "t_recent" })
        assertTrue(rediscover.none { it.id == "t_skipped" })

        // 3. NO_SKIP_FLOW: surfaces high-completion tracks, excludes skipped
        val noSkip = UserTasteEngine.buildNoSkipFlow(library, model)
        assertTrue(noSkip.any { it.id == "t_recent" })
        assertTrue(noSkip.any { it.id == "t_old_loved" })
        assertTrue(noSkip.none { it.id == "t_skipped" })
    }
}
