package com.pocketquest.launcher.ui.home

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.Bard
import com.pocketquest.launcher.model.Hijri
import com.pocketquest.launcher.model.Menu
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.WindowPalette
import com.pocketquest.launcher.pixel.Sprites
import com.pocketquest.launcher.ui.components.AppIcon
import com.pocketquest.launcher.ui.components.BardRow
import com.pocketquest.launcher.ui.components.ConsentWindow
import com.pocketquest.launcher.ui.components.CrtOverlay
import com.pocketquest.launcher.ui.components.LaunchOverlay
import com.pocketquest.launcher.ui.components.LocalReduceMotion
import com.pocketquest.launcher.ui.components.LocalStillFrame
import com.pocketquest.launcher.ui.components.PixelBar
import com.pocketquest.launcher.ui.components.PixelHand
import com.pocketquest.launcher.ui.components.SkyBackground
import com.pocketquest.launcher.ui.components.SpriteImage
import com.pocketquest.launcher.ui.components.Txt
import com.pocketquest.launcher.ui.components.TypewriterText
import com.pocketquest.launcher.ui.components.blinkPhase
import com.pocketquest.launcher.ui.components.calm
import com.pocketquest.launcher.ui.components.inset
import com.pocketquest.launcher.ui.components.retroClick
import com.pocketquest.launcher.ui.components.retroWindow
import com.pocketquest.launcher.ui.menus.ActionWindow
import com.pocketquest.launcher.ui.menus.MenuWindow
import com.pocketquest.launcher.ui.theme.Retro
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** Sizes that shrink on short screens so everything still fits. */
private class Metrics(val compact: Boolean, twoDates: Boolean) {
    val dialogue: Dp = if (compact) 96.dp else 120.dp
    /** A second date in TIME takes its room from the commands above it. */
    val commandRow: Dp = if (compact) 28.dp else if (twoDates) 30.dp else 33.dp
}

/**
 * The phone's font size is followed up to this much larger than normal. The home screen is
 * one fixed screen of windows, like a game's, so beyond this its labels and dialogue would
 * no longer fit.
 */
const val MAX_FONT_SCALE = 1.3f

/** [away] keeps the screen ready but still, and silent for TalkBack, while PORTAL shows instead. */
@Composable
fun HomeScreen(state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier, away: Boolean = false) {
    val density = LocalDensity.current
    val capped = remember(density) { Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE)) }
    CompositionLocalProvider(LocalDensity provides capped, LocalReduceMotion provides (state.reduceMotion || away)) {
        HomeContent(state, onEvent, if (away) modifier.clearAndSetSemantics { } else modifier)
    }
}

@Composable
private fun HomeContent(state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Phones on their side, and wide windows: three columns instead of a stack.
        val landscape = maxWidth > maxHeight
        // A song needs room of its own, which medium screens only have with the smaller sizes.
        val m = Metrics(compact = maxHeight < if (state.hud.bard != null) 860.dp else 780.dp, twoDates = state.settings.hijri)
        val swipe = with(LocalDensity.current) { 90.dp.toPx() }
        val menuOpen = state.menu != null
        // In portrait a menu is drawn over the home screen, which TalkBack must then skip.
        // In landscape it takes the place of the right-hand columns, so nothing is covered.
        val covered = !landscape && (menuOpen || state.actionTarget != null)
        // The question comes before everything else, for TalkBack too.
        val asking = state.consent != null
        val topHeight = (maxHeight * 0.44f).coerceIn(if (m.compact) 356.dp else 384.dp, 420.dp)

        SkyBackground(state.settings.sky == Sky.NIGHT, state.weather, moving = !calm(), land = state.settings.land)
        Column(
            Modifier
                .fillMaxSize()
                // Before the swipe detector, so a swipe's drag never counts as a tap.
                .pointerInput(menuOpen, state.settings.doubleTapLock) {
                    if (menuOpen || !state.settings.doubleTapLock) return@pointerInput
                    detectTapGestures(onDoubleTap = { onEvent(UiEvent.DoubleTapHome) })
                }
                .pointerInput(menuOpen) {
                    if (menuOpen) return@pointerInput
                    var total = 0f
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            when {
                                total < -swipe -> onEvent(UiEvent.OpenMenu(Menu.ITEMS))
                                total > swipe -> onEvent(UiEvent.SwipeDown)
                            }
                        },
                    ) { _, dy -> total += dy }
                }
                .pointerInput(menuOpen) {
                    if (menuOpen) return@pointerInput
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (total < -swipe) onEvent(UiEvent.OpenPortal) },
                    ) { _, dx -> total += dx }
                }
                .then(if (covered || asking) Modifier.clearAndSetSemantics { } else Modifier)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            if (landscape) {
                LandscapeHome(state, onEvent)
            } else {
                PortraitHome(state, onEvent, m, topHeight)
            }
        }

        if (covered) {
            Column(
                Modifier
                    .fillMaxSize()
                    .then(if (asking) Modifier.clearAndSetSemantics { } else Modifier)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                if (menuOpen) {
                    MenuWindow(state, onEvent, Modifier.weight(1f).fillMaxWidth())
                } else {
                    Spacer(Modifier.weight(1f))
                }
                state.actionTarget?.let { target ->
                    Spacer(Modifier.height(8.dp))
                    ActionWindow(target, state, onEvent, Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(m.dialogue + 12.dp))
            }
        }

        state.consent?.let { ConsentWindow(it, state.settings.palette, onEvent) }

        if (state.settings.crt) CrtOverlay()
        state.launching?.let { LaunchOverlay(it, state.settings.pixelIcons) }
    }
}

