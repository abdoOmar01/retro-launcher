package com.pocketquest.launcher.model

/** A widget on the PORTAL screen. [id] is Android's; [provider] is "package/class". */
data class PlacedWidget(
    val id: Int,
    val provider: String,
    val label: String,
    val spanX: Int,
    val spanY: Int,
)

/** A widget an installed app offers, as the picker lists it. [key] is "package/class#userSerial". */
data class WidgetChoice(
    val key: String,
    val provider: String,
    val userSerial: Long,
    val appLabel: String,
    val label: String,
    val spanX: Int,
    val spanY: Int,
)

/** What the hold sheet may offer for a widget. */
data class WidgetTraits(
    val resizeX: Boolean = true,
    val resizeY: Boolean = true,
    val minX: Int = 1,
    val minY: Int = 1,
    /** The widget has a setup screen that can be opened again. */
    val hasSettings: Boolean = false,
)

/** Where PORTAL's widgets go: a grid of [COLUMNS] (more on wide screens) that grows downwards. */
object WidgetGrid {
    const val COLUMNS = 4
    const val MAX_SPAN_Y = 6

    /** The cell a widget's own size is measured against, in dp; about what most launchers use. */
    private const val NOMINAL_CELL = 74
    const val GAP = 8

    data class Spot(val widget: PlacedWidget, val column: Int, val row: Int, val spanX: Int, val spanY: Int)

    /** Puts each widget, in order, in the first free place it fits, reading left to right and down. */
    fun pack(widgets: List<PlacedWidget>, columns: Int = COLUMNS): List<Spot> {
        val taken = mutableListOf<BooleanArray>()
        fun row(i: Int): BooleanArray {
            while (taken.size <= i) taken += BooleanArray(columns)
            return taken[i]
        }
        return widgets.map { w ->
            val sx = w.spanX.coerceIn(1, columns)
            val sy = w.spanY.coerceIn(1, MAX_SPAN_Y)
            fun fits(column: Int, top: Int) =
                column + sx <= columns && (top until top + sy).all { y -> (column until column + sx).none { x -> row(y)[x] } }
            // The grid grows downwards without end, so there is always a place.
            val at = generateSequence(0) { it + 1 }.first { fits(it % columns, it / columns) }
            val column = at % columns
            val top = at / columns
            for (y in top until top + sy) for (x in column until column + sx) row(y)[x] = true
            Spot(w, column, top, sx, sy)
        }
    }

    fun rows(spots: List<Spot>): Int = spots.maxOfOrNull { it.row + it.spanY } ?: 0

    /** How many cells a widget that needs [dp] takes, from 1 to [max]. */
    fun spanFor(dp: Int, max: Int): Int = ((dp + GAP + NOMINAL_CELL + GAP - 1) / (NOMINAL_CELL + GAP)).coerceIn(1, max)

    /** [widgets] with the one called [id] moved [by] places earlier (negative) or later. */
    fun move(widgets: List<PlacedWidget>, id: Int, by: Int): List<PlacedWidget> {
        val from = widgets.indexOfFirst { it.id == id }
        if (from < 0) return widgets
        val to = (from + by).coerceIn(widgets.indices)
        return widgets.toMutableList().apply { add(to, removeAt(from)) }
    }
}
