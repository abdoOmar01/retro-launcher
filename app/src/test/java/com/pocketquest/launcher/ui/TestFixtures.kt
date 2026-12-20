package com.pocketquest.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.AppShortcut
import com.pocketquest.launcher.model.Hud
import com.pocketquest.launcher.model.LogEntry
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.pixel.PixelArt
import com.pocketquest.launcher.ui.components.IconLoader
import java.util.Calendar

/** Sample apps with generic names. Icons are drawn by [FakeIcons]. */
object Fixtures {
    private val names = listOf(
        "Phone" to 0xFF2E9E5A, "Messages" to 0xFF2F7DE1, "Camera" to 0xFF5A5F73, "Browser" to 0xFFE0662B,
        "Music" to 0xFFB04BD8, "Mail" to 0xFFD8443C, "Maps" to 0xFF34A853, "Calendar" to 0xFF3D6FE0,
        "Clock" to 0xFF22252E, "Notes" to 0xFFF4C430, "Photos" to 0xFFEA4C89, "Weather" to 0xFF4BB8F0,
        "Calculator" to 0xFF6B6F7E, "Settings" to 0xFF8A93A6, "Podcasts" to 0xFF7A3FC0, "Files" to 0xFF1C88C7,
    )
    val colors: Map<String, Long> = names.associate { (n, c) -> "app.$n" to c }
    val apps: List<AppEntry> = names.mapIndexed { i, (n, _) ->
        AppEntry("app.$n", n, "com.example.${n.lowercase()}", "Main", 0, launches = listOf(1764, 3248, 506, 1369, 900, 324, 169, 121, 64, 49, 225, 36, 16, 100, 9, 4)[i])
    }

    fun app(label: String) = apps.first { it.label == label }

    private fun at(hour: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0)
        add(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis

    /** A shortcut of [app], the way the phone would report it. */
    fun skill(app: AppEntry, id: String, label: String) =
        AppShortcut("${app.packageName}/$id#0", app.key, app.packageName, id, 0, label)

    val home = UiState(
        loading = false,
        // The real bag is sorted by name, as the A–Z strip expects.
        apps = apps.sortedBy { it.label },
        party = apps.take(4),
        partyCursor = 1,
        hud = Hud(
            batteryPercent = 82,
            steps = StepsState.Count(4210),
            gold = 3,
            goldByApp = mapOf("com.example.messages#0" to 2, "com.example.mail#0" to 1),
            quest = QuestState.Next("Team sync", at(16), 1),
        ),
        message = "Good afternoon, hero! 3 letters await you.",
        log = listOf(
            LogEntry("14:05", "app.Messages", "Used MESSAGES"),
            LogEntry("13:40", "app.Music", "Used MUSIC"),
            LogEntry("12:12", "app.Maps", "Used MAPS"),
            LogEntry("11:58", "app.Camera", "Used CAMERA"),
            LogEntry("09:30", "app.Calendar", "Used CALENDAR"),
        ),
    )
}

/**
 * Draws a stand-in "real" icon (a colored circle with a letter, like many adaptive icons)
 * and, for pixel mode, runs it through the same [PixelArt.pixelate] the app uses.
 */
class FakeIcons : IconLoader {
    override suspend fun load(app: AppEntry, pixel: Boolean): ImageBitmap =
        draw((Fixtures.colors[app.key] ?: 0xFF888888).toInt(), app.label.take(1), pixel)

    /** Shortcut icons: a white disc with the shortcut's letter in its app's color. */
    override suspend fun loadSkill(skill: AppShortcut, pixel: Boolean): ImageBitmap =
        draw(0xFFF8F8F8.toInt(), skill.label.take(1), pixel, ink = (Fixtures.colors[skill.appKey] ?: 0xFF888888).toInt())

    private fun draw(color: Int, letter: String, pixel: Boolean, ink: Int = 0xFFFFFFFF.toInt()): ImageBitmap {
        val size = 108
        val src = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        c.drawCircle(size / 2f, size / 2f, size * 0.46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = ink
            textSize = 64f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        c.drawText(letter, size / 2f, size / 2f + 22f, text)
        if (!pixel) return src.asImageBitmap()
        val argb = IntArray(size * size).also { src.getPixels(it, 0, size, 0, 0, size, size) }
        val g = PixelArt.GRID
        return Bitmap.createBitmap(PixelArt.pixelate(argb, size, size), g, g, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
