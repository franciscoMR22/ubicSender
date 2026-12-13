package com.example.ubicsender.dem

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.floor

class DemImporterTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val pixel = 0.00013888889
    private val coordinate = Regex("\\[(-?[0-9][0-9.]*),(-?[0-9][0-9.]*)\\]")

    /** TIFF sintético que cubre el bbox del mapa con margen; la altitud crece suavemente hacia el sureste. */
    private fun writeCoveringTiff(file: File) {
        TestTiff.write(
            file = file,
            width = 1800,
            height = 1300,
            tileSize = 128,
            west = -98.78,
            north = 19.25,
            pixel = pixel,
            valueAt = { c, r -> 2400 + c / 2 + r / 3 },
        )
    }

    private fun mapasDir(name: String = "mapas") = folder.newFolder(name)

    private fun demTiff(mapas: File, name: String) = File(DemFiles.demDir(mapas), name)

    private fun stateDir(mapas: File, tiff: File) = DemFiles.stateContoursDir(DemFiles.contoursDir(mapas), tiff)

    private fun pngFiles(mapas: File): List<File> =
        DemFiles.elevationDir(mapas).walkTopDown().filter { it.isFile && it.extension == "png" }.toList()

    private fun detailFiles(stateDir: File): List<File> =
        File(stateDir, "detalle").walkTopDown().filter { it.isFile }.toList()

    private fun elevations(file: File): List<Int> =
        Regex("\"ele\":(\\d+)").findAll(file.readText()).map { it.groupValues[1].toInt() }.toList()

    private fun assertValidGeoJson(text: String) {
        assertTrue(text.startsWith("{\"type\":\"FeatureCollection\",\"features\":["))
        assertTrue(text.endsWith("]}"))
        assertEquals(text.count { it == '[' }, text.count { it == ']' })
        assertEquals(text.count { it == '{' }, text.count { it == '}' })
    }

    @Test
    fun import_generatesTilesAndTwoContourLevels() {
        val mapas = mapasDir()
        val tiff = demTiff(mapas, "15_México_r15m_v4.tif")
        writeCoveringTiff(tiff)

        val progress = mutableListOf<Float>()
        val result = DemImporter().import(mapas, tiff, onProgress = { _, f -> progress.add(f) })

        assertTrue(result.toString(), result is DemImportResult.Success)
        result as DemImportResult.Success
        assertEquals("15_México_r15m_v4.tif", result.tiffName)

        for (tile in TerrariumTiles.tilesCovering(DemBbox.MAP)) {
            assertTrue("Falta $tile", DemFiles.tileFile(DemFiles.elevationDir(mapas), tile).isFile)
        }
        assertEquals(pngFiles(mapas).size, result.tileCount)
        assertEquals(listOf("13"), DemFiles.elevationDir(mapas).listFiles()!!.map { it.name })

        val state = stateDir(mapas, tiff)
        assertEquals("15_Mexico_r15m_v4", state.name)
        assertEquals(listOf(state), DemFiles.stateDirs(mapas))

        val regional = DemFiles.regionalFile(state)
        assertValidGeoJson(regional.readText())
        val regionalLevels = elevations(regional)
        assertTrue(regionalLevels.isNotEmpty())
        assertTrue(regionalLevels.all { it % 200 == 0 })

        for (tile in TerrariumTiles.tilesCovering(DemBbox.MAP)) {
            val detail = DemFiles.detailFile(state, tile.x, tile.y)
            assertTrue("Falta el detalle de $tile", detail.isFile)
            assertValidGeoJson(detail.readText())
            assertTrue(elevations(detail).all { it % 20 == 0 })
        }
        assertEquals(0, result.minElevation % 20)
        assertTrue(result.contourLineCount > 0)
        assertTrue(DemFiles.isImported(mapas))

        assertTrue(progress.all { it in 0f..1f })
        assertEquals(1f, progress.last(), 0f)
        assertFalse(File(mapas, "elevacion.tmp").exists())
        assertFalse(File(mapas, "curvas.tmp").exists())
    }

    @Test
    fun import_detailCurves_stayInsideTheirTile() {
        val mapas = mapasDir()
        val tiff = demTiff(mapas, "cem.tif")
        writeCoveringTiff(tiff)
        assertTrue(DemImporter().import(mapas, tiff) is DemImportResult.Success)

        val state = stateDir(mapas, tiff)
        for (tile in TerrariumTiles.tilesCovering(DemBbox.MAP)) {
            val west = WebMercator.longitude(tile.x.toDouble(), tile.zoom)
            val east = WebMercator.longitude(tile.x + 1.0, tile.zoom)
            val north = WebMercator.latitude(tile.y.toDouble(), tile.zoom)
            val south = WebMercator.latitude(tile.y + 1.0, tile.zoom)
            for (match in coordinate.findAll(DemFiles.detailFile(state, tile.x, tile.y).readText())) {
                val lon = match.groupValues[1].toDouble()
                val lat = match.groupValues[2].toDouble()
                assertTrue("Longitud $lon fuera de $tile", lon in (west - 1e-5)..(east + 1e-5))
                assertTrue("Latitud $lat fuera de $tile", lat in (south - 1e-5)..(north + 1e-5))
            }
        }
    }

    @Test
    fun import_adjacentTiles_shareTheirCutPoints() {
        val mapas = mapasDir()
        val tiff = demTiff(mapas, "cem.tif")
        writeCoveringTiff(tiff)
        assertTrue(DemImporter().import(mapas, tiff) is DemImportResult.Success)

        val state = stateDir(mapas, tiff)
        val tiles = TerrariumTiles.tilesCovering(DemBbox.MAP).toSet()
        val left = tiles.first { TileId(it.zoom, it.x + 1, it.y) in tiles }
        val right = TileId(left.zoom, left.x + 1, left.y)
        val border = String.format(java.util.Locale.US, "%.5f", WebMercator.longitude(right.x.toDouble(), right.zoom))
            .trimEnd('0').trimEnd('.')

        fun pointsOnBorder(tile: TileId): Set<String> =
            coordinate.findAll(DemFiles.detailFile(state, tile.x, tile.y).readText())
                .filter { it.groupValues[1] == border }
                .map { it.groupValues[2] }
                .toSet()

        val fromLeft = pointsOnBorder(left)
        assertTrue("Debe haber curvas que cruzan el borde", fromLeft.isNotEmpty())
        assertEquals(fromLeft, pointsOnBorder(right))
    }

    @Test
    fun import_missingTiff_reportsNoTiff() {
        val mapas = mapasDir()
        val result = DemImporter().import(mapas, demTiff(mapas, "no-existe.tif"))
        assertEquals(DemImportError.NO_TIFF, (result as DemImportResult.Failure).error)
    }

    @Test
    fun import_withGarbageFile_reportsUnreadable() {
        val mapas = mapasDir()
        val tiff = demTiff(mapas, "basura.tif").also { it.writeText("contenido que no es un TIFF") }
        val result = DemImporter().import(mapas, tiff) as DemImportResult.Failure
        assertEquals(DemImportError.UNREADABLE, result.error)
        assertEquals("basura.tif", result.tiffName)
        assertFalse(DemFiles.isImported(mapas))
    }

    @Test
    fun import_failedRun_keepsPreviousOutputs() {
        val mapas = mapasDir()
        val tiff = demTiff(mapas, "cem.tif")
        writeCoveringTiff(tiff)
        DemImporter().import(mapas, tiff)
        val state = stateDir(mapas, tiff)
        val regionalBefore = DemFiles.regionalFile(state).readBytes()
        val detailBefore = detailFiles(state).size
        val tilesBefore = pngFiles(mapas).size
        tiff.writeText("dañado")

        val result = DemImporter().import(mapas, tiff)

        assertTrue(result is DemImportResult.Failure)
        assertArrayEquals(regionalBefore, DemFiles.regionalFile(state).readBytes())
        assertEquals(detailBefore, detailFiles(state).size)
        assertEquals(tilesBefore, pngFiles(mapas).size)
        assertTrue(DemFiles.isImported(mapas))
    }

    @Test
    fun import_cancelled_leavesNoOutputs() {
        val mapas = mapasDir()
        val tiff = demTiff(mapas, "cem.tif")
        writeCoveringTiff(tiff)
        val result = DemImporter().import(mapas, tiff, isCancelled = { true })
        assertEquals(DemImportResult.Cancelled, result)
        assertFalse(DemFiles.isImported(mapas))
        assertTrue(DemFiles.stateDirs(mapas).isEmpty())
        assertFalse(File(mapas, "elevacion.tmp").exists())
        assertFalse(File(mapas, "curvas.tmp").exists())
    }

    @Test
    fun import_twoAdjacentStates_keepsDataOfBoth() {
        val mapas = mapasDir()
        val width = 900
        val stateA = demTiff(mapas, "01_A_r15m_v4.tif")
        val stateB = demTiff(mapas, "02_B_r15m_v4.tif")
        TestTiff.write(stateA, width, 700, 128, -98.80, 19.25, pixel, valueAt = { _, _ -> 2000 })
        val border = -98.80 + width * pixel
        TestTiff.write(stateB, width, 700, 128, border, 19.25, pixel, valueAt = { _, _ -> 3000 })

        assertTrue(DemImporter().import(mapas, stateA) is DemImportResult.Success)
        assertTrue(DemImporter().import(mapas, stateB) is DemImportResult.Success)

        val zoom = TerrariumTiles.ZOOM
        val tileX = WebMercator.tileX(border, zoom)
        val tileY = WebMercator.tileY(19.20, zoom)
        val tile = TileId(zoom, floor(tileX).toInt(), floor(tileY).toInt())
        val column = ((tileX - floor(tileX)) * TerrariumTiles.TILE_SIZE).toInt()
        val row = ((tileY - floor(tileY)) * TerrariumTiles.TILE_SIZE).toInt()
        assertTrue("La frontera debe quedar dentro de la tesela", column in 8..247)

        val rgb = PngReader.readRgb(
            DemFiles.tileFile(DemFiles.elevationDir(mapas), tile),
            TerrariumTiles.TILE_SIZE,
            TerrariumTiles.TILE_SIZE,
        )
        assertNotNull(rgb)
        fun elevationAt(x: Int): Double? {
            val offset = (row * TerrariumTiles.TILE_SIZE + x) * 3
            return TerrariumTiles.decode(rgb!![offset].toInt() and 0xFF, rgb[offset + 1].toInt() and 0xFF, rgb[offset + 2].toInt() and 0xFF)
        }
        assertEquals(2000.0, elevationAt(column - 4)!!, 0.5)
        assertEquals(3000.0, elevationAt(column + 4)!!, 0.5)
        assertEquals(2, DemFiles.stateDirs(mapas).size)
    }

    @Test
    fun import_sameStateAgain_replacesOnlyItsOwnFolder() {
        val mapas = mapasDir()
        val stateA = demTiff(mapas, "01_A_r15m_v4.tif")
        val stateB = demTiff(mapas, "02_B_r15m_v4.tif")
        TestTiff.write(stateA, 600, 500, 128, -98.78, 19.25, pixel, valueAt = { c, r -> 2400 + c / 2 + r / 3 })
        TestTiff.write(stateB, 600, 500, 128, -98.60, 19.25, pixel, valueAt = { c, r -> 3000 + c / 2 + r / 3 })

        DemImporter().import(mapas, stateA)
        DemImporter().import(mapas, stateB)
        assertEquals(2, DemFiles.stateDirs(mapas).size)
        val bRegional = DemFiles.regionalFile(stateDir(mapas, stateB)).readBytes()
        val stale = File(stateDir(mapas, stateA), "detalle/0/0.geojson").also {
            it.parentFile!!.mkdirs()
            it.writeText("viejo")
        }

        assertTrue(DemImporter().import(mapas, stateA) is DemImportResult.Success)

        assertFalse(stale.exists())
        assertEquals(2, DemFiles.stateDirs(mapas).size)
        assertArrayEquals(bRegional, DemFiles.regionalFile(stateDir(mapas, stateB)).readBytes())
    }

    @Test
    fun import_withNarrowBands_producesSameLevels() {
        val wide = mapasDir("mapas-franja-ancha")
        val narrow = mapasDir("mapas-franja-estrecha")
        val tiffWide = demTiff(wide, "cem.tif")
        val tiffNarrow = demTiff(narrow, "cem.tif")
        writeCoveringTiff(tiffWide)
        writeCoveringTiff(tiffNarrow)

        val a = DemImporter().import(wide, tiffWide) as DemImportResult.Success
        val b = DemImporter(maxBandCells = 1).import(narrow, tiffNarrow) as DemImportResult.Success

        assertEquals(a.minElevation, b.minElevation)
        assertEquals(a.maxElevation, b.maxElevation)
        assertEquals(a.contourLevelCount, b.contourLevelCount)
        assertTrue(b.contourLineCount >= a.contourLineCount)
        assertEquals(a.tileCount, b.tileCount)
        assertEquals(
            elevations(DemFiles.regionalFile(stateDir(wide, tiffWide))).toSet(),
            elevations(DemFiles.regionalFile(stateDir(narrow, tiffNarrow))).toSet(),
        )
    }

    @Test
    fun listTiffs_ignoresOtherFilesAndMatchesCaseInsensitively() {
        val dir = folder.newFolder("dem-prueba")
        File(dir, "notas.txt").writeText("x")
        assertEquals(emptyList<File>(), DemFiles.listTiffs(dir))
        File(dir, "B.TIFF").writeText("x")
        File(dir, "a.TIF").writeText("x")
        assertEquals(listOf("a.TIF", "B.TIFF"), DemFiles.listTiffs(dir).map { it.name })
    }

    @Test
    fun stateContoursDir_removesAccentsAndReplacesUnsafeCharacters() {
        val contours = DemFiles.contoursDir(mapasDir())
        assertEquals("15_Mexico_r15m_v4", DemFiles.stateContoursDir(contours, File("15_México_r15m_v4.tif")).name)
        assertEquals("08_Nandu", DemFiles.stateContoursDir(contours, File("08 Ñandú.tif")).name)
        assertEquals(contours, DemFiles.stateContoursDir(contours, File("x.tif")).parentFile)
    }
}
