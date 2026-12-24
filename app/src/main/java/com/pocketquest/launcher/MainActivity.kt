package com.pocketquest.launcher

import android.annotation.SuppressLint
import android.app.SearchManager
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.ContentUris
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.pocketquest.launcher.hud.GoldListenerService
import com.pocketquest.launcher.hud.LockService
import com.pocketquest.launcher.model.Effect
import com.pocketquest.launcher.model.Spell
import com.pocketquest.launcher.ui.PocketQuestApp
import com.pocketquest.launcher.wallpaper.SkyWallpaperService
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    private var nightMode = 0
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.onPermissionResult()
    }

    private val askWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.onWidgetAnswer(it.resultCode == RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        setContent { PocketQuestApp(vm) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.effects.collect(::handle)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { vm.keepWeather() }
        }
        lifecycleScope.launch {
            // The live wallpaper need not move behind the 16-bit sky; PORTAL lets it show. RESUMED, because
            // Android's wallpaper preview and some lock screens leave a launcher behind them started.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    vm.state.map { !it.portalOpen }.collect { SkyWallpaperService.covered.value = it }
                } finally {
                    SkyWallpaperService.covered.value = false
                }
            }
        }
        lifecycleScope.launch {
            vm.state.map { it.settings.rotate }.distinctUntilChanged().collect { rotate ->
                // UNSPECIFIED follows Android's own auto-rotate switch.
                requestedOrientation = if (rotate) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.widgetHost.start()
    }

    override fun onStop() {
        super.onStop()
        vm.widgetHost.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        vm.widgetHost.clearViews()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        val night = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        // Widgets pick their dark or light look when they are built.
        if (night != nightMode) vm.widgetHost.clearViews()
        nightMode = night
        super.onConfigurationChanged(newConfig)
    }

    // Widget setup screens can only be opened the old way, by request code.
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == WIDGET_SETUP) vm.onWidgetSetUp(resultCode == RESULT_OK)
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            vm.onHome(alreadyShowing = hasWindowFocus() && intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT == 0)
        }
    }

    private fun handle(effect: Effect) {
        when (effect) {
            is Effect.Launch -> try {
                vm.apps.launch(effect.app, null, null)
            } catch (e: ActivityNotFoundException) {
                vm.onLaunchFailed(effect.app)
            } catch (e: SecurityException) {
                vm.onLaunchFailed(effect.app)
            }
            // A shortcut can vanish between reading and tapping it, or its profile can be locked.
            is Effect.LaunchSkill -> try {
                vm.apps.launchShortcut(effect.skill, null, null)
            } catch (e: ActivityNotFoundException) {
                vm.onSkillFailed(effect.skill)
            } catch (e: SecurityException) {
                vm.onSkillFailed(effect.skill)
            } catch (e: IllegalStateException) {
                vm.onSkillFailed(effect.skill)
            } catch (e: IllegalArgumentException) {
                vm.onSkillFailed(effect.skill)
            }
            is Effect.ShowInfo -> runCatching { vm.apps.showDetails(effect.app) }.onFailure { vm.onNothingToHandle() }
            is Effect.Uninstall -> start(vm.apps.uninstallIntent(effect.app))
            is Effect.CastSpell -> cast(effect.spell)
            is Effect.RequestPermission -> askPermission.launch(effect.permission)
            Effect.OpenNotificationAccess -> openNotificationAccess()
            Effect.OpenHomeSettings -> start(Intent(Settings.ACTION_HOME_SETTINGS))
            Effect.OpenPrivacy -> start(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY)))
            Effect.OpenLiveWallpaper -> openLiveWallpaper()
            Effect.OpenClock -> start(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            Effect.OpenBattery -> if (!tryStart(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))) start(Intent(Settings.ACTION_SETTINGS))
            Effect.ExpandNotifications -> if (!expandNotifications()) LockService.openShade()
            is Effect.OpenLetter -> if (!GoldListenerService.open(this, effect.key)) vm.onLetterFailed()
            is Effect.PressLetterAction -> if (!GoldListenerService.press(this, effect.key, effect.action)) vm.onLetterFailed()
            is Effect.SendReply -> if (!GoldListenerService.reply(this, effect.key, effect.text)) vm.onReplyFailed(effect.key, effect.text)
            Effect.LockScreen -> if (!LockService.lock()) vm.onLockFailed()
            Effect.OpenAccessibilitySettings -> start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            is Effect.AskForWidget -> try {
                askWidget.launch(vm.widgetHost.askIntent(effect.id, effect.choice))
            } catch (e: ActivityNotFoundException) {
                vm.onWidgetAnswer(allowed = false)
            }
            is Effect.SetUpWidget -> try {
                vm.widgetHost.openSetup(this, effect.id, WIDGET_SETUP)
            } catch (e: ActivityNotFoundException) {
                vm.onWidgetSetUp(done = false)
            } catch (e: SecurityException) {
                vm.onWidgetSetUp(done = false)
            }
            is Effect.OpenQuest -> start(
                if (effect.eventId != null) {
                    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, effect.eventId))
                } else {
                    Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                        .appendPath(System.currentTimeMillis().toString()).build())
                },
            )
        }
    }

    private fun cast(spell: Spell) {
        val intent = when (spell) {
            Spell.ALARM -> Intent(AlarmClock.ACTION_SET_ALARM)
            Spell.SNAP -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            Spell.SCRY -> Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "")
            Spell.SUMMON -> Intent(Intent.ACTION_DIAL)
            Spell.LIGHT -> return
        }
        if (!start(intent) && spell == Spell.SCRY) {
            start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER))
        }
    }

    /**
     * Opens Pocket Quest's own notification-access switch (Android 11+), or the list of
     * all apps with notification access where that screen doesn't exist.
     */
    private fun openNotificationAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(this, GoldListenerService::class.java).flattenToString(),
            )
            if (tryStart(detail)) return
        }
        start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** Android's preview of our live wallpaper, or its list of them where a phone has no such page. */
    private fun openLiveWallpaper() {
        val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, SkyWallpaperService.component(this))
        if (!tryStart(preview) && !tryStart(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))) vm.onNoLiveWallpaper()
    }

    /**
     * Pulls down the notification shade. Android has no public call for this; launchers use
     * the status bar service's expandNotificationsPanel, allowed by EXPAND_STATUS_BAR.
     * Returns false where a phone doesn't offer it; the lock service, if on, is tried next.
     */
    @SuppressLint("WrongConstant")
    private fun expandNotifications(): Boolean = try {
        val statusBar = getSystemService("statusbar") ?: error("no status bar service")
        statusBar.javaClass.getMethod("expandNotificationsPanel").invoke(statusBar)
        true
    } catch (e: Exception) {
        false
    }

    private fun tryStart(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    /** Starts [intent]; says so in the dialogue box when no app can handle it. */
    private fun start(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        vm.onNothingToHandle()
        false
    } catch (e: SecurityException) {
        vm.onNothingToHandle()
        false
    }

    private companion object {
        const val WIDGET_SETUP = 16

        /** From site/privacy.html, published by .github/workflows/pages.yml. */
        const val PRIVACY_POLICY = "https://abdoomar01.github.io/retro-launcher/privacy.html"
    }
}
