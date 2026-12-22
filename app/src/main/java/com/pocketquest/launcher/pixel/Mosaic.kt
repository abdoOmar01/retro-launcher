package com.pocketquest.launcher.pixel

import kotlin.math.min

/** A picture of [width] x [height] ARGB pixels, drawn with each one [block] dp wide. */
class Mosaic(val width: Int, val height: Int, val pixels: IntArray, val block: Int = 1)

/**
 * The steps between the 16-bit screen and PORTAL's full color, on plain ARGB arrays like
 * [PixelArt] so they run (and are tested) without Android graphics.
 *
 * The 16-bit screen breaks into ever bigger blocks; the biggest ones turn, here and there,
 * into the new screen in the 16-bit palette; then those shrink and gain their real colors.
 */
object Mosaics {
    /** Block sizes in dp, each twice the last. */
    val BLOCKS = listOf(4, 8, 16, 32)

    /** How many steps the biggest blocks take to turn over. */
    const val FLIPS = 4

    /** Every frame from [home] to [portal], both pictures at one pixel per dp. The way back is the same, reversed. */
    fun frames(home: Mosaic, portal: Mosaic): List<Mosaic> {
        val from = levels(home)
        val to = levels(portal).map { if (it.block >= 16) sixteenBit(it) else it }
        val flips = (1..FLIPS).map { flip(from.last(), to.last(), it / FLIPS.toFloat()) }
        return from + flips + to.reversed().drop(1)
    }

    private fun levels(picture: Mosaic): List<Mosaic> {
        val first = shrink(picture, BLOCKS.first())
        return generateSequence(first) { shrink(it, 2) }.take(BLOCKS.size).toList()
    }

    /** Averages each [by] x [by] square to one pixel, weighted by alpha so clear pixels add no color. */
    fun shrink(src: Mosaic, by: Int): Mosaic {
        val w = (src.width + by - 1) / by
        val h = (src.height + by - 1) / by
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var a = 0; var r = 0; var g = 0; var b = 0; var n = 0
            for (sy in y * by until min((y + 1) * by, src.height)) for (sx in x * by until min((x + 1) * by, src.width)) {
                val c = src.pixels[sy * src.width + sx]
                val ca = PixelArt.alpha(c)
                a += ca; r += PixelArt.red(c) * ca; g += PixelArt.green(c) * ca; b += PixelArt.blue(c) * ca; n++
            }
            out[y * w + x] = if (a == 0) 0 else ((a / n) shl 24) or ((r / a) shl 16) or ((g / a) shl 8) or (b / a)
        }
        return Mosaic(w, h, out, src.block * by)
    }

    /** Snaps solid pixels to the icon palette. See-through ones, where the wallpaper shows, stay as they are. */
    fun sixteenBit(m: Mosaic): Mosaic = Mosaic(
        m.width, m.height,
        IntArray(m.pixels.size) { i ->
            val c = m.pixels[i]
            if (PixelArt.alpha(c) < 128) c else (c and 0xFF000000.toInt()) or (PixelArt.nearest(c) and 0xFFFFFF)
        },
        m.block,
    )

    /** [share] (0 to 1) of the pixels from [to], scattered over the picture; the rest from [from]. */
    fun flip(from: Mosaic, to: Mosaic, share: Float): Mosaic = Mosaic(
        from.width, from.height,
        IntArray(from.pixels.size) { i -> if (turn(i % from.width, i / from.width) < share) to.pixels[i] else from.pixels[i] },
        from.block,
    )

    /** When the block at ([x], [y]) turns over, from 0 to just under 1. Looks random, but never changes. */
    private fun turn(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65536f
    }
}
