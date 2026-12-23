package com.pocketquest.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {
    @Test fun `every code Open-Meteo reports has a kind`() {
        val kinds = mapOf(
            WeatherKind.CLEAR to listOf(0, 1), WeatherKind.CLOUDY to listOf(2), WeatherKind.OVERCAST to listOf(3),
            WeatherKind.FOG to listOf(45, 48), WeatherKind.DRIZZLE to listOf(51, 53, 55, 56, 57),
            WeatherKind.RAIN to listOf(61, 63, 65, 66, 67, 80, 81, 82), WeatherKind.SNOW to listOf(71, 73, 75, 77, 85, 86),
            WeatherKind.STORM to listOf(95, 96, 99),
        )
        kinds.forEach { (kind, codes) -> codes.forEach { assertEquals("code $it", kind, WeatherKind.of(it)) } }
        assertNull(WeatherKind.of(-1))
        assertNull(WeatherKind.of(42))
    }

    @Test fun `a report goes stale after three hours and is renewed after half an hour`() {
        val minute = 60_000L
        val w = Weather(WeatherKind.RAIN, fetchedAt = 1_000 * minute)
        assertEquals(WeatherKind.RAIN, w.kindAt(1_180 * minute))
        assertNull(w.kindAt(1_181 * minute))
        assertFalse(w.isDue(1_029 * minute))
        assertTrue(w.isDue(1_030 * minute))
        // The phone's clock was set back a day.
        assertNull(w.kindAt(-400 * minute))
        assertTrue(w.isDue(-400 * minute))
    }

    @Test fun `lightning is one short flash, never closer than eight seconds`() {
        val starts = (0L until 3_600_000L step 10).filter { Lightning.flashes(it) && !Lightning.flashes(it - 10) }
        assertTrue("${starts.size}", starts.size > 300)
        assertTrue(starts.zipWithNext().all { (a, b) -> b - a >= 8_000 })
        starts.forEach { assertFalse(Lightning.flashes(it + 200)) }
    }
}
