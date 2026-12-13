package com.example.ubicsender.dem

import java.io.File
import java.text.Normalizer

/** Rutas de los archivos del DEM dentro de la carpeta `mapas` del directorio externo de la aplicación. */
object DemFiles {

    private const val DEM_DIR = "dem"
    private const val ELEVATION_DIR = "elevacion"
    private const val CONTOURS_DIR = "curvas"
    private const val DETAIL_DIR = "detalle"
    private const val REGIONAL_NAME = "regional.geojson"

    /** Carpeta donde el usuario copia los TIFF del CEM; se crea si no existe. */
    fun demDir(mapasDir: File): File = File(mapasDir, DEM_DIR).also { if (!it.exists()) it.mkdirs() }

    /** Carpeta de las teselas de elevación generadas (`elevacion/{z}/{x}/{y}.png`). */
    fun elevationDir(mapasDir: File): File = File(mapasDir, ELEVATION_DIR)

    /** Carpeta que contiene una subcarpeta de curvas de nivel por estado. */
    fun contoursDir(mapasDir: File): File = File(mapasDir, CONTOURS_DIR)

    /**
     * Carpeta de curvas del estado cuyo TIFF es [tiff] dentro de [contoursDir]: el nombre del TIFF sin
     * extensión, sin acentos y con los caracteres distintos de letras ASCII, dígitos, guion y guion bajo
     * sustituidos por `_`.
     */
    fun stateContoursDir(contoursDir: File, tiff: File): File {
        val withoutAccents = Normalizer.normalize(tiff.nameWithoutExtension, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return File(contoursDir, withoutAccents.replace(Regex("[^A-Za-z0-9_-]"), "_"))
    }

    /** Archivo de curvas regionales (equidistancia de 200 m) de la carpeta [stateDir] de un estado. */
    fun regionalFile(stateDir: File): File = File(stateDir, REGIONAL_NAME)

    /** Archivo de curvas de detalle (equidistancia de 20 m) de la tesela [x], [y] del zoom 13 de un estado. */
    fun detailFile(stateDir: File, x: Int, y: Int): File =
        File(File(File(stateDir, DETAIL_DIR), x.toString()), "$y.geojson")

    /** Carpetas de curvas de los estados importados, en orden alfabético. */
    fun stateDirs(mapasDir: File): List<File> =
        contoursDir(mapasDir).listFiles { file -> file.isDirectory && regionalFile(file).isFile }
            ?.sortedBy { it.name }.orEmpty()

    fun tileFile(elevationDir: File, tile: TileId): File =
        File(File(File(elevationDir, tile.zoom.toString()), tile.x.toString()), "${tile.y}.png")

    /** TIFF presentes en [demDir] (extensión `.tif` o `.tiff`), en orden alfabético. */
    fun listTiffs(demDir: File): List<File> =
        demDir.listFiles { file ->
            file.isFile && (file.extension.equals("tif", ignoreCase = true) || file.extension.equals("tiff", ignoreCase = true))
        }?.sortedBy { it.name.lowercase() }.orEmpty()

    /** Indica si el estado del TIFF [tiff] ya tiene su carpeta de curvas generada (contiene `regional.geojson`). */
    fun isTiffImported(mapasDir: File, tiff: File): Boolean =
        regionalFile(stateContoursDir(contoursDir(mapasDir), tiff)).isFile

    /**
     * Clasifica los TIFF presentes en [demDir] en un par: los disponibles para importar (sin carpeta de curvas)
     * y los ya importados (con carpeta de curvas), cada lista en orden alfabético.
     */
    fun classifyTiffs(mapasDir: File, demDir: File): Pair<List<File>, List<File>> =
        listTiffs(demDir).partition { !isTiffImported(mapasDir, it) }

    /** Indica si existe al menos un estado con curvas y las teselas generadas por la importación. */
    fun isImported(mapasDir: File): Boolean =
        stateDirs(mapasDir).isNotEmpty() && File(elevationDir(mapasDir), TerrariumTiles.ZOOM.toString()).isDirectory
}
