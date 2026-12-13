package com.example.ubicsender.dem

import java.io.File
import java.nio.ByteBuffer
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * Lector de los archivos PNG que genera [PngWriter]: color RGB de 8 bits por canal, sin entrelazado y
 * con el filtro 0 en todas las filas.
 */
object PngReader {

    private val SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /**
     * Devuelve los píxeles RGB de [file] (`width × height × 3` bytes por filas), o `null` si el archivo no
     * existe, no tiene el formato que escribe [PngWriter] o sus dimensiones no coinciden con las indicadas.
     */
    fun readRgb(file: File, width: Int, height: Int): ByteArray? {
        if (!file.isFile) return null
        val bytes = try {
            file.readBytes()
        } catch (_: java.io.IOException) {
            return null
        }
        if (bytes.size < SIGNATURE.size || !bytes.copyOfRange(0, SIGNATURE.size).contentEquals(SIGNATURE)) return null

        val buffer = ByteBuffer.wrap(bytes)
        buffer.position(SIGNATURE.size)
        val compressed = java.io.ByteArrayOutputStream()
        var headerValid = false
        while (buffer.remaining() >= CHUNK_OVERHEAD) {
            val length = buffer.getInt()
            val typeBytes = ByteArray(4)
            buffer.get(typeBytes)
            if (length < 0 || length > buffer.remaining() - CRC_BYTES) return null
            val data = ByteArray(length)
            buffer.get(data)
            buffer.getInt() // CRC, no se verifica
            when (String(typeBytes, Charsets.US_ASCII)) {
                "IHDR" -> {
                    if (length != HEADER_BYTES) return null
                    val header = ByteBuffer.wrap(data)
                    headerValid = header.getInt() == width && header.getInt() == height &&
                        header.get().toInt() == 8 && header.get().toInt() == 2 &&
                        header.get().toInt() == 0 && header.get().toInt() == 0 && header.get().toInt() == 0
                    if (!headerValid) return null
                }

                "IDAT" -> compressed.write(data)
                "IEND" -> break
            }
        }
        if (!headerValid) return null

        val rowBytes = width * 3
        val scanlines = ByteArray((rowBytes + 1) * height)
        val inflater = Inflater()
        try {
            inflater.setInput(compressed.toByteArray())
            var filled = 0
            while (filled < scanlines.size) {
                val n = inflater.inflate(scanlines, filled, scanlines.size - filled)
                if (n == 0 && (inflater.finished() || inflater.needsInput() || inflater.needsDictionary())) break
                filled += n
            }
            if (filled != scanlines.size) return null
        } catch (_: DataFormatException) {
            return null
        } finally {
            inflater.end()
        }

        val rgb = ByteArray(rowBytes * height)
        for (row in 0 until height) {
            if (scanlines[row * (rowBytes + 1)].toInt() != 0) return null
            System.arraycopy(scanlines, row * (rowBytes + 1) + 1, rgb, row * rowBytes, rowBytes)
        }
        return rgb
    }

    private const val HEADER_BYTES = 13
    private const val CRC_BYTES = 4

    /** Longitud (4) y tipo (4) de un bloque, más su CRC (4). */
    private const val CHUNK_OVERHEAD = 12
}
