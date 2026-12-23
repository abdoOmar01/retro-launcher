package com.pocketquest.launcher.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.ui.components.BLOCK
import com.pocketquest.launcher.ui.components.START_MILLIS
import com.pocketquest.launcher.ui.components.SkyView
import com.pocketquest.launcher.ui.components.drawScenery
import com.pocketquest.launcher.ui.components.minuteNow
import com.pocketquest.launcher.ui.components.skyView
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The scenery as [settings] and the last [weather] report have it now. Nothing is asked for online. */
internal fun viewNow(settings: Settings, weather: Weather?): SkyView =
    skyView(settings.land, settings.sky == Sky.NIGHT, weather.takeIf { settings.weather }, minuteNow(), System.currentTimeMillis())

/** Bigger pixels than on the home screen: no windows here, so the land may fill more of the screen. */
private const val ZOOM = 1.4f

/** About [ZOOM], such that a block of the scenery is a whole number of screen pixels: no seams between them. */
private fun zoomFor(density: Float): Float = (BLOCK * density * ZOOM).roundToInt().coerceAtLeast(1) / (BLOCK * density)

/** Paints [view] over the whole [width] by [height] of this canvas, the way a wallpaper shows it. */
internal fun Canvas.paintWallpaper(view: SkyView, width: Int, height: Int, density: Float, millis: Long, moving: Boolean) {
    val onto = androidx.compose.ui.graphics.Canvas(this)
    CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, onto, Size(width.toFloat(), height.toFloat())) {
        drawScenery(view, millis, twinkling = moving, zoom = zoomFor(density), open = true)
    }
}

/** EQUIP > LOCK SCREEN > STILL: puts a picture of the scenery on Android's lock screen, and only there. */
class LockPicture(private val context: Context) {
    /** False when this phone, or whoever manages it, doesn't let apps change the lock screen's picture. */
    suspend fun set(settings: Settings, weather: Weather?): Boolean = withContext(Dispatchers.Default) {
        val wallpapers = WallpaperManager.getInstance(context)
        if (!wallpapers.isWallpaperSupported || !wallpapers.isSetWallpaperAllowed) return@withContext false
        val picture = paint(viewNow(settings, weather))
        try {
            wallpapers.setBitmap(picture, null, true, WallpaperManager.FLAG_LOCK) != 0
        } catch (e: IOException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    /** As big as the screen, held upright. */
    internal fun paint(view: SkyView): Bitmap {
        val size = Point()
        @Suppress("DEPRECATION")
        context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(size)
        val bitmap = Bitmap.createBitmap(minOf(size.x, size.y), maxOf(size.x, size.y), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).paintWallpaper(view, bitmap.width, bitmap.height, context.resources.displayMetrics.density, START_MILLIS, moving = false)
        return bitmap
    }
}
