package com.pocketquest.launcher.audio

import kotlin.math.exp

/** A note: frequency in Hz and length in seconds. */
data class Note(val hz: Double, val seconds: Double)

enum class Sfx(val notes: List<Note>) {
    BLIP(listOf(Note(880.0, 0.04))),
    SELECT(listOf(Note(660.0, 0.06), Note(990.0, 0.09))),
    CANCEL(listOf(Note(520.0, 0.06), Note(330.0, 0.09))),
    CAST(listOf(Note(784.0, 0.05), Note(988.0, 0.05), Note(1319.0, 0.05), Note(1568.0, 0.10))),
    BOOT(listOf(Note(523.0, 0.08), Note(659.0, 0.08), Note(784.0, 0.08), Note(1047.0, 0.18))),

    /** Into PORTAL's full color, and back to 16 bits. */
    WARP(listOf(262, 330, 392, 523, 659, 784, 1047, 1319, 1568).map { Note(it.toDouble(), 0.055) } + Note(2093.0, 0.2)),
    UNWARP(listOf(1568, 1319, 1047, 784, 659, 523, 392, 330).map { Note(it.toDouble(), 0.055) } + Note(262.0, 0.16)),
}

/** Renders square-wave chiptune sequences to 16-bit mono PCM. No audio files needed. */
object ChipTones {
    const val SAMPLE_RATE = 22050

    fun render(notes: List<Note>, sampleRate: Int = SAMPLE_RATE, volume: Double = 0.22): ShortArray {
        val total = notes.sumOf { (it.seconds * sampleRate).toInt() }
        val out = ShortArray(total)
        var i = 0
        for (note in notes) {
            val n = (note.seconds * sampleRate).toInt()
            val period = sampleRate / note.hz
            for (s in 0 until n) {
                val high = (s % period) < period / 2
                // Fast decay, like the original 2A03-style envelopes; ends near silence.
                val env = exp(-5.0 * s / n)
                val v = (if (high) volume else -volume) * env
                out[i++] = (v * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return out
    }
}
