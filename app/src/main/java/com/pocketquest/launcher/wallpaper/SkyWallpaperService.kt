package com.pocketquest.launcher.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import com.pocketquest.launcher.data.SettingsStore
import com.pocketquest.launcher.hud.WeatherKeeper
import com.pocketquest.launcher.hud.systemReducedMotion
import com.pocketquest.launcher.model.LivePace
import com.pocketquest.launcher.model.LiveRun
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.SkyPhase
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.ui.components.START_MILLIS
import com.pocketquest.launcher.ui.components.SkyView
import com.pocketquest.launcher.ui.components.minuteNow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Where Android shows the live wallpaper. */
enum class LivePlace { LOCK_SCREEN, HOME_ONLY, NOWHERE }

/**
 * EQUIP > LOCK SCREEN > LIVE: the scenery as an Android live wallpaper. It follows the land, the
 * time of day and the weather, which it keeps fresh while it can be seen and WEATHER is on.
 */
class SkyWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = SkyEngine()

    /** What tests have in place of a real surface: whether it is a [preview], and a [canvas] of their own. */
    internal class TestScreen(val preview: Boolean = false, val canvas: () -> Canvas)

    inner class SkyEngine internal constructor(private val test: TestScreen? = null) : Engine() {
        private val scope = MainScope()
        private val power = getSystemService(PowerManager::class.java)
        private var settings: Settings? = null
        private var weather: Weather? = null
        private val keyguard = getSystemService(KeyguardManager::class.java)
        private val canvases = CanvasSource({ surfaceHolder.lockHardwareCanvas() }, { surfaceHolder.lockCanvas() })
        private val store = SettingsStore(applicationContext)
        private val weatherKeeper = WeatherKeeper(applicationContext, store)
        private var weatherJob: Job? = null
        private val loop = SceneryLoop(scope, ::moves, ::rests, ::tick, ::paint)
        private val pace = PaceMeter()

        /** What Android last said; null until it says anything. */
        private var seen: Boolean? = null

        /** Where the scenery's clock stood when the loop last started. */
        private var startedAt = START_MILLIS
        private var width = 0
        private var height = 0

        private var view: SkyView? = null
        private var viewMinute = -1
        private var phase: SkyPhase? = null

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            scope.launch {
                store.snapshots.collect { saved ->
                    if (saved.settings == settings && saved.weather == weather) return@collect
                    settings = saved.settings
                    weather = saved.weather
                    view = null
                    restart()
                }
            }
            scope.launch { covered.collect { restart() } }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            seen = visible
            restart()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            canvases.renew()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            this.width = width
            this.height = height
            restart()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            paint(loop.millis, moves())
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            width = 0
            restart()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            scope.cancel()
            super.onDestroy()
        }

        /** Paints at once, then goes on for as long as someone can see it. */
        private fun restart() {
            // Some phones' previews never say that they are visible.
            val shown = (seen ?: inPreview()) && width > 0 && settings != null
            startedAt = loop.millis
            pace.reset()
            if (shown) loop.restart() else loop.stop()
            if (!shown) {
                weatherJob?.cancel()
                weatherJob = null
            } else if (weatherJob == null) {
                weatherJob = scope.launch { weatherKeeper.keep() }
            }
        }

        private fun inPreview(): Boolean = test?.preview ?: isPreview

        private fun moves(): Boolean = settings?.reduceMotion(systemReducedMotion(this@SkyWallpaperService)) == false

        /** Slower in battery saver. */
        private fun tick(): Long = if (power.isPowerSaveMode) SceneryLoop.SAVER_TICK_MILLIS else SceneryLoop.TICK_MILLIS

        /**
         * The 16-bit home screen is in front. Android counts a wallpaper behind it as visible, for
         * the sake of PORTAL, though the launcher's own sky hides it. Android's preview, a wallpaper
         * of the lock screen alone and a locked phone never have it in front.
         */
        private fun rests(): Boolean = covered.value && !inPreview() && !onlyOnLock() && !keyguard.isKeyguardLocked

        private fun onlyOnLock() = test == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && wallpaperFlags == WallpaperManager.FLAG_LOCK

        /** The view of this minute; made anew when the minute, the settings or the weather change. */
        private fun viewNow(): SkyView? {
            val set = settings ?: return null
            val minute = minuteNow()
            view?.takeIf { minute == viewMinute }?.let { return it }
            val next = viewNow(set, weather)
            view = next
            viewMinute = minute
            if (next.phase != phase) {
                phase = next.phase
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) notifyColorsChanged()
            }
            return next
        }

        /** False when there was nothing to paint on. */
        private fun paint(millis: Long, moving: Boolean): Boolean {
            val from = SystemClock.uptimeMillis()
            val now = viewNow() ?: return false
            if (width == 0 || (test == null && !surfaceHolder.surface.isValid)) return false
            val canvas = if (test != null) test.canvas() else canvases.lock()
            tell(canvas != null, moving, first = millis == startedAt)
            if (canvas == null) return false
            try {
                canvas.paintWallpaper(now, width, height, resources.displayMetrics.density, millis, moving)
            } finally {
                if (test == null) surfaceHolder.unlockCanvasAndPost(canvas)
            }
            if (moving) pace.painted(from, SystemClock.uptimeMillis(), canvases.slow)?.let { lastPace.value = it }
            return true
        }

        /** Notes for EQUIP how it goes. Resting behind the home screen says nothing new about a run that was seen. */
        private fun tell(drawn: Boolean, moving: Boolean, first: Boolean) {
            lastRun.value = when {
                rests() -> lastRun.value ?: LiveRun.COVERED
                !drawn -> LiveRun.NOT_DRAWN
                !moving -> LiveRun.LESS_MOTION
                // The next picture shows whether it moves.
                first -> lastRun.value.takeIf { it == LiveRun.MOVED } ?: LiveRun.ONCE
                else -> LiveRun.MOVED
            }
        }

        /** The sky's colors, by which Android picks a clock that can be read on them. */
        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors? {
            val (top, middle, bottom) = viewNow()?.skyColors ?: return null
            return WallpaperColors(Color.valueOf(top), Color.valueOf(middle), Color.valueOf(bottom))
        }
    }

    companion object {
        /** The 16-bit home screen hides the wallpaper now. MainActivity keeps it up to date. */
        val covered = MutableStateFlow(false)

        /** How the wallpaper did when it was last on screen. */
        val lastRun = MutableStateFlow<LiveRun?>(null)

        /** How fast it last moved. */
        val lastPace = MutableStateFlow<LivePace?>(null)

        fun component(context: Context) = ComponentName(context, SkyWallpaperService::class.java)

        /** Where Android says it shows this wallpaper. Some makers' lock screens go their own way. */
        fun place(context: Context): LivePlace {
            val wallpapers = WallpaperManager.getInstance(context)
            val me = component(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                wallpapers.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component == me
            ) {
                return LivePlace.LOCK_SCREEN
            }
            if (wallpapers.wallpaperInfo?.component != me) return LivePlace.NOWHERE
            // Without a wallpaper of its own, the lock screen shows the home screen's.
            return if (wallpapers.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0) LivePlace.LOCK_SCREEN else LivePlace.HOME_ONLY
        }
    }
}

