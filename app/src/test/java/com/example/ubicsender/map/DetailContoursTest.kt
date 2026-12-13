package com.example.ubicsender.map

import com.example.ubicsender.dem.ContourGeoJson
import com.example.ubicsender.dem.ContourLine
import com.example.ubicsender.dem.DemFiles
import com.example.ubicsender.dem.TerrariumTiles
import com.example.ubicsender.dem.WebMercator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.floor

class DetailContoursTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun writeDetail(stateDir: File, x: Int, y: Int, elevation: Int) {
        val line = ContourLine(elevation, doubleArrayOf(-98.7, -98.69), doubleArrayOf(19.1, 19.11))
        ContourGeoJson.write(DemFiles.detailFile(stateDir, x, y).also { it.parentFile!!.mkdirs() }, listOf(line))
    }

    @Test
    fun range_coversTheVisibleAreaPlusTheMargin() {
        val zoom = TerrariumTiles.ZOOM
        val west = -98.70
        val east = -98.60
        val north = 19.20
        val south = 19.10

        val withoutMargin = DetailContours.range(west, south, east, north, margin = 0)
        val withMargin = DetailContours.range(west, south, east, north, margin = 1)

        assertEquals(floor(WebMercator.tileX(west, zoom)).toInt(), withoutMargin.minX)
        assertEquals(floor(WebMercator.tileX(east, zoom)).toInt(), withoutMargin.maxX)
        assertEquals(floor(WebMercator.tileY(north, zoom)).toInt(), withoutMargin.minY)
        assertEquals(floor(WebMercator.tileY(south, zoom)).toInt(), withoutMargin.maxY)
        assertEquals(withoutMargin.minX - 1, withMargin.minX)
        assertEquals(withoutMargin.maxX + 1, withMargin.maxX)
        assertEquals(withoutMargin.minY - 1, withMargin.minY)
        assertEquals(withoutMargin.maxY + 1, withMargin.maxY)
    }

    @Test
    fun load_mergesTheTilesOfAllStatesAndIgnoresMissingOnes() {
        val stateA = folder.newFolder("estado-a")
        val stateB = folder.newFolder("estado-b")
        writeDetail(stateA, 10, 20, 2400)
        writeDetail(stateA, 11, 20, 2420)
        writeDetail(stateB, 10, 20, 2440)
        writeDetail(stateA, 50, 50, 9999)

        val json = DetailContours.load(listOf(stateA, stateB), TileRange(10, 12, 20, 21))

        assertTrue(json.startsWith("{\"type\":\"FeatureCollection\",\"features\":["))
        assertTrue(json.endsWith("]}"))
        assertTrue(json.contains("\"ele\":2400"))
        assertTrue(json.contains("\"ele\":2420"))
        assertTrue(json.contains("\"ele\":2440"))
        assertTrue(!json.contains("\"ele\":9999"))
        assertEquals(3, Regex("\"type\":\"Feature\"").findAll(json).count())
    }

    @Test
    fun load_withoutCurves_returnsAnEmptyCollection() {
        val state = folder.newFolder("estado-vacio")
        assertEquals(ContourLayer.EMPTY_COLLECTION, DetailContours.load(listOf(state), TileRange(0, 1, 0, 1)))
    }

    @Test
    fun load_ofAnExcessiveRange_returnsAnEmptyCollection() {
        val state = folder.newFolder("estado-a")
        writeDetail(state, 0, 0, 2400)
        val json = DetailContours.load(listOf(state), TileRange(0, 100, 0, 100))
        assertEquals(ContourLayer.EMPTY_COLLECTION, json)
    }
}
