package com.pocketquest.launcher.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.abs

/**
 * Holds one widget. A widget handles its own taps, so this watches them go by to notice a
 * hold (which opens PORTAL's sheet) and lets lists inside a widget scroll.
 */
class PortalWidgetView(context: Context) : AppWidgetHostView(context) {
    /** A swipe to the right over a list, which PORTAL itself never gets to see. */
    var onSwipeRight: (() -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val swipe = 90 * resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var held = false
    private var swiped = false
    private var overList = false
    private val hold = Runnable {
        held = true
        performLongClick()
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        watch(event)
        // Taking the touch over cancels it for the widget, so a hold never also taps.
        return held || swiped
    }

    @SuppressLint("ClickableViewAccessibility") // Holds only; the widget's own views take the clicks.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // After a down that no child wanted, moves come straight here.
        if (event.actionMasked != MotionEvent.ACTION_DOWN) watch(event)
        return true
    }

    private fun watch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(hold)
                downX = event.x
                downY = event.y
                held = false
                swiped = false
                overList = scrollsAt(this, event.x, event.y)
                // Otherwise PORTAL's own scrolling would win every drag from the list.
                if (overList) parent?.requestDisallowInterceptTouchEvent(true)
                postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dx) > slop || abs(dy) > slop) removeCallbacks(hold)
                if (overList && !swiped && !held && dx > swipe && dx > 2 * abs(dy)) {
                    swiped = true
                    onSwipeRight?.invoke()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
        }
    }

    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        // A list inside the widget has started to scroll: this is no hold.
        if (disallowIntercept) removeCallbacks(hold)
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hold)
        super.onDetachedFromWindow()
    }

    /** Whether something under ([x], [y]) in [view] scrolls up or down. */
    private fun scrollsAt(view: View, x: Float, y: Float): Boolean {
        if (view.canScrollVertically(1) || view.canScrollVertically(-1)) return true
        if (view !is ViewGroup) return false
        for (i in view.childCount - 1 downTo 0) {
            val child = view.getChildAt(i)
            if (child.visibility != VISIBLE) continue
            val cx = x + view.scrollX - child.left - child.translationX
            val cy = y + view.scrollY - child.top - child.translationY
            if (cx < 0 || cy < 0 || cx >= child.width || cy >= child.height) continue
            if (scrollsAt(child, cx, cy)) return true
        }
        return false
    }
}
