package com.pocketquest.launcher.ui.portal

import android.content.Context
import android.view.View
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import com.pocketquest.launcher.model.WidgetChoice
import com.pocketquest.launcher.model.WidgetTraits
import com.pocketquest.launcher.widgets.WidgetHost

/** Supplies PORTAL with widgets. The real one hosts the phone's; tests supply their own. */
interface WidgetViews {
    /** The live widget, or null when its app is gone. */
    fun view(context: Context, id: Int, onHold: () -> Unit, onSwipeRight: () -> Unit): View?
    fun resize(id: Int, widthDp: Float, heightDp: Float) = Unit
    fun traits(id: Int): WidgetTraits = WidgetTraits()
    suspend fun preview(choice: WidgetChoice): ImageBitmap? = null
}

val LocalWidgetViews = compositionLocalOf<WidgetViews> {
    object : WidgetViews {
        override fun view(context: Context, id: Int, onHold: () -> Unit, onSwipeRight: () -> Unit): View? = null
    }
}

class HostedWidgets(private val host: WidgetHost) : WidgetViews {
    override fun view(context: Context, id: Int, onHold: () -> Unit, onSwipeRight: () -> Unit) = host.view(context, id, onHold, onSwipeRight)
    override fun resize(id: Int, widthDp: Float, heightDp: Float) = host.resize(id, widthDp, heightDp)
    override fun traits(id: Int) = host.traits(id)
    override suspend fun preview(choice: WidgetChoice) = host.preview(choice)
}
