package com.pocketquest.launcher.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.Executors

/** Plays [Sfx] through one small static AudioTrack per sound, rendered once on first use. */
class ChipSynth {
    private val executor = Executors.newSingleThreadExecutor()
    private val tracks = HashMap<Sfx, AudioTrack>()

    fun play(sfx: Sfx) {
        executor.execute {
            try {
                val track = tracks.getOrPut(sfx) { build(sfx) }
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
                track.reloadStaticData()
                track.play()
            } catch (e: Exception) {
                Log.w(TAG, "Could not play $sfx", e)
            }
        }
    }

    private fun build(sfx: Sfx): AudioTrack {
        val pcm = ChipTones.render(sfx.notes)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(ChipTones.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        track.write(pcm, 0, pcm.size)
        return track
    }

    fun release() {
        executor.execute {
            tracks.values.forEach { it.release() }
            tracks.clear()
        }
        executor.shutdown()
    }

    private companion object { const val TAG = "ChipSynth" }
}
