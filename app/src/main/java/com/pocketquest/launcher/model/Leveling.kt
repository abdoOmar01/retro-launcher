package com.pocketquest.launcher.model

import kotlin.math.sqrt

/**
 * Turns an app's launch count into an RPG level.
 * Level n starts at (n-1)^2 launches: 0 -> LV 1, 1 -> LV 2, 4 -> LV 3, 9 -> LV 4 ... capped at 99.
 */
object Leveling {
    const val MAX_LEVEL = 99

    fun levelFor(launches: Int): Int {
        if (launches <= 0) return 1
        return (sqrt(launches.toDouble()).toInt() + 1).coerceAtMost(MAX_LEVEL)
    }

    /** Progress from the current level to the next, 0..100. */
    fun progressPercent(launches: Int): Int {
        val level = levelFor(launches)
        if (level >= MAX_LEVEL) return 100
        val start = (level - 1) * (level - 1)
        val next = level * level
        return ((launches.coerceAtLeast(0) - start) * 100) / (next - start)
    }
}
