package com.pocketquest.launcher.model

import kotlin.math.roundToInt

/**
 * What falls from the sky, or hides it. [clouds] is how many drift by, [gloom] how far the
 * sky turns grey (0 to 1) and [drops] how many raindrops or snowflakes are in the air.
 */
enum class WeatherKind(val label: String, val clouds: Int, val gloom: Float, val drops: Int = 0) {
    CLEAR("Clear", clouds = 4, gloom = 0f),
    CLOUDY("Cloudy", clouds = 7, gloom = 0.12f),
    OVERCAST("Overcast", clouds = 14, gloom = 0.75f),
    FOG("Fog", clouds = 3, gloom = 0.6f),
    DRIZZLE("Drizzle", clouds = 9, gloom = 0.6f, drops = 160),
    RAIN("Rain", clouds = 12, gloom = 0.8f, drops = 300),
    SNOW("Snow", clouds = 9, gloom = 0.6f, drops = 280),
    STORM("Storm", clouds = 14, gloom = 1f, drops = 400);

    companion object {
        /** From a WMO weather code (table 4677, as Open-Meteo reports it); null for an unknown one. */
        fun of(code: Int): WeatherKind? = when (code) {
            0, 1 -> CLEAR
            2 -> CLOUDY
            3 -> OVERCAST
            45, 48 -> FOG
            in 51..57 -> DRIZZLE
            in 61..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            in 95..99 -> STORM
            else -> null
        }
    }
}

/**
 * The last weather report. The sun times are minutes of the day on the phone's clock, or null
 * where the sun doesn't rise or set. Where the phone was is not part of it.
 */
data class Weather(
    val kind: WeatherKind,
    val windKmh: Int = 0,
    val sunrise: Int? = null,
    val sunset: Int? = null,
    val fetchedAt: Long = 0,
) {
    private fun age(now: Long) = now - fetchedAt

    /** The weather [now], or null once the report is too old to say. The sun times stay good for days. */
    fun kindAt(now: Long): WeatherKind? = kind.takeIf { age(now) in -CLOCK_SLACK..GOOD_FOR }

    /** Time for a new report (also when the phone's clock was set back). */
    fun isDue(now: Long): Boolean = age(now) !in -CLOCK_SLACK until REFRESH_AFTER

    companion object {
        private const val MINUTE = 60_000L
        private const val CLOCK_SLACK = 5 * MINUTE
        const val REFRESH_AFTER = 30 * MINUTE
        const val GOOD_FOR = 180 * MINUTE
    }
}

/** Roughly where the phone is, in tenths of a degree: about 10 km. Nothing finer is kept or sent. */
data class Place(val latitudeTenths: Int, val longitudeTenths: Int) {
    companion object {
        fun near(latitude: Double, longitude: Double) = Place((latitude * 10).roundToInt(), (longitude * 10).roundToInt())
    }
}

/** What came of asking for the weather. */
sealed interface WeatherReport {
    data class Known(val weather: Weather, val place: Place? = null) : WeatherReport

    /** The phone doesn't know where it is, and has not known since WEATHER was turned on; most often its location is off. */
    data object NoPlace : WeatherReport

    /** No connection, or no sensible answer. */
    data object NoAnswer : WeatherReport
}

/** When a storm's lightning flashes. */
object Lightning {
    private const val EVERY = 11_000L
    private const val JITTER = 3_000L
    private const val LASTS = 170L

    /** One soft flash at a time, at least [EVERY] - [JITTER] apart: never a flicker. */
    fun flashes(millis: Long): Boolean = millis.mod(EVERY) - startIn(strike(millis)) in 0 until LASTS

    /** Which strike this is, to pick where its bolt lands. */
    fun strike(millis: Long): Long = millis.floorDiv(EVERY)

    private fun startIn(strike: Long): Long = 2_000L + (strike * 7_919L).mod(JITTER)
}
