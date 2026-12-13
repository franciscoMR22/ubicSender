package com.example.ubicsender.dem

import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.floor

enum class DemImportStage { READING, TILES, CONTOURS, FINISHING }

enum class DemImportError {
    /** El TIFF seleccionado no existe en la carpeta del DEM. */
    NO_TIFF,

    /** El archivo no puede leerse como TIFF del CEM 4.0. */
    UNREADABLE,

    /** No se pudieron escribir los archivos generados. */
    WRITE_FAILED,
}

sealed interface DemImportResult {
    /**
     * @property tileCount teselas de elevación generadas o actualizadas.
     * @property contourLineCount curvas de nivel generadas, de detalle y regionales.
     * @property contourLevelCount niveles de altitud distintos.
     * @property minElevation altitud mínima de las curvas, en metros.
     * @property maxElevation altitud máxima de las curvas, en metros.
     */
    data class Success(
        val tiffName: String,
        val tileCount: Int,
        val contourLineCount: Int,
        val contourLevelCount: Int,
        val minElevation: Int,
        val maxElevation: Int,
    ) : DemImportResult

    /**
     * @property tiffName nombre del archivo implicado, si lo hay.
     * @property detail descripción técnica de la falla, si la hay.
     */
    data class Failure(
        val error: DemImportError,
        val tiffName: String? = null,
        val detail: String? = null,
    ) : DemImportResult

    /** La importación se interrumpió antes de terminar; los archivos previos no se modifican. */
    data object Cancelled : DemImportResult
}

/**
 * Importa el DEM de un estado: procesa por franjas el TIFF completo, suma sus teselas de elevación
 * Terrarium del zoom 13 a las ya existentes y genera las curvas de nivel del estado: un archivo regional
 * de 200 m y un archivo de detalle de 20 m por cada tesela del zoom 13.
 *
 * Los archivos se generan en ubicaciones temporales y reemplazan a los anteriores solo cuando la
 * generación completa termina sin error.
 *
 * @param maxBandCells máximo de celdas de una franja de curvas regionales; limita el uso de memoria.
 */
class DemImporter(private val maxBandCells: Int = DEFAULT_MAX_BAND_CELLS) {

    private class ContourStats {
        var lineCount = 0
        val levels: MutableSet<Int> = HashSet()

        fun add(lines: List<ContourLine>) {
            for (line in lines) {
                if (line.size < 2) continue
                lineCount++
                levels.add(line.elevation)
            }
        }
    }

    /**
     * Ejecuta la importación de forma bloqueante.
     *
     * @param mapasDir carpeta `mapas`.
     * @param tiff TIFF del CEM del estado que se importa.
     * @param onProgress recibe la etapa vigente y la fracción global procesada, entre 0 y 1.
     * @param isCancelled se consulta periódicamente; si devuelve `true`, la importación se interrumpe.
     */
    fun import(
        mapasDir: File,
        tiff: File,
        onProgress: (DemImportStage, Float) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): DemImportResult {
        if (!tiff.isFile) return DemImportResult.Failure(DemImportError.NO_TIFF, tiff.name)

        val elevationTemp = File(mapasDir, "elevacion.tmp")
        val contoursTemp = File(mapasDir, "curvas.tmp")
        val stateTemp = DemFiles.stateContoursDir(contoursTemp, tiff)
        try {
            elevationTemp.deleteRecursively()
            contoursTemp.deleteRecursively()

            onProgress(DemImportStage.READING, 0f)
            val dem = try {
                GeoTiffDem.open(tiff)
            } catch (e: DemFormatException) {
                return DemImportResult.Failure(DemImportError.UNREADABLE, tiff.name, e.message)
            } catch (e: IOException) {
                return DemImportResult.Failure(DemImportError.UNREADABLE, tiff.name, e.message)
            } catch (e: RuntimeException) {
                return DemImportResult.Failure(DemImportError.UNREADABLE, tiff.name, e.message)
            }

            val stats = ContourStats()
            val tileCount = try {
                dem.use {
                    val tiles = writeTilesAndDetail(dem, mapasDir, elevationTemp, stateTemp, stats, onProgress, isCancelled)
                    writeRegional(dem, DemFiles.regionalFile(stateTemp), stats, onProgress, isCancelled)
                    tiles
                }
            } catch (e: DemFormatException) {
                return DemImportResult.Failure(DemImportError.UNREADABLE, tiff.name, e.message)
            }

            onProgress(DemImportStage.FINISHING, TILES_END + CONTOURS_WEIGHT)
            checkCancelled(isCancelled)
            replaceOutputs(mapasDir, tiff, elevationTemp, stateTemp)

            onProgress(DemImportStage.FINISHING, 1f)
            return DemImportResult.Success(
                tiffName = tiff.name,
                tileCount = tileCount,
                contourLineCount = stats.lineCount,
                contourLevelCount = stats.levels.size,
                minElevation = stats.levels.minOrNull() ?: 0,
                maxElevation = stats.levels.maxOrNull() ?: 0,
            )
        } catch (_: InterruptedException) {
            return DemImportResult.Cancelled
        } catch (e: IOException) {
            return DemImportResult.Failure(DemImportError.WRITE_FAILED, tiff.name, e.message)
        } finally {
            elevationTemp.deleteRecursively()
            contoursTemp.deleteRecursively()
        }
    }

