package com.pocketquest.launcher.ui.menus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.ItemAction
import com.pocketquest.launcher.model.Menu
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Spell
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.WindowPalette
import com.pocketquest.launcher.pixel.Sprites
import com.pocketquest.launcher.ui.components.AppIcon
import com.pocketquest.launcher.ui.components.PixelHand
import com.pocketquest.launcher.ui.components.RetroButton
import com.pocketquest.launcher.ui.components.SpriteImage
import com.pocketquest.launcher.ui.components.blockTouches
import com.pocketquest.launcher.ui.components.Txt
import com.pocketquest.launcher.ui.components.inset
import com.pocketquest.launcher.ui.components.retroClick
import com.pocketquest.launcher.ui.components.retroWindow
import com.pocketquest.launcher.ui.theme.Retro
import java.text.NumberFormat

/** The big window a command opens over the top of the home screen. */
@Composable
fun MenuWindow(state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier) {
    val menu = state.menu ?: return
    Column(
        modifier
            .blockTouches()
            .retroWindow(state.settings.palette)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(menu.name, Retro.label(14.sp, Retro.Gold), Modifier.weight(1f).semantics { heading() })
            RetroButton("BACK", size = 10.sp) { onEvent(UiEvent.Back) }
        }
        when (menu) {
            Menu.ITEMS -> ItemsMenu(state, onEvent)
            Menu.MAGIC -> MagicMenu(state, onEvent)
            Menu.EQUIP -> EquipMenu(state, onEvent)
            Menu.STATUS -> StatusMenu(state, onEvent)
            Menu.CONFIG -> ConfigMenu(state, onEvent)
        }
    }
}

@Composable
private fun ColumnScope.ItemsMenu(state: UiState, onEvent: (UiEvent) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt("FIND ITEM", Retro.label(9.sp, Retro.Mist))
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
                .background(Retro.Ink, RoundedCornerShape(3.dp))
                .border(2.dp, Retro.Steel, RoundedCornerShape(3.dp))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (state.query.isEmpty()) Txt("type a name", Retro.body(22.sp, Retro.Slate.copy(alpha = 1f)))
            BasicTextField(
                value = state.query,
                onValueChange = { onEvent(UiEvent.Query(it)) },
                singleLine = true,
                textStyle = Retro.body(22.sp),
                cursorBrush = SolidColor(Retro.Gold),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Find item" },
            )
        }
    }
    val apps = state.filteredApps
    if (apps.isEmpty()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Txt(if (state.loading) "Opening your bag..." else "No item by that name.", Retro.body(22.sp, Retro.Mist))
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(apps, key = { it.key }) { app ->
                ItemRow(app, state.itemCursor == app.key, state.settings.pixelIcons, onEvent)
            }
        }
    }
    val current = state.apps.firstOrNull { it.key == state.itemCursor }
    ActionButtons(current, state, onEvent)
}

@Composable
private fun ItemRow(app: AppEntry, selected: Boolean, pixelIcons: Boolean, onEvent: (UiEvent) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (selected) Retro.Highlight else Retro.Highlight.copy(alpha = 0f), RoundedCornerShape(4.dp))
            .retroClick("Select ${app.label}", onLongClick = { onEvent(UiEvent.LongPress(app)) }) { onEvent(UiEvent.TapItem(app)) },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (selected) PixelHand()
        Row(
            Modifier.padding(start = 26.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppIcon(app, pixelIcons, 32.dp)
            Txt(app.label, Retro.body(21.sp), maxLines = 2)
        }
    }
}

/** USE / EQUIP or REMOVE / INFO / DROP for one app. Disabled while nothing is picked. */
@Composable
private fun ActionButtons(app: AppEntry?, state: UiState, onEvent: (UiEvent) -> Unit) {
    val inParty = app != null && state.party.any { it.key == app.key }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(ItemAction.USE, if (inParty) ItemAction.REMOVE else ItemAction.EQUIP, ItemAction.INFO, ItemAction.DROP).forEach { action ->
            RetroButton(action.title, Modifier.weight(1f), enabled = app != null, size = 8.sp) {
                onEvent(UiEvent.Act(action, app))
            }
        }
    }
}

/** The small window that a long press opens, just above the dialogue box. */
@Composable
fun ActionWindow(app: AppEntry, state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier) {
    Column(
        modifier
            .blockTouches()
            .retroWindow(state.settings.palette)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppIcon(app, state.settings.pixelIcons, 32.dp)
            Txt(app.displayName, Retro.label(11.sp, Retro.Gold), Modifier.weight(1f), maxLines = 1)
            RetroButton("BACK", size = 9.sp) { onEvent(UiEvent.Back) }
        }
        ActionButtons(app, state, onEvent)
    }
}

private fun spellSprite(spell: Spell) = when (spell) {
    Spell.LIGHT -> Sprites.light
    Spell.ALARM -> Sprites.alarm
    Spell.SNAP -> Sprites.camera
    Spell.SCRY -> Sprites.orb
    Spell.SUMMON -> Sprites.phone
}

