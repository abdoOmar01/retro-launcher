package com.pocketquest.launcher.model

import com.pocketquest.launcher.model.WidgetGrid.Spot
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetGridTest {
    private fun w(id: Int, x: Int, y: Int) = PlacedWidget(id, "p", "W$id", x, y)

    private fun places(spots: List<Spot>) = spots.map { Triple(it.widget.id, it.column, it.row) }

    @Test fun `widgets fill rows in order, and small ones slip into gaps`() {
        val spots = WidgetGrid.pack(listOf(w(1, 3, 2), w(2, 4, 1), w(3, 1, 1), w(4, 1, 1), w(5, 2, 1)))
        assertEquals(listOf(Triple(1, 0, 0), Triple(2, 0, 2), Triple(3, 3, 0), Triple(4, 3, 1), Triple(5, 0, 3)), places(spots))
        assertEquals(4, WidgetGrid.rows(spots))
    }

    @Test fun `no two widgets ever share a cell`() {
        val random = kotlin.random.Random(3)
        val many = List(40) { w(it, 1 + random.nextInt(4), 1 + random.nextInt(4)) }
        for (columns in listOf(4, 8)) {
            val cells = WidgetGrid.pack(many, columns).flatMap { s ->
                (0 until s.spanX).flatMap { x -> (0 until s.spanY).map { y -> (s.column + x) to (s.row + y) } }
            }
            assertEquals(cells.size, cells.toSet().size)
            assertEquals(columns - 1, cells.maxOf { it.first })
        }
    }

    @Test fun `sizes outside the grid are cut to fit`() {
        val spot = WidgetGrid.pack(listOf(w(1, 9, 0))).single()
        assertEquals(4 to 1, spot.spanX to spot.spanY)
        assertEquals(0, WidgetGrid.rows(emptyList()))
    }

    @Test fun `a widget's own size becomes cells`() {
        // Android's sizes for 1 to 4 cells are 40, 110, 180 and 250dp.
        assertEquals(listOf(1, 2, 3, 4), listOf(40, 110, 180, 250).map { WidgetGrid.spanFor(it, 4) })
        assertEquals(1, WidgetGrid.spanFor(0, 4))
        assertEquals(4, WidgetGrid.spanFor(900, 4))
    }

    @Test fun `moving stops at the ends`() {
        val list = listOf(w(1, 1, 1), w(2, 1, 1), w(3, 1, 1))
        assertEquals(listOf(2, 1, 3), WidgetGrid.move(list, 2, -1).map { it.id })
        assertEquals(listOf(1, 2, 3), WidgetGrid.move(list, 1, -1).map { it.id })
        assertEquals(listOf(1, 2, 3), WidgetGrid.move(list, 3, 1).map { it.id })
        assertEquals(list, WidgetGrid.move(list, 77, 1))
    }
}
