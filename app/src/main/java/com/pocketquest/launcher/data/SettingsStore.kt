package com.pocketquest.launcher.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pocketquest.launcher.model.Land
import com.pocketquest.launcher.model.LogEntry
import com.pocketquest.launcher.model.Motion
import com.pocketquest.launcher.model.Place
import com.pocketquest.launcher.model.PlacedWidget
import com.pocketquest.launcher.model.Pouch
import com.pocketquest.launcher.model.Settings
import com.pocketquest.launcher.model.Sky
import com.pocketquest.launcher.model.Weather
import com.pocketquest.launcher.model.WeatherKind
import com.pocketquest.launcher.model.WindowPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "pocket_quest")

/** Everything the launcher remembers: settings, party, launch counts, the adventure log. */
class SettingsStore(private val context: Context) {
    private object Keys {
        val palette = stringPreferencesKey("palette")
        val crt = booleanPreferencesKey("crt")
        val sound = booleanPreferencesKey("sound")
        val haptics = booleanPreferencesKey("haptics")
        val singleTap = booleanPreferencesKey("single_tap")
        val pixelIcons = booleanPreferencesKey("pixel_icons")
        val stepGoal = intPreferencesKey("step_goal")
        val rotate = booleanPreferencesKey("rotate")
        val motion = stringPreferencesKey("motion")
        val searchKeyboard = booleanPreferencesKey("search_keyboard")
        val land = stringPreferencesKey("land")
        val sky = stringPreferencesKey("sky")
        val weather = booleanPreferencesKey("weather")
        val weatherReport = stringPreferencesKey("weather_report")
        val weatherPlace = stringPreferencesKey("weather_place")
        val partySize = intPreferencesKey("party_size")
        val doubleTapLock = booleanPreferencesKey("double_tap_lock")
        val bard = booleanPreferencesKey("bard")
        val hijri = booleanPreferencesKey("hijri")
        val hijriOffset = intPreferencesKey("hijri_offset")
        val letters = booleanPreferencesKey("letters")
        val party = stringPreferencesKey("party")
        val hidden = stringPreferencesKey("hidden")
        val widgets = stringPreferencesKey("widgets")
        val pouches = stringPreferencesKey("pouches")
        val launches = stringPreferencesKey("launches")
        val log = stringPreferencesKey("log")
        val stepBaseline = intPreferencesKey("step_baseline")
        val stepBaselineDay = stringPreferencesKey("step_baseline_day")
    }

    data class Snapshot(
        val settings: Settings,
        /**
         * null until the player has a saved party; then the saved app keys in order. It can
         * hold more than the party size shows, so shrinking the party drops nobody.
         */
        val party: List<String>?,
        val launches: Map<String, Int>,
        val log: List<LogEntry>,
        /** Keys of apps kept out of ITEMS. */
        val hidden: Set<String> = emptySet(),
        /** PORTAL's widgets, in order. */
        val widgets: List<PlacedWidget> = emptyList(),
        val pouches: List<Pouch> = emptyList(),
        /** The last weather report, however old. */
        val weather: Weather? = null,
        /** Roughly where that report was for. */
        val place: Place? = null,
    )

    val snapshots: Flow<Snapshot> = context.dataStore.data.map { p -> p.toSnapshot() }

