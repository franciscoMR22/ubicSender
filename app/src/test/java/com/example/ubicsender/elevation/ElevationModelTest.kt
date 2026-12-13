package com.example.ubicsender.elevation

import com.example.ubicsender.dem.DemBbox
import com.example.ubicsender.dem.DemGrid
import com.example.ubicsender.dem.TerrariumTiles
import com.example.ubicsender.dem.TileId
import com.example.ubicsender.dem.WebMercator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElevationModelTest {

    private val pixel = 0.00013888889
    private val bbox = DemBbox.MAP

    /** Plano lineal en longitud y latitud, en metros. */
    private fun plane(lon: Double, lat: Double) = 3000.0 + (lon + 98.68) * 20000.0 + (lat - 19.185) * 10000.0

    private fun planeGrid(): DemGrid {
        val width = Math.ceil((bbox.east - bbox.west) / pixel).toInt()
        val height = Math.ceil((bbox.north - bbox.south) / pixel).toInt()
        val grid = ShortArray(width * height)
        for (r in 0 until height) for (c in 0 until width) {
            val lon = bbox.west + (c + 0.5) * pixel
            val lat = bbox.north - (r + 0.5) * pixel
            grid[r * width + c] = Math.round(plane(lon, lat)).toInt().toShort()
        }
        return DemGrid(width, height, bbox.west, bbox.north, pixel, pixel, grid, noData = -32768)
    }

    /** Cargador de teselas generadas con el mismo código de la importación; solo existen las del bbox. */
    private fun modelFor(grid: DemGrid): ElevationModel {
        val available = TerrariumTiles.tilesCovering(bbox).toSet()
        return ElevationModel { tile: TileId ->
            if (tile !in available) {
                null
            } else {
                val rgb = TerrariumTiles.render(grid, tile)
                IntArray(256 * 256) { i ->
                    (0xFF shl 24) or
                        ((rgb[i * 3].toInt() and 0xFF) shl 16) or
                        ((rgb[i * 3 + 1].toInt() and 0xFF) shl 8) or
                        (rgb[i * 3 + 2].toInt() and 0xFF)
                }
            }
        }
    }

    @Test
    fun altitudeAt_insideArea_matchesTerrainWithinOneMeter() {
        val model = modelFor(planeGrid())
        for ((lon, lat) in listOf(-98.70 to 19.19, -98.65 to 19.20, -98.7365 to 19.2106, -98.6406 to 19.1763)) {
            val altitude = model.altitudeAt(lon, lat)
            assertNotNull("Debe haber altitud en $lon, $lat", altitude)
            assertEquals(plane(lon, lat), altitude!!, 1.0)
        }
    }

    @Test
    fun altitudeAt_acrossTileBoundaries_isContinuous() {
        val model = modelFor(planeGrid())
        val boundaryX = WebMercator.tileX(-98.68, 13).toInt() + 1
        val lonBoundary = WebMercator.longitude(boundaryX.toDouble(), 13)
        val lat = 19.19
        for (offset in listOf(-0.0003, -0.00005, -0.000001, 0.0, 0.000001, 0.00005, 0.0003)) {
            val lon = lonBoundary + offset
            assertEquals(plane(lon, lat), model.altitudeAt(lon, lat)!!, 1.0)
        }
        val boundaryY = WebMercator.tileY(19.19, 13).toInt() + 1
        val latBoundary = WebMercator.latitude(boundaryY.toDouble(), 13)
        for (offset in listOf(-0.0003, -0.000001, 0.000001, 0.0003)) {
            val la = latBoundary + offset
            if (la in bbox.south..bbox.north) assertEquals(plane(-98.68, la), model.altitudeAt(-98.68, la)!!, 1.0)
        }
    }

    @Test
    fun altitudeAt_outsideDemArea_isNull() {
        val model = modelFor(planeGrid())
        // Fuera del bbox pero dentro de una tesela existente: píxeles sin dato.
        assertNull(model.altitudeAt(bbox.west - 0.005, 19.19))
        assertNull(model.altitudeAt(-98.68, bbox.north + 0.005))
        // Lejos del área: la tesela no existe.
        assertNull(model.altitudeAt(-99.5, 19.19))
        assertNull(model.altitudeAt(-100.0, 21.0))
    }

    @Test
    fun altitudeAt_tileLoadedOnlyOncePerTile() {
        val grid = planeGrid()
        var loads = 0
        val inner = modelFor(grid)
        val counting = ElevationModel { tile ->
            loads++
            TerrariumTiles.tilesCovering(bbox).firstOrNull { it == tile }?.let {
                val rgb = TerrariumTiles.render(grid, it)
                IntArray(256 * 256) { i ->
                    (0xFF shl 24) or ((rgb[i * 3].toInt() and 0xFF) shl 16) or
                        ((rgb[i * 3 + 1].toInt() and 0xFF) shl 8) or (rgb[i * 3 + 2].toInt() and 0xFF)
                }
            }
        }
        assertNotNull(inner.altitudeAt(-98.68, 19.19))
        repeat(50) { counting.altitudeAt(-98.68, 19.19) }
        assertTrue("Cada tesela se carga una sola vez, cargas: $loads", loads <= 4)
    }

    @Test
    fun lookup_resolvesAllThreeOutcomes() {
        val model = modelFor(planeGrid())
        assertEquals(TapResult.DemNotImported, ElevationLookup.resolve(model, false, -98.68, 19.19))
        assertEquals(TapResult.OutsideDem, ElevationLookup.resolve(model, true, -99.5, 19.19))
        val inside = ElevationLookup.resolve(model, true, -98.68, 19.19)
        assertTrue(inside is TapResult.Altitude)
        assertEquals(3000.0 + 0.0 + 50.0, (inside as TapResult.Altitude).meters, 1.5)
    }
}
