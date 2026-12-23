package com.yasinjahantigh.logarhythm.domain.wrapped

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WrappedComputerTest {

    @Test
    fun `jalali conversions match reference dates`() {
        assertEquals(JalaliDate(1405, 1, 1), JalaliDate.toJalali(2026, 3, 21))
        assertEquals(JalaliDate(1404, 1, 1), JalaliDate.toJalali(2025, 3, 21))
        assertEquals(JalaliDate(1405, 9, 28), JalaliDate.toJalali(2026, 12, 19))
        assertEquals(JalaliDate(1406, 1, 1), JalaliDate.toJalali(2027, 3, 21))
        assertEquals(LocalDate.of(2026, 3, 21), JalaliDate.toGregorian(1405, 1, 1))
    }

    @Test
    fun `year bounds cover exact jalali year`() {
        val (start, end) = JalaliDate.yearBounds(1405, WrappedCalendar.JALALI, ZoneOffset.UTC)
        assertEquals(LocalDate.of(2026, 3, 21).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), start)
        assertEquals(LocalDate.of(2027, 3, 21).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), end)
    }

    @Test
    fun `compute aggregates streak, session, top items, and night owl archetype`() {
        val base = LocalDate.of(2026, 4, 10).atTime(23, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val events = (0 until 12).map { i ->
            val dayOffset = (i / 3) * 86_400_000L
            val minOffset = (i % 3) * 5 * 60_000L
            WrappedEvent(
                trackKey = "t${i % 4}",
                title = "Song ${i % 4}",
                artist = "Artist ${i % 2}",
                album = "Album A",
                timestamp = base + dayOffset + minOffset,
                listenedMs = 4 * 60_000L,
                skipped = false
            )
        }
        val firstSeen = mapOf("Artist 0" to base, "Artist 1" to base - 86_400_000L * 400)
        val report = WrappedComputer.compute(events, firstSeen, 1405, WrappedCalendar.JALALI, ZoneOffset.UTC, base + 86_400_000L * 50)

        assertTrue(report.hasEnoughData)
        assertEquals(12, report.plays)
        assertEquals(48L, report.totalMinutes)
        assertEquals(4, report.longestStreakDays)
        assertEquals(1, report.newArtistsDiscovered)
        assertEquals(WrappedArchetype.NIGHT_OWL, report.archetype)
        assertEquals(14L, report.longestSessionMinutes)
    }

    @Test
    fun `loyalist archetype wins when top artist dominates daytime listening`() {
        val base = LocalDate.of(2026, 5, 1).atTime(14, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val events = (0 until 12).map { i ->
            WrappedEvent(
                trackKey = "t$i",
                title = "Track $i",
                artist = if (i < 10) "Shajarian" else "Other $i",
                timestamp = base + i * 3_600_000L,
                listenedMs = 5 * 60_000L,
                skipped = false
            )
        }
        val report = WrappedComputer.compute(events, emptyMap(), 1405, WrappedCalendar.JALALI, ZoneOffset.UTC)
        assertEquals(WrappedArchetype.LOYALIST, report.archetype)
        assertEquals("Shajarian", report.topArtists.first().artist)
    }

    @Test
    fun `compute builds season tracks, obsession day, album completion, and musical acts`() {
        val base1 = LocalDate.of(2026, 3, 21).atTime(0, 15).toInstant(ZoneOffset.UTC).toEpochMilli() // 1 Farvardin
        val base2 = LocalDate.of(2026, 10, 6).atTime(23, 0).toInstant(ZoneOffset.UTC).toEpochMilli() // 14 Mehr
        val events = buildList {
            // Spring New Year's track
            add(WrappedEvent("t1", "Morgh e Sahar", "Shajarian", "Dastgah", timestamp = base1, listenedMs = 5 * 60_000L, skipped = false))
            // Autumn obsession day: 6 plays of t1
            repeat(6) { i ->
                add(WrappedEvent("t1", "Morgh e Sahar", "Shajarian", "Dastgah", timestamp = base2 + i * 6 * 60_000L, listenedMs = 5 * 60_000L, skipped = false))
            }
            // One skipped play of the same album -> completion 7/8 = 0.875
            add(WrappedEvent("t2", "Other", "Shajarian", "Dastgah", timestamp = base2 + 60 * 60_000L, listenedMs = 20_000L, skipped = true))
            // Extra tracks from another artist in winter
            val winter = LocalDate.of(2027, 1, 10).atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
            repeat(5) { i ->
                add(WrappedEvent("t3", "Nava $i", "Alizadeh", "Neynava", timestamp = winter + i * 10 * 60_000L, listenedMs = 4 * 60_000L, skipped = false))
            }
        }
        val firstSeen = mapOf("Shajarian" to base1, "Alizadeh" to LocalDate.of(2027, 1, 10).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        val report = WrappedComputer.compute(events, firstSeen, 1405, WrappedCalendar.JALALI, ZoneOffset.UTC)

        assertEquals(base1, report.firstTrackTimestamp)
        assertEquals(4, report.seasonTopTracks.size)
        assertEquals("Morgh e Sahar", report.seasonTopTracks[0]?.title) // Spring
        assertEquals("Morgh e Sahar", report.seasonTopTracks[2]?.title) // Autumn
        assertEquals("Nava 0", report.seasonTopTracks[3]?.title) // Winter
        assertEquals(WrappedObsessionDay(1405, 7, 14, 6), report.topTrackObsessionDay)
        assertEquals(7f / 8f, report.topAlbumCompletionRate, 0.001f)
        assertTrue(report.musicalActs.size >= 2)

        val narrativeFa = WrappedStoryteller.compose(report, null, isPersian = true, zoneId = ZoneOffset.UTC)
        assertTrue(narrativeFa.openingPoem.contains("برآمد بادِ صبح و بویِ نوروز"))
        assertTrue(narrativeFa.artistLoyaltyLine.contains("روی خوش و آواز خوش")) // >=40% Saadi Easter egg
        assertTrue(narrativeFa.firstTrackCaption.contains("آهنگ اولِ کلِ سالت")) // First == Top
        assertTrue(narrativeFa.topSongStoryLine.contains("روزِ وسواس")) // >=5 replays in one day

        val narrativeEn = WrappedStoryteller.compose(report, null, isPersian = false, zoneId = ZoneOffset.UTC)
        assertTrue(narrativeEn.openingPoet.contains("Saadi"))
        assertTrue(narrativeEn.firstTrackCaption.contains("Full circle"))
        assertTrue(narrativeEn.topSongStoryLine.contains("Obsession Day"))
    }

    @Test
    fun `metadata normalizer cleans messy downloads and merges persian arabic duplicates`() {
        val base = LocalDate.of(2026, 5, 10).atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli() // Early Bird
        val events = listOf(
            WrappedEvent("a1", "01 - مرغ سحر (320).mp3", "محمدرضا شجريان", "Telegram Audio", timestamp = base, listenedMs = 5 * 60_000L),
            WrappedEvent("a2", "مرغ سحر [Official Video]", "محمدرضا شجریان feat. کیهان کلهر", "Unknown Album", timestamp = base + 360_000L, listenedMs = 5 * 60_000L),
            WrappedEvent("a3", "www.music.ir - مرغ سحر", "Unknown Artist", "", timestamp = base + 720_000L, listenedMs = 4 * 60_000L),
            WrappedEvent("a4", "بهار دلنشین", "<unknown>", "Downloads", timestamp = base + 1_080_000L, listenedMs = 4 * 60_000L),
            WrappedEvent("a5", "نوا", "ناشناس", "WhatsApp Audio", timestamp = base + 1_440_000L, listenedMs = 4 * 60_000L)
        )
        val report = WrappedComputer.compute(events, emptyMap(), 1405, WrappedCalendar.JALALI, ZoneOffset.UTC)

        // Arabic Yeh + ZWNJ + feat. merged into one clean artist!
        assertEquals(1, report.topArtists.size)
        assertEquals("محمدرضا شجریان", report.topArtists.first().artist)
        assertEquals(10L, report.topArtists.first().listenedMinutes)
        // Garbage albums filtered out completely
        assertEquals(null, report.topAlbum)
        // Track copies merged cleanly into one track with 2+ plays
        val topTitle = report.topTracks.first().title
        assertTrue(topTitle.contains("مرغ سحر"))
        assertEquals(3, report.topTracks.first().plays)
        // Unknown artist share detected (>45% = 12/22)
        assertTrue(report.unknownArtistShare >= 0.45f)

        val narrativeFa = WrappedStoryteller.compose(report, null, isPersian = true, zoneId = ZoneOffset.UTC)
        assertEquals(WrappedArchetype.EARLY_BIRD, report.archetype)
        assertTrue(narrativeFa.archetypePortrait.contains("بلبل سحری")) // Saadi Ghazal 356 Easter egg
        assertTrue(narrativeFa.minutesDiversityLine.contains("تگِ بعضی فایل‌ها"))
    }
}