    private fun Preferences.toSnapshot() = Snapshot(
        settings = Settings(
            palette = this[Keys.palette]?.let { name -> WindowPalette.entries.firstOrNull { it.name == name } } ?: WindowPalette.AZURE,
            crt = this[Keys.crt] ?: true,
            sound = this[Keys.sound] ?: true,
            haptics = this[Keys.haptics] ?: true,
            singleTapLaunch = this[Keys.singleTap] ?: false,
            pixelIcons = this[Keys.pixelIcons] ?: true,
            stepGoal = this[Keys.stepGoal] ?: 8000,
            rotate = this[Keys.rotate] ?: true,
            motion = this[Keys.motion]?.let { name -> Motion.entries.firstOrNull { it.name == name } } ?: Motion.AUTO,
            searchKeyboard = this[Keys.searchKeyboard] ?: true,
            land = this[Keys.land]?.let { name -> Land.entries.firstOrNull { it.name == name } } ?: Land.PEAKS,
            sky = this[Keys.sky]?.let { name -> Sky.entries.firstOrNull { it.name == name } } ?: Sky.TIME,
            weather = this[Keys.weather] ?: false,
            partySize = Settings.clampPartySize(this[Keys.partySize] ?: 4),
            doubleTapLock = this[Keys.doubleTapLock] ?: false,
            bard = this[Keys.bard] ?: true,
            hijri = this[Keys.hijri] ?: false,
            hijriOffset = Settings.clampHijriOffset(this[Keys.hijriOffset] ?: 0),
            letters = this[Keys.letters] ?: true,
        ),
        party = this[Keys.party]?.let(::decodeKeys),
        launches = decodeCounts(this[Keys.launches].orEmpty()),
        log = decodeLog(this[Keys.log].orEmpty()),
        hidden = decodeKeys(this[Keys.hidden].orEmpty()).toSet(),
        widgets = decodeWidgets(this[Keys.widgets].orEmpty()),
        pouches = decodePouches(this[Keys.pouches].orEmpty()),
        weather = decodeWeather(this[Keys.weatherReport].orEmpty()),
        place = decodePlace(this[Keys.weatherPlace].orEmpty()),
    )

    suspend fun update(transform: (Settings) -> Settings) {
        context.dataStore.edit { p ->
            val next = transform(p.toSnapshot().settings)
            p[Keys.palette] = next.palette.name
            p[Keys.crt] = next.crt
            p[Keys.sound] = next.sound
            p[Keys.haptics] = next.haptics
            p[Keys.singleTap] = next.singleTapLaunch
            p[Keys.pixelIcons] = next.pixelIcons
            p[Keys.stepGoal] = next.stepGoal
            p[Keys.rotate] = next.rotate
            p[Keys.motion] = next.motion.name
            p[Keys.searchKeyboard] = next.searchKeyboard
            p[Keys.land] = next.land.name
            p[Keys.sky] = next.sky.name
            p[Keys.weather] = next.weather
            if (!next.weather) {
                p.remove(Keys.weatherReport)
                p.remove(Keys.weatherPlace)
            }
            p[Keys.partySize] = next.partySize
            p[Keys.doubleTapLock] = next.doubleTapLock
            p[Keys.bard] = next.bard
            p[Keys.hijri] = next.hijri
            p[Keys.hijriOffset] = next.hijriOffset
            p[Keys.letters] = next.letters
        }
    }

    suspend fun saveParty(keys: List<String>) {
        context.dataStore.edit { it[Keys.party] = encodeKeys(keys) }
    }

    suspend fun saveHidden(keys: Set<String>) {
        context.dataStore.edit { it[Keys.hidden] = encodeKeys(keys.sorted()) }
    }

    suspend fun saveWidgets(widgets: List<PlacedWidget>) {
        context.dataStore.edit { it[Keys.widgets] = encodeWidgets(widgets) }
    }

    suspend fun savePouches(pouches: List<Pouch>) {
        context.dataStore.edit { it[Keys.pouches] = encodePouches(pouches) }
    }

    /** Keeps the last report and, if known, its [place]. Turning WEATHER off forgets both, and nothing is saved while it is off. */
    suspend fun saveWeather(weather: Weather, place: Place?) {
        context.dataStore.edit { p ->
            if (p[Keys.weather] != true) return@edit
            p[Keys.weatherReport] = encodeWeather(weather)
            if (place != null) p[Keys.weatherPlace] = encodePlace(place)
        }
    }

    /** Counts a launch and adds a line to the adventure log (newest first, last [LOG_SIZE] kept). */
    suspend fun recordLaunch(key: String, entry: LogEntry) {
        context.dataStore.edit { p ->
            val counts = decodeCounts(p[Keys.launches].orEmpty()).toMutableMap()
            counts[key] = (counts[key] ?: 0) + 1
            p[Keys.launches] = encodeCounts(counts)
            p[Keys.log] = encodeLog((listOf(entry) + decodeLog(p[Keys.log].orEmpty())).take(LOG_SIZE))
        }
    }

