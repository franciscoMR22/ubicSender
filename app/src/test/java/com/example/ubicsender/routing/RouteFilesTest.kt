package com.example.ubicsender.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RouteFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun createTar(mapas: File) {
        RouteFiles.valhallaDir(mapas).mkdirs()
        RouteFiles.tarFile(mapas).writeText("x")
    }

    private fun createElevation(mapas: File, name: String = "N19W099.hgt.gz") {
        val dir = File(RouteFiles.skadiDir(mapas), "N19")
        dir.mkdirs()
        File(dir, name).writeText("x")
    }

    @Test
    fun paths_areInsideTheValhallaFolderOfTheMapsDirectory() {
        val mapas = temp.newFolder("mapas")

        assertEquals(File(mapas, "valhalla"), RouteFiles.valhallaDir(mapas))
        assertEquals(File(mapas, "valhalla/valhalla_tiles.tar"), RouteFiles.tarFile(mapas))
        assertEquals(File(mapas, "valhalla/skadi"), RouteFiles.skadiDir(mapas))
    }

    @Test
    fun missing_reportsBothWhenNothingIsPresent() {
        val missing = RouteFiles.missing(temp.newFolder("mapas"))

        assertTrue(missing.tar)
        assertTrue(missing.elevation)
        assertTrue(missing.any)
    }

    @Test
    fun missing_reportsOnlyTheElevationWhenTheTarIsPresent() {
        val mapas = temp.newFolder("mapas")
        createTar(mapas)

        val missing = RouteFiles.missing(mapas)

        assertFalse(missing.tar)
        assertTrue(missing.elevation)
    }

    @Test
    fun missing_reportsOnlyTheTarWhenTheElevationIsPresent() {
        val mapas = temp.newFolder("mapas")
        createElevation(mapas)

        val missing = RouteFiles.missing(mapas)

        assertTrue(missing.tar)
        assertFalse(missing.elevation)
    }

    @Test
    fun missing_isEmptyWhenBothArePresent() {
        val mapas = temp.newFolder("mapas")
        createTar(mapas)
        createElevation(mapas)

        assertFalse(RouteFiles.missing(mapas).any)
    }

    @Test
    fun missing_ignoresFilesThatAreNotElevationTiles() {
        val mapas = temp.newFolder("mapas")
        createTar(mapas)
        createElevation(mapas, name = "notas.txt")

        assertTrue(RouteFiles.missing(mapas).elevation)
    }
}
