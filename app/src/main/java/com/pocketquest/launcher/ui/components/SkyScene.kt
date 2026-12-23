package com.pocketquest.launcher.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.pocketquest.launcher.model.Lightning
import com.pocketquest.launcher.model.Moon
import com.pocketquest.launcher.model.MoonPhase
import com.pocketquest.launcher.model.SkyClock
import com.pocketquest.launcher.model.SkyMoment
import com.pocketquest.launcher.model.SkyPhase
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.ui.theme.Retro
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.delay

private class Star(val x: Float, val y: Float, val big: Boolean, val alpha: Float, val group: Int)

private val stars: List<Star> = Random(7).let { r ->
    List(60) { Star(r.nextFloat(), r.nextFloat() * 0.85f, r.nextFloat() > 0.8f, 0.4f + r.nextFloat() * 0.6f, r.nextInt(3)) }
}

/** A raindrop or snowflake: where it starts (0 to 1) and how fast it is next to the others. */
private class Drop(val x: Float, val y: Float, val speed: Float)

private val drops: List<Drop> = Random(11).let { r ->
    List(WeatherKind.entries.maxOf { it.drops }) { Drop(r.nextFloat(), r.nextFloat(), 0.8f + r.nextFloat() * 0.4f) }
}

/** Rows of blocks from top to bottom, each as (first block, blocks), and how fast the cloud drifts in dp a second. */
private class CloudShape(val speed: Float, vararg val rows: Pair<Int, Int>)

private val smallCloud = CloudShape(10f, 5 to 5, 3 to 13, 1 to 17, 0 to 19)
private val middleCloud = CloudShape(14f, 9 to 6, 7 to 10, 3 to 17, 1 to 22, 0 to 25, 1 to 23)

/** Big means near, so it also goes by fastest. */
private val bigCloud = CloudShape(18f, 16 to 7, 6 to 19, 4 to 24, 1 to 30, 0 to 33, 2 to 29)

/** A cloud: where along its loop (0 to 1), and how many blocks up its top is. */
private class Cloud(val shape: CloudShape, val x: Float, val up: Float)

/**
 * Clouds of one shape keep their distance, as they are equally fast. The first two pairs are half
 * a loop apart, so even a clear sky always has some on screen. They sit where the sky shows
 * between the windows; a few of the later ones are higher up.
 */
private val clouds: List<Cloud> = listOf(
    Cloud(bigCloud, 0.30f, 91f), Cloud(smallCloud, 0.05f, 80f), Cloud(bigCloud, 0.80f, 86f), Cloud(smallCloud, 0.55f, 88f),
    Cloud(middleCloud, 0.15f, 84f), Cloud(middleCloud, 0.65f, 93f), Cloud(middleCloud, 0.40f, 150f),
    Cloud(bigCloud, 0.05f, 95f), Cloud(smallCloud, 0.80f, 92f), Cloud(middleCloud, 0.90f, 88f), Cloud(bigCloud, 0.55f, 94f),
    Cloud(smallCloud, 0.30f, 76f), Cloud(bigCloud, 0.45f, 210f), Cloud(middleCloud, 0.30f, 95f),
)

/** Colors of one [SkyPhase]: the sky gradient, the two mountain ridges and how bright the stars are. */
private class SkyLook(val top: Color, val mid: Color, val bottom: Color, val far: Color, val near: Color, val stars: Float)

private val looks: Map<SkyPhase, SkyLook> = mapOf(
    SkyPhase.NIGHT to SkyLook(Retro.SkyTop, Retro.SkyMid, Retro.SkyBottom, Retro.MountainFar, Retro.MountainNear, 1f),
    SkyPhase.DAWN to SkyLook(Color(0xFF1A2360), Color(0xFF6A4A8C), Color(0xFFF0905A), Color(0xFF5A4A8A), Color(0xFF2A2050), 0.35f),
    SkyPhase.DAY to SkyLook(Color(0xFF2C64D8), Color(0xFF5C9CF0), Color(0xFFA8D8F8), Color(0xFF4A7AC0), Color(0xFF2A4A88), 0f),
    SkyPhase.DUSK to SkyLook(Color(0xFF140C38), Color(0xFF5A2A6A), Color(0xFFE0603A), Color(0xFF4A2A6A), Color(0xFF22123A), 0.6f),
)

