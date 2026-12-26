package com.pocketquest.launcher

import android.app.Application
import android.app.Notification
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Looper
import android.os.UserHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.pocketquest.launcher.data.SettingsStore
import com.pocketquest.launcher.hud.GoldListenerService
import com.pocketquest.launcher.hud.PhoneNotifications
import com.pocketquest.launcher.hud.WeatherSource
import com.pocketquest.launcher.model.AppEntry
import com.pocketquest.launcher.model.AppShortcut
import com.pocketquest.launcher.model.Bard
import com.pocketquest.launcher.model.Consent
import com.pocketquest.launcher.model.Effect
import com.pocketquest.launcher.model.Hijri
import com.pocketquest.launcher.model.ItemAction
import com.pocketquest.launcher.model.Land
import com.pocketquest.launcher.model.Menu
import com.pocketquest.launcher.model.Motion
import com.pocketquest.launcher.model.PlacedWidget
import com.pocketquest.launcher.model.Pouch
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Reply
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Skills
import com.pocketquest.launcher.model.Spell
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.model.WeatherReport
import com.pocketquest.launcher.model.WidgetChoice
import com.pocketquest.launcher.model.WindowPalette
import com.pocketquest.launcher.wallpaper.LivePlace
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAppWidgetHost
import org.robolectric.shadows.ShadowAppWidgetManager
import org.robolectric.shadows.ShadowLauncherApps
import org.robolectric.shadows.ShadowMediaController
import org.robolectric.shadows.ShadowMediaSessionManager

/** Robolectric's widget manager lacks the per-profile call that ties an id to a widget. */
@Implements(AppWidgetManager::class)
class ProfileWidgetManager : ShadowAppWidgetManager() {
    @Implementation
    @Suppress("unused", "UNUSED_PARAMETER")
    fun bindAppWidgetIdIfAllowed(id: Int, profile: UserHandle, provider: ComponentName, options: Bundle?): Boolean =
        bindAppWidgetIdIfAllowed(id, provider, options)
}

/** Keeps the phone's widget ids in one place, as Android does; Robolectric doesn't track them. */
@Implements(AppWidgetHost::class)
class PhoneWidgetHost : ShadowAppWidgetHost() {
    @Implementation
    public override fun allocateAppWidgetId(): Int = (++last).also { ids += it }

    @Implementation
    fun deleteAppWidgetId(id: Int) { ids -= id }

    @Implementation
    @Suppress("unused")
    fun getAppWidgetIds(): IntArray = ids.toIntArray()

    companion object {
        private var last = 0
        val ids = mutableSetOf<Int>()
    }
}

