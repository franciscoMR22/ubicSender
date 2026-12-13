package com.example.ubicsender.dem

/** Decodificador de la compresión LZW de TIFF (códigos de 9 a 12 bits, orden MSB, cambio anticipado de longitud). */
object TiffLzw {

    private const val CLEAR_CODE = 256
    private const val END_CODE = 257
    private const val FIRST_FREE_CODE = 258
    private const val MAX_CODES = 4096
    private const val MIN_CODE_BITS = 9
    private const val MAX_CODE_BITS = 12

    /**
     * Descomprime [input] y devuelve exactamente [expectedSize] bytes.
     *
     * @throws DemFormatException si los datos están corruptos o producen un tamaño distinto del esperado.
     */
    fun decode(input: ByteArray, expectedSize: Int): ByteArray {
        val output = ByteArray(expectedSize)
        val prefix = IntArray(MAX_CODES)
        val suffix = ByteArray(MAX_CODES)
        val length = IntArray(MAX_CODES)
        val firstByte = ByteArray(MAX_CODES)
        for (code in 0 until CLEAR_CODE) {
            prefix[code] = -1
            suffix[code] = code.toByte()
            length[code] = 1
            firstByte[code] = code.toByte()
        }

        var nextCode = FIRST_FREE_CODE
        var codeBits = MIN_CODE_BITS
        var bitBuffer = 0
        var bitCount = 0
        var inputPos = 0
        var outputPos = 0
        var previous = -1

        while (outputPos < expectedSize) {
            while (bitCount < codeBits) {
                if (inputPos >= input.size) {
                    throw DemFormatException("Los datos LZW terminan antes de completar la tesela.")
                }
                bitBuffer = (bitBuffer shl 8) or (input[inputPos++].toInt() and 0xFF)
                bitCount += 8
            }
            val code = (bitBuffer shr (bitCount - codeBits)) and ((1 shl codeBits) - 1)
            bitCount -= codeBits
            bitBuffer = bitBuffer and ((1 shl bitCount) - 1)

            if (code == END_CODE) break
            if (code == CLEAR_CODE) {
                nextCode = FIRST_FREE_CODE
                codeBits = MIN_CODE_BITS
                previous = -1
                continue
            }

            if (previous == -1) {
                if (code >= CLEAR_CODE) throw DemFormatException("Código LZW inválido tras el código de limpieza.")
                output[outputPos++] = code.toByte()
                previous = code
                continue
            }

            val entry: Int
            if (code < nextCode) {
                entry = code
                if (nextCode < MAX_CODES) {
                    prefix[nextCode] = previous
                    suffix[nextCode] = firstByte[code]
                    length[nextCode] = length[previous] + 1
                    firstByte[nextCode] = firstByte[previous]
                    nextCode++
                }
            } else if (code == nextCode && nextCode < MAX_CODES) {
                // Código aún no definido: equivale a la cadena anterior más su primer byte.
                prefix[nextCode] = previous
                suffix[nextCode] = firstByte[previous]
                length[nextCode] = length[previous] + 1
                firstByte[nextCode] = firstByte[previous]
                entry = nextCode
                nextCode++
            } else {
                throw DemFormatException("Código LZW fuera de la tabla.")
            }

            val entryLength = length[entry]
            if (outputPos + entryLength > expectedSize) {
                throw DemFormatException("Los datos LZW exceden el tamaño de la tesela.")
            }
            var node = entry
            var index = outputPos + entryLength - 1
            while (index >= outputPos) {
                output[index] = suffix[node]
                node = prefix[node]
                index--
            }
            outputPos += entryLength
            previous = entry

            // Cambio anticipado: la longitud del código aumenta una entrada antes de llenar el rango actual.
            if (nextCode == (1 shl codeBits) - 1 && codeBits < MAX_CODE_BITS) codeBits++
        }

        if (outputPos != expectedSize) {
            throw DemFormatException("Los datos LZW producen $outputPos bytes y se esperaban $expectedSize.")
        }
        return output
    }
}

/** Falla al interpretar el archivo TIFF del DEM. */
class DemFormatException(message: String) : Exception(message)
