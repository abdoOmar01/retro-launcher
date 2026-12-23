package com.pocketquest.launcher.ui.menus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.model.Alphabet
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.AppShortcut
import com.pocketquest.launcher.model.ItemAction
import com.pocketquest.launcher.model.Menu
import com.pocketquest.launcher.model.Motion
import com.pocketquest.launcher.model.Pouch
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Skills
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.Spell
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.WindowPalette
import com.pocketquest.launcher.pixel.Sprites
import com.pocketquest.launcher.ui.components.AppIcon
import com.pocketquest.launcher.ui.components.BardRow
import com.pocketquest.launcher.ui.components.PixelHand
import com.pocketquest.launcher.ui.components.RetroButton
import com.pocketquest.launcher.ui.components.SkillIcon
import com.pocketquest.launcher.ui.components.SpriteImage
import com.pocketquest.launcher.ui.components.Txt
import com.pocketquest.launcher.ui.components.blockTouches
import com.pocketquest.launcher.ui.components.currentMoon
import com.pocketquest.launcher.ui.components.inset
import com.pocketquest.launcher.ui.components.retroClick
import com.pocketquest.launcher.ui.components.retroWindow
import com.pocketquest.launcher.ui.theme.Retro
import java.text.NumberFormat
import kotlinx.coroutines.launch

/**
 * The big window a command opens over the top of the home screen. A [wide] one, on a phone on
 * its side, is also short: there the pouches move up beside the title to leave ITEMS its rows.
 */
@Composable
fun MenuWindow(state: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier, wide: Boolean = false) {
    val menu = state.menu ?: return
    Column(
        modifier
            .blockTouches()
            .retroWindow(state.settings.palette)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val pouchesHere = wide && menu == Menu.ITEMS
            Txt(menu.name, Retro.label(14.sp, Retro.Gold), (if (pouchesHere) Modifier else Modifier.weight(1f)).semantics { heading() })
            if (wide && menu == Menu.LETTERS) LetterButtons(state, onEvent)
            if (pouchesHere) Box(Modifier.weight(1f)) { Pouches(state, onEvent) }
            RetroButton("BACK", size = 10.sp) { onEvent(UiEvent.Back) }
        }
        when (menu) {
            Menu.ITEMS -> ItemsMenu(state, onEvent, pouches = !wide)
            Menu.MAGIC -> MagicMenu(state, onEvent)
            Menu.EQUIP -> EquipMenu(state, onEvent)
            Menu.STATUS -> StatusMenu(state, onEvent)
            Menu.CONFIG -> ConfigMenu(state, onEvent)
            Menu.LETTERS -> LettersMenu(state, onEvent, buttons = !wide)
        }
    }
}

@Composable
private fun ColumnScope.ItemsMenu(state: UiState, onEvent: (UiEvent) -> Unit, pouches: Boolean) {
    val search = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    if (state.settings.searchKeyboard) {
        LaunchedEffect(Unit) { search.requestFocus() }
    }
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
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onEvent(UiEvent.UseTopResult) }),
                modifier = Modifier.fillMaxWidth().focusRequester(search).semantics { contentDescription = "Find item" },
            )
        }
        val hiddenCount = state.hiddenCount
        if (hiddenCount > 0 || state.showHidden) {
            RetroButton(
                "HID $hiddenCount",
                selected = state.showHidden,
                size = 8.sp,
                description = if (state.showHidden) "Stop showing hidden items" else "Show $hiddenCount hidden items",
            ) { onEvent(UiEvent.ToggleShowHidden) }
        }
    }
    if (pouches) Pouches(state, onEvent)
    val apps = state.filteredApps
    if (apps.isEmpty()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val why = when {
                state.loading -> "Opening your bag..."
                state.query.isBlank() && state.openPouch != null -> "Empty. Hold an item in ALL, then tap POUCH."
                else -> "No item by that name."
            }
            Txt(why, Retro.body(22.sp, Retro.Mist), align = TextAlign.Center)
        }
    } else {
        val grid = rememberLazyGridState()
        // Scrolling the bag means the player is browsing: put the keyboard away.
        LaunchedEffect(grid) {
            snapshotFlow { grid.isScrollInProgress }.collect { if (it) focus.clearFocus() }
        }
        val scope = rememberCoroutineScope()
        val letters = remember(apps) { Alphabet.index(apps) }
        val current by remember(apps) { derivedStateOf { apps.getOrNull(grid.firstVisibleItemIndex)?.let { Alphabet.letterOf(it.label) } } }
        var scrubbing by remember { mutableStateOf<Char?>(null) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // Two columns, or one when large text would cut the names short.
                val columnWidth = 136.dp * LocalDensity.current.fontScale
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(columnWidth),
                    state = grid,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(apps, key = { it.key }) { app ->
                        ItemRow(app, state.itemCursor == app.key, state.settings.pixelIcons, app.key in state.hidden, onEvent)
                    }
                }
                // While searching the list is short already, so the strip steps aside.
                if (state.query.isBlank() && letters.size >= 3) {
                    LetterStrip(
                        letters = letters,
                        current = current,
                        onPick = { letter, index ->
                            scope.launch { grid.scrollToItem(index) }
                            onEvent(UiEvent.Jump(letter))
                        },
                        onScrub = { scrubbing = it },
                        modifier = Modifier.width(28.dp).fillMaxHeight(),
                    )
                }
            }
            scrubbing?.let { letter ->
                Box(
                    Modifier.align(Alignment.Center).size(80.dp).retroWindow(state.settings.palette).clearAndSetSemantics { },
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(letter.toString(), Retro.label(30.sp, Retro.Gold), maxLines = 1)
                }
            }
        }
    }
    val current = state.apps.firstOrNull { it.key == state.itemCursor }
    ActionButtons(current, state, onEvent)
}

