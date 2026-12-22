package com.pocketquest.launcher.hud

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.pocketquest.launcher.model.Letter
import com.pocketquest.launcher.model.LetterAction
import java.lang.ref.WeakReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Counts unread notifications for the GOLD window, in total and per app (for the badges on
 * party members), and hands them to LETTERS. What they say is only read while that window is
 * open ([letters]), and nothing of it is stored. Runs only after the player grants
 * notification access.
 */
class GoldListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        current = WeakReference(this)
        recount()
    }

    override fun onListenerDisconnected() {
        current = null
        GoldCounter.count.value = null
        GoldCounter.byApp.value = emptyMap()
        _changes.update { it + 1 }
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = recount()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recount()

    private fun recount() {
        val unread = (active() ?: return).filter { counts(it) }
        val users = getSystemService(UserManager::class.java)
        GoldCounter.byApp.value = unread
            .groupingBy { GoldCounter.appKeyFor(it.packageName, users?.getSerialNumberForUser(it.user) ?: 0L) }
            .eachCount()
        GoldCounter.count.value = unread.size
        _changes.update { it + 1 }
    }

    /** Every notification but the launcher's own; null when Android won't say. */
    private fun active(): List<StatusBarNotification>? =
        try { activeNotifications } catch (e: SecurityException) { null }?.filter { it.packageName != packageName }

    private fun find(key: String): StatusBarNotification? = active()?.firstOrNull { it.key == key }

    private fun counts(sbn: StatusBarNotification): Boolean = sbn.isClearable && !sbn.isOngoing && !sbn.isSummary

    private fun readLetters(): List<Letter> {
        val order = try { currentRanking?.orderedKeys } catch (e: SecurityException) { null }
        val users = getSystemService(UserManager::class.java)
        return LetterReader.read(active().orEmpty(), order.orEmpty().toList(), { users?.getSerialNumberForUser(it) ?: 0L }, ::appName)
    }

    /** For senders that are not in ITEMS, such as Android itself. */
    private fun appName(sbn: StatusBarNotification): String {
        val info = try {
            getSystemService(LauncherApps::class.java)?.getApplicationInfo(sbn.packageName, 0, sbn.user)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } catch (e: SecurityException) {
            null
        }
        return info?.loadLabel(packageManager)?.toString()?.trim().orEmpty().ifEmpty { sbn.packageName }
    }

    private fun cancel(keys: Set<String>) {
        val active = active().orEmpty()
        val going = active.filter { it.key in keys }
        // A group's summary is not listed, so it would be left behind when its last member goes.
        val emptied = going.map { it.groupKey }.toSet() - active.filter { !it.isSummary && it.key !in keys }.map { it.groupKey }.toSet()
        val summaries = active.filter { it.isSummary && it.isClearable && it.groupKey in emptied }
        cancelNotifications((going + summaries).map { it.key }.distinct().toTypedArray())
    }

    companion object {
        @Volatile private var current: WeakReference<GoldListenerService>? = null

        private val _changes = MutableStateFlow(0)

        /** Moves whenever a notification comes, goes or changes. */
        val changes: StateFlow<Int> = _changes.asStateFlow()

        /** What the notifications say, right now. For LETTERS, and only while it is open. */
        fun letters(): List<Letter> = current?.get()?.readLetters().orEmpty()

        /** Opens what the notification is about. False when it is gone or leads nowhere. */
        fun open(context: Context, key: String): Boolean {
            val service = current?.get() ?: return false
            val n = service.find(key)?.notification ?: return false
            if (!send(context, n.contentIntent ?: return false)) return false
            // Android's shade takes these away itself when they are tapped; so must this.
            if (n.flags and Notification.FLAG_AUTO_CANCEL != 0) service.cancel(setOf(key))
            return true
        }

        /** Presses one of the notification's own buttons. */
        fun press(context: Context, key: String, action: LetterAction): Boolean {
            val n = current?.get()?.find(key)?.notification ?: return false
            return send(context, LetterReader.action(n, action)?.actionIntent ?: return false)
        }

        /** Sends [text] as the answer; the app that wrote the notification delivers it. */
        fun reply(context: Context, key: String, text: String): Boolean {
            val n = current?.get()?.find(key)?.notification ?: return false
            val action = LetterReader.replyAction(n) ?: return false
            val input = LetterReader.replyInput(action) ?: return false
            val answer = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            RemoteInput.addResultsToIntent(action.remoteInputs, answer, Bundle().apply { putCharSequence(input.resultKey, text) })
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) RemoteInput.setResultsSource(answer, RemoteInput.SOURCE_FREE_FORM_INPUT)
            return send(context, action.actionIntent, answer)
        }

        /** Dismisses these notifications and no others. False when the service isn't running. */
        fun dismiss(keys: Set<String>): Boolean {
            val service = current?.get() ?: return false
            service.cancel(keys)
            return true
        }

        private fun send(context: Context, intent: PendingIntent, extra: Intent? = null): Boolean = try {
            intent.send(context, 0, extra, null, null, null, startOptions())
            true
        } catch (e: PendingIntent.CanceledException) {
            false
        }

        /** From Android 14 the sender has to say that the app behind the intent may come to the front. */
        private fun startOptions(): Bundle? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
            } else {
                @Suppress("DEPRECATION") ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            return ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle()
        }
    }
}