@Composable
private fun ColumnScope.PortraitHome(state: UiState, onEvent: (UiEvent) -> Unit, m: Metrics, topHeight: Dp) {
    val palette = state.settings.palette
    Row(Modifier.fillMaxWidth().height(topHeight), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PartyWindow(state, onEvent, Modifier.weight(1f).fillMaxHeight())
        Column(Modifier.width(128.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CommandWindow(state.menu, palette, m.commandRow, onEvent)
            GoldWindow(state.hud.gold, palette) { onEvent(UiEvent.TapGold) }
            TimeWindow(state.settings, Modifier.weight(1f)) { onEvent(UiEvent.TapTime) }
        }
    }
    Spacer(Modifier.height(10.dp))
    HudWindow(state, onEvent)
    Spacer(Modifier.height(10.dp))
    QuestWindow(state.hud.quest, palette) { onEvent(UiEvent.TapQuest) }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val song = state.hud.bard
        val room = maxHeight
        if (song != null && room >= BardSmall) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BardWindow(song, palette, small = room < BardFull, onEvent)
                if (room >= BardFull + 60.dp) SwipeHint { onEvent(UiEvent.OpenMenu(Menu.ITEMS)) }
            }
        } else {
            SwipeHint { onEvent(UiEvent.OpenMenu(Menu.ITEMS)) }
        }
    }
    DialogueBox(
        message = state.message,
        continues = state.dialogueContinues,
        palette = palette,
        textSize = if (m.compact) 21 else 24,
        onContinue = { onEvent(UiEvent.AdvanceDialogue) },
        modifier = Modifier.height(m.dialogue),
    )
}

/**
 * Party and dialogue on the left; commands and GOLD in the middle; TIME, HUD and the next
 * quest on the right. Menus and the long-press window take the place of the two right
 * columns, so the party stays in view, as in an RPG's menu screen.
 */
