package com.example.ubicsender.elevation

import com.example.ubicsender.dem.TerrariumTiles
import com.example.ubicsender.dem.TileId
import com.example.ubicsender.dem.WebMercator
import kotlin.math.floor

/**
 * Consulta de altitudes a partir de las teselas de elevación Terrarium del zoom 13.
 *
 * La altitud de un punto se obtiene con interpolación bilineal entre los 4 píxeles más cercanos, que
 * pueden pertenecer a teselas contiguas. Si alguno de los 4 píxeles no tiene dato, o su tesela no
 * existe, el punto está fuera del área del DEM y no hay altitud.
 *
 * @param loadTile devuelve los `256 × 256` píxeles de la tesela en formato ARGB (`0xAARRGGBB`), por
 * filas, o `null` si la tesela no existe o no puede leerse.
 */
class ElevationModel(private val loadTile: (TileId) -> IntArray?) {

    // Las teselas ausentes también se almacenan (como null) para no repetir la lectura.
    private val cache = object : LinkedHashMap<TileId, IntArray?>(CACHE_SIZE + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TileId, IntArray?>?): Boolean =
            size > CACHE_SIZE
    }

    /** Altitud en metros de ([longitude], [latitude]), o `null` si el punto está fuera del área del DEM. */
    fun altitudeAt(longitude: Double, latitude: Double): Double? {
        val zoom = TerrariumTiles.ZOOM
        // Coordenada global en píxeles, desplazada medio píxel para que los índices enteros
        // correspondan a los centros de los píxeles.
        val x = WebMercator.tileX(longitude, zoom) * TerrariumTiles.TILE_SIZE - 0.5
        val y = WebMercator.tileY(latitude, zoom) * TerrariumTiles.TILE_SIZE - 0.5
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val v00 = pixelElevation(x0, y0) ?: return null
        val v10 = pixelElevation(x0 + 1, y0) ?: return null
        val v01 = pixelElevation(x0, y0 + 1) ?: return null
        val v11 = pixelElevation(x0 + 1, y0 + 1) ?: return null
        val fx = x - x0
        val fy = y - y0
        val top = v00 + (v10 - v00) * fx
        val bottom = v01 + (v11 - v01) * fx
        return top + (bottom - top) * fy
    }

    private fun pixelElevation(globalX: Int, globalY: Int): Double? {
        val size = TerrariumTiles.TILE_SIZE
        val tile = tile(TileId(TerrariumTiles.ZOOM, Math.floorDiv(globalX, size), Math.floorDiv(globalY, size))) ?: return null
        val argb = tile[Math.floorMod(globalY, size) * size + Math.floorMod(globalX, size)]
        return TerrariumTiles.decode((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
    }

    // La caché se comparte entre hilos.
    @Synchronized
    private fun tile(id: TileId): IntArray? {
        if (cache.containsKey(id)) return cache[id]
        val loaded = loadTile(id)?.takeIf { it.size == TerrariumTiles.TILE_SIZE * TerrariumTiles.TILE_SIZE }
        cache[id] = loaded
        return loaded
    }

    private companion object {
        const val CACHE_SIZE = 16
    }
}
