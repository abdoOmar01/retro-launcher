package com.pocketquest.launcher.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.pocketquest.launcher.model.PlacedWidget
import com.pocketquest.launcher.model.UiEvent
import com.pocketquest.launcher.model.UiState
import com.pocketquest.launcher.model.WidgetChoice
import com.pocketquest.launcher.model.WidgetTraits
import com.pocketquest.launcher.ui.components.LocalStillFrame
import com.pocketquest.launcher.ui.portal.LocalWidgetViews
import com.pocketquest.launcher.ui.portal.PortalScreen
import com.pocketquest.launcher.ui.portal.WidgetViews
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Colored cards in place of real widgets. Id 99 is a widget whose app is gone. */
class FakeWidgets : WidgetViews {
    val sizes = mutableMapOf<Int, Pair<Float, Float>>()

    override fun view(context: Context, id: Int, onHold: () -> Unit, onSwipeRight: () -> Unit): View? {
        if (id == 99) return null
        val (text, colors) = looks.getValue(id)
        return TextView(context).apply {
            this.text = text
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = 48f }
            setOnLongClickListener { onHold(); true }
        }
    }

    override fun resize(id: Int, widthDp: Float, heightDp: Float) { sizes[id] = widthDp to heightDp }

    override fun traits(id: Int) = WidgetTraits(resizeX = id != 3, minY = 2, hasSettings = id == 1)

    override suspend fun preview(choice: WidgetChoice): ImageBitmap {
        val b = Bitmap.createBitmap(choice.spanX * 120, choice.spanY * 120, Bitmap.Config.ARGB_8888)
        GradientDrawable(GradientDrawable.Orientation.TL_BR, looks.getValue(1).second).apply { cornerRadius = 40f; setBounds(0, 0, b.width, b.height) }.draw(Canvas(b))
        return b.asImageBitmap()
    }

    companion object {
        val looks = mapOf(
            1 to ("21°  Partly cloudy" to intArrayOf(0xFF2F80ED.toInt(), 0xFF56CCF2.toInt())),
            2 to ("Night Drive" to intArrayOf(0xFF8E2DE2.toInt(), 0xFFE94057.toInt())),
            3 to ("Tue 22" to intArrayOf(0xFFF2994A.toInt(), 0xFFF2C94C.toInt())),
        )
        val placed = listOf(
            PlacedWidget(1, "com.example.weather/.W", "Forecast", 4, 2),
            PlacedWidget(2, "com.example.music/.W", "Player", 2, 2),
            PlacedWidget(3, "com.example.calendar/.W", "Date", 2, 1),
            PlacedWidget(99, "com.example.gone/.W", "Old notes", 2, 1),
        )
    }
}

/** The full-color widget screen, rendered with stand-in widgets over a stand-in wallpaper. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class PortalTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<UiEvent>()
    private val widgets = FakeWidgets()
    private val base = Fixtures.home.copy(portalOpen = true, widgets = FakeWidgets.placed)
    private val choices = listOf(
        WidgetChoice("a", "a/.A", 0, "Calendar", "Agenda", 4, 3),
        WidgetChoice("b", "b/.B", 0, "Weather", "Forecast", 4, 2),
        WidgetChoice("c", "b/.C", 0, "Weather", "Now", 2, 1),
    )

    private fun show(state: UiState) {
        rule.setContent {
            CompositionLocalProvider(LocalWidgetViews provides widgets, LocalStillFrame provides true) {
                Box(Modifier.background(Brush.verticalGradient(listOf(Color(0xFFF8B195), Color(0xFFC06C84), Color(0xFF355C7D))))) {
                    PortalScreen(state, { events += it })
                }
            }
        }
        rule.waitForIdle()
    }

    private fun snap(name: String) {
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun empty() {
        show(base.copy(widgets = emptyList()))
        rule.onNodeWithText("No widgets yet").assertIsDisplayed()
        rule.onNodeWithText("Add widget").performClick()
        rule.onNodeWithText("16-BIT").performClick()
        assertEquals(listOf(UiEvent.PickWidget, UiEvent.ClosePortal), events)
        snap("50-portal-empty")
    }

    @Test fun filled() {
        show(base)
        rule.onNodeWithText("Old notes is gone").assertIsDisplayed()
        // 4 columns share 390 - 32 of padding; a full-width widget gets it all.
        assertEquals(358f, widgets.sizes.getValue(1).first, 0.5f)
        assertEquals(176f, widgets.sizes.getValue(1).second, 0.5f)
        rule.onNodeWithContentDescription("Remove Old notes").performClick()
        assertEquals(listOf<UiEvent>(UiEvent.RemoveWidget(99)), events)
        snap("51-portal")
    }

    @Test fun landscape() {
        RuntimeEnvironment.setQualifiers("w844dp-h390dp-land-xhdpi")
        show(base)
        rule.onNodeWithText("Old notes is gone").assertIsDisplayed()
        snap("52-portal-landscape")
    }

    @Test fun holdingAWidgetOpensItsSheet() {
        show(base)
        rule.runOnIdle { rule.activity.findText("Night Drive")!!.performLongClick() }
        assertEquals(listOf<UiEvent>(UiEvent.HoldWidget(2)), events)
    }

    @Test fun holdSheet() {
        show(base.copy(heldWidget = 1))
        rule.onNodeWithContentDescription("More width").assertIsNotEnabled() // already full width
        rule.onNodeWithContentDescription("Less height").assertIsNotEnabled() // its app needs two rows
        rule.onNodeWithText("Earlier").assertIsNotEnabled()
        rule.onNodeWithContentDescription("More height").performClick()
        rule.onNodeWithText("Later").performClick()
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Remove").performClick()
        rule.onNodeWithText("Done").performClick()
        assertEquals(
            listOf(UiEvent.ResizeWidget(1, 4, 3), UiEvent.MoveWidget(1, 1), UiEvent.OpenWidgetSettings(1), UiEvent.RemoveWidget(1), UiEvent.Back),
            events,
        )
        snap("53-portal-hold")
    }

    @Test fun sheetOnlyOffersWhatTheWidgetAllows() {
        show(base.copy(heldWidget = 3))
        rule.onNodeWithContentDescription("More width").assertDoesNotExist()
        rule.onNodeWithText("Settings").assertDoesNotExist()
        rule.onRoot().performTouchInput { click(percentOffset(0.5f, 0.1f)) } // outside the sheet closes it
        assertEquals(listOf<UiEvent>(UiEvent.Back), events)
    }

    @Test fun picker() {
        show(base.copy(pickingWidget = true, widgetChoices = choices))
        rule.onNodeWithText("Forecast").assertDoesNotExist()
        rule.onNodeWithText("Weather").performClick()
        rule.onNodeWithText("2 × 1").assertIsDisplayed()
        snap("54-portal-picker")
        rule.onNodeWithText("Forecast").performClick()
        assertEquals(listOf<UiEvent>(UiEvent.AddWidget(choices[1])), events)
    }

    @Test fun swipingRightGoesBackEvenFromAWidget() {
        show(base)
        rule.onRoot().performTouchInput { swipe(percentOffset(0.2f, 0.2f), percentOffset(0.8f, 0.21f)) }
        assertEquals(listOf<UiEvent>(UiEvent.ClosePortal), events)
    }

    private fun ComponentActivity.findText(text: String): View? {
        fun find(v: View): View? {
            if (v is TextView && v.text.toString() == text) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        return find(window.decorView)
    }
}
