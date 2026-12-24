package com.pocketquest.launcher.hud

import android.content.Context
import com.pocketquest.launcher.data.SettingsStore
import com.pocketquest.launcher.model.Place
import com.pocketquest.launcher.model.WeatherReport
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps the saved weather report fresh while WEATHER is on. The home screen and the live
 * wallpaper each run [keep] while they can be seen, and take turns, so one report serves both.
 */
class WeatherKeeper(
    private val context: Context,
    private val store: SettingsStore,
    private val source: WeatherSource = WeatherSource(context),
) {
    /** Where the weather comes from, given the last known place; tests bring their own. */
    internal var read: suspend (Place?) -> WeatherReport = source::read

    /** Looks once a minute whether a new report is due. */
    suspend fun keep() {
        while (true) {
            refreshIfDue()
            delay(LOOK_EVERY)
        }
    }

    internal suspend fun refreshIfDue() = turns.lock.withLock {
        val now = System.currentTimeMillis()
        val saved = store.current()
        val due = saved.weather?.isDue(now) ?: true
        val rested = now - turns.triedAt !in 0 until RETRY_AFTER
        if (saved.settings.weather && due && rested && hasPermission(context, WeatherSource.PERMISSION)) {
            // A glance at the lock screen is shorter than this can take: what has begun may finish.
            withContext(NonCancellable) { ask(saved.place) }
        }
    }

    /** Asks now, however fresh the last report is. The report is saved if WEATHER is still on by then. */
    suspend fun refresh(): WeatherReport = turns.lock.withLock { ask(store.current().place) }

    private suspend fun ask(lastPlace: Place?): WeatherReport {
        turns.triedAt = System.currentTimeMillis()
        val report = read(lastPlace)
        if (report is WeatherReport.Known) store.saveWeather(report.weather, report.place)
        return report
    }

    companion object {
        private const val LOOK_EVERY = 60_000L

        /** After asking, wait this long before asking again unasked. */
        private const val RETRY_AFTER = 5 * 60_000L

        /** Shared by every keeper in the app. */
        private var turns = Turns()

        /** For tests: as if the app had just started. */
        internal fun reset() {
            turns = Turns()
        }
    }
}

private class Turns {
    val lock = Mutex()

    /** When the weather was last asked for. */
    @Volatile var triedAt = 0L
}
