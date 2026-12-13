package com.example.ubicsender.weather

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

object WeatherFormat {

    private val LOCALE = Locale("es", "MX")

    /** Extrae `HH:mm` de un instante `yyyy-MM-ddTHH:mm`; devuelve el texto original si no tiene ese formato. */
    fun hour(isoDateTime: String): String {
        val separator = isoDateTime.indexOf('T')
        return if (separator >= 0 && isoDateTime.length >= separator + 6) {
            isoDateTime.substring(separator + 1, separator + 6)
        } else {
            isoDateTime
        }
    }

    /**
     * Convierte `yyyy-MM-dd` a `EEE dd-MM` (día de la semana abreviado, en es-MX). Devuelve el texto
     * original si no es una fecha válida.
     */
    fun day(isoDate: String): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        parser.isLenient = false
        return try {
            val date = parser.parse(isoDate) ?: return isoDate
            SimpleDateFormat("EEE dd-MM", LOCALE).format(date)
        } catch (e: ParseException) {
            isoDate
        }
    }

    /** Un decimal y punto decimal, independiente de la configuración regional. */
    fun number(value: Double): String = String.format(Locale.US, "%.1f", value)
}
