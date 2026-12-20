package com.pocketquest.launcher.hud

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

/**
 * Locks the screen for double tap to lock. Android offers launchers no other way short of
 * device admin. It asks for no events and cannot read the screen (see res/xml/lock_service.xml).
 */
class LockService : AccessibilityService() {
    override fun onServiceConnected() {
        current = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        current = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        current = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var current: WeakReference<LockService>? = null

        /** Locking from a service needs Android 9. */
        val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

        /** Locks the screen; false when the service isn't running or Android is too old. */
        fun lock(): Boolean {
            if (!supported) return false
            return current?.get()?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
        }

        /** Pulls down the notification shade; false when the service isn't running. */
        fun openShade(): Boolean = current?.get()?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) ?: false

        /** Whether the player has switched the service on in Android's accessibility settings. */
        fun enabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(context, LockService::class.java)
            return flat.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
