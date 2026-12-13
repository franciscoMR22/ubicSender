package com.example.ubicsender.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.imageio.ImageIO

class TerrariumTilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun roundTrip(elevation: Double): Double? {
        val rgb = ByteArray(3)
        TerrariumTiles.encodeInto(rgb, 0, elevation)
        return TerrariumTiles.decode(rgb[0].toInt() and 0xFF, rgb[1].toInt() and 0xFF, rgb[2].toInt() and 0xFF)
    }

    @Test
    fun encodeDecode_roundTripWithinOneEightyFifthOfAMeter() {
        for (elevation in listOf(0.0, 335.0, 2305.8, 3000.25, 5230.37, 5405.0, -50.5)) {
            assertEquals(elevation, roundTrip(elevation)!!, 1.0 / 256.0)
        }
    }

    @Test
    fun encode_nullMeansNoData() {
        val rgb = ByteArray(3) { 9 }
        TerrariumTiles.encodeInto(rgb, 0, null)
        assertNull(TerrariumTiles.decode(rgb[0].toInt(), rgb[1].toInt(), rgb[2].toInt()))
    }

    @Test
    fun encode_matchesDocumentedFormula() {
        val rgb = ByteArray(3)
        TerrariumTiles.encodeInto(rgb, 0, 5230.5)
        val red = rgb[0].toInt() and 0xFF
        val green = rgb[1].toInt() and 0xFF
        val blue = rgb[2].toInt() and 0xFF
        assertEquals(5230.5, red * 256 + green + blue / 256.0 - 32768, 1e-9)
    }

    @Test
    fun webMercator_roundTripsCoordinates() {
        val x = WebMercator.tileX(-98.6406, 13)
        val y = WebMercator.tileY(19.1763, 13)
        assertEquals(-98.6406, WebMercator.longitude(x, 13), 1e-9)
        assertEquals(19.1763, WebMercator.latitude(y, 13), 1e-9)
    }

    @Test
    fun webMercator_knownTile() {
        // Zoom 0: la tesela completa; el origen de longitud 0 está en la mitad.
        assertEquals(0.5, WebMercator.tileX(0.0, 0), 1e-12)
        assertEquals(0.5, WebMercator.tileY(0.0, 0), 1e-12)
    }

    @Test
    fun tilesCovering_mapBbox_containsSummitTileAtZoom13() {
        val tiles = TerrariumTiles.tilesCovering(DemBbox.MAP)
        assertTrue(tiles.all { it.zoom == 13 })
        assertEquals(tiles.size, tiles.toSet().size)
        val summitX = WebMercator.tileX(-98.6406, 13).toInt()
        val summitY = WebMercator.tileY(19.1763, 13).toInt()
        assertTrue(tiles.contains(TileId(13, summitX, summitY)))
        assertTrue(tiles.size in 10..40)
    }

    @Test
    fun render_constantGrid_decodesConstantInsideAndNoDataOutside() {
        val bbox = DemBbox.MAP
        val pixel = 0.00013888889
        val width = Math.ceil((bbox.east - bbox.west) / pixel).toInt()
        val height = Math.ceil((bbox.north - bbox.south) / pixel).toInt()
        val values = ShortArray(width * height) { 3000 }
        val grid = DemGrid(width, height, bbox.west, bbox.north, pixel, pixel, values, noData = -32768)

        val tiles = TerrariumTiles.tilesCovering(bbox)
        val summit = TileId(13, WebMercator.tileX(-98.6406, 13).toInt(), WebMercator.tileY(19.1763, 13).toInt())
        val rgb = TerrariumTiles.render(grid, summit)
        val center = (128 * 256 + 128) * 3
        val decoded = TerrariumTiles.decode(rgb[center].toInt() and 0xFF, rgb[center + 1].toInt() and 0xFF, rgb[center + 2].toInt() and 0xFF)
        assertEquals(3000.0, decoded!!, 1.0 / 256.0)

        // Al menos una tesela de borde tiene píxeles fuera de la ventana, codificados como sin dato.
        val hasNoData = tiles.any { tile ->
            val data = TerrariumTiles.render(grid, tile)
            (0 until 256 * 256).any { i -> data[i * 3].toInt() == 0 && data[i * 3 + 1].toInt() == 0 && data[i * 3 + 2].toInt() == 0 }
        }
        assertTrue(hasNoData)
    }

    @Test
    fun pngWriter_producesReadablePngWithSamePixels() {
        val width = 4
        val height = 3
        val rgb = ByteArray(width * height * 3) { (it * 7).toByte() }
        val file = folder.newFile("prueba.png")
        PngWriter.writeRgb(file, width, height, rgb)

        val image = ImageIO.read(file)
        assertNotNull(image)
        assertEquals(width, image.width)
        assertEquals(height, image.height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val argb = image.getRGB(x, y)
                val i = (y * width + x) * 3
                assertEquals(rgb[i].toInt() and 0xFF, (argb shr 16) and 0xFF)
                assertEquals(rgb[i + 1].toInt() and 0xFF, (argb shr 8) and 0xFF)
                assertEquals(rgb[i + 2].toInt() and 0xFF, argb and 0xFF)
            }
        }
    }

    @Test
    fun pngWriter_fullTileRoundTripsTerrariumValues() {
        val rgb = ByteArray(256 * 256 * 3)
        for (i in 0 until 256 * 256) TerrariumTiles.encodeInto(rgb, i * 3, 2000.0 + i * 0.05)
        val file = folder.newFile("tesela.png")
        PngWriter.writeRgb(file, 256, 256, rgb)
        val image = ImageIO.read(file)
        for (i in listOf(0, 1000, 40000, 65535)) {
            val argb = image.getRGB(i % 256, i / 256)
            val decoded = TerrariumTiles.decode((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)!!
            assertEquals(2000.0 + i * 0.05, decoded, 1.0 / 256.0)
        }
    }
}
