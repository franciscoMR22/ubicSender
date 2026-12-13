package com.example.ubicsender.map

import android.content.Context
import java.io.File

object MapStyle {

    private const val ASSET_NAME = "style.json"

    const val MARKER_PMTILES_FILE = "\${PMTILES_FILE}"
    const val MARKER_GLYPHS_DIR = "\${GLYPHS_DIR}"
    const val MARKER_SPRITES_DIR = "\${SPRITES_DIR}"

    fun load(context: Context, mapasDir: File): String {
        val template = context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return substitute(
            template = template,
            pmtilesFile = MapFiles.pmtilesFile(mapasDir).absolutePath,
            glyphsDir = MapFiles.glyphsDir(mapasDir).absolutePath,
            spritesDir = MapFiles.spritesDir(mapasDir).absolutePath,
        )
    }

    /**
     * Sustituye los marcadores de la plantilla por rutas absolutas. Las rutas se escapan para
     * quedar como contenido válido de una cadena JSON.
     */
    fun substitute(
        template: String,
        pmtilesFile: String,
        glyphsDir: String,
        spritesDir: String,
    ): String = template
        .replace(MARKER_PMTILES_FILE, escapeJson(pmtilesFile))
        .replace(MARKER_GLYPHS_DIR, escapeJson(glyphsDir))
        .replace(MARKER_SPRITES_DIR, escapeJson(spritesDir))

    private fun escapeJson(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
}