    /**
     * Recorre las teselas del zoom 13 que intersectan el TIFF, una fila de teselas a la vez. Por cada tesela
     * genera sus curvas de detalle en [stateTemp] y su tesela de elevación en [elevationTemp]. Si la tesela de
     * elevación ya existe en la carpeta de elevación, los píxeles sin dato del TIFF conservan el valor existente.
     *
     * @return cantidad de teselas de elevación escritas.
     */
    private fun writeTilesAndDetail(
        dem: GeoTiffDem,
        mapasDir: File,
        elevationTemp: File,
        stateTemp: File,
        stats: ContourStats,
        onProgress: (DemImportStage, Float) -> Unit,
        isCancelled: () -> Boolean,
    ): Int {
        val elevationDir = DemFiles.elevationDir(mapasDir)
        val zoom = TerrariumTiles.ZOOM
        val lastIndex = (1 shl zoom) - 1
        val bounds = dem.bounds
        val minX = floor(WebMercator.tileX(bounds.west, zoom)).toInt().coerceIn(0, lastIndex)
        val maxX = floor(WebMercator.tileX(bounds.east, zoom)).toInt().coerceIn(0, lastIndex)
        val minY = floor(WebMercator.tileY(bounds.north, zoom)).toInt().coerceIn(0, lastIndex)
        val maxY = floor(WebMercator.tileY(bounds.south, zoom)).toInt().coerceIn(0, lastIndex)

        var written = 0
        for (y in minY..maxY) {
            checkCancelled(isCancelled)
            val latitudeTop = WebMercator.latitude(y.toDouble(), zoom)
            val latitudeBottom = WebMercator.latitude(y + 1.0, zoom)
            val firstRow = (floor((dem.north - latitudeTop) / dem.pixelHeight).toInt() - MARGIN).coerceAtLeast(0)
            val lastRow = (ceil((dem.north - latitudeBottom) / dem.pixelHeight).toInt() + MARGIN)
                .coerceAtMost(dem.height - 1)
            if (firstRow <= lastRow) {
                val grid = readRowsChecked(dem, firstRow, lastRow)
                for (x in minX..maxX) {
                    checkCancelled(isCancelled)
                    val tile = TileId(zoom, x, y)
                    writeDetail(grid, tile, stateTemp, stats, isCancelled)

                    val rgb = TerrariumTiles.render(grid, tile)
                    if (!TerrariumTiles.hasData(rgb)) continue
                    val existing = PngReader.readRgb(
                        DemFiles.tileFile(elevationDir, tile),
                        TerrariumTiles.TILE_SIZE,
                        TerrariumTiles.TILE_SIZE,
                    )
                    if (existing != null) TerrariumTiles.fillMissingFrom(rgb, existing)
                    PngWriter.writeRgb(
                        DemFiles.tileFile(elevationTemp, tile),
                        TerrariumTiles.TILE_SIZE,
                        TerrariumTiles.TILE_SIZE,
                        rgb,
                    )
                    written++
                }
            }
            onProgress(DemImportStage.TILES, READING_WEIGHT + (y - minY + 1f) / (maxY - minY + 1) * TILES_WEIGHT)
        }
        return written
    }

    /**
     * Genera las curvas de detalle (equidistancia de 20 m) de la tesela [tile] a partir de [grid], las recorta
     * al rectángulo de la tesela, las simplifica y las escribe en el archivo de la tesela dentro de [stateTemp].
     * No escribe archivo si la tesela no contiene curvas.
     */
    private fun writeDetail(
        grid: DemGrid,
        tile: TileId,
        stateTemp: File,
        stats: ContourStats,
        isCancelled: () -> Boolean,
    ) {
        val west = WebMercator.longitude(tile.x.toDouble(), tile.zoom)
        val east = WebMercator.longitude(tile.x + 1.0, tile.zoom)
        val north = WebMercator.latitude(tile.y.toDouble(), tile.zoom)
        val south = WebMercator.latitude(tile.y + 1.0, tile.zoom)
        val firstColumn = (floor((west - grid.west) / grid.pixelWidth).toInt() - MARGIN).coerceAtLeast(0)
        val lastColumn = (ceil((east - grid.west) / grid.pixelWidth).toInt() + MARGIN).coerceAtMost(grid.width - 1)
        if (firstColumn > lastColumn) return

        val raw = ContourGenerator.generate(
            grid = grid.subGrid(firstColumn, lastColumn),
            interval = ContourGenerator.DEFAULT_INTERVAL,
            isCancelled = isCancelled,
        )
        val pieces = ArrayList<ContourLine>()
        for (line in raw) {
            for (part in LineClipper.clip(line, west, south, east, north)) {
                pieces.add(LineSimplifier.simplify(part, DETAIL_TOLERANCE_DEGREES))
            }
        }
        if (pieces.none { it.size >= 2 }) return
        ContourGeoJson.write(DemFiles.detailFile(stateTemp, tile.x, tile.y), pieces)
        stats.add(pieces)
    }

