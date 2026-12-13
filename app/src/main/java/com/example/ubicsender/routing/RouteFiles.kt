package com.example.ubicsender.routing

import java.io.File

/** Rutas de los archivos del motor de rutas dentro de `getExternalFilesDir/mapas/valhalla`. */
object RouteFiles {

    const val TAR_NAME = "valhalla_tiles.tar"

    private const val VALHALLA_DIR = "valhalla"
    private const val SKADI_DIR = "skadi"

    /** Extensión de las teselas de elevación que genera `valhalla_build_elevation`. */
    private const val ELEVATION_SUFFIX = ".hgt.gz"

    data class Missing(val tar: Boolean, val elevation: Boolean) {
        val any: Boolean get() = tar || elevation
    }

    fun valhallaDir(mapasDir: File): File = File(mapasDir, VALHALLA_DIR)

    fun tarFile(mapasDir: File): File = File(valhallaDir(mapasDir), TAR_NAME)

    fun skadiDir(mapasDir: File): File = File(valhallaDir(mapasDir), SKADI_DIR)

    fun missing(mapasDir: File): Missing = Missing(
        tar = !tarFile(mapasDir).isFile,
        elevation = !elevationAvailable(mapasDir),
    )

    /** Busca de forma recursiva al menos una tesela de elevación en `skadi`. */
    private fun elevationAvailable(mapasDir: File): Boolean =
        skadiDir(mapasDir).walkTopDown().any { it.isFile && it.name.endsWith(ELEVATION_SUFFIX) }
}
