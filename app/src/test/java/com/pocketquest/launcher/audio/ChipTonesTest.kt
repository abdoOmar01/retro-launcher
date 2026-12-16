package com.pocketquest.launcher.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ChipTonesTest {
    @Test fun `length matches the notes`() {
        val pcm = ChipTones.render(listOf(Note(440.0, 0.1), Note(880.0, 0.05)), sampleRate = 10_000)
        assertEquals(1_500, pcm.size)
    }

    @Test fun `every sound stays well inside 16-bit range`() {
        Sfx.entries.forEach { sfx ->
            val peak = ChipTones.render(sfx.notes).maxOf { abs(it.toInt()) }
            assertTrue("$sfx peak $peak", peak in 1..(Short.MAX_VALUE * 0.3).toInt())
        }
    }

    @Test fun `notes fade out so they do not click`() {
        val pcm = ChipTones.render(listOf(Note(440.0, 0.2)))
        val head = pcm.take(200).maxOf { abs(it.toInt()) }
        val tail = pcm.takeLast(200).maxOf { abs(it.toInt()) }
        assertTrue("tail $tail should be far quieter than head $head", tail * 20 < head)
    }

    @Test fun `square wave flips sign every half period`() {
        val pcm = ChipTones.render(listOf(Note(1000.0, 0.01)), sampleRate = 10_000)
        // Period of 10 samples: 5 high then 5 low.
        assertTrue(pcm.take(5).all { it > 0 })
        assertTrue(pcm.drop(5).take(5).all { it < 0 })
    }
}