/** The row of pouches, or the open one's name while it is edited. */
@Composable
private fun Pouches(state: UiState, onEvent: (UiEvent) -> Unit) {
    // Searching covers the whole bag, so the pouches step aside.
    if (state.query.isNotBlank()) return
    val pouch = state.pouches.firstOrNull { it.id == state.openPouch }
    if (pouch != null && state.editingPouch) PouchEditor(pouch, onEvent) else PouchRow(state, pouch, onEvent)
}

/** ALL, each pouch, and + NEW. The open pouch gets an EDIT button beside it. */
@Composable
private fun PouchRow(state: UiState, open: Pouch?, onEvent: (UiEvent) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.pouches.isNotEmpty()) {
                RetroButton("ALL", selected = open == null, size = 8.sp, description = "Show all items") { onEvent(UiEvent.OpenPouch(null)) }
            }
            state.pouches.forEach { p ->
                RetroButton(p.displayName, selected = p.id == open?.id, size = 8.sp, description = "Open pouch ${p.displayName}") {
                    onEvent(UiEvent.OpenPouch(p.id))
                }
            }
            RetroButton(if (state.pouches.isEmpty()) "+ NEW POUCH" else "+ NEW", size = 8.sp, description = "New pouch") { onEvent(UiEvent.NewPouch()) }
        }
        if (open != null) RetroButton("EDIT", size = 8.sp, description = "Rename or delete ${open.displayName}") { onEvent(UiEvent.ToggleEditPouch) }
    }
}

/** The open pouch's name, ready to type, with DONE and DELETE. */
@Composable
private fun PouchEditor(pouch: Pouch, onEvent: (UiEvent) -> Unit) {
    val name = remember { FocusRequester() }
    LaunchedEffect(pouch.id) { name.requestFocus() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .weight(1f)
                .height(44.dp)
                .background(Retro.Ink, RoundedCornerShape(4.dp))
                .border(2.dp, Retro.Gold, RoundedCornerShape(4.dp))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (pouch.name.isEmpty()) Txt("name it", Retro.body(22.sp, Retro.Slate))
            BasicTextField(
                value = pouch.name,
                onValueChange = { onEvent(UiEvent.RenamePouch(pouch.id, it)) },
                singleLine = true,
                textStyle = Retro.body(22.sp),
                cursorBrush = SolidColor(Retro.Gold),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onEvent(UiEvent.ToggleEditPouch) }),
                modifier = Modifier.fillMaxWidth().focusRequester(name).semantics { contentDescription = "Pouch name" },
            )
        }
        RetroButton("DONE", size = 8.sp) { onEvent(UiEvent.ToggleEditPouch) }
        RetroButton("DELETE", size = 8.sp, description = "Delete ${pouch.displayName}; its items stay in the bag") { onEvent(UiEvent.DeletePouch(pouch.id)) }
    }
}

