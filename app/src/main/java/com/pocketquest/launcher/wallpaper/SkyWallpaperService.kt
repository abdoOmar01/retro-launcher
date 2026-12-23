package com.pocketquest.launcher.wallpaper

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
import com.pocketquest.launcher.hud.systemReducedMotion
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
 * time of day and the last weather report, and never goes online itself.
 */
class SkyWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = SkyEngine()

    inner class SkyEngine : Engine() {
        private val scope = MainScope()
        private val power = getSystemService(PowerManager::class.java)
        private var settings: Settings? = null
        private var weather: Weather? = null
        private val loop = SceneryLoop(scope, ::moves, ::rests, ::paint)
        private var width = 0
        private var height = 0

        private var view: SkyView? = null
        private var viewMinute = -1
        private var phase: SkyPhase? = null

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            scope.launch {
                SettingsStore(applicationContext).snapshots.collect { saved ->
                    if (saved.settings == settings && saved.weather == weather) return@collect
                    settings = saved.settings
                    weather = saved.weather
                    view = null
                    restart()
                }
            }
            scope.launch { covered.collect { restart() } }
        }

        override fun onVisibilityChanged(visible: Boolean) = restart()

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            this.width = width
            this.height = height
            restart()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = paint(loop.millis, moving = false)

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            loop.stop()
            width = 0
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            scope.cancel()
            super.onDestroy()
        }

        /** Paints at once, then goes on for as long as someone can see it. */
        private fun restart() {
            if (isVisible && width > 0 && settings != null) loop.restart() else loop.stop()
        }

        private fun moves(): Boolean =
            settings?.reduceMotion(systemReducedMotion(this@SkyWallpaperService)) == false && !power.isPowerSaveMode

        /**
         * The 16-bit home screen is in front. Android counts a wallpaper behind it as visible, for
         * the sake of PORTAL, though the launcher's own sky hides it. Android's preview and a
         * wallpaper of the lock screen alone are never behind it.
         */
        private fun rests(): Boolean = covered.value && !isPreview && !onlyOnLock()

        private fun onlyOnLock() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && wallpaperFlags == WallpaperManager.FLAG_LOCK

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

        private fun paint(millis: Long, moving: Boolean) {
            val now = viewNow() ?: return
            if (width == 0 || !surfaceHolder.surface.isValid) return
            val canvas = lockCanvas() ?: return
            try {
                canvas.paintWallpaper(now, width, height, resources.displayMetrics.density, millis, moving)
            } finally {
                surfaceHolder.unlockCanvasAndPost(canvas)
            }
        }

        /** The surface can go away under it, and a few phones have no hardware canvas for wallpapers. */
        private fun lockCanvas(): Canvas? = try {
            surfaceHolder.lockHardwareCanvas()
        } catch (e: RuntimeException) {
            runCatching { surfaceHolder.lockCanvas() }.getOrNull()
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
 * Paints again and again while it runs: in steps while the scenery [moves], once a minute while it
 * keeps still, and only once when it [rests]. The movement goes on from where it stopped.
 */
internal class SceneryLoop(
    private val scope: CoroutineScope,
    private val moves: () -> Boolean,
    private val rests: () -> Boolean,
    private val paint: (millis: Long, moving: Boolean) -> Unit,
) {
    private var job: Job? = null

    /** The scenery's own clock. */
    var millis = START_MILLIS
        private set

    fun restart() {
        stop()
        job = scope.launch {
            var last = SystemClock.uptimeMillis()
            while (true) {
                val moving = moves()
                paint(millis, moving)
                if (rests()) break
                delay(if (moving) TICK_MILLIS else STILL_MILLIS)
                val now = SystemClock.uptimeMillis()
                if (moving) millis += (now - last).coerceIn(0, 2 * TICK_MILLIS)
                last = now
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        /** About 10 steps a second: half of the home screen's, to go easy on the battery. */
        const val TICK_MILLIS = 100L

        /** How often a picture that doesn't move looks at the clock. */
        const val STILL_MILLIS = 60_000L
    }
}
