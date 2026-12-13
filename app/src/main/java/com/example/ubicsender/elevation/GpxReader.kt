package com.example.ubicsender.elevation

import com.example.ubicsender.recording.TrackPoint
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.SAXParserFactory

class GpxFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

object GpxReader {

    /**
     * Lee [file] y devuelve los puntos agrupados por `trkseg`, en el orden del archivo. Los `trkpt` sin
     * `lat` o `lon` válidos se omiten, y también los `trkseg` sin puntos; `ele` y `time` ausentes
     * quedan como `null` y 0.
     *
     * @throws GpxFormatException si el archivo no es un XML válido.
     * @throws IOException si falla la lectura.
     */
    fun read(file: File): List<List<TrackPoint>> =
        FileInputStream(file).use { stream -> parse(InputSource(stream)) }

    /** Igual que [read], a partir del contenido en texto. */
    fun readText(xml: String): List<List<TrackPoint>> = parse(InputSource(StringReader(xml)))

    private fun parse(source: InputSource): List<List<TrackPoint>> {
        val handler = Handler()
        try {
            val factory = SAXParserFactory.newInstance()
            factory.isNamespaceAware = false
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (_: Exception) {
                // El analizador no admite la opción; el archivo es local y no se resuelven entidades externas.
            }
            factory.newSAXParser().parse(source, handler)
        } catch (e: org.xml.sax.SAXException) {
            throw GpxFormatException("El archivo GPX no es un XML válido.", e)
        }
        return handler.segments.filter { it.isNotEmpty() }
    }

    private class Handler : DefaultHandler() {
        val segments = ArrayList<List<TrackPoint>>()
        private var current: ArrayList<TrackPoint>? = null
        private var lat: Double? = null
        private var lon: Double? = null
        private var ele: Double? = null
        private var time: Long = 0L
        private var inPoint = false
        private val text = StringBuilder()
        private val timeFormats = listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'").map {
            SimpleDateFormat(it, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        }

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
            text.setLength(0)
            when (qName) {
                "trkseg" -> current = ArrayList<TrackPoint>().also { segments.add(it) }
                "trkpt" -> {
                    inPoint = true
                    lat = attributes.getValue("lat")?.toDoubleOrNull()
                    lon = attributes.getValue("lon")?.toDoubleOrNull()
                    ele = null
                    time = 0L
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            when (qName) {
                "ele" -> if (inPoint) ele = text.toString().trim().toDoubleOrNull()
                "time" -> if (inPoint) time = parseTime(text.toString().trim())
                "trkpt" -> {
                    val latitude = lat
                    val longitude = lon
                    if (latitude != null && longitude != null &&
                        latitude in -90.0..90.0 && longitude in -180.0..180.0
                    ) {
                        current?.add(TrackPoint(latitude, longitude, ele, time, accuracyMeters = null))
                    }
                    inPoint = false
                }
            }
            text.setLength(0)
        }

        private fun parseTime(value: String): Long {
            for (format in timeFormats) {
                try {
                    return format.parse(value)?.time ?: continue
                } catch (_: java.text.ParseException) {
                    // Se prueba el siguiente formato.
                }
            }
            return 0L
        }
    }
}