    /**
     * The step counter sensor counts from boot. Returns today's steps given the sensor's
     * running total, resetting the baseline when the day changes or the phone rebooted.
     */
    suspend fun stepsToday(sensorTotal: Int, today: String): Int {
        var result = 0
        context.dataStore.edit { p ->
            val day = p[Keys.stepBaselineDay]
            val base = p[Keys.stepBaseline]
            if (day != today || base == null || sensorTotal < base) {
                p[Keys.stepBaselineDay] = today
                p[Keys.stepBaseline] = sensorTotal
                result = 0
            } else {
                result = sensorTotal - base
            }
        }
        return result
    }

    suspend fun current(): Snapshot = snapshots.first()

    companion object {
        const val LOG_SIZE = 6

        fun encodeKeys(keys: List<String>): String = keys.joinToString("\n")

        fun decodeKeys(text: String): List<String> = text.split('\n').filter { it.isNotBlank() }

        fun encodeCounts(counts: Map<String, Int>): String =
            counts.entries.joinToString("\n") { "${it.key}\t${it.value}" }

        fun decodeCounts(text: String): Map<String, Int> =
            text.lineSequence().mapNotNull { line ->
                val tab = line.lastIndexOf('\t')
                if (tab <= 0) null else line.substring(tab + 1).toIntOrNull()?.let { line.substring(0, tab) to it }
            }.toMap()

        fun encodeWidgets(widgets: List<PlacedWidget>): String =
            widgets.joinToString("\n") { w ->
                listOf(w.id, w.provider, w.spanX, w.spanY, w.label.replace('\t', ' ').replace('\n', ' ')).joinToString("\t")
            }

        fun decodeWidgets(text: String): List<PlacedWidget> =
            text.lineSequence().mapNotNull { line ->
                val p = line.split('\t')
                if (p.size != 5) return@mapNotNull null
                PlacedWidget(
                    id = p[0].toIntOrNull() ?: return@mapNotNull null,
                    provider = p[1],
                    spanX = p[2].toIntOrNull() ?: return@mapNotNull null,
                    spanY = p[3].toIntOrNull() ?: return@mapNotNull null,
                    label = p[4],
                )
            }.toList()

        fun encodePouches(pouches: List<Pouch>): String =
            pouches.joinToString("\n") { p ->
                (listOf(p.id.toString(), p.name.replace('\t', ' ').replace('\n', ' ')) + p.keys.sorted()).joinToString("\t")
            }

        fun decodePouches(text: String): List<Pouch> =
            text.lineSequence().mapNotNull { line ->
                val p = line.split('\t')
                if (p.size < 2) return@mapNotNull null
                Pouch(p[0].toIntOrNull() ?: return@mapNotNull null, p[1], p.drop(2).filter { it.isNotEmpty() }.toSet())
            }.toList()

        fun encodeWeather(w: Weather): String =
            listOf(w.kind.name, w.windKmh, w.sunrise ?: "", w.sunset ?: "", w.fetchedAt).joinToString("\t")

        fun decodeWeather(text: String): Weather? {
            val p = text.split('\t')
            if (p.size != 5) return null
            return Weather(
                kind = WeatherKind.entries.firstOrNull { it.name == p[0] } ?: return null,
                windKmh = p[1].toIntOrNull() ?: return null,
                sunrise = p[2].toIntOrNull(),
                sunset = p[3].toIntOrNull(),
                fetchedAt = p[4].toLongOrNull() ?: return null,
            )
        }

        fun encodePlace(place: Place): String = "${place.latitudeTenths}\t${place.longitudeTenths}"

        fun decodePlace(text: String): Place? {
            val p = text.split('\t').map { it.toIntOrNull() ?: return null }
            return if (p.size == 2) Place(p[0], p[1]) else null
        }

        fun encodeLog(log: List<LogEntry>): String =
            log.joinToString("\n") { listOf(it.time, it.appKey, it.text.replace('\t', ' ').replace('\n', ' ')).joinToString("\t") }

        fun decodeLog(text: String): List<LogEntry> =
            text.lineSequence().mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size == 3) LogEntry(parts[0], parts[1], parts[2]) else null
            }.toList()
    }
}
