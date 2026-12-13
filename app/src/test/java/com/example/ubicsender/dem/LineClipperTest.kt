package com.example.ubicsender.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineClipperTest {

    private fun line(vararg points: Pair<Double, Double>) = ContourLine(
        elevation = 3000,
        longitudes = points.map { it.first }.toDoubleArray(),
        latitudes = points.map { it.second }.toDoubleArray(),
    )

    @Test
    fun clip_lineInsideTheRectangle_isReturnedWhole() {
        val parts = LineClipper.clip(line(1.0 to 1.0, 2.0 to 2.0, 3.0 to 1.0), 0.0, 0.0, 4.0, 4.0)
        assertEquals(1, parts.size)
        assertEquals(3, parts[0].size)
        assertEquals(3000, parts[0].elevation)
    }

    @Test
    fun clip_lineOutsideTheRectangle_isDropped() {
        assertTrue(LineClipper.clip(line(5.0 to 5.0, 6.0 to 6.0), 0.0, 0.0, 4.0, 4.0).isEmpty())
    }

    @Test
    fun clip_lineCrossingTheEdge_isCutOnTheEdge() {
        val parts = LineClipper.clip(line(1.0 to 1.0, 7.0 to 1.0), 0.0, 0.0, 4.0, 4.0)
        assertEquals(1, parts.size)
        assertEquals(4.0, parts[0].longitudes.last(), 0.0)
        assertEquals(1.0, parts[0].latitudes.last(), 0.0)
    }

    @Test
    fun clip_lineThatLeavesAndReturns_producesTwoParts() {
        // Sale por el lado derecho y vuelve a entrar por el mismo lado.
        val parts = LineClipper.clip(line(1.0 to 1.0, 6.0 to 2.0, 6.0 to 3.0, 1.0 to 3.0), 0.0, 0.0, 4.0, 4.0)
        assertEquals(2, parts.size)
        assertEquals(4.0, parts[0].longitudes.last(), 1e-12)
        assertEquals(4.0, parts[1].longitudes.first(), 1e-12)
    }

    @Test
    fun clip_adjacentRectangles_shareTheSameCutPoint() {
        val crossing = line(1.0 to 0.3, 3.0 to 1.7)
        val left = LineClipper.clip(crossing, 0.0, 0.0, 2.0, 2.0).single()
        val right = LineClipper.clip(crossing, 2.0, 0.0, 4.0, 2.0).single()
        assertEquals(left.longitudes.last(), right.longitudes.first(), 0.0)
        assertEquals(left.latitudes.last(), right.latitudes.first(), 0.0)
    }

    @Test
    fun clip_lineTouchingAnEdgeAtAPoint_producesNothing() {
        assertTrue(LineClipper.clip(line(5.0 to 2.0, 4.0 to 2.0, 5.0 to 3.0), 0.0, 0.0, 4.0, 4.0).isEmpty())
    }
}
