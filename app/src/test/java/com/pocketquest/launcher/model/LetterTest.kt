package com.pocketquest.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetterTest {
    private val minute = 60_000L

    @Test fun `ages are short`() {
        fun age(ago: Long) = letterAge(postedMillis = 1_000_000_000_000, now = 1_000_000_000_000 + ago)
        assertEquals("now", age(-5 * minute)) // the phone's clock was set back
        assertEquals("now", age(59_000))
        assertEquals("1m", age(minute))
        assertEquals("59m", age(59 * minute))
        assertEquals("2h", age(150 * minute))
        assertEquals("1d", age(24 * 60 * minute))
    }

    @Test fun `the player BARD shows is left out, other players are not`() {
        fun media(pkg: String) = Letter(pkg, pkg, 0, pkg, "Song", "", 0, media = true)
        val state = UiState(letters = listOf(media("a.music"), media("b.radio"), media("a.music").copy(key = "news", media = false)))
        assertEquals(3, state.shownLetters!!.size)
        val singing = state.copy(hud = Hud(bard = Bard("Song", "", true, "a.music")))
        assertEquals(listOf("b.radio", "news"), singing.shownLetters!!.map { it.key })
    }

    @Test fun `going home forgets the letters`() {
        val open = UiState(menu = Menu.LETTERS, letters = emptyList(), letterCursor = "a", reply = Reply("a", "Hi"))
        val home = open.home()
        assertNull(home.letters)
        assertNull(home.letterCursor)
        assertNull(home.reply)
    }
}
