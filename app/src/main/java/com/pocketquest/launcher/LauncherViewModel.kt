package com.pocketquest.launcher

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.service.notification.NotificationListenerService
import android.text.format.DateFormat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketquest.launcher.audio.ChipSynth
import com.pocketquest.launcher.audio.Sfx
import com.pocketquest.launcher.data.AppRepository
import com.pocketquest.launcher.data.SettingsStore
import com.pocketquest.launcher.hud.BardSource
import com.pocketquest.launcher.hud.GoldCounter
import com.pocketquest.launcher.hud.GoldListenerService
import com.pocketquest.launcher.hud.LockService
import com.pocketquest.launcher.hud.Torch
import com.pocketquest.launcher.hud.batteryFlow
import com.pocketquest.launcher.hud.hasPermission
import com.pocketquest.launcher.hud.hasStepSensor
import com.pocketquest.launcher.hud.notificationAccessEnabled
import com.pocketquest.launcher.hud.readNextQuest
import com.pocketquest.launcher.hud.stepPermission
import com.pocketquest.launcher.hud.stepTotalFlow
import com.pocketquest.launcher.hud.systemReducedMotion
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.AppShortcut
import com.pocketquest.launcher.model.Effect
import com.pocketquest.launcher.model.Hud
import com.pocketquest.launcher.model.ItemAction
import com.pocketquest.launcher.model.LogEntry
import com.pocketquest.launcher.model.Menu
import com.pocketquest.launcher.model.Motion
import com.pocketquest.launcher.model.PlacedWidget
import com.pocketquest.launcher.model.Pouch
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Skills
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.Spell
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.WidgetChoice
import com.pocketquest.launcher.model.WidgetGrid
import com.pocketquest.launcher.pixel.IconRepository
import com.pocketquest.launcher.widgets.WidgetHost
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application
    val apps = AppRepository(application)
    val icons = IconRepository(application.cacheDir, apps)
    val widgetHost = WidgetHost(application)
    private val store = SettingsStore(application)
    private val synth = ChipSynth()
    private val torch = Torch(application)
    private val bard = BardSource(application)
    private val vibrator: Vibrator? = application.getSystemService(Vibrator::class.java)

    private val _state = MutableStateFlow(UiState(systemReducedMotion = systemReducedMotion(application)))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _effects = Channel<Effect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    /** Every saved party key, including members past the current party size. */
    private var savedParty: List<String> = emptyList()

    /** Party slot that was tapped once and will launch on the next tap. */
    private var armedSlot = -1
    private var showingGreeting = true

    /** Multi-page guide text, RPG style: tap the box for the next page, then [afterPages] runs. */
    private var pages: List<String> = emptyList()
    private var page = 0
    private var afterPages: (() -> Unit)? = null
    private var goldGuideShowing = false

    /** The widget waiting for Android's "allow" prompt, and the new one whose setup screen is open. */
    private var askedWidget: Pair<Int, WidgetChoice>? = null
    private var settingUpWidget: Int? = null
    private var widgetsChecked = false
    private var stepsJob: Job? = null
    private var skillsJob: Job? = null
    private var bardJob: Job? = null

    init {
        val installed = apps.changes().map { apps.load() }.flowOn(Dispatchers.IO)
        viewModelScope.launch {
            combine(installed, store.snapshots) { list, snap -> list to snap }.collect { (raw, snap) ->
                val list = raw.map { it.copy(launches = snap.launches[it.key] ?: 0) }
                val byKey = list.associateBy { it.key }
                val partyKeys = snap.party ?: withContext(Dispatchers.IO) { apps.defaultParty(list) }.also { store.saveParty(it) }
                savedParty = partyKeys
                // After the first look the state is ahead of what is saved, never behind it.
                val firstWidgets = if (widgetsChecked) null else checkWidgets(snap.widgets)
                val partyBefore = _state.value.party.map { it.key }
                _state.update { s ->
                    s.copy(
                        loading = false,
                        apps = list,
                        party = partyKeys.mapNotNull { byKey[it] }.take(snap.settings.partySize),
                        settings = snap.settings,
                        log = snap.log,
                        hidden = snap.hidden,
                        showHidden = s.showHidden && list.any { it.key in snap.hidden },
                        itemCursor = s.itemCursor?.takeIf { it in byKey },
                        actionTarget = s.actionTarget?.let { byKey[it.key] },
                        widgets = firstWidgets ?: s.widgets,
                        pouches = if (s.loading) snap.pouches else s.pouches,
                    )
                }
                refreshBard()
                if (showingGreeting) say(greeting(), greeting = true)
                if (_state.value.menu == Menu.MAGIC && _state.value.party.map { it.key } != partyBefore) refreshSkills()
            }
        }
        viewModelScope.launch {
            batteryFlow(context).collect { b -> _state.update { it.copy(hud = it.hud.copy(batteryPercent = b.percent, charging = b.charging)) } }
        }
        viewModelScope.launch {
            GoldCounter.count.collect { gold ->
                _state.update { it.copy(hud = it.hud.copy(gold = gold)) }
                if (showingGreeting) say(greeting(), greeting = true)
            }
        }
        viewModelScope.launch {
            GoldCounter.byApp.collect { byApp -> _state.update { it.copy(hud = it.hud.copy(goldByApp = byApp)) } }
        }
        viewModelScope.launch { torch.on.collect { on -> _state.update { it.copy(torchOn = on) } } }
        viewModelScope.launch {
            while (isActive) {
                refreshQuest()
                delay(60_000)
            }
        }
        startSteps()
    }

    // ---- Lifecycle hooks from the Activity -------------------------------------------------

    fun onResume() {
        _state.update { it.copy(launching = null, systemReducedMotion = systemReducedMotion(context)) }
        startSteps()
        // Back from Android's home-app picker or an app update: the skills may have changed.
        if (_state.value.menu == Menu.MAGIC) refreshSkills()
        viewModelScope.launch { refreshQuest() }
        refreshBard()
        if (notificationAccessEnabled(context)) {
            if (GoldCounter.count.value == null) {
                NotificationListenerService.requestRebind(ComponentName(context, GoldListenerService::class.java))
            }
        } else {
            GoldCounter.count.value = null
            GoldCounter.byApp.value = emptyMap()
        }
    }

    /** The home button was pressed: with the launcher [alreadyShowing], or to come back to it. */
    fun onHome(alreadyShowing: Boolean = true) {
        armedSlot = -1
        if (_state.value.portalOpen) {
            if (alreadyShowing) sfx(Sfx.UNWARP)
            _state.update { it.copy(portalOpen = false, portalInstant = !alreadyShowing, pickingWidget = false, heldWidget = null) }
        }
        _state.update { it.home() }
        say(greeting(), greeting = true)
    }

    fun onPermissionResult() {
        startSteps()
        viewModelScope.launch { refreshQuest() }
    }

    fun onLaunchFailed(app: AppEntry) {
        _state.update { it.copy(launching = null) }
        sfx(Sfx.CANCEL)
        say("${app.displayName} would not start. It may have been removed.")
    }

    fun onSkillFailed(skill: AppShortcut) {
        _state.update { it.copy(launching = null) }
        sfx(Sfx.CANCEL)
        say("The skill fizzled. ${skill.label} is no longer on offer.")
        refreshSkills()
    }

    fun onLockFailed() {
        sfx(Sfx.CANCEL)
        say("The lock spell fizzled. Is double tap to lock still on in Android's settings?")
    }

    fun onNothingToHandle() {
        sfx(Sfx.CANCEL)
        say("No app on this phone can do that yet.")
    }

    // ---- Player input ---------------------------------------------------------------------

    fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.TapParty -> tapParty(event.index)
            is UiEvent.TapItem -> tapItem(event.app)
            is UiEvent.LongPress -> {
                sfx(Sfx.SELECT, haptic = true)
                val slot = _state.value.party.indexOfFirst { it.key == event.app.key }
                _state.update { it.copy(actionTarget = event.app, choosingPouch = false, partyCursor = if (slot >= 0) slot else it.partyCursor) }
                say("What will you do with ${event.app.displayName}?")
            }
            is UiEvent.OpenMenu -> openMenu(event.menu)
            UiEvent.Back -> back()
            is UiEvent.Act -> act(event.action, event.app)
            is UiEvent.Query -> _state.update { it.copy(query = event.text, itemCursor = null) }
            UiEvent.ToggleShowHidden -> toggleShowHidden()
            is UiEvent.OpenPouch -> openPouch(event.id)
            is UiEvent.NewPouch -> newPouch(event.app)
            UiEvent.ToggleEditPouch -> {
                sfx(Sfx.SELECT)
                _state.update { it.copy(editingPouch = !it.editingPouch) }
            }
            is UiEvent.RenamePouch -> savePouches(
                _state.value.pouches.map { p ->
                    if (p.id == event.id) p.copy(name = event.name.replace('\n', ' ').take(Pouch.MAX_NAME)) else p
                },
            )
            is UiEvent.DeletePouch -> {
                val name = _state.value.pouches.firstOrNull { it.id == event.id }?.displayName ?: return
                sfx(Sfx.CANCEL)
                savePouches(_state.value.pouches.filter { it.id != event.id })
                _state.update { it.copy(openPouch = null, editingPouch = false) }
                say("$name is no more. Its items are still in the bag.")
            }
            UiEvent.ToggleChoosePouch -> {
                sfx(Sfx.SELECT)
                _state.update { it.copy(choosingPouch = !it.choosingPouch) }
            }
            is UiEvent.TogglePouch -> togglePouch(event.app, event.id)
            UiEvent.UseTopResult -> useTopResult()
            is UiEvent.SetSearchKeyboard -> changeSettings(
                if (event.on) "ITEMS now opens ready to type." else "ITEMS now opens on the list.",
            ) { it.copy(searchKeyboard = event.on) }
            is UiEvent.Cast -> cast(event.spell)
            is UiEvent.SetPalette -> changeSettings("Equipped ${event.palette.label} windows.") { it.copy(palette = event.palette) }
            is UiEvent.SetSky -> changeSettings(
                if (event.sky == Sky.TIME) "The sky now follows the time of day." else "Eternal night it is.",
            ) { it.copy(sky = event.sky) }
            is UiEvent.SetCrt -> changeSettings("CRT filter ${onOff(event.on)}.") { it.copy(crt = event.on) }
            is UiEvent.SetSound -> changeSettings("Sound ${onOff(event.on)}.") { it.copy(sound = event.on) }
            is UiEvent.SetHaptics -> changeSettings("Haptics ${onOff(event.on)}.") { it.copy(haptics = event.on) }
            is UiEvent.SetSingleTap -> changeSettings(
                if (event.on) "Apps now open with a single tap." else "First tap selects, second tap opens.",
            ) { it.copy(singleTapLaunch = event.on) }
            is UiEvent.SetPixelIcons -> changeSettings(
                if (event.on) "Icons are now pixel art." else "Icons now look like the originals.",
            ) { it.copy(pixelIcons = event.on) }
            is UiEvent.SetMotion -> changeSettings(
                when (event.motion) {
                    Motion.AUTO -> "Motion now follows Android's setting."
                    Motion.FULL -> "Full motion: text types itself out, cursors bob."
                    Motion.LESS -> "Less motion: text appears at once, nothing blinks."
                },
            ) { it.copy(motion = event.motion) }
            is UiEvent.SetPartySize -> {
                val size = Settings.clampPartySize(event.size)
                changeSettings("Your party now has room for $size.") { it.copy(partySize = size) }
            }
            is UiEvent.SetDoubleTapLock -> setDoubleTapLock(event.on)
            UiEvent.DoubleTapHome -> doubleTapHome()
            is UiEvent.SetBard -> {
                changeSettings(if (event.on) "A bard sings of what is playing." else "The bard takes a rest.") { it.copy(bard = event.on) }
                refreshBard()
            }
            UiEvent.TapBard -> tapBard()
            // No blips over the music: these only buzz.
            UiEvent.BardPlayPause -> _state.value.hud.bard?.let { song ->
                if (_state.value.settings.haptics) buzz()
                bard.playOrPause(play = !song.playing)
            }
            UiEvent.BardNext -> {
                if (_state.value.settings.haptics) buzz()
                bard.next()
            }
            UiEvent.BardPrevious -> {
                if (_state.value.settings.haptics) buzz()
                bard.previous()
            }
            is UiEvent.SetRotate -> changeSettings(
                if (event.on) "The screen now turns with your phone." else "The screen now stays upright.",
            ) { it.copy(rotate = event.on) }
            is UiEvent.SetStepGoal -> {
                val goal = Settings.clampStepGoal(event.goal)
                changeSettings("Daily goal set to ${NumberFormat.getIntegerInstance().format(goal)} steps.") { it.copy(stepGoal = goal) }
            }
            UiEvent.TapQuest -> tapQuest()
            UiEvent.TapGold -> tapGold()
            UiEvent.TapSteps -> tapSteps()
            UiEvent.TapTime -> {
                sfx(Sfx.SELECT)
                say("To the clock tower! Alarms and timers await.")
                send(Effect.OpenClock)
            }
            UiEvent.TapHp -> tapHp()
            UiEvent.SwipeDown -> {
                sfx(Sfx.BLIP)
                send(Effect.ExpandNotifications)
            }
            UiEvent.AdvanceDialogue -> advanceDialogue()
            UiEvent.OpenPortal -> openPortal()
            UiEvent.ClosePortal -> closePortal()
            UiEvent.PickWidget -> pickWidget()
            is UiEvent.AddWidget -> addWidget(event.choice)
            is UiEvent.HoldWidget -> {
                if (_state.value.settings.haptics) buzz()
                _state.update { it.copy(heldWidget = event.id) }
            }
            is UiEvent.ResizeWidget -> saveWidgets(
                _state.value.widgets.map { w ->
                    if (w.id != event.id) w else w.copy(
                        spanX = event.spanX.coerceIn(1, WidgetGrid.COLUMNS),
                        spanY = event.spanY.coerceIn(1, WidgetGrid.MAX_SPAN_Y),
                    )
                },
            )
            is UiEvent.MoveWidget -> saveWidgets(WidgetGrid.move(_state.value.widgets, event.id, event.by))
            is UiEvent.OpenWidgetSettings -> {
                _state.update { it.copy(heldWidget = null) }
                send(Effect.SetUpWidget(event.id))
            }
            is UiEvent.RemoveWidget -> removeWidget(event.id)
            is UiEvent.UseSkill -> useSkill(event.skill)
            is UiEvent.Jump -> sfx(Sfx.BLIP, haptic = true)
            UiEvent.SetAsHome -> {
                sfx(Sfx.SELECT)
                say("Pick Pocket Quest as your home app on the next screen.")
                send(Effect.OpenHomeSettings)
            }
        }
    }

    private fun tapParty(index: Int) {
        val s = _state.value
        val app = s.party.getOrNull(index)
        if (app == null) {
            sfx(Sfx.CANCEL)
            armedSlot = -1
            _state.update { it.copy(partyCursor = index) }
            say("An empty slot. Open ITEMS, pick an app and choose EQUIP.")
            return
        }
        if (s.settings.singleTapLaunch || armedSlot == index) {
            launch(app)
            return
        }
        armedSlot = index
        sfx(Sfx.BLIP)
        _state.update { it.copy(partyCursor = index, actionTarget = null) }
        val unread = s.hud.goldFor(app)
        val letters = when (unread) {
            0 -> ""
            1 -> " 1 letter awaits."
            else -> " $unread letters await."
        }
        say("${app.displayName}, LV ${app.level}.$letters Tap again to use. Hold for more.")
    }

    private fun tapItem(app: AppEntry) {
        val s = _state.value
        if (s.settings.singleTapLaunch || s.itemCursor == app.key) {
            launch(app)
            return
        }
        sfx(Sfx.BLIP)
        _state.update { it.copy(itemCursor = app.key) }
        val used = if (app.launches == 1) "Used once." else if (app.launches > 1) "Used ${app.launches} times." else "Never used."
        say("${app.displayName}, LV ${app.level}. $used Tap again to use.")
    }

    private fun useTopResult() {
        val s = _state.value
        if (s.query.isBlank()) return
        val top = s.filteredApps.firstOrNull()
        if (top == null) {
            sfx(Sfx.CANCEL)
            say("No item by that name.")
            return
        }
        launch(top)
    }

    private fun openMenu(menu: Menu) {
        sfx(Sfx.SELECT)
        armedSlot = -1
        _state.update { it.home().copy(menu = menu) }
        if (menu == Menu.MAGIC) refreshSkills()
        say(
            when (menu) {
                Menu.ITEMS -> "Your bag holds ${_state.value.bagApps.size} items. Tap one to inspect, tap again to use."
                Menu.MAGIC -> "Which spell will you cast? Your party has skills too."
                Menu.EQUIP -> "Change your gear: window color, sky, CRT filter and icon style."
                Menu.STATUS -> "Your vital signs, read from the phone."
                Menu.CONFIG -> "Adjust how this world behaves."
            },
        )
    }

    private fun back() {
        val s = _state.value
        when {
            // PORTAL is outside the 16-bit world: no blips in there.
            s.heldWidget != null -> _state.update { it.copy(heldWidget = null) }
            s.pickingWidget -> _state.update { it.copy(pickingWidget = false) }
            s.portalOpen -> closePortal()
            s.actionTarget == null && s.editingPouch -> {
                sfx(Sfx.CANCEL)
                _state.update { it.copy(editingPouch = false) }
            }
            s.actionTarget != null -> {
                sfx(Sfx.CANCEL)
                _state.update { it.copy(actionTarget = null) }
                say(if (s.menu == null) greeting() else "Back to ${s.menu.name}.", greeting = s.menu == null)
            }
            s.menu != null -> {
                sfx(Sfx.CANCEL)
                _state.update { it.home() }
                say(greeting(), greeting = true)
            }
        }
    }

    private fun act(action: ItemAction, explicit: AppEntry?) {
        val s = _state.value
        val app = explicit ?: s.actionTarget ?: s.apps.firstOrNull { it.key == s.itemCursor } ?: return
        _state.update { it.copy(actionTarget = null) }
        when (action) {
            ItemAction.USE -> launch(app)
            ItemAction.EQUIP -> equip(app)
            ItemAction.REMOVE -> {
                sfx(Sfx.CANCEL)
                savePartyKeys(savedParty - app.key)
                say("${app.displayName} left the party.")
            }
            ItemAction.INFO -> {
                sfx(Sfx.BLIP)
                send(Effect.ShowInfo(app))
            }
            ItemAction.HIDE -> {
                sfx(Sfx.CANCEL)
                saveHidden(s.hidden + app.key)
                if (s.itemCursor == app.key && !s.showHidden) _state.update { it.copy(itemCursor = null) }
                say("${app.displayName} is stashed away. Hidden apps stay installed.")
            }
            ItemAction.UNHIDE -> {
                sfx(Sfx.SELECT)
                saveHidden(s.hidden - app.key)
                say("${app.displayName} is back in the bag.")
            }
            ItemAction.DROP -> {
                sfx(Sfx.CANCEL)
                say("Android will ask before ${app.displayName} is dropped for good.")
                send(Effect.Uninstall(app))
            }
        }
    }

    private fun savePartyKeys(keys: List<String>) {
        savedParty = keys
        viewModelScope.launch { store.saveParty(keys) }
    }

    private fun saveHidden(keys: Set<String>) {
        _state.update { it.copy(hidden = keys, showHidden = it.showHidden && keys.isNotEmpty()) }
        viewModelScope.launch { store.saveHidden(keys) }
    }

    private fun toggleShowHidden() {
        val s = _state.value
        val n = s.hiddenCount
        if (n == 0 && !s.showHidden) return
        sfx(Sfx.SELECT)
        val show = !s.showHidden
        _state.update { it.copy(showHidden = show, itemCursor = null) }
        say(if (show) "Showing $n hidden ${if (n == 1) "item" else "items"}. Pick one and SHOW to bring it back." else "Hidden items tucked away again.")
    }

    private fun openPouch(id: Int?) {
        sfx(Sfx.BLIP)
        _state.update { it.copy(openPouch = id, editingPouch = false, itemCursor = null) }
        val s = _state.value
        val n = s.filteredApps.size
        val what = if (n == 1) "1 item" else "$n items"
        val pouch = s.pouches.firstOrNull { it.id == id }
        say(
            when {
                pouch == null -> "Your bag holds $what."
                n == 0 -> "${pouch.displayName} is empty. Hold an item in the bag, then tap POUCH."
                else -> "${pouch.displayName} holds $what."
            },
        )
    }

    private fun newPouch(app: AppEntry?) {
        sfx(Sfx.CAST, haptic = true)
        val pouch = Pouch.next(_state.value.pouches, setOfNotNull(app?.key))
        savePouches(_state.value.pouches + pouch)
        if (app == null) {
            _state.update { it.copy(openPouch = pouch.id, editingPouch = true, itemCursor = null) }
            say("A new pouch! What will you call it?")
        } else {
            say("${app.displayName} went into ${pouch.displayName}, a new pouch. Name it in ITEMS.")
        }
    }

    private fun togglePouch(app: AppEntry, id: Int) {
        val pouch = _state.value.pouches.firstOrNull { it.id == id } ?: return
        val inside = app.key in pouch.keys
        sfx(if (inside) Sfx.CANCEL else Sfx.SELECT)
        savePouches(_state.value.pouches.map { if (it.id == id) it.copy(keys = if (inside) it.keys - app.key else it.keys + app.key) else it })
        say(if (inside) "${app.displayName} came out of ${pouch.displayName}." else "${app.displayName} went into ${pouch.displayName}.")
    }

    private fun savePouches(pouches: List<Pouch>) {
        _state.update { it.copy(pouches = pouches) }
        viewModelScope.launch { store.savePouches(pouches) }
    }

    private fun equip(app: AppEntry) {
        val party = _state.value.party
        if (party.any { it.key == app.key }) {
            sfx(Sfx.CANCEL)
            say("${app.displayName} is already in your party.")
            return
        }
        sfx(Sfx.CAST, haptic = true)
        val keys = party.map { it.key }.toMutableList()
        val replaced: AppEntry?
        if (keys.size < _state.value.settings.partySize) {
            keys += app.key
            replaced = null
        } else {
            val slot = _state.value.partyCursor.takeIf { it in keys.indices } ?: keys.lastIndex
            replaced = party[slot]
            keys[slot] = app.key
        }
        // Members past the party size stay saved, after the ones on screen.
        savePartyKeys(keys + savedParty.filter { it !in keys && it != replaced?.key })
        say(
            if (replaced == null) "${app.displayName} joined the party!"
            else "${app.displayName} joined the party! ${replaced.displayName} went back to the bag.",
        )
    }

    private fun cast(spell: Spell) {
        sfx(Sfx.CAST, haptic = true)
        if (spell == Spell.LIGHT) {
            val next = !_state.value.torchOn
            if (!torch.available || !torch.set(next)) {
                say("The spell fizzles. This phone has no flashlight to light.")
                return
            }
            say(if (next) "You cast LIGHT! The flashlight flickers on." else "The light fades. Flashlight off.")
            return
        }
        say("You cast ${spell.title}!")
        send(Effect.CastSpell(spell))
    }

    private fun tapQuest() {
        when (val q = _state.value.hud.quest) {
            QuestState.NeedsPermission -> {
                sfx(Sfx.SELECT)
                say("Allow calendar access so your next event shows up as a quest.")
                send(Effect.RequestPermission(Manifest.permission.READ_CALENDAR))
            }
            is QuestState.Next -> {
                sfx(Sfx.BOOT)
                send(Effect.OpenQuest(q.eventId))
            }
            QuestState.NoneToday -> {
                sfx(Sfx.BOOT)
                send(Effect.OpenQuest(null))
            }
        }
    }

    private fun tapGold() {
        val gold = _state.value.hud.gold
        sfx(Sfx.SELECT)
        if (gold == null) guideToNotificationAccess() else say(goldLine(gold))
    }

    private fun guideToNotificationAccess() {
        if (goldGuideShowing) {
            // A second tap: the player already knows the drill.
            openNotificationAccess()
        } else {
            sayPages(goldGuidePages(), then = ::openNotificationAccess)
            goldGuideShowing = true
        }
    }

    private fun tapBard() {
        val song = _state.value.hud.bard
        if (song == null) {
            sfx(Sfx.SELECT)
            if (notificationAccessEnabled(context)) say("The bard is silent. Play a song in any music app.") else guideToNotificationAccess()
            return
        }
        val player = _state.value.apps.firstOrNull { it.packageName == song.packageName }
        if (player != null) launch(player) else onNothingToHandle()
    }

    /** Listens for songs while it may and should. */
    private fun refreshBard() {
        if (_state.value.settings.bard && notificationAccessEnabled(context)) {
            if (bardJob?.isActive == true) return
            bardJob = viewModelScope.launch { bard.songs().collect { song -> _state.update { it.copy(hud = it.hud.copy(bard = song)) } } }
        } else {
            bardJob?.cancel()
            bardJob = null
            _state.update { it.copy(hud = it.hud.copy(bard = null)) }
        }
    }

    private fun tapSteps() {
        when (_state.value.hud.steps) {
            StepsState.NeedsPermission -> {
                sfx(Sfx.SELECT)
                say("Allow physical activity access so your steps become XP.")
                stepPermission?.let { send(Effect.RequestPermission(it)) }
            }
            StepsState.NoSensor -> {
                sfx(Sfx.CANCEL)
                say("This phone has no step counter, so XP stays still.")
            }
            is StepsState.Count -> {
                sfx(Sfx.BLIP)
                val s = _state.value
                val steps = (s.hud.steps as StepsState.Count).steps
                val left = (s.settings.stepGoal - steps).coerceAtLeast(0)
                val n = NumberFormat.getIntegerInstance()
                say(if (left == 0) "Daily goal reached! A fine adventure." else "${n.format(left)} steps to today's goal of ${n.format(s.settings.stepGoal)}.")
            }
        }
    }

    private fun tapHp() {
        sfx(Sfx.SELECT)
        val hud = _state.value.hud
        val hp = hud.batteryPercent
        say(
            when {
                hp == null -> "Your HP is a mystery. Opening the battery page."
                hud.charging -> "HP $hp% and resting at the inn. Opening the battery page."
                hp < 20 -> "HP $hp%! Find a charger soon. Opening the battery page."
                else -> "HP $hp%. Opening the battery page."
            },
        )
        send(Effect.OpenBattery)
    }

    private fun setDoubleTapLock(on: Boolean) {
        if (on && !LockService.supported) {
            sfx(Sfx.CANCEL)
            say("This phone's Android is too old to lock from here.")
            return
        }
        changeSettings(if (on) "Double tap the sky to lock the phone." else "Double tap does nothing now.") { it.copy(doubleTapLock = on) }
        if (on && !LockService.enabled(context)) sayPages(lockGuidePages(), then = ::openAccessibilitySettings)
    }

    private fun doubleTapHome() {
        val s = _state.value
        if (!s.settings.doubleTapLock || s.menu != null || s.actionTarget != null) return
        if (!LockService.enabled(context)) {
            sfx(Sfx.SELECT)
            sayPages(lockGuidePages(), then = ::openAccessibilitySettings)
            return
        }
        sfx(Sfx.CANCEL)
        send(Effect.LockScreen)
    }

    /** Kept to about 58 characters a page, like the GOLD guide. */
    private fun lockGuidePages(): List<String> = buildList {
        add("Locking needs Pocket Quest's switch in Accessibility.")
        add("It only locks the phone. Nothing on screen is read.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add("Switch greyed out? Android locks it for apps from a file.")
            add("Fix: App info > three dots > Allow restricted settings.")
        }
        add("Look under Downloaded or Installed apps.")
        add("Tap this box to open the settings.")
    }

    private fun openAccessibilitySettings() {
        sfx(Sfx.SELECT)
        say(greeting(), greeting = true)
        send(Effect.OpenAccessibilitySettings)
    }

    private fun useSkill(skill: AppShortcut) {
        val app = _state.value.apps.firstOrNull { it.key == skill.appKey }
        if (app == null) {
            onSkillFailed(skill)
            return
        }
        launch(app, skill)
    }

    /** Opens [app], or one of its shortcuts when [skill] is given, after the screen wipe. */
    private fun launch(app: AppEntry, skill: AppShortcut? = null) {
        if (_state.value.launching != null) return
        armedSlot = -1
        sfx(Sfx.BOOT, haptic = true)
        _state.update { it.home().copy(launching = app) }
        say(if (skill == null) "You used ${app.displayName}. Welcome back, hero." else "${app.displayName} used ${skill.label}!")
        val logText = if (skill == null) "Used ${app.displayName}" else "${app.displayName}: ${skill.label}"
        viewModelScope.launch {
            store.recordLaunch(app.key, LogEntry(timeNow(), app.key, logText))
        }
        viewModelScope.launch {
            // With less motion there is no wipe to wait for.
            if (!_state.value.reduceMotion) delay(WIPE_MILLIS)
            send(if (skill == null) Effect.Launch(app) else Effect.LaunchSkill(skill, app))
            delay(1_500)
            _state.update { if (it.launching?.key == app.key) it.copy(launching = null) else it }
        }
    }

    // ---- Skills (app shortcuts) -------------------------------------------------------------

    /** Reads the party's app shortcuts again. Done when MAGIC opens, so they are never stale. */
    private fun refreshSkills() {
        skillsJob?.cancel()
        val party = _state.value.party
        skillsJob = viewModelScope.launch {
            val skills = withContext(Dispatchers.IO) {
                if (!apps.canReadShortcuts()) {
                    Skills.NotHome
                } else {
                    Skills.Known(party.associate { it.key to apps.shortcuts(it) }.filterValues { it.isNotEmpty() })
                }
            }
            _state.update { it.copy(skills = skills) }
        }
    }

    // ---- PORTAL (widgets) ---------------------------------------------------------------------

    private fun openPortal() {
        if (_state.value.portalOpen || _state.value.launching != null) return
        armedSlot = -1
        sfx(Sfx.WARP, haptic = true)
        _state.update { it.home().copy(portalOpen = true, portalInstant = false) }
        say("Beyond the portal lies a world of many colors.")
    }

    private fun closePortal() {
        if (!_state.value.portalOpen) return
        sfx(Sfx.UNWARP, haptic = true)
        _state.update { it.copy(portalOpen = false, portalInstant = false, pickingWidget = false, heldWidget = null) }
        say(greeting(), greeting = true)
    }

    private fun pickWidget() {
        _state.update { it.copy(pickingWidget = true, heldWidget = null) }
        // Read again each time: apps come and go. The last list stays up meanwhile.
        viewModelScope.launch {
            val choices = withContext(Dispatchers.IO) { widgetHost.choices() }
            _state.update { it.copy(widgetChoices = choices) }
        }
    }

    private fun addWidget(choice: WidgetChoice) {
        // An earlier request Android never answered.
        askedWidget?.let { (id, _) -> widgetHost.delete(id) }
        askedWidget = null
        val id = widgetHost.allocate()
        if (widgetHost.bind(id, choice)) {
            placeWidget(id, choice)
        } else {
            askedWidget = id to choice
            send(Effect.AskForWidget(id, choice))
        }
    }

    /** The player answered Android's "allow widgets" prompt. */
    fun onWidgetAnswer(allowed: Boolean) {
        val (id, choice) = askedWidget ?: return
        askedWidget = null
        if (allowed) placeWidget(id, choice) else widgetHost.delete(id)
    }

    /** Saved before its setup screen opens, so nothing is lost if Android ends the app meanwhile. */
    private fun placeWidget(id: Int, choice: WidgetChoice) {
        saveWidgets(_state.value.widgets + PlacedWidget(id, choice.provider, choice.label, choice.spanX, choice.spanY))
        _state.update { it.copy(pickingWidget = false) }
        if (widgetHost.needsSetup(id)) {
            settingUpWidget = id
            send(Effect.SetUpWidget(id))
        }
    }

    /** A setup screen closed. Leaving a new widget's without finishing takes the widget away again. */
    fun onWidgetSetUp(done: Boolean) {
        val id = settingUpWidget ?: return
        settingUpWidget = null
        if (!done) removeWidget(id)
    }

    private fun removeWidget(id: Int) {
        widgetHost.delete(id)
        _state.update { it.copy(heldWidget = null) }
        saveWidgets(_state.value.widgets.filter { it.id != id })
    }

    private fun saveWidgets(widgets: List<PlacedWidget>) {
        _state.update { it.copy(widgets = widgets) }
        viewModelScope.launch { store.saveWidgets(widgets) }
    }

    /**
     * Once per start: drops saved widgets Android doesn't know (settings restored onto a new
     * phone) and tells Android to forget the ones that were never saved.
     */
    private suspend fun checkWidgets(saved: List<PlacedWidget>): List<PlacedWidget> {
        widgetsChecked = true
        val known = widgetHost.ids()
        val kept = saved.filter { it.id in known }
        (known - kept.map { it.id }.toSet()).filter { it != askedWidget?.first }.forEach(widgetHost::delete)
        if (kept.size != saved.size) store.saveWidgets(kept)
        return kept
    }

    // ---- HUD ------------------------------------------------------------------------------

    private fun startSteps() {
        val steps = when {
            !hasStepSensor(context) -> StepsState.NoSensor
            stepPermission != null && !hasPermission(context, stepPermission) -> StepsState.NeedsPermission
            else -> null
        }
        if (steps != null) {
            stepsJob?.cancel()
            stepsJob = null
            _state.update { it.copy(hud = it.hud.copy(steps = steps)) }
            return
        }
        if (stepsJob?.isActive == true) return
        stepsJob = viewModelScope.launch {
            stepTotalFlow(context).collect { total ->
                val today = store.stepsToday(total, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
                _state.update { it.copy(hud = it.hud.copy(steps = StepsState.Count(today))) }
            }
        }
    }

    private suspend fun refreshQuest() {
        val quest = withContext(Dispatchers.IO) { readNextQuest(context) }
        _state.update { it.copy(hud = it.hud.copy(quest = quest)) }
    }

    // ---- Helpers --------------------------------------------------------------------------

    private fun changeSettings(message: String, transform: (Settings) -> Settings) {
        val next = transform(_state.value.settings)
        _state.update { it.copy(settings = next) }
        viewModelScope.launch { store.update(transform) }
        if (next.sound) sfx(Sfx.SELECT, settings = next)
        say(message)
    }

    private fun say(text: String, greeting: Boolean = false) {
        showingGreeting = greeting
        pages = emptyList()
        afterPages = null
        goldGuideShowing = false
        _state.update { it.copy(message = text, dialogueContinues = false) }
    }

    private fun sayPages(list: List<String>, then: (() -> Unit)?) {
        showingGreeting = false
        goldGuideShowing = false
        pages = list
        page = 0
        afterPages = then
        showPage()
    }

    private fun showPage() {
        _state.update { it.copy(message = pages[page], dialogueContinues = page < pages.lastIndex || afterPages != null) }
    }

    private fun advanceDialogue() {
        if (pages.isEmpty()) return
        if (page < pages.lastIndex) {
            sfx(Sfx.BLIP)
            page++
            showPage()
            return
        }
        afterPages?.invoke()
    }

    /** Kept to about 70 characters a page so each fits the dialogue box on small screens. */
    private fun goldGuidePages(): List<String> = buildList {
        add("Notification access lets GOLD count and BARD hear songs.")
        add("Only counts and the song title are used. None is kept.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ locks notification access for apps installed from a downloaded file.
            add("Switch greyed out? Android locks it for apps from a file.")
            add("Fix: App info > three dots > Allow restricted settings.")
        }
        add("Tap this box to open the settings.")
    }

    private fun openNotificationAccess() {
        sfx(Sfx.SELECT)
        say(greeting(), greeting = true)
        send(Effect.OpenNotificationAccess)
    }

    private fun greeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val part = when {
            hour < 5 -> "Up late"
            hour < 12 -> "Good morning"
            hour < 18 -> "Good afternoon"
            else -> "Good evening"
        }
        val gold = _state.value.hud.gold
        return if (gold == null) "$part, hero! Tap a party member twice to set out." else "$part, hero! ${goldLine(gold)}"
    }

    private fun goldLine(gold: Int) = when (gold) {
        0 -> "No letters await. A quiet day."
        1 -> "1 letter awaits you."
        else -> "$gold letters await you."
    }

    private fun onOff(on: Boolean) = if (on) "on" else "off"

    private fun timeNow(): String =
        SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date())

    private fun sfx(sfx: Sfx, haptic: Boolean = false, settings: Settings = _state.value.settings) {
        if (settings.sound) synth.play(sfx)
        if (haptic && settings.haptics) buzz()
    }

    private fun buzz() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            v.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun send(effect: Effect) {
        _effects.trySend(effect)
    }

    override fun onCleared() {
        synth.release()
        torch.release()
    }

    private companion object { const val WIPE_MILLIS = 420L }
}
