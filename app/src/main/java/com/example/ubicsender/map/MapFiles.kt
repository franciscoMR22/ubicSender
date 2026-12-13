package com.example.ubicsender.map

import android.content.Context
import java.io.File

/** Rutas de los archivos de mapa, ubicados en la subcarpeta `mapas` de `getExternalFilesDir`. */
object MapFiles {

    const val PMTILES_NAME = "mexico.pmtiles"

    /** Nombre base de los sprites que referencia `style.json` (archivos `light.json` y `light.png`). */
    const val SPRITE_NAME = "light"

    /** Tipografías (glyphs) que usa el estilo; cada una es una carpeta dentro de `mapas/glyphs`. */
    val REQUIRED_FONTSTACKS: List<String> = listOf("Noto Sans Regular", "Noto Sans Medium", "Noto Sans Italic")

    /** Archivo de glyphs que debe existir dentro de cada tipografía requerida. */
    private const val GLYPH_PROBE_FILE = "0-255.pbf"

    private const val MAPAS_DIR = "mapas"
    private const val GLYPHS_DIR = "glyphs"
    private const val SPRITES_DIR = "sprites"

    /** Crea la carpeta si no existe. Devuelve `null` si no hay almacenamiento externo disponible. */
    fun mapasDir(context: Context): File? {
        val base = context.getExternalFilesDir(null) ?: return null
        val dir = File(base, MAPAS_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun pmtilesFile(mapasDir: File): File = File(mapasDir, PMTILES_NAME)

    fun glyphsDir(mapasDir: File): File = File(mapasDir, GLYPHS_DIR)

    fun spritesDir(mapasDir: File): File = File(mapasDir, SPRITES_DIR)

    fun glyphsAvailable(mapasDir: File): Boolean {
        val glyphs = glyphsDir(mapasDir)
        return REQUIRED_FONTSTACKS.all { fontstack -> File(File(glyphs, fontstack), GLYPH_PROBE_FILE).isFile }
    }

    fun spritesAvailable(mapasDir: File): Boolean {
        val sprites = spritesDir(mapasDir)
        return File(sprites, "$SPRITE_NAME.json").isFile && File(sprites, "$SPRITE_NAME.png").isFile
    }
}
