package com.pocketquest.launcher.ui.portal

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pocketquest.launcher.pixel.Mosaic
import com.pocketquest.launcher.pixel.Mosaics
import com.pocketquest.launcher.ui.components.blockTouches
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Turns a recorded screen into a bitmap. Tests, which have no graphics hardware, supply their own. */
val LocalScreenCapture = compositionLocalOf<suspend (GraphicsLayer) -> ImageBitmap> { { it.toImageBitmap() } }

private const val STEP_MILLIS = 55L

/** One frame of the change, ready to draw. */
private class Frame(val image: ImageBitmap, val block: Int)

/**
 * Shows [home] or, when [open], [portal]. The change between them runs through [Mosaics]:
 * big pixels that resolve into the new screen, in hard steps like an old console. With
 * [atOnce] (less motion, or coming home from another app) the screens just swap.
 *
 * Both screens are pictured before the first step, so building widgets can't make it stutter.
 * Where [portal] draws nothing the phone's wallpaper shows, block by block.
 */
@Composable
fun PixelTransition(open: Boolean, atOnce: Boolean, home: @Composable (away: Boolean) -> Unit, portal: @Composable () -> Unit) {
    /** The screen at rest: true for PORTAL. */
    var showing by remember { mutableStateOf(open) }
    var recording by remember { mutableStateOf(false) }
    var frame by remember { mutableStateOf<Frame?>(null) }
    val homeLayer = rememberGraphicsLayer()
    val portalLayer = rememberGraphicsLayer()
    val capture = LocalScreenCapture.current

    LaunchedEffect(open) {
        // A change that was cut short leaves nothing behind.
        frame = null
        recording = false
        if (open == showing) return@LaunchedEffect
        if (!atOnce) {
            try {
                recording = true
                // One frame to lay the new screen out, one to draw it, one to spare.
                repeat(3) { withFrameNanos { } }
                val from = capture(homeLayer)
                val to = capture(portalLayer)
                recording = false
                val frames = withContext(Dispatchers.Default) {
                    Mosaics.frames(from.toMosaic(), to.toMosaic()).map { Frame(it.toImage(), it.block) }
                }
                for (f in if (open) frames else frames.asReversed()) {
                    frame = f
                    delay(STEP_MILLIS)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No picture, no show: some phones refuse to copy the screen. Swap instead.
            }
        }
        recording = false
        showing = open
        frame = null
    }

    fun Modifier.screen(layer: GraphicsLayer, isPortal: Boolean) = drawWithContent {
        if (recording) {
            // One pixel per dp is plenty for blocks of 4dp and up, and quick to copy.
            // The density is read first: inside record, asking Compose for it never returns.
            val perDp = density
            val small = IntSize(ceil(size.width / perDp).toInt(), ceil(size.height / perDp).toInt())
            layer.record(size = small) {
                scale(1 / perDp, pivot = Offset.Zero) { this@drawWithContent.drawContent() }
            }
        }
        if (frame == null && showing == isPortal) drawContent()
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().screen(homeLayer, isPortal = false)) { home(showing && open) }
        if (showing || open) Box(Modifier.fillMaxSize().screen(portalLayer, isPortal = true)) { portal() }
        // Taps wait until the new screen is there.
        if (showing != open) MosaicFrame(frame)
    }
}

@Composable
private fun MosaicFrame(frame: Frame?) {
    Canvas(Modifier.fillMaxSize().blockTouches()) {
        val f = frame ?: return@Canvas
        val px = f.block.dp.toPx()
        drawImage(
            f.image,
            dstSize = IntSize((f.image.width * px).roundToInt(), (f.image.height * px).roundToInt()),
            filterQuality = FilterQuality.None,
        )
    }
}

private fun ImageBitmap.toMosaic(): Mosaic {
    // Captures live in graphics memory, where their pixels can't be read.
    val bitmap = asAndroidBitmap().let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return Mosaic(bitmap.width, bitmap.height, pixels)
}

private fun Mosaic.toImage(): ImageBitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
