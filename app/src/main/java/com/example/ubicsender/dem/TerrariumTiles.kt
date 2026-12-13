package com.example.ubicsender.dem

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/** Identificador de una tesela en el esquema z/x/y de Web Mercator (EPSG:3857). */
data class TileId(val zoom: Int, val x: Int, val y: Int)

/** Conversiones entre coordenadas geográficas y teselas de Web Mercator. */
object WebMercator {

    /** Posición horizontal fraccionaria de [longitude] en la malla de teselas del zoom [zoom]. */
    fun tileX(longitude: Double, zoom: Int): Double = (longitude + 180.0) / 360.0 * (1 shl zoom)

    /** Posición vertical fraccionaria de [latitude] en la malla de teselas del zoom [zoom]. */
    fun tileY(latitude: Double, zoom: Int): Double {
        val radians = Math.toRadians(latitude)
        return (1.0 - ln(tan(radians) + 1.0 / kotlin.math.cos(radians)) / PI) / 2.0 * (1 shl zoom)
    }

    /** Longitud de la posición horizontal fraccionaria [x] de la malla del zoom [zoom]. */
    fun longitude(x: Double, zoom: Int): Double = x / (1 shl zoom) * 360.0 - 180.0

    /** Latitud de la posición vertical fraccionaria [y] de la malla del zoom [zoom]. */
    fun latitude(y: Double, zoom: Int): Double =
        Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y / (1 shl zoom)))))
}

/**
 * Teselas de elevación con codificación Terrarium: PNG RGB de 256 × 256 píxeles en Web Mercator.
 * Altitud = (rojo × 256 + verde + azul / 256) − 32768. El valor −32768 (rojo, verde y azul en 0)
 * indica que el píxel no tiene dato.
 */
object TerrariumTiles {

    const val ZOOM = 13
    const val TILE_SIZE = 256

    private const val OFFSET = 32768.0
    private const val MAX_ENCODED = 65535.0 + 255.0 / 256.0

    /** Teselas del zoom [ZOOM] que intersectan [bbox]. */
    fun tilesCovering(bbox: DemBbox): List<TileId> {
        val minX = floor(WebMercator.tileX(bbox.west, ZOOM)).toInt()
        val maxX = floor(WebMercator.tileX(bbox.east, ZOOM)).toInt()
        val minY = floor(WebMercator.tileY(bbox.north, ZOOM)).toInt()
        val maxY = floor(WebMercator.tileY(bbox.south, ZOOM)).toInt()
        return buildList {
            for (x in minX..maxX) for (y in minY..maxY) add(TileId(ZOOM, x, y))
        }
    }

    /**
     * Genera los píxeles RGB de la tesela [tile] muestreando [grid] con interpolación bilineal en el
     * centro de cada píxel. Los píxeles fuera de la ventana o sin dato se codifican como sin dato.
     *
     * @return `TILE_SIZE × TILE_SIZE × 3` bytes por filas, de norte a sur.
     */
    fun render(grid: DemGrid, tile: TileId): ByteArray {
        val rgb = ByteArray(TILE_SIZE * TILE_SIZE * 3)
        for (py in 0 until TILE_SIZE) {
            val latitude = WebMercator.latitude(tile.y + (py + 0.5) / TILE_SIZE, tile.zoom)
            for (px in 0 until TILE_SIZE) {
                val longitude = WebMercator.longitude(tile.x + (px + 0.5) / TILE_SIZE, tile.zoom)
                encodeInto(rgb, (py * TILE_SIZE + px) * 3, grid.sampleBilinear(longitude, latitude))
            }
        }
        return rgb
    }

    fun hasData(rgb: ByteArray): Boolean {
        for (offset in rgb.indices step 3) {
            if (rgb[offset].toInt() != 0 || rgb[offset + 1].toInt() != 0 || rgb[offset + 2].toInt() != 0) return true
        }
        return false
    }

    /**
     * Completa [rgb] con los píxeles de [existing] en las posiciones donde [rgb] no tiene dato. Los píxeles de
     * [rgb] con dato se conservan.
     */
    fun fillMissingFrom(rgb: ByteArray, existing: ByteArray) {
        require(rgb.size == existing.size) { "Las teselas tienen tamaños distintos." }
        for (offset in rgb.indices step 3) {
            if (rgb[offset].toInt() == 0 && rgb[offset + 1].toInt() == 0 && rgb[offset + 2].toInt() == 0) {
                rgb[offset] = existing[offset]
                rgb[offset + 1] = existing[offset + 1]
                rgb[offset + 2] = existing[offset + 2]
            }
        }
    }

    /** Escribe en [rgb], desde [offset], la codificación Terrarium de [elevation]; `null` se codifica como sin dato. */
    fun encodeInto(rgb: ByteArray, offset: Int, elevation: Double?) {
        // El mínimo de 1/256 evita que una altitud válida produzca el código de sin dato (0, 0, 0).
        val encoded = if (elevation == null) 0.0 else (elevation + OFFSET).coerceIn(1.0 / 256.0, MAX_ENCODED)
        val whole = floor(encoded)
        val red = (whole / 256.0).toInt()
        val green = (whole % 256.0).toInt()
        val blue = ((encoded - whole) * 256.0).toInt().coerceIn(0, 255)
        rgb[offset] = red.toByte()
        rgb[offset + 1] = green.toByte()
        rgb[offset + 2] = blue.toByte()
    }

    /** Altitud codificada en los componentes [red], [green] y [blue], o `null` si el píxel no tiene dato. */
    fun decode(red: Int, green: Int, blue: Int): Double? {
        if (red == 0 && green == 0 && blue == 0) return null
        return red * 256.0 + green + blue / 256.0 - OFFSET
    }
}
