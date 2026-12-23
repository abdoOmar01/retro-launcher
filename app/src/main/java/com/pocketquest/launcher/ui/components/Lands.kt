package com.pocketquest.launcher.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.pocketquest.launcher.model.Land
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The five lands of EQUIP > SCENE. Each has three layers that pass at BACK, MIDDLE and FRONT speed.
 * Every shape comes from its column (or its number in a row of trees or houses) alone, so the land
 * goes on without end and a hill looks the same each time it is drawn. Heights are in blocks.
 */

/** How fast the layers pass, in dp a second. */
private const val BACK = 3
private const val MIDDLE = 8
private const val FRONT = 18

/**
 * The lowest the back layer of the newer lands gets. The sun and moon come up and go down behind
 * it: at the ends of their way their tops are 57 blocks up.
 */
internal const val HORIZON = 58

/** A number from 0 to 1 that belongs to thing [n] of a kind ([salt]); always the same one. */
internal fun roll(n: Int, salt: Int): Float {
    var h = n * 0x27D4EB2D + salt * 0x165667B1
    h = (h xor (h ushr 15)) * 0x2C1B3C6D
    h = (h xor (h ushr 12)) * 0x297A2D39
    h = h xor (h ushr 15)
    return (h ushr 8) / 0x1000000.toFloat()
}

/** How high the back layer of [land] is at [column]. */
internal fun backHeight(land: Land, column: Int): Double {
    val x = column.toDouble()
    return when (land) {
        Land.PEAKS -> 63 + 8 * sin(x / 13 + 2) + 4 * sin(x / 5.1)
        Land.SEA -> maxOf(HORIZON.toDouble(), island(column))
        Land.DESERT -> maxOf(59 + 1.0 * sin(x / 21), mesa(column))
        Land.FOREST -> 67 + 6 * sin(x / 19 + 1) + 3 * sin(x / 7.3)
        Land.TOWN -> 65 + 5 * sin(x / 23 + 4) + 2 * sin(x / 8.1)
    }
}

/** Islands on the horizon, one in each stretch of 80 columns; 0 where there is only sea. */
private fun island(column: Int): Double {
    val n = column.floorDiv(80)
    val half = 11 + roll(n, 1) * 9
    val from = column.mod(80) - (22 + roll(n, 2) * 36)
    val across = from / half
    if (abs(across) >= 1) return 0.0
    val peak = 6 + roll(n, 3) * 7
    return HORIZON + peak * (1 - across * across) + 1.5 * sin(column / 2.1)
}

/** Flat-topped rocks with a step on either side; 0 between them. */
private fun mesa(column: Int): Double {
    val n = column.floorDiv(54)
    val half = 9 + (roll(n, 4) * 9).toInt()
    val from = abs(column.mod(54) - 26)
    val top = 67 + (roll(n, 5) * 8).toInt()
    return when {
        from <= half -> top.toDouble()
        from <= half + 2 -> top - 4.0
        from <= half + 5 -> 62.0
        else -> 0.0
    }
}

private fun dune(column: Int): Double = 50 + 5 * sin(column / 17.0) + 2 * sin(column / 7.3)

private fun nearDune(column: Int): Double = 38 + 5 * sin(column / 13.0 + 1) + 1.5 * sin(column / 4.1)

/** A row of pines, one every [every] columns, standing on [ground]: each a point with [tier] rows to a branch. */
private fun pines(column: Int, every: Int, ground: Int, least: Int, more: Int, tier: Int, salt: Int): Int {
    // Trees reach into their neighbours' room, so the highest of three counts.
    var best = ground
    val home = column.floorDiv(every)
    for (n in home - 1..home + 1) {
        val tall = least + (roll(n, salt) * more).toInt()
        val from = abs(column - (n * every + every / 2 + (roll(n, salt + 1) * 3).toInt() - 1))
        // Straight sides that step in at each branch.
        val reach = from * 2 + (if (from % 2 == 1) tier else 0)
        best = maxOf(best, ground + tall - reach)
    }
    return best
}

/** Draws the land of this scene behind the fog that rolls [between] its middle and its front. */
internal fun Scene.drawLand(between: () -> Unit) {
    when (view.land) {
        Land.PEAKS -> peaks(between)
        Land.SEA -> sea(between)
        Land.DESERT -> desert(between)
        Land.FOREST -> forest(between)
        Land.TOWN -> town(between)
    }
}