@Composable
private fun LandscapeHome(state: UiState, onEvent: (UiEvent) -> Unit) {
    val palette = state.settings.palette
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1.2f).fillMaxHeight()) {
            PartyWindow(state, onEvent, Modifier.weight(1f).fillMaxWidth(), compact = true)
            DialogueBox(
                message = state.message,
                continues = state.dialogueContinues,
                palette = palette,
                textSize = 20,
                onContinue = { onEvent(UiEvent.AdvanceDialogue) },
                modifier = Modifier.height(100.dp),
            )
        }
        val right = Modifier.weight(1.6f).fillMaxHeight()
        val target = state.actionTarget
        when {
            state.menu != null -> Column(right) {
                MenuWindow(state, onEvent, Modifier.weight(1f).fillMaxWidth(), wide = true)
                if (target != null) {
                    Spacer(Modifier.height(8.dp))
                    ActionWindow(target, state, onEvent, Modifier.fillMaxWidth())
                }
            }
            target != null -> Column(right) {
                Spacer(Modifier.weight(1f))
                ActionWindow(target, state, onEvent, Modifier.fillMaxWidth())
            }
            else -> Row(right, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(0.5f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CommandWindow(state.menu, palette, rowHeight = null, onEvent = onEvent, modifier = Modifier.weight(1f))
                    GoldWindow(state.hud.gold, palette) { onEvent(UiEvent.TapGold) }
                }
                Column(Modifier.weight(1.1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeWindow(state.settings, Modifier) { onEvent(UiEvent.TapTime) }
                    HudWindow(state, onEvent)
                    QuestWindow(state.hud.quest, palette) { onEvent(UiEvent.TapQuest) }
                    state.hud.bard?.let { song ->
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            // Phones too short for it still have the song in STATUS.
                            if (maxHeight >= BardSmall) BardWindow(song, palette, small = maxHeight < BardFull, onEvent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartyWindow(state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier, compact: Boolean = false) {
    val size = state.settings.partySize
    // Four members get full rows. Six fit as short rows standing up; on its side, and with
    // eight, the party becomes two columns of small tiles.
    val tiles = size == 8 || (size == 6 && compact)
    val slots = (0 until size).map { slot ->
        val app = state.party.getOrNull(slot)
        PartySlot(
            slot = slot,
            app = app,
            selected = state.menu == null && state.partyCursor == slot,
            unread = app?.let { state.hud.goldFor(it) } ?: 0,
        )
    }
    Column(
        modifier
            .retroWindow(state.settings.palette)
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .semantics { contentDescription = "Party" },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (tiles) {
            slots.chunked(2).forEach { pair ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    pair.forEach { p ->
                        PartyTile(
                            p, state.settings.pixelIcons, Modifier.weight(1f).fillMaxHeight(),
                            onTap = { onEvent(UiEvent.TapParty(p.slot)) },
                            onHold = p.app?.let { { onEvent(UiEvent.LongPress(it)) } },
                        )
                    }
                }
            }
        } else {
            slots.forEach { p ->
                PartyRow(
                    app = p.app,
                    selected = p.selected,
                    pixelIcons = state.settings.pixelIcons,
                    unread = p.unread,
                    compact = compact || size > 4,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onTap = { onEvent(UiEvent.TapParty(p.slot)) },
                    onHold = p.app?.let { { onEvent(UiEvent.LongPress(it)) } },
                )
            }
        }
    }
}

private class PartySlot(val slot: Int, val app: AppEntry?, val selected: Boolean, val unread: Int)

private fun partyDescription(app: AppEntry?, unread: Int): String {
    if (app == null) return "Empty party slot"
    val letters = when (unread) {
        0 -> ""
        1 -> ", 1 unread"
        else -> ", $unread unread"
    }
    return "${app.label}, level ${app.level}$letters"
}

/** A party member's portrait in a frame, with the unread badge on its corner. */
@Composable
private fun Portrait(app: AppEntry?, pixelIcons: Boolean, unread: Int, frame: Dp, icon: Dp = frame - 6.dp, selected: Boolean = false) {
    // The badge sits outside the portrait's frame, which would otherwise draw over it.
    Box {
        Box(
            Modifier
                .size(frame)
                .background(Retro.Ink, RoundedCornerShape(3.dp))
                .border(2.dp, if (selected) Retro.Gold else Retro.Steel, RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (app != null) AppIcon(app, pixelIcons, icon)
        }
        if (unread > 0) UnreadBadge(unread, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp))
    }
}

/**
 * A small party slot for six or eight members: portrait, name, level and bar side by side.
 * The selected tile is lit and framed in gold instead of getting the pointing hand.
 */
@Composable
private fun PartyTile(p: PartySlot, pixelIcons: Boolean, modifier: Modifier, onTap: () -> Unit, onHold: (() -> Unit)?) {
    val app = p.app
    BoxWithConstraints(
        modifier
            .background(if (p.selected) Retro.Highlight else Retro.Highlight.copy(alpha = 0f), RoundedCornerShape(4.dp))
            .retroClick(app?.let { "Select ${it.label}" } ?: "Empty slot", onLongClick = onHold, onClick = onTap)
            .semantics { contentDescription = partyDescription(app, p.unread) }
            .padding(start = 8.dp, end = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val fontScale = LocalDensity.current.fontScale
        val sideFrame = (maxHeight - 8.dp).coerceIn(28.dp, 44.dp)
        // Too narrow for name and level beside the portrait (small phones, large text):
        // stack them under it instead.
        if (maxWidth - sideFrame - 20.dp < 64.dp * fontScale) {
            val frame = (maxHeight - 48.dp * fontScale).coerceIn(28.dp, 44.dp)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Portrait(app, pixelIcons, p.unread, frame, selected = p.selected)
                if (app == null) {
                    Txt("EMPTY", Retro.label(8.sp, Retro.Mist), maxLines = 1)
                } else {
                    Txt(app.displayName, Retro.label(8.sp, if (p.selected) Retro.Gold else Retro.White), maxLines = 1, shrinkToFit = true)
                    Txt("LV ${app.level}", Retro.body(17.sp, Retro.Mist), maxLines = 1)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Portrait(app, pixelIcons, p.unread, sideFrame, selected = p.selected)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (app == null) {
                        Txt("EMPTY", Retro.label(9.sp, Retro.Mist), maxLines = 1)
                    } else {
                        Txt(app.displayName, Retro.label(9.sp, if (p.selected) Retro.Gold else Retro.White), maxLines = 1, shrinkToFit = true)
                        Txt("LV ${app.level}", Retro.body(17.sp, Retro.Mist), maxLines = 1)
                        PixelBar(app.expPercent / 100f, Retro.Green, Modifier.fillMaxWidth(), height = 5.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PartyRow(
    app: AppEntry?,
    selected: Boolean,
    pixelIcons: Boolean,
    unread: Int,
    compact: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    onHold: (() -> Unit)?,
) {
    Box(
        modifier
            .background(if (selected) Retro.Highlight else Retro.Highlight.copy(alpha = 0f), RoundedCornerShape(4.dp))
            .retroClick(app?.let { "Select ${it.label}" } ?: "Empty slot", onLongClick = onHold, onClick = onTap)
            .semantics { contentDescription = partyDescription(app, unread) },
    ) {
        if (selected) PixelHand(Modifier.align(Alignment.CenterStart))
        Row(
            Modifier.fillMaxSize().padding(start = 26.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Portrait(app, pixelIcons, unread, if (compact) 40.dp else 52.dp, icon = if (compact) 34.dp else 44.dp)
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 5.dp)) {
                if (app == null) {
                    Txt("EMPTY", Retro.label(11.sp, Retro.Mist))
                    Txt("Equip from ITEMS", Retro.body(18.sp, Retro.Mist), maxLines = if (compact) 1 else 2)
                } else if (compact) {
                    // Short rows: the level and its bar share a line.
                    Txt(app.displayName, Retro.label(11.sp), maxLines = 1, shrinkToFit = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Txt("LV ${app.level}", Retro.body(19.sp, Retro.Mist), maxLines = 1)
                        PixelBar(app.expPercent / 100f, Retro.Green, Modifier.width(64.dp), height = 7.dp)
                    }
                } else {
                    Txt(app.displayName, Retro.label(11.sp), maxLines = 1, shrinkToFit = true)
                    Txt("LV ${app.level}", Retro.body(20.sp, Retro.Mist))
                    PixelBar(app.expPercent / 100f, Retro.Green, Modifier.width(84.dp), height = 7.dp)
                }
            }
        }
    }
}

/** A gold tag on a party portrait: how many unread notifications that app has. */
@Composable
private fun UnreadBadge(count: Int, modifier: Modifier) {
    Box(
        modifier
            .heightIn(min = 18.dp)
            .widthIn(min = 18.dp)
            .background(Retro.Gold, RoundedCornerShape(3.dp))
            .border(2.dp, Retro.Ink, RoundedCornerShape(3.dp))
            .padding(horizontal = 3.dp)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Txt(if (count > 9) "9+" else count.toString(), Retro.label(7.sp, Retro.Ink), maxLines = 1)
    }
}

@Composable
private fun CommandWindow(current: Menu?, palette: WindowPalette, rowHeight: Dp?, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .retroWindow(palette)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // With no fixed height the rows share the window's height (landscape).
        val row = Modifier.fillMaxWidth().then(if (rowHeight != null) Modifier.height(rowHeight) else Modifier.weight(1f).heightIn(min = 24.dp))
        Menu.entries.filter { it.command }.forEach { menu ->
            CommandRow(menu.name, selected = current == menu, row) { onEvent(UiEvent.OpenMenu(menu)) }
        }
        CommandRow("PORTAL", selected = false, row) { onEvent(UiEvent.OpenPortal) }
    }
}

@Composable
private fun CommandRow(name: String, selected: Boolean, modifier: Modifier, onTap: () -> Unit) {
    Box(modifier.retroClick("Open ${name.lowercase()}", onClick = onTap), contentAlignment = Alignment.CenterStart) {
        if (selected) PixelHand()
        Txt(name, Retro.label(11.sp, if (selected) Retro.Gold else Retro.White), Modifier.padding(start = 28.dp), maxLines = 1, shrinkToFit = true)
    }
}

@Composable
private fun GoldWindow(gold: Int?, palette: WindowPalette, onTap: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .retroWindow(palette)
            .retroClick(if (gold == null) "Enable unread count" else "Unread notifications", onClick = onTap)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Txt("GOLD", Retro.label(9.sp, Retro.Gold))
        if (gold == null) {
            Txt("OFF", Retro.label(12.sp))
            Txt("Tap to enable", Retro.body(18.sp, Retro.Mist), maxLines = 1)
        } else {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(gold.toString(), Retro.label(16.sp), maxLines = 1)
                Txt("unread", Retro.body(19.sp, Retro.Mist), maxLines = 1)
            }
        }
    }
}

@Composable
private fun TimeWindow(settings: Settings, modifier: Modifier, onTap: () -> Unit) {
    val context = LocalContext.current
    val still = LocalStillFrame.current
    val now by produceState(Date()) {
        while (!still) {
            delay(1000)
            value = Date()
        }
    }
    val is24 = DateFormat.is24HourFormat(context)
    val clock = SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(now)
    val date = SimpleDateFormat("EEE MMM d", Locale.getDefault()).format(now).uppercase()
    val hijri = if (settings.hijri) Hijri.format(now.toInstant().atZone(ZoneId.systemDefault()).toLocalDate(), settings.hijriOffset) else null
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .retroWindow(settings.palette)
            .retroClick("Open the clock", onClick = onTap)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        // A second date fills the window: on short screens and with large text the label makes room for it.
        val roomForLabel = hijri == null || maxHeight >= with(LocalDensity.current) { 74.sp.toDp() } + 6.dp
        // Standing up, the window's height is given: two dates spread over all of it.
        val spread = hijri != null && roomForLabel && constraints.hasFixedHeight
        Column(
            if (spread) Modifier.fillMaxHeight() else Modifier,
            verticalArrangement = if (spread) Arrangement.SpaceBetween else Arrangement.spacedBy(if (hijri == null) 4.dp else 2.dp),
        ) {
            if (roomForLabel) Txt("TIME", Retro.label(9.sp, Retro.Gold))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // Measured last, so it shrinks before AM or PM is cut off.
                Txt(clock, Retro.label(16.sp), Modifier.weight(1f, fill = false), maxLines = 1, shrinkToFit = true)
                if (!is24) Txt(SimpleDateFormat("a", Locale.getDefault()).format(now), Retro.body(18.sp, Retro.Mist), maxLines = 1)
            }
            Txt(date, Retro.body(19.sp, Retro.Mist), maxLines = 1)
            if (hijri != null) Txt(hijri, Retro.body(19.sp, Retro.Mist), maxLines = 1, shrinkToFit = true)
        }
    }
}

@Composable
private fun HudWindow(state: UiState, onEvent: (UiEvent) -> Unit) {
    val hud = state.hud
    val battery = hud.batteryPercent
    val numbers = NumberFormat.getIntegerInstance()
    Column(
        Modifier
            .fillMaxWidth()
            .retroWindow(state.settings.palette)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatRow(
            label = "HP",
            sub = if (hud.charging) "Charging" else "Battery",
            fraction = (battery ?: 0) / 100f,
            color = if (battery != null && battery < 20) Retro.Red else Retro.Green,
            value = battery?.let { "$it%" } ?: "--",
            description = battery?.let { "Battery $it percent${if (hud.charging) ", charging" else ""}" } ?: "Battery unknown",
            onTap = { onEvent(UiEvent.TapHp) },
        )
        val goal = state.settings.stepGoal
        when (val steps = hud.steps) {
            is StepsState.Count -> StatRow(
                label = "XP", sub = "Steps", fraction = steps.steps / goal.toFloat(), color = Retro.Gold,
                value = numbers.format(steps.steps), description = "${steps.steps} steps of $goal today",
                onTap = { onEvent(UiEvent.TapSteps) },
            )
            StepsState.NeedsPermission -> StatRow(
                label = "XP", sub = "Steps", fraction = 0f, color = Retro.Gold, value = "OFF",
                description = "Step tracking is off. Tap to turn it on", onTap = { onEvent(UiEvent.TapSteps) },
            )
            StepsState.NoSensor -> StatRow(
                label = "XP", sub = "Steps", fraction = 0f, color = Retro.Gold, value = "--",
                description = "No step counter on this phone", onTap = { onEvent(UiEvent.TapSteps) },
            )
        }
    }
}

@Composable
private fun StatRow(label: String, sub: String, fraction: Float, color: androidx.compose.ui.graphics.Color, value: String, description: String, onTap: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onTap != null) Modifier.retroClick(description, onClick = onTap) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.width(74.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(label, Retro.label(11.sp))
            Txt(sub, Retro.body(18.sp, Retro.Mist))
        }
        PixelBar(fraction, color, Modifier.weight(1f))
        Txt(value, Retro.label(11.sp), Modifier.widthIn(min = 66.dp), maxLines = 1, align = TextAlign.End)
    }
}

@Composable
private fun QuestWindow(quest: QuestState, palette: WindowPalette, onTap: () -> Unit) {
    val context = LocalContext.current
    val (title, time) = when (quest) {
        is QuestState.Next -> {
            val now = System.currentTimeMillis()
            val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
            quest.title to if (quest.beginMillis <= now) "NOW" else SimpleDateFormat(pattern, Locale.getDefault()).format(Date(quest.beginMillis))
        }
        QuestState.NoneToday -> "No quests in the next day" to ""
        QuestState.NeedsPermission -> "Tap to read your calendar" to ""
    }
    Row(
        Modifier
            .fillMaxWidth()
            .retroWindow(palette)
            .retroClick("Next quest: $title", onClick = onTap)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SpriteImage(Sprites.calendar, Modifier.size(32.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt("NEXT QUEST", Retro.label(9.sp, Retro.Gold))
            Txt(title, Retro.body(22.sp), maxLines = 1)
        }
        if (time.isNotEmpty()) Txt(time.uppercase(), Retro.label(11.sp), maxLines = 1)
    }
}

/** Heights of the BARD window with full-size and with small buttons. */
private val BardFull = 64.dp
private val BardSmall = 50.dp

/** The song that is playing, while there is one. */
@Composable
private fun BardWindow(song: Bard, palette: WindowPalette, small: Boolean, onEvent: (UiEvent) -> Unit) {
    BardRow(song, onEvent, Modifier.retroWindow(palette).padding(horizontal = 6.dp, vertical = if (small) 0.dp else 4.dp), small)
}

@Composable
private fun SwipeHint(onTap: () -> Unit) {
    val blink = blinkPhase()
    Column(
        Modifier
            .background(Retro.Ink.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .retroClick("Open items", onClick = onTap)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SpriteImage(Sprites.arrowUp, Modifier.size(14.dp, 8.dp).alpha(if (blink) 0f else 1f))
        Txt("SWIPE UP · ITEMS", Retro.label(9.sp, Retro.Mist))
    }
}

@Composable
private fun DialogueBox(
    message: String,
    continues: Boolean,
    palette: WindowPalette,
    textSize: Int,
    onContinue: () -> Unit,
    modifier: Modifier,
) {
    var done by remember { mutableStateOf(false) }
    val blink = blinkPhase()
    Box(modifier.fillMaxWidth().padding(top = 10.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .retroWindow(palette)
                .then(if (continues) Modifier.retroClick("Continue", onClick = onContinue) else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            TypewriterText(message, Retro.body(textSize.sp), Modifier.padding(top = 6.dp)) { done = it }
            // The blinking arrow means "tap to continue", as in the games.
            if (done && continues) {
                SpriteImage(Sprites.arrowDown, Modifier.align(Alignment.BottomEnd).size(14.dp, 8.dp).alpha(if (blink) 0f else 1f))
            }
        }
        Txt(
            "GUIDE",
            Retro.label(9.sp, Retro.Gold),
            Modifier
                .offset(x = 12.dp, y = (-10).dp)
                .background(Retro.Ink, RoundedCornerShape(4.dp))
                .border(2.dp, Retro.White, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics { heading() },
        )
    }
}
