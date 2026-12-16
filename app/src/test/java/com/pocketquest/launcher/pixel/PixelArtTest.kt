package com.pocketquest.launcher.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class PixelArtTest {
    private val red = 0xFFE03838.toInt()

    /** A red disc on a clear background, like a round adaptive icon. */
    private fun disc(size: Int): IntArray = IntArray(size * size) { i ->
        val x = i % size; val y = i / size
        if (hypot(x - size / 2.0 + 0.5, y - size / 2.0 + 0.5) < size * 0.42) red else 0
    }

    @Test fun `quantize uses only palette colors or transparency`() {
        val noisy = IntArray(500) { i -> (0xFF shl 24) or (i * 2654435761L.toInt() and 0xFFFFFF) }
        val palette = PixelArt.PALETTE.toSet()
        PixelArt.quantize(noisy).forEach { assertTrue(it == 0 || it in palette) }
    }

    @Test fun `quantize clears faint pixels and keeps solid ones`() {
        val out = PixelArt.quantize(intArrayOf(0x40FFFFFF, 0xC0FFFFFF.toInt()))
        assertEquals(0, out[0])
        assertEquals(0xFFF8F8F8.toInt(), out[1])
    }

    @Test fun `nearest color of a palette color is itself`() {
        PixelArt.PALETTE.forEach { assertEquals(it, PixelArt.nearest(it)) }
    }

    @Test fun `downsample of a flat color keeps the color`() {
        val flat = IntArray(64 * 64) { red }
        PixelArt.downsample(flat, 64, 64, 8).forEach { assertEquals(red, it) }
    }

    @Test fun `downsample ignores the color of transparent pixels`() {
        // Half clear-white, half solid red: the average must stay red, at half alpha.
        val src = IntArray(4) { if (it % 2 == 0) 0x00FFFFFF else red }
        val c = PixelArt.downsample(src, 2, 2, 1)[0]
        assertEquals(PixelArt.red(red), PixelArt.red(c))
        assertEquals(PixelArt.green(red), PixelArt.green(c))
        assertEquals(127, PixelArt.alpha(c))
    }

    @Test fun `outline rings opaque pixels in ink`() {
        val size = 3
        val center = IntArray(size * size).also { it[4] = red }
        val out = PixelArt.outline(center, size)
        listOf(1, 3, 5, 7).forEach { assertEquals(PixelArt.INK, out[it]) }   // edges touch the center
        listOf(0, 2, 6, 8).forEach { assertEquals(0, out[it]) }               // corners do not
        assertEquals(red, out[4])
    }

    @Test fun `pixelate makes a GRID sprite with a clear border, ink ring and palette fill`() {
        val out = PixelArt.pixelate(disc(108), 108, 108)
        val g = PixelArt.GRID
        assertEquals(g * g, out.size)
        // The outermost row and column stay clear (the disc never reaches them).
        for (i in 0 until g) {
            assertEquals(0, out[i])
            assertEquals(0, out[i * g])
        }
        val mid = out[(g / 2) * g + g / 2]
        assertEquals(PixelArt.nearest(red), mid)
        assertTrue("disc should be outlined in ink", out.count { it == PixelArt.INK } > 8)
        val palette = PixelArt.PALETTE.toSet()
        out.forEach { assertTrue(it == 0 || it in palette) }
    }
}
