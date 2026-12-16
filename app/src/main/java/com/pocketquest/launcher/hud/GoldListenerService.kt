package com.pocketquest.launcher.hud

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Counts unread notifications for the GOLD window. Only the count is kept; no notification
 * content is read or stored. Runs only after the player grants notification access.
 */
class GoldListenerService : NotificationListenerService() {
    override fun onListenerConnected() = recount()
    override fun onListenerDisconnected() { GoldCounter.count.value = null }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = recount()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recount()

    private fun recount() {
        val active = try { activeNotifications } catch (e: SecurityException) { null } ?: return
        GoldCounter.count.value = active.count { counts(it) }
    }

    private fun counts(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        return sbn.packageName != packageName &&
            sbn.isClearable &&
            !sbn.isOngoing &&
            (n.flags and Notification.FLAG_GROUP_SUMMARY) == 0
    }
}
