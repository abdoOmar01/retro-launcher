package com.pocketquest.launcher.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.AppShortcut
import com.pocketquest.launcher.model.Bard
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.WindowPalette
import com.pocketquest.launcher.pixel.Sprite
import com.pocketquest.launcher.pixel.Sprites
import com.pocketquest.launcher.ui.theme.Arabic
import com.pocketquest.launcher.ui.theme.Retro
import kotlinx.coroutines.delay

/** Loads app icons. The real one reads the phone's apps; tests supply their own. */
fun interface IconLoader {
    suspend fun load(app: AppEntry, pixel: Boolean): ImageBitmap?

    /** A shortcut's own icon, or null for the scroll placeholder. */
    suspend fun loadSkill(skill: AppShortcut, pixel: Boolean): ImageBitmap? = null
}

val LocalIconLoader = compositionLocalOf<IconLoader> { IconLoader { _, _ -> null } }

/** When true, text appears at once and nothing animates, the clock included. Used for screenshots. */
val LocalStillFrame = compositionLocalOf { false }

/** The player asked for less motion (CONFIG > MOTION, or Android's "Remove animations"). */
val LocalReduceMotion = compositionLocalOf { false }

/** True when nothing should type, blink, bob or wipe. */
@Composable
fun calm(): Boolean = LocalStillFrame.current || LocalReduceMotion.current

/**
 * The beveled RPG window: ink ring, white border, ink ring, then a vertical gradient,
 * with a hard drop shadow. Pads its content by the border width.
 */
fun Modifier.retroWindow(palette: WindowPalette, radius: Dp = 6.dp): Modifier = this
    .claimTaps()
    .drawBehind {
        val b = 2.dp.toPx()
        val r = radius.toPx()
        drawRoundRect(
            Color.Black.copy(alpha = 0.35f),
            topLeft = Offset(4.dp.toPx(), 6.dp.toPx()),
            size = size,
            cornerRadius = CornerRadius(r + b),
        )
        drawRoundRect(Retro.Ink, cornerRadius = CornerRadius(r + b))
        drawRoundRect(Retro.White, topLeft = Offset(b, b), size = Size(size.width - 2 * b, size.height - 2 * b), cornerRadius = CornerRadius(r))
        drawRoundRect(Retro.Ink, topLeft = Offset(2 * b, 2 * b), size = Size(size.width - 4 * b, size.height - 4 * b), cornerRadius = CornerRadius(r - b / 2))
        drawRoundRect(
            Brush.verticalGradient(listOf(Retro.top(palette), Retro.bottom(palette)), startY = 3 * b, endY = size.height - 3 * b),
            topLeft = Offset(3 * b, 3 * b),
            size = Size(size.width - 6 * b, size.height - 6 * b),
            cornerRadius = CornerRadius((r - b).coerceAtLeast(0f)),
        )
    }
    .padding(6.dp)

/**
 * Marks touches that start on a window as handled, after the window's own buttons have had
 * them, so the sky behind (double tap to lock) only gets touches that miss every window.
 * Drags still pass, so swipes work from anywhere.
 */
private fun Modifier.claimTaps(): Modifier = pointerInput(Unit) {
    awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() }
}

/** Swallows taps that land on a window's background so they never reach the screen below. */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) { detectTapGestures { } }

/** A dark inset panel inside a window. */
fun Modifier.inset(): Modifier = background(Retro.Ink, RoundedCornerShape(4.dp))

/** Tap and long-press with no ripple; the cursor and sounds give the feedback instead. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.retroClick(
    label: String? = null,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = combinedClickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    enabled = enabled,
    role = Role.Button,
    onClickLabel = label,
    onLongClick = onLongClick,
    onClick = onClick,
)

/**
 * Text with an ellipsis when it runs out of room; [shrinkToFit] scales it down (to 60%) first.
 * Arabic in it is drawn with our own pixel font.
 */
@Composable
fun Txt(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    shrinkToFit: Boolean = false,
    /** While [text] is still being typed out, all of it: this decides which side it starts on. */
    whole: String = text,
) {
    val shown = remember(text, style.fontFamily) { Arabic.inPixels(text, style) }
    val fitted = if (Arabic.isIn(whole)) Arabic.fit(style, whole, oneLine = maxLines == 1) else style
    BasicText(
        text = shown,
        modifier = modifier,
        style = if (align != null) fitted.copy(textAlign = align) else fitted,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        autoSize = if (shrinkToFit) TextAutoSize.StepBased(minFontSize = style.fontSize * 0.6f, maxFontSize = style.fontSize, stepSize = 0.5.sp) else null,
    )
}

