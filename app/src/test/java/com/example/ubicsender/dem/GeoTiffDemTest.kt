package com.example.ubicsender.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GeoTiffDemTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val pixel = 0.001
    private val west = -99.0
    private val north = 20.0

    private fun value(column: Int, row: Int) = 1000 + column * 3 + row * 7

    private fun synthetic(pixelIsPoint: Boolean = false, noData: Int = -32768) =
        folder.newFile().also {
            TestTiff.write(
                file = it,
                width = 300,
                height = 200,
                tileSize = 32,
                west = west,
                north = north,
                pixel = pixel,
                pixelIsPoint = pixelIsPoint,
                noData = noData,
                valueAt = ::value,
            )
        }

    @Test
    fun open_readsDimensionsAndGeoreference() {
        GeoTiffDem.open(synthetic()).use { dem ->
            assertEquals(300, dem.width)
            assertEquals(200, dem.height)
            assertEquals(west, dem.west, 1e-12)
            assertEquals(north, dem.north, 1e-12)
            assertEquals(pixel, dem.pixelWidth, 1e-12)
            assertEquals((-32768).toShort(), dem.noData)
        }
    }

    @Test
    fun readWindow_returnsExpectedValuesAcrossTileBoundaries() {
        GeoTiffDem.open(synthetic()).use { dem ->
            // Columnas 50 a 149 y filas 30 a 89 (cruza varias teselas de 32 × 32).
            val bbox = DemBbox(west + 50 * pixel, north - 90 * pixel, west + 150 * pixel, north - 30 * pixel)
            val grid = dem.readWindow(bbox)
            assertEquals(100, grid.width)
            assertEquals(60, grid.height)
            assertEquals(value(50, 30), grid.value(0, 0))
            assertEquals(value(149, 89), grid.value(99, 59))
            assertEquals(value(70, 41), grid.value(20, 11))
            assertEquals(west + 50 * pixel, grid.west, 1e-9)
            assertEquals(north - 30 * pixel, grid.north, 1e-9)
        }
    }

    @Test
    fun readWindow_pixelIsPoint_shiftsOriginByHalfPixel() {
        GeoTiffDem.open(synthetic(pixelIsPoint = true)).use { dem ->
            assertEquals(west - pixel / 2, dem.west, 1e-12)
            assertEquals(north + pixel / 2, dem.north, 1e-12)
        }
    }

    @Test
    fun readWindow_outsideCoverage_throws() {
        GeoTiffDem.open(synthetic()).use { dem ->
            assertThrows(DemOutsideCoverageException::class.java) {
                dem.readWindow(DemBbox(west - 0.5, north - 0.1, west - 0.2, north - 0.05))
            }
            assertThrows(DemOutsideCoverageException::class.java) {
                dem.readWindow(DemBbox(west + 0.1, north - 0.5, west + 0.2, north - 0.1))
            }
        }
    }

    @Test
    fun readWindow_usesNoDataFromFile() {
        GeoTiffDem.open(synthetic(noData = -9999)).use { dem ->
            assertEquals((-9999).toShort(), dem.noData)
        }
    }

    @Test
    fun open_notATiff_throwsFormatException() {
        val file = folder.newFile()
        file.writeText("esto no es un TIFF, solo texto de prueba")
        assertThrows(DemFormatException::class.java) { GeoTiffDem.open(file) }
    }

    @Test
    fun open_emptyFile_throwsFormatException() {
        assertThrows(DemFormatException::class.java) { GeoTiffDem.open(folder.newFile()) }
    }

    @Test
    fun open_truncatedTiff_failsWithoutCrash() {
        val bytes = synthetic().readBytes()
        val truncated = folder.newFile()
        truncated.writeBytes(bytes.copyOf(bytes.size - 400))
        val failed = try {
            GeoTiffDem.open(truncated).use { it.readWindow(DemBbox(west, north - 0.2, west + 0.3, north)) }
            false
        } catch (_: Exception) {
            true
        }
        assertTrue(failed)
    }

    @Test
    fun sampleBilinear_interpolatesBetweenPixelCenters() {
        GeoTiffDem.open(synthetic()).use { dem ->
            val grid = dem.readWindow(DemBbox(west + 10 * pixel, north - 60 * pixel, west + 60 * pixel, north - 10 * pixel))
            // Punto a mitad entre los centros de las columnas 20 y 21 y de las filas 20 y 21.
            val longitude = grid.longitudeAt(10.5 + 0.0) // columna 10 de la ventana = 20 del ráster
            val latitude = grid.latitudeAt(10.5)
            val expected = (value(20, 20) + value(21, 20) + value(20, 21) + value(21, 21)) / 4.0
            assertEquals(expected, grid.sampleBilinear(longitude, latitude)!!, 1e-6)
            assertNull(grid.sampleBilinear(grid.west - 0.01, grid.north - 0.01))
        }
    }
}