private fun Scene.peaks(between: () -> Unit) {
    ridge(far(), BACK) { backHeight(Land.PEAKS, it) }
    ridge(look.far, MIDDLE) { 54 + 11 * sin(it / 9.0) + 4 * sin(it / 3.7) }
    between()
    ridge(look.near, FRONT) { 46 + 8 * sin(it / 6.0 + 1) + 4 * sin(it / 2.3) }
}

private fun Scene.sea(between: () -> Unit) {
    ridge(tone(far(), Color(0xFF5C9A8C)), BACK) { island(it) }
    val open = tone(far(), Color(0xFF3C8CD0))
    band(open, HORIZON)
    // Water gets deeper, and darker, towards you.
    val deep = tone(look.near, Color(0xFF1C5CA8))
    band(lerp(open, deep, 0.35f), 52)
    band(lerp(open, deep, 0.7f), 44)
    glitter()
    things(MIDDLE, every = 170, wide = 16) { n, x -> ship(x, 47 + (roll(n, 11) * 3).toInt()) }
    between()
    val foam = lerp(deep, Color(0xFFE8F4FF), 0.25f + 0.45f * light)
    waves(lerp(open, deep, 0.85f), lerp(deep, foam, 0.6f), 12) { 37 + 2 * sin(it / 5.0) + 1.2 * sin(it / 2.3) }
    waves(deep, foam, FRONT) { 29 + 3 * sin(it / 6.0 + 2) + 1.5 * sin(it / 2.7) }
}

/** Short bars of light on the water: some anywhere, most under the sun or moon. */
private fun Scene.glitter() {
    val shine = if (moment.sun != null) Color(0xFFFFF0B0) else Color(0xFFD8DCF0)
    val seen = 1f - view.kind.gloom
    val beat = if (twinkling) (millis / 700).toInt() else 0
    things(MIDDLE, every = 13, wide = 4) { n, x ->
        if ((n + beat).mod(3) != 0) bar(lerp(look.far, Color.White, 0.55f).copy(alpha = 0.35f), x, 40 + (roll(n, 12) * 15).toInt(), 2 + (roll(n, 13) * 3).toInt())
    }
    if (seen <= 0f) return
    val x = bodyX()
    for (row in 0 until 12) {
        val wide = 3 + row / 2 + (roll(row + beat, 14) * 4).toInt()
        if (roll(row + beat, 15) > 0.25f) bar(shine.copy(alpha = 0.6f * seen), x - (wide / 2) * block, HORIZON - 1 - row * 2, wide)
    }
}

private fun Scene.ship(x: Float, water: Int) {
    val hull = tone(look.near, Color(0xFF6A3A20))
    val sail = tone(look.far, Color(0xFFF4ECD8))
    for (row in 0..2) bar(hull, x + (2 - row) * block, water + row, 12 + row * 2 - 2)
    box(hull, x + 7 * block, water + 3, 1, 13)
    for (row in 0..9) {
        bar(sail, x + 8 * block, water + 4 + row, 6 - row / 2)
        if (row < 7) bar(sail, x + (3 + row / 2) * block, water + 4 + row, 4 - row / 2)
    }
}

/** A ridge of water with a light edge. */
private inline fun Scene.waves(color: Color, foam: Color, speed: Int, profile: (Int) -> Double) {
    columns(speed) { column, x ->
        val up = profile(column).roundToInt()
        column(color, x, up)
        // Foam only where the wave is high.
        if (profile(column - 1) <= profile(column)) box(foam, x, up - 1, 1, 1)
    }
}

private fun Scene.desert(between: () -> Unit) {
    val rock = tone(far(), Color(0xFFC07850))
    val rockShade = lerp(rock, look.near, 0.2f)
    columns(BACK) { column, x ->
        val up = backHeight(Land.DESERT, column).roundToInt()
        // The side away from the light is darker, and so is every step down.
        column(if (mesa(column) > mesa(column + 3)) rockShade else rock, x, up)
    }
    sand(tone(look.far, Color(0xFFE8B868)), MIDDLE, ::dune)
    between()
    val near = tone(look.near, Color(0xFFC88C48))
    val cactus = tone(look.near, Color(0xFF2E6A3C))
    things(FRONT, every = 52, wide = 9) { n, x ->
        val at = (roll(n, 21) * 30).toInt()
        cactus(cactus, x + at * block, nearDune(n * 52 + at + 4).roundToInt() - 2, 9 + (roll(n, 22) * 6).toInt())
    }
    sand(near, FRONT, ::nearDune)
}

