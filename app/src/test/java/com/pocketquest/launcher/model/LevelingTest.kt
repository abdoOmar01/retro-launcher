package com.pocketquest.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelingTest {
    @Test fun `level n starts at n minus 1 squared launches`() {
        assertEquals(1, Leveling.levelFor(0))
        assertEquals(2, Leveling.levelFor(1))
        assertEquals(2, Leveling.levelFor(3))
        assertEquals(3, Leveling.levelFor(4))
        assertEquals(4, Leveling.levelFor(9))
        assertEquals(11, Leveling.levelFor(100))
    }

    @Test fun `negative counts are level 1`() {
        assertEquals(1, Leveling.levelFor(-5))
        assertEquals(0, Leveling.progressPercent(-5))
    }

    @Test fun `progress runs from 0 to just under 100 within a level`() {
        assertEquals(0, Leveling.progressPercent(4))   // start of LV 3 (4..8)
        assertEquals(40, Leveling.progressPercent(6))
        assertEquals(80, Leveling.progressPercent(8))
        assertEquals(0, Leveling.progressPercent(9))   // LV 4 begins
    }

    @Test fun `level caps at 99 with a full bar`() {
        assertEquals(99, Leveling.levelFor(1_000_000))
        assertEquals(100, Leveling.progressPercent(1_000_000))
    }
}
