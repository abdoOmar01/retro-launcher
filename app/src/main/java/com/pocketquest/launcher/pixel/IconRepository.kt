package com.pocketquest.launcher.pixel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.pocketquest.launcher.data.AppRepository
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.AppShortcut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Loads app icons, pixelated or original, with a memory cache and a disk cache for pixel art. */
class IconRepository(cacheDir: File, private val apps: AppRepository) {
    private val memory = LruCache<String, ImageBitmap>(256)
    private val dir = File(cacheDir, "pixel-icons-v1").apply { mkdirs() }

    suspend fun icon(app: AppEntry, pixel: Boolean): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "${if (pixel) "px" else "og"}|${app.key}|${apps.versionStamp(app)}"
        memory.get(key)?.let { return@withContext it }
        val drawable = apps.icon(app) ?: return@withContext null
        val bitmap = if (pixel) pixelBitmap(key, drawable) else render(drawable, ORIGINAL_SIZE)
        bitmap.asImageBitmap().also { memory.put(key, it) }
    }

    /**
     * A shortcut's icon. Only kept in memory: apps such as messengers change these icons
     * (contact photos) far more often than they update.
     */
    suspend fun skillIcon(skill: AppShortcut, pixel: Boolean): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "${if (pixel) "px" else "og"}|skill|${skill.key}|${skill.iconStamp}"
        memory.get(key)?.let { return@withContext it }
        val drawable = apps.shortcutIcon(skill, Resources.getSystem().displayMetrics.densityDpi) ?: return@withContext null
        val bitmap = if (pixel) pixelate(drawable) else render(drawable, ORIGINAL_SIZE)
        bitmap.asImageBitmap().also { memory.put(key, it) }
    }

    private fun pixelBitmap(key: String, drawable: Drawable): Bitmap {
        val file = File(dir, sha1(key) + ".png")
        if (file.exists()) BitmapFactory.decodeFile(file.path)?.let { return it }
        val out = pixelate(drawable)
        runCatching { file.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return out
    }

    private fun pixelate(drawable: Drawable): Bitmap {
        val src = render(drawable, SOURCE_SIZE)
        val argb = IntArray(SOURCE_SIZE * SOURCE_SIZE)
        src.getPixels(argb, 0, SOURCE_SIZE, 0, 0, SOURCE_SIZE, SOURCE_SIZE)
        val grid = PixelArt.GRID
        return createBitmap(grid, grid).apply { setPixels(PixelArt.pixelate(argb, SOURCE_SIZE, SOURCE_SIZE), 0, grid, 0, 0, grid, grid) }
    }

    private fun render(drawable: Drawable, size: Int): Bitmap {
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val SOURCE_SIZE = 108
        const val ORIGINAL_SIZE = 144
    }
}
