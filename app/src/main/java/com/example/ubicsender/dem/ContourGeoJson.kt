package com.example.ubicsender.dem

import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.util.Locale

/** Escritor del archivo GeoJSON de curvas de nivel: una `FeatureCollection` de `LineString` con la propiedad `ele`. */
object ContourGeoJson {

    /** Decimales de las coordenadas (5 decimales equivalen a poco más de 1 m). */
    private const val COORDINATE_DECIMALS = 5

    /**
     * Escribe [lines] en [file] y devuelve la cantidad de bytes escritos.
     *
     * Cada curva es un `Feature` con geometría `LineString` y la propiedad `ele` (altitud en metros).
     * Las curvas con menos de 2 vértices se omiten.
     */
    fun write(file: File, lines: List<ContourLine>): Long {
        Writer(file).use { it.append(lines) }
        return file.length()
    }

    private const val HEADER = "{\"type\":\"FeatureCollection\",\"features\":["
    private const val FOOTER = "]}"

    /**
     * Combina en una sola `FeatureCollection` los elementos de los archivos [files], escritos por [Writer].
     * Los archivos inexistentes o sin curvas se omiten.
     */
    fun merge(files: List<File>): String {
        val out = StringBuilder(HEADER)
        var first = true
        for (file in files) {
            if (!file.isFile) continue
            val text = file.readText(Charsets.UTF_8)
            if (!text.startsWith(HEADER) || !text.endsWith(FOOTER)) continue
            val inner = text.substring(HEADER.length, text.length - FOOTER.length)
            if (inner.isEmpty()) continue
            if (!first) out.append(',')
            first = false
            out.append(inner)
        }
        return out.append(FOOTER).toString()
    }

    /**
     * Escritor incremental del archivo GeoJSON: permite agregar las curvas por lotes sin conservarlas en
     * memoria. Al cerrarlo completa la `FeatureCollection`.
     */
    class Writer(file: File) : Closeable {

        private val out: BufferedWriter
        private var first = true

        init {
            file.parentFile?.mkdirs()
            out = BufferedWriter(OutputStreamWriter(FileOutputStream(file), Charsets.UTF_8), 64 * 1024)
            out.write(HEADER)
        }

        /** Agrega [lines] al archivo y devuelve la cantidad de curvas escritas; las de menos de 2 vértices se omiten. */
        fun append(lines: List<ContourLine>): Int {
            var written = 0
            for (line in lines) {
                if (line.size < 2) continue
                if (!first) out.write(",")
                first = false
                out.write("{\"type\":\"Feature\",\"properties\":{\"ele\":${line.elevation}},")
                out.write("\"geometry\":{\"type\":\"LineString\",\"coordinates\":[")
                for (i in 0 until line.size) {
                    if (i > 0) out.write(",")
                    out.write("[")
                    out.write(format(line.longitudes[i]))
                    out.write(",")
                    out.write(format(line.latitudes[i]))
                    out.write("]")
                }
                out.write("]}}")
                written++
            }
            return written
        }

        override fun close() {
            try {
                out.write(FOOTER)
            } finally {
                out.close()
            }
        }
    }

    private fun format(value: Double): String =
        String.format(Locale.US, "%.${COORDINATE_DECIMALS}f", value).trimEnd('0').trimEnd('.')
}
