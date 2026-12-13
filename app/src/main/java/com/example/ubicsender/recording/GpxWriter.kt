package com.example.ubicsender.recording

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Escritor incremental de archivos GPX 1.1.
 *
 * El archivo es un GPX válido en todo momento: tras la cabecera y tras cada punto se escribe el
 * cierre del documento, y el siguiente punto lo sobrescribe. Así el archivo permanece íntegro aunque
 * el proceso termine sin llamar a [close].
 *
 * Todos los puntos pertenecen a un único `trk`. [endSegment] difiere la apertura del nuevo `trkseg`
 * hasta el siguiente punto, de modo que no se generan segmentos vacíos. La precisión se escribe en
 * metros como `ubic:accuracy`, dentro de `extensions`.
 *
 * @param file archivo de destino; se crea o se reemplaza.
 * @param name nombre del recorrido, escrito en `metadata` y en `trk`.
 * @param startTimeMillis fecha y hora de inicio, escrita en `metadata`.
 */
class GpxWriter(file: File, name: String, startTimeMillis: Long) : Closeable {

    private val output = RandomAccessFile(file, "rw")
    private val timeFormat = SimpleDateFormat(TIME_PATTERN, Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    private var bodyEnd: Long = 0
    private var segmentBreakPending = false

    init {
        output.setLength(0)
        val header = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<gpx version=\"1.1\" creator=\"UbicSender\" ")
            append("xmlns=\"$GPX_NAMESPACE\" xmlns:ubic=\"$UBIC_NAMESPACE\">\n")
            append("  <metadata>\n")
            append("    <name>${escape(name)}</name>\n")
            append("    <time>${formatTime(startTimeMillis)}</time>\n")
            append("  </metadata>\n")
            append("  <trk>\n")
            append("    <name>${escape(name)}</name>\n")
            append("    <trkseg>\n")
        }
        append(header)
    }

    fun addPoint(point: TrackPoint) {
        val text = buildString {
            if (segmentBreakPending) {
                append(SEGMENT_BREAK)
                segmentBreakPending = false
            }
            append("      <trkpt lat=\"${coordinate(point.latitude)}\" lon=\"${coordinate(point.longitude)}\">\n")
            point.altitudeMeters?.let { append("        <ele>${decimal(it, 2)}</ele>\n") }
            append("        <time>${formatTime(point.timeMillis)}</time>\n")
            point.accuracyMeters?.let {
                append("        <extensions>\n")
                append("          <ubic:accuracy>${decimal(it.toDouble(), 1)}</ubic:accuracy>\n")
                append("        </extensions>\n")
            }
            append("      </trkpt>\n")
        }
        append(text)
    }

    fun endSegment() {
        segmentBreakPending = true
    }

    override fun close() {
        output.close()
    }

    private fun append(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        output.seek(bodyEnd)
        output.write(bytes)
        bodyEnd += bytes.size
        output.write(FOOTER_BYTES)
    }

    private fun formatTime(millis: Long): String = timeFormat.format(Date(millis))

    private fun coordinate(value: Double): String = String.format(Locale.US, "%.7f", value)

    private fun decimal(value: Double, digits: Int): String = String.format(Locale.US, "%.${digits}f", value)

    private fun escape(text: String): String = buildString(text.length) {
        // Se descartan los caracteres de control no permitidos por XML 1.0.
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (c.code >= 0x20 || c == '\t' || c == '\n' || c == '\r') append(c)
            }
        }
    }

    companion object {
        const val GPX_NAMESPACE = "http://www.topografix.com/GPX/1/1"
        const val UBIC_NAMESPACE = "urn:ubicsender:gpx:1"

        private const val TIME_PATTERN = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
        private const val SEGMENT_BREAK = "    </trkseg>\n    <trkseg>\n"
        private val FOOTER_BYTES = "    </trkseg>\n  </trk>\n</gpx>\n".toByteArray(Charsets.UTF_8)
    }
}
