package com.example.ubicsender.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DemGridTest {

    private val noData: Short = -32768

    /** Malla de 5 columnas × 4 filas con el valor `fila * 10 + columna`; el píxel (4, 3) no tiene dato. */
    private fun grid(): DemGrid {
        val values = ShortArray(20) { i -> ((i / 5) * 10 + i % 5).toShort() }
        values[3 * 5 + 4] = noData
        return DemGrid(5, 4, west = -100.0, north = 20.0, pixelWidth = 0.001, pixelHeight = 0.001, values = values, noData = noData)
    }

    @Test
    fun subGrid_copiesTheRequestedRangeAndMovesTheOrigin() {
        val sub = grid().subGrid(firstColumn = 1, lastColumn = 3, firstRow = 1, lastRow = 2)

        assertEquals(3, sub.width)
        assertEquals(2, sub.height)
        assertEquals(-100.0 + 0.001, sub.west, 1e-12)
        assertEquals(20.0 - 0.001, sub.north, 1e-12)
        assertEquals(11, sub.value(0, 0))
        assertEquals(23, sub.value(2, 1))
    }

    @Test
    fun subGrid_keepsNoDataAndCenterCoordinates() {
        val original = grid()
        val sub = original.subGrid(firstColumn = 2, lastColumn = 4)

        assertEquals(3, sub.width)
        assertEquals(4, sub.height)
        assertNull(sub.value(2, 3))
        assertEquals(original.longitudeAt(3.0), sub.longitudeAt(1.0), 1e-12)
        assertEquals(original.latitudeAt(2.0), sub.latitudeAt(2.0), 1e-12)
    }

    @Test(expected = IllegalArgumentException::class)
    fun subGrid_rejectsRangesOutsideTheGrid() {
        grid().subGrid(firstColumn = 0, lastColumn = 5)
    }
}