/** Drives the real ViewModel (real DataStore, Robolectric's Android services). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ProfileWidgetManager::class, PhoneWidgetHost::class, PhoneNotifications::class])
class LauncherViewModelTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main)

    /** Holds this test's ViewModels so [tearDown] can clear them, as Android would. */
    private val owner = ViewModelStore()
    private var made = 0

    // Not the factory's getInstance(): that keeps the first test's application for all later ones.
    private fun newVm(): LauncherViewModel =
        ViewModelProvider(owner, ViewModelProvider.AndroidViewModelFactory(app))["vm${made++}", LauncherViewModel::class.java]

    /** Runs the main looper until [check] holds, letting DataStore's background work land. */
    private fun LauncherViewModel.waitFor(what: String, check: (UiState) -> Boolean): UiState {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (check(state.value)) return state.value
            Thread.sleep(10)
        }
        throw AssertionError("Timed out waiting for $what; state was ${state.value}")
    }

    /**
     * Lets every save land before the test ends. DataStore runs a save's edit on the caller's
     * thread (the main thread here), and Robolectric drops whatever is still queued on the main
     * thread when a test ends. A save waiting for it would never finish, and the DataStore,
     * one for the whole test run, would hold every later test's saves behind it.
     */
    @After fun tearDown() {
        scope.cancel()
        mailbox?.onListenerDisconnected()
        PhoneWidgetHost.ids.clear()
        finishSaves()
        // Stop this test's ViewModels so they don't keep working during later tests.
        owner.clear()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun finishSaves() {
        // DataStore saves in order, so once this background save lands, every earlier one has.
        val last = CoroutineScope(Dispatchers.IO).launch { SettingsStore(app).update { it } }
        val deadline = System.nanoTime() + 10_000_000_000L
        while (!last.isCompleted) {
            check(System.nanoTime() < deadline) { "Saves were still pending after 10 seconds" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    @Test fun `starts loaded, greets the player and asks before using sensors`() {
        val vm = newVm()
        val s = vm.waitFor("loading") { !it.loading }
        assertTrue(s.message, s.message.contains("hero"))
        assertEquals(QuestState.NeedsPermission, s.hud.quest)
        assertTrue(s.hud.steps is StepsState.NeedsPermission || s.hud.steps is StepsState.NoSensor)
        assertNull(s.hud.gold)
    }

    @Test fun `commands open menus and back closes them`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.OpenMenu(Menu.MAGIC))
        assertEquals(Menu.MAGIC, vm.state.value.menu)
        assertEquals("Which spell will you cast? Your party has skills too.", vm.state.value.message)
        vm.onEvent(UiEvent.Back)
        assertNull(vm.state.value.menu)
        vm.onEvent(UiEvent.Back) // nothing left to close: stays on the home screen
        assertNull(vm.state.value.menu)
    }

    @Test fun `MAGIC asks to be the home app before it can show skills`() {
        Shadow.extract<ShadowLauncherApps>(app.getSystemService(LauncherApps::class.java)).setHasShortcutHostPermission(false)
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.OpenMenu(Menu.MAGIC))
        vm.waitFor("skills") { it.skills == Skills.NotHome }
    }

    @Test fun `CONFIG knows whether this is the home app, also after coming back from Android's picker`() {
        val launcherApps = Shadow.extract<ShadowLauncherApps>(app.getSystemService(LauncherApps::class.java))
        launcherApps.setHasShortcutHostPermission(false)
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        assertNull(vm.state.value.isHomeApp)
        vm.onEvent(UiEvent.OpenMenu(Menu.CONFIG))
        vm.waitFor("not the home app") { it.isHomeApp == false }
        launcherApps.setHasShortcutHostPermission(true)
        vm.onResume()
        vm.waitFor("the home app") { it.isHomeApp == true }
    }

    @Test fun `MAGIC reads the party's skills once it is the home app`() {
        Shadow.extract<ShadowLauncherApps>(app.getSystemService(LauncherApps::class.java)).setHasShortcutHostPermission(true)
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.OpenMenu(Menu.MAGIC))
        // Robolectric's phone has no apps, so the party knows no skills.
        vm.waitFor("skills") { it.skills == Skills.Known(emptyMap()) }
    }

    @Test fun `a skill whose app is gone fizzles instead of launching`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.UseSkill(AppShortcut("gone/x#0", "gone", "gone", "x", 0, "Teleport")))
        assertTrue(vm.state.value.message, vm.state.value.message.contains("fizzled"))
        assertNull(vm.state.value.launching)
    }

    @Test fun `light fizzles honestly on a phone without a flashlight`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.Cast(Spell.LIGHT))
        assertTrue(vm.state.value.message, vm.state.value.message.contains("no flashlight"))
        assertFalse(vm.state.value.torchOn)
    }

    @Test fun `other spells and permission taps become Activity effects`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.Cast(Spell.SNAP))
        vm.onEvent(UiEvent.TapQuest)
        vm.onEvent(UiEvent.Agree)
        vm.onEvent(UiEvent.TapGold)
        vm.onEvent(UiEvent.Agree)
        vm.onEvent(UiEvent.TapGold) // a second tap skips the guide's explanation
        vm.onEvent(UiEvent.SetAsHome)
        vm.onEvent(UiEvent.OpenPrivacy)
        vm.waitFor("effects") { effects.size == 5 }
        assertEquals(Effect.CastSpell(Spell.SNAP), effects[0])
        assertEquals(Effect.RequestPermission(android.Manifest.permission.READ_CALENDAR), effects[1])
        assertEquals(Effect.OpenNotificationAccess, effects[2])
        assertEquals(Effect.OpenHomeSettings, effects[3])
        assertEquals(Effect.OpenPrivacy, effects[4])
    }

    // ---- Consent ----

    /** Each access, and how the player comes to it. */
    private val ways = mapOf(
        Consent.NOTIFICATIONS to listOf(UiEvent.TapGold, UiEvent.TapBard),
        Consent.LOCK to listOf(UiEvent.SetDoubleTapLock(true)),
        Consent.WEATHER to listOf(UiEvent.SetWeather(true)),
        Consent.CALENDAR to listOf(UiEvent.TapQuest),
    )

    @Test fun `nothing is asked of Android before AGREE, and any other way out changes nothing`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        val settings = vm.state.value.settings
        for ((consent, taps) in ways) for (tap in taps) {
            for (out in listOf<LauncherViewModel.() -> Unit>({ onEvent(UiEvent.Decline) }, { onEvent(UiEvent.Back) }, { onHome() })) {
                vm.onEvent(tap)
                assertEquals(consent, vm.state.value.consent)
                vm.out()
                assertNull(vm.state.value.consent)
                // Too late for a yes.
                vm.onEvent(UiEvent.Agree)
                vm.onEvent(UiEvent.AdvanceDialogue)
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals("$tap", emptyList<Effect>(), effects)
                assertEquals("$tap", settings, vm.state.value.settings)
            }
        }
    }

    @Test fun `Back answers the question first, and leaves the menu open`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.OpenMenu(Menu.EQUIP))
        vm.onEvent(UiEvent.SetWeather(true))
        vm.onEvent(UiEvent.Back)
        assertNull(vm.state.value.consent)
        assertEquals(Menu.EQUIP, vm.state.value.menu)
    }

    @Test fun `XP asks for a yes before Android's prompt`() {
        shadowOf(app.getSystemService(android.hardware.SensorManager::class.java))
            .addSensor(org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_STEP_COUNTER))
        val vm = newVm()
        vm.waitFor("the sensor") { !it.loading && it.hud.steps == StepsState.NeedsPermission }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.TapSteps)
        assertEquals(Consent.STEPS, vm.state.value.consent)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(effects.isEmpty())
        vm.onEvent(UiEvent.Agree)
        vm.waitFor("the prompt") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.RequestPermission(android.Manifest.permission.ACTIVITY_RECOGNITION)), effects)
    }

    @Test fun `from Google Play there is nothing to unlock`() {
        val vm = newVm().apply { fromPlay = { true } }
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.TapGold)
        vm.onEvent(UiEvent.Agree)
        vm.waitFor("settings opened") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.OpenNotificationAccess), effects)
        vm.onEvent(UiEvent.SetDoubleTapLock(true))
        vm.onEvent(UiEvent.Agree)
        val seen = readGuide(vm)
        assertTrue("$seen", seen.none { it.contains("restricted") || it.contains("file") })
    }

    @Test fun `it knows whether Google Play installed it`() {
        assertFalse(com.pocketquest.launcher.hud.installedFromPlay(app))
        shadowOf(app.packageManager).setInstallSourceInfo(app.packageName, "com.android.vending", "com.android.vending")
        assertTrue(com.pocketquest.launcher.hud.installedFromPlay(app))
    }

    /** Turns the guide's pages up to the last one, which opens the settings when tapped. */
    private fun readGuide(vm: LauncherViewModel): List<String> {
        val seen = mutableListOf(vm.state.value.message)
        while (seen.last() != "Tap this box to open the settings.") {
            assertTrue(vm.state.value.dialogueContinues)
            vm.onEvent(UiEvent.AdvanceDialogue)
            seen += vm.state.value.message
            assertTrue("guide never ended: $seen", seen.size < 10)
        }
        return seen
    }

    // ---- Weather ----

    private val rain = Weather(WeatherKind.RAIN, 10, 480, 960, fetchedAt = System.currentTimeMillis())

    /** A loaded ViewModel with EQUIP open, a counted fake weather service and the effects it sends. */
    private fun weatherVm(report: WeatherReport, asks: MutableList<Unit>, effects: MutableList<Effect>) = newVm().also { vm ->
        vm.weatherKeeper.read = { asks += Unit; report }
        vm.waitFor("loading") { !it.loading }
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.OpenMenu(Menu.EQUIP))
    }

    @Test fun `WEATHER asks for location, then shows the weather, and off forgets it`() {
        val asks = mutableListOf<Unit>()
        val effects = mutableListOf<Effect>()
        val vm = weatherVm(WeatherReport.Known(rain), asks, effects)
        assertFalse(vm.state.value.settings.weather)

        vm.onEvent(UiEvent.SetWeather(true))
        vm.onEvent(UiEvent.Agree)
        vm.waitFor("the permission prompt") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.RequestPermission(WeatherSource.PERMISSION)), effects)
        assertEquals(0, asks.size)

        shadowOf(app).grantPermissions(WeatherSource.PERMISSION)
        vm.onPermissionResult()
        vm.waitFor("the weather") { it.weather == rain && it.message == "Rain falls on your land." }
        finishSaves()
        // A new start shows it at once.
        val again = newVm().apply { weatherKeeper.read = { WeatherReport.NoAnswer } }
        assertEquals(rain, again.waitFor("loading") { !it.loading }.weather)

        vm.onEvent(UiEvent.SetWeather(false))
        assertNull(vm.state.value.weather)
        finishSaves()
        val off = newVm().waitFor("loading") { !it.loading }
        assertFalse(off.settings.weather)
        assertNull(off.weather)
    }

    @Test fun `WEATHER turns itself off again without location`() {
        val asks = mutableListOf<Unit>()
        val vm = weatherVm(WeatherReport.Known(rain), asks, mutableListOf())
        vm.onEvent(UiEvent.SetWeather(true))
        vm.onEvent(UiEvent.Agree)
        vm.onPermissionResult()
        assertFalse(vm.state.value.settings.weather)
        assertTrue(vm.state.value.message, vm.state.value.message.startsWith("No location, no weather."))
        assertEquals(0, asks.size)
    }

    @Test fun `the weather is only asked for while it is on`() {
        shadowOf(app).grantPermissions(WeatherSource.PERMISSION)
        val asks = mutableListOf<Unit>()
        val vm = weatherVm(WeatherReport.NoAnswer, asks, mutableListOf())
        scope.launch { vm.keepWeather() }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(10))
        assertEquals(0, asks.size)

        vm.onEvent(UiEvent.SetWeather(true))
        vm.onEvent(UiEvent.Agree)
        vm.waitFor("the answer") { it.message.startsWith("No word from the clouds.") }
        assertEquals(1, asks.size)
        assertTrue(vm.state.value.settings.weather)
        vm.onEvent(UiEvent.SetWeather(false))
        finishSaves()
    }

    @Test fun `a report saved by the live wallpaper shows on the home screen`() {
        val vm = weatherVm(WeatherReport.NoAnswer, mutableListOf(), mutableListOf())
        shadowOf(app).grantPermissions(WeatherSource.PERMISSION)
        vm.onEvent(UiEvent.SetWeather(true))
        vm.onEvent(UiEvent.Agree)
        vm.waitFor("the answer") { it.message.startsWith("No word from the clouds.") }
        kotlinx.coroutines.runBlocking { SettingsStore(app).saveWeather(rain, null) }
        vm.waitFor("the wallpaper's report") { it.weather == rain }
        vm.onEvent(UiEvent.SetWeather(false))
        finishSaves()
    }

    // ---- Scenery and lock screen ----

    /** A loaded ViewModel with EQUIP open, and the effects it sends. */
    private fun equipVm(effects: MutableList<Effect> = mutableListOf()) = newVm().also { vm ->
        vm.waitFor("loading") { !it.loading }
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.OpenMenu(Menu.EQUIP))
    }

    @Test fun `every scene has its own line and the choice is saved`() {
        val vm = equipVm()
        val lines = Land.entries.map { land ->
            vm.onEvent(UiEvent.SetLand(land))
            assertEquals(land, vm.state.value.settings.land)
            vm.state.value.message
        }
        assertEquals(Land.entries.size, lines.toSet().size)
        newVm().waitFor("the saved scene") { it.settings.land == Land.entries.last() }
        vm.onEvent(UiEvent.SetLand(Land.PEAKS))
    }

    @Test fun `STILL paints the scenery that shows and says how it went`() {
        val vm = equipVm()
        val painted = mutableListOf<Settings>()
        var works = true
        vm.setLockPicture = { settings, _ -> painted += settings; works }
        vm.onEvent(UiEvent.SetLand(Land.DESERT))
        vm.onEvent(UiEvent.UseLockPicture)
        vm.waitFor("the picture") { it.message == "On your lock screen now. Tap STILL again to repaint it." }
        assertEquals(listOf(Land.DESERT), painted.map { it.land })

        works = false
        vm.onEvent(UiEvent.UseLockPicture)
        vm.waitFor("the refusal") { it.message == "This phone won't let me paint its lock screen." }
        vm.onEvent(UiEvent.SetLand(Land.PEAKS))
    }

    @Test fun `LIVE explains itself, opens Android's preview and says where it ended up`() {
        val effects = mutableListOf<Effect>()
        val vm = equipVm(effects)
        var place = LivePlace.LOCK_SCREEN
        vm.livePlace = { place }
        vm.onEvent(UiEvent.UseLiveWallpaper)
        repeat(2) {
            assertTrue(vm.state.value.message, vm.state.value.dialogueContinues && vm.state.value.message.length <= 58)
            vm.onEvent(UiEvent.AdvanceDialogue)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(effects.isEmpty())
        vm.onEvent(UiEvent.AdvanceDialogue)
        vm.waitFor("the preview") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.OpenLiveWallpaper), effects)

        /** Back from the preview; the look waits a moment. */
        fun back() {
            vm.onResume()
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        }
        back()
        vm.waitFor("the lock screen") { it.message == "Your land lives on the lock screen now." }

        place = LivePlace.HOME_ONLY
        vm.onEvent(UiEvent.UseLiveWallpaper)
        vm.onEvent(UiEvent.UseLiveWallpaper) // a second tap skips the explanation
        vm.waitFor("the preview again") { effects.size == 2 }
        back()
        vm.waitFor("the hint") { it.message.endsWith("Try STILL.") }

        // Coming back later from somewhere else says nothing about it.
        vm.onEvent(UiEvent.OpenMenu(Menu.EQUIP))
        val before = vm.state.value.message
        back()
        assertEquals(before, vm.state.value.message)
    }

    @Test fun `LIVE points to STILL on a phone without live wallpapers`() {
        val vm = equipVm()
        vm.livePlace = { throw AssertionError("nothing to look for") }
        vm.onEvent(UiEvent.UseLiveWallpaper)
        vm.onEvent(UiEvent.UseLiveWallpaper)
        vm.onNoLiveWallpaper()
        vm.onResume()
        assertEquals("This phone has no live wallpapers. Try STILL.", vm.state.value.message)
    }

    @Test fun `GOLD guide pages through the unlock steps, then opens the settings`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }

        vm.onEvent(UiEvent.TapGold)
        vm.onEvent(UiEvent.Agree)
        val seen = readGuide(vm)
        assertTrue(seen.toString(), seen.any { it.contains("Allow restricted settings") }) // Android 13+ (tests run on 35)
        seen.forEach { assertTrue("too long for a small screen: $it", it.length <= 58) }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(effects.isEmpty()) // nothing opens until the player is done reading

        vm.onEvent(UiEvent.AdvanceDialogue)
        vm.waitFor("settings opened") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.OpenNotificationAccess), effects)
        assertFalse(vm.state.value.dialogueContinues)
        assertTrue(vm.state.value.message.contains("hero"))
    }

    @Test fun `any other action cancels the guide`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.TapGold)
        vm.onEvent(UiEvent.Agree)
        vm.onEvent(UiEvent.OpenMenu(Menu.EQUIP))
        assertFalse(vm.state.value.dialogueContinues)
        vm.onEvent(UiEvent.AdvanceDialogue) // nothing left to advance
        assertEquals(Menu.EQUIP, vm.state.value.menu)
    }

    @Test fun `settings are saved and come back after a restart`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.SetPalette(WindowPalette.DUSK))
        vm.onEvent(UiEvent.SetCrt(false))
        vm.onEvent(UiEvent.SetSingleTap(true))
        vm.onEvent(UiEvent.SetMotion(Motion.LESS))
        vm.onEvent(UiEvent.SetRotate(false))
        assertEquals(WindowPalette.DUSK, vm.state.value.settings.palette)
        assertTrue(vm.state.value.reduceMotion)

        val again = newVm()
        val s = again.waitFor("saved settings") {
            it.settings.palette == WindowPalette.DUSK && !it.settings.crt && it.settings.singleTapLaunch &&
                it.settings.motion == Motion.LESS && !it.settings.rotate
        }
        assertTrue(s.settings.sound) // untouched settings keep their defaults
    }

    @Test fun `tapping an empty party slot explains how to fill it`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        // Robolectric has no installed apps, so every slot is empty.
        vm.onEvent(UiEvent.TapParty(2))
        assertEquals(2, vm.state.value.partyCursor)
        assertTrue(vm.state.value.message.contains("EQUIP"))
        assertNull(vm.state.value.launching)
    }

    @Test fun `the step goal moves in thousands, stays in range and is saved`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.SetStepGoal(10_400))
        assertEquals(10_000, vm.state.value.settings.stepGoal)
        assertTrue(vm.state.value.message, vm.state.value.message.startsWith("Daily goal set to 10"))
        vm.onEvent(UiEvent.SetStepGoal(500))
        assertEquals(Settings.MIN_STEP_GOAL, vm.state.value.settings.stepGoal)
        vm.onEvent(UiEvent.SetStepGoal(99_000))
        assertEquals(Settings.MAX_STEP_GOAL, vm.state.value.settings.stepGoal)

        newVm().waitFor("saved goal") { it.settings.stepGoal == Settings.MAX_STEP_GOAL }
    }

    @Test fun `the Hijri date is off at first, moves two days at most and is saved`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        assertFalse(vm.state.value.settings.hijri)
        vm.onEvent(UiEvent.SetHijri(true))
        assertTrue(vm.state.value.settings.hijri)
        vm.onEvent(UiEvent.SetHijriOffset(1))
        assertEquals("Then today is ${Hijri.format(LocalDate.now(), 1)}.", vm.state.value.message)
        vm.onEvent(UiEvent.SetHijriOffset(-9))
        assertEquals(-Settings.MAX_HIJRI_OFFSET, vm.state.value.settings.hijriOffset)

        newVm().waitFor("saved Hijri date") { it.settings.hijri && it.settings.hijriOffset == -Settings.MAX_HIJRI_OFFSET }
    }

    @Test fun `TIME, HP and a swipe down open the clock, battery page and shade`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.TapTime)
        vm.onEvent(UiEvent.TapHp)
        assertTrue(vm.state.value.message, vm.state.value.message.contains("battery page"))
        vm.onEvent(UiEvent.SwipeDown)
        vm.waitFor("effects") { effects.size == 3 }
        assertEquals(listOf(Effect.OpenClock, Effect.OpenBattery, Effect.ExpandNotifications), effects)
    }

    @Test fun `the Go key uses the best match, or says there is none`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.OpenMenu(Menu.ITEMS))
        val opened = vm.state.value.message
        vm.onEvent(UiEvent.UseTopResult) // nothing typed: nothing happens
        assertEquals(opened, vm.state.value.message)
        vm.onEvent(UiEvent.Query("zzz"))
        vm.onEvent(UiEvent.UseTopResult)
        assertEquals("No item by that name.", vm.state.value.message)
        assertNull(vm.state.value.launching)
    }

    @Test fun `hiding an app is saved, and SHOW brings it back`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val maps = AppEntry("com.example.maps/Main#0", "Maps", "com.example.maps", "Main", 0)
        vm.onEvent(UiEvent.Act(ItemAction.HIDE, maps))
        assertEquals(setOf(maps.key), vm.state.value.hidden)
        assertTrue(vm.state.value.message, vm.state.value.message.contains("stay installed"))

        val again = newVm()
        again.waitFor("saved hidden apps") { it.hidden == setOf(maps.key) }
        again.onEvent(UiEvent.Act(ItemAction.UNHIDE, maps))
        assertTrue(again.state.value.hidden.isEmpty())
        newVm().waitFor("unhidden") { !it.loading && it.hidden.isEmpty() }
    }

    @Test fun `the party size snaps to 4, 6 or 8 and is saved`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.SetPartySize(7))
        assertEquals(6, vm.state.value.settings.partySize)
        vm.onEvent(UiEvent.SetPartySize(100))
        assertEquals(8, vm.state.value.settings.partySize)
        assertEquals("Your party now has room for 8.", vm.state.value.message)
        newVm().waitFor("saved party size") { it.settings.partySize == 8 }
    }

    @Test fun `double tap to lock explains the accessibility switch, then opens it`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }

        vm.onEvent(UiEvent.SetDoubleTapLock(false)) // as another test may have left it on
        vm.onEvent(UiEvent.DoubleTapHome) // off: nothing happens
        assertNull(vm.state.value.consent)
        vm.onEvent(UiEvent.SetDoubleTapLock(true))
        assertFalse(vm.state.value.settings.doubleTapLock) // not before AGREE
        vm.onEvent(UiEvent.Agree)
        assertTrue(vm.state.value.settings.doubleTapLock)
        val seen = readGuide(vm)
        assertTrue(seen.toString(), seen.any { it.contains("Allow restricted settings") })
        seen.forEach { assertTrue("too long for a small screen: $it", it.length <= 58) }
        vm.onEvent(UiEvent.AdvanceDialogue)
        vm.waitFor("settings opened") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.OpenAccessibilitySettings), effects)
    }

    @Test fun `with the lock service on, a double tap locks the phone`() {
        android.provider.Settings.Secure.putString(
            app.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            android.content.ComponentName(app, com.pocketquest.launcher.hud.LockService::class.java).flattenToString(),
        )
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.SetDoubleTapLock(true))
        assertFalse(vm.state.value.dialogueContinues) // no guide needed
        vm.onEvent(UiEvent.OpenMenu(Menu.STATUS))
        vm.onEvent(UiEvent.DoubleTapHome) // ignored while a menu is open
        vm.onEvent(UiEvent.Back)
        vm.onEvent(UiEvent.DoubleTapHome)
        vm.waitFor("lock") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.LockScreen), effects)
    }

    // ---- PORTAL ----

    /** Installs a widget on Robolectric's phone; [allowed] skips Android's prompt. */
    private fun offerWidget(allowed: Boolean, setup: Boolean = false): ShadowAppWidgetManager {
        val shadow: ShadowAppWidgetManager = Shadow.extract(AppWidgetManager.getInstance(app))
        shadow.setAllowedToBindAppWidgets(allowed)
        val info = AppWidgetProviderInfo().apply {
            provider = ComponentName("com.example.weather", "com.example.weather.Widget")
            // Where a real phone keeps the widget's name; hidden from apps.
            val receiver = ActivityInfo().apply { nonLocalizedLabel = "Forecast"; applicationInfo = ApplicationInfo() }
            AppWidgetProviderInfo::class.java.getField("providerInfo").set(this, receiver)
            minWidth = 250
            minHeight = 110
            widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
            if (setup) configure = ComponentName("com.example.weather", "com.example.weather.Setup")
        }
        shadow.addInstalledProvidersForProfile(android.os.Process.myUserHandle(), info)
        shadow.addInstalledProvider(info)
        return shadow
    }

    private fun LauncherViewModel.pickFirst(): WidgetChoice {
        onEvent(UiEvent.OpenPortal)
        onEvent(UiEvent.PickWidget)
        return waitFor("choices") { !it.widgetChoices.isNullOrEmpty() }.widgetChoices!!.first()
    }

    @Test fun `PORTAL opens over any menu, and Back leaves it one layer at a time`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.OpenMenu(Menu.STATUS))
        vm.onEvent(UiEvent.OpenPortal)
        assertTrue(vm.state.value.portalOpen)
        assertNull(vm.state.value.menu)
        vm.onEvent(UiEvent.PickWidget)
        assertTrue(vm.state.value.pickingWidget)
        vm.onEvent(UiEvent.Back)
        assertFalse(vm.state.value.pickingWidget)
        assertTrue(vm.state.value.portalOpen)
        vm.onEvent(UiEvent.Back)
        assertFalse(vm.state.value.portalOpen)
        assertFalse(vm.state.value.portalInstant)
        assertTrue(vm.state.value.message.contains("hero"))
    }

    @Test fun `Home leaves PORTAL, at once when coming back from another app`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.OpenPortal)
        vm.onHome(alreadyShowing = true)
        assertFalse(vm.state.value.portalOpen)
        assertFalse(vm.state.value.portalInstant)
        vm.onEvent(UiEvent.OpenPortal)
        vm.onHome(alreadyShowing = false)
        assertFalse(vm.state.value.portalOpen)
        assertTrue(vm.state.value.portalInstant)
    }

    @Test fun `an allowed widget is placed, resized, removed and saved`() {
        offerWidget(allowed = true)
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val choice = vm.pickFirst()
        assertEquals("Forecast", choice.label)
        assertEquals(4 to 2, choice.spanX to choice.spanY)
        vm.onEvent(UiEvent.AddWidget(choice))
        val placed = vm.state.value.widgets.single()
        assertFalse(vm.state.value.pickingWidget)
        vm.onEvent(UiEvent.ResizeWidget(placed.id, 9, 3))
        assertEquals(placed.copy(spanX = 4, spanY = 3), vm.state.value.widgets.single())

        finishSaves() // a restart looks at the saved widgets just once
        val again = newVm()
        again.waitFor("saved widget") { it.widgets == listOf(placed.copy(spanX = 4, spanY = 3)) }
        again.onEvent(UiEvent.HoldWidget(placed.id))
        again.onEvent(UiEvent.RemoveWidget(placed.id))
        assertTrue(again.state.value.widgets.isEmpty())
        assertNull(again.state.value.heldWidget)
        assertFalse(placed.id in again.widgetHost.ids())
    }

    @Test fun `Android's prompt decides whether a widget is placed`() {
        offerWidget(allowed = false)
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        val choice = vm.pickFirst()

        vm.onEvent(UiEvent.AddWidget(choice))
        vm.waitFor("prompt") { effects.size == 1 }
        assertTrue(vm.state.value.widgets.isEmpty())
        vm.onWidgetAnswer(allowed = false)
        assertTrue(vm.state.value.widgets.isEmpty())
        assertTrue(vm.widgetHost.ids().isEmpty())

        vm.onEvent(UiEvent.AddWidget(choice))
        vm.waitFor("prompt") { effects.size == 2 }
        vm.onWidgetAnswer(allowed = true)
        assertEquals((effects[1] as Effect.AskForWidget).id, vm.state.value.widgets.single().id)
    }

    @Test fun `leaving a new widget's setup unfinished takes the widget away`() {
        offerWidget(allowed = true, setup = true)
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        val choice = vm.pickFirst()

        vm.onEvent(UiEvent.AddWidget(choice))
        val id = vm.state.value.widgets.single().id
        vm.waitFor("setup") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.SetUpWidget(id)), effects)
        vm.onWidgetSetUp(done = false)
        assertTrue(vm.state.value.widgets.isEmpty())

        vm.onEvent(UiEvent.AddWidget(choice))
        vm.onWidgetSetUp(done = true)
        // Opening the settings of a widget that is already set up, and backing out, keeps it.
        vm.onEvent(UiEvent.OpenWidgetSettings(vm.state.value.widgets.single().id))
        vm.onWidgetSetUp(done = false)
        assertEquals(1, vm.state.value.widgets.size)
    }

    @Test fun `widgets that only one side knows are cleaned up at the start`() {
        // Saved on another phone, so Android has never heard of it.
        scope.launch { SettingsStore(app).saveWidgets(listOf(PlacedWidget(9_999, "com.example.old/.W", "Old", 2, 2))) }
        val vm = newVm()
        // And one Android made that was never saved.
        val orphan = vm.widgetHost.allocate()
        assertTrue(orphan in vm.widgetHost.ids())
        finishSaves()
        val s = newVm().waitFor("loading") { !it.loading }
        assertTrue(s.widgets.toString(), s.widgets.isEmpty())
        assertFalse(orphan in vm.widgetHost.ids())
    }

    // ---- BARD ----

    @Test fun `BARD asks for notification access before it can hear anything`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        vm.onEvent(UiEvent.TapBard)
        assertEquals(Consent.NOTIFICATIONS, vm.state.value.consent)
        assertNull(vm.state.value.hud.bard)
    }

    @Test fun `BARD sings what plays, and rests when turned off`() {
        android.provider.Settings.Secure.putString(
            app.contentResolver, "enabled_notification_listeners",
            ComponentName(app, com.pocketquest.launcher.hud.GoldListenerService::class.java).flattenToString(),
        )
        val paused = player("com.example.podcast", "Episode 12", PlaybackState.STATE_PAUSED)
        val playing = player("com.example.music", "Night Drive", PlaybackState.STATE_PLAYING)
        val stopped = player("com.example.video", "Old film", PlaybackState.STATE_STOPPED)
        val sessions: ShadowMediaSessionManager = Shadow.extract(app.getSystemService(MediaSessionManager::class.java))
        listOf(stopped, paused, playing).forEach(sessions::addController)

        val vm = newVm()
        val song = vm.waitFor("a song") { it.hud.bard != null }.hud.bard
        assertEquals(Bard("Night Drive", "Someone", true, "com.example.music"), song)

        // With the music paused too, the first session Android lists comes first.
        val shadow: ShadowMediaController = Shadow.extract(playing)
        shadow.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PAUSED, 0, 1f).build())
        shadow.executeOnPlaybackStateChanged(playing.playbackState!!)
        vm.waitFor("the podcast") { it.hud.bard?.title == "Episode 12" }

        vm.onEvent(UiEvent.SetBard(false))
        assertNull(vm.state.value.hud.bard)
        vm.onEvent(UiEvent.SetBard(true))
        vm.waitFor("the song again") { it.hud.bard != null }
    }

    private fun player(packageName: String, title: String, state: Int): MediaController {
        val controller = MediaController(app, MediaSession(app, packageName).sessionToken)
        val shadow: ShadowMediaController = Shadow.extract(controller)
        shadow.setPackageName(packageName)
        shadow.setPlaybackState(PlaybackState.Builder().setState(state, 0, 1f).build())
        shadow.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Someone")
                .build(),
        )
        return controller
    }

    // ---- LETTERS ----

    private var mailbox: GoldListenerService? = null

    /** Turns notification access on, with these notifications waiting; returns their keys. */
    private fun mail(vararg titles: String): List<String> {
        val service = Robolectric.buildService(GoldListenerService::class.java).create().get()
        mailbox = service
        val keys = titles.mapIndexed { i, title ->
            val open = android.app.PendingIntent.getActivity(app, i, android.content.Intent("open"), android.app.PendingIntent.FLAG_IMMUTABLE)
            shadowOf(service).addActiveNotification(
                "com.example.mail", i, Notification.Builder(app, "c").setContentTitle(title).setContentText("Text").setContentIntent(open).build(),
            )
        }
        service.onListenerConnected()
        return keys
    }

    private fun openLetters(vararg titles: String): Pair<LauncherViewModel, List<String>> {
        val keys = mail(*titles)
        val vm = newVm()
        vm.waitFor("GOLD") { !it.loading && it.hud.gold == titles.size }
        vm.onEvent(UiEvent.SwipeDown)
        assertEquals(Menu.LETTERS, vm.state.value.menu)
        vm.waitFor("letters") { it.letters?.size == titles.size }
        return vm to keys
    }

    @Test fun `with access a swipe down opens LETTERS, which forgets them when it closes`() {
        val (vm, _) = openLetters("One", "Two")
        assertTrue(vm.state.value.message, vm.state.value.message.startsWith("2 letters await you."))
        vm.onEvent(UiEvent.Back)
        assertNull(vm.state.value.menu)
        assertNull(vm.state.value.letters)
        // New mail while the window is closed is counted, not read.
        mailbox!!.onNotificationPosted(null)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(vm.state.value.letters)
        vm.onEvent(UiEvent.TapGold)
        vm.waitFor("letters by GOLD") { it.menu == Menu.LETTERS && it.letters?.size == 2 }
    }

    @Test fun `CONFIG can give the swipe back to Android, and LETTERS has a button for it`() {
        val (vm, _) = openLetters("One")
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.OpenShade)
        vm.onEvent(UiEvent.Back)
        vm.onEvent(UiEvent.SetLetters(false))
        vm.onEvent(UiEvent.SwipeDown)
        assertNull(vm.state.value.menu)
        vm.waitFor("shade twice") { effects.size == 2 }
        assertEquals(listOf<Effect>(Effect.ExpandNotifications, Effect.ExpandNotifications), effects)
        finishSaves()
        val again = newVm()
        again.waitFor("saved setting") { !it.loading && !it.settings.letters }
        again.onEvent(UiEvent.SetLetters(true)) // the saved settings are shared by all tests
    }

    @Test fun `the first tap unfolds a letter, the second opens it`() {
        val (vm, keys) = openLetters("One", "Two")
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.TapLetter(keys[1]))
        assertEquals(keys[1], vm.state.value.letterCursor)
        vm.onEvent(UiEvent.TapLetter(keys[1]))
        vm.waitFor("opened") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.OpenLetter(keys[1])), effects)
        assertNull(vm.state.value.menu)
    }

    @Test fun `letters are dismissed one by one or all at once`() {
        val (vm, keys) = openLetters("One", "Two", "Three")
        vm.onEvent(UiEvent.DismissLetter(keys[0]))
        assertEquals(keys.drop(1).toSet(), vm.state.value.letters!!.map { it.key }.toSet())
        assertEquals(2, mailbox!!.activeNotifications.size)
        vm.onEvent(UiEvent.DismissAllLetters)
        assertEquals("2 letters cleared away.", vm.state.value.message)
        assertTrue(vm.state.value.letters!!.isEmpty())
        assertEquals(0, mailbox!!.activeNotifications.size)
    }

    @Test fun `a reply is sent, comes back when that fails, and Back leaves it before the window`() {
        val (vm, keys) = openLetters("One")
        val effects = mutableListOf<Effect>()
        scope.launch { vm.effects.collect { effects += it } }
        vm.onEvent(UiEvent.StartReply(keys[0]))
        vm.onEvent(UiEvent.SendReply) // nothing written yet
        assertEquals(Reply(keys[0]), vm.state.value.reply)
        vm.onEvent(UiEvent.EditReply(" On my way "))
        vm.onEvent(UiEvent.SendReply)
        assertNull(vm.state.value.reply)
        vm.waitFor("sent") { effects.isNotEmpty() }
        assertEquals(listOf<Effect>(Effect.SendReply(keys[0], "On my way")), effects)

        vm.onReplyFailed(keys[0], "On my way")
        assertEquals(Reply(keys[0], "On my way"), vm.state.value.reply)
        vm.onEvent(UiEvent.Back)
        assertNull(vm.state.value.reply)
        assertEquals(Menu.LETTERS, vm.state.value.menu)
    }

    @Test fun `a letter that vanishes takes its reply with it, and says so`() {
        val (vm, keys) = openLetters("One", "Two")
        vm.onEvent(UiEvent.StartReply(keys[0]))
        vm.onEvent(UiEvent.EditReply("Hel"))
        mailbox!!.cancelNotification(keys[0])
        mailbox!!.onNotificationRemoved(null)
        vm.waitFor("one letter") { it.letters?.size == 1 }
        assertNull(vm.state.value.reply)
        assertNull(vm.state.value.letterCursor)
        assertTrue(vm.state.value.message, vm.state.value.message.contains("not sent"))
    }

    // ---- POUCHES ----

    @Test fun `pouches are made, named, filled, emptied, deleted and saved`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val maps = AppEntry("com.example.maps/Main#0", "Maps", "com.example.maps", "Main", 0)
        vm.onEvent(UiEvent.OpenMenu(Menu.ITEMS))
        vm.onEvent(UiEvent.NewPouch())
        val id = vm.state.value.openPouch!!
        assertTrue(vm.state.value.editingPouch)
        vm.onEvent(UiEvent.RenamePouch(id, "A name that is far too long"))
        assertEquals("A NAME THAT", vm.state.value.pouches.single().displayName)
        vm.onEvent(UiEvent.RenamePouch(id, "TRIPS"))
        vm.onEvent(UiEvent.Back) // stops editing, and ITEMS stays open
        assertFalse(vm.state.value.editingPouch)
        assertEquals(Menu.ITEMS, vm.state.value.menu)

        vm.onEvent(UiEvent.TogglePouch(maps, id))
        assertEquals("MAPS went into TRIPS.", vm.state.value.message)
        finishSaves()
        val again = newVm()
        val saved = again.waitFor("saved pouch") { it.pouches.isNotEmpty() }
        assertEquals(listOf(Pouch(id, "TRIPS", setOf(maps.key))), saved.pouches)
        assertNull(saved.openPouch)

        again.onEvent(UiEvent.TogglePouch(maps, id))
        assertEquals("MAPS came out of TRIPS.", again.state.value.message)
        again.onEvent(UiEvent.DeletePouch(id))
        assertTrue(again.state.value.pouches.isEmpty())
        finishSaves()
        assertTrue(newVm().waitFor("loading") { !it.loading }.pouches.isEmpty())
    }

    @Test fun `a new pouch can start with the app being held`() {
        val vm = newVm()
        vm.waitFor("loading") { !it.loading }
        val maps = AppEntry("com.example.maps/Main#0", "Maps", "com.example.maps", "Main", 0)
        vm.onEvent(UiEvent.LongPress(maps))
        vm.onEvent(UiEvent.ToggleChoosePouch)
        vm.onEvent(UiEvent.NewPouch(maps))
        val pouch = vm.state.value.pouches.single()
        assertEquals(setOf(maps.key), pouch.keys)
        assertEquals("MAPS went into POUCH 1, a new pouch. Name it in ITEMS.", vm.state.value.message)
        vm.onEvent(UiEvent.DeletePouch(pouch.id)) // the saved settings are shared by all tests
    }
}
