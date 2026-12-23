package com.yasinjahantigh.logarhythm.domain.wrapped

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

data class ActNarrative(
    val actIndex: Int,
    val periodLabel: String,
    val title: String,
    val summary: String,
    val metaLine: String
)

data class WrappedNarrative(
    val openingPoem: String,
    val openingPoet: String,
    val closingPoem: String,
    val openingLead: String,
    val firstTrackCaption: String,
    val minutesScaleLine: String,
    val minutesDiversityLine: String,
    val seasonStoryLine: String,
    val clockTimeBandLine: String,
    val weekdayInsight: String,
    val artistLoyaltyLine: String,
    val topSongStoryLine: String,
    val albumStoryLine: String,
    val habitsSummaryLine: String,
    val actNarratives: List<ActNarrative>,
    val archetypeTitle: String,
    val archetypeTagline: String,
    val archetypePortrait: String,
    val communityLine: String?
)

/**
 * Deterministic narrative engine ("rule-based AI replacement") that composes
 * tailored Persian or English editorial copy for every Wrapped chapter and
 * edge case using authentic verified Saadi Shirazi verses and real user stats.
 *
 * Verified Saadi sources (ganjoor.net):
 * - Ghazal 313: "برآمد باد صبح و بوی نوروز / به کام دوستان و بخت پیروز"
 *               "مبارک بادت این سال و همه سال / همایون بادت این روز و همه روز"
 * - Ghazal 11:  "روی خوش و آواز خوش دارند هر یک لذتی"
 * - Ghazal 356: "چو بلبل سحری برگرفت نوبت بام"
 */
object WrappedStoryteller {

