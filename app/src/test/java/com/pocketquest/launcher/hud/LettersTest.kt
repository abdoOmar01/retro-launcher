package com.pocketquest.launcher.hud

import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.core.app.ApplicationProvider
import com.pocketquest.launcher.model.Letter
import com.pocketquest.launcher.model.LetterAction
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationListenerService

/** Robolectric's listener can dismiss one notification, but lacks the call for several at once. */
@Implements(NotificationListenerService::class)
class PhoneNotifications : ShadowNotificationListenerService() {
    @Implementation
    @Suppress("unused")
    fun cancelNotifications(keys: Array<String>?) { keys?.forEach { cancelNotification(it) } }
}

/** What LETTERS makes of real notifications, and what its buttons do to them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [PhoneNotifications::class])
class LettersTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val service = Robolectric.buildService(GoldListenerService::class.java).create().get()

    @After fun tearDown() = service.onListenerDisconnected()

    private fun note(title: String? = "Title", text: String? = "Text", build: NotificationCompat.Builder.() -> Unit = {}): Notification =
        NotificationCompat.Builder(app, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(text).apply(build).build()

    private var requests = 0
    private fun activity(action: String): PendingIntent = PendingIntent.getActivity(app, requests++, Intent(action), PendingIntent.FLAG_IMMUTABLE)
    private fun broadcast(action: String): PendingIntent =
        PendingIntent.getBroadcast(app, requests++, Intent(action).setPackage(app.packageName), PendingIntent.FLAG_MUTABLE)

    private val replyButton = NotificationCompat.Action.Builder(0, "Reply", broadcast("reply"))
        .addRemoteInput(androidx.core.app.RemoteInput.Builder("answer").build()).build()

    // ---- Reading ----

    private var ids = 0

    @Suppress("DEPRECATION")
    private fun posted(n: Notification, pkg: String = "com.example.mail") =
        StatusBarNotification(pkg, pkg, ids++, null, 10_001, 0, 0, n, Process.myUserHandle(), 1_000L)

    private fun read(vararg active: StatusBarNotification, order: List<String> = active.map { it.key }): List<Letter> =
        LetterReader.read(active.toList(), order, { 0L }, { "Mail" })

    private fun read(n: Notification): Letter = read(posted(n)).single()

    @Test fun `plain, long and listed text`() {
        val plain = read(note("Hello", "  World "))
        assertEquals("Hello" to "World", plain.title to plain.text)
        val long = read(note("Hello", "Short") { setStyle(NotificationCompat.BigTextStyle().bigText("Much longer")) })
        assertEquals("Short" to "Much longer", long.preview to long.text)
        val inbox = read(note("2 new", null) { setStyle(NotificationCompat.InboxStyle().addLine("One").addLine("Two")) })
        assertEquals("One\nTwo", inbox.text)
        val bare = read(note(null, null))
        assertEquals("Mail", bare.heading)
        assertEquals("", bare.text)
    }

    @Test fun `a chat shows its newest message, and names only when several people speak`() {
        val me = Person.Builder().setName("Me").build()
        val ana = Person.Builder().setName("Ana").build()
        val alone = read(note { setStyle(NotificationCompat.MessagingStyle(me).addMessage("Hi", 1, ana).addMessage("Lunch?", 2, ana)) })
        assertEquals("Hi\nLunch?", alone.text)
        assertEquals("Lunch?", alone.preview)
        val both = read(note { setStyle(NotificationCompat.MessagingStyle(me).addMessage("Hi", 1, ana).addMessage("Hey", 2, null as Person?)) })
        assertEquals("Ana: Hi\nYou: Hey", both.text)
    }

    @Test fun `progress, buttons and replies`() {
        val n = note {
            setProgress(200, 50, false)
            addAction(0, "Archive", broadcast("archive"))
            addAction(replyButton)
            addAction(0, "Mark as read", broadcast("read"))
        }
        val letter = read(n)
        assertEquals(0.25f, letter.progress)
        assertTrue(letter.canReply)
        assertFalse(letter.canOpen)
        assertEquals(listOf(LetterAction(0, "Archive"), LetterAction(2, "Mark as read")), letter.actions)
        assertNull(read(note { setProgress(0, 0, true) }).progress)
        assertFalse(read(note()).canReply)
        // The app put another button first since the letter was drawn.
        assertEquals("Mark as read", LetterReader.action(n, LetterAction(0, "Mark as read"))!!.title)
        assertNull(LetterReader.action(n, LetterAction(0, "Delete")))
    }

    @Test fun `Android's order, ongoing last, and summaries only when alone`() {
        val a = posted(note("A") { setGroup("g") })
        val summary = posted(note("2 mails") { setGroup("g"); setGroupSummary(true) })
        val lone = posted(note("Lone") { setGroup("h"); setGroupSummary(true) })
        val timer = posted(note("Timer") { setOngoing(true) })
        val b = posted(note("B") { setGroup("g") })
        val letters = read(a, summary, lone, timer, b, order = listOf(timer.key, b.key, summary.key, a.key, lone.key))
        assertEquals(listOf("B", "A", "Lone", "Timer"), letters.map { it.title })
        assertEquals(listOf(false, false, false, true), letters.map { it.ongoing })
    }

    // ---- Doing ----

    private fun post(vararg notes: Notification, pkg: String = "com.example.mail"): List<String> {
        val keys = notes.map { shadowOf(service).addActiveNotification(pkg, ids++, it) }
        service.onListenerConnected()
        return keys
    }

    private fun left() = service.activeNotifications.map { it.key }.toSet()

    @Test fun `opening a letter follows it, and takes it away when the app wants that`() {
        val (once, stays) = post(
            note { setContentIntent(activity("one")); setAutoCancel(true) },
            note { setContentIntent(activity("two")) },
        )
        assertTrue(GoldListenerService.open(app, once))
        assertEquals("one", shadowOf(app).nextStartedActivity.action)
        assertTrue(GoldListenerService.open(app, stays))
        assertEquals("two", shadowOf(app).nextStartedActivity.action)
        assertEquals(setOf(stays), left())
        assertFalse(GoldListenerService.open(app, once)) // gone
    }

    @Test fun `a letter that leads nowhere, or was withdrawn, says so`() {
        val withdrawn = activity("gone").apply { cancel() }
        val (nowhere, dead) = post(note(), note { setContentIntent(withdrawn) })
        assertFalse(GoldListenerService.open(app, nowhere))
        assertFalse(GoldListenerService.open(app, dead))
        assertEquals(setOf(nowhere, dead), left())
    }

    @Test fun `buttons and replies reach the app`() {
        val (key) = post(note { addAction(0, "Archive", broadcast("archive")); addAction(replyButton) })
        assertTrue(GoldListenerService.press(app, key, LetterAction(0, "Archive")))
        assertEquals("archive", shadowOf(app).broadcastIntents.last().action)
        assertFalse(GoldListenerService.press(app, key, LetterAction(0, "Delete")))

        assertTrue(GoldListenerService.reply(app, key, "On my way"))
        val sent = shadowOf(app).broadcastIntents.last()
        assertEquals("reply", sent.action)
        assertEquals("On my way", RemoteInput.getResultsFromIntent(sent).getCharSequence("answer").toString())
        assertEquals(RemoteInput.SOURCE_FREE_FORM_INPUT, RemoteInput.getResultsSource(sent))
    }

    @Test fun `dismissing takes only what was asked, and a group's summary with its last letter`() {
        val (a, b, summary, other) = post(
            note("A") { setGroup("g") }, note("B") { setGroup("g") },
            note("2 mails") { setGroup("g"); setGroupSummary(true) }, note("Other"),
        )
        assertTrue(GoldListenerService.dismiss(setOf(a)))
        assertEquals(setOf(b, summary, other), left())
        GoldListenerService.dismiss(setOf(b))
        assertEquals(setOf(other), left())
    }

    @Test fun `the launcher's own notifications are not listed, and nothing is without access`() {
        post(note("Mine"), pkg = app.packageName)
        post(note("Theirs"))
        assertEquals(listOf("Theirs"), GoldListenerService.letters().map { it.title })
        assertEquals(1, GoldCounter.count.value)
        service.onListenerDisconnected()
        assertEquals(emptyList<Letter>(), GoldListenerService.letters())
        assertFalse(GoldListenerService.dismiss(setOf("x")))
    }
}
