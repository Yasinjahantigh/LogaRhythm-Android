package com.yasinjahantigh.logarhythm.domain.wrapped

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class WrappedCalendar(val key: String) {
    JALALI("jalali"),
    GREGORIAN("gregorian");

    companion object {
        fun fromKey(raw: String?): WrappedCalendar =
            if (raw.equals("gregorian", ignoreCase = true)) GREGORIAN else JALALI
    }
}

data class JalaliDate(val year: Int, val month: Int, val day: Int) {
    companion object {
        private val BREAKS = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
            1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178
        )

        val MONTH_NAMES_FA = listOf(
            "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
        )
        val MONTH_NAMES_EN = listOf(
            "Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar",
            "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand"
        )
        val GREGORIAN_MONTH_NAMES_FA = listOf(
            "ژانویه", "فوریه", "مارس", "آوریل", "مه", "ژوئن",
            "ژوئیه", "اوت", "سپتامبر", "اکتبر", "نوامبر", "دسامبر"
        )
        val GREGORIAN_MONTH_NAMES_EN = listOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )

        private fun div(a: Int, b: Int): Int = a / b
        private fun mod(a: Int, b: Int): Int = a - (a / b) * b

        data class JalCalResult(val leap: Int, val gy: Int, val march: Int)

        fun jalCal(jy: Int): JalCalResult {
            val bl = BREAKS.size
            val gy = jy + 621
            var leapJ = -14
            var jp = BREAKS[0]
            require(jy in jp until BREAKS[bl - 1]) { "Invalid Jalali year $jy" }
            var jump = 0
            for (i in 1 until bl) {
                val jm = BREAKS[i]
                jump = jm - jp
                if (jy < jm) break
                leapJ += div(jump, 33) * 8 + div(mod(jump, 33), 4)
                jp = jm
            }
            var n = jy - jp
            leapJ += div(n, 33) * 8 + div(mod(n, 33) + 3, 4)
            if (mod(jump, 33) == 4 && jump - n == 4) {
                leapJ += 1
            }
            val leapG = div(gy, 4) - div((div(gy, 100) + 1) * 3, 4) - 150
            val march = 20 + leapJ - leapG
            if (jump - n < 6) {
                n = n - jump + div(jump + 4, 33) * 33
            }
            var leap = mod(mod(n + 1, 33) - 1, 4)
            if (leap == -1) leap = 4
            return JalCalResult(leap, gy, march)
        }

        fun g2d(gy: Int, gm: Int, gd: Int): Int {
            var d = div((gy + div(gm - 8, 6) + 100100) * 1461, 4) +
                div(153 * mod(gm + 9, 12) + 2, 5) +
                gd - 34840408
            d = d - div(div(gy + 100100 + div(gm - 8, 6), 100) * 3, 4) + 752
            return d
        }

        fun d2g(jdn: Int): LocalDate {
            var j = 4 * jdn + 139361631
            j += div(div(4 * jdn + 183187720, 146097) * 3, 4) * 4 - 3908
            val i = div(mod(j, 1461), 4) * 5 + 308
            val gd = div(mod(i, 153), 5) + 1
            val gm = mod(div(i, 153), 12) + 1
            val gy = div(j, 1461) - 100100 + div(8 - gm, 6)
            return LocalDate.of(gy, gm, gd)
        }

        fun j2d(jy: Int, jm: Int, jd: Int): Int {
            val r = jalCal(jy)
            return g2d(r.gy, 3, r.march) + (jm - 1) * 31 - div(jm, 7) * (jm - 7) + jd - 1
        }

        fun d2j(jdn: Int): JalaliDate {
            val gy = d2g(jdn).year
            var jy = gy - 621
            val r = jalCal(jy)
            val jdn1f = g2d(gy, 3, r.march)
            var k = jdn - jdn1f
            if (k >= 0) {
                if (k <= 185) {
                    return JalaliDate(jy, 1 + div(k, 31), mod(k, 31) + 1)
                }
                k -= 186
            } else {
                jy -= 1
                k += 179
                if (r.leap == 1) k += 1
            }
            return JalaliDate(jy, 7 + div(k, 30), mod(k, 30) + 1)
        }

        fun toJalali(gy: Int, gm: Int, gd: Int): JalaliDate = d2j(g2d(gy, gm, gd))

        fun toJalali(date: LocalDate): JalaliDate = toJalali(date.year, date.monthValue, date.dayOfMonth)

        fun toJalali(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): JalaliDate =
            toJalali(Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate())

        fun toGregorian(jy: Int, jm: Int, jd: Int): LocalDate = d2g(j2d(jy, jm, jd))

        fun isLeapJalaliYear(jy: Int): Boolean = jalCal(jy).leap == 0

        fun monthName(month: Int, calendar: WrappedCalendar, isPersian: Boolean): String {
            val idx = (month - 1).coerceIn(0, 11)
            return when (calendar) {
                WrappedCalendar.JALALI -> if (isPersian) MONTH_NAMES_FA[idx] else MONTH_NAMES_EN[idx]
                WrappedCalendar.GREGORIAN -> if (isPersian) GREGORIAN_MONTH_NAMES_FA[idx] else GREGORIAN_MONTH_NAMES_EN[idx]
            }
        }

        /**
         * Returns [startMsInclusive, endMsExclusive) for the given calendar year in [zoneId].
         */
        fun yearBounds(
            year: Int,
            calendar: WrappedCalendar,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Pair<Long, Long> {
            val startDate: LocalDate
            val endDate: LocalDate
            if (calendar == WrappedCalendar.JALALI) {
                startDate = toGregorian(year, 1, 1)
                endDate = toGregorian(year + 1, 1, 1)
            } else {
                startDate = LocalDate.of(year, 1, 1)
                endDate = LocalDate.of(year + 1, 1, 1)
            }
            val startMs = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val endMs = endDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
            return startMs to endMs
        }

        fun currentYear(calendar: WrappedCalendar, nowMs: Long = System.currentTimeMillis(), zoneId: ZoneId = ZoneId.systemDefault()): Int {
            val local = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
            return if (calendar == WrappedCalendar.JALALI) toJalali(local).year else local.year
        }

        /**
         * Seasonal banner window:
         * - Jalali: 20 Esfand through 15 Farvardin (shortly before Nowruz through after Sizdah Be-dar).
         * - Gregorian: Dec 15 through Jan 15.
         */
        fun isSeasonalBannerWindow(
            calendar: WrappedCalendar,
            nowMs: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            val local = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
            return if (calendar == WrappedCalendar.JALALI) {
                val j = toJalali(local)
                (j.month == 12 && j.day >= 20) || (j.month == 1 && j.day <= 15)
            } else {
                (local.monthValue == 12 && local.dayOfMonth >= 15) || (local.monthValue == 1 && local.dayOfMonth <= 15)
            }
        }
    }
}