    fun compose(
        report: WrappedReport,
        community: CommunityWrapped?,
        isPersian: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WrappedNarrative {
        val isJalali = report.calendar == WrappedCalendar.JALALI
        val fmt = { n: Number -> formatInt(n, isPersian) }
        val fmtHr = { h: Int -> formatHour(h, isPersian) }
        val topArtist = report.topArtists.firstOrNull()
        val topTrack = report.topTracks.firstOrNull()
        val topArtistSharePct = if (report.totalListenMs > 0L && topArtist != null) {
            ((topArtist.listenedMs.toDouble() / report.totalListenMs.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else 0

        // 1 · Opening poem & lead (Saadi Ghazal 313 for Jalali Nowruz)
        val (openingPoem, openingPoet, closingPoem) = when {
            isJalali && isPersian -> Triple(
                "برآمد بادِ صبح و بویِ نوروز\nبه کامِ دوستان و بختِ پیروز",
                "سعدی · غزل ۳۱۳",
                "مبارک بادت این سال و همه سال · همایون بادت این روز و همه روز"
            )
            isJalali && !isPersian -> Triple(
                "The morning breeze returns with the scent of Nowruz —\nto the joy of friends and fortunate days.",
                "Saadi Shirazi · Ghazal 313",
                "Blessed be this year and every year · Auspicious be this day and every day"
            )
            isPersian -> Triple(
                "هر فصلِ این سال، ردی از یک صدا\nبر سنگِ خاطره‌ات گذاشت.",
                "لوگاریتم · یادداشت سال",
                "موسیقی همراهِ روزها و شب‌هایت باد."
            )
            else -> Triple(
                "Every turning season left a quiet melody\nin the rhythm of your year.",
                "LogaRhythm · Year Notes",
                "May good sound follow you into the new year."
            )
        }

        val openingLead = if (isPersian) {
            when {
                report.isInProgress && isJalali ->
                    "دوازده ماه، دوازده گلبرگِ لوتوس — روایتِ شنیده‌هایت تا امروز در سال ${fmt(report.year).replace("٬", "")}."
                report.isInProgress ->
                    "مرورِ زنده و به‌روز از ریتم و صداهای سال ${fmt(report.year).replace("٬", "")} تو."
                isJalali ->
                    "دوازده ماه، دوازده گلبرگِ لوتوس — تمامِ سالِ ${fmt(report.year).replace("٬", "")} تو در یک قاب."
                else ->
                    "تمامِ لحظه‌ها و صداهایِ ماندگارِ سال ${fmt(report.year).replace("٬", "")} تو."
            }
        } else {
            when {
                report.isInProgress && isJalali ->
                    "Twelve months, twelve lotus petals — your listening story so far in ${report.year}."
                report.isInProgress ->
                    "A living snapshot of the sounds that shaped ${report.year}."
                isJalali ->
                    "Twelve months, twelve lotus petals — all of ${report.year}, engraved in sound."
                else ->
                    "Every quiet hour and unforgettable repeat of ${report.year}."
            }
        }

        // 2 · First Track Caption
        val first = report.firstTrackOfYear
        val firstTs = report.firstTrackTimestamp
        val firstDt = firstTs?.takeIf { it > 0L }?.let { Instant.ofEpochMilli(it).atZone(zoneId) }
        val isFirstAlsoTop = first != null && topTrack != null && first.trackKey == topTrack.trackKey
        val isNewYearsDay = firstDt != null && (
            if (isJalali) {
                val j = JalaliDate.toJalali(firstDt.toLocalDate())
                j.month == 1 && j.day == 1
            } else {
                firstDt.monthValue == 1 && firstDt.dayOfMonth == 1
            }
        )
        val firstHour = firstDt?.hour ?: -1

        val firstTrackCaption = if (isPersian) {
            when {
                isFirstAlsoTop ->
                    "عجیب نیست؟ اولین آهنگی که امسال گوش دادی، در نهایت آهنگ اولِ کلِ سالت هم شد!"
                isNewYearsDay && firstHour in 0..4 ->
                    "در همان ساعاتِ آغازینِ سالِ نو — درست بعد از تحویل، سال با این صدا کلید خورد."
                isNewYearsDay ->
                    "درست در نخستین روزِ سالِ جدید، این قطعه ضرباهنگِ تازه‌ات را ساخت."
                firstHour in 22..23 || firstHour in 0..4 ->
                    "سالت در سکوتِ شب آغاز شد؛ لحظه‌ای آرام که مسیرِ بقیه ماه‌ها را روشن کرد."
                firstHour in 5..9 ->
                    "با نسیمِ صبحگاهی و این ملودی، نخستین فصلِ شنیدنت در سال شروع شد."
                else ->
                    "نخستین صدایی که در این سال تا انتها همراهش بودی و نقطه‌ی شروعِ داستانت شد."
            }
        } else {
            when {
                isFirstAlsoTop ->
                    "Full circle — the very first song you played this year ended up becoming your #1 track."
                isNewYearsDay && firstHour in 0..4 ->
                    "Just hours into the new year, this was the first sound to greet you."
                isNewYearsDay ->
                    "Right on New Year's Day, this track set the tone for everything that followed."
                firstHour in 22..23 || firstHour in 0..4 ->
                    "Your year opened in the quiet of the night with a track that lingered."
                firstHour in 5..9 ->
                    "A bright early morning melody marked the first page of your year."
                else ->
                    "The opening note of your year — the very first track you listened through."
            }
        }

        // 3 · Minutes Scale & Diversity
        val minutesScaleLine = if (isPersian) {
            when {
                report.totalMinutes >= 40_000L ->
                    "بیش از ${fmt(report.totalMinutes / 1440L)} شبانه‌روزِ کامل موسیقی — تقریباً مثل یک آلبوم بی‌وقفه در پس‌زمینه زندگی."
                report.totalMinutes >= 20_000L ->
                    "هم‌اندازه ${fmt(report.totalMinutes / 60L)} ساعت همراهیِ مداوم؛ موسیقی برای تو فقط سرگرمی نبود، زیستن بود."
                report.totalMinutes >= 10_000L ->
                    "بیش از ${fmt(report.totalMinutes / 60L)} ساعتِ عمیق؛ یعنی برای هر روزِ سال جایگاهی ثابت برای شنیدن داشتی."
                report.totalMinutes >= 3_000L ->
                    "لحظه‌هایی حساب‌شده و باکیفیت — ${fmt(report.totalMinutes / 60L)} ساعت انتخابِ آگاهانه."
                else ->
                    "شروعِ آرام اما خوش‌سلیقه؛ حتی همین ${fmt(report.totalMinutes)} دقیقه هم امضایِ خاصِ خودت را دارد."
            }
        } else {
            when {
                report.totalMinutes >= 40_000L ->
                    "Over ${fmt(report.totalMinutes / 1440L)} full days of uninterrupted music — a true soundtrack to daily life."
                report.totalMinutes >= 20_000L ->
                    "${fmt(report.totalMinutes / 60L)} hours of deep companionship — music wasn't background noise, it was habit."
                report.totalMinutes >= 10_000L ->
                    "More than ${fmt(report.totalMinutes / 60L)} intentional hours woven across every season."
                report.totalMinutes >= 3_000L ->
                    "${fmt(report.totalMinutes / 60L)} curated hours of focused, meaningful listening."
                else ->
                    "A calm beginning — every one of those ${fmt(report.totalMinutes)} minutes carries your fingerprint."
            }
        }

        val repeatRatio = if (report.distinctTracks > 0) report.plays.toDouble() / report.distinctTracks else 1.0
        val singleDayShare = if (report.totalMinutes > 0L && report.biggestDay != null) {
            report.biggestDay.minutes.toDouble() / report.totalMinutes.toDouble()
        } else 0.0
        val isMonothematic = report.distinctTracks in 1..2
        val isMessyLibrary = report.unknownArtistShare >= 0.45f
        val minutesDiversityLine = if (isPersian) {
            when {
                isMonothematic ->
                    "کلِ سالت حولِ فقط ${fmt(report.distinctTracks)} قطعه چرخید — تمرکز و دلبستگیِ تمام‌عیار!"
                isMessyLibrary ->
                    "تگِ بعضی فایل‌ها کامل نبود، ولی دقیقه به دقیقه شنیده‌هایت را دقیق جمع کردیم (${fmt(report.distinctTracks)} قطعه)."
                repeatRatio >= 8.0 ->
                    "اهلِ تکرارِ عمیق هستی — میانگین ${fmt(repeatRatio.toInt())} بار بازگشت به هر قطعه‌ای که دوستش داری."
                report.distinctTracks >= 300 ->
                    "دنیایِ شنیدنت بسیار گسترده است: ${fmt(report.distinctTracks)} قطعه یکتا از ${fmt(report.distinctArtists)} هنرمند."
                report.distinctArtists >= 60 ->
                    "تعادلِ هوشمندانه‌ای بین کشف و وفاداری: ${fmt(report.distinctArtists)} هنرمند در کنار تکرارهای محبوب."
                report.distinctArtists == 1 ->
                    "یک انتخابِ قاطع: تمامِ این لحظه‌ها فقط با یک هنرمند رقم خورد."
                else ->
                    "${fmt(report.distinctTracks)} قطعه و ${fmt(report.distinctArtists)} هنرمندِ دست‌چین‌شده در سالِ گذشته."
            }
        } else {
            when {
                isMonothematic ->
                    "Your entire year orbited just ${fmt(report.distinctTracks)} tracks — pure devotion."
                isMessyLibrary ->
                    "Some local file tags were unlabeled, so we cleaned what we could and kept every minute accurate."
                repeatRatio >= 8.0 ->
                    "You love going deep — returning an average of ${fmt(repeatRatio.toInt())} times to each favorite."
                report.distinctTracks >= 300 ->
                    "A remarkably wide library: ${fmt(report.distinctTracks)} unique tracks across ${fmt(report.distinctArtists)} artists."
                report.distinctArtists >= 60 ->
                    "A thoughtful balance of discovery and loyalty across ${fmt(report.distinctArtists)} artists."
                report.distinctArtists == 1 ->
                    "Unwavering focus — a single artist defined every hour of your year."
                else ->
                    "${fmt(report.distinctTracks)} carefully chosen tracks from ${fmt(report.distinctArtists)} artists."
            }
        }

        // 4 · Seasons narrative
        val seasonTotals = (0..3).map { s ->
            report.monthlyMinutes.drop(s * 3).take(3).sum()
        }
        val activeSeasons = seasonTotals.count { it > 0L }
        val totalSeasonMin = seasonTotals.sum().coerceAtLeast(1L)
        val peakSeasonIdx = seasonTotals.indices.maxByOrNull { seasonTotals[it] } ?: 0
        val peakSeasonShare = seasonTotals[peakSeasonIdx].toDouble() / totalSeasonMin
        val peakMonthName = JalaliDate.monthName(report.peakMonth, report.calendar, isPersian)
        val seasonName = seasonLabel(peakSeasonIdx, isJalali, isPersian)

        val seasonStoryLine = if (isPersian) {
            when {
                activeSeasons <= 1 ->
                    "بیشترِ داستانِ شنیدنت در $seasonName و با محوریتِ $peakMonthName شکل گرفت."
                peakSeasonShare >= 0.48 ->
                    "$seasonName به‌وضوح فصلِ اوجِ تو بود — تنها همین فصل نزدیک به نیمی از شنیده‌های سالت را ساخت."
                peakSeasonShare <= 0.31 && activeSeasons == 4 ->
                    "ریتمت در هر چهار فصل یکدست و زنده ماند؛ با کمی برتری برای $peakMonthName در $seasonName."
                else ->
                    "$peakMonthName در قلبِ $seasonName، پرصداترین نقطه‌ی منحنیِ سالِ تو بود."
            }
        } else {
            when {
                activeSeasons <= 1 ->
                    "Most of your year unfolded during $seasonName, centered around $peakMonthName."
                peakSeasonShare >= 0.48 ->
                    "$seasonName clearly defined your year — carrying nearly half of your listening."
                peakSeasonShare <= 0.31 && activeSeasons == 4 ->
                    "Remarkably steady across all four seasons, with $peakMonthName gently leading the curve."
                else ->
                    "$peakMonthName at the heart of $seasonName marked your loudest chapter."
            }
        }

        // 5 · Clock & Weekday insight
        val clockTimeBandLine = if (isPersian) {
            when (report.peakHour) {
                in 0..4 -> "ساعاتِ جادوییِ بامداد — وقتی شهر خاموش است و فقط صدا باقی می‌ماند."
                in 5..8 -> "طلوع و آغازِ روز؛ تو از آن‌هایی هستی که صبح را با ملودی بیدار می‌کنند."
                in 9..12 -> "میانه صبح و روشنیِ روز؛ ریتمِ تمرکز و حرکتِ پیوسته."
                in 13..16 -> "آفتابِ بعدازظهر؛ موسیقیِ همراه برای گذرِ آرام از میانه روز."
                in 17..20 -> "غروب و سرشب؛ بهترین زمانِ تو برای فاصله گرفتن از شلوغی."
                else -> "نیمه‌شب و حوالیِ ${fmtHr(report.peakHour)}؛ عمیق‌ترین شنیدن‌هایت در تاریکی رقم می‌خورد."
            }
        } else {
            when (report.peakHour) {
                in 0..4 -> "The quiet hours after midnight — when the city sleeps and only sound remains."
                in 5..8 -> "Early morning light — you greet the day with melody before everyone else."
                in 9..12 -> "Late morning clarity — music fuels your sharpest, most focused hours."
                in 13..16 -> "Warm afternoon pacing — a steady soundtrack through the heart of the day."
                in 17..20 -> "Golden dusk and evening — your favorite window to unwind and reset."
                else -> "Late night around ${fmtHr(report.peakHour)} — your deepest listening happens after dark."
            }
        }

        val peakDowIdx = report.weekdayMinutes.indices.maxByOrNull { report.weekdayMinutes[it] } ?: 0
        val peakDayName = weekdayName(peakDowIdx, isJalali, isPersian)
        val totalWeekMin = report.weekdayMinutes.sum().coerceAtLeast(1L)
        val weekendSum = if (report.weekdayMinutes.size >= 7) {
            if (isJalali) report.weekdayMinutes[5] + report.weekdayMinutes[6]
            else report.weekdayMinutes[5] + report.weekdayMinutes[6]
        } else 0L
        val weekendShare = weekendSum.toDouble() / totalWeekMin

        val weekdayInsight = if (isPersian) {
            when {
                weekendShare >= 0.38 ->
                    "$peakDayName اوجِ هفته‌ات است؛ آخرِ هفته‌ها بیشترین وقت را برای موسیقی می‌گذاری."
                weekendShare <= 0.20 ->
                    "$peakDayName روزِ طلایی‌ات است؛ موسیقی بیشترین سهم را در روزهای کاری‌ات دارد."
                else ->
                    "تعادلِ خوب در کل هفته؛ با یک اوجِ دوست‌داشتنی در روزهای $peakDayName."
            }
        } else {
            when {
                weekendShare >= 0.38 ->
                    "$peakDayName leads your week — weekends belong firmly to long listening sessions."
                weekendShare <= 0.20 ->
                    "$peakDayName stands out — music anchors the rhythm of your workdays."
                else ->
                    "Balanced across the week, with a gentle peak every $peakDayName."
            }
        }

        // 6 · Top Artist Loyalty (with verified Saadi Ghazal 11 Easter egg when >=40%)
        val artistLoyaltyLine = if (isPersian) {
            when {
                topArtist == null ->
                    "نام هنرمندِ بیشترِ فایل‌ها ثبت نشده بود، اما ریتمِ خودِ آهنگ‌ها داستانت را ساخت."
                report.topArtists.size == 1 ->
                    "یکه‌تازِ مطلق: در میان فایل‌های برچسب‌دار، فقط ${topArtist.artist} کلِ سال را پر کرد."
                topArtistSharePct >= 40 ->
                    "«روی خوش و آواز خوش دارند هر یک لذتی» — ${fmt(topArtistSharePct)}٪ کلِ سالت با همین یک صدا گذشت!"
                topArtistSharePct >= 20 ->
                    "${fmt(topArtistSharePct)}٪ از کلِ سالِ تو با ${topArtist.artist} گذشت؛ وفاداریِ واقعی و ماندگار."
                topArtistSharePct >= 10 ->
                    "ستونِ اصلیِ پلی‌لیست‌هایت با سهمِ ${fmt(topArtistSharePct)}٪ از زمانِ شنیدنِ سال."
                else ->
                    "با اینکه سلیقه‌ات میان ده‌ها صدا تقسیم شد، هنوز جایگاهِ اول با ${fmt(topArtistSharePct)}٪ از آنِ این هنرمند است."
            }
        } else {
            when {
                topArtist == null ->
                    "Most local tracks had no artist tag, yet the songs themselves still told your story."
                report.topArtists.size == 1 ->
                    "Undisputed champion: ${topArtist.artist} claimed every tagged play this year."
                topArtistSharePct >= 40 ->
                    "True devotion — ${topArtistSharePct}% of your entire year belonged to this single voice."
                topArtistSharePct >= 20 ->
                    "${topArtistSharePct}% of your year flowed through ${topArtist.artist} — an unmistakable bond."
                topArtistSharePct >= 10 ->
                    "The steady anchor of your library, claiming ${topArtistSharePct}% of your listening time."
                else ->
                    "Even across a wonderfully diverse year, this artist quietly took the crown at ${topArtistSharePct}%."
            }
        }

        // 7 · Top Song + Obsession Day
        val obsession = report.topTrackObsessionDay
        val topPlays = topTrack?.plays ?: 0
        val topSongStoryLine = if (isPersian) {
            when {
                obsession != null && obsession.plays >= 5 -> {
                    val mName = JalaliDate.monthName(obsession.month, report.calendar, true)
                    "روزِ وسواس: در ${fmt(obsession.day)} $mName، این آهنگ را ${fmt(obsession.plays)} بار پشت‌سرهم زنده نگه داشتی."
                }
                topPlays >= 50 ->
                    "${fmt(topPlays)} بار بازگشت به یک ملودی — این قطعه امضایِ حافظه‌ی شنیداریِ سالت شد."
                topPlays >= 15 ->
                    "آهنگی که هر بار به سراغش رفتی، دقیقاً سر جایش بود و حالت را عوض کرد."
                else ->
                    "در میانِ انتخاب‌های گزیده‌ات، این قطعه بیش از بقیه ماندگار شد."
            }
        } else {
            when {
                obsession != null && obsession.plays >= 5 -> {
                    val mName = JalaliDate.monthName(obsession.month, report.calendar, false)
                    "Obsession Day: on $mName ${obsession.day}, you replayed this track ${obsession.plays} times."
                }
                topPlays >= 50 ->
                    "$topPlays replays — the unmistakable signature track etched into your year."
                topPlays >= 15 ->
                    "A constant companion that met you at the exact right moment every single time."
                else ->
                    "Out of your curated rotation, this song stayed with you longest."
            }
        }

        // 8 · Top Album Completion
        val albPct = (report.topAlbumCompletionRate * 100f).toInt().coerceIn(0, 100)
        val albumStoryLine = if (isPersian) {
            when {
                albPct >= 85 ->
                    "از قطعه اول تا آخر، تقریباً بی‌وقفه (${fmt(albPct)}٪ شنیدن کامل) — همان‌طور که هنرمند ساخته است."
                albPct >= 60 ->
                    "ارتباطی پیوسته با فضای این آلبوم؛ در ${fmt(albPct)}٪ پخش‌ها تا پایان همراهش ماندی."
                else ->
                    "بیشترین بازگشت‌هایت به حال‌وهوای این مجموعه بوده؛ گلچینِ شخصیِ خودت از آن."
            }
        } else {
            when {
                albPct >= 85 ->
                    "Start to finish, nearly uninterrupted ($albPct% completion) — just as the artist intended."
                albPct >= 60 ->
                    "A loyal album listener — you saw $albPct% of plays all the way through."
                else ->
                    "You kept returning to its world, curating the moments that hit closest to home."
            }
        }

        // 9 · Habits Summary (covers extreme marathon, single-day burst, purist zero-skip, fast mood-surfer, comfort year)
        val compPct = (report.completionRate * 100f).toInt().coerceIn(0, 100)
        val habitsSummaryLine = if (isPersian) {
            when {
                singleDayShare >= 0.45 && report.biggestDay != null ->
                    "روزِ تاریخی! نزدیک به ${fmt((singleDayShare * 100).toInt())}٪ کلِ سالت در همان یک روز (${fmt(report.biggestDay.day)} ${JalaliDate.monthName(report.biggestDay.month, report.calendar, true)}) اتفاق افتاد."
                report.longestSessionMinutes >= 300L ->
                    "ماراتنِ تمام‌عیار: طولانی‌ترین نشستِ پیوسته‌ات بیش از ${fmt(report.longestSessionMinutes / 60L)} ساعتِ کامل بود!"
                report.skipRate <= 0.03f && report.plays >= 20 ->
                    "شنونده‌ای یک‌دست و بی‌حوصله‌گریز: تقریباً هیچ آهنگی را رد نکردی (${fmt(compPct)}٪ شنیدن کامل)."
                report.skipRate >= 0.45f ->
                    "مود-سِرفِرِ سریع! به ندرت می‌مانی پای آهنگی که با حالِ لحظه‌ات جفت نشود."
                report.newArtistsDiscovered == 0 && report.plays >= 20 ->
                    "سالِ آرامش و خاطره‌بازی؛ ترجیح دادی کنارِ صداهایِ آشنا و محبوبِ خودت بمانی."
                compPct >= 90 && report.longestStreakDays >= 14 ->
                    "شنونده‌ای صبور و منظم: ${fmt(compPct)}٪ شنیدنِ کامل همراه با ${fmt(report.longestStreakDays)} روز زنجیرهٔ پیوسته."
                compPct >= 90 ->
                    "وقتی پلی می‌زنی تا آخر گوش می‌دهی — نرخِ رد کردنِ بسیار پایین (${fmt(100 - compPct)}٪)."
                report.newArtistsDiscovered >= 15 ->
                    "ذهنی کنجکاو داری: کشفِ ${fmt(report.newArtistsDiscovered)} هنرمند تازه در طول سال."
                else ->
                    "تعادلِ آرام بین کشفِ صداهای نو و ماندن کنارِ محبوب‌های قدیمی."
            }
        } else {
            when {
                singleDayShare >= 0.45 && report.biggestDay != null ->
                    "One unforgettable day — ${(singleDayShare * 100).toInt()}% of your whole year happened on ${JalaliDate.monthName(report.biggestDay.month, report.calendar, false)} ${report.biggestDay.day}."
                report.longestSessionMinutes >= 300L ->
                    "Pure marathon energy: your longest unbroken session ran past ${report.longestSessionMinutes / 60L} straight hours."
                report.skipRate <= 0.03f && report.plays >= 20 ->
                    "Zero-skip purist — you listened all the way through $compPct% of everything you pressed play on."
                report.skipRate >= 0.45f ->
                    "Quick mood-surfer — you skip fast until a track clicks with the exact moment."
                report.newArtistsDiscovered == 0 && report.plays >= 20 ->
                    "A comfort-listening year — you stayed loyal to the familiar voices you already loved."
                compPct >= 90 && report.longestStreakDays >= 14 ->
                    "Patient and devoted: $compPct% track completion paired with a ${report.longestStreakDays}-day streak."
                compPct >= 90 ->
                    "When you press play, you stay until the fade-out — only ${100 - compPct}% skipped."
                report.newArtistsDiscovered >= 15 ->
                    "Endlessly curious — you welcomed ${report.newArtistsDiscovered} brand-new artists this year."
                else ->
                    "A calm equilibrium between chasing new sounds and cherishing old favorites."
            }
        }

        // 10 · 3 Musical Acts
        val actNarratives = report.musicalActs.map { act ->
            val period = actPeriodLabel(act.actIndex, isJalali, isPersian)
            val title = when {
                act.peakHour in 22..23 || act.peakHour in 0..4 ->
                    if (isPersian) "شبانه‌های عمیق" else "Deep Late Nights"
                act.peakHour in 5..9 ->
                    if (isPersian) "صبح‌های روشن" else "Bright Early Mornings"
                act.newArtistsCount >= 6 ->
                    if (isPersian) "فصلِ کشف صداهای تازه" else "Era of Discovery"
                act.skipRate <= 0.08f && act.plays >= 20 ->
                    if (isPersian) "غرق در گوش دادنِ کامل" else "Full-Album Focus"
                act.minutes >= 2500L ->
                    if (isPersian) "اوجِ شنیدنِ بی‌وقفه" else "Peak Immersion"
                else ->
                    if (isPersian) "ریتمِ آرام و پیوسته" else "Steady Harmonic Drift"
            }
            val summary = if (isPersian) {
                buildString {
                    if (act.dominantArtist.isNotBlank()) append("همراهیِ غالب با ${act.dominantArtist}")
                    if (act.dominantTrack.isNotBlank()) {
                        if (isNotEmpty()) append(" و ")
                        append("«${act.dominantTrack}»")
                    }
                    if (act.newArtistsCount >= 3) append(" · کشفِ ${fmt(act.newArtistsCount)} هنرمند نو")
                }.ifBlank { "شنیدنِ ${fmt(act.plays)} قطعه با ریتمِ خاص این فصل." }
            } else {
                buildString {
                    if (act.dominantArtist.isNotBlank()) append("Anchored by ${act.dominantArtist}")
                    if (act.dominantTrack.isNotBlank()) {
                        if (isNotEmpty()) append(" and ")
                        append("\"${act.dominantTrack}\"")
                    }
                    if (act.newArtistsCount >= 3) append(" · ${act.newArtistsCount} new artists")
                }.ifBlank { "${act.plays} completed plays shaping this chapter." }
            }
            val meta = if (isPersian) {
                "${fmt(act.minutes)} دقیقه · اوج ${fmtHr(act.peakHour)}"
            } else {
                "${fmt(act.minutes)} min · peak ${fmtHr(act.peakHour)}"
            }
            ActNarrative(act.actIndex, period, title, summary, meta)
        }

        // 11 · Combinatorial Archetype Portrait (archetype × secondary trait + Saadi Ghazal 356 for Early Bird)
        val (archTitle, archTag) = archetypeBase(report.archetype, isPersian)
        val secondaryTrait = if (isPersian) {
            when {
                report.archetype == WrappedArchetype.EARLY_BIRD ->
                    " «چو بلبل سحری برگرفت نوبت بام» — تو پیش از بقیه به استقبال موسیقی می‌روی."
                topArtistSharePct >= 30 && topArtist != null ->
                    " وفاداریِ کم‌نظیرت به ${topArtist.artist}، به کل سال امضایی یکپارچه داده است."
                report.longestSessionMinutes >= 300L ->
                    " نشست‌های چندین‌ساعته‌ات نشان می‌دهد وقتی غرق می‌شوی، زمان برایت می‌ایستد."
                compPct >= 90 ->
                    " با صبوری تا آخرین ثانیه‌ی آهنگ‌ها همراه می‌مانی و عجله‌ای در رد کردن نداری."
                report.newArtistsDiscovered >= 15 ->
                    " در عین حال همیشه پنجره‌ای برای صداها و هنرمندهای تازه باز نگه می‌داری."
                report.longestStreakDays >= 14 ->
                    " تداومِ ${fmt(report.longestStreakDays)} روزه تو نشان می‌دهد موسیقی بخشِ ثابتِ روزمرگی‌ات است."
                else ->
                    " ریتمی آرام، آگاهانه و دقیقاً هم‌صدا با حالِ لحظه‌ات داری."
            }
        } else {
            when {
                report.archetype == WrappedArchetype.EARLY_BIRD ->
                    " Like the dawn nightingale, you welcome the morning with melody ahead of everyone else."
                topArtistSharePct >= 30 && topArtist != null ->
                    " Your devotion to ${topArtist.artist} gives the whole year a cohesive signature."
                report.longestSessionMinutes >= 300L ->
                    " Your multi-hour sessions show how deeply music pulls you out of time."
                compPct >= 90 ->
                    " You stay patiently through every final chord, rarely skipping a track."
                report.newArtistsDiscovered >= 15 ->
                    " Yet you always leave a window open for unfamiliar voices and fresh discoveries."
                report.longestStreakDays >= 14 ->
                    " A ${report.longestStreakDays}-day streak proves music is woven deeply into your daily ritual."
                else ->
                    " Unhurried, intentional, and always in step with the mood of the moment."
            }
        }

        // 12 · Community line (only show once enough listeners have participated so small samples don't look odd)
        val communityLine = community?.takeIf { it.listeners >= MIN_COMMUNITY_LISTENERS }?.let { comm ->
            val topLower = topTrack?.title?.lowercase().orEmpty()
            val match = comm.topTracks.firstOrNull { it.title.lowercase() == topLower }
            if (isPersian) {
                if (match != null) {
                    "در میان ${fmt(comm.listeners)} شنونده لوگاریتم، آهنگ اولت رتبه #${fmt(match.rank)} کل را داشت!"
                } else {
                    "در میان ${fmt(comm.listeners)} شنونده لوگاریتم، سلیقه تو مستقل و خاصِ خودت بود."
                }
            } else {
                if (match != null) {
                    "Among ${fmt(comm.listeners)} LogaRhythm listeners, your #1 track ranked #${match.rank} overall."
                } else {
                    "Among ${fmt(comm.listeners)} LogaRhythm listeners, your taste stood delightfully apart."
                }
            }
        }

        return WrappedNarrative(
            openingPoem = openingPoem,
            openingPoet = openingPoet,
            closingPoem = closingPoem,
            openingLead = openingLead,
            firstTrackCaption = firstTrackCaption,
            minutesScaleLine = minutesScaleLine,
            minutesDiversityLine = minutesDiversityLine,
            seasonStoryLine = seasonStoryLine,
            clockTimeBandLine = clockTimeBandLine,
            weekdayInsight = weekdayInsight,
            artistLoyaltyLine = artistLoyaltyLine,
            topSongStoryLine = topSongStoryLine,
            albumStoryLine = albumStoryLine,
            habitsSummaryLine = habitsSummaryLine,
            actNarratives = actNarratives,
            archetypeTitle = archTitle,
            archetypeTagline = archTag,
            archetypePortrait = archTag + secondaryTrait,
            communityLine = communityLine
        )
    }

    private const val MIN_COMMUNITY_LISTENERS = 25

    private fun archetypeBase(a: WrappedArchetype, isPersian: Boolean): Pair<String, String> = if (isPersian) {
        when (a) {
            WrappedArchetype.NIGHT_OWL -> "جغد شب" to "با آرام شدن شهر گوش‌هایت بیدار می‌شوند و عمیق‌ترین تکرارهایت پس از غروب رقم می‌خورد."
            WrappedArchetype.EARLY_BIRD -> "سحرخیز" to "روزهایت را پیش از همه با ملودی شروع می‌کنی و انرژی صبحگاهی‌ات از صدا می‌آید."
            WrappedArchetype.LOYALIST -> "وفادار واقعی" to "وقتی به هنرمندی دل می‌بندی، تمامِ فصل‌ها را کنارش می‌مانی."
            WrappedArchetype.EXPLORER -> "کاشف صدا" to "همیشه در جست‌وجوی صداها، آلبوم‌ها و هنرمندهای ناشناخته هستی."
            WrappedArchetype.MARATHONER -> "شنونده ماراتن" to "پلی می‌زنی و ساعت‌ها بدون توقف داخل دنیای موسیقی غرق می‌شوی."
            WrappedArchetype.STEADY -> "ریتم پایدار" to "منظم، متعادل و همیشه هم‌نوا با حالِ لحظه پیش می‌روی."
        }
    } else {
        when (a) {
            WrappedArchetype.NIGHT_OWL -> "Night Owl" to "You come alive after dark, filling quiet midnight hours with deep repeats."
            WrappedArchetype.EARLY_BIRD -> "Early Bird" to "Your mornings start ahead of the world, carried by first-light melodies."
            WrappedArchetype.LOYALIST -> "True Loyalist" to "When an artist resonates with you, you stay close through every season."
            WrappedArchetype.EXPLORER -> "Sound Explorer" to "Forever curious, constantly tracing new genres and unfamiliar voices."
            WrappedArchetype.MARATHONER -> "Marathoner" to "Once you press play, you settle in for hours of uninterrupted immersion."
            WrappedArchetype.STEADY -> "Steady Rhythm" to "Consistent, balanced, and always attuned to the pace of the day."
        }
    }

    private fun seasonLabel(idx: Int, isJalali: Boolean, isPersian: Boolean): String = when {
        isJalali && isPersian -> listOf("بهار", "تابستان", "پاییز", "زمستان").getOrElse(idx) { "بهار" }
        isJalali && !isPersian -> listOf("Spring", "Summer", "Autumn", "Winter").getOrElse(idx) { "Spring" }
        isPersian -> listOf("سه ماه اول", "سه ماه دوم", "سه ماه سوم", "سه ماه چهارم").getOrElse(idx) { "فصل اول" }
        else -> listOf("Q1", "Q2", "Q3", "Q4").getOrElse(idx) { "Q1" }
    }

    private fun actPeriodLabel(idx: Int, isJalali: Boolean, isPersian: Boolean): String = when {
        isJalali && isPersian -> listOf("پرده اول · بهار و تیر", "پرده دوم · مرداد تا آبان", "پرده سوم · آذر تا اسفند").getOrElse(idx) { "پرده" }
        isJalali && !isPersian -> listOf("Act I · Farvardin–Tir", "Act II · Mordad–Aban", "Act III · Azar–Esfand").getOrElse(idx) { "Act" }
        isPersian -> listOf("پرده اول · ژانویه تا آوریل", "پرده دوم · مه تا اوت", "پرده سوم · سپتامبر تا دسامبر").getOrElse(idx) { "پرده" }
        else -> listOf("Act I · Jan–Apr", "Act II · May–Aug", "Act III · Sep–Dec").getOrElse(idx) { "Act" }
    }

    private fun weekdayName(idx: Int, isJalali: Boolean, isPersian: Boolean): String = when {
        isJalali && isPersian -> listOf("شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنج‌شنبه", "جمعه").getOrElse(idx) { "شنبه" }
        isJalali && !isPersian -> listOf("Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday").getOrElse(idx) { "Saturday" }
        isPersian -> listOf("دوشنبه", "سه‌شنبه", "چهارشنبه", "پنج‌شنبه", "جمعه", "شنبه", "یکشنبه").getOrElse(idx) { "دوشنبه" }
        else -> listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").getOrElse(idx) { "Monday" }
    }

    private fun formatInt(value: Number, isPersian: Boolean): String {
        val locale = if (isPersian) Locale.forLanguageTag("fa-IR") else Locale.US
        return runCatching { NumberFormat.getIntegerInstance(locale).format(value) }
            .getOrDefault(value.toString())
    }

    private fun formatHour(hour: Int, isPersian: Boolean): String {
        val raw = String.format(Locale.US, "%02d:00", hour.coerceIn(0, 23))
        return if (isPersian) raw.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("") else raw
    }
}
