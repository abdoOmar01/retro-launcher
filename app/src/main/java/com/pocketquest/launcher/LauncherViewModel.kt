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
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Skills
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.Spell
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.pixel.IconRepository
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
    private val store = SettingsStore(application)
    private val synth = ChipSynth()
    private val torch = Torch(application)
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
    private var stepsJob: Job? = null
    private var skillsJob: Job? = null

    init {
        val installed = apps.changes().map { apps.load() }.flowOn(Dispatchers.IO)
        viewModelScope.launch {
            combine(installed, store.snapshots) { list, snap -> list to snap }.collect { (raw, snap) ->
                val list = raw.map { it.copy(launches = snap.launches[it.key] ?: 0) }
                val byKey = list.associateBy { it.key }
                val partyKeys = snap.party ?: withContext(Dispatchers.IO) { apps.defaultParty(list) }.also { store.saveParty(it) }
                savedParty = partyKeys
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
                    )
                }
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
        if (notificationAccessEnabled(context)) {
            if (GoldCounter.count.value == null) {
                NotificationListenerService.requestRebind(ComponentName(context, GoldListenerService::class.java))
            }
        } else {
            GoldCounter.count.value = null
            GoldCounter.byApp.value = emptyMap()
        }
    }

    /** The home button was pressed while the launcher was already showing. */
    fun onHome() {
        armedSlot = -1
        _state.update { it.copy(menu = null, actionTarget = null, itemCursor = null, query = "", showHidden = false) }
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
                _state.update { it.copy(actionTarget = event.app, partyCursor = if (slot >= 0) slot else it.partyCursor) }
                say("What will you do with ${event.app.displayName}?")
            }
            is UiEvent.OpenMenu -> openMenu(event.menu)
            UiEvent.Back -> back()
            is UiEvent.Act -> act(event.action, event.app)
            is UiEvent.Query -> _state.update { it.copy(query = event.text, itemCursor = null) }
            UiEvent.ToggleShowHidden -> toggleShowHidden()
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
        _state.update { it.copy(menu = menu, itemCursor = null, query = "", actionTarget = null, showHidden = false) }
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
            s.actionTarget != null -> {
                sfx(Sfx.CANCEL)
                _state.update { it.copy(actionTarget = null) }
                say(if (s.menu == null) greeting() else "Back to ${s.menu.name}.", greeting = s.menu == null)
            }
            s.menu != null -> {
                sfx(Sfx.CANCEL)
                _state.update { it.copy(menu = null, itemCursor = null, query = "", showHidden = false) }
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
        if (gold == null) {
            if (goldGuideShowing) {
                // Second tap on GOLD: the player already knows the drill.
                openNotificationAccess()
            } else {
                sayPages(goldGuidePages(), then = ::openNotificationAccess)
                goldGuideShowing = true
            }
        } else {
            say(goldLine(gold))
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
        _state.update { it.copy(launching = app, menu = null, actionTarget = null, itemCursor = null, query = "") }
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
        add("Turn on notification access so GOLD can count them.")
        add("Only the count is used. Nothing is read or kept.")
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
