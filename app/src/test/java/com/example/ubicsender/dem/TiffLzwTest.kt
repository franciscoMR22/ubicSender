package com.example.ubicsender.dem

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Random

class TiffLzwTest {

    @Test
    fun decode_matchesReferenceExample() {
        // Secuencia de ejemplo del LZW de TIFF: 7 7 7 8 8 7 7 6 6 -> 256 7 258 8 8 258 6 6 257 (códigos de 9 bits).
        val codes = intArrayOf(256, 7, 258, 8, 8, 258, 6, 6, 257)
        val writer = TestLzwEncoder.BitWriter()
        codes.forEach { writer.write(it, 9) }
        val decoded = TiffLzw.decode(writer.toByteArray(), 9)
        assertArrayEquals(byteArrayOf(7, 7, 7, 8, 8, 7, 7, 6, 6), decoded)
    }

    @Test
    fun roundTrip_repeatedData() {
        val data = ByteArray(32768) { 0x80.toByte() }
        assertArrayEquals(data, TiffLzw.decode(TestLzwEncoder.encode(data), data.size))
    }

    @Test
    fun roundTrip_randomDataCrossesAllCodeLengths() {
        val data = ByteArray(32768)
        Random(42).nextBytes(data)
        assertArrayEquals(data, TiffLzw.decode(TestLzwEncoder.encode(data), data.size))
    }

    @Test
    fun roundTrip_smoothSignalLikeElevation() {
        val data = ByteArray(32768)
        for (i in data.indices step 2) {
            val value = 2000 + (i / 2) % 300 + (i / 2) / 128
            data[i] = (value and 0xFF).toByte()
            data[i + 1] = (value shr 8).toByte()
        }
        assertArrayEquals(data, TiffLzw.decode(TestLzwEncoder.encode(data), data.size))
    }

    @Test
    fun decode_truncatedInput_throws() {
        val data = ByteArray(2000) { (it % 251).toByte() }
        val encoded = TestLzwEncoder.encode(data)
        assertThrows(DemFormatException::class.java) {
            TiffLzw.decode(encoded.copyOf(encoded.size / 2), data.size)
        }
    }

    @Test
    fun decode_wrongExpectedSize_throws() {
        val data = ByteArray(1000) { (it % 7).toByte() }
        val encoded = TestLzwEncoder.encode(data)
        assertThrows(DemFormatException::class.java) { TiffLzw.decode(encoded, data.size + 10) }
        assertThrows(DemFormatException::class.java) { TiffLzw.decode(encoded, data.size - 10) }
    }
}
