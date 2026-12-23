package com.pocketquest.launcher.ui.theme

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import com.pocketquest.launcher.R

/**
 * Arabic in the 16-bit world. Press Start 2P and VT323 have no Arabic letters, so those are
 * drawn with Pocket Naskh, made for this app in tools/font.
 */
object Arabic {
    /** 16 pixels to the em, where Press Start 2P has 8. */
    private val Naskh = FontFamily(Font(R.font.pocket_naskh))

    /** What Pocket Naskh can draw, besides spaces. */
    internal const val DRAWN = "ابتثجحخدذرزسشصضطظعغفقكلمنهويىةءأإآؤئٱپچژکگی" +
        "ـ،؛؟٪٫٬٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹" +
        "\u064B\u064C\u064D\u064E\u064F\u0650\u0651\u0652\u0670"

    private const val LETTER = "[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFC]"
    private const val BETWEEN = "[ \\u00A0\\u200C-\\u200F\\u061C]"

    /** Arabic words with the spaces between them. */
    private val run = Regex("$LETTER(?:$BETWEEN*$LETTER)*")
    private val drawn = (DRAWN + " \u00A0\u200C\u200D\u200E\u200F\u061C").toSet()

    fun isIn(text: String): Boolean = run.containsMatchIn(text)

    /** Where [text] has Arabic that Pocket Naskh can draw. A run with a letter it lacks is left whole to the phone's font. */
    internal fun runs(text: String): List<IntRange> = run.findAll(text).filter { r -> r.value.all { it in drawn } }.map { it.range }.toList()

    /** [text] with its Arabic in pixels as big as those of [style]'s own font. */
    fun inPixels(text: String, style: TextStyle): AnnotatedString {
        val runs = runs(text)
        if (runs.isEmpty()) return AnnotatedString(text)
        val span = SpanStyle(fontFamily = Naskh, fontSize = scale(style).em)
        return AnnotatedString(text, runs.map { AnnotatedString.Range(span, it.first, it.last + 1) })
    }

    /** Read from the right: more of its letters are Arabic than not. One Arabic name in an English line doesn't turn it. */
    internal fun leads(text: String): Boolean {
        val (arabic, other) = text.filter(Char::isLetter).partition { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC }
        return arabic.length > other.length
    }

    /** [style] with room between the lines for Arabic's dots and tails, in the direction of the [whole] text. */
    fun fit(style: TextStyle, whole: String, oneLine: Boolean): TextStyle = style.copy(
        lineHeight = style.fontSize * (scale(style) * LINE),
        textDirection = if (leads(whole)) TextDirection.Rtl else TextDirection.Ltr,
        // A name stays beside its icon; only longer text moves to the right.
        textAlign = if (oneLine) TextAlign.Left else TextAlign.Start,
    )

    private fun scale(style: TextStyle): Float = if (style.fontFamily == Retro.Pixel) 2f else 1f

    /** 19 of 16 pixels: Pocket Naskh's highest and lowest rows. */
    private const val LINE = 19 / 16f

    /** For text fields, which are all in VT323. */
    val whileTyping = VisualTransformation { TransformedText(inPixels(it.text, Retro.body()), OffsetMapping.Identity) }
}
