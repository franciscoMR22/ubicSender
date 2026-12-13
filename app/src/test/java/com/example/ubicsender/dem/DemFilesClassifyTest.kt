package com.example.ubicsender.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DemFilesClassifyTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun createTiff(demDir: File, name: String): File =
        File(demDir, name).also { it.writeBytes(byteArrayOf(0)) }

    private fun createImportedState(mapasDir: File, tiff: File) {
        val stateDir = DemFiles.stateContoursDir(DemFiles.contoursDir(mapasDir), tiff)
        stateDir.mkdirs()
        DemFiles.regionalFile(stateDir).writeText("{}")
    }

    @Test
    fun classifyTiffs_separatesImportedFromAvailable() {
        val mapasDir = temp.newFolder("mapas")
        val demDir = DemFiles.demDir(mapasDir)
        val imported = createTiff(demDir, "15_México_r15m_v4.tif")
        createTiff(demDir, "09_Ciudad_de_México_r15m_v4.tif")
        createImportedState(mapasDir, imported)

        val (available, importedList) = DemFiles.classifyTiffs(mapasDir, demDir)

        assertEquals(listOf("09_Ciudad_de_México_r15m_v4.tif"), available.map { it.name })
        assertEquals(listOf("15_México_r15m_v4.tif"), importedList.map { it.name })
    }

    @Test
    fun classifyTiffs_withoutCurvesFolderEveryTiffIsAvailable() {
        val mapasDir = temp.newFolder("mapas")
        val demDir = DemFiles.demDir(mapasDir)
        createTiff(demDir, "a.tif")
        createTiff(demDir, "b.tiff")

        val (available, importedList) = DemFiles.classifyTiffs(mapasDir, demDir)

        assertEquals(listOf("a.tif", "b.tiff"), available.map { it.name })
        assertTrue(importedList.isEmpty())
    }

    @Test
    fun isTiffImported_requiresRegionalFile() {
        val mapasDir = temp.newFolder("mapas")
        val demDir = DemFiles.demDir(mapasDir)
        val tiff = createTiff(demDir, "estado.tif")
        DemFiles.stateContoursDir(DemFiles.contoursDir(mapasDir), tiff).mkdirs()

        assertFalse(DemFiles.isTiffImported(mapasDir, tiff))

        createImportedState(mapasDir, tiff)

        assertTrue(DemFiles.isTiffImported(mapasDir, tiff))
    }
}
