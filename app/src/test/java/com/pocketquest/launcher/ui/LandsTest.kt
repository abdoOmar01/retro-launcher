package com.pocketquest.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.pocketquest.launcher.model.Land
import com.pocketquest.launcher.model.MoonPhase
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.ui.components.HORIZON
import com.pocketquest.launcher.ui.components.backHeight
import com.pocketquest.launcher.ui.components.drawScenery
import com.pocketquest.launcher.ui.components.roll
import com.pocketquest.launcher.ui.components.skyView
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the lands of EQUIP > SCENE without any window over them, to look at and to check. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LandsTest {
    private val now = 1_800_000_000_000L

    private fun picture(land: Land, minute: Int, kind: WeatherKind? = null, millis: Long = 40_000, night: Boolean = false): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val weather = kind?.let { Weather(it, windKmh = 15, fetchedAt = now) }
        val view = skyView(land, night, weather, minute, now, MoonPhase(150.0))
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bitmap.asImageBitmap()), Size(WIDTH.toFloat(), HEIGHT.toFloat())) {
            drawScenery(view, millis, twinkling = false)
        }
        return bitmap
    }

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    /** Each land in a row of its own: morning, sunset, night, rain and fog by day. Only the lower half, where the land is. */
    @Test fun everyLandInEveryLight() {
        val times = listOf<Pair<Int, WeatherKind?>>(9 * 60 to null, 18 * 60 + 10 to null, 60 to null, 12 * 60 to WeatherKind.RAIN, 12 * 60 to WeatherKind.FOG)
        val half = HEIGHT / 2
        val sheet = Bitmap.createBitmap(times.size * (WIDTH + 8), Land.entries.size * (half + 8), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        Land.entries.forEachIndexed { row, land ->
            times.forEachIndexed { i, (minute, kind) ->
                val lower = Bitmap.createBitmap(picture(land, minute, kind), 0, half, WIDTH, half)
                canvas.drawBitmap(lower, (i * (WIDTH + 8)).toFloat(), (row * (half + 8)).toFloat(), null)
            }
        }
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "120-lands.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `each land looks like no other and moves`() {
        val seen = Land.entries.map { picture(it, 9 * 60).pixels().toList() }
        assertEquals(Land.entries.size, seen.toSet().size)
        Land.entries.forEachIndexed { i, land -> assertFalse("$land", seen[i] == picture(land, 9 * 60, millis = 43_000).pixels().toList()) }
    }

    @Test fun `the same moment always looks the same`() {
        for (land in Land.entries) assertTrue("$land", picture(land, 60).pixels().contentEquals(picture(land, 60).pixels()))
    }

    @Test fun `always night is dark at noon`() {
        for (land in Land.entries) {
            fun light(b: Bitmap) = b.pixels().sumOf { ((it shr 8) and 0xFF).toLong() }
            assertTrue("$land", light(picture(land, 12 * 60, night = true)) * 2 < light(picture(land, 12 * 60)))
        }
    }

    /** The sun and moon come up from behind the land, so it may have no gaps. PEAKS, the first one, dips lower. */
    @Test fun `the sun always has something to set behind`() {
        for (land in Land.entries - Land.PEAKS) {
            for (column in -500..20_000) assertTrue("$land at $column", backHeight(land, column) >= HORIZON)
        }
    }

    @Test fun `rolls are spread out and repeat`() {
        val rolls = (0 until 4_000).map { roll(it - 2_000, 7) }
        assertTrue(rolls.all { it >= 0f && it < 1f })
        assertEquals(0.5, rolls.average(), 0.03)
        assertEquals(rolls, (0 until 4_000).map { roll(it - 2_000, 7) })
    }

    private companion object {
        const val WIDTH = 390
        const val HEIGHT = 844
    }
}
