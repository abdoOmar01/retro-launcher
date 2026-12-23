package com.pocketquest.launcher.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HijriTest {
    @Test fun `days have their Umm al-Qura date`() {
        assertEquals("14 RAJAB 1448", Hijri.format(LocalDate.of(2026, 12, 23)))
        // Official starts of Ramadan and of the new year in Saudi Arabia.
        assertEquals("1 RAMADAN 1445", Hijri.format(LocalDate.of(2024, 3, 11)))
        assertEquals("1 MUHARRAM 1446", Hijri.format(LocalDate.of(2024, 7, 7)))
    }

    @Test fun `the offset moves it by days, over the end of a month or year too`() {
        assertEquals("12 RAJAB 1448", Hijri.format(LocalDate.of(2026, 12, 23), -2))
        assertEquals("29 SHABAN 1445", Hijri.format(LocalDate.of(2024, 3, 11), -1))
        assertEquals("1 MUHARRAM 1446", Hijri.format(LocalDate.of(2024, 7, 6), 1))
    }

    @Test fun `every month has a short name of its own`() {
        val year = (0L until 354).mapNotNull { Hijri.format(LocalDate.of(2025, 6, 26).plusDays(it)) }
        assertEquals(12, year.map { it.substringAfter(' ') }.distinct().size)
        assertEquals("29 DHU HIJJA 1447".length, year.maxOf { it.length })
    }

    @Test fun `days outside the tables have none`() {
        assertNull(Hijri.format(LocalDate.of(1800, 1, 1)))
        assertNull(Hijri.format(LocalDate.of(2300, 1, 1)))
    }
}
