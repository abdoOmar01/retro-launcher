package com.pocketquest.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import androidx.core.net.toUri
import com.pocketquest.launcher.model.AppEntry
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.ConcurrentHashMap

/** Reads launchable apps through [LauncherApps], for every profile (work profile included). */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val infos = ConcurrentHashMap<String, LauncherActivityInfo>()

    /** Emits once now and again whenever an app is installed, removed or changed. */
    fun changes(): Flow<Unit> = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) { trySend(Unit) }
            override fun onPackageAdded(packageName: String?, user: UserHandle?) { trySend(Unit) }
            override fun onPackageChanged(packageName: String?, user: UserHandle?) { trySend(Unit) }
            override fun onPackagesAvailable(names: Array<out String>?, user: UserHandle?, replacing: Boolean) { trySend(Unit) }
            override fun onPackagesUnavailable(names: Array<out String>?, user: UserHandle?, replacing: Boolean) { trySend(Unit) }
        }
        trySend(Unit)
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        awaitClose { launcherApps.unregisterCallback(callback) }
    }

    /** All launchable activities except this launcher itself, sorted by name. */
    fun load(): List<AppEntry> {
        val fresh = HashMap<String, LauncherActivityInfo>()
        val entries = userManager.userProfiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user)
                .filter { it.componentName.packageName != context.packageName }
                .map { info ->
                    val key = "${info.componentName.flattenToShortString()}#$serial"
                    fresh[key] = info
                    AppEntry(
                        key = key,
                        label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName },
                        packageName = info.componentName.packageName,
                        className = info.componentName.className,
                        userSerial = serial,
                    )
                }
        }
        infos.keys.retainAll(fresh.keys)
        infos.putAll(fresh)
        return entries.sortedBy { it.label.lowercase() }
    }

    fun icon(app: AppEntry): Drawable? = infos[app.key]?.getBadgedIcon(0)

    /** Changes whenever the app is updated, so cached pixel icons are rebuilt. */
    fun versionStamp(app: AppEntry): Long = try {
        context.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
    } catch (e: PackageManager.NameNotFoundException) {
        0L
    }

    fun launch(app: AppEntry, bounds: Rect?, options: Bundle?) {
        val info = infos[app.key] ?: return
        launcherApps.startMainActivity(info.componentName, info.user, bounds, options)
    }

    fun showDetails(app: AppEntry) {
        val info = infos[app.key] ?: return
        launcherApps.startAppDetailsActivity(info.componentName, info.user, null, null)
    }

    fun uninstallIntent(app: AppEntry): Intent =
        Intent(Intent.ACTION_DELETE, "package:${app.packageName}".toUri())
            .putExtra(Intent.EXTRA_USER, infos[app.key]?.user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * A starting party for a new player: the default phone, messaging, camera and browser
     * apps when they can be found, then the first apps alphabetically.
     */
    fun defaultParty(apps: List<AppEntry>): List<String> {
        val pm = context.packageManager
        val wanted = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
        ).mapNotNull { intent ->
            val pkg = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            apps.firstOrNull { it.packageName == pkg }?.key
        }.distinct()
        return (wanted + apps.map { it.key }).distinct().take(PARTY_SIZE)
    }

    fun componentOf(app: AppEntry) = ComponentName(app.packageName, app.className)

    companion object { const val PARTY_SIZE = 4 }
}
