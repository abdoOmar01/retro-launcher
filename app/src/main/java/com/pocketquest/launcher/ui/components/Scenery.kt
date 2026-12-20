package com.pocketquest.launcher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.SkyPhase
import com.pocketquest.launcher.ui.theme.Retro
import java.util.Calendar
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

private class Star(val x: Float, val y: Float, val big: Boolean, val alpha: Float, val group: Int)

private val stars: List<Star> = Random(7).let { r ->
    List(60) { Star(r.nextFloat(), r.nextFloat() * 0.85f, r.nextFloat() > 0.8f, 0.4f + r.nextFloat() * 0.6f, r.nextInt(3)) }
}

/** Colors of one [SkyPhase]: the sky gradient, the two mountain ridges and how bright the stars are. */
private class SkyLook(val top: Color, val mid: Color, val bottom: Color, val far: Color, val near: Color, val stars: Float)

private fun lookOf(phase: SkyPhase) = when (phase) {
    SkyPhase.NIGHT -> SkyLook(Retro.SkyTop, Retro.SkyMid, Retro.SkyBottom, Retro.MountainFar, Retro.MountainNear, 1f)
    SkyPhase.DAWN -> SkyLook(Color(0xFF1A2360), Color(0xFF6A4A8C), Color(0xFFF0905A), Color(0xFF5A4A8A), Color(0xFF2A2050), 0.35f)
    SkyPhase.DAY -> SkyLook(Color(0xFF2C64D8), Color(0xFF5C9CF0), Color(0xFFA8D8F8), Color(0xFF4A7AC0), Color(0xFF2A4A88), 0f)
    SkyPhase.DUSK -> SkyLook(Color(0xFF140C38), Color(0xFF5A2A6A), Color(0xFFE0603A), Color(0xFF4A2A6A), Color(0xFF22123A), 0.6f)
}

/**
 * The hour the sky shows. Null (the default) means the phone's clock; tests set a fixed
 * hour so their screenshots don't depend on when they run.
 */
val LocalSkyHour = compositionLocalOf<Int?> { null }

/** The phase of the sky now, checked once a minute (once, in a still frame). */
@Composable
fun currentSkyPhase(): SkyPhase {
    val fixed = LocalSkyHour.current
    val still = LocalStillFrame.current
    val hour by produceState(fixed ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY), fixed, still) {
        while (fixed == null && !still) {
            delay(60_000)
            value = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        }
    }
    return SkyPhase.at(fixed ?: hour)
}

/** The sky for [phase], with stars (twinkling at night), a pixel sun or moon and two ridges of mountains. */
@Composable
fun SkyBackground(phase: SkyPhase = SkyPhase.NIGHT, modifier: Modifier = Modifier) {
    val look = lookOf(phase)
    val twinkle = if (calm()) -1 else if (blinkPhase(1800)) 1 else 2
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(0f to look.top, 0.5f to look.mid, 1f to look.bottom))
        val dot = 2.dp.toPx()
        if (look.stars > 0f) {
            stars.forEach { s ->
                val a = (if (s.group == twinkle) s.alpha * 0.25f else s.alpha) * look.stars
                val d = if (s.big) dot * 1.5f else dot
                drawRect(Retro.White.copy(alpha = a), Offset(s.x * size.width, s.y * size.height), Size(d, d))
            }
        }
        val block = 3.dp.toPx()
        // The sun or moon sits low in the sky that shows between the HUD and the guide box,
        // half behind the far ridge at dawn and dusk.
        val sinking = phase == SkyPhase.DAWN || phase == SkyPhase.DUSK
        val center = Offset(size.width * 0.2f, size.height - block * (if (sinking) 78 else 86))
        when (phase) {
            // A crescent: the moon's disk minus a second disk up and to the right.
            SkyPhase.NIGHT -> pixelDisk(center, 6, block, Color(0xFFF0E8C8), cut = Triple(3, -2, 5))
            else -> pixelDisk(center, 7, block, if (phase == SkyPhase.DAY) Retro.Gold else Color(0xFFF8A040))
        }
        val cols = (size.width / block).roundToInt() + 1
        fun ridge(color: Color, h: (Int) -> Double) {
            for (x in 0 until cols) {
                val height = (h(x).roundToInt() * block)
                drawRect(color, Offset(x * block, size.height - height), Size(block + 0.5f, height))
            }
        }
        ridge(look.far) { x -> 64 + 14 * sin(x / 9.0) + 6 * sin(x / 3.7) }
        ridge(look.near) { x -> 52 + 8 * sin(x / 6.0 + 1) + 4 * sin(x / 2.3) }
    }
}

/**
 * A filled circle of square blocks, [radius] blocks from its middle. [cut] (x, y, radius in
 * blocks) leaves out a second circle, so the sky shows through as it does past a crescent moon.
 */
private fun DrawScope.pixelDisk(center: Offset, radius: Int, block: Float, color: Color, cut: Triple<Int, Int, Int>? = null) {
    fun inside(x: Int, y: Int, r: Int) = x * x + y * y <= r * r + r / 2
    for (y in -radius..radius) {
        for (x in -radius..radius) {
            if (!inside(x, y, radius)) continue
            if (cut != null && inside(x - cut.first, y - cut.second, cut.third)) continue
            drawRect(color, Offset(center.x + x * block, center.y + y * block), Size(block + 0.5f, block + 0.5f))
        }
    }
}

/** Scanlines and a vignette, drawn over everything. Touches pass straight through. */
@Composable
fun CrtOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val pitch = 3.dp.toPx()
        val line = 1.dp.toPx()
        var y = 0f
        val shade = Color.Black.copy(alpha = 0.22f)
        while (y < size.height) {
            drawRect(shade, Offset(0f, y), Size(size.width, line))
            y += pitch
        }
        drawRect(
            Brush.radialGradient(
                0.6f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.5f),
                center = Offset(size.width / 2, size.height * 0.45f),
                radius = maxOf(size.width, size.height) * 0.75f,
            ),
        )
    }
}

/** The screen wipe and "NOW LOADING" card shown while an app opens. */
@Composable
fun LaunchOverlay(app: AppEntry, pixelIcons: Boolean, modifier: Modifier = Modifier) {
    val still = calm()
    val reveal = remember(app.key) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(app.key) { reveal.animateTo(1f, tween(320, easing = LinearEasing)) }
    val blink = blinkPhase(700)
    Column(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .drawWithContent {
                // Reveal from the middle out, in 6 hard steps like an old console.
                val stepped = (reveal.value * 6).roundToInt() / 6f
                val half = size.height / 2 * stepped
                clipRect(top = size.height / 2 - half, bottom = size.height / 2 + half) {
                    drawRect(Retro.Ink)
                    this@drawWithContent.drawContent()
                }
            }
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app, pixelIcons, 112.dp)
        Txt(app.displayName, Retro.label(14.sp, Retro.Gold), maxLines = 2, align = TextAlign.Center)
        Txt("NOW LOADING...", Retro.label(10.sp, Retro.Mist), Modifier.alpha(if (blink) 0f else 1f))
    }
}
