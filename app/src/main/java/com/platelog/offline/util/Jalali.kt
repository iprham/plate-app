package com.platelog.offline.util

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Gregorian -> Jalali (Solar Hijri) conversion. Verified against known reference dates. */
object Jalali {
    data class Date(val year: Int, val month: Int, val day: Int) {
        /** "YYYY/MM/DD" with ASCII digits. */
        fun format(): String = "%04d/%02d/%02d".format(year, month, day)
    }

    private val gDaysBeforeMonth = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)

    fun fromGregorian(gy: Int, gm: Int, gd: Int): Date {
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 +
            gd + gDaysBeforeMonth[gm - 1]
        var jy = -1595 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + days / 31
            jd = 1 + days % 31
        } else {
            jm = 7 + (days - 186) / 30
            jd = 1 + (days - 186) % 30
        }
        return Date(jy, jm, jd)
    }

    fun fromEpoch(millis: Long, zone: ZoneId = ZoneId.systemDefault()): Date {
        val z = ZonedDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
        return fromGregorian(z.year, z.monthValue, z.dayOfMonth)
    }

    /** "HH:mm" in the device's local time zone, ASCII digits. */
    fun timeOf(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val z = ZonedDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
        return "%02d:%02d".format(z.hour, z.minute)
    }
}
