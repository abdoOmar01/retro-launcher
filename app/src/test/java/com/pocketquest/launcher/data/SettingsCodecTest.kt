package com.pocketquest.launcher.data

import com.pocketquest.launcher.model.LogEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsCodecTest {
    @Test fun `launch counts round trip, including keys with odd characters`() {
        val counts = mapOf("com.a/.Main#0" to 3, "com.b/com.b.X#10" to 41)
        assertEquals(counts, SettingsStore.decodeCounts(SettingsStore.encodeCounts(counts)))
    }

    @Test fun `bad count lines are skipped`() {
        assertEquals(mapOf("ok#0" to 2), SettingsStore.decodeCounts("ok#0\t2\nbroken\nnope\tx"))
    }

    @Test fun `log round trips and tabs or newlines in text cannot break it`() {
        val log = listOf(LogEntry("14:05", "com.a/.Main#0", "Used\tMAIL\nX"), LogEntry("9:30 AM", "k", "Used B"))
        val back = SettingsStore.decodeLog(SettingsStore.encodeLog(log))
        assertEquals(2, back.size)
        assertEquals("Used MAIL X", back[0].text)
        assertEquals(log[1], back[1])
    }

    @Test fun `key lists round trip and blank lines are dropped`() {
        val keys = listOf("com.a/.Main#0", "com.b/com.b.X#10")
        assertEquals(keys, SettingsStore.decodeKeys(SettingsStore.encodeKeys(keys)))
        assertEquals(listOf("x#0"), SettingsStore.decodeKeys("\nx#0\n  \n"))
        assertEquals(emptyList<String>(), SettingsStore.decodeKeys(""))
    }
}
