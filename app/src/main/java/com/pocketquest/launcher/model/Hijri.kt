package com.pocketquest.launcher.model

import java.time.DateTimeException
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** The date in the Hijri calendar, by Android's own Umm al-Qura tables. */
object Hijri {
    /** Short enough for the TIME window, and only letters the pixel fonts have. */
    private val MONTHS = listOf(
        "MUHARRAM", "SAFAR", "RABI I", "RABI II", "JUMADA I", "JUMADA II",
        "RAJAB", "SHABAN", "RAMADAN", "SHAWWAL", "DHU QADA", "DHU HIJJA",
    )

    /**
     * Like "14 RAJAB 1448", or null for a day outside the tables. [offset] moves it by whole
     * days, for places where the month starts by sighting the moon.
     */
    fun format(date: LocalDate, offset: Int = 0): String? = try {
        val hijri = HijrahDate.from(date.plusDays(offset.toLong()))
        val month = MONTHS[hijri.get(ChronoField.MONTH_OF_YEAR) - 1]
        "${hijri.get(ChronoField.DAY_OF_MONTH)} $month ${hijri.get(ChronoField.YEAR)}"
    } catch (e: DateTimeException) {
        null
    }
}
