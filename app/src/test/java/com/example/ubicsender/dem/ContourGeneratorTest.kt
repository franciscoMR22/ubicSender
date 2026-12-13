package com.example.ubicsender.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ContourGeneratorTest {

    private val pixel = 0.001

    private fun grid(width: Int, height: Int, valueAt: (Int, Int) -> Int): DemGrid {
        val values = ShortArray(width * height)
        for (r in 0 until height) for (c in 0 until width) values[r * width + c] = valueAt(c, r).toShort()
        return DemGrid(width, height, west = -99.0, north = 20.0, pixelWidth = pixel, pixelHeight = pixel, values = values, noData = -32768)
    }

    @Test
    fun plane_producesOneStraightLinePerLevel() {
        // Altitud = 10 × columna, de 0 a 290: niveles 20, 40, ..., 280 (cruzan entre columnas).
        val g = grid(30, 10) { c, _ -> c * 10 }
        val lines = ContourGenerator.generate(g)
        val levels = lines.map { it.elevation }.sorted()
        assertEquals((1..14).map { it * 20 }, levels)
        for (line in lines) {
            assertEquals("Cada curva cruza las 10 filas", 10, line.size)
            val expectedLongitude = g.longitudeAt(line.elevation / 10.0)
            for (i in 0 until line.size) assertEquals(expectedLongitude, line.longitudes[i], 1e-9)
        }
    }

    @Test
    fun levels_areMultiplesOfInterval() {
        val g = grid(40, 40) { c, r -> 2000 + c * 13 + r * 5 }
        val lines = ContourGenerator.generate(g)
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.all { it.elevation % 20 == 0 })
    }

    @Test
    fun cone_producesClosedLoops() {
        val centerC = 25.0
        val centerR = 25.0
        val g = grid(51, 51) { c, r ->
            val d = sqrt((c - centerC) * (c - centerC) + (r - centerR) * (r - centerR))
            (3000 - d * 4).toInt()
        }
        // Los niveles desde 2920 hacia arriba forman anillos de radio menor que 20 píxeles, dentro de la malla.
        val rings = ContourGenerator.generate(g).filter { it.elevation >= 2920 }
        assertTrue(rings.isNotEmpty())
        for (line in rings) {
            val last = line.size - 1
            assertEquals(line.longitudes[0], line.longitudes[last], 1e-12)
            assertEquals(line.latitudes[0], line.latitudes[last], 1e-12)
        }
        // Cada nivel de la cima hacia afuera es un anillo único.
        assertEquals(rings.map { it.elevation }.toSet().size, rings.size)
    }

    @Test
    fun cellsWithNoData_doNotProduceSegments() {
        val g = grid(10, 10) { c, _ -> if (c == 5) -32768 else c * 10 }
        val lines = ContourGenerator.generate(g)
        for (line in lines) {
            for (i in 0 until line.size) {
                val column = (line.longitudes[i] - (-99.0)) / pixel - 0.5
                assertTrue("Ninguna curva debe tocar la columna sin dato", column < 4.0 || column > 6.0)
            }
        }
    }

    @Test
    fun flatGrid_producesNoLines() {
        assertTrue(ContourGenerator.generate(grid(10, 10) { _, _ -> 2000 }).isEmpty())
    }

    @Test
    fun valueExactlyOnLevel_doesNotDuplicateOrBreakLines() {
        // Valores 0,20,40,...: cada columna coincide con un nivel.
        val g = grid(12, 6) { c, _ -> c * 20 }
        val lines = ContourGenerator.generate(g)
        assertEquals((1..11).map { it * 20 }, lines.map { it.elevation }.sorted())
        assertTrue(lines.all { it.size == 6 })
    }

    @Test
    fun saddle_isResolvedWithoutLosingSegments() {
        // Dos picos opuestos en diagonal alrededor de un punto de silla a 2010 m.
        val g = grid(3, 3) { c, r -> if ((c + r) % 2 == 0) 2030 else 1990 }
        val lines = ContourGenerator.generate(g)
        assertTrue(lines.any { it.elevation == 2000 })
    }

    @Test
    fun cancellation_interruptsGeneration() {
        val g = grid(100, 100) { c, r -> c + r }
        var thrown = false
        try {
            ContourGenerator.generate(g, isCancelled = { true })
        } catch (_: InterruptedException) {
            thrown = true
        }
        assertTrue(thrown)
    }
}
