package com.pocketquest.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.ui.components.LocalIconLoader
import com.pocketquest.launcher.ui.components.LocalSkyMinute
import com.pocketquest.launcher.ui.components.LocalStillFrame
import com.pocketquest.launcher.ui.home.HomeScreen
import com.pocketquest.launcher.ui.portal.LocalScreenCapture
import com.pocketquest.launcher.ui.portal.LocalWidgetViews
import com.pocketquest.launcher.ui.portal.PixelTransition
import com.pocketquest.launcher.ui.portal.PortalScreen
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The change between the 16-bit screen and PORTAL, frame by frame, over a stand-in wallpaper. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class PixelTransitionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val state = Fixtures.home.copy(widgets = FakeWidgets.placed.take(3))
    private val events = mutableListOf<UiEvent>()
    private var open by mutableStateOf(false)
    private var atOnce by mutableStateOf(false)
    private var wallpaper by mutableStateOf(true)
    private val pictures = ArrayDeque<ImageBitmap>()
    private var captures = 0
    private val recorded = mutableListOf<IntSize>()
    private var broken = false

    private fun picture(scale: Float = 1f): Bitmap {
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap((view.width * scale).toInt(), (view.height * scale).toInt(), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap).apply { scale(scale, scale) })
        return bitmap
    }

    private fun snap(name: String) {
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { picture().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Pictures both screens at rest, as the phone's graphics would, then goes back to the 16-bit one. */
    private fun start() {
        rule.activity.window.setBackgroundDrawable(null)
        rule.setContent {
            CompositionLocalProvider(
                LocalIconLoader provides FakeIcons(), LocalWidgetViews provides FakeWidgets(),
                LocalStillFrame provides true, LocalSkyMinute provides 23 * 60,
                LocalScreenCapture provides { layer ->
                    captures++
                    recorded += layer.size
                    if (broken) error("no graphics")
                    pictures.removeFirst().also { p -> pictures.addLast(p) }
                },
            ) {
                val sunset = Brush.verticalGradient(listOf(Color(0xFFF8B195), Color(0xFFC06C84), Color(0xFF355C7D)))
                Box(Modifier.fillMaxSize().then(if (wallpaper) Modifier.background(sunset) else Modifier)) {
                    PixelTransition(open, atOnce, { away -> HomeScreen(state, { events += it }, away = away) }, { PortalScreen(state, { events += it }) })
                }
            }
        }
        atOnce = true
        wallpaper = false
        rule.waitForIdle()
        pictures += picture(0.5f).asImageBitmap()
        open = true
        rule.waitForIdle()
        pictures += picture(0.5f).asImageBitmap()
        open = false
        rule.waitForIdle()
        atOnce = false
        wallpaper = true
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
    }

    /** With the clock stopped, Compose only hears of a change when told. */
    private fun change(block: () -> Unit) = rule.runOnUiThread {
        block()
        Snapshot.sendApplyNotifications()
    }

    /** Runs frames, drawing each as a phone would, until [captures] pictures are taken and the first step is up. */
    private fun toFirstStep(wanted: Int = 2) {
        repeat(200) {
            rule.mainClock.advanceTimeByFrame()
            rule.runOnUiThread { picture() }
            if (captures == wanted) {
                Thread.sleep(150) // the frames are worked out on another thread
                rule.mainClock.advanceTimeByFrame()
                rule.mainClock.advanceTimeByFrame()
                return
            }
            Thread.sleep(5)
        }
        throw AssertionError("no pictures were taken")
    }

    @Test fun theWayIn() {
        start()
        change { open = true }
        toFirstStep()
        rule.mainClock.advanceTimeBy(55)
        snap("35-warp-1-blocks")
        rule.onRoot().performTouchInput { click() } // taps wait
        rule.mainClock.advanceTimeBy(55 * 4)
        snap("36-warp-2-turning")
        rule.mainClock.advanceTimeBy(55 * 3)
        snap("37-warp-3-resolving")
        assertTrue(events.toString(), events.isEmpty())
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Add widget").assertIsDisplayed()
        rule.onNodeWithText("ITEMS").assertDoesNotExist()
    }

    /** Both screens are recorded while they are drawn, at one pixel per dp. */
    @Test fun screensAreRecordedAsTheyAreDrawn() {
        start()
        change { open = true }
        toFirstStep()
        assertEquals(listOf(IntSize(390, 844), IntSize(390, 844)), recorded)
    }

    @Test fun andBack() {
        start()
        change { atOnce = true; open = true }
        rule.mainClock.advanceTimeBy(200)
        change { atOnce = false; open = false }
        toFirstStep()
        rule.mainClock.advanceTimeBy(2_000)
        rule.onNodeWithText("ITEMS").assertIsDisplayed()
        rule.onNodeWithText("Add widget").assertDoesNotExist()
        snap("38-warp-home-again")
    }

    @Test fun lessMotionSwapsAtOnce() {
        start()
        change { atOnce = true; open = true }
        rule.mainClock.advanceTimeBy(50)
        rule.onNodeWithText("ITEMS").assertDoesNotExist()
        assertEquals(0, captures)
    }

    @Test fun aPhoneThatRefusesPicturesStillGetsThere() {
        start()
        broken = true
        change { open = true }
        rule.mainClock.advanceTimeBy(200)
        rule.onNodeWithText("Add widget").assertIsDisplayed()
        rule.onNodeWithText("ITEMS").assertDoesNotExist()
        assertEquals(1, captures)
    }

    @Test fun changingYourMindMidwayGoesStraightBack() {
        start()
        change { open = true }
        toFirstStep()
        change { open = false }
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("Add widget").assertDoesNotExist()
        rule.onNodeWithText("ITEMS").assertIsDisplayed()
        rule.onNodeWithText("ITEMS").performTouchInput { click() }
        rule.mainClock.advanceTimeBy(100)
        assertEquals(1, events.size)
    }
}
