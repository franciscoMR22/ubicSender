package com.example.ubicsender.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapStyleTest {

    private val template = """
        {"glyphs":"file://${MapStyle.MARKER_GLYPHS_DIR}/{fontstack}/{range}.pbf",
         "sprite":"file://${MapStyle.MARKER_SPRITES_DIR}/light",
         "url":"pmtiles://file://${MapStyle.MARKER_PMTILES_FILE}"}
    """.trimIndent()

    @Test
    fun substitute_replacesAllMarkersWithAbsolutePaths() {
        val result = MapStyle.substitute(
            template = template,
            pmtilesFile = "/storage/emulated/0/Android/data/app/files/mapas/mexico.pmtiles",
            glyphsDir = "/storage/emulated/0/Android/data/app/files/mapas/glyphs",
            spritesDir = "/storage/emulated/0/Android/data/app/files/mapas/sprites",
        )

        assertTrue(result.contains("pmtiles://file:///storage/emulated/0/Android/data/app/files/mapas/mexico.pmtiles"))
        assertTrue(result.contains("file:///storage/emulated/0/Android/data/app/files/mapas/glyphs/{fontstack}/{range}.pbf"))
        assertTrue(result.contains("file:///storage/emulated/0/Android/data/app/files/mapas/sprites/light"))
        assertFalse(result.contains("\${"))
    }

    @Test
    fun substitute_escapesBackslashesAndQuotes() {
        val result = MapStyle.substitute(
            template = "\"${MapStyle.MARKER_PMTILES_FILE}\"",
            pmtilesFile = "a\\b\"c",
            glyphsDir = "",
            spritesDir = "",
        )

        assertEquals("\"a\\\\b\\\"c\"", result)
    }

    @Test
    fun mapDefaults_haveExpectedValues() {
        assertEquals(4.0, MapDefaults.MIN_ZOOM, 0.0)
        assertEquals(25.0, MapDefaults.MAX_ZOOM, 0.0)
        assertEquals(17.0, MapDefaults.TARGET_ZOOM, 0.0)
    }

    @Test
    fun mapDefaults_coverageHasExpectedBounds() {
        assertEquals(-118.5, MapDefaults.COVERAGE_WEST, 0.0)
        assertEquals(14.5, MapDefaults.COVERAGE_SOUTH, 0.0)
        assertEquals(-86.7, MapDefaults.COVERAGE_EAST, 0.0)
        assertEquals(32.8, MapDefaults.COVERAGE_NORTH, 0.0)
    }

    @Test
    fun mapFiles_usesMexicoPmtiles() {
        assertEquals("mexico.pmtiles", MapFiles.PMTILES_NAME)
    }

    @Test
    fun isInsideCoverage_acceptsInteriorAndBorderPoints() {
        assertTrue(MapDefaults.isInsideCoverage(19.185, -98.68))
        assertTrue(MapDefaults.isInsideCoverage(14.5, -118.5))
        assertTrue(MapDefaults.isInsideCoverage(32.8, -86.7))
    }

    @Test
    fun isInsideCoverage_rejectsPointsOutsideEachSide() {
        assertFalse(MapDefaults.isInsideCoverage(14.4999, -100.0))
        assertFalse(MapDefaults.isInsideCoverage(32.8001, -100.0))
        assertFalse(MapDefaults.isInsideCoverage(20.0, -118.5001))
        assertFalse(MapDefaults.isInsideCoverage(20.0, -86.6999))
    }
}
