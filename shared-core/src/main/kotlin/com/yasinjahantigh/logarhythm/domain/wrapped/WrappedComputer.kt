package com.yasinjahantigh.logarhythm.domain.wrapped

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object WrappedComputer {
    private const val SESSION_GAP_MS = 20L * 60L * 1000L

    fun availableYears(
        timestamps: List<Long>,
        calendar: WrappedCalendar,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): List<Int> {
        val current = JalaliDate.currentYear(calendar, nowMs, zoneId)
        val years = linkedSetOf<Int>()
        for (ts in timestamps) {
            if (ts <= 0L) continue;
            val d = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
            val y = if (calendar == WrappedCalendar.JALALI) JalaliDate.toJalali(d).year else d.year
            if (y in 1390..2200) years.add(y)
        }
        years.add(current)
        return years.sortedDescending()
    }

    fun compute(
        events: List<WrappedEvent>,
        artistFirstSeen: Map<String, Long>,
        year: Int,
        calendar: WrappedCalendar,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): WrappedReport {
        val (startMs, endMs) = JalaliDate.yearBounds(year, calendar, zoneId)
        val isInProgress = nowMs < endMs
        val inYear = events
            .filter { it.timestamp in startMs until endMs }
            .sortedBy { it.timestamp }

        val nonSkipped = inYear.filter { !it.skipped }
        val skippedCount = inYear.size - nonSkipped.size
        val totalAttempts = inYear.size
        val skipRate = if (totalAttempts > 0) skippedCount.toFloat() / totalAttempts else 0f
        val completionRate = if (totalAttempts > 0) nonSkipped.size.toFloat() / totalAttempts else 0f

        val totalListenMs = nonSkipped.sumOf { it.listenedMs.coerceAtLeast(0L) }
        val totalMinutes = totalListenMs / 60_000L

        val monthlyMs = LongArray(12)
        val hourHistogram = IntArray(24)
        val hourMs = LongArray(24)
        val weekdayMs = LongArray(7)
        val dayMinutesMap = HashMap<LocalDate, Long>()

        val trackMap = LinkedHashMap<String, MutableTrackAgg>()
        val artistMap = LinkedHashMap<String, MutableArtistAgg>()
        val albumMap = LinkedHashMap<String, MutableAlbumAgg>()
        val seasonTrackMaps = Array(4) { LinkedHashMap<String, MutableTrackAgg>() }
        val actAggs = Array(3) { MutableActAgg(it) }
        val canonicalFirstSeen = HashMap<String, Long>()
        for ((rawArtist, ts) in artistFirstSeen) {
            val cleaned = WrappedMetadataNormalizer.cleanArtist(rawArtist) ?: continue
            val key = WrappedMetadataNormalizer.canonicalKey(cleaned)
            val prev = canonicalFirstSeen[key]
            if (prev == null || ts < prev) canonicalFirstSeen[key] = ts
        }
        var unknownArtistMs = 0L

        val yearStartDate = Instant.ofEpochMilli(startMs).atZone(zoneId).toLocalDate()
        val yearEndDate = Instant.ofEpochMilli(endMs).atZone(zoneId).toLocalDate()
        val totalDaysInYear = ChronoUnit.DAYS.between(yearStartDate, yearEndDate).toInt().coerceIn(365, 366)
        val dailyHeatMs = LongArray(totalDaysInYear)

        for (ev in inYear) {
            val dt = Instant.ofEpochMilli(ev.timestamp).atZone(zoneId)
            val localDate = dt.toLocalDate()
            val monthIdx = if (calendar == WrappedCalendar.JALALI) {
                (JalaliDate.toJalali(localDate).month - 1).coerceIn(0, 11)
            } else {
                (localDate.monthValue - 1).coerceIn(0, 11)
            }
            val actIdx = (monthIdx / 4).coerceIn(0, 2)
            actAggs[actIdx].totalAttempts += 1
            if (ev.skipped) actAggs[actIdx].skippedCount += 1
            actAggs[actIdx].minTs = minOf(actAggs[actIdx].minTs, ev.timestamp)
            actAggs[actIdx].maxTs = maxOf(actAggs[actIdx].maxTs, ev.timestamp)
        }

        for (ev in nonSkipped) {
            val dt = Instant.ofEpochMilli(ev.timestamp).atZone(zoneId)
            val localDate = dt.toLocalDate()
            val listened = ev.listenedMs.coerceAtLeast(0L)

            val monthIdx = if (calendar == WrappedCalendar.JALALI) {
                (JalaliDate.toJalali(localDate).month - 1).coerceIn(0, 11)
            } else {
                (localDate.monthValue - 1).coerceIn(0, 11)
            }
            monthlyMs[monthIdx] += listened

            val hour = dt.hour.coerceIn(0, 23)
            hourHistogram[hour] += 1
            hourMs[hour] += listened

            val cleanTitle = WrappedMetadataNormalizer.cleanTitle(ev.title)
            val cleanArtist = WrappedMetadataNormalizer.cleanArtist(ev.artist)
            val cleanAlbum = WrappedMetadataNormalizer.cleanAlbum(ev.album)
            val canonTrackKey = WrappedMetadataNormalizer.trackCanonicalKey(ev.trackKey, cleanTitle, cleanArtist)

            // Season & Act aggregation
            val seasonIdx = (monthIdx / 3).coerceIn(0, 3)
            val stAgg = seasonTrackMaps[seasonIdx].getOrPut(canonTrackKey) {
                MutableTrackAgg(ev.trackKey, cleanTitle, cleanArtist.orEmpty(), cleanAlbum.orEmpty(), ev.artworkUri)
            }
            stAgg.plays += 1
            stAgg.listenedMs += listened
            if (stAgg.artworkUri.isNullOrBlank() && !ev.artworkUri.isNullOrBlank()) {
                stAgg.artworkUri = ev.artworkUri
            }

            val actIdx = (monthIdx / 4).coerceIn(0, 2)
            val act = actAggs[actIdx]
            act.plays += 1
            act.listenedMs += listened
            act.hourMs[hour] += listened
            if (cleanArtist != null) {
                val aKey = WrappedMetadataNormalizer.canonicalKey(cleanArtist)
                act.artistKeyMs[aKey] = (act.artistKeyMs[aKey] ?: 0L) + listened
                act.artistDisplay.putIfAbsent(aKey, cleanArtist)
            }
            if (cleanTitle.isNotBlank()) {
                act.trackMs[cleanTitle] = (act.trackMs[cleanTitle] ?: 0L) + listened
            }

            // Saturday-first for Jalali, Monday-first for Gregorian
            val dowIdx = if (calendar == WrappedCalendar.JALALI) {
                when (dt.dayOfWeek) {
                    DayOfWeek.SATURDAY -> 0
                    DayOfWeek.SUNDAY -> 1
                    DayOfWeek.MONDAY -> 2
                    DayOfWeek.TUESDAY -> 3
                    DayOfWeek.WEDNESDAY -> 4
                    DayOfWeek.THURSDAY -> 5
                    DayOfWeek.FRIDAY -> 6
                    else -> 0
                }
            } else {
                (dt.dayOfWeek.value - 1).coerceIn(0, 6)
            }
            weekdayMs[dowIdx] += listened

            val dayIdx = ChronoUnit.DAYS.between(yearStartDate, localDate).toInt()
            if (dayIdx in dailyHeatMs.indices) dailyHeatMs[dayIdx] += listened
            dayMinutesMap[localDate] = (dayMinutesMap[localDate] ?: 0L) + listened

            val tAgg = trackMap.getOrPut(canonTrackKey) {
                MutableTrackAgg(ev.trackKey, cleanTitle, cleanArtist.orEmpty(), cleanAlbum.orEmpty(), ev.artworkUri)
            }
            tAgg.plays += 1
            tAgg.listenedMs += listened
            if (tAgg.artworkUri.isNullOrBlank() && !ev.artworkUri.isNullOrBlank()) {
                tAgg.artworkUri = ev.artworkUri
            }

            if (cleanArtist != null) {
                val aKey = WrappedMetadataNormalizer.canonicalKey(cleanArtist)
                val aAgg = artistMap.getOrPut(aKey) {
                    MutableArtistAgg(cleanArtist, ev.artworkUri)
                }
                aAgg.plays += 1
                aAgg.listenedMs += listened
                if (aAgg.artworkUri.isNullOrBlank() && !ev.artworkUri.isNullOrBlank()) {
                    aAgg.artworkUri = ev.artworkUri
                }
            } else {
                unknownArtistMs += listened
            }

            if (cleanAlbum != null) {
                val albOwner = cleanArtist.orEmpty()
                val albKey = "${WrappedMetadataNormalizer.canonicalKey(albOwner)}::${WrappedMetadataNormalizer.canonicalKey(cleanAlbum)}"
                val albAgg = albumMap.getOrPut(albKey) {
                    MutableAlbumAgg(cleanAlbum, albOwner, ev.artworkUri)
                }
                albAgg.plays += 1
                albAgg.listenedMs += listened
                if (albAgg.artworkUri.isNullOrBlank() && !ev.artworkUri.isNullOrBlank()) {
                    albAgg.artworkUri = ev.artworkUri
                }
            }
        }

        // Smart merge: if an untagged copy (empty artist) unambiguously matches a single tagged track
        // by normalized title, merge its plays & minutes into the tagged track.
        val taggedByTitle = trackMap.entries
            .filter { it.value.artist.isNotBlank() }
            .groupBy { WrappedMetadataNormalizer.canonicalKey(it.value.title) }
        val untaggedKeysToMerge = trackMap.keys
            .filter { trackMap[it]?.artist.isNullOrBlank() }
        for (uKey in untaggedKeysToMerge) {
            val untagged = trackMap[uKey] ?: continue
            val tCanon = WrappedMetadataNormalizer.canonicalKey(untagged.title)
            val candidates = taggedByTitle[tCanon].orEmpty()
            if (candidates.size == 1) {
                val target = candidates.first().value
                target.plays += untagged.plays
                target.listenedMs += untagged.listenedMs
                if (target.artworkUri.isNullOrBlank() && !untagged.artworkUri.isNullOrBlank()) {
                    target.artworkUri = untagged.artworkUri
                }
                trackMap.remove(uKey)
            }
        }

        val topTracks = trackMap.values
            .sortedWith(compareByDescending<MutableTrackAgg> { it.listenedMs }.thenByDescending { it.plays })
            .take(5)
            .map { WrappedTrackStat(it.key, it.title, it.artist, it.album, it.artworkUri, it.plays, it.listenedMs) }

        val topArtists = artistMap.values
            .sortedWith(compareByDescending<MutableArtistAgg> { it.listenedMs }.thenByDescending { it.plays })
            .take(5)
            .map { WrappedArtistStat(it.artist, it.artworkUri, it.plays, it.listenedMs) }

        val topAlbum = albumMap.values
            .sortedWith(compareByDescending<MutableAlbumAgg> { it.listenedMs }.thenByDescending { it.plays })
            .firstOrNull()
            ?.let { WrappedAlbumStat(it.album, it.artist, it.artworkUri, it.plays, it.listenedMs) }

        val monthlyMinutes = monthlyMs.map { it / 60_000L }
        val peakMonth = (monthlyMs.indices.maxByOrNull { monthlyMs[it] } ?: 0) + 1
        val peakHour = hourMs.indices.maxByOrNull { hourMs[it] } ?: 0
        val weekdayMinutes = weekdayMs.map { it / 60_000L }

        // Longest streak of consecutive active days
        val sortedDates = dayMinutesMap.keys.sorted()
        var longestStreak = 0
        var currentStreak = 0
        var prevDate: LocalDate? = null
        for (d in sortedDates) {
            currentStreak = if (prevDate != null && ChronoUnit.DAYS.between(prevDate, d) == 1L) {
                currentStreak + 1
            } else {
                1
            }
            if (currentStreak > longestStreak) longestStreak = currentStreak
            prevDate = d
        }

        // Longest continuous listening session (gap > 20 min starts a new session)
        var longestSessionMs = 0L
        var sessionStart = 0L
        var sessionEnd = 0L
        for (ev in nonSkipped) {
            val evStart = ev.timestamp
            val evEnd = ev.timestamp + ev.listenedMs.coerceAtLeast(0L)
            if (sessionStart == 0L) {
                sessionStart = evStart
                sessionEnd = evEnd
            } else if (evStart - sessionEnd > SESSION_GAP_MS) {
                longestSessionMs = maxOf(longestSessionMs, sessionEnd - sessionStart)
                sessionStart = evStart
                sessionEnd = evEnd
            } else {
                sessionEnd = maxOf(sessionEnd, evEnd)
            }
        }
        if (sessionStart > 0L) {
            longestSessionMs = maxOf(longestSessionMs, sessionEnd - sessionStart)
        }
        val longestSessionMinutes = longestSessionMs / 60_000L

        val biggestDayEntry = dayMinutesMap.maxByOrNull { it.value }
        val biggestDay = biggestDayEntry?.let { (date, ms) ->
            if (calendar == WrappedCalendar.JALALI) {
                val j = JalaliDate.toJalali(date)
                WrappedBiggestDay(j.year, j.month, j.day, ms / 60_000L)
            } else {
                WrappedBiggestDay(date.year, date.monthValue, date.dayOfMonth, ms / 60_000L)
            }
        }

        val firstTrackEvent = nonSkipped.firstOrNull()
        val firstTrack = firstTrackEvent?.let { ev ->
            val ct = WrappedMetadataNormalizer.cleanTitle(ev.title)
            val ca = WrappedMetadataNormalizer.cleanArtist(ev.artist).orEmpty()
            val calb = WrappedMetadataNormalizer.cleanAlbum(ev.album).orEmpty()
            WrappedTrackStat(ev.trackKey, ct, ca, calb, ev.artworkUri, 1, ev.listenedMs)
        }
        val firstTrackTimestamp = firstTrackEvent?.timestamp

        // Per-season top track (4 quarters: Spring/Summer/Autumn/Winter for Jalali, Q1..Q4 for Gregorian)
        val seasonTopTracks = seasonTrackMaps.map { sMap ->
            sMap.values
                .sortedWith(compareByDescending<MutableTrackAgg> { it.listenedMs }.thenByDescending { it.plays })
                .firstOrNull()
                ?.let { WrappedTrackStat(it.key, it.title, it.artist, it.album, it.artworkUri, it.plays, it.listenedMs) }
        }

        // Top track obsession day (single calendar day with most completed plays, minimum 2)
        val topTrackAgg = topTracks.firstOrNull()
        val topTrackCanon = topTrackAgg?.let {
            WrappedMetadataNormalizer.trackCanonicalKey(it.trackKey, it.title, it.artist.takeIf { a -> a.isNotBlank() })
        }
        val topTrackObsessionDay = if (topTrackCanon != null) {
            val playsByDay = HashMap<LocalDate, Int>()
            for (ev in nonSkipped) {
                val ct = WrappedMetadataNormalizer.cleanTitle(ev.title)
                val ca = WrappedMetadataNormalizer.cleanArtist(ev.artist)
                val evCanon = WrappedMetadataNormalizer.trackCanonicalKey(ev.trackKey, ct, ca)
                if (evCanon == topTrackCanon) {
                    val d = Instant.ofEpochMilli(ev.timestamp).atZone(zoneId).toLocalDate()
                    playsByDay[d] = (playsByDay[d] ?: 0) + 1
                }
            }
            val peak = playsByDay.maxByOrNull { it.value }
            if (peak != null && peak.value >= 2) {
                if (calendar == WrappedCalendar.JALALI) {
                    val j = JalaliDate.toJalali(peak.key)
                    WrappedObsessionDay(j.year, j.month, j.day, peak.value)
                } else {
                    WrappedObsessionDay(peak.key.year, peak.key.monthValue, peak.key.dayOfMonth, peak.value)
                }
            } else null
        } else null

        // Top album completion rate across all attempts (including skipped)
        val topAlbumCompletionRate = if (topAlbum != null) {
            val targetAlbKey = WrappedMetadataNormalizer.canonicalKey(topAlbum.album)
            val targetArtKey = WrappedMetadataNormalizer.canonicalKey(topAlbum.artist)
            val attempts = inYear.filter {
                val ca = WrappedMetadataNormalizer.cleanAlbum(it.album) ?: return@filter false
                val car = WrappedMetadataNormalizer.cleanArtist(it.artist).orEmpty()
                WrappedMetadataNormalizer.canonicalKey(ca) == targetAlbKey &&
                    WrappedMetadataNormalizer.canonicalKey(car) == targetArtKey
            }
            if (attempts.isNotEmpty()) {
                attempts.count { !it.skipped }.toFloat() / attempts.size.toFloat()
            } else 1f
        } else 0f

        // 3 Musical Acts across the year (months 1..4, 5..8, 9..12)
        val musicalActs = actAggs.mapNotNull { act ->
            if (act.plays <= 0) return@mapNotNull null
            val peakH = act.hourMs.indices.maxByOrNull { act.hourMs[it] } ?: 0
            val domArtistKey = act.artistKeyMs.maxByOrNull { it.value }?.key
            val domArtist = domArtistKey?.let { act.artistDisplay[it] }.orEmpty()
            val domTrack = act.trackMs.maxByOrNull { it.value }?.key.orEmpty()
            val actStart = act.minTs
            val actEnd = act.maxTs
            val newArtists = act.artistKeyMs.keys.count { aKey ->
                val first = canonicalFirstSeen[aKey] ?: return@count false
                first in actStart..actEnd
            }
            val actSkipRate = if (act.totalAttempts > 0) act.skippedCount.toFloat() / act.totalAttempts else 0f
            WrappedMusicalAct(
                actIndex = act.index,
                minutes = act.listenedMs / 60_000L,
                plays = act.plays,
                peakHour = peakH,
                dominantArtist = domArtist,
                dominantTrack = domTrack,
                newArtistsCount = newArtists,
                skipRate = actSkipRate
            )
        }

        val newArtistsDiscovered = artistMap.keys.count { aKey ->
            val first = canonicalFirstSeen[aKey] ?: return@count false
            first in startMs until endMs
        }
        val unknownArtistShare = if (totalListenMs > 0L) unknownArtistMs.toFloat() / totalListenMs.toFloat() else 0f

        // Archetype priority:
        // 1. NIGHT_OWL: >=35% minutes in 22:00-04:59
        // 2. EARLY_BIRD: >=30% in 05:00-09:59
        // 3. LOYALIST: top artist >=25% of minutes
        // 4. EXPLORER: distinctTracks/plays >=0.6 and distinctArtists >=40
        // 5. MARATHONER: longest session >=180 min or avg minutes per active day >=120
        // 6. STEADY (default)
        val nightMs = (listOf(22, 23, 0, 1, 2, 3, 4)).sumOf { hourMs[it] }
        val earlyMs = (5..9).sumOf { hourMs[it] }
        val topArtistShare = if (totalListenMs > 0L) (topArtists.firstOrNull()?.listenedMs ?: 0L).toDouble() / totalListenMs else 0.0
        val distinctTracks = trackMap.size
        val distinctArtists = artistMap.size
        val avgMinutesPerActiveDay = if (dayMinutesMap.isNotEmpty()) totalMinutes.toDouble() / dayMinutesMap.size else 0.0

        val archetype = when {
            totalListenMs > 0L && nightMs.toDouble() / totalListenMs >= 0.35 -> WrappedArchetype.NIGHT_OWL
            totalListenMs > 0L && earlyMs.toDouble() / totalListenMs >= 0.30 -> WrappedArchetype.EARLY_BIRD
            totalListenMs > 0L && topArtistShare >= 0.25 -> WrappedArchetype.LOYALIST
            nonSkipped.isNotEmpty() && distinctTracks.toDouble() / nonSkipped.size >= 0.60 && distinctArtists >= 40 -> WrappedArchetype.EXPLORER
            longestSessionMinutes >= 180L || avgMinutesPerActiveDay >= 120.0 -> WrappedArchetype.MARATHONER
            else -> WrappedArchetype.STEADY
        }

        return WrappedReport(
            year = year,
            calendar = calendar,
            isInProgress = isInProgress,
            totalMinutes = totalMinutes,
            totalListenMs = totalListenMs,
            plays = nonSkipped.size,
            distinctTracks = distinctTracks,
            distinctArtists = distinctArtists,
            topTracks = topTracks,
            topArtists = topArtists,
            topAlbum = topAlbum,
            monthlyMinutes = monthlyMinutes,
            peakMonth = peakMonth,
            hourHistogram = hourHistogram.toList(),
            peakHour = peakHour,
            weekdayMinutes = weekdayMinutes,
            longestStreakDays = longestStreak,
            longestSessionMinutes = longestSessionMinutes,
            biggestDay = biggestDay,
            firstTrackOfYear = firstTrack,
            newArtistsDiscovered = newArtistsDiscovered,
            completionRate = completionRate,
            skipRate = skipRate,
            archetype = archetype,
            dailyHeatMinutes = dailyHeatMs.map { it / 60_000L },
            hasEnoughData = nonSkipped.size >= 10,
            firstTrackTimestamp = firstTrackTimestamp,
            seasonTopTracks = seasonTopTracks,
            topTrackObsessionDay = topTrackObsessionDay,
            topAlbumCompletionRate = topAlbumCompletionRate,
            musicalActs = musicalActs,
            unknownArtistShare = unknownArtistShare
        )
    }

    private class MutableTrackAgg(
        val key: String,
        val title: String,
        val artist: String,
        val album: String,
        var artworkUri: String?
    ) {
        var plays: Int = 0
        var listenedMs: Long = 0L
    }

    private class MutableArtistAgg(val artist: String, var artworkUri: String?) {
        var plays: Int = 0
        var listenedMs: Long = 0L
    }

    private class MutableAlbumAgg(val album: String, val artist: String, var artworkUri: String?) {
        var plays: Int = 0
        var listenedMs: Long = 0L
    }

    private class MutableActAgg(val index: Int) {
        var totalAttempts: Int = 0
        var skippedCount: Int = 0
        var plays: Int = 0
        var listenedMs: Long = 0L
        var minTs: Long = Long.MAX_VALUE
        var maxTs: Long = Long.MIN_VALUE
        val hourMs = LongArray(24)
        val artistKeyMs = HashMap<String, Long>()
        val artistDisplay = HashMap<String, String>()
        val trackMs = HashMap<String, Long>()
    }
}
