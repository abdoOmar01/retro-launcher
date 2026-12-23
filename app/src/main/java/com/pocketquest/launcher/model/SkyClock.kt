package com.pocketquest.launcher.model

/** The four looks of the sky through the day. [SkyMoment] blends one into the next. */
enum class SkyPhase { NIGHT, DAWN, DAY, DUSK }

/**
 * The sky at one minute: [mix] of the way from the look of [from] to that of [to], and how far
 * the sun and the moon are along their way from the left horizon (0) to the right one (1).
 * One of them is always up; the other is null.
 */
data class SkyMoment(val from: SkyPhase, val to: SkyPhase, val mix: Float, val sun: Float?, val moon: Float?) {
    /** How light it is outside: 0 at night, 1 by day. */
    val light: Float get() = lightOf(from) + (lightOf(to) - lightOf(from)) * mix

    private fun lightOf(phase: SkyPhase) = when (phase) {
        SkyPhase.NIGHT -> 0f
        SkyPhase.DAWN, SkyPhase.DUSK -> 0.5f
        SkyPhase.DAY -> 1f
    }
}

/** Where the sun and the moon stand, from the minute of the day. */
object SkyClock {
    const val DAY_MINUTES = 24 * 60

    /** Sunrise and sunset while the real ones are unknown: 6:30 and 18:30. */
    const val SUNRISE = 6 * 60 + 30
    const val SUNSET = 18 * 60 + 30

    /** Minutes a dawn or dusk takes on either side of the sunrise or sunset. */
    private const val TWILIGHT = 75

    /** Shorter days or nights than this are near the poles, where the times stop making sense. */
    private const val SHORTEST = 60

    /** A clear night with the moon well up, whatever the time (EQUIP > SKY > NIGHT). */
    val NIGHT = SkyMoment(SkyPhase.NIGHT, SkyPhase.NIGHT, 0f, sun = null, moon = 0.24f)

    /** All times are minutes of the day. The sunset may be past midnight, as in a northern summer. */
    fun at(minute: Int, sunrise: Int? = null, sunset: Int? = null): SkyMoment {
        var rise = sunrise ?: SUNRISE
        var day = (sunset ?: SUNSET).minus(rise).mod(DAY_MINUTES)
        if (sunrise == null || sunset == null || day < SHORTEST || day > DAY_MINUTES - SHORTEST) {
            rise = SUNRISE
            day = SUNSET - SUNRISE
        }
        val night = DAY_MINUTES - day
        val twilight = minOf(TWILIGHT, day / 2, night / 2)
        // The glow holds for the third of it nearest the sunrise or sunset, then fades.
        fun faded(minutes: Int) = ((minutes - twilight / 3f) / (twilight - twilight / 3f)).coerceIn(0f, 1f)
        val sinceRise = (minute - rise).mod(DAY_MINUTES)
        if (sinceRise < day) {
            val sun = sinceRise / day.toFloat()
            val left = day - sinceRise
            return when {
                sinceRise < twilight -> SkyMoment(SkyPhase.DAWN, SkyPhase.DAY, faded(sinceRise), sun, null)
                left < twilight -> SkyMoment(SkyPhase.DUSK, SkyPhase.DAY, faded(left), sun, null)
                else -> SkyMoment(SkyPhase.DAY, SkyPhase.DAY, 0f, sun, null)
            }
        }
        val sinceSet = sinceRise - day
        val moon = sinceSet / night.toFloat()
        val left = night - sinceSet
        return when {
            sinceSet < twilight -> SkyMoment(SkyPhase.DUSK, SkyPhase.NIGHT, faded(sinceSet), null, moon)
            left < twilight -> SkyMoment(SkyPhase.DAWN, SkyPhase.NIGHT, faded(left), null, moon)
            else -> SkyMoment(SkyPhase.NIGHT, SkyPhase.NIGHT, 0f, null, moon)
        }
    }
}
