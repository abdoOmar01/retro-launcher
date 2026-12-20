package com.pocketquest.launcher.hud

import android.app.Notification
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Counts unread notifications for the GOLD window, in total and per app (for the badges on
 * party members). Only counts are kept; no notification content is read or stored. Runs
 * only after the player grants notification access.
 */
class GoldListenerService : NotificationListenerService() {
    override fun onListenerConnected() = recount()
    override fun onListenerDisconnected() {
        GoldCounter.count.value = null
        GoldCounter.byApp.value = emptyMap()
    }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = recount()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recount()

    private fun recount() {
        val active = try { activeNotifications } catch (e: SecurityException) { null } ?: return
        val unread = active.filter { counts(it) }
        val users = getSystemService(UserManager::class.java)
        GoldCounter.byApp.value = unread
            .groupingBy { GoldCounter.appKeyFor(it.packageName, users?.getSerialNumberForUser(it.user) ?: 0L) }
            .eachCount()
        GoldCounter.count.value = unread.size
    }

    private fun counts(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        return sbn.packageName != packageName &&
            sbn.isClearable &&
            !sbn.isOngoing &&
            (n.flags and Notification.FLAG_GROUP_SUMMARY) == 0
    }
}
