package com.example.ubicsender.dem

import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater

/** Escritor de archivos PNG de color RGB de 8 bits por canal, sin dependencias de Android. */
object PngWriter {

    private val SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /**
     * Escribe [rgb] (`width × height × 3` bytes por filas) como PNG en [file], creando las carpetas necesarias.
     */
    fun writeRgb(file: File, width: Int, height: Int, rgb: ByteArray) {
        require(rgb.size == width * height * 3) { "El tamaño de los píxeles no coincide con las dimensiones." }
        file.parentFile?.mkdirs()

        val rowBytes = width * 3
        val scanlines = ByteArray((rowBytes + 1) * height)
        for (row in 0 until height) {
            // Byte de filtro 0 (sin filtro) seguido de la fila.
            System.arraycopy(rgb, row * rowBytes, scanlines, row * (rowBytes + 1) + 1, rowBytes)
        }

        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        val compressed = try {
            deflater.setInput(scanlines)
            deflater.finish()
            val buffer = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            while (!deflater.finished()) {
                val n = deflater.deflate(buffer)
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }

        DataOutputStream(BufferedOutputStream(FileOutputStream(file))).use { out ->
            out.write(SIGNATURE)
            val header = java.io.ByteArrayOutputStream()
            DataOutputStream(header).apply {
                writeInt(width)
                writeInt(height)
                writeByte(8) // profundidad de bits
                writeByte(2) // tipo de color: RGB
                writeByte(0) // compresión
                writeByte(0) // filtro
                writeByte(0) // sin entrelazado
            }
            writeChunk(out, "IHDR", header.toByteArray())
            writeChunk(out, "IDAT", compressed)
            writeChunk(out, "IEND", ByteArray(0))
        }
    }

    private fun writeChunk(out: DataOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        out.writeInt(data.size)
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        out.writeInt(crc.value.toInt())
    }
}
