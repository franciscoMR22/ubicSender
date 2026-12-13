package com.example.ubicsender.dem

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.floor

/** El TIFF no cubre por completo la ventana solicitada. */
class DemOutsideCoverageException(message: String) : Exception(message)

/**
 * Lector de ventanas de un GeoTIFF del CEM: TIFF clásico en teselas, enteros de 16 bits con signo,
 * compresión LZW sin predictor, una muestra por píxel y coordenadas geográficas.
 *
 * Solo lee del archivo las teselas que intersectan la ventana pedida; no carga el archivo completo.
 */
class GeoTiffDem private constructor(
    private val file: RandomAccessFile,
    private val byteOrder: ByteOrder,
    val width: Int,
    val height: Int,
    private val tileWidth: Int,
    private val tileHeight: Int,
    private val tileOffsets: LongArray,
    private val tileByteCounts: LongArray,
    val west: Double,
    val north: Double,
    val pixelWidth: Double,
    val pixelHeight: Double,
    val noData: Short,
) : Closeable {

    /**
     * Lee la ventana de píxeles que intersectan [bbox] y la devuelve como [DemGrid].
     *
     * @throws DemOutsideCoverageException si la ventana no está contenida en el ráster.
     * @throws DemFormatException si alguna tesela no puede decodificarse.
     * @throws IOException si falla la lectura del archivo.
     */
    fun readWindow(bbox: DemBbox, onProgress: (Float) -> Unit = {}): DemGrid {
        // La tolerancia evita que el error de redondeo agregue un píxel cuando el borde coincide con una línea de la malla.
        val firstColumn = floor((bbox.west - west) / pixelWidth + EDGE_TOLERANCE).toInt()
        val lastColumn = ceil((bbox.east - west) / pixelWidth - EDGE_TOLERANCE).toInt() - 1
        val firstRow = floor((north - bbox.north) / pixelHeight + EDGE_TOLERANCE).toInt()
        val lastRow = ceil((north - bbox.south) / pixelHeight - EDGE_TOLERANCE).toInt() - 1
        if (firstColumn < 0 || firstRow < 0 || lastColumn >= width || lastRow >= height) {
            throw DemOutsideCoverageException("El TIFF no cubre la ventana solicitada.")
        }

        return readRegion(firstColumn, lastColumn, firstRow, lastRow, onProgress)
    }

    /**
     * Lee las filas [firstRow] a [lastRow], ambas incluidas, en todo el ancho del ráster y las devuelve
     * como [DemGrid].
     *
     * @throws IllegalArgumentException si el rango de filas no está contenido en el ráster.
     * @throws DemFormatException si alguna tesela no puede decodificarse.
     * @throws IOException si falla la lectura del archivo.
     */
    fun readRows(firstRow: Int, lastRow: Int, onProgress: (Float) -> Unit = {}): DemGrid {
        require(firstRow in 0..lastRow && lastRow < height) { "El rango de filas no está contenido en el TIFF." }
        return readRegion(0, width - 1, firstRow, lastRow, onProgress)
    }

    val bounds: DemBbox
        get() = DemBbox(
            west = west,
            south = north - height * pixelHeight,
            east = west + width * pixelWidth,
            north = north,
        )

    private fun readRegion(
        firstColumn: Int,
        lastColumn: Int,
        firstRow: Int,
        lastRow: Int,
        onProgress: (Float) -> Unit,
    ): DemGrid {
        val windowWidth = lastColumn - firstColumn + 1
        val windowHeight = lastRow - firstRow + 1
        val window = ShortArray(windowWidth * windowHeight)

        val tilesAcross = (width + tileWidth - 1) / tileWidth
        val firstTileColumn = firstColumn / tileWidth
        val lastTileColumn = lastColumn / tileWidth
        val firstTileRow = firstRow / tileHeight
        val lastTileRow = lastRow / tileHeight
        val totalTiles = (lastTileColumn - firstTileColumn + 1) * (lastTileRow - firstTileRow + 1)
        var doneTiles = 0

        for (tileRow in firstTileRow..lastTileRow) {
            for (tileColumn in firstTileColumn..lastTileColumn) {
                val tileIndex = tileRow * tilesAcross + tileColumn
                val samples = readTile(tileIndex)

                val tileX0 = tileColumn * tileWidth
                val tileY0 = tileRow * tileHeight
                val copyX0 = maxOf(tileX0, firstColumn)
                val copyX1 = minOf(tileX0 + tileWidth - 1, lastColumn)
                val copyY0 = maxOf(tileY0, firstRow)
                val copyY1 = minOf(tileY0 + tileHeight - 1, lastRow)
                for (y in copyY0..copyY1) {
                    for (x in copyX0..copyX1) {
                        window[(y - firstRow) * windowWidth + (x - firstColumn)] =
                            samples[(y - tileY0) * tileWidth + (x - tileX0)]
                    }
                }
                doneTiles++
                onProgress(doneTiles.toFloat() / totalTiles)
            }
        }

        return DemGrid(
            width = windowWidth,
            height = windowHeight,
            west = west + firstColumn * pixelWidth,
            north = north - firstRow * pixelHeight,
            pixelWidth = pixelWidth,
            pixelHeight = pixelHeight,
            values = window,
            noData = noData,
        )
    }

    override fun close() {
        file.close()
    }

    private fun readTile(index: Int): ShortArray {
        val offset = tileOffsets[index]
        val byteCount = tileByteCounts[index]
        if (offset <= 0 || byteCount <= 0 || byteCount > MAX_TILE_BYTES) {
            throw DemFormatException("La tesela $index tiene un desplazamiento o tamaño inválido.")
        }
        val compressed = ByteArray(byteCount.toInt())
        file.seek(offset)
        file.readFully(compressed)
        val raw = TiffLzw.decode(compressed, tileWidth * tileHeight * BYTES_PER_SAMPLE)
        val samples = ShortArray(tileWidth * tileHeight)
        ByteBuffer.wrap(raw).order(byteOrder).asShortBuffer().get(samples)
        return samples
    }

    companion object {
        private const val EDGE_TOLERANCE = 1e-6
        private const val BYTES_PER_SAMPLE = 2
        private const val MAX_TILE_BYTES = 16L * 1024 * 1024
        private const val DEFAULT_NO_DATA: Short = -32768

        private const val TAG_WIDTH = 256
        private const val TAG_HEIGHT = 257
        private const val TAG_BITS_PER_SAMPLE = 258
        private const val TAG_COMPRESSION = 259
        private const val TAG_SAMPLES_PER_PIXEL = 277
        private const val TAG_PLANAR_CONFIGURATION = 284
        private const val TAG_PREDICTOR = 317
        private const val TAG_TILE_WIDTH = 322
        private const val TAG_TILE_HEIGHT = 323
        private const val TAG_TILE_OFFSETS = 324
        private const val TAG_TILE_BYTE_COUNTS = 325
        private const val TAG_SAMPLE_FORMAT = 339
        private const val TAG_PIXEL_SCALE = 33550
        private const val TAG_TIEPOINT = 33922
        private const val TAG_GEO_KEYS = 34735
        private const val TAG_NO_DATA = 42113

        private const val GEO_KEY_RASTER_TYPE = 1025
        private const val RASTER_PIXEL_IS_POINT = 2

        private const val COMPRESSION_LZW = 5
        private const val SAMPLE_FORMAT_SIGNED = 2

        private const val TYPE_ASCII = 2
        private const val TYPE_SHORT = 3
        private const val TYPE_LONG = 4
        private const val TYPE_DOUBLE = 12

        /**
         * Abre [tiff] y valida su estructura.
         *
         * @throws DemFormatException si el archivo no es un GeoTIFF con la estructura esperada.
         * @throws IOException si falla la lectura del archivo.
         */
        fun open(tiff: File): GeoTiffDem {
            val input = RandomAccessFile(tiff, "r")
            try {
                return parse(input)
            } catch (e: Exception) {
                input.close()
                throw e
            }
        }

        private fun parse(input: RandomAccessFile): GeoTiffDem {
            val header = ByteArray(8)
            try {
                input.seek(0)
                input.readFully(header)
            } catch (_: java.io.EOFException) {
                throw DemFormatException("El archivo es demasiado pequeño para ser un TIFF.")
            }
            val order = when {
                header[0] == 'I'.code.toByte() && header[1] == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
                header[0] == 'M'.code.toByte() && header[1] == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
                else -> throw DemFormatException("El archivo no tiene la cabecera de un TIFF.")
            }
            val headerBuffer = ByteBuffer.wrap(header).order(order)
            val magic = headerBuffer.getShort(2).toInt()
            if (magic == 43) throw DemFormatException("El formato BigTIFF no es compatible.")
            if (magic != 42) throw DemFormatException("El archivo no tiene la cabecera de un TIFF.")
            val ifdOffset = headerBuffer.getInt(4).toLong() and 0xFFFFFFFFL

            val entries = readDirectory(input, order, ifdOffset)

            fun entry(tag: Int): Entry? = entries[tag]
            fun requireEntry(tag: Int, name: String): Entry =
                entry(tag) ?: throw DemFormatException("Falta la etiqueta TIFF $name.")

            fun intValue(tag: Int, name: String, default: Int? = null): Int {
                val e = entry(tag) ?: return default ?: throw DemFormatException("Falta la etiqueta TIFF $name.")
                return e.numbers(input, order).firstOrNull()?.toInt()
                    ?: throw DemFormatException("La etiqueta TIFF $name está vacía.")
            }

            val imageWidth = intValue(TAG_WIDTH, "ImageWidth")
            val imageHeight = intValue(TAG_HEIGHT, "ImageLength")
            if (imageWidth <= 0 || imageHeight <= 0) throw DemFormatException("Las dimensiones del TIFF no son válidas.")
            if (intValue(TAG_BITS_PER_SAMPLE, "BitsPerSample") != 16) {
                throw DemFormatException("Se esperaban enteros de 16 bits.")
            }
            if (intValue(TAG_SAMPLE_FORMAT, "SampleFormat", default = 1) != SAMPLE_FORMAT_SIGNED) {
                throw DemFormatException("Se esperaban enteros de 16 bits con signo.")
            }
            if (intValue(TAG_COMPRESSION, "Compression") != COMPRESSION_LZW) {
                throw DemFormatException("Se esperaba compresión LZW.")
            }
            if (intValue(TAG_SAMPLES_PER_PIXEL, "SamplesPerPixel", default = 1) != 1) {
                throw DemFormatException("Se esperaba una muestra por píxel.")
            }
            if (intValue(TAG_PLANAR_CONFIGURATION, "PlanarConfiguration", default = 1) != 1) {
                throw DemFormatException("Se esperaba configuración planar contigua.")
            }
            if (intValue(TAG_PREDICTOR, "Predictor", default = 1) != 1) {
                throw DemFormatException("El predictor del TIFF no es compatible.")
            }

            val tileW = intValue(TAG_TILE_WIDTH, "TileWidth")
            val tileH = intValue(TAG_TILE_HEIGHT, "TileLength")
            if (tileW <= 0 || tileH <= 0 || tileW.toLong() * tileH * BYTES_PER_SAMPLE > MAX_TILE_BYTES) {
                throw DemFormatException("Las dimensiones de tesela del TIFF no son válidas.")
            }
            val tilesAcross = (imageWidth + tileW - 1) / tileW
            val tilesDown = (imageHeight + tileH - 1) / tileH
            val tileCount = tilesAcross.toLong() * tilesDown
            if (tileCount > MAX_TILE_COUNT) throw DemFormatException("El TIFF tiene demasiadas teselas.")

            val offsets = requireEntry(TAG_TILE_OFFSETS, "TileOffsets").numbers(input, order)
            val byteCounts = requireEntry(TAG_TILE_BYTE_COUNTS, "TileByteCounts").numbers(input, order)
            if (offsets.size.toLong() != tileCount || byteCounts.size.toLong() != tileCount) {
                throw DemFormatException("La cantidad de teselas no coincide con las dimensiones del TIFF.")
            }

            val scale = requireEntry(TAG_PIXEL_SCALE, "ModelPixelScale").doubles(input, order)
            val tiepoint = requireEntry(TAG_TIEPOINT, "ModelTiepoint").doubles(input, order)
            if (scale.size < 2 || tiepoint.size < 6 || scale[0] <= 0.0 || scale[1] <= 0.0) {
                throw DemFormatException("La georreferenciación del TIFF no es válida.")
            }
            var west = tiepoint[3] - tiepoint[0] * scale[0]
            var north = tiepoint[4] + tiepoint[1] * scale[1]
            // Con PixelIsPoint el punto de enlace referencia el centro del píxel; se retrocede media celda hasta la esquina.
            if (rasterIsPixelCenter(entry(TAG_GEO_KEYS), input, order)) {
                west -= scale[0] / 2
                north += scale[1] / 2
            }

            val noData = entry(TAG_NO_DATA)?.text(input, order)?.trim()?.toIntOrNull()
                ?.takeIf { it in Short.MIN_VALUE..Short.MAX_VALUE }?.toShort()
                ?: DEFAULT_NO_DATA

            return GeoTiffDem(
                file = input,
                byteOrder = order,
                width = imageWidth,
                height = imageHeight,
                tileWidth = tileW,
                tileHeight = tileH,
                tileOffsets = offsets,
                tileByteCounts = byteCounts,
                west = west,
                north = north,
                pixelWidth = scale[0],
                pixelHeight = scale[1],
                noData = noData,
            )
        }

        private const val MAX_TILE_COUNT = 5_000_000L

        private fun rasterIsPixelCenter(geoKeys: Entry?, input: RandomAccessFile, order: ByteOrder): Boolean {
            val keys = geoKeys?.numbers(input, order) ?: return false
            // El directorio de claves GeoKey inicia con una cabecera de 4 valores; cada clave ocupa 4 valores:
            // identificador, ubicación (0 = valor en línea), cantidad y valor.
            var index = 4
            while (index + 3 < keys.size) {
                if (keys[index].toInt() == GEO_KEY_RASTER_TYPE && keys[index + 1].toInt() == 0) {
                    return keys[index + 3].toInt() == RASTER_PIXEL_IS_POINT
                }
                index += 4
            }
            return false
        }

        private fun readDirectory(input: RandomAccessFile, order: ByteOrder, offset: Long): Map<Int, Entry> {
            if (offset <= 0 || offset >= input.length()) throw DemFormatException("El directorio del TIFF está fuera del archivo.")
            input.seek(offset)
            val countBytes = ByteArray(2)
            input.readFully(countBytes)
            val count = ByteBuffer.wrap(countBytes).order(order).getShort(0).toInt() and 0xFFFF
            val raw = ByteArray(count * 12)
            input.readFully(raw)
            val buffer = ByteBuffer.wrap(raw).order(order)
            val entries = HashMap<Int, Entry>()
            for (i in 0 until count) {
                val base = i * 12
                val tag = buffer.getShort(base).toInt() and 0xFFFF
                val type = buffer.getShort(base + 2).toInt() and 0xFFFF
                val valueCount = buffer.getInt(base + 4).toLong() and 0xFFFFFFFFL
                val valueBytes = ByteArray(4)
                buffer.position(base + 8)
                buffer.get(valueBytes)
                entries[tag] = Entry(type, valueCount, valueBytes)
            }
            return entries
        }
    }

    /** Entrada de un directorio TIFF: tipo, cantidad de valores y los 4 bytes de valor o desplazamiento. */
    private class Entry(val type: Int, val count: Long, val valueField: ByteArray) {

        private fun typeSize(): Int = when (type) {
            TYPE_ASCII -> 1
            TYPE_SHORT -> 2
            TYPE_LONG -> 4
            TYPE_DOUBLE -> 8
            else -> 0
        }

        /** Bytes de los valores: el campo de valor si caben en 4 bytes y, si no, los del desplazamiento indicado. */
        private fun payload(input: RandomAccessFile, order: ByteOrder): ByteBuffer {
            val size = typeSize().toLong() * count
            if (typeSize() == 0 || size > MAX_PAYLOAD_BYTES) throw DemFormatException("Etiqueta TIFF no compatible.")
            if (size <= 4) return ByteBuffer.wrap(valueField).order(order)
            val offset = ByteBuffer.wrap(valueField).order(order).getInt(0).toLong() and 0xFFFFFFFFL
            val bytes = ByteArray(size.toInt())
            try {
                input.seek(offset)
                input.readFully(bytes)
            } catch (_: java.io.EOFException) {
                throw DemFormatException("Una etiqueta TIFF apunta fuera del archivo.")
            }
            return ByteBuffer.wrap(bytes).order(order)
        }

        fun numbers(input: RandomAccessFile, order: ByteOrder): LongArray {
            if (type != TYPE_SHORT && type != TYPE_LONG) throw DemFormatException("Etiqueta TIFF numérica no compatible.")
            val buffer = payload(input, order)
            return LongArray(count.toInt()) { i ->
                if (type == TYPE_SHORT) (buffer.getShort(i * 2).toLong() and 0xFFFFL)
                else (buffer.getInt(i * 4).toLong() and 0xFFFFFFFFL)
            }
        }

        fun doubles(input: RandomAccessFile, order: ByteOrder): DoubleArray {
            if (type != TYPE_DOUBLE) throw DemFormatException("Etiqueta TIFF de coma flotante no compatible.")
            val buffer = payload(input, order)
            return DoubleArray(count.toInt()) { i -> buffer.getDouble(i * 8) }
        }

        fun text(input: RandomAccessFile, order: ByteOrder): String {
            if (type != TYPE_ASCII) throw DemFormatException("Etiqueta TIFF de texto no compatible.")
            val buffer = payload(input, order)
            val bytes = ByteArray(count.toInt())
            buffer.get(bytes)
            return String(bytes, Charsets.ISO_8859_1).trimEnd('\u0000')
        }

        private companion object {
            const val MAX_PAYLOAD_BYTES = 64L * 1024 * 1024
        }
    }
}
