package com.example.ubicsender.dem

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Random

class PngReaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val size = TerrariumTiles.TILE_SIZE

    @Test
    fun readRgb_returnsWhatPngWriterWrote() {
        val rgb = ByteArray(size * size * 3).also { Random(1).nextBytes(it) }
        val file = File(folder.root, "tesela.png")
        PngWriter.writeRgb(file, size, size, rgb)

        assertArrayEquals(rgb, PngReader.readRgb(file, size, size))
    }

    @Test
    fun readRgb_returnsNullForMissingWrongSizedOrInvalidFiles() {
        val rgb = ByteArray(size * size * 3)
        val file = File(folder.root, "tesela.png")
        PngWriter.writeRgb(file, size, size, rgb)

        assertNull(PngReader.readRgb(File(folder.root, "no-existe.png"), size, size))
        assertNull(PngReader.readRgb(file, size / 2, size))
        val garbage = File(folder.root, "basura.png").also { it.writeText("no es un PNG") }
        assertNull(PngReader.readRgb(garbage, size, size))
        val truncated = File(folder.root, "truncada.png").also { it.writeBytes(file.readBytes().copyOf(40)) }
        assertNull(PngReader.readRgb(truncated, size, size))
    }

    @Test
    fun hasData_detectsPixelsWithData() {
        val empty = ByteArray(12)
        assertFalse(TerrariumTiles.hasData(empty))
        val withData = ByteArray(12).also { it[7] = 1 }
        assertTrue(TerrariumTiles.hasData(withData))
    }

    @Test
    fun fillMissingFrom_keepsPixelsWithDataAndCompletesTheRest() {
        // Cuatro píxeles: el primero y el tercero tienen dato; el segundo y el cuarto no.
        val fresh = byteArrayOf(1, 2, 3, 0, 0, 0, 7, 8, 9, 0, 0, 0)
        val existing = byteArrayOf(10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120.toByte())

        TerrariumTiles.fillMissingFrom(fresh, existing)

        assertArrayEquals(byteArrayOf(1, 2, 3, 40, 50, 60, 7, 8, 9, 100, 110, 120.toByte()), fresh)
    }
}
