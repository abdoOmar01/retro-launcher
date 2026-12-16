package com.pocketquest.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AlphabetTest {
    private fun apps(vararg labels: String) = labels.map { AppEntry(it, it, "p.$it", "Main", 0) }

    @Test fun `letters are capitals without accents`() {
        assertEquals('M', Alphabet.letterOf("Maps"))
        assertEquals('M', Alphabet.letterOf("maps"))
        assertEquals('E', Alphabet.letterOf("éclair"))
        assertEquals('O', Alphabet.letterOf("Ölfarben"))
        assertEquals('N', Alphabet.letterOf("ñandú"))
        assertEquals('Z', Alphabet.letterOf("  Zoom"))
    }

    @Test fun `digits, symbols, emoji and blanks go under #`() {
        assertEquals('#', Alphabet.letterOf("7-Eleven"))
        assertEquals('#', Alphabet.letterOf("@home"))
        assertEquals('#', Alphabet.letterOf("\uD83D\uDE00 Fun"))
        assertEquals('#', Alphabet.letterOf(""))
        assertEquals('#', Alphabet.letterOf("   "))
    }

    @Test fun `other scripts keep their own letter`() {
        assertEquals('و', Alphabet.letterOf("واتساب"))
        assertEquals('Ж', Alphabet.letterOf("журнал"))
    }

    @Test fun `index points at the first app of each letter`() {
        val index = Alphabet.index(apps("1Password", "Browser", "Calculator", "Camera", "éclair", "Edge"))
        assertEquals(listOf('#' to 0, 'B' to 1, 'C' to 2, 'E' to 4), index)
    }

    @Test fun `a letter that comes back later keeps its first place`() {
        assertEquals(listOf('A' to 0, 'B' to 1), Alphabet.index(apps("Apple", "Banana", "avocado")))
        assertEquals(emptyList<Pair<Char, Int>>(), Alphabet.index(emptyList()))
    }
}