/** What a fully grey sky turns to, by day and by night. */
private val greyDay = SkyLook(Color(0xFF4C566C), Color(0xFF6C788E), Color(0xFF98A4B4), Color(0xFF55637C), Color(0xFF333E56), 0f)
private val greyNight = SkyLook(Color(0xFF07080F), Color(0xFF10131F), Color(0xFF1E2334), Color(0xFF252B42), Color(0xFF12162A), 0f)

private fun blend(a: SkyLook, b: SkyLook, by: Float) = SkyLook(
    lerp(a.top, b.top, by), lerp(a.mid, b.mid, by), lerp(a.bottom, b.bottom, by),
    lerp(a.far, b.far, by), lerp(a.near, b.near, by), a.stars + (b.stars - a.stars) * by,
)

/**
 * The minute of the day the sky shows. Null (the default) means the phone's clock; tests set a
 * fixed one so their screenshots don't depend on when they run.
 */
val LocalSkyMinute = compositionLocalOf<Int?> { null }

/** The moon's shape. Null (the default) means the real one now; tests set a fixed one. */
val LocalMoon = compositionLocalOf<MoonPhase?> { null }

/** The moon's shape now, or as [LocalMoon] says; looked at again whenever [key] changes. */
@Composable
fun currentMoon(key: Any? = Unit): MoonPhase {
    val fixed = LocalMoon.current
    return remember(key, fixed) { fixed ?: Moon.at(System.currentTimeMillis()) }
}

/** The minute of the day now, checked every 20 seconds (once, in a still frame). */
@Composable
private fun currentMinute(): Int {
    fun now() = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    val fixed = LocalSkyMinute.current
    val still = LocalStillFrame.current
    val minute by produceState(fixed ?: now(), fixed, still) {
        value = fixed ?: now()
        while (fixed == null && !still) {
            delay(20_000)
            value = now()
        }
    }
    return minute
}

/** The scenery's own clock starts here, where the clouds stand nicely. Still frames stay on it. */
private const val START_MILLIS = 40_000L
private const val TICK_MILLIS = 40L

/**
 * Milliseconds of moving scenery so far, about 20 steps a second like an old console. It
 * rests while the launcher is off screen or not [moving], and goes on from there.
 */
@Composable
private fun sceneClock(moving: Boolean): () -> Long {
    val time = remember { mutableLongStateOf(START_MILLIS) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var last = withInfiniteAnimationFrameMillis { it }
        while (true) {
            delay(TICK_MILLIS)
            // Waiting for a frame is what stops this loop while the screen is off.
            withInfiniteAnimationFrameMillis { now ->
                time.longValue += (now - last).coerceIn(0, 2 * TICK_MILLIS)
                last = now
            }
        }
    }
    return { time.longValue }
}

/**
 * The world behind the windows: the sky at this time of day, the sun or the moon on its way
 * across (in its real shape), the [weather] and three ridges of mountains. When [moving] the clouds and the
 * land go by, nearer things faster. [alwaysNight] keeps a clear, starry night.
 */
@Composable
fun SkyBackground(alwaysNight: Boolean, weather: Weather?, moving: Boolean, modifier: Modifier = Modifier) {
    val minute = currentMinute()
    val moment = if (alwaysNight) SkyClock.NIGHT else SkyClock.at(minute, weather?.sunrise, weather?.sunset)
    // Read again each minute, so an old report clears up by itself.
    val kind = remember(minute, weather, alwaysNight) {
        weather?.takeIf { !alwaysNight }?.kindAt(System.currentTimeMillis()) ?: WeatherKind.CLEAR
    }
    val look = remember(moment, kind) {
        val clear = blend(looks.getValue(moment.from), looks.getValue(moment.to), moment.mix)
        if (kind.gloom == 0f) clear else blend(clear, blend(greyNight, greyDay, moment.light), kind.gloom)
    }
    val moon = currentMoon(minute)
    val time = sceneClock(moving)
    // A layer of its own: only the scenery is drawn again when it moves, not the windows.
    Canvas(modifier.fillMaxSize().graphicsLayer()) {
        Scene(this, look, moment, moon, kind, weather?.windKmh ?: 0, time(), twinkling = moving).draw()
    }
}

