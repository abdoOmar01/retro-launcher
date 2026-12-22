package com.pocketquest.launcher.model

/**
 * One notification, as LETTERS shows it. Only made while that window is open, and never saved.
 * [key] is Android's own key for the notification.
 */
data class Letter(
    val key: String,
    val packageName: String,
    val userSerial: Long,
    val appName: String,
    val title: String,
    val text: String,
    val postedMillis: Long,
    /** What a folded letter shows: the newest message of a chat, or the start of [text]. */
    val preview: String = text,
    /** Navigation, timers, downloads: Android won't let the player dismiss these. */
    val ongoing: Boolean = false,
    /** 0 to 1, or null when it shows no progress. */
    val progress: Float? = null,
    /** The notification's own buttons, less the one that takes a reply. */
    val actions: List<LetterAction> = emptyList(),
    val canReply: Boolean = false,
    /** Some notifications lead nowhere. */
    val canOpen: Boolean = true,
    /** A music player's; left out while BARD sings its song. */
    val media: Boolean = false,
) {
    /** What to call it in one line: its title, or the app when it has none. */
    val heading: String get() = title.ifEmpty { appName }
}

/** A notification's own button. [index] is its place in the notification. */
data class LetterAction(val index: Int, val title: String)

/** An answer being typed to the letter [key]. */
data class Reply(val key: String, val draft: String = "")

/** How long ago, in as few characters as it takes: "now", "5m", "2h", "3d". */
fun letterAge(postedMillis: Long, now: Long): String {
    val minutes = (now - postedMillis) / 60_000
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        minutes < 24 * 60 -> "${minutes / 60}h"
        else -> "${minutes / (24 * 60)}d"
    }
}
