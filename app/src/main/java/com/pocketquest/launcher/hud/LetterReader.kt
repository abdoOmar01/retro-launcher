package com.pocketquest.launcher.hud

import android.app.Notification
import android.app.RemoteInput
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.pocketquest.launcher.model.Letter
import com.pocketquest.launcher.model.LetterAction

/** Turns Android's notifications into the [Letter]s that LETTERS shows. */
object LetterReader {
    /** Longer than any notification worth reading here; the app itself has the rest. */
    private const val MAX_TEXT = 2_000
    private const val MAX_MESSAGES = 5
    private const val MAX_ACTIONS = 5

    /** In the [order] of keys Android ranks them by, with the ongoing ones last. */
    fun read(
        active: List<StatusBarNotification>,
        order: List<String>,
        serialOf: (UserHandle) -> Long,
        appName: (StatusBarNotification) -> String,
    ): List<Letter> {
        val rank = order.withIndex().associate { (i, key) -> key to i }
        return active
            .filter { !it.isSummary || active.none { other -> other.groupKey == it.groupKey && !other.isSummary } }
            .sortedWith(compareBy({ !it.isClearable }, { rank[it.key] ?: Int.MAX_VALUE }))
            .map { letter(it, serialOf(it.user), appName(it)) }
    }

    private fun letter(sbn: StatusBarNotification, userSerial: Long, appName: String): Letter {
        val n = sbn.notification
        val extras = n.extras
        val chat = messages(n)
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.mapNotNull { it.clean() }.orEmpty()
        val plain = extras.getCharSequence(Notification.EXTRA_TEXT).clean()
        val text = when {
            chat.isNotEmpty() -> chat.joinToString("\n")
            else -> extras.getCharSequence(Notification.EXTRA_BIG_TEXT).clean()
                ?: lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
                ?: plain
        }.orEmpty()
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX)
        return Letter(
            key = sbn.key,
            packageName = sbn.packageName,
            userSerial = userSerial,
            appName = appName,
            title = extras.getCharSequence(Notification.EXTRA_TITLE).clean()?.replace('\n', ' ').orEmpty(),
            text = text,
            postedMillis = sbn.postTime,
            preview = chat.lastOrNull() ?: plain ?: text,
            ongoing = !sbn.isClearable,
            progress = if (max > 0 && !extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) {
                (extras.getInt(Notification.EXTRA_PROGRESS).toFloat() / max).coerceIn(0f, 1f)
            } else {
                null
            },
            actions = n.actions.orEmpty().withIndex()
                .filter { (_, a) -> a.actionIntent != null && replyInput(a) == null }
                .mapNotNull { (i, a) -> a.title.clean()?.let { LetterAction(i, it) } }
                .take(MAX_ACTIONS),
            canReply = replyAction(n) != null,
            canOpen = n.contentIntent != null,
            media = extras.containsKey(Notification.EXTRA_MEDIA_SESSION),
        )
    }

    /** The newest messages of a chat, oldest first; with names only where more than one person speaks. */
    private fun messages(n: Notification): List<String> {
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) ?: return emptyList()
        val messages = style.messages.filter { it.text.clean() != null }.takeLast(MAX_MESSAGES)
        // A message without a sender is the player's own.
        val names = messages.map { it.person?.name.clean() }
        val named = style.isGroupConversation || names.distinct().size > 1
        return messages.zip(names) { m, name ->
            val text = m.text.clean().orEmpty()
            if (named) "${name ?: "You"}: $text" else text
        }
    }

    /** The button that takes a typed answer, if there is one. */
    fun replyAction(n: Notification): Notification.Action? =
        n.actions?.firstOrNull { it.actionIntent != null && replyInput(it) != null }

    fun replyInput(action: Notification.Action): RemoteInput? = action.remoteInputs?.firstOrNull { it.allowFreeFormInput }

    /** The button the player saw: an app may have changed its notification since. */
    fun action(n: Notification, wanted: LetterAction): Notification.Action? {
        val all = n.actions.orEmpty()
        fun same(a: Notification.Action) = a.actionIntent != null && a.title.clean() == wanted.title
        return all.getOrNull(wanted.index)?.takeIf(::same) ?: all.firstOrNull(::same)
    }

    private fun CharSequence?.clean(): String? = this?.toString()?.trim()?.take(MAX_TEXT)?.takeIf { it.isNotEmpty() }
}

val StatusBarNotification.isSummary: Boolean get() = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