/** One picture of the scenery. Distances are in blocks (3dp) unless they say dp. */
private class Scene(
    private val to: DrawScope,
    private val look: SkyLook,
    private val moment: SkyMoment,
    private val moon: MoonPhase,
    private val kind: WeatherKind,
    windKmh: Int,
    private val millis: Long,
    private val twinkling: Boolean,
) {
    private val px = to.density
    private val block = BLOCK * px
    private val width = to.size.width
    private val height = to.size.height
    private val seconds = millis / 1000.0

    /** Lower screens show less sky, and nearer the bottom: the land and the sun's path shrink to fit it. */
    private val scale = ((height / px - 484f) / 360f).coerceIn(0.6f, 1f)
    private val wind = windKmh.coerceIn(0, 60)

    fun draw() {
        val flash = kind == WeatherKind.STORM && twinkling && Lightning.flashes(millis)
        to.drawRect(Brush.verticalGradient(0f to look.top, 0.5f to look.mid, 1f to look.bottom))
        if (look.stars > 0f) stars()
        moment.moon?.let { body(it, isSun = false) }
        moment.sun?.let { body(it, isSun = true) }
        clouds()
        if (flash) bolt()
        // Parallax: the nearer the mountains, the faster they pass.
        ridge(lerp(look.far, look.bottom, 0.45f), dpPerSecond = 3) { x -> 63 + 8 * sin(x / 13.0 + 2) + 4 * sin(x / 5.1) }
        ridge(look.far, dpPerSecond = 8) { x -> 54 + 11 * sin(x / 9.0) + 4 * sin(x / 3.7) }
        if (kind == WeatherKind.FOG) fog(bank = 0)
        ridge(look.near, dpPerSecond = 18) { x -> 46 + 8 * sin(x / 6.0 + 1) + 4 * sin(x / 2.3) }
        when (kind) {
            WeatherKind.FOG -> { fog(bank = 1); fog(bank = 2) }
            WeatherKind.SNOW -> snow()
            WeatherKind.DRIZZLE, WeatherKind.RAIN, WeatherKind.STORM -> rain()
            else -> Unit
        }
        if (flash) to.drawRect(Color.White.copy(alpha = 0.16f))
    }

    private fun stars() {
        val dot = 2 * px
        val twinkle = if (twinkling) ((millis / 900) % 4).toInt() else -1
        val seen = look.stars * (1f - kind.gloom)
        for (s in stars) {
            val a = (if (s.group == twinkle) s.alpha * 0.25f else s.alpha) * seen
            val d = if (s.big) dot * 1.5f else dot
            to.drawRect(Retro.White.copy(alpha = a), Offset(s.x * width, s.y * height), Size(d, d))
        }
    }

    /**
     * The sun or moon, [way] from the left horizon to the right one. Its top fits the strip of
     * sky between NEXT QUEST and the guide box; at both ends it sinks behind the ridges.
     */
    private fun body(way: Float, isSun: Boolean) {
        val x = width * (0.04f + 0.92f * way)
        val up = (50 + 36 * sin(PI * way).pow(0.75)) * scale
        // On whole blocks, like everything else in this world.
        val center = Offset(floor(x / block) * block, height - up.roundToInt() * block)
        val seen = (1f - kind.gloom * 1.05f).coerceAtLeast(0f)
        if (isSun) {
            val color = lerp(Color(0xFFF8A040), Retro.Gold, moment.mix.takeIf { moment.to == SkyPhase.DAY && moment.from != SkyPhase.DAY } ?: 1f).copy(alpha = seen)
            pixelDisk(center, 7) { _, _ -> color }
        } else {
            moon(center, seen)
        }
    }

    /**
     * The moon in its real shape, as the northern half of the world sees it. The lit side leans
     * towards the sun below the horizon: where it went down while waxing, where it will come up
     * while waning. The dark side is a shade lighter than the sky and hides the stars behind it.
     */
    private fun moon(center: Offset, seen: Float) {
        val lit = Color(0xFFF0E8C8).copy(alpha = seen)
        val sea = Color(0xFFD0C6A4).copy(alpha = seen)
        val sky = lerp(look.mid, look.bottom, (center.y / height * 2 - 1).coerceIn(0f, 1f))
        val dark = lerp(sky, Color(0xFFF0E8C8), 0.1f).copy(alpha = seen)
        val side = if (moon.waxing) 1 else -1
        // Along each line towards the sun, the light ends this part of the way from the middle to the edge.
        val edge = cos(Math.toRadians(moon.angle))
        // A block counts as lit from a little before its middle, or a thin crescent would fall into pieces.
        val reach = if (moon.lit > 0.02) 0.3 else 0.0
        pixelDisk(center, MOON_RADIUS) { x, y ->
            val towardsSun = side * x * LEAN_COS + y * LEAN_SIN
            val across = side * x * LEAN_SIN - y * LEAN_COS
            val half = sqrt(((MOON_RADIUS + 0.5) * (MOON_RADIUS + 0.5) - across * across).coerceAtLeast(0.0))
            when {
                towardsSun + reach <= half * edge -> dark
                SEAS[y + MOON_RADIUS][x + MOON_RADIUS] == '#' -> sea
                else -> lit
            }
        }
    }

    /** A filled circle of blocks in the colors [colorAt] gives, as bars along each row. */
    private inline fun pixelDisk(center: Offset, radius: Int, colorAt: (Int, Int) -> Color) {
        for (y in -radius..radius) {
            var from = 0
            var bar: Color? = null
            for (x in -radius..radius + 1) {
                val color = if (x * x + y * y <= radius * radius + radius / 2) colorAt(x, y) else null
                if (color == bar) continue
                bar?.let { to.drawRect(it, Offset(center.x + from * block, center.y + y * block), Size((x - from) * block, block)) }
                from = x
                bar = color
            }
        }
    }

    private fun clouds() {
        if (kind.clouds == 0) return
        val lit = lerp(lerp(Color(0xFF38426E), look.bottom, 0.25f), Color(0xFFF4F6FC), moment.light)
        val body = lerp(lit, look.mid, kind.gloom * 0.6f)
        val shade = lerp(body, look.mid, 0.4f)
        for (i in 0 until kind.clouds) {
            val c = clouds[i]
            val rows = c.shape.rows
            val wide = CLOUD_WIDTH * block
            val loop = width + wide
            val drift = seconds * (c.shape.speed + wind * 0.25) * px
            val x = ((c.x * loop - drift).mod(loop.toDouble()).toFloat() - wide).snapped()
            val y = (height - c.up * scale * block).snapped()
            rows.forEachIndexed { row, (first, blocks) ->
                to.drawRect(if (row >= rows.size - 2) shade else body, Offset(x + first * block, y + row * block), Size(blocks * block, block))
            }
        }
    }

    /** Mountains [profile] blocks high at each column, scrolling by without end. */
    private inline fun ridge(color: Color, dpPerSecond: Int, profile: (Double) -> Double) {
        val scrolled = floor(seconds * dpPerSecond) * px
        val first = floor(scrolled / block)
        val columns = (width / block).toInt() + 2
        for (i in 0 until columns) {
            val column = first + i
            val top = height - (profile(column) * scale).roundToInt() * block
            if (top < height) to.drawRect(color, Offset((column * block - scrolled).toFloat(), top), Size(block + 0.5f, height - top))
        }
    }

    private fun rain() {
        val color = lerp(Color(0xFF9CC0F0), Color(0xFFE4F0FF), moment.light).copy(alpha = if (kind == WeatherKind.DRIZZLE) 0.45f else 0.6f)
        val long = (if (kind == WeatherKind.DRIZZLE) 5 else 9) * px
        val fall = if (kind == WeatherKind.DRIZZLE) 260 else 460
        val slant = 0.06f + wind * 0.006f
        val loopX = width * 1.4f
        val loopY = height + 2 * long
        for (i in 0 until kind.drops) {
            val d = drops[i]
            val y = (d.y * loopY + seconds * fall * d.speed * px).mod(loopY.toDouble()).toFloat() - 2 * long
            val x = (d.x * loopX - y * slant).mod(loopX) - width * 0.2f
            // Two short bars, one a little further on, make a slanted streak.
            to.drawRect(color, Offset(x, y), Size(1.5f * px, long))
            to.drawRect(color, Offset(x - long * slant * 1.5f, y + long), Size(1.5f * px, long))
        }
    }

    private fun snow() {
        val loopX = width * 1.2f
        val loopY = height + 2 * block
        for (i in 0 until kind.drops) {
            val d = drops[i]
            val y = (d.y * loopY + seconds * 26 * d.speed * px).mod(loopY.toDouble()).toFloat() - block
            val sway = sin(seconds * d.speed + i) * 6 * px
            val x = (d.x * loopX + sway - seconds * (10 + wind * 0.8) * px).mod(loopX.toDouble()).toFloat() - width * 0.1f
            val flake = (if (i % 3 == 0) 3 else 2) * px
            to.drawRect(Retro.White.copy(alpha = 0.85f), Offset(x, y), Size(flake, flake))
        }
    }

    /** A pale [bank] of fog (0 is the farthest) filling the valleys, its top rolling slowly. */
    private fun fog(bank: Int) {
        val color = lerp(Color(0xFF4A5268), Color(0xFFDCE4EE), moment.light).copy(alpha = 0.3f)
        val roll = seconds * (1.5 + bank * 1.5) + bank * 40
        for (i in 0..(width / block).toInt()) {
            // Whole screen pixels: see-through columns must neither overlap nor leave gaps.
            val left = floor(i * block)
            val up = 76 - bank * 12 + 4 * sin((i + roll) / 13) + 2 * sin((i - roll) / 5.3)
            val top = height - (up * scale).roundToInt() * block
            to.drawRect(color, Offset(left, top), Size(floor((i + 1) * block) - left, height - top))
        }
    }

    /** A jagged line of blocks from the clouds down behind the mountains. */
    private fun bolt() {
        val r = Random(Lightning.strike(millis))
        var x = (width * (0.15f + r.nextFloat() * 0.7f)).snapped()
        var y = (height - 92 * scale * block).snapped()
        while (y < height - 40 * scale * block) {
            to.drawRect(Color(0xFFFFF8D0), Offset(x, y), Size(block, 3 * block))
            x += (r.nextInt(3) - 1) * block
            y += 2 * block
        }
    }

    private fun Float.snapped() = floor(this / px) * px

    private companion object {
        /** The size of the world's pixels, in dp. */
        const val BLOCK = 3f

        /** Room for the widest cloud, in blocks. */
        const val CLOUD_WIDTH = 34

        const val MOON_RADIUS = 6

        /** The moon's light comes from 25 degrees below level. */
        val LEAN_COS = cos(Math.toRadians(25.0))
        val LEAN_SIN = sin(Math.toRadians(25.0))

        /** The moon's dark plains, where '#' is. */
        val SEAS = listOf(
            ".............",
            ".............",
            "...##...##...",
            "..####.####..",
            "..###...###..",
            ".####....##..",
            ".###......#..",
            "..##.........",
            "..###........",
            "...##........",
            ".............",
            "......#......",
            ".............",
        )
    }
}
