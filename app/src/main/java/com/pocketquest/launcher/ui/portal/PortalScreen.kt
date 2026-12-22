package com.pocketquest.launcher.ui.portal

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pocketquest.launcher.model.PlacedWidget
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.WidgetGrid
import com.pocketquest.launcher.ui.components.RetroButton
import com.pocketquest.launcher.ui.components.blockTouches

private val CellHeight = 84.dp
private val Gap = WidgetGrid.GAP.dp

/**
 * The full-color side: other apps' widgets on the phone's own wallpaper. Everything here is
 * plain modern Android except the way back, which is still 16-bit.
 */
@Composable
fun PortalScreen(state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier) {
    val swipe = with(LocalDensity.current) { 90.dp.toPx() }
    val send by rememberUpdatedState(onEvent)
    val covered = state.pickingWidget || state.heldWidget != null
    Box(
        modifier
            .fillMaxSize()
            // Keeps white text readable on a bright wallpaper.
            .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.25f to Color.Black.copy(alpha = 0.2f), 1f to Color.Black.copy(alpha = 0.3f)))
            .blockTouches()
            .pointerInput(covered) {
                if (covered) return@pointerInput
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total > swipe) send(UiEvent.ClosePortal) },
                ) { _, dx -> total += dx }
            },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .then(if (covered) Modifier.clearAndSetSemantics { } else Modifier)
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RetroButton("16-BIT", description = "Back to the 16-bit home screen") { onEvent(UiEvent.ClosePortal) }
                Spacer(Modifier.weight(1f))
                ModernButton("Add widget", modernColors(), filled = true) { onEvent(UiEvent.PickWidget) }
            }
            if (state.widgets.isEmpty()) EmptyPortal(Modifier.weight(1f)) else WidgetBoard(state, onEvent, Modifier.weight(1f))
        }
        if (state.pickingWidget) WidgetPicker(state, onEvent)
        state.widgets.firstOrNull { it.id == state.heldWidget }?.let { held -> HoldSheet(held, state.widgets, onEvent) }
    }
}

@Composable
private fun EmptyPortal(modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ModernText("No widgets yet", Color.White, Modifier.semantics { heading() }, size = 24.sp, weight = FontWeight.Medium, align = TextAlign.Center)
        ModernText(
            "Add widgets from your apps here. Hold one to resize, move or remove it.",
            Color.White, align = TextAlign.Center,
        )
    }
}

@Composable
private fun WidgetBoard(state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Twice as many columns when the phone is on its side, so widgets keep their size.
        val columns = if (maxWidth >= 600.dp) WidgetGrid.COLUMNS * 2 else WidgetGrid.COLUMNS
        val cell = (maxWidth - Gap * (columns - 1)) / columns
        val spots = remember(state.widgets, columns) { WidgetGrid.pack(state.widgets, columns) }
        val scroll = rememberScrollState()
        val rowHeight = with(LocalDensity.current) { (CellHeight + Gap).roundToPx() }
        val heldRow = spots.firstOrNull { it.widget.id == state.heldWidget }?.row
        // The sheet covers the lower half: bring the held widget up to where it can be seen.
        LaunchedEffect(heldRow) { if (heldRow != null) scroll.animateScrollTo(heldRow * rowHeight) }
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height((CellHeight + Gap) * WidgetGrid.rows(spots))) {
                spots.forEach { spot ->
                    key(spot.widget.id) {
                        HostedWidget(
                            spot.widget,
                            held = state.heldWidget == spot.widget.id,
                            width = cell * spot.spanX + Gap * (spot.spanX - 1),
                            height = CellHeight * spot.spanY + Gap * (spot.spanY - 1),
                            onEvent = onEvent,
                            modifier = Modifier.offset((cell + Gap) * spot.column, (CellHeight + Gap) * spot.row),
                        )
                    }
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(if (heldRow != null) this@BoxWithConstraints.maxHeight else 16.dp))
        }
    }
}

