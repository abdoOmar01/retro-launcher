package com.pocketquest.launcher.widgets

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.pocketquest.launcher.model.WidgetChoice
import com.pocketquest.launcher.model.WidgetGrid
import com.pocketquest.launcher.model.WidgetTraits
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Hosts other apps' widgets for the PORTAL screen, through Android's [AppWidgetHost]. */
class WidgetHost(private val context: Context) {
    private val manager: AppWidgetManager? = AppWidgetManager.getInstance(context)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val infos = ConcurrentHashMap<String, AppWidgetProviderInfo>()

    /** Live widget views, kept so opening PORTAL again does not build them anew. */
    private val views = HashMap<Int, PortalWidgetView>()

    private val host = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
            PortalWidgetView(context)
    }

    // ---- Lifecycle ----

    /** Widgets update only between [start] and [stop]. */
    fun start() {
        // Android throws when an app's pending updates are too large to deliver at once;
        // listening has still begun, and the widgets catch up on their next update.
        runCatching { host.startListening() }
    }

    fun stop() {
        runCatching { host.stopListening() }
    }

    /** Lets go of the views, which hold on to their Activity. */
    fun clearViews() = views.clear()

    // ---- The picker ----

    /** Every home-screen widget on offer, in every unlocked profile, by app name and then widget name. */
    fun choices(): List<WidgetChoice> {
        val manager = manager ?: return emptyList()
        val pm = context.packageManager
        val fresh = HashMap<String, AppWidgetProviderInfo>()
        val list = userManager.userProfiles.filter { !userManager.isQuietModeEnabled(it) }.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            manager.getInstalledProvidersForProfile(user).filter(::offered).map { info ->
                val provider = info.provider.flattenToString()
                val key = "$provider#$serial"
                fresh[key] = info
                val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString() }
                    .getOrDefault(info.provider.packageName)
                WidgetChoice(
                    key = key,
                    provider = provider,
                    userSerial = serial,
                    appLabel = pm.getUserBadgedLabel(app, user).toString(),
                    label = info.loadLabel(pm)?.trim().orEmpty().ifEmpty { app },
                    spanX = spanX(info),
                    spanY = spanY(info),
                )
            }
        }
        infos.keys.retainAll(fresh.keys)
        infos.putAll(fresh)
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        return list.sortedWith { a, b ->
            collator.compare(a.appLabel, b.appLabel).takeIf { it != 0 } ?: collator.compare(a.label, b.label)
        }
    }

    private fun offered(info: AppWidgetProviderInfo): Boolean {
        if (info.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN == 0) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0
    }

    private fun dp(px: Int) = (px / context.resources.displayMetrics.density).roundToInt()

    private fun spanX(info: AppWidgetProviderInfo): Int {
        val target = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.targetCellWidth else 0
        return if (target > 0) target.coerceAtMost(WidgetGrid.COLUMNS) else WidgetGrid.spanFor(dp(info.minWidth), WidgetGrid.COLUMNS)
    }

    private fun spanY(info: AppWidgetProviderInfo): Int {
        val target = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.targetCellHeight else 0
        return if (target > 0) target.coerceAtMost(WidgetGrid.MAX_SPAN_Y) else WidgetGrid.spanFor(dp(info.minHeight), WidgetGrid.MAX_SPAN_Y)
    }

    /**
     * A picture of the widget: the one its app drew for today (Android 15+), its preview
     * layout (12+), or its preview image. Null when it has none of them.
     */
    suspend fun preview(choice: WidgetChoice): ImageBitmap? {
        val info = infos[choice.key] ?: return null
        val density = context.resources.displayMetrics.density
        val width = (choice.spanX * 80 * density).roundToInt()
        val height = (choice.spanY * 80 * density).roundToInt()
        // Views can only be built on the main thread.
        val drawn = withContext(Dispatchers.Main) {
            runCatching { previewViews(info)?.let { draw(it, width, height) } }.getOrNull()
        }
        if (drawn != null) return drawn.asImageBitmap()
        return withContext(Dispatchers.IO) {
            runCatching { info.loadPreviewImage(context, 0)?.let { render(it, width) } }.getOrNull()?.asImageBitmap()
        }
    }

    private fun previewViews(info: AppWidgetProviderInfo): RemoteViews? {
        val home = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && info.generatedPreviewCategories and home != 0) {
            manager?.getWidgetPreview(info.provider, info.profile, home)?.let { return it }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.previewLayout != 0) {
            return RemoteViews(info.provider.packageName, info.previewLayout)
        }
        return null
    }

    private fun draw(remote: RemoteViews, width: Int, height: Int): Bitmap {
        val parent = FrameLayout(context)
        parent.addView(remote.apply(context, parent))
        parent.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        parent.layout(0, 0, width, height)
        return createBitmap(width, height).also { parent.draw(Canvas(it)) }
    }

    private fun render(drawable: Drawable, maxWidth: Int): Bitmap {
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: maxWidth
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: maxWidth
        val scale = (maxWidth / w.toFloat()).coerceAtMost(1f)
        val bitmap = createBitmap((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
        drawable.setBounds(0, 0, bitmap.width, bitmap.height)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }

    // ---- Adding and removing ----

    fun allocate(): Int = host.allocateAppWidgetId()

    /** Ids Android holds for this launcher. */
    fun ids(): Set<Int> = host.appWidgetIds.toSet()

    fun delete(id: Int) {
        views.remove(id)
        host.deleteAppWidgetId(id)
    }

    /** Ties [id] to the chosen widget. False when Android wants the player's yes first: see [askIntent]. */
    fun bind(id: Int, choice: WidgetChoice): Boolean {
        val info = infos[choice.key] ?: return false
        return manager?.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) == true
    }

    /** Android's own "Allow Pocket Quest to create widgets?" prompt. */
    fun askIntent(id: Int, choice: WidgetChoice): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, ComponentName.unflattenFromString(choice.provider))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, infos[choice.key]?.profile)

    /** Whether the widget must be set up before it shows anything. */
    fun needsSetup(id: Int): Boolean {
        val info = info(id) ?: return false
        if (info.configure == null) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val optional = AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE or AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL
        return info.widgetFeatures and optional != optional
    }

    /** Opens the widget's setup screen; [requestCode] comes back through onActivityResult. */
    fun openSetup(activity: Activity, id: Int, requestCode: Int) {
        val options: Bundle? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // From Android 14 the sender has to say that the screen may open.
            val allow = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
            } else {
                @Suppress("DEPRECATION") ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(allow).toBundle()
        } else {
            null
        }
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, options)
    }

    // ---- On screen ----

    private fun info(id: Int): AppWidgetProviderInfo? = manager?.getAppWidgetInfo(id)

    fun traits(id: Int): WidgetTraits {
        // Its app is gone: only moving and removing make sense.
        val info = info(id) ?: return WidgetTraits(resizeX = false, resizeY = false)
        val minWidth = if (info.minResizeWidth > 0) minOf(info.minResizeWidth, info.minWidth) else info.minWidth
        val minHeight = if (info.minResizeHeight > 0) minOf(info.minResizeHeight, info.minHeight) else info.minHeight
        return WidgetTraits(
            resizeX = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0,
            resizeY = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0,
            minX = WidgetGrid.spanFor(dp(minWidth), WidgetGrid.COLUMNS),
            minY = WidgetGrid.spanFor(dp(minHeight), WidgetGrid.MAX_SPAN_Y),
            hasSettings = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.configure != null &&
                info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0,
        )
    }

    /** The live widget, free of any earlier parent, or null when its app is gone. */
    fun view(activity: Context, id: Int, onHold: () -> Unit, onSwipeRight: () -> Unit): View? {
        val info = info(id) ?: return null
        val view = views[id]
            ?: runCatching { host.createView(activity, id, info) as PortalWidgetView }.getOrNull()?.also { views[id] = it }
            ?: return null
        view.setOnLongClickListener { onHold(); true }
        view.onSwipeRight = onSwipeRight
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    /** Tells the widget's app how much room it has, so it can pick a fitting layout. */
    fun resize(id: Int, widthDp: Float, heightDp: Float) {
        val view = views[id] ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            view.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
        } else {
            val w = widthDp.toInt()
            val h = heightDp.toInt()
            @Suppress("DEPRECATION") view.updateAppWidgetSize(null, w, h, w, h)
        }
    }

    private companion object {
        const val HOST_ID = 1616
    }
}
