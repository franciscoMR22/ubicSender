package com.example.ubicsender.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MapFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun createGlyphs(mapas: File, fontstacks: List<String>) {
        fontstacks.forEach { fontstack ->
            val dir = File(MapFiles.glyphsDir(mapas), fontstack)
            dir.mkdirs()
            File(dir, "0-255.pbf").writeText("x")
        }
    }

    private fun createSprites(mapas: File, json: Boolean, png: Boolean) {
        val dir = MapFiles.spritesDir(mapas)
        dir.mkdirs()
        if (json) File(dir, "${MapFiles.SPRITE_NAME}.json").writeText("{}")
        if (png) File(dir, "${MapFiles.SPRITE_NAME}.png").writeText("x")
    }

    @Test
    fun glyphsAvailable_isFalseWhenFolderIsMissing() {
        assertFalse(MapFiles.glyphsAvailable(temp.newFolder("mapas")))
    }

    @Test
    fun glyphsAvailable_isFalseWhenAFontstackIsMissing() {
        val mapas = temp.newFolder("mapas")
        createGlyphs(mapas, MapFiles.REQUIRED_FONTSTACKS.dropLast(1))

        assertFalse(MapFiles.glyphsAvailable(mapas))
    }

    @Test
    fun glyphsAvailable_isTrueWhenAllFontstacksArePresent() {
        val mapas = temp.newFolder("mapas")
        createGlyphs(mapas, MapFiles.REQUIRED_FONTSTACKS)

        assertTrue(MapFiles.glyphsAvailable(mapas))
    }

    @Test
    fun spritesAvailable_isFalseWhenFolderIsMissing() {
        assertFalse(MapFiles.spritesAvailable(temp.newFolder("mapas")))
    }

    @Test
    fun spritesAvailable_isFalseWhenOnlyOneFileIsPresent() {
        val onlyJson = temp.newFolder("mapas1")
        createSprites(onlyJson, json = true, png = false)
        val onlyPng = temp.newFolder("mapas2")
        createSprites(onlyPng, json = false, png = true)

        assertFalse(MapFiles.spritesAvailable(onlyJson))
        assertFalse(MapFiles.spritesAvailable(onlyPng))
    }

    @Test
    fun spritesAvailable_isTrueWhenJsonAndPngArePresent() {
        val mapas = temp.newFolder("mapas")
        createSprites(mapas, json = true, png = true)

        assertTrue(MapFiles.spritesAvailable(mapas))
    }
}
