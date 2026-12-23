package com.pocketquest.launcher.model

import java.time.Instant
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoonTest {
    private fun at(time: String) = Moon.at(Instant.parse(time).toEpochMilli())

    /** Degrees between two places on the circle. */
    private fun apart(a: Double, b: Double) = abs((a - b + 180).mod(360.0) - 180)

    /** Published times of new, full and quarter moons; two of the new moons were solar eclipses. */
    @Test fun `known moons are where the almanac has them`() {
        val known = mapOf(
            "2024-04-08T18:21:00Z" to 0.0,
            "2026-08-12T17:37:00Z" to 0.0,
            "2025-01-06T23:56:00Z" to 90.0,
            "2025-03-14T06:55:00Z" to 180.0,
            "2026-12-24T01:28:00Z" to 180.0,
        )
        for ((time, angle) in known) assertEquals(time, 0.0, apart(at(time).angle, angle), 0.6)
    }

    @Test fun `the shape follows the angle`() {
        assertEquals(0.0, MoonPhase(0.0).lit, 0.001)
        assertEquals(0.5, MoonPhase(90.0).lit, 0.001)
        assertEquals(1.0, MoonPhase(180.0).lit, 0.001)
        assertTrue(MoonPhase(60.0).waxing)
        assertFalse(MoonPhase(200.0).waxing)
    }

    @Test fun `every shape has its name`() {
        val names = (0 until 360 step 45).map { MoonPhase(it.toDouble()).label }
        assertEquals(
            listOf(
                "new moon", "waxing crescent", "first quarter", "waxing gibbous",
                "full moon", "waning gibbous", "last quarter", "waning crescent",
            ),
            names,
        )
        assertEquals("new moon", MoonPhase(359.0).label)
        assertEquals("waning crescent", MoonPhase(350.0).label)
    }

    /** Real days differ (11 to 15 degrees), but the moon never stands still, turns back or jumps. */
    @Test fun `it moves on steadily for years`() {
        val hour = 3_600_000L
        var before = at("2025-01-01T00:00:00Z").angle
        for (i in 1..24 * 365 * 5) {
            val now = Moon.at(Instant.parse("2025-01-01T00:00:00Z").toEpochMilli() + i * hour).angle
            assertTrue("$i: $before to $now", (now - before).mod(360.0) in 0.4..0.7)
            before = now
        }
    }
}