@Composable
private fun ColumnScope.MagicMenu(state: UiState, onEvent: (UiEvent) -> Unit) {
    Txt("Quick actions. Tap a spell to cast it.", Retro.body(20.sp, Retro.Mist))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spell.entries.forEach { spell ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .inset()
                    .border(2.dp, Retro.Steel, RoundedCornerShape(4.dp))
                    .retroClick("Cast ${spell.title}") { onEvent(UiEvent.Cast(spell)) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SpriteImage(spellSprite(spell), Modifier.size(32.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Txt(spell.title, Retro.label(11.sp, Retro.Gold))
                    Txt(spell.description, Retro.body(20.sp, Retro.Mist))
                }
                if (spell == Spell.LIGHT) {
                    Txt(if (state.torchOn) "ON" else "OFF", Retro.label(9.sp, if (state.torchOn) Retro.Gold else Retro.Mist))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.EquipMenu(state: UiState, onEvent: (UiEvent) -> Unit) {
    val settings = state.settings
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt("WINDOW COLOR", Retro.label(9.sp, Retro.Mist))
        WindowPalette.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { p ->
                    val selected = settings.palette == p
                    Row(
                        Modifier
                            .weight(1f)
                            .height(64.dp)
                            .inset()
                            .border(2.dp, if (selected) Retro.Gold else Retro.Slate, RoundedCornerShape(4.dp))
                            .retroClick("${p.label} windows${if (selected) ", selected" else ""}") { onEvent(UiEvent.SetPalette(p)) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(Brush.verticalGradient(listOf(Retro.top(p), Retro.bottom(p))), RoundedCornerShape(4.dp))
                                .border(2.dp, Retro.White, RoundedCornerShape(4.dp)),
                        )
                        Txt(p.label, Retro.label(10.sp, if (selected) Retro.Gold else Retro.White))
                    }
                }
            }
        }
        ToggleRow("CRT FILTER", "Scanlines and vignette", listOf("ON" to settings.crt, "OFF" to !settings.crt)) { i ->
            onEvent(UiEvent.SetCrt(i == 0))
        }
        ToggleRow("ICON STYLE", "How app icons are drawn", listOf("PIXEL" to settings.pixelIcons, "ORIG" to !settings.pixelIcons)) { i ->
            onEvent(UiEvent.SetPixelIcons(i == 0))
        }
        if (state.party.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.party.forEach { app ->
                    Box(Modifier.size(44.dp).inset(), contentAlignment = Alignment.Center) {
                        AppIcon(app, settings.pixelIcons, 36.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.StatusMenu(state: UiState, onEvent: (UiEvent) -> Unit) {
    val hud = state.hud
    val numbers = NumberFormat.getIntegerInstance()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCard("HP", hud.batteryPercent?.let { "$it%" } ?: "--", if (hud.charging) "Charging" else "Battery", Modifier.weight(1f))
        val (xp, xpSub) = when (val s = hud.steps) {
            is StepsState.Count -> numbers.format(s.steps) to "of ${numbers.format(state.settings.stepGoal)} steps"
            StepsState.NeedsPermission -> "OFF" to "Tap to track steps"
            StepsState.NoSensor -> "--" to "No step sensor"
        }
        StatCard("XP", xp, xpSub, Modifier.weight(1f)) { onEvent(UiEvent.TapSteps) }
        StatCard("GOLD", hud.gold?.toString() ?: "--", if (hud.gold == null) "Tap to enable" else "Unread", Modifier.weight(1f)) {
            onEvent(UiEvent.TapGold)
        }
    }
    if (hud.quest == QuestState.NeedsPermission) {
        RetroButton("SHOW CALENDAR QUESTS", Modifier.fillMaxWidth()) { onEvent(UiEvent.TapQuest) }
    }
    Txt("ADVENTURE LOG", Retro.label(9.sp, Retro.Mist))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.log.isEmpty()) Txt("Your adventure has not begun. Open an app!", Retro.body(20.sp, Retro.Mist))
        state.log.forEach { entry ->
            val app = state.apps.firstOrNull { it.key == entry.appKey }
            Row(
                Modifier.fillMaxWidth().height(40.dp).inset().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Txt(entry.time, Retro.label(9.sp, Retro.Mist), maxLines = 1)
                if (app != null) AppIcon(app, state.settings.pixelIcons, 24.dp) else SpriteImage(Sprites.potion, Modifier.size(24.dp))
                Txt(entry.text, Retro.body(21.sp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, sub: String, modifier: Modifier, onTap: (() -> Unit)? = null) {
    Column(
        modifier
            .inset()
            .then(if (onTap != null) Modifier.retroClick("$label: $value. $sub", onClick = onTap) else Modifier)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Txt(label, Retro.label(9.sp, Retro.Gold))
        Txt(value, Retro.label(13.sp), maxLines = 1)
        Txt(sub, Retro.body(18.sp, Retro.Mist), maxLines = 2)
    }
}

@Composable
private fun ColumnScope.ConfigMenu(state: UiState, onEvent: (UiEvent) -> Unit) {
    val s = state.settings
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleRow("SOUND", "Chiptune blips", listOf("ON" to s.sound, "OFF" to !s.sound)) { onEvent(UiEvent.SetSound(it == 0)) }
        ToggleRow("HAPTICS", "Buzz on select", listOf("ON" to s.haptics, "OFF" to !s.haptics)) { onEvent(UiEvent.SetHaptics(it == 0)) }
        ToggleRow("LAUNCH", "Taps to open an app", listOf("1" to s.singleTapLaunch, "2" to !s.singleTapLaunch)) {
            onEvent(UiEvent.SetSingleTap(it == 0))
        }
        RetroButton("SET AS HOME APP", Modifier.fillMaxWidth().height(52.dp), filled = true, size = 10.sp) { onEvent(UiEvent.SetAsHome) }
        Txt("Fonts: Press Start 2P and VT323, SIL Open Font License.", Retro.body(18.sp, Retro.Mist))
    }
}

@Composable
private fun ToggleRow(label: String, hint: String, options: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).inset().padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt(label, Retro.label(10.sp))
            Txt(hint, Retro.body(18.sp, Retro.Mist))
        }
        options.forEachIndexed { i, (text, on) ->
            RetroButton(text, Modifier.width(if (text.length > 2) 64.dp else 52.dp), selected = on) { onPick(i) }
        }
    }
}

