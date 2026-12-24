package com.pocketquest.launcher.wallpaper

import android.app.Application
import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import androidx.test.core.app.ApplicationProvider
import com.pocketquest.launcher.model.Land
import com.pocketquest.launcher.model.LivePace
import com.pocketquest.launcher.model.LiveRun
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
import org.junit.Assert.assertSame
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
        // Behind the title in Google Play's feature graphic (store/build.py).
        val wide = Bitmap.createBitmap(1024, 500, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(wide).paintWallpaper(view(Land.SEA, 17 * 60 + 50), 1024, 500, 0.95f, START_MILLIS, moving = false)
        save("133-store-backdrop", wide)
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
        val engine = service.SkyEngine(SkyWallpaperService.TestScreen { android.graphics.Canvas() })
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

    private class Painted(val times: MutableList<Long> = mutableListOf(), var moves: Boolean = true, var rests: Boolean = false, var tick: Long = SceneryLoop.TICK_MILLIS, var takes: Long = 0, var works: Boolean = true)

    private fun loop(p: Painted) = SceneryLoop(scope, { p.moves }, { p.rests }, { p.tick }) { millis, _ ->
        p.times += millis
        // A slow phone: the clock goes on while it paints.
        if (p.takes > 0) SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + p.takes)
        p.works
    }

    private fun pass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    @Test fun `it moves twenty times a second while it can be seen, and goes on from there`() {
        val painted = Painted()
        val loop = loop(painted)
        loop.restart()
        pass(1_000)
        assertEquals(START_MILLIS, painted.times.first())
        assertEquals(21.0, painted.times.size.toDouble(), 1.0)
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

    @Test fun `it moves again by itself once nothing covers it`() {
        val painted = Painted(rests = true)
        val loop = loop(painted)
        loop.restart()
        pass(10_000)
        assertEquals(1, painted.times.size)
        painted.rests = false
        pass(2_000)
        assertTrue("${painted.times}", painted.times.size > 5)
        assertTrue(painted.times.last() > START_MILLIS)
        loop.stop()
    }

    @Test fun `it goes half as fast in battery saver, but it goes`() {
        val painted = Painted(tick = SceneryLoop.SAVER_TICK_MILLIS)
        val loop = loop(painted)
        loop.restart()
        pass(1_000)
        assertEquals(11.0, painted.times.size.toDouble(), 1.0)
        assertTrue(painted.times.last() >= START_MILLIS + 800)
        loop.stop()
    }

    @Test fun `the time a picture takes is not added to the wait`() {
        val painted = Painted(takes = 30)
        val loop = loop(painted)
        loop.restart()
        pass(1_000)
        loop.stop()
        assertEquals(21.0, painted.times.size.toDouble(), 2.0)
    }

    @Test fun `on a phone that paints slowly the land passes as fast as ever`() {
        val painted = Painted(takes = 800)
        val loop = loop(painted)
        loop.restart()
        val from = SystemClock.uptimeMillis()
        pass(12_000)
        loop.stop()
        val passed = SystemClock.uptimeMillis() - from
        assertTrue("${painted.times}", painted.times.last() - START_MILLIS >= passed - 2_500)
        // And the launcher, on the same thread, gets a third of the time.
        assertTrue("${painted.times.size}", painted.times.size <= passed / 1_200 + 2)
    }

    @Test fun `a still picture that could not be painted is tried again soon`() {
        val painted = Painted(moves = false, works = false)
        val loop = loop(painted)
        loop.restart()
        pass(1_100)
        assertEquals(5, painted.times.size)
        painted.works = true
        pass(10_000)
        assertEquals(6, painted.times.size)
        loop.stop()
    }

    @Test fun `it tells how smoothly it moves every few seconds`() {
        val meter = PaceMeter()
        var told: LivePace? = null
        for (i in 0..60) told = meter.painted(i * 50L, i * 50L + 12, slowCanvas = false) ?: told
        assertEquals(LivePace(20f, 12, false), told)
        assertEquals("LIVE moved 20 times a second, 12 ms each", told!!.label)
        for (i in 0..5) told = meter.painted(10_000 + i * 1_250L, 10_800 + i * 1_250L, slowCanvas = true) ?: told
        assertEquals("LIVE moved 0.8 times a second, 800 ms each (slow canvas)", told!!.label)
    }

    @Test fun `the scenery looks different a second later`() {
        fun picture(millis: Long): Bitmap = Bitmap.createBitmap(360, 800, Bitmap.Config.ARGB_8888).also {
            android.graphics.Canvas(it).paintWallpaper(viewNow(Settings(), weather = null), 360, 800, 1f, millis, moving = true)
        }
        assertTrue(picture(START_MILLIS).sameAs(picture(START_MILLIS)))
        assertFalse(picture(START_MILLIS).sameAs(picture(START_MILLIS + 1_000)))
    }

    /** On the Tecno it was first tried on, everything went by in three jumps a second. */
    @Test fun `even the farthest land moves more often than three times a second`() {
        val view = skyView(Land.DESERT, alwaysNight = false, weather = null, minute = 10 * 60, now = 0)
        fun farLand(millis: Long): List<Int> {
            val picture = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(picture).paintWallpaper(view, 1080, 2400, 2.75f, millis, moving = true)
            // Between the tops of the mesas and the plain around them.
            return IntArray(1080).also { picture.getPixels(it, 0, 1080, 0, 2400 - 64 * 12, 1080, 1) }.toList()
        }
        val pictures = (0..20).map { farLand(START_MILLIS + it * SceneryLoop.TICK_MILLIS) }
        val steps = pictures.zipWithNext().count { (a, b) -> a != b }
        assertTrue("$steps steps", steps >= 8)
    }

    @Test fun `without a hardware canvas it takes a software one, until there is a new surface`() {
        val canvas = android.graphics.Canvas()
        for (none in listOf<() -> android.graphics.Canvas?>({ null }, { throw IllegalStateException() })) {
            var asked = 0
            val source = CanvasSource({ asked++; none() }, { canvas })
            repeat(CanvasSource.PATIENCE - 1) { assertNull(source.lock()) }
            assertFalse(source.slow)
            repeat(3) { assertSame(canvas, source.lock()) }
            assertTrue(source.slow)
            assertEquals(CanvasSource.PATIENCE, asked)
            source.renew()
            assertNull(source.lock())
            assertEquals(CanvasSource.PATIENCE + 1, asked)
        }
    }

    @Test fun `one early failure doesn't leave it on the slow canvas`() {
        val hardware = android.graphics.Canvas()
        var there = false
        val source = CanvasSource({ hardware.takeIf { there } }, { android.graphics.Canvas() })
        assertNull(source.lock())
        there = true
        assertSame(hardware, source.lock())
        assertFalse(source.slow)
    }

    @Test fun `a surface that is gone for a moment doesn't cost it the hardware canvas`() {
        val hardware = android.graphics.Canvas()
        var there = false
        val source = CanvasSource({ hardware.takeIf { there } }, { null })
        assertNull(source.lock())
        there = true
        assertSame(hardware, source.lock())
    }

    /** The whole engine on a pretend surface, as Android's preview, the lock screen and the home screen drive it. */
    private fun engine(preview: Boolean = false, test: (SkyWallpaperService.SkyEngine, () -> Int) -> Unit) {
        val service = Robolectric.buildService(SkyWallpaperService::class.java).create().get()
        var pictures = 0
        val engine = service.SkyEngine(
            SkyWallpaperService.TestScreen(preview) {
                pictures++
                android.graphics.Canvas(Bitmap.createBitmap(72, 160, Bitmap.Config.ARGB_8888))
            },
        )
        SkyWallpaperService.lastRun.value = null
        try {
            engine.onCreate(engine.surfaceHolder)
            engine.onSurfaceChanged(engine.surfaceHolder, 0, 72, 160)
            // DataStore reads on a thread of its own.
            repeat(200) {
                pass(1)
                if (engine.onComputeColors() == null) Thread.sleep(10)
            }
            test(engine) { pictures }
        } finally {
            engine.onDestroy()
            SkyWallpaperService.covered.value = false
        }
    }

    private fun picturesIn(millis: Long, count: () -> Int): Int {
        val before = count()
        pass(millis)
        return count() - before
    }

    @Test fun `the wallpaper moves when seen, also in battery saver, and rests when hidden`() = engine { engine, count ->
        assertEquals(0, picturesIn(2_000, count))
        engine.onVisibilityChanged(true)
        assertTrue(picturesIn(2_000, count) >= 30)
        assertEquals(LiveRun.MOVED, SkyWallpaperService.lastRun.value)
        shadowOf(app.getSystemService(PowerManager::class.java)).setIsPowerSaveMode(true)
        assertTrue(picturesIn(2_000, count) >= 15)
        engine.onVisibilityChanged(false)
        assertEquals(0, picturesIn(2_000, count))
    }

    @Test fun `it rests behind the 16-bit home screen, but never on a locked phone`() = engine { engine, count ->
        val keyguard = shadowOf(app.getSystemService(KeyguardManager::class.java))
        engine.onVisibilityChanged(true)
        SkyWallpaperService.covered.value = true
        pass(500)
        assertEquals(0, picturesIn(5_000, count))
        // The launcher still thinks it is in front.
        keyguard.setKeyguardLocked(true)
        pass(1_500)
        assertTrue(picturesIn(2_000, count) >= 15)
        keyguard.setKeyguardLocked(false)
        pass(500)
        assertEquals(0, picturesIn(5_000, count))
    }

    @Test fun `the preview moves even if the phone never says it is visible`() = engine(preview = true) { _, count ->
        SkyWallpaperService.covered.value = true
        assertTrue(picturesIn(2_000, count) >= 15)
    }

    @Test fun `with less motion it keeps still, and says why`() {
        runBlocking { com.pocketquest.launcher.data.SettingsStore(app).update { it.copy(motion = com.pocketquest.launcher.model.Motion.LESS) } }
        try {
            engine { engine, count ->
                engine.onVisibilityChanged(true)
                assertTrue(picturesIn(5_000, count) <= 1)
                assertEquals(LiveRun.LESS_MOTION, SkyWallpaperService.lastRun.value)
            }
        } finally {
            runBlocking { com.pocketquest.launcher.data.SettingsStore(app).update { Settings() } }
        }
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
