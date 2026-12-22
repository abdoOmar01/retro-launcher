package com.pocketquest.launcher.hud

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import com.pocketquest.launcher.model.Bard
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * BARD: the song that is playing. Android tells it to apps with notification access, which
 * the player gives for GOLD. Only the title, artist and state are read; nothing is kept.
 */
class BardSource(private val context: Context) {
    /** The player [songs] last reported, which the buttons speak to. */
    private var current: MediaController? = null

    /** The song now, and again whenever it changes; null while no player is active. */
    fun songs(): Flow<Bard?> = callbackFlow {
        val manager = context.getSystemService(MediaSessionManager::class.java)
        val listener = ComponentName(context, GoldListenerService::class.java)
        val handler = Handler(Looper.getMainLooper())
        val watched = LinkedHashMap<MediaSession.Token, MediaController>()

        fun publish() {
            val active = watched.values.mapNotNull { c -> read(c)?.let { c to it } }
            // Android lists the most important session first; one that plays beats one on pause.
            val (controller, bard) = active.firstOrNull { it.second.playing } ?: active.firstOrNull() ?: (null to null)
            current = controller
            trySend(bard)
        }
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
            override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        }
        fun watch(sessions: List<MediaController>) {
            watched.values.forEach { it.unregisterCallback(callback) }
            watched.clear()
            sessions.forEach { c ->
                watched[c.sessionToken] = c
                c.registerCallback(callback, handler)
            }
            publish()
        }
        val changes = MediaSessionManager.OnActiveSessionsChangedListener { watch(it.orEmpty()) }
        try {
            manager?.addOnActiveSessionsChangedListener(changes, listener, handler)
            watch(manager?.getActiveSessions(listener).orEmpty())
        } catch (e: SecurityException) {
            trySend(null) // notification access was taken away
        }
        awaitClose {
            manager?.removeOnActiveSessionsChangedListener(changes)
            watched.values.forEach { it.unregisterCallback(callback) }
            current = null
        }
    }

    private fun read(controller: MediaController): Bard? {
        val state = controller.playbackState ?: return null
        val playing = when (state.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            -> true
            PlaybackState.STATE_PAUSED -> false
            else -> return null
        }
        val song = controller.metadata ?: return null
        fun text(vararg keys: String) = keys.firstNotNullOfOrNull { k -> song.getText(k)?.toString()?.trim()?.takeIf { it.isNotEmpty() } }
        return Bard(
            title = text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null,
            artist = text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty(),
            playing = playing,
            packageName = controller.packageName,
        )
    }

    fun playOrPause(play: Boolean) {
        current?.transportControls?.run { if (play) play() else pause() }
    }

    fun next() { current?.transportControls?.skipToNext() }

    fun previous() { current?.transportControls?.skipToPrevious() }
}
