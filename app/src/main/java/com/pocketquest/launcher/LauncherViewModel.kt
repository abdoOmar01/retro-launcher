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
import com.pocketquest.launcher.hud.WeatherKeeper
import com.pocketquest.launcher.hud.WeatherSource
import com.pocketquest.launcher.hud.batteryFlow
import com.pocketquest.launcher.hud.hasPermission
import com.pocketquest.launcher.hud.hasStepSensor
import com.pocketquest.launcher.hud.installedFromPlay
import com.pocketquest.launcher.hud.notificationAccessEnabled
import com.pocketquest.launcher.hud.readNextQuest
import com.pocketquest.launcher.hud.stepPermission
import com.pocketquest.launcher.hud.stepTotalFlow
import com.pocketquest.launcher.hud.systemReducedMotion
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.AppShortcut
import com.pocketquest.launcher.model.Consent
import com.pocketquest.launcher.model.Effect
import com.pocketquest.launcher.model.Hijri
import com.pocketquest.launcher.model.Hud
import com.pocketquest.launcher.model.ItemAction
import com.pocketquest.launcher.model.Land
import com.pocketquest.launcher.model.Letter
import com.pocketquest.launcher.model.LogEntry
import com.pocketquest.launcher.model.Menu
import com.pocketquest.launcher.model.Motion
import com.pocketquest.launcher.model.PlacedWidget
import com.pocketquest.launcher.model.Pouch
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Reply
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Skills
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.Spell
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.model.WeatherReport
import com.pocketquest.launcher.model.WidgetChoice
import com.pocketquest.launcher.model.WidgetGrid
import com.pocketquest.launcher.pixel.IconRepository
import com.pocketquest.launcher.wallpaper.LivePlace
import com.pocketquest.launcher.wallpaper.LockPicture
import com.pocketquest.launcher.wallpaper.SkyWallpaperService
import com.pocketquest.launcher.widgets.WidgetHost
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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

    internal val weatherKeeper = WeatherKeeper(application, store)
    private var weatherJob: Job? = null

    /** Android's location prompt is up because the player turned WEATHER on. */
    private var askedForWeather = false

    /** Puts a picture on the lock screen, and where the live wallpaper is; tests bring their own. */
    internal var setLockPicture: suspend (Settings, Weather?) -> Boolean = LockPicture(application)::set
    internal var livePlace: () -> LivePlace = { SkyWallpaperService.place(application) }
    private var lockPictureJob: Job? = null

    /** Whether Google Play installed this app; tests say so themselves. */
    internal var fromPlay: () -> Boolean = { installedFromPlay(application) }
    private var liveGuideShowing = false

    /** Android's wallpaper preview is open: look at what came of it once the player is back. */
    private var previewedWallpaper = false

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
                        // The live wallpaper saves reports too.
                        weather = snap.weather.takeIf { snap.settings.weather },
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
        // Notifications are read only while LETTERS is open, however it was opened or closed.
        viewModelScope.launch {
            _state.map { it.menu == Menu.LETTERS }.distinctUntilChanged().collectLatest { open ->
                if (open) GoldListenerService.changes.collect { showLetters(withContext(Dispatchers.IO) { GoldListenerService.letters() }) }
            }
        }
        viewModelScope.launch { SkyWallpaperService.lastRun.collect { run -> _state.update { it.copy(liveRun = run) } } }
        viewModelScope.launch { SkyWallpaperService.lastPace.collect { pace -> _state.update { it.copy(livePace = pace) } } }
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
        refreshHomeApp()
        if (previewedWallpaper) {
            previewedWallpaper = false
            tellLivePlace()
        }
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
        if (askedForWeather) {
            askedForWeather = false
            if (hasPermission(context, WeatherSource.PERMISSION)) {
                refreshWeather()
            } else {
                changeSettings("No location, no weather. Android's App info can allow it.") { it.copy(weather = false) }
            }
        }
    }

    /** Keeps the weather fresh. Runs only while the launcher is on screen, so nothing is asked in the background. */
    suspend fun keepWeather() {
        state.first { !it.loading }
        weatherKeeper.keep()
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

    fun onLetterFailed() {
        sfx(Sfx.CANCEL)
        say("The letter crumbled. It may be gone, or leads nowhere.")
    }

    /** The answer was not sent: gives it back to the player while its letter is still there. */
    fun onReplyFailed(key: String, text: String) {
        sfx(Sfx.CANCEL)
        _state.update { s -> if (s.reply == null && s.letters.orEmpty().any { it.key == key }) s.copy(reply = Reply(key, text)) else s }
        say("The raven came back. Your reply was not sent.")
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
            UiEvent.Agree -> agree()
            UiEvent.Decline -> decline()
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
            is UiEvent.SetLand -> changeSettings(landLine(event.land)) { it.copy(land = event.land) }
            is UiEvent.SetSky -> changeSettings(
                if (event.sky == Sky.TIME) "The sky now follows the time of day." else "Eternal night it is.",
            ) { it.copy(sky = event.sky) }
            is UiEvent.SetWeather -> setWeather(event.on)
            UiEvent.UseLiveWallpaper -> useLiveWallpaper()
            UiEvent.UseLockPicture -> useLockPicture()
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
            is UiEvent.SetHijri -> changeSettings(
                if (event.on) "TIME now shows the Hijri date too." else "The Hijri date is put away.",
            ) { it.copy(hijri = event.on) }
            is UiEvent.SetHijriOffset -> {
                val days = Settings.clampHijriOffset(event.days)
                val today = Hijri.format(LocalDate.now(), days)
                changeSettings(if (today == null) "The Hijri calendar has no such day." else "Then today is $today.") { it.copy(hijriOffset = days) }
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
                val s = _state.value
                // Without notification access there is nothing to list, so Android's shade steps in.
                if (s.settings.letters && s.hud.gold != null) {
                    openMenu(Menu.LETTERS)
                } else {
                    sfx(Sfx.BLIP)
                    send(Effect.ExpandNotifications)
                }
            }
            UiEvent.OpenShade -> {
                sfx(Sfx.BLIP)
                send(Effect.ExpandNotifications)
            }
            is UiEvent.SetLetters -> changeSettings(
                when {
                    !event.on -> "Swipe down now opens Android's own shade."
                    _state.value.hud.gold == null -> "Swipe down opens LETTERS once GOLD is turned on."
                    else -> "Swipe down now opens LETTERS."
                },
            ) { it.copy(letters = event.on) }
            is UiEvent.TapLetter -> tapLetter(event.key)
            is UiEvent.HoldLetter -> unfoldLetter(event.key, haptic = true)
            is UiEvent.OpenLetter -> letter(event.key)?.let(::openLetter)
            is UiEvent.PressLetterAction -> {
                sfx(Sfx.SELECT)
                say("You chose ${event.action.title}.")
                send(Effect.PressLetterAction(event.key, event.action))
            }
            is UiEvent.DismissLetter -> letter(event.key)?.let { l ->
                dismissLetters(listOf(l), "The letter from ${letterSender(l)} is gone.")
            }
            UiEvent.DismissAllLetters -> {
                val going = _state.value.shownLetters.orEmpty().filter { !it.ongoing }
                if (going.isNotEmpty()) dismissLetters(going, if (going.size == 1) "1 letter cleared away." else "${going.size} letters cleared away.")
            }
            is UiEvent.StartReply -> letter(event.key)?.let { l ->
                sfx(Sfx.SELECT)
                _state.update { it.copy(letterCursor = l.key, reply = Reply(l.key)) }
                say("What will you answer?")
            }
            is UiEvent.EditReply -> _state.update { it.copy(reply = it.reply?.copy(draft = event.text)) }
            UiEvent.SendReply -> sendReply()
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
            UiEvent.OpenPrivacy -> {
                sfx(Sfx.SELECT)
                say("The privacy scroll opens in your browser.")
                send(Effect.OpenPrivacy)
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
        if (menu == Menu.CONFIG) refreshHomeApp()
        say(
            when (menu) {
                Menu.ITEMS -> "Your bag holds ${_state.value.bagApps.size} items. Tap one to inspect, tap again to use."
                Menu.MAGIC -> "Which spell will you cast? Your party has skills too."
                Menu.EQUIP -> "Change your gear: how your world looks, and what your home screen shows."
                Menu.STATUS -> "Your vital signs, read from the phone."
                Menu.CONFIG -> "Adjust how this world behaves: touch, sound, motion and goals."
                Menu.LETTERS -> lettersLine()
            },
        )
    }

    private fun back() {
        val s = _state.value
        when {
            s.consent != null -> decline()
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
            s.reply != null -> {
                sfx(Sfx.CANCEL)
                _state.update { it.copy(reply = null) }
                say("The reply was left unwritten.")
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

    // ---- Consent ----------------------------------------------------------------------------

    /** Says what the access is for, and waits for a yes before Android is asked for anything. */
    private fun ask(consent: Consent) {
        sfx(Sfx.SELECT)
        say("Read this first, hero. The choice is yours.")
        _state.update { it.copy(consent = consent) }
    }

    private fun agree() {
        val consent = _state.value.consent ?: return
        _state.update { it.copy(consent = null) }
        when (consent) {
            Consent.NOTIFICATIONS -> showNotificationGuide()
            Consent.LOCK -> {
                changeSettings("Double tap the sky to lock the phone.") { it.copy(doubleTapLock = true) }
                sayPages(lockGuidePages(), then = ::openAccessibilitySettings)
            }
            Consent.WEATHER -> startWeather()
            Consent.STEPS -> {
                sfx(Sfx.SELECT)
                say("Allow physical activity access so your steps become XP.")
                stepPermission?.let { send(Effect.RequestPermission(it)) }
            }
            Consent.CALENDAR -> {
                sfx(Sfx.SELECT)
                say("Allow calendar access so your next event shows up as a quest.")
                send(Effect.RequestPermission(Manifest.permission.READ_CALENDAR))
            }
        }
    }

    /** NOT NOW, or Back: nothing changes. */
    private fun decline() {
        if (_state.value.consent == null) return
        sfx(Sfx.CANCEL)
        _state.update { it.copy(consent = null) }
        say("As you wish. Nothing has changed.")
    }

    private fun tapQuest() {
        when (val q = _state.value.hud.quest) {
            QuestState.NeedsPermission -> ask(Consent.CALENDAR)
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
        if (_state.value.hud.gold != null) {
            openMenu(Menu.LETTERS)
        } else {
            guideToNotificationAccess()
        }
    }

    // ---- LETTERS (notifications) --------------------------------------------------------------

    private fun showLetters(letters: List<Letter>) {
        val s = _state.value
        if (s.menu != Menu.LETTERS) return
        val keys = letters.map { it.key }.toSet()
        val replyLost = s.reply != null && s.reply.key !in keys
        _state.update {
            it.copy(
                letters = letters,
                letterCursor = it.letterCursor?.takeIf { key -> key in keys },
                reply = it.reply?.takeIf { r -> r.key in keys },
            )
        }
        if (replyLost) say("That letter is gone, so your reply was not sent.")
    }

    private fun letter(key: String): Letter? = _state.value.letters?.firstOrNull { it.key == key }

    private fun letterSender(letter: Letter): String = (_state.value.appOf(letter)?.label ?: letter.appName).uppercase()

    private fun lettersLine(): String {
        val s = _state.value
        val gold = s.hud.gold ?: 0
        if (gold == 0) return goldLine(0)
        return goldLine(gold) + if (s.settings.singleTapLaunch) " Hold one to unfold it." else " Tap to unfold, again to open."
    }

    private fun tapLetter(key: String) {
        val s = _state.value
        val letter = letter(key) ?: return
        val unfolded = s.letterCursor == key
        when {
            letter.canOpen && (s.settings.singleTapLaunch || unfolded) -> openLetter(letter)
            unfolded -> {
                sfx(Sfx.CANCEL)
                _state.update { it.copy(letterCursor = null) }
            }
            else -> unfoldLetter(key)
        }
    }

    private fun unfoldLetter(key: String, haptic: Boolean = false) {
        val letter = letter(key) ?: return
        sfx(Sfx.BLIP, haptic = haptic)
        _state.update { it.copy(letterCursor = key) }
        say("A letter from ${letterSender(letter)}." + if (letter.canOpen && !_state.value.settings.singleTapLaunch) " Tap again to open it." else "")
    }

    /** Not a launch: reading a letter earns the app no level. */
    private fun openLetter(letter: Letter) {
        sfx(Sfx.BOOT, haptic = true)
        val sender = letterSender(letter)
        _state.update { it.home() }
        say("You followed the letter to $sender. Welcome back, hero.")
        send(Effect.OpenLetter(letter.key))
    }

    private fun dismissLetters(letters: List<Letter>, message: String) {
        val keys = letters.filter { !it.ongoing }.map { it.key }.toSet()
        if (keys.isEmpty() || !GoldListenerService.dismiss(keys)) {
            sfx(Sfx.CANCEL)
            say("This letter won't be moved.")
            return
        }
        sfx(Sfx.CANCEL)
        // Gone at once here; Android confirms a moment later.
        _state.update { s ->
            s.copy(
                letters = s.letters?.filter { it.key !in keys },
                letterCursor = s.letterCursor?.takeIf { it !in keys },
                reply = s.reply?.takeIf { it.key !in keys },
            )
        }
        say(message)
    }

    private fun sendReply() {
        val reply = _state.value.reply ?: return
        if (reply.draft.isBlank()) {
            sfx(Sfx.CANCEL)
            say("An empty scroll? Write something first.")
            return
        }
        sfx(Sfx.CAST, haptic = true)
        _state.update { it.copy(reply = null) }
        say("Your reply is on its way.")
        send(Effect.SendReply(reply.key, reply.draft.trim()))
    }

    // ---- BARD ---------------------------------------------------------------------------------

    private fun guideToNotificationAccess() {
        // A second tap, after AGREE: the player already knows the drill.
        if (goldGuideShowing) openNotificationAccess() else ask(Consent.NOTIFICATIONS)
    }

    private fun showNotificationGuide() {
        if (!mayBeLocked()) {
            openNotificationAccess()
            return
        }
        sfx(Sfx.SELECT)
        sayPages(UNLOCK_PAGES + OPEN_SETTINGS_PAGE, then = ::openNotificationAccess)
        goldGuideShowing = true
    }

    /** Android 13 and later grey out sensitive switches for apps installed from a downloaded file. */
    private fun mayBeLocked() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !fromPlay()

    private fun tapBard() {
        val song = _state.value.hud.bard
        if (song == null) {
            if (notificationAccessEnabled(context)) {
                sfx(Sfx.SELECT)
                say("The bard is silent. Play a song in any music app.")
            } else {
                guideToNotificationAccess()
            }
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
            StepsState.NeedsPermission -> ask(Consent.STEPS)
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
        if (on && !LockService.enabled(context)) {
            ask(Consent.LOCK)
            return
        }
        changeSettings(if (on) "Double tap the sky to lock the phone." else "Double tap does nothing now.") { it.copy(doubleTapLock = on) }
    }

    private fun doubleTapHome() {
        val s = _state.value
        if (!s.settings.doubleTapLock || s.menu != null || s.actionTarget != null) return
        if (!LockService.enabled(context)) {
            ask(Consent.LOCK)
            return
        }
        sfx(Sfx.CANCEL)
        send(Effect.LockScreen)
    }

    /** Kept to about 58 characters a page, like the GOLD guide. */
    private fun lockGuidePages(): List<String> = buildList {
        add("Locking needs Pocket Quest's switch in Accessibility.")
        add("Look under Downloaded or Installed apps.")
        if (mayBeLocked()) addAll(UNLOCK_PAGES)
        add(OPEN_SETTINGS_PAGE)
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

    private fun refreshHomeApp() {
        viewModelScope.launch {
            val home = withContext(Dispatchers.IO) { apps.canReadShortcuts() }
            _state.update { it.copy(isHomeApp = home) }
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

    // ---- Scenery ----------------------------------------------------------------------------

    private fun landLine(land: Land) = when (land) {
        Land.PEAKS -> "You make camp below the peaks."
        Land.SEA -> "You hear waves. A sail passes in the distance."
        Land.DESERT -> "Sand, wherever you look. Bring water."
        Land.FOREST -> "You walk among the pines."
        Land.TOWN -> "You reach a town. The inn has a free bed."
    }

    // ---- Lock screen -----------------------------------------------------------------------

    private fun useLiveWallpaper() {
        if (liveGuideShowing) {
            // A second tap: the player already knows the drill.
            openLiveWallpaper()
            return
        }
        sfx(Sfx.SELECT)
        sayPages(
            listOf(
                "Android shows a preview next. Tap Set wallpaper there.",
                "If it asks where, pick the lock screen.",
                "Tap this box to open the preview.",
            ),
            then = ::openLiveWallpaper,
        )
        liveGuideShowing = true
    }

    private fun openLiveWallpaper() {
        sfx(Sfx.SELECT)
        say("Does it look good on the lock screen?")
        previewedWallpaper = true
        send(Effect.OpenLiveWallpaper)
    }

    /** No app on this phone shows live wallpapers. */
    fun onNoLiveWallpaper() {
        previewedWallpaper = false
        sfx(Sfx.CANCEL)
        say("This phone has no live wallpapers. Try STILL.")
    }

    private fun tellLivePlace() {
        viewModelScope.launch {
            // Android needs a moment to put it up.
            delay(LIVE_SETTLE_MILLIS)
            val place = withContext(Dispatchers.IO) { runCatching(livePlace).getOrDefault(LivePlace.NOWHERE) }
            // Only while the player is still where they asked for it.
            if (_state.value.menu != Menu.EQUIP) return@launch
            when (place) {
                LivePlace.LOCK_SCREEN -> say("Your land lives on the lock screen now.")
                LivePlace.HOME_ONLY -> say("It is behind PORTAL, not on the lock screen. Try STILL.")
                LivePlace.NOWHERE -> say("The lock screen stays as it was.")
            }
        }
    }

    private fun useLockPicture() {
        if (lockPictureJob?.isActive == true) return
        sfx(Sfx.SELECT)
        say("Painting your land...")
        lockPictureJob = viewModelScope.launch {
            val s = _state.value
            val done = setLockPicture(s.settings, s.weather)
            if (_state.value.menu != Menu.EQUIP) return@launch
            say(if (done) "On your lock screen now. Tap STILL again to repaint it." else "This phone won't let me paint its lock screen.")
        }
    }

    // ---- Weather ----------------------------------------------------------------------------

    private fun setWeather(on: Boolean) {
        if (!on) {
            weatherJob?.cancel()
            askedForWeather = false
            changeSettings("The sky is clear again. Nothing goes online.") { it.copy(weather = false) }
            _state.update { it.copy(weather = null) }
            return
        }
        ask(Consent.WEATHER)
    }

    private fun startWeather() {
        changeSettings("You look up at the sky...") { it.copy(weather = true) }
        if (hasPermission(context, WeatherSource.PERMISSION)) {
            refreshWeather()
        } else {
            askedForWeather = true
            say("Allow approximate location, so the sky can match yours.")
            send(Effect.RequestPermission(WeatherSource.PERMISSION))
        }
    }

    /** Asks for the weather now, and the guide says how it went. */
    private fun refreshWeather() {
        weatherJob?.cancel()
        weatherJob = viewModelScope.launch {
            val report = weatherKeeper.refresh()
            // Turned off meanwhile.
            if (!_state.value.settings.weather) return@launch
            if (report is WeatherReport.Known) _state.update { it.copy(weather = report.weather) }
            // Only while the player is still where they turned it on.
            if (_state.value.menu == Menu.EQUIP) {
                say(
                    when (report) {
                        is WeatherReport.Known -> weatherLine(report.weather.kind)
                        WeatherReport.NoPlace -> "The phone doesn't know where it is. Is its location on?"
                        WeatherReport.NoAnswer -> "No word from the clouds. I'll try again later."
                    },
                )
            }
        }
    }

    private fun weatherLine(kind: WeatherKind) = when (kind) {
        WeatherKind.CLEAR -> "Clear skies over your land."
        WeatherKind.CLOUDY -> "Clouds drift over your land."
        WeatherKind.OVERCAST -> "Grey clouds cover your land."
        WeatherKind.FOG -> "Fog creeps through the valleys."
        WeatherKind.DRIZZLE -> "A light drizzle falls on your land."
        WeatherKind.RAIN -> "Rain falls on your land."
        WeatherKind.SNOW -> "Snow falls on your land."
        WeatherKind.STORM -> "A storm rages over your land!"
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
        liveGuideShowing = false
        _state.update { it.copy(message = text, dialogueContinues = false) }
    }

    private fun sayPages(list: List<String>, then: (() -> Unit)?) {
        showingGreeting = false
        goldGuideShowing = false
        liveGuideShowing = false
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

    private companion object {
        const val WIPE_MILLIS = 420L

        /** After Android's wallpaper preview, wait this long before looking what is up. */
        const val LIVE_SETTLE_MILLIS = 1_500L

        // Guide pages are kept to about 58 characters, so each fits the dialogue box on small screens.
        val UNLOCK_PAGES = listOf(
            "Switch greyed out? Android locks it for apps from a file.",
            "Fix: App info > three dots > Allow restricted settings.",
        )
        const val OPEN_SETTINGS_PAGE = "Tap this box to open the settings."
    }
}
