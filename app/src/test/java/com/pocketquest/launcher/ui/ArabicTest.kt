package com.pocketquest.launcher.ui

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.text.PositionedGlyphs
import android.graphics.text.TextRunShaper
import com.pocketquest.launcher.ui.theme.Arabic
import com.pocketquest.launcher.ui.theme.Retro
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Checks Pocket Naskh with Android's own text shaping. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ArabicTest {
    private val paint = Paint().apply {
        textSize = 16f
        typeface = Typeface.createFromFile(File("src/main/res/font/pocket_naskh.ttf"))
    }

    private fun found(text: String) = Arabic.runs(text).map { text.substring(it) }

    private fun shape(text: String): PositionedGlyphs = TextRunShaper.shapeTextRun(text, 0, text.length, 0, text.length, 0f, 0f, true, paint)

    /** The glyphs [text] turns into, as the letters join, from left to right. */
    private fun glyphs(text: String): List<Int> = shape(text).let { g -> (0 until g.glyphCount()).map(g::getGlyphId) }

    @Test fun `the font has every letter the app sends to it`() {
        val missing = (Arabic.DRAWN + " \u00A0").filter { c -> shape("$c").let { g -> g.getFont(0).file?.name != "pocket_naskh.ttf" || g.getGlyphId(0) == 0 } }
        assertEquals("", missing)
    }

    @Test fun `letters that join have four shapes and the others two`() {
        val apart = "اأإآٱدذرزژوؤةى"
        for (c in "ابتثجحخدذرزسشصضطظعغفقكلمنهويةأإآؤئٱپچژکگی") {
            val alone = glyphs("$c").single()
            // After a letter that joins. RTL text is laid out from the left, so the last letter comes first.
            assertNotEquals("$c at the end", alone, glyphs("ب$c").first())
            if (c in apart) continue
            val shapes = setOf(alone, glyphs("ب$c").first(), glyphs("${c}ب").last(), glyphs("ب${c}ب")[1])
            assertEquals("$c", 4, shapes.size)
        }
    }

    @Test fun `lam and alef become one`() {
        for (alef in "اأإآ") {
            assertEquals(1, glyphs("ل$alef").size)
            assertEquals(2, glyphs("بل$alef").size)
        }
    }

    @Test fun `only the Arabic in a text is set in it, words and all`() {
        assertEquals(listOf("مثاني"), found("مثاني, LV 2."))
        assertEquals(listOf("القرآن الكريم"), found("Open القرآن الكريم now"))
        assertEquals(listOf("مرحبا", "صديقي"), found("مرحبا Omar صديقي"))
        assertEquals(emptyList<String>(), found("CLAUDE 12:30"))
        assertTrue(Arabic.isIn("a ب"))
        assertFalse(Arabic.isIn("Éclair"))
    }

    @Test fun `a run with a letter it lacks stays whole in the phone's font`() {
        // Urdu's tteh is not drawn.
        assertEquals(emptyList<String>(), found("ٹماٹر اور"))
        assertEquals(listOf("سلام"), found("ٹماٹر: سلام"))
    }

    @Test fun `one Arabic name doesn't turn an English line around`() {
        assertTrue(Arabic.leads("القرآن الكريم"))
        assertTrue(Arabic.leads("أرسل Omar صورة جديدة"))
        assertFalse(Arabic.leads("القرآن الكريم, LV 2. Tap again to use."))
    }

    @Test fun `its pixels are as big as those of the font around it`() {
        fun size(style: androidx.compose.ui.text.TextStyle) = Arabic.inPixels("مثاني", style).spanStyles.single().item.fontSize.value
        assertEquals(2f, size(Retro.label()))
        assertEquals(1f, size(Retro.body()))
    }
}