@Composable
private fun HostedWidget(widget: PlacedWidget, held: Boolean, width: Dp, height: Dp, onEvent: (UiEvent) -> Unit, modifier: Modifier) {
    val views = LocalWidgetViews.current
    val context = LocalContext.current
    val send by rememberUpdatedState(onEvent)
    val frame = modifier
        .size(width, height)
        .then(if (held) Modifier.border(3.dp, modernColors().accent, RoundedCornerShape(20.dp)) else Modifier)
    // A switch between dark and light rebuilds the view.
    val view = remember(widget.id, views, LocalConfiguration.current.uiMode) {
        views.view(context, widget.id, onHold = { send(UiEvent.HoldWidget(widget.id)) }, onSwipeRight = { send(UiEvent.ClosePortal) })
    }
    if (view == null) {
        GoneWidget(widget, onEvent, frame)
        return
    }
    AndroidView(
        factory = { FrameLayout(it) },
        update = { box ->
            if (view.parent !== box) {
                (view.parent as? ViewGroup)?.removeView(view)
                box.removeAllViews()
                box.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
        },
        // The view outlives this screen, so it must not stay tied to this frame.
        onRelease = { it.removeAllViews() },
        modifier = frame,
    )
    LaunchedEffect(view, width, height) { views.resize(widget.id, width.value, height.value) }
}

/** Stands in for a widget whose app was removed. */
@Composable
private fun GoneWidget(widget: PlacedWidget, onEvent: (UiEvent) -> Unit, modifier: Modifier) {
    val colors = modernColors()
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ModernText("${widget.label} is gone", colors.text, size = 14.sp, maxLines = 1)
        ModernButton("Remove", colors, description = "Remove ${widget.label}") { onEvent(UiEvent.RemoveWidget(widget.id)) }
    }
}

/** Opens when a widget is held: its size, its place, its settings, and a way to remove it. */
@Composable
private fun HoldSheet(widget: PlacedWidget, all: List<PlacedWidget>, onEvent: (UiEvent) -> Unit) {
    val colors = modernColors()
    val views = LocalWidgetViews.current
    val traits = remember(widget.id, views) { views.traits(widget.id) }
    val send by rememberUpdatedState(onEvent)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { send(UiEvent.Back) } }, contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(12.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .blockTouches()
                .clip(RoundedCornerShape(28.dp))
                .background(colors.surface)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModernText(widget.label, colors.text, Modifier.weight(1f).semantics { heading() }, size = 20.sp, weight = FontWeight.Medium, maxLines = 1)
                ModernButton("Done", colors, filled = true) { onEvent(UiEvent.Back) }
            }
            if (traits.resizeX) {
                SizeRow("Width", widget.spanX, traits.minX, WidgetGrid.COLUMNS, colors) { onEvent(UiEvent.ResizeWidget(widget.id, it, widget.spanY)) }
            }
            if (traits.resizeY) {
                SizeRow("Height", widget.spanY, traits.minY, WidgetGrid.MAX_SPAN_Y, colors) { onEvent(UiEvent.ResizeWidget(widget.id, widget.spanX, it)) }
            }
            val place = all.indexOfFirst { it.id == widget.id }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModernButton("Earlier", colors, Modifier.weight(1f), enabled = place > 0) { onEvent(UiEvent.MoveWidget(widget.id, -1)) }
                ModernButton("Later", colors, Modifier.weight(1f), enabled = place < all.lastIndex) { onEvent(UiEvent.MoveWidget(widget.id, 1)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (traits.hasSettings) ModernButton("Settings", colors, Modifier.weight(1f)) { onEvent(UiEvent.OpenWidgetSettings(widget.id)) }
                ModernButton("Remove", colors, Modifier.weight(1f)) { onEvent(UiEvent.RemoveWidget(widget.id)) }
            }
        }
    }
}

@Composable
private fun SizeRow(label: String, value: Int, min: Int, max: Int, colors: ModernColors, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ModernText(label, colors.text, Modifier.weight(1f))
        ModernButton("−", colors, enabled = value > min, description = "Less ${label.lowercase()}") { onChange(value - 1) }
        ModernText("$value", colors.text, Modifier.widthIn(min = 28.dp), weight = FontWeight.Medium, align = TextAlign.Center)
        ModernButton("+", colors, enabled = value < max, description = "More ${label.lowercase()}") { onChange(value + 1) }
    }
}