/** Draws a [Sprite] with square, unfiltered pixels. */
@Composable
fun SpriteImage(sprite: Sprite, modifier: Modifier) {
    Canvas(modifier) {
        val px = minOf(size.width / sprite.width, size.height / sprite.height)
        val ox = (size.width - px * sprite.width) / 2
        val oy = (size.height - px * sprite.height) / 2
        for (y in 0 until sprite.height) for (x in 0 until sprite.width) {
            val c = sprite.pixels[y * sprite.width + x]
            if (c != 0) drawRect(Color(c), Offset(ox + x * px, oy + y * px), Size(px + 0.5f, px + 0.5f))
        }
    }
}

/** A repeating on/off clock for blinking and bobbing; frozen in still frames. */
@Composable
fun blinkPhase(periodMillis: Int = 1000): Boolean {
    if (calm()) return false
    val t by rememberInfiniteTransition(label = "blink").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMillis, easing = LinearEasing)),
        label = "phase",
    )
    return t >= 0.5f
}

/** The white-glove pointing cursor. It bobs by one of its own pixels. */
@Composable
fun PixelHand(modifier: Modifier = Modifier) {
    val bob = blinkPhase(500)
    SpriteImage(Sprites.hand, modifier.offset(x = if (bob) 2.dp else 0.dp).size(26.dp, 22.dp))
}

/** An app's icon: pixel art or the original, with a potion as the placeholder. */
@Composable
fun AppIcon(app: AppEntry, pixel: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val loader = LocalIconLoader.current
    val bitmap by produceState<ImageBitmap?>(null, app.key, pixel, loader) { value = loader.load(app, pixel) }
    IconImage(bitmap, Sprites.potion, pixel, size, modifier)
}

/** A skill's (app shortcut's) icon: pixel art or the original, with a scroll as the placeholder. */
@Composable
fun SkillIcon(skill: AppShortcut, pixel: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val loader = LocalIconLoader.current
    val bitmap by produceState<ImageBitmap?>(null, skill.key, skill.iconStamp, pixel, loader) { value = loader.loadSkill(skill, pixel) }
    IconImage(bitmap, Sprites.scroll, pixel, size, modifier)
}

@Composable
private fun IconImage(bitmap: ImageBitmap?, placeholder: Sprite, pixel: Boolean, size: Dp, modifier: Modifier) {
    val b = bitmap
    if (b == null) {
        SpriteImage(placeholder, modifier.size(size))
    } else {
        Image(
            bitmap = b,
            contentDescription = null,
            modifier = modifier.size(size),
            filterQuality = if (pixel) FilterQuality.None else FilterQuality.Medium,
        )
    }
}

/**
 * BARD's song with its buttons, for a window on the home screen and a panel in STATUS.
 * [small] trims the buttons for the last bit of room on short screens.
 */
@Composable
fun BardRow(song: Bard, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier
                .weight(1f)
                .retroClick("Open the player") { onEvent(UiEvent.TapBard) }
                .semantics(mergeDescendants = true) {
                    contentDescription = "${if (song.playing) "Now playing" else "Paused"}: ${song.title}" + if (song.artist.isEmpty()) "" else " by ${song.artist}"
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SpriteImage(Sprites.lute, Modifier.size(32.dp).alpha(if (song.playing) 1f else 0.5f))
            Column {
                Txt(song.title, Retro.body(if (small) 19.sp else 21.sp), maxLines = 1)
                if (song.artist.isNotEmpty()) Txt(song.artist, Retro.body(if (small) 16.sp else 18.sp, Retro.Mist), maxLines = 1)
            }
        }
        BardButton(Sprites.previous, "Previous song", small) { onEvent(UiEvent.BardPrevious) }
        BardButton(if (song.playing) Sprites.pause else Sprites.play, if (song.playing) "Pause" else "Play", small) { onEvent(UiEvent.BardPlayPause) }
        BardButton(Sprites.next, "Next song", small) { onEvent(UiEvent.BardNext) }
    }
}

@Composable
private fun BardButton(sprite: Sprite, description: String, small: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp, if (small) 36.dp else 44.dp)
            .background(Retro.Ink, RoundedCornerShape(4.dp))
            .border(2.dp, Retro.Slate, RoundedCornerShape(4.dp))
            .retroClick(description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        SpriteImage(sprite, Modifier.size(14.dp, 16.dp))
    }
}

/** HP and XP style meter. */
@Composable
fun PixelBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    Box(
        modifier
            .height(height)
            .background(Retro.Ink)
            .border(if (height > 8.dp) 2.dp else 1.dp, Retro.Steel),
    ) {
        Box(
            Modifier
                .padding(if (height > 8.dp) 2.dp else 1.dp)
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(color),
        )
    }
}