/** Dunes, lit on the side that climbs. */
private inline fun Scene.sand(color: Color, speed: Int, profile: (Int) -> Double) {
    val shade = lerp(color, look.near, 0.28f)
    columns(speed) { column, x ->
        val up = profile(column)
        column(color, x, up.roundToInt())
        // The shaded side is a wedge below the crest, as deep as the slope is steep.
        val drop = ((profile(column - 2) - up) * 5).roundToInt()
        if (drop > 0) box(shade, x, up.roundToInt() - drop, 1, drop)
    }
}

/** A saguaro nine blocks wide with its two arms at different heights. */
private fun Scene.cactus(color: Color, x: Float, foot: Int, tall: Int) {
    box(color, x + 3 * block, foot, 3, tall)
    box(color, x, foot + tall / 2, 2, 4)
    box(color, x, foot + tall / 2, 4, 1)
    box(color, x + 7 * block, foot + tall / 2 - 2, 2, 5)
    box(color, x + 5 * block, foot + tall / 2 - 2, 4, 1)
}

private fun Scene.forest(between: () -> Unit) {
    ridge(tone(far(), Color(0xFF7CAE94)), BACK) { backHeight(Land.FOREST, it) }
    ridge(tone(look.far, Color(0xFF3C8058)), MIDDLE) { pines(it, every = 6, ground = 45, least = 9, more = 8, tier = 1, salt = 31).toDouble() }
    between()
    ridge(tone(look.near, Color(0xFF1C5038)), FRONT) { pines(it, every = 11, ground = 28, least = 15, more = 13, tier = 2, salt = 33).toDouble() }
}

private fun Scene.town(between: () -> Unit) {
    ridge(tone(far(), Color(0xFF80B08C)), BACK) { backHeight(Land.TOWN, it) }
    val windows = if (light < 0.6f) Color(0xFFF8D070) else tone(look.near, Color(0xFF405878))
    castle()
    // The far side of town: walls and gables that touch.
    val farWall = tone(look.far, Color(0xFFB8A890))
    val farRoof = tone(look.far, Color(0xFF9A6458))
    band(farWall, 44)
    things(MIDDLE, every = 13, wide = 15) { n, x ->
        val wall = 45 + (roll(n, 41) * 6).toInt()
        house(x, wide = 13, wall, farWall, farRoof)
        if (roll(n, 62) > 0.35f) box(windows, x + (3 + (roll(n, 63) * 5).toInt()) * block, wall - 4, 2, 2)
    }
    between()
    val ground = tone(look.near, Color(0xFF4C7C48))
    val bush = lerp(ground, look.near, 0.3f)
    things(FRONT, every = 34, wide = 38) { n, x ->
        val wall = 35 + (roll(n, 44) * 5).toInt()
        val paint = HOUSES[(roll(n, 45) * HOUSES.size).toInt()]
        val roof = tone(look.near, ROOFS[(roll(n, 46) * ROOFS.size).toInt()])
        // A round tree in the garden next to it.
        val tree = 27 * block + x
        box(tone(look.near, Color(0xFF5A3C28)), tree + 2 * block, 26, 1, 6)
        for ((row, inset) in intArrayOf(1, 0, 0, 0, 1, 2).withIndex()) bar(bush, tree + (inset - 1) * block, 31 + row, 7 - 2 * inset)
        // Smoke would be too much; a chimney will do.
        box(roof, x + 17 * block, wall + 3, 3, 7)
        house(x, wide = 23, wall, tone(look.near, paint), roof)
        for (i in 0..2) {
            // At night someone has always gone to bed.
            val lit = light >= 0.6f || roll(n * 3 + i, 47) > 0.3f
            box(if (lit) windows else lerp(look.near, Color.Black, 0.3f), x + (3 + i * 7) * block, wall - 6, 3, 3)
        }
    }
    band(ground, 26)
}

private val HOUSES = arrayOf(Color(0xFFE8D8B0), Color(0xFFD0B8A0), Color(0xFFB8C4D0))
private val ROOFS = arrayOf(Color(0xFFB04C3C), Color(0xFF8C5038), Color(0xFF4C6490))

/** Walls from the ground up to [wall] with a stepped gable that sticks out a block on both sides. */
private fun Scene.house(x: Float, wide: Int, wall: Int, paint: Color, roof: Color) {
    box(paint, x, 24, wide, wall - 24)
    var row = 0
    while (wide + 2 - 2 * row > 0) {
        bar(roof, x + (row - 1) * block, wall + row, wide + 2 - 2 * row)
        row++
    }
}

