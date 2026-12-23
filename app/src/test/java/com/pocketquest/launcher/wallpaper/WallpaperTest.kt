package com.pocketquest.launcher.wallpaper

import android.app.Application
import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Looper
import android.service.wallpaper.WallpaperService
import androidx.test.core.app.ApplicationProvider
import com.pocketquest.launcher.model.Land
import com.pocketquest.launcher.model.MoonPhase
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.ui.components.START_MILLIS
import com.pocketquest.launcher.ui.components.skyView
import java.io.File
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class WallpaperTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val wallpapers = WallpaperManager.getInstance(app)
    private val scope = CoroutineScope(Dispatchers.Main)

    @After fun tearDown() = scope.cancel()

    // ---- STILL ----

    @Test fun `the picture is as big as the screen and goes on the lock screen only`() {
        assertTrue(runBlocking { LockPicture(app).set(Settings(land = Land.SEA), weather = null) })
        val lock = shadowOf(wallpapers).getBitmap(WallpaperManager.FLAG_LOCK)!!
        assertEquals(720 to 1600, lock.width to lock.height)
        assertNull(shadowOf(wallpapers).getBitmap(WallpaperManager.FLAG_SYSTEM))
    }

    @Test fun `it stands upright on a phone on its side`() {
        RuntimeEnvironment.setQualifiers("w800dp-h360dp-land-xhdpi")
        val picture = LockPicture(app).paint(viewNow(Settings(), weather = null))
        assertEquals(720 to 1600, picture.width to picture.height)
    }

    @Test fun `a phone that forbids it gets no picture`() {
        shadowOf(wallpapers).setIsSetWallpaperAllowed(false)
        assertFalse(runBlocking { LockPicture(app).set(Settings(), weather = null) })
        assertNull(shadowOf(wallpapers).getBitmap(WallpaperManager.FLAG_LOCK))
    }

    @Test fun `the wallpaper shows the weather only while it is on, and never in eternal night`() {
        val rain = Weather(WeatherKind.RAIN, fetchedAt = System.currentTimeMillis())
        assertEquals(WeatherKind.RAIN, viewNow(Settings(weather = true), rain).kind)
        assertEquals(WeatherKind.CLEAR, viewNow(Settings(weather = false), rain).kind)
        assertEquals(WeatherKind.CLEAR, viewNow(Settings(weather = true, sky = Sky.NIGHT), rain).kind)
        // A report from this morning says nothing about tonight.
        assertEquals(WeatherKind.CLEAR, viewNow(Settings(weather = true), rain.copy(fetchedAt = rain.fetchedAt - 4 * 3_600_000)).kind)
    }

    /** To look at: each land by night and by day on this phone, and one on a sharper, longer screen. */
    @Test fun lockScreens() {
        fun view(land: Land, minute: Int) = skyView(land, alwaysNight = false, weather = null, minute, now = 0, moon = MoonPhase(120.0))
        fun save(name: String, picture: Bitmap) {
            val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        for (land in Land.entries) {
            save("130-lock-${land.name.lowercase()}-night", LockPicture(app).paint(view(land, 22 * 60)))
            save("131-lock-${land.name.lowercase()}-day", LockPicture(app).paint(view(land, 16 * 60)))
        }
        RuntimeEnvironment.setQualifiers("w392dp-h872dp-440dpi")
        save("132-lock-sharp", LockPicture(app).paint(view(Land.TOWN, 18 * 60 + 20)))
    }

    // ---- LIVE ----

    @Test fun `Android finds the live wallpaper, with its picture and description`() {
        val found = app.packageManager.queryIntentServices(Intent(WallpaperService.SERVICE_INTERFACE).setPackage(app.packageName), PackageManager.GET_META_DATA)
        val service = found.single().serviceInfo
        assertEquals(SkyWallpaperService::class.java.name, service.name)
        assertEquals(android.Manifest.permission.BIND_WALLPAPER, service.permission)
        val info = android.app.WallpaperInfo(app, found.single())
        assertNotNull(info.loadThumbnail(app.packageManager))
        assertTrue(info.loadDescription(app.packageManager).isNotBlank())
    }

    /** The engine Android runs, as far as it goes without a real surface. */
    @Test fun `the engine reads the settings and gives Android the sky's colors`() {
        val service = Robolectric.buildService(SkyWallpaperService::class.java).create().get()
        val engine = service.onCreateEngine()
        engine.onCreate(engine.surfaceHolder)
        assertNull(engine.onComputeColors())
        engine.onSurfaceChanged(engine.surfaceHolder, 0, 720, 1600)
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (engine.onComputeColors() != null) return@repeat
            Thread.sleep(10)
        }
        val sky = viewNow(Settings(), weather = null).skyColors
        assertEquals(sky.first(), engine.onComputeColors()?.primaryColor?.toArgb())
        engine.onVisibilityChanged(false)
        engine.onSurfaceDestroyed(engine.surfaceHolder)
        engine.onDestroy()
    }

    private class Painted(val times: MutableList<Long> = mutableListOf(), var moves: Boolean = true, var rests: Boolean = false)

    private fun loop(p: Painted) = SceneryLoop(scope, { p.moves }, { p.rests }, { millis, _ -> p.times += millis })

    private fun pass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    @Test fun `it moves ten times a second while it can be seen, and goes on from there`() {
        val painted = Painted()
        val loop = loop(painted)
        loop.restart()
        pass(1_000)
        assertEquals(START_MILLIS, painted.times.first())
        assertEquals(11.0, painted.times.size.toDouble(), 1.0)
        loop.stop()
        val stopped = painted.times.toList()
        pass(60_000)
        assertEquals(stopped, painted.times)
        loop.restart()
        pass(100)
        assertTrue(painted.times.drop(stopped.size).first() >= stopped.last())
        assertTrue(painted.times[stopped.size] <= stopped.last() + 200)
        loop.stop()
    }

    @Test fun `it paints once behind the 16-bit home screen`() {
        val painted = Painted(rests = true)
        loop(painted).restart()
        pass(300_000)
        assertEquals(1, painted.times.size)
    }

    @Test fun `it looks at the clock once a minute when it keeps still`() {
        val painted = Painted(moves = false)
        val loop = loop(painted)
        loop.restart()
        pass(181_000)
        assertEquals(List(4) { START_MILLIS }, painted.times)
        loop.stop()
    }
}
