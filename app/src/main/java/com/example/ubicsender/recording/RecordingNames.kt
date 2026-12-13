package com.example.ubicsender.recording

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Generación y validación de nombres de recorrido y de archivos GPX. */
object RecordingNames {

    const val DEFAULT_PATTERN = "dd-MM-yyyy_HH-mm-ss"

    const val GPX_EXTENSION = "gpx"

    private const val FALLBACK_BASE_NAME = "recorrido"
    private val NAME_LOCALE: Locale = Locale.forLanguageTag("es-MX")
    private val FORBIDDEN_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

    fun isValidPattern(pattern: String): Boolean {
        if (pattern.isBlank()) return false
        return try {
            SimpleDateFormat(pattern, NAME_LOCALE)
            true
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun isValidZoneId(zoneId: String): Boolean = zoneId in TimeZone.getAvailableIDs()

    fun genericName(timeMillis: Long, pattern: String, zone: TimeZone): String {
        val format = SimpleDateFormat(pattern, NAME_LOCALE)
        format.timeZone = zone
        return format.format(Date(timeMillis))
    }

    /**
     * Sustituye por `_` los caracteres no permitidos en nombres de archivo y elimina espacios y
     * puntos finales. Si el resultado queda vacío, devuelve `recorrido`.
     */
    fun fileBaseName(name: String): String {
        val cleaned = name.replace(FORBIDDEN_FILE_CHARS, "_").trim().trimEnd('.', ' ')
        return cleaned.ifEmpty { FALLBACK_BASE_NAME }
    }

    /** Devuelve `base.gpx` o, si ya existe, `base_2.gpx`, `base_3.gpx`, etc. */
    fun uniqueGpxFile(directory: File, baseName: String): File {
        var candidate = File(directory, "$baseName.$GPX_EXTENSION")
        var index = 2
        while (candidate.exists()) {
            candidate = File(directory, "${baseName}_$index.$GPX_EXTENSION")
            index++
        }
        return candidate
    }
}