/** In the long-press window: which pouches hold [app], and the list to change that. */
@Composable
private fun PouchPicker(app: AppEntry, state: UiState, onEvent: (UiEvent) -> Unit) {
    val inside = state.pouches.filter { app.key in it.keys }
    val summary = if (inside.isEmpty()) "POUCH" else "POUCH: " + inside.joinToString(", ") { it.displayName }
    RetroButton(summary, Modifier.fillMaxWidth(), selected = state.choosingPouch, size = 8.sp) { onEvent(UiEvent.ToggleChoosePouch) }
    if (!state.choosingPouch) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        state.pouches.forEach { p ->
            val on = app.key in p.keys
            RetroButton(p.displayName, selected = on, size = 8.sp, description = if (on) "Take out of ${p.displayName}" else "Put in ${p.displayName}") {
                onEvent(UiEvent.TogglePouch(app, p.id))
            }
        }
        RetroButton("+ NEW", size = 8.sp, description = "Put in a new pouch") { onEvent(UiEvent.NewPouch(app)) }
    }
}

@Composable
private fun ItemRow(app: AppEntry, selected: Boolean, pixelIcons: Boolean, hidden: Boolean, onEvent: (UiEvent) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (selected) Retro.Highlight else Retro.Highlight.copy(alpha = 0f), RoundedCornerShape(4.dp))
            .retroClick("Select ${app.label}", onLongClick = { onEvent(UiEvent.LongPress(app)) }) { onEvent(UiEvent.TapItem(app)) }
            .then(if (hidden) Modifier.semantics { stateDescription = "Hidden" } else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (selected) PixelHand()
        Row(
            Modifier.padding(start = 26.dp, top = 4.dp, bottom = 4.dp).alpha(if (hidden) 0.5f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppIcon(app, pixelIcons, 32.dp)
            // A name of one long word ("Calculator") shrinks a little rather than break mid-word.
            val oneWord = !app.label.trim().contains(' ')
            Txt(app.label, Retro.body(21.sp), maxLines = if (oneWord) 1 else 2, shrinkToFit = oneWord)
        }
    }
}

/**
 * The A–Z strip beside ITEMS. Tap a letter, or drag along the strip, to jump to the first
 * app filed under it; the letter of the top row is lit in gold.
 */
@Composable
private fun LetterStrip(
    letters: List<Pair<Char, Int>>,
    current: Char?,
    onPick: (Char, Int) -> Unit,
    onScrub: (Char?) -> Unit,
    modifier: Modifier,
) {
    val pick by rememberUpdatedState(onPick)
    val scrub by rememberUpdatedState(onScrub)
    Column(
        modifier
            .inset()
            .padding(vertical = 4.dp)
            .pointerInput(letters) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var last = -1
                    fun pickAt(y: Float) {
                        val i = (y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                        if (i == last) return
                        last = i
                        val (letter, index) = letters[i]
                        scrub(letter)
                        pick(letter, index)
                    }
                    pickAt(down.position.y)
                    down.consume()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        pickAt(change.position.y)
                        change.consume()
                    }
                    scrub(null)
                }
            },
    ) {
        letters.forEach { (letter, index) ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Jump to $letter"
                        role = Role.Button
                        onClick { pick(letter, index); true }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Txt(letter.toString(), Retro.label(8.sp, if (letter == current) Retro.Gold else Retro.Mist), maxLines = 1)
            }
        }
    }
}

