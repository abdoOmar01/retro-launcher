package com.pocketquest.launcher.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UiStateTest {
    private val apps = listOf("Camera", "Clock", "Maps").map { AppEntry("k.$it", it, "p.$it", "Main", 0) }
    private val state = UiState(apps = apps, hidden = setOf("k.Clock", "k.gone"))

    @Test fun `hidden apps stay out of the bag and out of search`() {
        assertEquals(listOf("Camera", "Maps"), state.filteredApps.map { it.label })
        assertEquals(listOf("Camera"), state.copy(query = "c").filteredApps.map { it.label })
    }

    @Test fun `only installed apps count as hidden`() {
        assertEquals(1, state.hiddenCount)
    }

    @Test fun `showing hidden lists everything`() {
        assertEquals(listOf("Camera", "Clock", "Maps"), state.copy(showHidden = true).filteredApps.map { it.label })
    }

    @Test fun `unread counts are matched by package and profile`() {
        val hud = Hud(goldByApp = mapOf("p.Maps#0" to 4, "p.Maps#10" to 1))
        assertEquals(4, hud.goldFor(apps[2]))
        assertEquals(1, hud.goldFor(apps[2].copy(userSerial = 10)))
        assertEquals(0, hud.goldFor(apps[0]))
    }
}
