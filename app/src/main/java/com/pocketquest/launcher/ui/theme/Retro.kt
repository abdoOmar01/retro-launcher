package com.pocketquest.launcher.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.R
import com.pocketquest.launcher.model.WindowPalette

/** Design tokens from docs/DESIGN.md. */
object Retro {
    val Ink = Color(0xFF080820)
    val White = Color(0xFFF8F8F8)
    val Steel = Color(0xFFA8B0C8)
    val Mist = Color(0xFFD0D8F0)
    val Slate = Color(0xFF586078)
    val Gold = Color(0xFFF8D030)
    val Green = Color(0xFF40C060)
    val Red = Color(0xFFE04040)
    val SkyTop = Color(0xFF05061A)
    val SkyMid = Color(0xFF0B1038)
    val SkyBottom = Color(0xFF1A2360)
    val MountainFar = Color(0xFF28338A)
    val MountainNear = Color(0xFF131948)
    val Highlight = Color(0x73080820)

    /** Press Start 2P: labels, names and numbers. */
    val Pixel = FontFamily(Font(R.font.press_start_2p))

    /** VT323: body text, lists and dialogue. */
    val Term = FontFamily(Font(R.font.vt323))

    fun label(size: TextUnit = 11.sp, color: Color = White) =
        TextStyle(fontFamily = Pixel, fontSize = size, lineHeight = size * 1.35f, color = color)

    fun body(size: TextUnit = 22.sp, color: Color = White) =
        TextStyle(fontFamily = Term, fontSize = size, lineHeight = size * 1.05f, color = color)

    fun top(p: WindowPalette) = Color(p.top)
    fun bottom(p: WindowPalette) = Color(p.bottom)
}
