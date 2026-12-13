package com.example.ubicsender.dem

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LineSimplifierTest {

    private fun line(vararg points: Pair<Double, Double>) = ContourLine(
        elevation = 2400,
        longitudes = points.map { it.first }.toDoubleArray(),
        latitudes = points.map { it.second }.toDoubleArray(),
    )

    @Test
    fun simplify_collinearPoints_keepsOnlyTheEnds() {
        val input = line(0.0 to 0.0, 0.001 to 0.001, 0.002 to 0.002, 0.003 to 0.003)
        val result = LineSimplifier.simplify(input, 0.00004)
        assertArrayEquals(doubleArrayOf(0.0, 0.003), result.longitudes, 0.0)
        assertArrayEquals(doubleArrayOf(0.0, 0.003), result.latitudes, 0.0)
        assertEquals(2400, result.elevation)
    }

    @Test
    fun simplify_keepsVerticesBeyondTolerance() {
        val input = line(0.0 to 0.0, 0.001 to 0.0005, 0.002 to 0.0)
        val result = LineSimplifier.simplify(input, 0.00004)
        assertEquals(3, result.size)
    }

    @Test
    fun simplify_dropsVerticesWithinTolerance() {
        val input = line(0.0 to 0.0, 0.001 to 0.00001, 0.002 to 0.0)
        val result = LineSimplifier.simplify(input, 0.00004)
        assertEquals(2, result.size)
    }

    @Test
    fun simplify_alwaysKeepsFirstAndLastVertex() {
        val input = line(0.0 to 0.0, 0.0005 to 0.00001, 0.001 to 0.00002, 0.0015 to 0.00001, 0.002 to 0.0)
        val result = LineSimplifier.simplify(input, 0.001)
        assertEquals(0.0, result.longitudes.first(), 0.0)
        assertEquals(0.002, result.longitudes.last(), 0.0)
    }

    @Test
    fun simplify_closedRing_keepsItsShape() {
        // Cuadrado cerrado con vértices intermedios sobre cada lado: quedan las 4 esquinas y el cierre.
        val input = line(
            0.0 to 0.0, 0.001 to 0.0, 0.002 to 0.0,
            0.002 to 0.001, 0.002 to 0.002,
            0.001 to 0.002, 0.0 to 0.002,
            0.0 to 0.001, 0.0 to 0.0,
        )
        val result = LineSimplifier.simplify(input, 0.00004)
        assertEquals(5, result.size)
        assertEquals(result.longitudes.first(), result.longitudes.last(), 0.0)
        assertEquals(result.latitudes.first(), result.latitudes.last(), 0.0)
    }

    @Test
    fun simplify_shortLines_areReturnedUnchanged() {
        val input = line(0.0 to 0.0, 0.001 to 0.001)
        assertSame(input, LineSimplifier.simplify(input, 0.00004))
    }
}
