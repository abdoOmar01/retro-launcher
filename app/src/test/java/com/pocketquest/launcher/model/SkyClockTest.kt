package com.pocketquest.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyClockTest {
    private fun hm(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test fun `the sun crosses from sunrise to sunset`() {
        assertEquals(0f, SkyClock.at(hm(6, 30)).sun!!, 0f)
        assertEquals(0.5f, SkyClock.at(hm(12, 30)).sun!!, 0.001f)
        assertTrue(SkyClock.at(hm(18, 29)).sun!! > 0.99f)
        assertNull(SkyClock.at(hm(18, 30)).sun)
    }

    @Test fun `the moon follows, right through midnight`() {
        assertEquals(0f, SkyClock.at(hm(18, 30)).moon!!, 0f)
        assertEquals(0.5f, SkyClock.at(hm(0, 30)).moon!!, 0.001f)
        assertTrue(SkyClock.at(hm(23, 59)).moon!! < SkyClock.at(0).moon!!)
        assertTrue(SkyClock.at(hm(6, 29)).moon!! > 0.99f)
        assertNull(SkyClock.at(hm(6, 30)).moon)
    }

    @Test fun `each hour has its look`() {
        fun look(hour: Int, minute: Int = 0) = SkyClock.at(hm(hour, minute)).let { if (it.mix < 0.5f) it.from else it.to }
        assertEquals(SkyPhase.NIGHT, look(0))
        assertEquals(SkyPhase.NIGHT, look(5))
        assertEquals(SkyPhase.DAWN, look(6, 30))
        assertEquals(SkyPhase.DAY, look(8))
        assertEquals(SkyPhase.DAY, look(17))
        assertEquals(SkyPhase.DUSK, look(18, 30))
        assertEquals(SkyPhase.NIGHT, look(20))
    }

    private val SkyMoment.weights: Map<SkyPhase, Float>
        get() = SkyPhase.entries.associateWith { (if (it == from) 1 - mix else 0f) + (if (it == to) mix else 0f) }

    /** Every minute, for ordinary days and odd ones: one light is up and nothing jumps. */
    @Test fun `the sky never jumps`() {
        val days = listOf(null to null, hm(8, 15) to hm(16, 0), hm(4) to hm(22, 30), hm(3) to hm(0, 40), hm(11) to hm(12, 10), hm(1, 10) to hm(0, 5))
        for ((rise, set) in days) {
            var before = SkyClock.at(SkyClock.DAY_MINUTES - 1, rise, set)
            for (minute in 0 until SkyClock.DAY_MINUTES) {
                val now = SkyClock.at(minute, rise, set)
                assertTrue("$rise-$set at $minute: $now", (now.sun == null) != (now.moon == null))
                assertTrue("$now", now.mix in 0f..1f && (now.sun ?: now.moon)!! in 0f..1f)
                SkyPhase.entries.forEach {
                    assertEquals("$rise-$set at $minute, $it", before.weights.getValue(it), now.weights.getValue(it), 0.05f)
                }
                before = now
            }
        }
    }

    @Test fun `real sun times move the day, also with a sunset past midnight`() {
        assertEquals(0f, SkyClock.at(hm(8, 15), hm(8, 15), hm(16)).sun!!, 0f)
        assertNotNull(SkyClock.at(hm(17), hm(8, 15), hm(16)).moon)
        assertNotNull(SkyClock.at(hm(0, 20), hm(3), hm(0, 40)).sun)
        assertNotNull(SkyClock.at(hm(1), hm(3), hm(0, 40)).moon)
    }

    @Test fun `missing or impossible sun times fall back to an ordinary day`() {
        val usual = SkyClock.at(hm(10))
        assertEquals(usual, SkyClock.at(hm(10), null, hm(16)))
        assertEquals(usual, SkyClock.at(hm(10), hm(9), null))
        assertEquals(usual, SkyClock.at(hm(10), 0, 0))
        assertEquals(usual, SkyClock.at(hm(10), hm(12), hm(12, 20)))
    }
}
