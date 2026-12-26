package com.pocketquest.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketquest.launcher.R
import com.pocketquest.launcher.model.Bard
import com.pocketquest.launcher.model.Consent
import com.pocketquest.launcher.model.Hijri
import com.pocketquest.launcher.model.Land
import com.pocketquest.launcher.model.Letter
import com.pocketquest.launcher.model.LetterAction
import com.pocketquest.launcher.model.Menu
import com.pocketquest.launcher.model.MoonPhase
import com.pocketquest.launcher.model.Motion
import com.pocketquest.launcher.model.Pouch
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Reply
import com.pocketquest.launcher.model.Skills
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.StepsState
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.model.WindowPalette
import com.pocketquest.launcher.ui.components.LocalIconLoader
import com.pocketquest.launcher.ui.components.LocalMoon
import com.pocketquest.launcher.ui.components.LocalSkyMinute
import com.pocketquest.launcher.ui.components.LocalStillFrame
import com.pocketquest.launcher.ui.components.SkyBackground
import com.pocketquest.launcher.ui.components.Txt
import com.pocketquest.launcher.ui.home.HomeScreen
import com.pocketquest.launcher.ui.theme.Retro
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real home screen and menus with Robolectric's native graphics and saves
 * each one to app/build/screenshots, then checks that taps reach the right events.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<UiEvent>()
    private val base = Fixtures.home

    /** [hour] and [moon] (its angle) fix the sky (23 is night) so screenshots don't depend on when tests run. */
    private fun show(state: UiState, hour: Int = 23, minute: Int = 0, moon: Double = 300.0) {
        rule.setContent {
            CompositionLocalProvider(
                LocalIconLoader provides FakeIcons(),
                LocalStillFrame provides true,
                LocalSkyMinute provides hour * 60 + minute,
                LocalMoon provides MoonPhase(moon),
            ) {
                HomeScreen(state, { events += it })
            }
        }
        rule.waitForIdle()
    }

    private fun snap(name: String) {
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        // Draw the window's view tree directly; captureToImage() waits for a frame Robolectric never sends.
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun home() {
        show(base)
        rule.onNodeWithText("MESSAGES").assertExists()
        rule.onNodeWithText("Team sync").assertExists()
        rule.onNodeWithText("82%").assertExists()
        rule.onNodeWithContentDescription("Messages, level 57, 2 unread").assertExists()
        rule.onNodeWithContentDescription("Phone, level 43").assertExists()
        snap("01-home")
    }

    /** The app's icon as Android draws it from its layers; launchers show the middle two thirds. */
    @Test fun appIcon() {
        val icon = rule.activity.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
        val sheet = Bitmap.createBitmap(3 * 432, 432, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        listOf(listOf(icon.background, icon.foreground), listOf(icon.foreground), listOf(icon.monochrome!!)).forEachIndexed { i, layers ->
            layers.forEach { it.setBounds(i * 432, 0, (i + 1) * 432, 432); it.draw(canvas) }
        }
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "00-icon.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // The potion's outline and liquid, and clear corners around it.
        assertEquals(0xFF080820.toInt(), sheet.getPixel(432 + 216, 24 * 4 + 4))
        assertEquals(0xFF58A8F8.toInt(), sheet.getPixel(432 + 216, 75 * 4))
        assertEquals(0, sheet.getPixel(432 + 20, 20))
    }

    @Test fun homeByDay() {
        show(base.copy(settings = base.settings.copy(palette = WindowPalette.SLATE)), hour = 12)
        snap("24-home-day-slate")
    }

    @Test fun homeAtDusk() {
        show(base.copy(settings = base.settings.copy(palette = WindowPalette.ROSE)), hour = 18)
        snap("25-home-dusk-rose")
    }

    // ---- The sky: sun, moon, weather and movement ----

    /** The other lands behind the windows. */
    @Test fun homeBySea() { show(base.copy(settings = base.settings.copy(land = Land.SEA)), hour = 17, minute = 50); snap("121-home-sea") }
    @Test fun homeInTheDesert() { show(base.copy(settings = base.settings.copy(land = Land.DESERT, palette = WindowPalette.EMBER)), hour = 10); snap("122-home-desert") }
    @Test fun homeInTheForest() { show(base.copy(settings = base.settings.copy(land = Land.FOREST, palette = WindowPalette.MOSS)), hour = 9); snap("123-home-forest") }
    @Test fun homeInTown() { show(base.copy(settings = base.settings.copy(land = Land.TOWN, palette = WindowPalette.DUSK)), hour = 21); snap("124-home-town") }

    @Test fun sceneAndLockScreen() {
        show(base.copy(menu = Menu.EQUIP, settings = base.settings.copy(land = Land.FOREST)))
        fun said(what: String) = SemanticsMatcher(what) { it.config.getOrNull(SemanticsActions.OnClick)?.label == what }
        rule.onNode(said("FOREST scene, selected")).assertExists()
        rule.onNode(said("PEAKS scene")).assertExists()
        rule.onNodeWithText("STILL").performScrollTo()
        snap("125-equip-scene")
    }

    @Test fun skySunrise() { show(base, hour = 7); snap("70-sky-sunrise") }
    @Test fun skyMorning() { show(base, hour = 9); snap("71-sky-morning") }
    @Test fun skyNoon() { show(base, hour = 12, minute = 30); snap("72-sky-noon") }
    @Test fun skySunset() { show(base, hour = 17, minute = 50); snap("73-sky-sunset") }
    @Test fun skyMoonrise() { show(base, hour = 19, minute = 40); snap("74-sky-moonrise") }
    @Test fun skyMidnight() { show(base, hour = 0, minute = 30); snap("75-sky-midnight") }

    /** Every shape of the moon, side by side on one sheet, and how much of each is lit. */
    @Test fun moonPhases() {
        var angle by mutableDoubleStateOf(180.0)
        rule.setContent {
            // Half past midnight: the moon is at its highest, clear of the clouds.
            CompositionLocalProvider(LocalSkyMinute provides 30, LocalMoon provides MoonPhase(angle)) {
                SkyBackground(alwaysNight = false, weather = null, moving = false)
            }
        }
        val view = rule.activity.window.decorView
        fun picture(at: Double): Bitmap {
            angle = at
            rule.waitForIdle()
            return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        fun litIn(picture: Bitmap) = (0 until view.height).flatMap { y ->
            (0 until view.width).filter { picture.getPixel(it, y) in moonlight }.map { it to y }
        }
        val full = litIn(picture(180.0))
        val left = full.minOf { it.first }
        val right = full.maxOf { it.first }
        val top = full.minOf { it.second }
        val cell = right - left + 24
        val sheet = Bitmap.createBitmap(cell * 12, cell, Bitmap.Config.ARGB_8888)
        for (i in 0 until 12) {
            val picture = picture(i * 30.0)
            Canvas(sheet).drawBitmap(Bitmap.createBitmap(picture, left - 12, top - 12, cell, cell), (i * cell).toFloat(), 0f, null)
            val lit = litIn(picture)
            assertEquals("lit at ${i * 30}", MoonPhase(i * 30.0).lit, lit.size / full.size.toDouble(), 0.08)
            // Waxing shines on the right, waning on the left.
            val side = if (lit.isEmpty()) 0.0 else lit.map { it.first }.average() - (left + right) / 2.0
            if (i in 1..5) assertTrue("$i: $side", side > 0)
            if (i in 7..11) assertTrue("$i: $side", side < 0)
        }
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "76-moon-phases.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The lit moon and its seas. */
    private val moonlight = setOf(0xFFF0E8C8.toInt(), 0xFFD0C6A4.toInt())

    @Test fun homeUnderAFullMoon() { show(base, hour = 0, minute = 30, moon = 180.0); snap("77-sky-full-moon") }
    @Test fun homeUnderANewMoon() { show(base, hour = 0, minute = 30, moon = 3.0); snap("78-sky-new-moon") }

    // ---- The Hijri date ----

    private val withHijri = base.copy(settings = base.settings.copy(hijri = true))

    /** The date shows, and the window's [label] only gives way where it must. */
    private fun assertHijri(label: Boolean) {
        rule.onNodeWithText(Hijri.format(LocalDate.now())!!, useUnmergedTree = true).assertIsDisplayed()
        rule.onAllNodesWithText("TIME", useUnmergedTree = true).assertCountEquals(if (label) 1 else 0)
    }

    @Test fun hijriDate() { show(withHijri); assertHijri(label = true); snap("100-hijri") }

    @Test fun hijriDateIsOffUntilTurnedOn() {
        show(base)
        rule.onNodeWithText(Hijri.format(LocalDate.now())!!, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun hijriDateOnShortScreenWithLargeText() {
        RuntimeEnvironment.setQualifiers("w360dp-h640dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        show(withHijri)
        assertHijri(label = false)
        snap("101-hijri-short-large-text")
    }

    /** The longest date, in the TIME window's 104dp, at the largest text the home screen uses. */
    @Test fun longestHijriDateFits() {
        RuntimeEnvironment.setFontScale(1.3f)
        rule.setContent { Txt("29 DHU HIJJA 1448", Retro.body(19.sp), Modifier.width(104.dp), maxLines = 1, shrinkToFit = true) }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("29 DHU HIJJA 1448").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().isLineEllipsized(0))
    }

    @Test fun hijriDateLandscape() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        show(withHijri)
        assertHijri(label = true)
        snap("102-hijri-landscape")
    }

    @Test fun hijriSettings() {
        show(withHijri.copy(menu = Menu.EQUIP, settings = withHijri.settings.copy(hijriOffset = 2)))
        rule.onNode(clickLabelled("Raise HIJRI DAY")).performScrollTo().assertIsNotEnabled()
        rule.onNode(clickLabelled("Lower HIJRI DAY")).performClick()
        assertEquals(UiEvent.SetHijriOffset(1), events.last())
        snap("103-equip-hijri")
    }

    private fun under(kind: WeatherKind, wind: Int = 15) = base.copy(
        settings = base.settings.copy(weather = true),
        weather = Weather(kind, windKmh = wind, fetchedAt = System.currentTimeMillis()),
    )

    private fun weatherShot(kind: WeatherKind, hour: Int, name: String) { show(under(kind), hour = hour); snap(name) }

    @Test fun weatherCloudy() = weatherShot(WeatherKind.CLOUDY, 10, "80-weather-cloudy")
    @Test fun weatherOvercast() = weatherShot(WeatherKind.OVERCAST, 10, "81-weather-overcast")
    @Test fun weatherFog() = weatherShot(WeatherKind.FOG, 9, "82-weather-fog")
    @Test fun weatherDrizzle() = weatherShot(WeatherKind.DRIZZLE, 15, "83-weather-drizzle")
    @Test fun weatherRain() = weatherShot(WeatherKind.RAIN, 14, "84-weather-rain")
    @Test fun weatherRainAtNight() = weatherShot(WeatherKind.RAIN, 22, "85-weather-rain-night")
    @Test fun weatherSnow() = weatherShot(WeatherKind.SNOW, 11, "86-weather-snow")
    @Test fun weatherStorm() = weatherShot(WeatherKind.STORM, 16, "87-weather-storm")

    @Test fun weatherOnAShortScreen() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        weatherShot(WeatherKind.CLOUDY, 16, "88-weather-short-screen")
    }

    @Test fun weatherLandscape() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        weatherShot(WeatherKind.CLOUDY, 15, "89-weather-landscape")
    }

    @Test fun weatherSwitch() {
        show(under(WeatherKind.RAIN).copy(menu = Menu.EQUIP), hour = 14)
        rule.onNodeWithText("Rain. Weather data by Open-Meteo.com").performScrollTo().assertIsDisplayed()
        snap("90-equip-weather")
    }

    @Test fun weatherIsOffUntilTurnedOn() {
        show(base.copy(menu = Menu.EQUIP))
        rule.onNodeWithText("Goes online with rough location").performScrollTo().assertIsDisplayed()
    }

    /** What is on screen where the sky shows, between the next quest and the guide box. */
    private fun sky(): List<Int> {
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val top = view.height * 68 / 100
        val pixels = IntArray(view.width * (view.height * 83 / 100 - top))
        bitmap.getPixels(pixels, 0, view.width, 0, top, view.width, pixels.size / view.width)
        // The blinking arrow in the swipe hint is not scenery.
        return pixels.filterIndexed { i, _ -> (i % view.width) !in view.width / 4..view.width * 3 / 4 }
    }

    private val full = base.copy(settings = base.settings.copy(motion = Motion.FULL))

    @Test fun sceneryMovesByItself() {
        showLive(full)
        val before = sky()
        rule.mainClock.advanceTimeBy(3_000)
        assertFalse(before == sky())
    }

    @Test fun aStormFlashes() {
        showLive(under(WeatherKind.STORM).let { it.copy(settings = it.settings.copy(motion = Motion.FULL)) })
        fun light() = sky().sumOf { (it and 0xFF).toLong() }
        rule.mainClock.advanceTimeBy(7_400)
        val before = light()
        // The scenery's clock starts at 40 s; the next strike is at 47.68 s.
        rule.mainClock.advanceTimeBy(370)
        snap("91-weather-lightning")
        assertTrue(light() > before * 1.1)
        rule.mainClock.advanceTimeBy(400)
        assertTrue(light() < before * 1.05)
    }

    /** Only the scenery, live, with a fixed time of day. */
    private fun scenery(minute: Int = 12 * 60, alwaysNight: Boolean = false, moving: Boolean = true) {
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalSkyMinute provides minute) { SkyBackground(alwaysNight, weather = null, moving = moving) } }
        rule.mainClock.advanceTimeBy(500)
    }

    /** The colors [up] blocks above the bottom, from left to right, one per block. */
    private fun row(up: Int): List<Int> {
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return (0 until view.width step 6).map { bitmap.getPixel(it, view.height - up * 6 + 3) }
    }

    /** Between 77 and 91 blocks up there is only sky and what drifts in it: no mountain is that high. */
    private fun cloudsInView(): Boolean = (77..91).any { up -> row(up).groupBy { it }.values.any { it.size in 5..60 } }

    @Test fun cloudsAreAlwaysThere() {
        // Before sunrise the moon is down behind the mountains, so whatever shows is a cloud.
        scenery(minute = 6 * 60)
        repeat(30) {
            assertTrue("no cloud after ${it * 5} s", cloudsInView())
            rule.mainClock.advanceTimeBy(5_000)
        }
    }

    @Test fun cloudsDriftInTheAlwaysNightSkyToo() {
        scenery(alwaysNight = true)
        val before = (77..91).map { row(it) }
        rule.mainClock.advanceTimeBy(2_000)
        assertFalse(before == (77..91).map { row(it) })
    }

    /** The scenery must ask to be painted again by itself; the other tests paint it whenever they look. */
    @Test fun sceneryAsksToBeRedrawn() {
        fun dirty(v: View): Boolean = v.isDirty || (v is ViewGroup && (0 until v.childCount).any { dirty(v.getChildAt(it)) })
        scenery()
        val view = rule.activity.window.decorView
        repeat(5) {
            row(1)
            assertFalse(dirty(view))
            rule.mainClock.advanceTimeBy(200)
            assertTrue(dirty(view))
        }
    }

    @Test fun sceneryRestsWithLessMotion() {
        showLive(full.copy(settings = full.settings.copy(motion = Motion.LESS)))
        val before = sky()
        rule.mainClock.advanceTimeBy(3_000)
        assertTrue(before == sky())
    }

    @Test fun nearMountainsPassFaster() {
        scenery()
        // Heights where only this ridge changes color: its slopes, over the colors behind.
        fun skyline(color: Int): List<Int> {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            return (0 until view.width).map { x -> (view.height / 2 until view.height).firstOrNull { bitmap.getPixel(x, it) == color } ?: view.height }
        }
        val near = 0xFF2A4A88.toInt()
        val far = 0xFF4A7AC0.toInt()
        val before = skyline(near) to skyline(far)
        rule.mainClock.advanceTimeBy(2_000)
        val after = skyline(near) to skyline(far)
        // How many pixels to the left the skyline went: the shift that fits best.
        fun passed(a: List<Int>, b: List<Int>) = (0..120).minBy { by -> (0 until b.size - 120).count { kotlin.math.abs(a[it + by] - b[it]) > 1 } }
        val nearBy = passed(before.first, after.first)
        val farBy = passed(before.second, after.second)
        // 18 and 8 dp a second, at two pixels a dp.
        assertEquals(72f, nearBy.toFloat(), 8f)
        assertEquals(32f, farBy.toFloat(), 8f)
    }

    /** Two seconds apart, to look at. */
    @Test fun sceneryFrames() {
        showLive(full, minute = 9 * 60 + 30)
        repeat(3) {
            snap("92-moving-$it")
            rule.mainClock.advanceTimeBy(2_000)
        }
    }

    @Test fun skyNightIgnoresTheClock() {
        show(base.copy(menu = Menu.EQUIP, settings = base.settings.copy(sky = Sky.NIGHT)), hour = 12)
        rule.onNodeWithText("Moon: waning crescent").performScrollTo().assertIsDisplayed()
        snap("26-equip-sky-night")
    }

    private val eight = base.copy(party = Fixtures.apps.take(8), settings = base.settings.copy(partySize = 8))
    private val six = base.copy(party = Fixtures.apps.take(5), settings = base.settings.copy(partySize = 6))

    @Test fun partyOfSix() {
        show(six)
        rule.onNodeWithText("MUSIC").assertIsDisplayed()
        rule.onNodeWithText("EMPTY").assertIsDisplayed()
        snap("27-party-six")
    }

    @Test fun partyOfEight() {
        show(eight)
        rule.onNodeWithText("CALENDAR").assertIsDisplayed()
        rule.onNodeWithContentDescription("Mail, level 19, 1 unread").assertIsDisplayed()
        rule.onNodeWithContentDescription("Maps, level 14").performClick()
        assertEquals(listOf<UiEvent>(UiEvent.TapParty(6)), events)
        snap("28-party-eight")
    }

    @Test fun partyOfEightOnShortScreenWithLargeText() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        show(eight)
        rule.onNodeWithText("CALENDAR").assertIsDisplayed()
        snap("29-party-eight-short-large-text")
    }

    @Test fun partyOfEightLandscapeSmall() {
        RuntimeEnvironment.setQualifiers("w700dp-h300dp-land-xhdpi")
        show(eight)
        rule.onNodeWithText("CALENDAR").assertIsDisplayed()
        rule.onNodeWithText("GUIDE").assertIsDisplayed()
        snap("30-party-eight-landscape-small")
    }

    @Test fun partyOfSixLandscape() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        show(six)
        rule.onNodeWithText("MUSIC").assertIsDisplayed()
        snap("31-party-six-landscape")
    }

    @Test fun doubleTapOnTheSkyLocks() {
        show(base.copy(settings = base.settings.copy(doubleTapLock = true)))
        // The guide box is a window: a double tap there is not on the sky.
        rule.onRoot().performTouchInput { doubleClick(percentOffset(0.5f, 0.93f)) }
        rule.waitForIdle()
        assertEquals(emptyList<UiEvent>(), events)
        // Open sky between the next quest and the guide box, beside the swipe hint.
        rule.onRoot().performTouchInput { doubleClick(percentOffset(0.92f, 0.73f)) }
        rule.waitForIdle()
        assertEquals(listOf<UiEvent>(UiEvent.DoubleTapHome), events)
    }

    @Test fun doubleTapDoesNothingWhenOff() {
        show(base)
        rule.onRoot().performTouchInput { doubleClick(percentOffset(0.92f, 0.73f)) }
        rule.waitForIdle()
        assertEquals(emptyList<UiEvent>(), events)
    }

    @Test fun swipeDownStartingOnAWindowOpensTheShade() {
        show(base)
        rule.onRoot().performTouchInput { swipeDown(startY = percentOffset(0f, 0.45f).y, endY = percentOffset(0f, 0.85f).y) }
        rule.waitForIdle()
        assertEquals(listOf<UiEvent>(UiEvent.SwipeDown), events)
    }

    @Test fun homeBeforePermissions() {
        show(
            base.copy(
                party = base.party.take(3),
                hud = base.hud.copy(steps = StepsState.NeedsPermission, gold = null, quest = QuestState.NeedsPermission),
                message = "Good evening, hero! Tap a party member twice to set out.",
            ),
        )
        rule.onNodeWithText("EMPTY").assertExists()
        rule.onNodeWithText("Tap to read your calendar").assertExists()
        snap("02-home-before-permissions")
    }

    @Test fun items() {
        show(base.copy(menu = Menu.ITEMS, itemCursor = "app.Calendar", message = "CALENDAR, LV 12. Used 121 times. Tap again to use."))
        snap("03-items")
    }

    @Test fun itemsSearch() {
        show(base.copy(menu = Menu.ITEMS, query = "ca", message = "Your bag holds 16 items."))
        rule.onNodeWithText("Calculator").assertExists()
        rule.onNodeWithText("Camera").assertExists()
        rule.onNodeWithText("Calendar").assertExists()
        rule.onNodeWithText("Music").assertDoesNotExist()
        rule.onNodeWithContentDescription("Jump to C").assertDoesNotExist() // no A–Z strip while searching
        snap("04-items-search")
        rule.onNodeWithContentDescription("Find item").performImeAction()
        assertEquals(listOf<UiEvent>(UiEvent.UseTopResult), events)
    }

    @Test fun itemsShowingHidden() {
        show(
            base.copy(
                menu = Menu.ITEMS,
                hidden = setOf("app.Podcasts", "app.Files"),
                showHidden = true,
                itemCursor = "app.Podcasts",
                message = "Showing 2 hidden items. Pick one and SHOW to bring it back.",
            ),
        )
        rule.onNodeWithText("SHOW").assertExists()
        rule.onNode(clickLabelled("Stop showing hidden items")).assertExists()
        snap("22-items-hidden")
    }

    @Test fun hiddenAppsStayOutOfTheBag() {
        show(base.copy(menu = Menu.ITEMS, hidden = setOf("app.Podcasts")))
        rule.onNodeWithText("Podcasts").assertDoesNotExist()
        rule.onNode(clickLabelled("Show 1 hidden items")).performClick()
        assertEquals(listOf<UiEvent>(UiEvent.ToggleShowHidden), events)
    }

    @Test fun letterStripJumps() {
        show(base.copy(menu = Menu.ITEMS))
        rule.onNodeWithContentDescription("Jump to W").performClick()
        rule.waitForIdle()
        assertEquals(listOf<UiEvent>(UiEvent.Jump('W')), events)
        rule.onNodeWithText("Weather").assertIsDisplayed()
        snap("16-items-jumped-to-w")
    }

    @Test fun magicPartySkills() {
        val phone = Fixtures.app("Phone")
        val messages = Fixtures.app("Messages")
        val browser = Fixtures.app("Browser")
        val newMessage = Fixtures.skill(messages, "compose", "New message")
        show(
            base.copy(
                menu = Menu.MAGIC,
                message = "Which spell will you cast? Your party has skills too.",
                skills = Skills.Known(
                    mapOf(
                        phone.key to listOf(Fixtures.skill(phone, "contact", "New contact"), Fixtures.skill(phone, "vm", "Voicemail")),
                        messages.key to listOf(newMessage, Fixtures.skill(messages, "search", "Search")),
                        browser.key to listOf(Fixtures.skill(browser, "tab", "New tab"), Fixtures.skill(browser, "private", "New private tab"), Fixtures.skill(browser, "dl", "Downloads")),
                    ),
                ),
            ),
        )
        rule.onNodeWithText("CAMERA").assertDoesNotExist() // Camera has no skills, so no heading
        rule.onNodeWithText("Downloads").performScrollTo()
        snap("15-magic-skills")
        rule.onNodeWithText("New message").performScrollTo().performClick()
        assertEquals(listOf<UiEvent>(UiEvent.UseSkill(newMessage)), events)
    }

    @Test fun magicSkillsNeedHomeApp() {
        show(base.copy(menu = Menu.MAGIC, skills = Skills.NotHome))
        rule.onNodeWithText("SET AS HOME APP").performScrollTo().performClick()
        assertEquals(listOf<UiEvent>(UiEvent.SetAsHome), events)
    }

    @Test fun magic() {
        show(base.copy(menu = Menu.MAGIC, torchOn = true, message = "You cast LIGHT! The flashlight flickers on."))
        snap("05-magic")
    }

    @Test fun equipEmberNoCrt() {
        show(base.copy(menu = Menu.EQUIP, settings = base.settings.copy(palette = WindowPalette.EMBER, crt = false), message = "Equipped EMBER windows."))
        snap("06-equip-ember")
    }

    @Test fun status() {
        show(base.copy(menu = Menu.STATUS, message = "Your vital signs, read from the phone."))
        snap("07-status")
    }

    @Test fun config() {
        show(base.copy(menu = Menu.CONFIG, settings = base.settings.copy(palette = WindowPalette.DUSK), message = "Adjust how this world behaves: touch, sound, motion and goals."))
        snap("08-config")
    }

    // ---- Settings: EQUIP is what you see, CONFIG how it behaves ----

    private val equipSettings = listOf("SKY", "WEATHER", "WALLPAPER", "CRT FILTER", "ICON STYLE", "PARTY SIZE", "BARD", "HIJRI DATE")
    private val configSettings =
        listOf("OPEN APPS", "SWIPE DOWN", "DOUBLE TAP LOCK", "ITEMS OPENS", "SOUND", "HAPTICS", "MOTION", "ROTATE", "STEP GOAL")

    @Test fun equipHoldsTheLooks() {
        show(base.copy(menu = Menu.EQUIP))
        // SKY is also the name of its group.
        equipSettings.forEach { rule.onAllNodesWithText(it, useUnmergedTree = true).assertCountEquals(if (it == "SKY") 2 else 1) }
        configSettings.forEach { rule.onAllNodesWithText(it, useUnmergedTree = true).assertCountEquals(0) }
    }

    @Test fun configHoldsTheBehavior() {
        show(base.copy(menu = Menu.CONFIG))
        configSettings.forEach { rule.onAllNodesWithText(it, useUnmergedTree = true).assertCountEquals(1) }
        (equipSettings - "SKY").forEach { rule.onAllNodesWithText(it, useUnmergedTree = true).assertCountEquals(0) }
    }

    /** Taps the far left of the row called [label], away from its switch. */
    private fun flip(label: String, wasOn: Boolean): UiEvent {
        rule.onNode(isToggleable() and hasText(label)).performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .run { if (wasOn) assertIsOn() else assertIsOff() }
            .performTouchInput { click(percentOffset(0.05f, 0.5f)) }
        return events.last()
    }

    @Test fun switchesFlipFromAnywhereOnTheirRow() {
        show(base.copy(menu = Menu.EQUIP))
        assertEquals(UiEvent.SetWeather(true), flip("WEATHER", wasOn = false))
        assertEquals(UiEvent.SetCrt(false), flip("CRT FILTER", wasOn = true))
        assertEquals(UiEvent.SetBard(false), flip("BARD", wasOn = true))
        assertEquals(UiEvent.SetHijri(true), flip("HIJRI DATE", wasOn = false))
    }

    @Test fun configSwitchesAndChoices() {
        show(base.copy(menu = Menu.CONFIG))
        assertEquals(UiEvent.SetDoubleTapLock(true), flip("DOUBLE TAP LOCK", wasOn = false))
        assertEquals(UiEvent.SetSound(false), flip("SOUND", wasOn = true))
        assertEquals(UiEvent.SetHaptics(false), flip("HAPTICS", wasOn = true))
        assertEquals(UiEvent.SetRotate(false), flip("ROTATE", wasOn = true))
        fun pick(choice: String): UiEvent {
            rule.onNodeWithText(choice).performScrollTo().performClick()
            return events.last()
        }
        assertEquals(UiEvent.SetSingleTap(true), pick("1 TAP"))
        assertEquals(UiEvent.SetSingleTap(false), pick("2 TAPS"))
        assertEquals(UiEvent.SetLetters(false), pick("ANDROID"))
        assertEquals(UiEvent.SetSearchKeyboard(false), pick("LIST"))
        assertEquals(UiEvent.SetMotion(Motion.LESS), pick("LESS"))
    }

    @Test fun equipChoices() {
        show(base.copy(menu = Menu.EQUIP))
        fun pick(choice: String): UiEvent {
            rule.onNodeWithText(choice).performScrollTo().performClick()
            return events.last()
        }
        assertEquals(UiEvent.SetPalette(WindowPalette.ROSE), pick("ROSE"))
        assertEquals(UiEvent.SetLand(Land.TOWN), pick("TOWN"))
        assertEquals(UiEvent.SetLand(Land.SEA), pick("SEA"))
        assertEquals(UiEvent.SetSky(Sky.NIGHT), pick("NIGHT"))
        assertEquals(UiEvent.UseLiveWallpaper, pick("LIVE"))
        assertEquals(UiEvent.UseLockPicture, pick("STILL"))
        assertEquals(UiEvent.SetPixelIcons(false), pick("ORIGINAL"))
        assertEquals(UiEvent.SetPartySize(8), pick("8"))
    }

    @Test fun homeAppButtonLeadsUntilItIsDone() {
        show(base.copy(menu = Menu.CONFIG, isHomeApp = false))
        rule.onNodeWithText("SET AS HOME APP").assertIsDisplayed().performClick()
        assertEquals(UiEvent.SetAsHome, events.last())
        rule.onNodeWithText("CHANGE").assertDoesNotExist()
        snap("110-config-not-home")
    }

    @Test fun theHomeAppOnlySaysSo() {
        show(base.copy(menu = Menu.CONFIG, isHomeApp = true))
        rule.onNodeWithText("SET AS HOME APP").assertDoesNotExist()
        rule.onNodeWithText("CHANGE").performScrollTo().performClick()
        assertEquals(UiEvent.SetAsHome, events.last())
    }

    @Test fun aboutLeadsToThePrivacyPolicy() {
        show(base.copy(menu = Menu.CONFIG))
        rule.onNodeWithText("READ").performScrollTo().performClick()
        assertEquals(listOf<UiEvent>(UiEvent.OpenPrivacy), events)
    }

    @Test fun arrowsShowWhereThereIsMore() {
        show(base.copy(menu = Menu.CONFIG, isHomeApp = true))
        rule.onNodeWithTag("more below").assertExists()
        rule.onNodeWithTag("more above").assertDoesNotExist()
        rule.onNodeWithText("Fonts: Press Start 2P", substring = true).performScrollTo()
        rule.onNodeWithTag("more below").assertDoesNotExist()
        rule.onNodeWithTag("more above").assertExists()
    }

    @Test fun noArrowsWhereEverythingFits() {
        show(base.copy(menu = Menu.STATUS))
        rule.onNodeWithTag("more below").assertDoesNotExist()
    }

    /** EQUIP and CONFIG, from the top and from the bottom. */
    private fun settingsShots(name: String) {
        var menu by mutableStateOf(Menu.EQUIP)
        rule.setContent {
            CompositionLocalProvider(
                LocalIconLoader provides FakeIcons(),
                LocalStillFrame provides true,
                LocalSkyMinute provides 30,
                LocalMoon provides MoonPhase(160.0),
            ) { HomeScreen(withHijri.copy(menu = menu, isHomeApp = true), { }) }
        }
        for (shown in listOf(Menu.EQUIP, Menu.CONFIG)) {
            menu = shown
            rule.waitForIdle()
            snap("$name-${shown.name.lowercase()}-top")
            rule.onNode(hasScrollAction()).performTouchInput { repeat(5) { swipeUp(durationMillis = 100) } }
            rule.waitForIdle()
            rule.onNodeWithTag("more below").assertDoesNotExist()
            snap("$name-${shown.name.lowercase()}-end")
        }
    }

    @Test fun settingsScreens() = settingsShots("111")

    @Test fun settingsScreensSmallWithLargeText() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        settingsShots("112-large-text")
    }

    @Test fun settingsScreensLandscape() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        settingsShots("113-landscape")
    }

    @Test fun statusSmallWithLargeText() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        show(base.copy(menu = Menu.STATUS, hud = base.hud.copy(steps = StepsState.NeedsPermission, gold = null)))
        snap("114-status-large-text")
    }

    @Test fun longPressWindow() {
        show(base.copy(actionTarget = Fixtures.app("Camera"), partyCursor = 2, message = "What will you do with CAMERA?"))
        rule.onNodeWithText("REMOVE").assertExists()
        rule.onNodeWithText("HIDE").assertExists()
        snap("09-long-press")
    }

    @Test fun launching() {
        show(base.copy(launching = Fixtures.app("Messages")))
        snap("10-launching")
    }

    @Test fun originalIconsMoss() {
        show(base.copy(settings = base.settings.copy(pixelIcons = false, palette = WindowPalette.MOSS)))
        snap("11-original-icons-moss")
    }

    @Test fun shortScreen() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        show(base)
        snap("12-short-screen")
    }

    // ---- Motion: with less motion, the dialogue does not type itself out ----

    /** Like [show], but with the real clock: the frame is not frozen for a screenshot. */
    private fun showLive(state: UiState, minute: Int = 23 * 60) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalIconLoader provides FakeIcons(), LocalSkyMinute provides minute) { HomeScreen(state, { events += it }) }
        }
        rule.mainClock.advanceTimeByFrame()
    }

    @Test fun dialogueTypesOutWithFullMotion() {
        showLive(base.copy(settings = base.settings.copy(motion = Motion.FULL)))
        // Only the invisible layout copy holds the whole line; the visible one is still typing.
        rule.onAllNodesWithText(base.message).assertCountEquals(1)
    }

    @Test fun dialogueAppearsAtOnceWithLessMotion() {
        showLive(base.copy(settings = base.settings.copy(motion = Motion.LESS)))
        rule.onAllNodesWithText(base.message).assertCountEquals(2)
    }

    @Test fun androidRemoveAnimationsCountsWhenMotionIsAuto() {
        showLive(base.copy(systemReducedMotion = true))
        rule.onAllNodesWithText(base.message).assertCountEquals(2)
    }

    // ---- Landscape: three columns; menus replace the right two ----

    @Test fun landscapeHome() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        show(base)
        rule.onNodeWithText("GUIDE").assertIsDisplayed()
        rule.onNodeWithText("Team sync").assertIsDisplayed()
        rule.onNodeWithText("CONFIG").assertIsDisplayed()
        snap("19-landscape")
    }

    @Test fun landscapeSmallPhone() {
        // A small phone on its side, after the status and navigation bars: about 300dp tall.
        RuntimeEnvironment.setQualifiers("w700dp-h300dp-land-xhdpi")
        show(base)
        rule.onNodeWithText("GUIDE").assertIsDisplayed()
        rule.onNodeWithText("Team sync").assertIsDisplayed()
        rule.onNodeWithText("BROWSER").assertIsDisplayed()
        snap("20-landscape-small")
    }

    @Test fun landscapeMenuKeepsThePartyInView() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        show(base.copy(menu = Menu.ITEMS, itemCursor = "app.Maps"))
        rule.onNodeWithText("PHONE").assertIsDisplayed()
        rule.onNodeWithText("Maps").assertIsDisplayed()
        rule.onNodeWithText("PHONE").performClick()
        assertEquals(listOf<UiEvent>(UiEvent.TapParty(0)), events)
        snap("21-landscape-items")
    }

    // ---- Large system text: followed up to 1.3x, and the screen still fits ----

    @Test fun largestTextOnShortScreen() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        RuntimeEnvironment.setFontScale(2f)
        show(base)
        rule.onNodeWithText("GUIDE").assertIsDisplayed() // the dialogue box isn't pushed off screen
        rule.onNodeWithText("4,210").assertIsDisplayed()
        snap("17-large-text-short-screen")
    }

    @Test fun largeTextLongPressButtonsFit() {
        RuntimeEnvironment.setFontScale(1.3f)
        show(base.copy(actionTarget = Fixtures.app("Camera"), partyCursor = 2, message = "What will you do with CAMERA?"))
        snap("23-large-text-long-press")
    }

    @Test fun largeTextItemsShowWholeNames() {
        RuntimeEnvironment.setFontScale(1.3f)
        show(base.copy(menu = Menu.ITEMS))
        rule.onNodeWithText("Calculator").assertIsDisplayed()
        snap("18-large-text-items")
    }

    @Test fun guidePageOnShortScreen() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        show(
            base.copy(
                hud = base.hud.copy(gold = null),
                message = "Fix: App info > three dots > Allow restricted settings.",
                dialogueContinues = true,
            ),
        )
        rule.onNode(clickLabelled("Continue")).assertExists()
        snap("13-guide-page-short-screen")
    }

    @Test fun longestGuidePagesFitOnShortScreen() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        show(base.copy(message = "Switch greyed out? Android locks it for apps from a file.", dialogueContinues = true))
        snap("13b-guide-page-short-screen")
    }

    @Test fun guidePageNormalScreen() {
        show(base.copy(hud = base.hud.copy(gold = null), message = "Switch greyed out? Android locks it for apps from a file.", dialogueContinues = true))
        rule.onNodeWithText("Switch greyed out? Android locks it for apps from a file.").performClick()
        assertEquals(listOf<UiEvent>(UiEvent.AdvanceDialogue), events)
        snap("14-guide-page")
    }

    private fun clickLabelled(label: String) = SemanticsMatcher("click label is '$label'") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    @Test fun plainMessagesAreNotTappable() {
        show(base)
        rule.onNode(clickLabelled("Continue")).assertDoesNotExist()
    }

    // ---- Consent ----

    /** All of them after each other, each with both answers in view. */
    private fun consentShots(name: String) {
        var asked by mutableStateOf(Consent.NOTIFICATIONS)
        rule.setContent {
            CompositionLocalProvider(LocalIconLoader provides FakeIcons(), LocalStillFrame provides true, LocalSkyMinute provides 23 * 60, LocalMoon provides MoonPhase(300.0)) {
                HomeScreen(base.copy(consent = asked), { events += it })
            }
        }
        for (consent in Consent.entries) {
            asked = consent
            rule.waitForIdle()
            rule.onNodeWithText(consent.title).assertIsDisplayed()
            rule.onNodeWithText("NOT NOW").assertIsDisplayed()
            rule.onNodeWithText("AGREE").assertIsDisplayed()
            snap("$name-${consent.name.lowercase()}")
        }
    }

    @Test fun consentWindows() = consentShots("150-consent")

    @Test fun consentWindowsSmallWithLargeText() {
        RuntimeEnvironment.setQualifiers("w360dp-h640dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        consentShots("151-consent-large-text")
    }

    @Test fun consentWindowsLandscape() {
        RuntimeEnvironment.setQualifiers("w740dp-h360dp-land-xhdpi")
        consentShots("152-consent-landscape")
    }

    @Test fun onlyItsButtonsAnswerAConsentWindow() {
        show(base.copy(menu = Menu.EQUIP, consent = Consent.WEATHER))
        // The menu behind it is out of reach, for TalkBack too.
        rule.onNodeWithText("BACK").assertDoesNotExist()
        rule.onNodeWithText("PHONE").assertDoesNotExist()
        rule.onRoot().performTouchInput {
            for (y in listOf(0.02f, 0.3f, 0.5f, 0.97f)) click(androidx.compose.ui.geometry.Offset(width * 0.5f, height * y))
            swipeUp()
        }
        assertEquals(emptyList<UiEvent>(), events)
        rule.onNodeWithText("NOT NOW").performClick()
        rule.onNodeWithText("AGREE").performClick()
        assertEquals(listOf(UiEvent.Decline, UiEvent.Agree), events)
    }

    // ---- Input reaches the right events ----

    @Test fun tapsAndHolds() {
        show(base)
        rule.onNodeWithText("ITEMS").performClick()
        rule.onNodeWithText("PHONE").performClick()
        rule.onNodeWithContentDescription("Phone, level 43").performTouchInput { longClick() }
        rule.onNodeWithText("Team sync").performClick()
        rule.onNodeWithText("unread").performClick()
        assertEquals(
            listOf(UiEvent.OpenMenu(Menu.ITEMS), UiEvent.TapParty(0), UiEvent.LongPress(Fixtures.app("Phone")), UiEvent.TapQuest, UiEvent.TapGold),
            events,
        )
    }

    @Test fun tapsOnAMenuBackgroundDoNotReachTheHomeScreen() {
        show(base.copy(menu = Menu.MAGIC))
        // Blank area of the MAGIC window, right over where the party sits.
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.3f, height * 0.62f)) }
        assertTrue(events.toString(), events.none { it is UiEvent.TapParty })
    }

    @Test fun swipeUpOpensItems() {
        show(base)
        rule.onRoot().performTouchInput { swipeUp(startY = bottom * 0.75f, endY = bottom * 0.3f) }
        assertTrue(events.toString(), UiEvent.OpenMenu(Menu.ITEMS) in events)
    }

    // ---- POUCHES ----

    private val pouches = listOf(
        Pouch(1, "GAMES", setOf("app.Music")),
        Pouch(2, "Travel", setOf("app.Maps", "app.Weather", "app.Calendar", "app.Photos")),
    )
    private val pouched = base.copy(menu = Menu.ITEMS, pouches = pouches)

    @Test fun pouchRow() {
        show(pouched.copy(openPouch = 2))
        rule.onNodeWithText("Maps").assertIsDisplayed()
        rule.onNodeWithText("Clock").assertDoesNotExist()
        rule.onNodeWithText("GAMES").performClick()
        rule.onNodeWithText("ALL").performClick()
        rule.onNodeWithText("+ NEW").performClick()
        rule.onNodeWithText("EDIT").performClick()
        assertEquals(listOf(UiEvent.OpenPouch(1), UiEvent.OpenPouch(null), UiEvent.NewPouch(), UiEvent.ToggleEditPouch), events)
        snap("45-pouch")
    }

    @Test fun searchLooksPastTheOpenPouch() {
        show(pouched.copy(openPouch = 1, query = "ma"))
        rule.onNodeWithText("Maps").assertIsDisplayed()
        rule.onNodeWithText("TRAVEL").assertDoesNotExist()
    }

    @Test fun pouchEditor() {
        show(pouched.copy(openPouch = 2, editingPouch = true))
        rule.onNodeWithContentDescription("Pouch name").performTextReplacement("TRIPS")
        rule.onNodeWithText("DONE").performClick()
        rule.onNodeWithText("DELETE").performClick()
        assertEquals(listOf(UiEvent.RenamePouch(2, "TRIPS"), UiEvent.ToggleEditPouch, UiEvent.DeletePouch(2)), events)
        snap("46-pouch-edit")
    }

    @Test fun emptyPouch() {
        show(pouched.copy(pouches = listOf(Pouch(3, "")), openPouch = 3))
        rule.onNodeWithText("POUCH 3").assertIsDisplayed()
        rule.onNodeWithText("Empty. Hold an item in ALL, then tap POUCH.").assertIsDisplayed()
    }

    @Test fun choosingAPouch() {
        val maps = Fixtures.app("Maps")
        show(base.copy(pouches = pouches, actionTarget = maps, choosingPouch = true))
        rule.onNodeWithText("POUCH: TRAVEL").performClick()
        rule.onNodeWithText("GAMES").performClick()
        rule.onNodeWithText("TRAVEL").performClick()
        snap("47-pouch-choose")
        assertEquals(listOf(UiEvent.ToggleChoosePouch, UiEvent.TogglePouch(maps, 1), UiEvent.TogglePouch(maps, 2)), events)
    }

    @Test fun pouchesOnItsSide() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        show(pouched.copy(openPouch = 2))
        rule.onNodeWithText("Maps").assertIsDisplayed()
        rule.onNodeWithText("EDIT").assertIsDisplayed()
        snap("49-pouch-landscape")
    }

    @Test fun choosingAPouchOnASmallPhoneOnItsSide() {
        RuntimeEnvironment.setQualifiers("w700dp-h300dp-land-xhdpi")
        show(base.copy(pouches = pouches, actionTarget = Fixtures.app("Maps"), choosingPouch = true))
        rule.onNodeWithText("TRAVEL").assertIsDisplayed()
        rule.onNodeWithText("MAPS").assertIsDisplayed()
        snap("48-pouch-choose-landscape")
    }

    // ---- BARD: the song that is playing ----

    private val song = Bard("Night Drive", "The Synth Knights", playing = true, packageName = "com.example.music")
    private val singing = base.copy(hud = base.hud.copy(bard = song))

    @Test fun bardOnTheHomeScreen() {
        show(singing)
        rule.onNodeWithText("SWIPE UP · ITEMS").assertIsDisplayed() // there is room for both
        rule.onNodeWithContentDescription("Now playing: Night Drive by The Synth Knights").performClick()
        rule.onNodeWithContentDescription("Previous song").performClick()
        rule.onNodeWithContentDescription("Pause").performClick()
        rule.onNodeWithContentDescription("Next song").performClick()
        assertEquals(listOf<UiEvent>(UiEvent.TapBard, UiEvent.BardPrevious, UiEvent.BardPlayPause, UiEvent.BardNext), events)
        snap("40-bard")
    }

    @Test fun bardTakesTheHintsPlaceOnShorterScreens() {
        // A common small phone, less its status and navigation bars.
        RuntimeEnvironment.setQualifiers("w360dp-h720dp-xhdpi")
        show(singing)
        rule.onNodeWithText("Night Drive").assertIsDisplayed()
        rule.onNodeWithText("SWIPE UP · ITEMS").assertDoesNotExist()
        rule.onNodeWithText("GUIDE").assertIsDisplayed()
        snap("41-bard-short")
    }

    @Test fun bardWithTheLargestTextOnAShortScreen() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        show(singing)
        rule.onNodeWithText("GUIDE").assertIsDisplayed()
        snap("42-bard-short-large-text")
    }

    @Test fun bardLandscape() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        show(singing.copy(hud = singing.hud.copy(bard = song.copy(playing = false))))
        rule.onNodeWithContentDescription("Play").assertIsDisplayed()
        snap("43-bard-landscape")
    }

    @Test fun bardInStatus() {
        show(singing.copy(menu = Menu.STATUS))
        rule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        snap("44-status-bard")
    }

    @Test fun silentBardInStatus() {
        show(base.copy(menu = Menu.STATUS, hud = base.hud.copy(gold = null)))
        rule.onNodeWithText("Tap to hear what is playing").performClick()
        assertEquals(listOf<UiEvent>(UiEvent.TapBard), events)
    }

    private fun letter(key: String, app: String, title: String, text: String, minutes: Int) =
        Letter(key, "com.example.$app", 0, app, title, text, System.currentTimeMillis() - minutes * 60_000L - 5_000)

    private val mail = listOf(
        letter("chat", "messages", "Ana", "Are we still on for lunch?\nThe place by the river has a table at one.", 4)
            .copy(preview = "The place by the river has a table at one.", canReply = true, actions = listOf(LetterAction(1, "Mark as read"))),
        letter("mail", "mail", "Your parcel is on its way", "It arrives tomorrow between 9 and 12. Someone has to be home to sign for it.", 38)
            .copy(actions = listOf(LetterAction(0, "Archive"), LetterAction(1, "Delete"))),
        letter("system", "system", "Software update ready", "Restart to finish installing.", 60 * 5).copy(appName = "System"),
        letter("route", "maps", "Turn left in 200 m", "Harbour Street", 12).copy(ongoing = true),
        letter("download", "files", "map-of-the-realm.pdf", "Downloading", 1).copy(ongoing = true, progress = 0.6f, canOpen = false),
    )
    private val letters = base.copy(menu = Menu.LETTERS, letters = mail, message = "3 letters await you. Tap to unfold, again to open.")

    @Test fun letters() {
        show(letters)
        rule.onNodeWithText("SYSTEM").assertIsDisplayed()
        rule.onNodeWithText("ONGOING").assertIsDisplayed()
        rule.onNodeWithText("Your parcel is on its way").performClick()
        rule.onNodeWithText("DISMISS ALL").performClick()
        rule.onNodeWithText("ANDROID").performClick()
        assertEquals(listOf(UiEvent.TapLetter("mail"), UiEvent.DismissAllLetters, UiEvent.OpenShade), events)
        snap("60-letters")
    }

    @Test fun lettersUnfolded() {
        show(letters.copy(letterCursor = "chat", message = "A letter from MESSAGES. Tap again to open it."))
        rule.onNodeWithText("OPEN").performClick()
        rule.onNodeWithText("REPLY").performClick()
        rule.onNodeWithText("MARK AS READ").performClick()
        rule.onNodeWithText("DISMISS").performClick()
        assertEquals(
            listOf(
                UiEvent.OpenLetter("chat"), UiEvent.StartReply("chat"),
                UiEvent.PressLetterAction("chat", LetterAction(1, "Mark as read")), UiEvent.DismissLetter("chat"),
            ),
            events,
        )
        snap("61-letters-unfolded")
    }

    @Test fun lettersAreDismissedBySwipingFarSideways() {
        show(letters)
        rule.onNodeWithText("Ana").performTouchInput { swipe(center, center.copy(x = center.x + 60f)) } // not far enough
        rule.onNodeWithText("Ana").performTouchInput { swipe(center, center.copy(x = center.x + 500f)) }
        rule.onNodeWithText("Turn left in 200 m").performTouchInput { swipe(center, center.copy(x = center.x + 500f)) } // ongoing
        assertEquals(listOf<UiEvent>(UiEvent.DismissLetter("chat")), events)
    }

    @Test fun letterReply() {
        show(letters.copy(letterCursor = "chat", reply = Reply("chat"), message = "What will you answer?"))
        rule.onNodeWithContentDescription("Reply").performTextReplacement("See you at one!")
        rule.onNodeWithContentDescription("Reply").performImeAction()
        rule.onNodeWithText("SEND").performClick()
        assertEquals(listOf(UiEvent.EditReply("See you at one!"), UiEvent.SendReply, UiEvent.SendReply), events)
        snap("62-letters-reply")
    }

    @Test fun lettersEmptyWithASong() {
        show(letters.copy(letters = emptyList(), hud = singing.hud.copy(gold = 0), message = "No letters await. A quiet day."))
        rule.onNodeWithText("The mailbox is empty.").assertIsDisplayed()
        rule.onNodeWithText("Night Drive").assertIsDisplayed()
        rule.onNodeWithText("DISMISS ALL").performClick() // nothing to dismiss
        assertEquals(emptyList<UiEvent>(), events)
        snap("63-letters-empty")
    }

    @Test fun lettersLandscape() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        show(letters.copy(letterCursor = "mail"))
        rule.onNodeWithText("DISMISS ALL").assertIsDisplayed()
        rule.onNodeWithText("ARCHIVE").assertExists()
        snap("64-letters-landscape")
    }

    @Test fun lettersOnAShortScreenWithLargeText() {
        RuntimeEnvironment.setQualifiers("w360dp-h700dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        show(letters.copy(letterCursor = "chat"))
        rule.onNodeWithText("REPLY").assertIsDisplayed()
        snap("65-letters-short-large-text")
    }

    @Test fun lettersIsNotAmongTheCommands() {
        show(base)
        rule.onNodeWithText("LETTERS").assertDoesNotExist()
        rule.onNodeWithText("CONFIG").assertIsDisplayed()
    }

    @Test fun portalOpensByCommandAndBySwipingLeft() {
        show(base)
        rule.onNodeWithText("PORTAL").performClick()
        // Up and down count for the other swipes, so a slightly slanted one still works.
        rule.onRoot().performTouchInput { swipe(percentOffset(0.8f, 0.7f), percentOffset(0.2f, 0.72f)) }
        assertEquals(listOf<UiEvent>(UiEvent.OpenPortal, UiEvent.OpenPortal), events)
    }

    @Test fun swipingRightOnTheHomeScreenDoesNothing() {
        show(base)
        rule.onRoot().performTouchInput { swipe(percentOffset(0.2f, 0.7f), percentOffset(0.8f, 0.7f)) }
        assertEquals(emptyList<UiEvent>(), events)
    }

    @Test fun itemsMenuInput() {
        show(base.copy(menu = Menu.ITEMS, itemCursor = "app.Music"))
        rule.onNodeWithText("Notes").performClick()
        // The command window's EQUIP is hidden from the tree while the menu covers it.
        rule.onNodeWithText("EQUIP").performClick()
        rule.onNodeWithText("BACK").performClick()
        assertEquals(
            listOf(UiEvent.TapItem(Fixtures.app("Notes")), UiEvent.Act(com.pocketquest.launcher.model.ItemAction.EQUIP, Fixtures.app("Music")), UiEvent.Back),
            events,
        )
    }

    // ---- Arabic ----

    private val arabicNames = listOf("مثاني", "القرآن الكريم", "Claude", "واتساب", "الإعدادات", "خرائط", "الصور", "تقويم أم القرى")
    private val arabicApps = arabicNames.mapIndexed { i, name -> Fixtures.apps[i].copy(label = name) }
    private val arabic = base.copy(apps = arabicApps, party = arabicApps.take(4), message = "القرآن الكريم, LV 2. Tap again to use.")

    @Test fun arabicParty() {
        show(arabic)
        rule.onNodeWithText("مثاني").assertIsDisplayed()
        snap("140-arabic-party")
    }

    @Test fun arabicPartyOfSix() {
        show(arabic.copy(party = arabicApps.take(6), settings = base.settings.copy(partySize = 6)))
        snap("141-arabic-six")
    }

    @Test fun arabicPartyOfEight() {
        show(arabic.copy(party = arabicApps, settings = base.settings.copy(partySize = 8)))
        snap("142-arabic-eight")
    }

    @Test fun arabicItems() {
        show(arabic.copy(menu = Menu.ITEMS, pouches = listOf(Pouch(1, "سفر", setOf(arabicApps[5].key)), Pouch(2, "ألعاب", emptySet()))))
        snap("143-arabic-items")
    }

    @Test fun arabicSearch() {
        show(arabic.copy(menu = Menu.ITEMS, query = "القر"))
        rule.onNodeWithContentDescription("Find item").performTextInput("آ")
        assertEquals(listOf<UiEvent>(UiEvent.Query("آالقر")), events.filterIsInstance<UiEvent.Query>())
        snap("144-arabic-search")
    }

    @Test fun arabicLetters() {
        val text = "السلام عليكم! هل نلتقي اليوم الساعة 5:30 مساءً في المقهى القديم؟ أحضر معك الكتاب من فضلك."
        val chat = mail.first { it.key == "chat" }.copy(title = "محمد أحمد", text = text, preview = text)
        show(letters.copy(letters = listOf(chat) + mail.filter { it.key != "chat" }, letterCursor = "chat"))
        snap("145-arabic-letters")
    }
}