/** A castle on the hills behind the roofs, every now and then. */
private fun Scene.castle() {
    val stone = tone(far(), Color(0xFF98A0B4))
    val dark = lerp(stone, look.near, 0.45f)
    val flag = tone(look.far, Color(0xFFD84848))
    things(5, every = 150, wide = 40) { n, start ->
        val x = start + (roll(n, 51) * 60).toInt() * block
        fun tower(at: Int, wide: Int, top: Int) {
            box(stone, x + at * block, 40, wide, top - 40)
            for (i in 0..wide step 2) box(stone, x + (at + i - if (i == wide) 1 else 0) * block, top, 1, 2)
            box(dark, x + (at + wide / 2) * block, top - 6, 1, 3)
        }
        box(stone, x + 4 * block, 40, 26, 25)
        for (i in 0 until 26 step 3) box(stone, x + (4 + i) * block, 65, 2, 2)
        tower(0, 7, 74)
        tower(13, 8, 80)
        tower(27, 7, 72)
        box(dark, x + 17 * block, 82, 1, 6)
        box(flag, x + 18 * block, 85, 5, 3)
    }
}

/** The color of the farthest hills: the haze takes almost half of it. */
private fun Scene.far(): Color = lerp(look.far, look.bottom, 0.45f)

/**
 * What [day], a color as it is at noon, turns to now. [base] is what the mountains have at this depth;
 * at night, at dawn and dusk and under grey skies everything leans towards it.
 */
private fun Scene.tone(base: Color, day: Color): Color {
    val night = lerp(base, lerp(Color.Black, day, 0.3f), 0.45f)
    return lerp(night, day, light * (1f - 0.65f * view.kind.gloom))
}

private val Scene.light: Float get() = moment.light

// ---- Brushes ------------------------------------------------------------------------------

/** Calls [draw] for each column in view of a layer that passes at [dpPerSecond]. */
private inline fun Scene.columns(dpPerSecond: Int, draw: (column: Int, x: Float) -> Unit) {
    val scrolled = scrolled(dpPerSecond)
    val first = floor(scrolled / block).toInt()
    for (column in first..first + (width / block).toInt() + 1) draw(column, (column * block.toDouble() - scrolled).toFloat())
}

/** Calls [draw] for each thing in view, [wide] blocks at most, of a row with one [every] so many blocks. */
private inline fun Scene.things(dpPerSecond: Int, every: Int, wide: Int, draw: (n: Int, x: Float) -> Unit) {
    val scrolled = scrolled(dpPerSecond)
    // A thing may start up to one place further on (see the castle), so look one back as well.
    val first = floor((scrolled / block - wide) / every).toInt() - 1
    val last = floor((scrolled + width) / block / every).toInt()
    for (n in first..last) draw(n, (n.toDouble() * every * block - scrolled).toFloat())
}

private inline fun Scene.ridge(color: Color, dpPerSecond: Int, profile: (Int) -> Double) =
    columns(dpPerSecond) { column, x -> column(color, x, profile(column)) }

/** One column from the bottom of the screen to [up] blocks high. */
private fun Scene.column(color: Color, x: Float, up: Double) {
    val top = top(up)
    if (top < height) to.drawRect(color, Offset(x, top), Size(block + 0.5f, height - top))
}

private fun Scene.column(color: Color, x: Float, up: Int) = column(color, x, up.toDouble())

/** Everything below [up] blocks. */
private fun Scene.band(color: Color, up: Int) {
    val top = top(up.toDouble())
    to.drawRect(color, Offset(0f, top), Size(width, height - top))
}

/** A box [wide] blocks by [tall], its foot [foot] blocks up. */
private fun Scene.box(color: Color, x: Float, foot: Int, wide: Int, tall: Int) {
    if (x > width || x + wide * block < 0) return
    val top = top((foot + tall).toDouble())
    // On whole screen pixels, so boxes that touch leave no seam between them.
    val left = floor(x)
    to.drawRect(color, Offset(left, top), Size(floor(x + wide * block) - left, top(foot.toDouble()) - top))
}

private fun Scene.bar(color: Color, x: Float, foot: Int, wide: Int) = box(color, x, foot, wide, 1)

private fun Scene.top(up: Double): Float = floor(height - (up * scale).roundToInt() * block)
