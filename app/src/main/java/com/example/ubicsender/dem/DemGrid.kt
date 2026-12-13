package com.example.ubicsender.dem

import kotlin.math.floor

/** Rectángulo geográfico en grados decimales. */
data class DemBbox(
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
) {
    companion object {
        /** Zona de Dos Aguas y el macizo del Iztaccíhuatl, usada como área de referencia en las pruebas. */
        val MAP = DemBbox(west = -98.76, south = 19.14, east = -98.60, north = 19.23)
    }
}

/**
 * Ventana de altitudes del DEM en una malla regular de coordenadas geográficas.
 *
 * Cada valor corresponde al centro de su píxel. La columna 0 comienza en [west] y la fila 0 en [north].
 *
 * @property values altitudes en metros por fila, de norte a sur; [noData] marca los píxeles sin dato.
 */
class DemGrid(
    val width: Int,
    val height: Int,
    val west: Double,
    val north: Double,
    val pixelWidth: Double,
    val pixelHeight: Double,
    private val values: ShortArray,
    val noData: Short,
) {
    init {
        require(values.size == width * height) { "El tamaño de los valores no coincide con la malla." }
    }

    /** Altitud del píxel ([column], [row]) o `null` si está fuera de la malla o no tiene dato. */
    fun value(column: Int, row: Int): Int? {
        if (column < 0 || column >= width || row < 0 || row >= height) return null
        val raw = values[row * width + column]
        return if (raw == noData) null else raw.toInt()
    }

    /**
     * Copia de las columnas [firstColumn] a [lastColumn] y las filas [firstRow] a [lastRow], todas incluidas,
     * como una malla nueva con la misma resolución.
     */
    fun subGrid(firstColumn: Int, lastColumn: Int, firstRow: Int = 0, lastRow: Int = height - 1): DemGrid {
        require(firstColumn in 0..lastColumn && lastColumn < width) { "El rango de columnas no está contenido en la malla." }
        require(firstRow in 0..lastRow && lastRow < height) { "El rango de filas no está contenido en la malla." }
        val subWidth = lastColumn - firstColumn + 1
        val subHeight = lastRow - firstRow + 1
        val copy = ShortArray(subWidth * subHeight)
        for (row in 0 until subHeight) {
            System.arraycopy(values, (firstRow + row) * width + firstColumn, copy, row * subWidth, subWidth)
        }
        return DemGrid(
            width = subWidth,
            height = subHeight,
            west = west + firstColumn * pixelWidth,
            north = north - firstRow * pixelHeight,
            pixelWidth = pixelWidth,
            pixelHeight = pixelHeight,
            values = copy,
            noData = noData,
        )
    }

    /** Longitud del centro de la columna [column], con posición fraccionaria. */
    fun longitudeAt(column: Double): Double = west + (column + 0.5) * pixelWidth

    /** Latitud del centro de la fila [row], con posición fraccionaria. */
    fun latitudeAt(row: Double): Double = north - (row + 0.5) * pixelHeight

    /**
     * Altitud interpolada bilinealmente entre los 4 píxeles más cercanos a ([longitude], [latitude]).
     * Devuelve `null` si el punto queda fuera de la ventana o si alguno de los 4 píxeles no tiene dato.
     */
    fun sampleBilinear(longitude: Double, latitude: Double): Double? {
        val x = (longitude - west) / pixelWidth - 0.5
        val y = (north - latitude) / pixelHeight - 0.5
        val column = floor(x).toInt()
        val row = floor(y).toInt()
        val v00 = value(column, row) ?: return null
        val v10 = value(column + 1, row) ?: return null
        val v01 = value(column, row + 1) ?: return null
        val v11 = value(column + 1, row + 1) ?: return null
        val fx = x - column
        val fy = y - row
        val top = v00 + (v10 - v00) * fx
        val bottom = v01 + (v11 - v01) * fx
        return top + (bottom - top) * fy
    }
}
