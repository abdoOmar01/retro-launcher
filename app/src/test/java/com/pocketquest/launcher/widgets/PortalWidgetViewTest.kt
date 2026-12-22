package com.pocketquest.launcher.widgets

import android.app.Activity
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ScrollView
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Holds, taps and swipes over a widget. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-mdpi")
class PortalWidgetViewTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private var clicks = 0
    private var holds = 0
    private var swipes = 0
    private var kept = false

    /** Notes whether the widget keeps the touch from PORTAL's own scrolling. */
    private val parent = object : FrameLayout(activity) {
        override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
            kept = kept || disallowIntercept
            super.requestDisallowInterceptTouchEvent(disallowIntercept)
        }
    }

    private fun widget(content: View): PortalWidgetView = PortalWidgetView(activity).also { w ->
        w.setOnLongClickListener { holds++; true }
        w.onSwipeRight = { swipes++ }
        w.addView(content, FrameLayout.LayoutParams(300, 200))
        parent.addView(w, FrameLayout.LayoutParams(300, 200))
        activity.setContentView(parent)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun touch(action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        MotionEvent.obtain(now, now, action, x, y, 0).also { parent.dispatchTouchEvent(it) }.recycle()
    }

    private fun pause(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun button() = View(activity).apply { setOnClickListener { clicks++ } }

    private fun list() = ScrollView(activity).apply { addView(View(activity).apply { minimumHeight = 2_000 }) }

    @Test fun `a tap reaches the widget`() {
        widget(button())
        touch(MotionEvent.ACTION_DOWN, 50f, 50f)
        touch(MotionEvent.ACTION_UP, 50f, 50f)
        pause(1_000)
        assertEquals(listOf(1, 0, 0), listOf(clicks, holds, swipes))
    }

    @Test fun `a hold opens the sheet and does not tap`() {
        widget(button())
        touch(MotionEvent.ACTION_DOWN, 50f, 50f)
        pause(1_000)
        touch(MotionEvent.ACTION_MOVE, 51f, 50f)
        touch(MotionEvent.ACTION_UP, 51f, 50f)
        pause(100)
        assertEquals(listOf(0, 1, 0), listOf(clicks, holds, swipes))
    }

    @Test fun `a hold works where the widget has nothing to tap`() {
        widget(View(activity))
        touch(MotionEvent.ACTION_DOWN, 50f, 50f)
        pause(1_000)
        assertEquals(1, holds)
    }

    @Test fun `dragging is no hold`() {
        widget(View(activity))
        touch(MotionEvent.ACTION_DOWN, 50f, 50f)
        touch(MotionEvent.ACTION_MOVE, 50f, 120f)
        pause(1_000)
        assertEquals(0, holds)
        assertEquals(false, kept)
    }

    @Test fun `a list in a widget keeps its drags`() {
        widget(list())
        touch(MotionEvent.ACTION_DOWN, 50f, 150f)
        assertEquals(true, kept)
    }

    @Test fun `a swipe right over a list goes back once`() {
        widget(list())
        touch(MotionEvent.ACTION_DOWN, 20f, 100f)
        for (x in listOf(60f, 100f, 140f, 200f, 260f)) touch(MotionEvent.ACTION_MOVE, x, 102f)
        touch(MotionEvent.ACTION_UP, 260f, 102f)
        assertEquals(1, swipes)
        assertEquals(0, holds)
    }
}
