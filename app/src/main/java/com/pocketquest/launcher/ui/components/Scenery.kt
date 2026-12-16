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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.ui.theme.Retro
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private class Star(val x: Float, val y: Float, val big: Boolean, val alpha: Float, val group: Int)

private val stars: List<Star> = Random(7).let { r ->
    List(60) { Star(r.nextFloat(), r.nextFloat() * 0.85f, r.nextFloat() > 0.8f, 0.4f + r.nextFloat() * 0.6f, r.nextInt(3)) }
}

/** Night sky with twinkling stars and two ridges of pixel mountains. */
@Composable
fun SkyBackground(modifier: Modifier = Modifier) {
    val twinkle = if (LocalStillFrame.current) -1 else if (blinkPhase(1800)) 1 else 2
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(0f to Retro.SkyTop, 0.5f to Retro.SkyMid, 1f to Retro.SkyBottom))
        val dot = 2.dp.toPx()
        stars.forEach { s ->
            val a = if (s.group == twinkle) s.alpha * 0.25f else s.alpha
            val d = if (s.big) dot * 1.5f else dot
            drawRect(Retro.White.copy(alpha = a), Offset(s.x * size.width, s.y * size.height), Size(d, d))
        }
        val block = 3.dp.toPx()
        val cols = (size.width / block).roundToInt() + 1
        fun ridge(color: Color, h: (Int) -> Double) {
            for (x in 0 until cols) {
                val height = (h(x).roundToInt() * block)
                drawRect(color, Offset(x * block, size.height - height), Size(block + 0.5f, height))
            }
        }
        ridge(Retro.MountainFar) { x -> 64 + 14 * sin(x / 9.0) + 6 * sin(x / 3.7) }
        ridge(Retro.MountainNear) { x -> 52 + 8 * sin(x / 6.0 + 1) + 4 * sin(x / 2.3) }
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
    val still = LocalStillFrame.current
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
