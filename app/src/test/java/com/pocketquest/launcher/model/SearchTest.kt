package com.pocketquest.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTest {
    private fun apps(vararg labels: String) = labels.map { AppEntry(it, it, "p.$it", "Main", 0) }
    private fun find(query: String, vararg labels: String) = Search.rank(apps(*labels), query).map { it.label }

    @Test fun `an empty query keeps every app in order`() {
        assertEquals(listOf("Maps", "Mail", "Clock"), find("  ", "Maps", "Mail", "Clock"))
    }

    @Test fun `name starts beat later words, then initials, then anywhere`() {
        val bag = arrayOf("Calendar", "Google Maps", "Gmail", "Hangman", "Maps", "Go Map")
        assertEquals(listOf("Maps", "Google Maps", "Go Map", "Gmail", "Hangman"), find("ma", *bag))
        assertEquals(listOf("Gmail", "Google Maps", "Go Map", "Hangman"), find("gm", *bag))
    }

    @Test fun `ties keep the bag's order`() {
        assertEquals(listOf("Camera", "Calculator", "Calendar"), find("ca", "Camera", "Calculator", "Calendar"))
    }

    @Test fun `case, accents and spaces are ignored`() {
        assertEquals(listOf("Éclair"), find("ECL", "Éclair", "Clock"))
        assertEquals(listOf("Café Finder"), find("cafe", "Café Finder"))
        assertEquals(listOf("Whats App"), find("whatsapp", "Whats App"))
        assertEquals(listOf("WhatsApp"), find("whats app", "WhatsApp"))
    }

    @Test fun `no match means an empty list`() {
        assertEquals(emptyList<String>(), find("zz", "Maps", "Mail"))
    }
}
