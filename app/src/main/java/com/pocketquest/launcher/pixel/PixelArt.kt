package com.pocketquest.launcher.pixel

/**
 * Turns an app icon into a small pixel-art sprite. Works on plain ARGB int arrays so
 * it runs (and is tested) without Android graphics.
 *
 * Pipeline: [downsample] the full-size icon, [quantize] every pixel to [PALETTE]
 * (and make soft edges fully opaque or fully clear), then [outline] it in ink.
 */
object PixelArt {
    /** Size of the finished sprite, including a 1px border for the outline. */
    const val GRID = 20

    const val INK = 0xFF080820.toInt()

    /** 32 colors in a 16-bit console spirit. Shared by every icon so they look like one set. */
    val PALETTE: IntArray = longArrayOf(
        0xFF080820, 0xFF303050, 0xFF586078, 0xFF8890A8, 0xFFB8C0D8, 0xFFF8F8F8,
        0xFF5C1820, 0xFFA82830, 0xFFE04040, 0xFFF89090,
        0xFF8A4A18, 0xFFE07028, 0xFFF8A040,
        0xFFB08818, 0xFFF8D030, 0xFFF8F0A0,
        0xFF1C5A28, 0xFF2C9A40, 0xFF60D060, 0xFFB8F0A0,
        0xFF145A6A, 0xFF28A0B0, 0xFF80E0E0,
        0xFF182878, 0xFF3060D8, 0xFF58A8F8, 0xFFA8D8FF,
        0xFF482080, 0xFF8848D0, 0xFFC890F8,
        0xFFC04888, 0xFFF0B090,
    ).map { it.toInt() }.toIntArray()

    fun alpha(c: Int) = (c ushr 24) and 0xFF
    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF

    /**
     * Area-averages a [srcW]x[srcH] image down to [dst]x[dst]. Colors are weighted by
     * alpha so transparent pixels don't darken edges.
     */
    fun downsample(src: IntArray, srcW: Int, srcH: Int, dst: Int): IntArray {
        require(src.size == srcW * srcH) { "src size ${src.size} != $srcW x $srcH" }
        val out = IntArray(dst * dst)
        for (dy in 0 until dst) {
            val y0 = dy * srcH / dst
            val y1 = maxOf(y0 + 1, (dy + 1) * srcH / dst)
            for (dx in 0 until dst) {
                val x0 = dx * srcW / dst
                val x1 = maxOf(x0 + 1, (dx + 1) * srcW / dst)
                var a = 0L; var r = 0L; var g = 0L; var b = 0L; var n = 0L
                for (y in y0 until y1) for (x in x0 until x1) {
                    val c = src[y * srcW + x]
                    val ca = alpha(c).toLong()
                    a += ca; r += red(c) * ca; g += green(c) * ca; b += blue(c) * ca; n++
                }
                out[dy * dst + dx] = if (a == 0L) 0 else
                    ((a / n).toInt() shl 24) or ((r / a).toInt() shl 16) or ((g / a).toInt() shl 8) or (b / a).toInt()
            }
        }
        return out
    }

    /** Perceptual-ish RGB distance ("redmean"), cheap and good enough for 32 colors. */
    fun distance(c1: Int, c2: Int): Int {
        val rm = (red(c1) + red(c2)) / 2
        val dr = red(c1) - red(c2)
        val dg = green(c1) - green(c2)
        val db = blue(c1) - blue(c2)
        return ((512 + rm) * dr * dr shr 8) + 4 * dg * dg + ((767 - rm) * db * db shr 8)
    }

    fun nearest(c: Int, palette: IntArray = PALETTE): Int {
        var best = palette[0]
        var bestD = Int.MAX_VALUE
        for (p in palette) {
            val d = distance(c, p)
            if (d < bestD) { bestD = d; best = p }
        }
        return best
    }

    /** Pixels under [alphaCutoff] become clear; the rest become the nearest palette color. */
    fun quantize(pixels: IntArray, palette: IntArray = PALETTE, alphaCutoff: Int = 128): IntArray =
        IntArray(pixels.size) { i ->
            val c = pixels[i]
            if (alpha(c) < alphaCutoff) 0 else nearest(c, palette)
        }

    /** Clear pixels that touch an opaque pixel (up, down, left, right) become [ink]. */
    fun outline(pixels: IntArray, size: Int, ink: Int = INK): IntArray {
        val out = pixels.copyOf()
        for (y in 0 until size) for (x in 0 until size) {
            val i = y * size + x
            if (alpha(pixels[i]) != 0) continue
            val touches = (x > 0 && alpha(pixels[i - 1]) != 0) ||
                (x < size - 1 && alpha(pixels[i + 1]) != 0) ||
                (y > 0 && alpha(pixels[i - size]) != 0) ||
                (y < size - 1 && alpha(pixels[i + size]) != 0)
            if (touches) out[i] = ink
        }
        return out
    }

    /** Places a [size]x[size] image in the middle of a larger empty canvas. */
    fun pad(pixels: IntArray, size: Int, newSize: Int): IntArray {
        val out = IntArray(newSize * newSize)
        val off = (newSize - size) / 2
        for (y in 0 until size) for (x in 0 until size) out[(y + off) * newSize + x + off] = pixels[y * size + x]
        return out
    }

    /** The whole pipeline: full-size ARGB icon in, [GRID]x[GRID] sprite out. */
    fun pixelate(src: IntArray, srcW: Int, srcH: Int): IntArray {
        val inner = GRID - 2
        val small = quantize(downsample(src, srcW, srcH, inner))
        return outline(pad(small, inner, GRID), GRID)
    }
}
