package com.example.ubicsender.dem

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Codificador LZW de TIFF, solo para generar datos de prueba. */
object TestLzwEncoder {

    fun encode(data: ByteArray): ByteArray {
        val bits = BitWriter()
        val table = HashMap<Int, Int>()
        var nextCode = 258
        var codeBits = 9
        bits.write(256, codeBits)
        var prefix = -1
        for (b in data) {
            val c = b.toInt() and 0xFF
            if (prefix == -1) {
                prefix = c
                continue
            }
            val key = (prefix shl 8) or c
            val existing = table[key]
            if (existing != null) {
                prefix = existing
            } else {
                bits.write(prefix, codeBits)
                table[key] = nextCode++
                if (nextCode == 4094) {
                    bits.write(256, codeBits)
                    table.clear()
                    nextCode = 258
                    codeBits = 9
                } else if (nextCode == (1 shl codeBits) && codeBits < 12) {
                    codeBits++
                }
                prefix = c
            }
        }
        if (prefix != -1) bits.write(prefix, codeBits)
        // El decodificador agrega una entrada tras cada código, por lo que el código de fin usa la longitud vigente.
        if (nextCode + 1 == (1 shl codeBits) && codeBits < 12) codeBits++
        bits.write(257, codeBits)
        return bits.toByteArray()
    }

    class BitWriter {
        private val out = ByteArrayOutputStream()
        private var buffer = 0
        private var count = 0

        fun write(value: Int, bits: Int) {
            buffer = (buffer shl bits) or value
            count += bits
            while (count >= 8) {
                out.write((buffer shr (count - 8)) and 0xFF)
                count -= 8
            }
            buffer = buffer and ((1 shl count) - 1)
        }

        fun toByteArray(): ByteArray {
            if (count > 0) out.write((buffer shl (8 - count)) and 0xFF)
            return out.toByteArray()
        }
    }
}

/** Generador de GeoTIFF sintéticos (TIFF clásico, little-endian, en teselas, int16, LZW) para pruebas. */
object TestTiff {

    fun write(
        file: File,
        width: Int,
        height: Int,
        tileSize: Int,
        west: Double,
        north: Double,
        pixel: Double,
        pixelIsPoint: Boolean = false,
        noData: Int = -32768,
        valueAt: (column: Int, row: Int) -> Int,
    ) {
        val body = ByteArrayOutputStream()
        body.write(ByteArray(8))
        val tilesAcross = (width + tileSize - 1) / tileSize
        val tilesDown = (height + tileSize - 1) / tileSize
        val offsets = IntArray(tilesAcross * tilesDown)
        val counts = IntArray(tilesAcross * tilesDown)

        for (tileRow in 0 until tilesDown) {
            for (tileColumn in 0 until tilesAcross) {
                val raw = ByteBuffer.allocate(tileSize * tileSize * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (y in 0 until tileSize) {
                    for (x in 0 until tileSize) {
                        val column = tileColumn * tileSize + x
                        val row = tileRow * tileSize + y
                        raw.putShort(if (column < width && row < height) valueAt(column, row).toShort() else noData.toShort())
                    }
                }
                val compressed = TestLzwEncoder.encode(raw.array())
                val index = tileRow * tilesAcross + tileColumn
                offsets[index] = body.size()
                counts[index] = compressed.size
                body.write(compressed)
            }
        }

        fun blob(build: (ByteBuffer) -> Unit, size: Int): Int {
            val offset = body.size()
            val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            build(buffer)
            body.write(buffer.array())
            return offset
        }

        val offsetsOffset = blob({ b -> offsets.forEach { b.putInt(it) } }, offsets.size * 4)
        val countsOffset = blob({ b -> counts.forEach { b.putInt(it) } }, counts.size * 4)
        val scaleOffset = blob({ b -> b.putDouble(pixel); b.putDouble(pixel); b.putDouble(0.0) }, 24)
        val tiepointOffset = blob(
            { b -> doubleArrayOf(0.0, 0.0, 0.0, west, north, 0.0).forEach { b.putDouble(it) } },
            48,
        )
        val geoKeys = shortArrayOf(1, 1, 0, 1, 1025, 0, 1, if (pixelIsPoint) 2 else 1)
        val geoKeysOffset = blob({ b -> geoKeys.forEach { b.putShort(it) } }, geoKeys.size * 2)
        val noDataText = "$noData\u0000".toByteArray(Charsets.US_ASCII)
        val noDataOffset = blob({ b -> b.put(noDataText) }, noDataText.size)

        class Tag(val id: Int, val type: Int, val count: Int, val value: Int)
        val tags = listOf(
            Tag(256, 4, 1, width),
            Tag(257, 4, 1, height),
            Tag(258, 3, 1, 16),
            Tag(259, 3, 1, 5),
            Tag(277, 3, 1, 1),
            Tag(284, 3, 1, 1),
            Tag(317, 3, 1, 1),
            Tag(322, 3, 1, tileSize),
            Tag(323, 3, 1, tileSize),
            Tag(324, 4, offsets.size, offsetsOffset),
            Tag(325, 4, counts.size, countsOffset),
            Tag(339, 3, 1, 2),
            Tag(33550, 12, 3, scaleOffset),
            Tag(33922, 12, 6, tiepointOffset),
            Tag(34735, 3, geoKeys.size, geoKeysOffset),
            Tag(42113, 2, noDataText.size, noDataOffset),
        )
        val ifdOffset = body.size()
        val ifd = ByteBuffer.allocate(2 + tags.size * 12 + 4).order(ByteOrder.LITTLE_ENDIAN)
        ifd.putShort(tags.size.toShort())
        for (tag in tags) {
            ifd.putShort(tag.id.toShort())
            ifd.putShort(tag.type.toShort())
            ifd.putInt(tag.count)
            ifd.putInt(tag.value)
        }
        ifd.putInt(0)
        body.write(ifd.array())

        val bytes = body.toByteArray()
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(0, 'I'.code.toByte())
            put(1, 'I'.code.toByte())
            putShort(2, 42)
            putInt(4, ifdOffset)
        }
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
    }
}