/** USE / EQUIP or REMOVE / HIDE or SHOW / INFO / DROP for one app. Disabled while nothing is picked. */
@Composable
private fun ActionButtons(app: AppEntry?, state: UiState, onEvent: (UiEvent) -> Unit) {
    val inParty = app != null && state.party.any { it.key == app.key }
    val hidden = app != null && app.key in state.hidden
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(
            ItemAction.USE,
            if (inParty) ItemAction.REMOVE else ItemAction.EQUIP,
            if (hidden) ItemAction.UNHIDE else ItemAction.HIDE,
            ItemAction.INFO,
            ItemAction.DROP,
        ).forEach { action ->
            RetroButton(action.title, Modifier.weight(1f), enabled = app != null, size = 8.sp, padding = 2.dp) {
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
        PouchPicker(app, state, onEvent)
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
    Txt("Spells, then your party's skills. Tap one to cast it.", Retro.body(20.sp, Retro.Mist))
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
        PartySkills(state, onEvent)
    }
}

/** Each party member's app shortcuts, as skills they can use. */
@Composable
private fun PartySkills(state: UiState, onEvent: (UiEvent) -> Unit) {
    val pixel = state.settings.pixelIcons
    Txt("PARTY SKILLS", Retro.label(9.sp, Retro.Mist), Modifier.padding(top = 6.dp).semantics { heading() })
    when (val skills = state.skills) {
        Skills.Loading -> Txt("Reading your party's skills...", Retro.body(20.sp, Retro.Mist))
        Skills.NotHome -> {
            Txt("Android only shares app shortcuts with the home app. Make Pocket Quest your home app to learn them.", Retro.body(20.sp, Retro.Mist))
            RetroButton("SET AS HOME APP", Modifier.fillMaxWidth().height(48.dp), filled = true, size = 9.sp) { onEvent(UiEvent.SetAsHome) }
        }
        is Skills.Known -> {
            val members = state.party.filter { !skills.byApp[it.key].isNullOrEmpty() }
            if (members.isEmpty()) {
                Txt("Your party knows no skills yet. Not every app has shortcuts.", Retro.body(20.sp, Retro.Mist))
            }
            members.forEach { app ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppIcon(app, pixel, 20.dp)
                    Txt(app.displayName, Retro.label(9.sp, Retro.Gold), maxLines = 1)
                }
                skills.byApp.getValue(app.key).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { skill -> SkillButton(skill, app, pixel, onEvent, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillButton(skill: AppShortcut, app: AppEntry, pixel: Boolean, onEvent: (UiEvent) -> Unit, modifier: Modifier) {
    Row(
        modifier
            .heightIn(min = 52.dp)
            .inset()
            .border(2.dp, Retro.Steel, RoundedCornerShape(4.dp))
            .retroClick("Use ${skill.label} in ${app.label}") { onEvent(UiEvent.UseSkill(skill)) }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SkillIcon(skill, pixel, 28.dp)
        Txt(skill.label, Retro.body(20.sp), maxLines = 2)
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
        ToggleRow(
            "SKY",
            (if (settings.sky == Sky.TIME) "Follows the time of day" else "Always a starry night") + ". Now: ${currentMoon().label}",
            Sky.entries.map { it.label to (settings.sky == it) },
        ) { i -> onEvent(UiEvent.SetSky(Sky.entries[i])) }
        ToggleRow("WEATHER", weatherHint(state), listOf("ON" to settings.weather, "OFF" to !settings.weather)) { i ->
            onEvent(UiEvent.SetWeather(i == 0))
        }
        ToggleRow("CRT FILTER", "Scanlines and vignette", listOf("ON" to settings.crt, "OFF" to !settings.crt)) { i ->
            onEvent(UiEvent.SetCrt(i == 0))
        }
        ToggleRow("ICON STYLE", "How app icons are drawn", listOf("PIXEL" to settings.pixelIcons, "ORIG" to !settings.pixelIcons)) { i ->
            onEvent(UiEvent.SetPixelIcons(i == 0))
        }
        state.party.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { app ->
                    Box(Modifier.size(44.dp).inset(), contentAlignment = Alignment.Center) {
                        AppIcon(app, settings.pixelIcons, 36.dp)
                    }
                }
            }
        }
    }
}

/** What the sky shows, with the credit Open-Meteo's license asks for. */
private fun weatherHint(state: UiState): String = when {
    !state.settings.weather -> "Goes online with your rough location"
    state.settings.sky == Sky.NIGHT -> "Shows once SKY is TIME"
    else -> (state.weather?.kindAt(System.currentTimeMillis())?.label ?: "No report yet") + ". Weather data by Open-Meteo.com"
}

@Composable
private fun ColumnScope.StatusMenu(state: UiState, onEvent: (UiEvent) -> Unit) {
    val hud = state.hud
    val numbers = NumberFormat.getIntegerInstance()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCard("HP", hud.batteryPercent?.let { "$it%" } ?: "--", if (hud.charging) "Charging" else "Battery", Modifier.weight(1f)) {
            onEvent(UiEvent.TapHp)
        }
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
    if (state.settings.bard) {
        val song = hud.bard
        if (song != null) {
            BardRow(song, onEvent, Modifier.inset().padding(8.dp))
        } else {
            val hint = if (hud.gold == null) "Tap to hear what is playing" else "No song is playing"
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).inset().retroClick("BARD: $hint") { onEvent(UiEvent.TapBard) }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Txt("BARD", Retro.label(9.sp, Retro.Gold))
                Txt(hint, Retro.body(18.sp, Retro.Mist), maxLines = 1)
            }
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
        Txt(value, Retro.label(13.sp), maxLines = 1, shrinkToFit = true)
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
        ToggleRow(
            "MOTION",
            if (s.motion == Motion.AUTO) "Follows Android: ${if (state.reduceMotion) "less" else "full"}" else "Typing, blinking, wipes",
            Motion.entries.map { it.label to (s.motion == it) },
        ) { onEvent(UiEvent.SetMotion(Motion.entries[it])) }
        ToggleRow("SEARCH", "When ITEMS opens", listOf("KEYS" to s.searchKeyboard, "LIST" to !s.searchKeyboard)) {
            onEvent(UiEvent.SetSearchKeyboard(it == 0))
        }
        ToggleRow("PARTY", "Members on the home screen", Settings.PARTY_SIZES.map { "$it" to (s.partySize == it) }) {
            onEvent(UiEvent.SetPartySize(Settings.PARTY_SIZES[it]))
        }
        ToggleRow("DOUBLE TAP", "Double tap the sky", listOf("LOCK" to s.doubleTapLock, "OFF" to !s.doubleTapLock)) {
            onEvent(UiEvent.SetDoubleTapLock(it == 0))
        }
        ToggleRow("SWIPE DOWN", "On the home screen", listOf("LETTERS" to s.letters, "ANDROID" to !s.letters)) {
            onEvent(UiEvent.SetLetters(it == 0))
        }
        ToggleRow("BARD", "The song that is playing", listOf("ON" to s.bard, "OFF" to !s.bard)) { onEvent(UiEvent.SetBard(it == 0)) }
        ToggleRow("HIJRI DATE", "Under the date in TIME", listOf("ON" to s.hijri, "OFF" to !s.hijri)) { onEvent(UiEvent.SetHijri(it == 0)) }
        if (s.hijri) {
            StepperRow(
                label = "HIJRI DAY",
                hint = "If your month starts by sighting",
                value = if (s.hijriOffset > 0) "+${s.hijriOffset}" else "${s.hijriOffset}",
                canDown = s.hijriOffset > -Settings.MAX_HIJRI_OFFSET,
                canUp = s.hijriOffset < Settings.MAX_HIJRI_OFFSET,
                onDown = { onEvent(UiEvent.SetHijriOffset(s.hijriOffset - 1)) },
                onUp = { onEvent(UiEvent.SetHijriOffset(s.hijriOffset + 1)) },
            )
        }
        ToggleRow("ROTATE", "Turn with the phone", listOf("ON" to s.rotate, "OFF" to !s.rotate)) { onEvent(UiEvent.SetRotate(it == 0)) }
        StepperRow(
            label = "STEP GOAL",
            hint = "XP for a full bar",
            value = NumberFormat.getIntegerInstance().format(s.stepGoal),
            canDown = s.stepGoal > Settings.MIN_STEP_GOAL,
            canUp = s.stepGoal < Settings.MAX_STEP_GOAL,
            onDown = { onEvent(UiEvent.SetStepGoal(s.stepGoal - Settings.STEP_GOAL_STEP)) },
            onUp = { onEvent(UiEvent.SetStepGoal(s.stepGoal + Settings.STEP_GOAL_STEP)) },
        )
        RetroButton("SET AS HOME APP", Modifier.fillMaxWidth().height(52.dp), filled = true, size = 10.sp) { onEvent(UiEvent.SetAsHome) }
        Txt("Fonts: Press Start 2P and VT323, SIL Open Font License.", Retro.body(18.sp, Retro.Mist))
    }
}

/** A setting with a value and - / + buttons, such as the step goal. */
@Composable
private fun StepperRow(
    label: String,
    hint: String,
    value: String,
    canDown: Boolean,
    canUp: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).inset().padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Txt(label, Retro.label(10.sp))
            Txt(hint, Retro.body(18.sp, Retro.Mist))
        }
        RetroButton("-", Modifier.widthIn(min = 44.dp), enabled = canDown, description = "Lower $label") { onDown() }
        Txt(value, Retro.label(10.sp, Retro.Gold), Modifier.widthIn(min = 56.dp), maxLines = 1, align = TextAlign.Center)
        RetroButton("+", Modifier.widthIn(min = 44.dp), enabled = canUp, description = "Raise $label") { onUp() }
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
            RetroButton(text, Modifier.widthIn(min = if (text.length > 2) 64.dp else 52.dp), selected = on) { onPick(i) }
        }
    }
}

