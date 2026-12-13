package com.example.ubicsender.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import kotlin.system.measureTimeMillis

/**
 * Pruebas contra el TIFF real del CEM 4.0 del Estado de México. Se omiten si la variable de entorno
 * `UBIC_DEM_TIF` no apunta a un archivo existente.
 */
class RealCemTiffTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun realTiff(): File {
        val path = System.getenv("UBIC_DEM_TIF")
        assumeTrue("Sin UBIC_DEM_TIF; prueba omitida", path != null && File(path).isFile)
        return File(path!!)
    }

    @Test
    fun readWindow_ofMapBbox_hasExpectedSizeAndPlausibleElevations() {
        val tiff = realTiff()
        var grid: DemGrid
        val millis = measureTimeMillis {
            grid = GeoTiffDem.open(tiff).use { dem ->
                assertEquals(15203, dem.width)
                assertEquals(14468, dem.height)
                dem.readWindow(DemBbox.MAP)
            }
        }
        println("Lectura de la ventana: ${grid.width} x ${grid.height} píxeles en $millis ms")

        assertTrue(grid.width in 1150..1156)
        assertTrue(grid.height in 646..652)

        var noData = 0
        var min = Int.MAX_VALUE
        var max = Int.MIN_VALUE
        for (r in 0 until grid.height) for (c in 0 until grid.width) {
            val v = grid.value(c, r)
            if (v == null) noData++ else { min = minOf(min, v); max = maxOf(max, v) }
        }
        println("Altitudes de la ventana: mínimo $min m, máximo $max m, sin dato $noData")
        assertEquals("El TIFF cubre completo el bbox", 0, noData)
        assertTrue("Cumbre del Iztaccíhuatl cercana a 5200 m, máximo $max", max in 5100..5300)
        assertTrue(min in 2000..3500)

        // Punto de OSM «Pecho Iztaccíhuatl (Cumbre)»: ele 5230.
        val summit = grid.sampleBilinear(-98.6406398, 19.1762506)!!
        println("Altitud interpolada en la cumbre (OSM 5230 m): $summit")
        assertTrue(summit in 5100.0..5300.0)
    }

    @Test
    fun import_realTiff_generatesOutputs() {
        val tiff = realTiff()
        val mapas = folder.newFolder("mapas")
        val copy = File(DemFiles.demDir(mapas), tiff.name)
        Files.copy(tiff.toPath(), copy.toPath())

        lateinit var result: DemImportResult
        val millis = measureTimeMillis { result = DemImporter().import(mapas, copy) }
        println("Importación completa en $millis ms: $result")
        assertTrue(result.toString(), result is DemImportResult.Success)

        val tilesBytes = DemFiles.elevationDir(mapas).walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val state = DemFiles.stateContoursDir(DemFiles.contoursDir(mapas), copy)
        val detail = File(state, "detalle").walkTopDown().filter { it.isFile }.toList()
        println(
            "Teselas: $tilesBytes bytes; curvas regionales: ${DemFiles.regionalFile(state).length()} bytes; " +
                "curvas de detalle: ${detail.size} archivos, ${detail.sumOf { it.length() }} bytes",
        )
        assertTrue(DemFiles.isImported(mapas))
    }
}
