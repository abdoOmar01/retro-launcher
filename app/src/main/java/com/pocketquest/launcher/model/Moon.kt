package com.pocketquest.launcher.model

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The moon's shape. [angle] is how far it has moved on from the sun, in degrees: 0 is a new
 * moon, 90 the first quarter, 180 a full moon and 270 the last quarter.
 */
data class MoonPhase(val angle: Double) {
    /** Growing towards full. */
    val waxing: Boolean get() = angle < 180

    /** How much of the disk is lit: 0 when new, 1 when full. */
    val lit: Double get() = (1 - cos(Math.toRadians(angle))) / 2

    /** The four named moments last about a day each; the shapes between them fill the rest. */
    val label: String
        get() = when {
            near(0.0) -> "new moon"
            near(90.0) -> "first quarter"
            near(180.0) -> "full moon"
            near(270.0) -> "last quarter"
            angle < 90 -> "waxing crescent"
            angle < 180 -> "waxing gibbous"
            angle < 270 -> "waning gibbous"
            else -> "waning crescent"
        }

    /** Whether the moon is within half a day's travel of [mark]. */
    private fun near(mark: Double) = abs((angle - mark + 180).mod(360.0) - 180) <= DEGREES_A_DAY / 2

    private companion object {
        /** From one new moon to the next takes 29.53 days. */
        const val DEGREES_A_DAY = 360 / 29.530589
    }
}

/**
 * Where the moon is in its month, from the time alone. These are the largest terms of the
 * moon's motion (Meeus, "Astronomical Algorithms"), good to about half a degree: an hour of
 * the moon's time, far less than one block of the drawing.
 */
object Moon {
    /** Noon on January 1, 2000, which the formulas count from. */
    private const val EPOCH_MILLIS = 946_728_000_000.0
    private const val CENTURY_MILLIS = 36_525 * 86_400_000.0

    fun at(millis: Long): MoonPhase {
        val t = (millis - EPOCH_MILLIS) / CENTURY_MILLIS
        // Mean distance of the moon from the sun, and how far the sun and the moon are along their ovals.
        val apart = 297.8501921 + 445_267.1114034 * t
        val sun = 357.5291092 + 35_999.0502909 * t
        val moon = 134.9633964 + 477_198.8675055 * t
        fun wave(size: Double, degrees: Double) = size * sin(Math.toRadians(degrees))
        val angle = apart +
            wave(6.289, moon) -
            wave(2.100, sun) +
            wave(1.274, 2 * apart - moon) +
            wave(0.658, 2 * apart) +
            wave(0.214, 2 * moon) +
            wave(0.110, apart)
        return MoonPhase(angle.mod(360.0))
    }
}