/**
 * A column that scrolls, with a small arrow at the edge while there is more that way, as in the
 * games' long menus.
 */
@Composable
fun ScrollPane(modifier: Modifier = Modifier, spacing: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(modifier) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
        ScrollArrows(scroll)
    }
}

/**
 * The arrows of a list that fills a menu window down to its frame: the lower one sits on the
 * frame like the GUIDE's name, the upper one in the gap above the list. Neither covers a row
 * nor takes touches.
 */
@Composable
fun BoxScope.ScrollArrows(state: ScrollableState) {
    val blink = blinkPhase()
    if (state.canScrollBackward) {
        ScrollArrow(Sprites.arrowUp, blink, Modifier.align(Alignment.TopCenter).offset(y = (-9).dp).testTag("more above"))
    }
    if (state.canScrollForward) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 17.dp)
                .testTag("more below")
                .background(Retro.Ink, RoundedCornerShape(3.dp))
                .border(2.dp, Retro.White, RoundedCornerShape(3.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) { ScrollArrow(Sprites.arrowDown, blink) }
    }
}

@Composable
private fun ScrollArrow(arrow: Sprite, blink: Boolean, modifier: Modifier = Modifier) =
    SpriteImage(arrow, modifier.size(14.dp, 8.dp).alpha(if (blink) 0.35f else 1f))

/** An on/off switch in blocks of 2dp. Only the picture: the row around it takes the tap. */
@Composable
fun PixelSwitch(on: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.size(44.dp, 24.dp)) {
        val px = 2.dp.toPx()
        fun block(color: Color, x: Int, y: Int, w: Int, h: Int) = drawRect(color, Offset(x * px, y * px), Size(w * px, h * px))
        val frame = if (on) Retro.Gold else Retro.Slate
        // The frame, with its corners cut as everything round is in this world.
        block(frame, 1, 0, 20, 12)
        block(frame, 0, 1, 22, 10)
        block(if (on) Color(0xFF6A5410) else Retro.Ink, 1, 1, 20, 10)
        val x = if (on) 12 else 2
        block(if (on) Retro.Gold else Retro.Steel, x, 2, 8, 8)
        block(Retro.White, x, 2, 7, 1)
        block(Retro.White, x, 2, 1, 7)
        block(if (on) Color(0xFFB08A18) else Retro.Slate, x, 9, 8, 1)
        block(if (on) Color(0xFFB08A18) else Retro.Slate, x + 7, 2, 1, 8)
    }
}

/** Text that types itself out, one letter at a time, like an RPG dialogue box. */
@Composable
fun TypewriterText(text: String, style: TextStyle, modifier: Modifier = Modifier, onDone: (Boolean) -> Unit = {}) {
    val still = calm()
    var shown by remember(text, still) { mutableIntStateOf(if (still) text.length else 0) }
    LaunchedEffect(text, still) {
        while (shown < text.length) {
            delay(24)
            shown++
        }
    }
    LaunchedEffect(shown >= text.length) { onDone(shown >= text.length) }
    Box(modifier) {
        // Lay out the full text invisibly first so lines don't jump as letters appear.
        Txt(text, style, Modifier.alpha(0f))
        Txt(text.take(shown), style, Modifier.matchParentSize(), whole = text)
    }
}

/** A chunky menu button. Selected buttons get a gold frame and gold text. */
@Composable
fun RetroButton(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    size: androidx.compose.ui.unit.TextUnit = 9.sp,
    filled: Boolean = false,
    /** What TalkBack says; the text itself unless that is only a symbol. */
    description: String = text,
    /** Room beside the text; rows of five buttons use less. */
    padding: Dp = 8.dp,
    onClick: () -> Unit,
) {
    val frame = when {
        filled -> Retro.Gold
        selected -> Retro.Gold
        else -> Retro.Slate
    }
    Box(
        modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .background(if (filled) Retro.Gold else Retro.Ink, RoundedCornerShape(4.dp))
            .border(2.dp, frame, RoundedCornerShape(4.dp))
            .retroClick(description, enabled = enabled, onClick = onClick)
            .padding(horizontal = padding),
        contentAlignment = Alignment.Center,
    ) {
        Txt(
            text,
            Retro.label(size, if (filled) Retro.Ink else if (selected) Retro.Gold else Retro.Mist),
            maxLines = 1,
            align = TextAlign.Center,
            // Large text in a row of five buttons: shrink a little rather than cut a word.
            shrinkToFit = true,
        )
    }
}