    /**
     * Genera las curvas regionales (equidistancia de 200 m) por franjas de filas y las escribe una a una en
     * [file]. Las franjas consecutivas comparten una fila de nodos, de modo que cada celda pertenece a una sola
     * franja y las curvas se interrumpen en el borde entre franjas con vértices coincidentes.
     */
    private fun writeRegional(
        dem: GeoTiffDem,
        file: File,
        stats: ContourStats,
        onProgress: (DemImportStage, Float) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        val bandRows = (maxBandCells / dem.width).coerceIn(MIN_BAND_ROWS, MAX_BAND_ROWS)
        ContourGeoJson.Writer(file).use { writer ->
            var firstRow = 0
            while (firstRow < dem.height - 1) {
                checkCancelled(isCancelled)
                val lastRow = minOf(firstRow + bandRows, dem.height - 1)
                val grid = readRowsChecked(dem, firstRow, lastRow)
                val lines = ContourGenerator.generate(grid = grid, interval = REGIONAL_INTERVAL, isCancelled = isCancelled)
                    .map { LineSimplifier.simplify(it, REGIONAL_TOLERANCE_DEGREES) }
                writer.append(lines)
                stats.add(lines)
                firstRow = lastRow
                onProgress(
                    DemImportStage.CONTOURS,
                    TILES_END + firstRow.toFloat() / (dem.height - 1) * CONTOURS_WEIGHT,
                )
            }
        }
    }

    /** Lee las filas indicadas y convierte las fallas de lectura en [DemFormatException]. */
    private fun readRowsChecked(dem: GeoTiffDem, firstRow: Int, lastRow: Int): DemGrid = try {
        dem.readRows(firstRow, lastRow)
    } catch (e: IOException) {
        throw DemFormatException(e.message ?: "No se pudo leer el TIFF.")
    } catch (e: RuntimeException) {
        throw DemFormatException(e.message ?: "Estructura del TIFF incoherente.")
    }

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled()) throw InterruptedException("Importación cancelada.")
    }

    /**
     * Mueve las teselas nuevas a la carpeta de elevación, sobrescribiendo las del mismo `z/x/y`, y reemplaza
     * por completo la carpeta de curvas del estado. Las teselas y las curvas de otros estados no se modifican.
     */
    private fun replaceOutputs(mapasDir: File, tiff: File, elevationTemp: File, stateTemp: File) {
        val elevation = DemFiles.elevationDir(mapasDir)
        for (source in elevationTemp.walkTopDown().filter { it.isFile }) {
            val target = File(elevation, source.relativeTo(elevationTemp).path)
            target.parentFile?.mkdirs()
            if (target.exists() && !target.delete()) throw IOException("No se pudo reemplazar la tesela ${target.name}.")
            if (!source.renameTo(target)) throw IOException("No se pudo mover la tesela ${source.name} a su carpeta.")
        }

        val contoursDir = DemFiles.contoursDir(mapasDir)
        contoursDir.mkdirs()
        val target = DemFiles.stateContoursDir(contoursDir, tiff)
        if (target.exists() && !target.deleteRecursively()) throw IOException("No se pudo reemplazar la carpeta de curvas del estado.")
        if (!stateTemp.renameTo(target)) throw IOException("No se pudo mover las curvas del estado a su carpeta.")
    }

    companion object {
        /** Celdas máximas por franja de curvas regionales: acota la memoria de los segmentos de cada franja. */
        const val DEFAULT_MAX_BAND_CELLS = 4_000_000

        /** Equidistancia de las curvas regionales, en metros. */
        const val REGIONAL_INTERVAL = 200

        /** Tolerancia de la simplificación de las curvas regionales: 0.0015° equivalen a unos 165 m. */
        const val REGIONAL_TOLERANCE_DEGREES = 0.0015

        /** Tolerancia de la simplificación de las curvas de detalle: 0.00004° equivalen a unos 4 m. */
        const val DETAIL_TOLERANCE_DEGREES = 0.00004

        private const val MIN_BAND_ROWS = 32
        private const val MAX_BAND_ROWS = 512

        /** Píxeles adicionales leídos alrededor de cada tesela, para la interpolación y para las curvas del borde. */
        private const val MARGIN = 2

        private const val READING_WEIGHT = 0.02f
        private const val TILES_WEIGHT = 0.63f
        private const val CONTOURS_WEIGHT = 0.30f
        private const val TILES_END = READING_WEIGHT + TILES_WEIGHT
    }
}
