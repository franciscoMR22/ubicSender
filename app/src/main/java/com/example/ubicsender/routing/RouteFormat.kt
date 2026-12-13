package com.example.ubicsender.routing

import java.util.Locale
import kotlin.math.roundToLong

/** Usa `Locale.US` para que el separador decimal sea siempre el punto, sin depender de la configuración regional. */
object RouteFormat {

    fun distance(kilometers: Double): String = String.format(Locale.US, "%.2f km", kilometers)

    /** Formato `2 h 05 min`; por debajo de una hora, `45 min`. */
    fun duration(seconds: Double): String {
        val totalMinutes = (seconds / 60.0).roundToLong()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours == 0L) {
            String.format(Locale.US, "%d min", minutes)
        } else {
            String.format(Locale.US, "%d h %02d min", hours, minutes)
        }
    }

    fun meters(value: Double): String = String.format(Locale.US, "%d m", value.roundToLong())

    fun coordinates(point: RoutePoint): String =
        String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude)
}
