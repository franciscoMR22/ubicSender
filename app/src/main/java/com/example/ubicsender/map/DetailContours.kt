package com.example.ubicsender.map

import com.example.ubicsender.dem.ContourGeoJson
import com.example.ubicsender.dem.DemFiles
import com.example.ubicsender.dem.TerrariumTiles
import com.example.ubicsender.dem.WebMercator
import java.io.File
import kotlin.math.floor

/** Rango rectangular de teselas del zoom 13, con límites incluidos. */
data class TileRange(val minX: Int, val maxX: Int, val minY: Int, val maxY: Int) {
    val count: Long get() = (maxX - minX + 1).toLong() * (maxY - minY + 1)
}

object DetailContours {

    /** Máximo de teselas que se cargan a la vez; evita cargar zonas demasiado extensas. */
    const val MAX_TILES = 400L

    /** Teselas de zoom 13 adicionales que se cargan alrededor de la zona visible, en cada lado. */
    const val MARGIN_TILES = 1

    /** Teselas del zoom 13 que intersectan la zona geográfica, ampliadas en [margin] teselas por lado. */
    fun range(west: Double, south: Double, east: Double, north: Double, margin: Int = MARGIN_TILES): TileRange {
        val zoom = TerrariumTiles.ZOOM
        val lastIndex = (1 shl zoom) - 1
        return TileRange(
            minX = (floor(WebMercator.tileX(west, zoom)).toInt() - margin).coerceIn(0, lastIndex),
            maxX = (floor(WebMercator.tileX(east, zoom)).toInt() + margin).coerceIn(0, lastIndex),
            minY = (floor(WebMercator.tileY(north, zoom)).toInt() - margin).coerceIn(0, lastIndex),
            maxY = (floor(WebMercator.tileY(south, zoom)).toInt() + margin).coerceIn(0, lastIndex),
        )
    }

    /** Solo se devuelven los archivos de teselas que existen en disco. */
    fun files(stateDirs: List<File>, range: TileRange): List<File> {
        val files = ArrayList<File>()
        for (stateDir in stateDirs) {
            for (x in range.minX..range.maxX) {
                for (y in range.minY..range.maxY) {
                    val file = DemFiles.detailFile(stateDir, x, y)
                    if (file.isFile) files.add(file)
                }
            }
        }
        return files
    }

    /**
     * Contenido GeoJSON con las curvas de detalle de las teselas de [range] de todos los estados, o la colección
     * vacía si [range] excede [MAX_TILES].
     */
    fun load(stateDirs: List<File>, range: TileRange): String {
        if (range.count > MAX_TILES) return ContourLayer.EMPTY_COLLECTION
        return ContourGeoJson.merge(files(stateDirs, range))
    }
}
