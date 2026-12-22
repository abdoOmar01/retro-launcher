package com.pocketquest.launcher.pixel

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MosaicTest {
    private val red = 0xFFFF0000.toInt()
    private val teal = 0xFF2090A0.toInt()

    private fun plain(w: Int, h: Int, color: Int) = Mosaic(w, h, IntArray(w * h) { color })

    @Test fun `frames grow, turn over and shrink again`() {
        val frames = Mosaics.frames(plain(390, 844, red), plain(390, 844, teal))
        assertEquals(listOf(4, 8, 16, 32, 32, 32, 32, 32, 16, 8, 4), frames.map { it.block })
        // Every frame reaches the screen's far edges.
        frames.forEach { assertTrue(it.width * it.block >= 390 && it.height * it.block >= 844) }
    }

    @Test fun `it starts as the old screen, ends as the new one, and passes through the palette`() {
        val frames = Mosaics.frames(plain(64, 64, red), plain(64, 64, teal))
        assertTrue(frames.first().pixels.all { it == red })
        assertTrue(frames.last().pixels.all { it == teal })
        val turned = frames[7]
        assertTrue(turned.pixels.all { it in PixelArt.PALETTE.toList() })
    }

    @Test fun `each turning step has more of the new screen than the last`() {
        val frames = Mosaics.frames(plain(390, 844, red), plain(390, 844, teal))
        val left = frames.subList(3, 8).map { f -> f.pixels.count { it == red } }
        assertEquals(left.sortedDescending().distinct(), left)
        assertEquals(0, left.last())
    }

    @Test fun `see-through parts stay see-through, so the wallpaper shows`() {
        val scrim = 0x33000000
        val frames = Mosaics.frames(plain(64, 64, red), plain(64, 64, scrim))
        assertTrue(frames.drop(7).all { f -> f.pixels.all { it == scrim } })
        assertTrue(Mosaics.frames(plain(64, 64, red), plain(64, 64, 0)).last().pixels.all { it == 0 })
    }

    @Test fun `clear pixels do not darken the ones beside them, and odd edges are kept`() {
        val m = Mosaics.shrink(Mosaic(3, 1, intArrayOf(red, 0, teal)), 2)
        assertEquals(2 to 1, m.width to m.height)
        assertArrayEquals(intArrayOf(0x7FFF0000, teal), m.pixels)
    }
}