/**
 * A canvas to paint on: [hardware], or the much slower [software] one on the few phones that have no
 * other for wallpapers. Android gives null or an error where there is none, also while the surface is
 * coming or going.
 */
internal class CanvasSource(private val hardware: () -> Canvas?, private val software: () -> Canvas?) {
    /** It paints in software: this surface took no hardware canvas. */
    var slow = false
        private set
    private var failures = 0

    fun lock(): Canvas? {
        if (!slow) {
            attempt(hardware)?.let {
                failures = 0
                return it
            }
            // One failure may be bad timing, and a surface once painted in software takes no hardware canvas any more.
            if (++failures < PATIENCE) return null
        }
        // Only once it has worked: a surface that was painted by hardware takes no software canvas.
        return attempt(software)?.also { slow = true }
    }

    /** A new surface: hardware gets another chance. */
    fun renew() {
        slow = false
        failures = 0
    }

    private fun attempt(lock: () -> Canvas?): Canvas? = try {
        lock()
    } catch (e: RuntimeException) {
        null
    }

    companion object {
        /** Failures in a row before it settles for software. */
        const val PATIENCE = 5
    }
}

/** Counts the pictures of a moving wallpaper, for EQUIP to tell how smoothly it runs. */
internal class PaceMeter {
    private var since = 0L
    private var pictures = 0
    private var painting = 0L

    fun reset() {
        pictures = 0
    }

    /** A picture was painted [from] one moment [to] another. Gives the pace every few seconds. */
    fun painted(from: Long, to: Long, slowCanvas: Boolean): LivePace? {
        if (pictures == 0) {
            since = from
            painting = 0
        }
        // The picture that ends one stretch starts the next, so it counts for neither.
        val passed = from - since
        if (passed >= STRETCH_MILLIS) {
            val pace = LivePace(pictures * 1_000f / passed, (painting / pictures).toInt(), slowCanvas)
            since = from
            pictures = 1
            painting = to - from
            return pace
        }
        pictures++
        painting += to - from
        return null
    }

    private companion object {
        const val STRETCH_MILLIS = 3_000L
    }
}

/**
 * Paints at once, then again and again while it runs: every [tick] milliseconds while the scenery
 * [moves], and once a minute while it keeps still. While it [rests] it only looks whether that is
 * over. The movement goes on from where it stopped, and as fast on a phone that paints slowly.
 * [paint] says whether it could.
 */
internal class SceneryLoop(
    private val scope: CoroutineScope,
    private val moves: () -> Boolean,
    private val rests: () -> Boolean,
    private val tick: () -> Long,
    private val paint: (millis: Long, moving: Boolean) -> Boolean,
) {
    private var job: Job? = null

    /** The scenery's own clock. */
    var millis = START_MILLIS
        private set

    fun restart() {
        stop()
        job = scope.launch {
            var last = SystemClock.uptimeMillis()
            var painted = paint(millis, moves())
            var took = SystemClock.uptimeMillis() - last
            while (true) {
                val resting = rests()
                val moving = !resting && moves()
                delay(
                    when {
                        resting -> REST_MILLIS
                        // The launcher runs on this thread too, so slow painting leaves it a third of the time.
                        moving -> maxOf(tick() - took, took / 2, 1)
                        painted -> STILL_MILLIS
                        else -> RETRY_MILLIS
                    },
                )
                val now = SystemClock.uptimeMillis()
                if (moving) millis += (now - last).coerceIn(0, LONGEST_STEP_MILLIS)
                last = now
                if (!resting) {
                    painted = paint(millis, moving)
                    took = SystemClock.uptimeMillis() - now
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        /** About 20 steps a second, like the home screen. */
        const val TICK_MILLIS = 50L

        /** About 10 steps a second in battery saver. */
        const val SAVER_TICK_MILLIS = 100L

        /** The scenery never jumps further than this at once, such as after the phone froze the app. */
        const val LONGEST_STEP_MILLIS = 2_000L

        /** How often a picture that doesn't move looks at the clock. */
        const val STILL_MILLIS = 60_000L

        /** How soon a still picture that could not be painted is tried again. */
        const val RETRY_MILLIS = 250L

        /** How often it looks whether it can be seen again. */
        const val REST_MILLIS = 1_000L
    }
}
