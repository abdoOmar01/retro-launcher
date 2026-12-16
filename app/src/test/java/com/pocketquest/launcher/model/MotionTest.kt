package com.pocketquest.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MotionTest {
    private fun reduced(motion: Motion, system: Boolean) =
        UiState(settings = Settings(motion = motion), systemReducedMotion = system).reduceMotion

    @Test fun `AUTO follows Android, FULL and LESS ignore it`() {
        assertEquals(false, reduced(Motion.AUTO, system = false))
        assertEquals(true, reduced(Motion.AUTO, system = true))
        assertEquals(false, reduced(Motion.FULL, system = true))
        assertEquals(true, reduced(Motion.LESS, system = false))
    }
}
