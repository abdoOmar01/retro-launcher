package com.pocketquest.launcher.model

import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
    private fun channel(c: Long, shift: Int): Double {
        val v = ((c shr shift) and 0xFF) / 255.0
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(c: Long) = 0.2126 * channel(c, 16) + 0.7152 * channel(c, 8) + 0.0722 * channel(c, 0)

    private fun contrast(a: Long, b: Long): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test fun `secondary and primary text stay readable on every window color`() {
        val mist = 0xFFD0D8F0
        val white = 0xFFF8F8F8
        WindowPalette.entries.forEach { p ->
            // The bottom of the gradient is the lightest part, so the hardest case.
            assertTrue("mist on ${p.label}: ${contrast(mist, p.bottom)}", contrast(mist, p.bottom) >= 4.5)
            assertTrue("white on ${p.label}", contrast(white, p.bottom) >= 4.5)
        }
    }

    @Test fun `the sky follows the hour`() {
        assertEquals(SkyPhase.NIGHT, SkyPhase.at(0))
        assertEquals(SkyPhase.NIGHT, SkyPhase.at(4))
        assertEquals(SkyPhase.DAWN, SkyPhase.at(5))
        assertEquals(SkyPhase.DAWN, SkyPhase.at(7))
        assertEquals(SkyPhase.DAY, SkyPhase.at(8))
        assertEquals(SkyPhase.DAY, SkyPhase.at(16))
        assertEquals(SkyPhase.DUSK, SkyPhase.at(17))
        assertEquals(SkyPhase.DUSK, SkyPhase.at(19))
        assertEquals(SkyPhase.NIGHT, SkyPhase.at(20))
        assertEquals(SkyPhase.NIGHT, SkyPhase.at(23))
    }
}
