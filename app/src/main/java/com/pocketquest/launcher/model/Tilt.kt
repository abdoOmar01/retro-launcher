package com.pocketquest.launcher.model

/** How far the phone leans from the way it is usually held, -1 to 1 along the screen's own sides. */
data class Tilt(val x: Float, val y: Float) {
    companion object { val NONE = Tilt(0f, 0f) }
}

/**
 * Turns gravity readings into a [Tilt]. It smooths out a shaky hand, and whatever way the
 * phone is held for a while becomes the new middle, so lying in bed doesn't pin the scenery
 * to one side.
 */
class TiltFilter {
    private var x = 0f
    private var y = 0f
    private var midX = 0f
    private var midY = 0f
    private var started = false

    /** [gx] and [gy]: gravity along the phone's sides in g; [quarterTurns]: how the screen is turned (Surface.ROTATION_*). */
    fun next(gx: Float, gy: Float, quarterTurns: Int): Tilt {
        val (sx, sy) = when (quarterTurns) {
            1 -> -gy to gx
            2 -> -gx to -gy
            3 -> gy to -gx
            else -> gx to gy
        }
        if (!started) {
            started = true
            x = sx; y = sy; midX = sx; midY = sy
        }
        x += (sx - x) * SMOOTH
        y += (sy - y) * SMOOTH
        midX += (x - midX) * RECENTER
        midY += (y - midY) * RECENTER
        return Tilt(((x - midX) * GAIN).coerceIn(-1f, 1f), ((y - midY) * GAIN).coerceIn(-1f, 1f))
    }

    private companion object {
        const val SMOOTH = 0.25f
        const val RECENTER = 0.012f

        /** Full tilt at about 25 degrees. */
        const val GAIN = 2.4f
    }
}
