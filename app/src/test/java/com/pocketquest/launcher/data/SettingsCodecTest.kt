package com.pocketquest.launcher.data

import com.pocketquest.launcher.model.LogEntry
import com.pocketquest.launcher.model.PlacedWidget
import com.pocketquest.launcher.model.Pouch
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun `widgets round trip and broken lines are skipped`() {
        val widgets = listOf(PlacedWidget(7, "com.a/com.a.Clock", "Clock\tbig", 4, 2), PlacedWidget(12, "com.b/.W", "", 1, 1))
        val text = SettingsStore.encodeWidgets(widgets)
        assertEquals(listOf(widgets[0].copy(label = "Clock big"), widgets[1]), SettingsStore.decodeWidgets(text))
        assertEquals(widgets.drop(1), SettingsStore.decodeWidgets("x\tp\t1\t1\tl\nbroken\n" + text.lines()[1]))
        assertEquals(emptyList<PlacedWidget>(), SettingsStore.decodeWidgets(""))
    }

    @Test fun `pouches round trip, empty and unnamed ones too`() {
        val pouches = listOf(Pouch(1, "GAMES", setOf("com.a/.Main#0", "com.b/com.b.X#10")), Pouch(4, "", emptySet()))
        assertEquals(pouches, SettingsStore.decodePouches(SettingsStore.encodePouches(pouches)))
        assertEquals("A B", SettingsStore.decodePouches(SettingsStore.encodePouches(listOf(Pouch(2, "A\tB")))).single().name)
        assertEquals(emptyList<Pouch>(), SettingsStore.decodePouches(""))
        assertEquals(emptyList<Pouch>(), SettingsStore.decodePouches("x\tNOPE\tk"))
    }

    @Test fun `the weather report round trips, with or without sun times`() {
        val full = Weather(WeatherKind.SNOW, 12, 484, 954, 1_797_940_800_000)
        val polar = Weather(WeatherKind.CLEAR, fetchedAt = 1)
        listOf(full, polar).forEach { assertEquals(it, SettingsStore.decodeWeather(SettingsStore.encodeWeather(it))) }
        listOf("", "HAIL\t1\t2\t3\t4", "RAIN\tx\t2\t3\t4", "RAIN\t1").forEach { assertNull(it, SettingsStore.decodeWeather(it)) }
    }

    @Test fun `key lists round trip and blank lines are dropped`() {
        val keys = listOf("com.a/.Main#0", "com.b/com.b.X#10")
        assertEquals(keys, SettingsStore.decodeKeys(SettingsStore.encodeKeys(keys)))
        assertEquals(listOf("x#0"), SettingsStore.decodeKeys("\nx#0\n  \n"))
        assertEquals(emptyList<String>(), SettingsStore.decodeKeys(""))
    }
}
