package com.example.ubicsender.elevation

import com.example.ubicsender.recording.TrackPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class ElevationSource { DEM, GPS, BOTH }

/**
 * Desnivel acumulado.
 *
 * @property ascent suma de las subidas, en metros.
 * @property descent suma de las bajadas, en metros.
 */
data class ElevationGain(val ascent: Double, val descent: Double)

/**
 * Punto del perfil de elevación.
 *
 * @property distanceMeters distancia recorrida desde el inicio, en metros.
 * @property demElevation altitud del DEM, o `null` si el punto está fuera del área del DEM.
 * @property gpsElevation altitud grabada por el GPS (`ele` del GPX), o `null` si el punto no la tiene.
 */
data class ProfilePoint(
    val distanceMeters: Double,
    val demElevation: Double?,
    val gpsElevation: Double?,
)

/**
 * Perfil de elevación de un recorrido.
 *
 * @property demGain desnivel acumulado con la altitud del DEM, o `null` si no hay datos suficientes.
 * @property gpsGain desnivel acumulado con la altitud del GPS, o `null` si no hay datos suficientes.
 */
data class TrackProfile(
    val points: List<ProfilePoint>,
    val totalDistanceMeters: Double,
    val demGain: ElevationGain?,
    val gpsGain: ElevationGain?,
)

object ElevationGainCalculator {

    /** Cambio acumulado mínimo, en metros, a partir del cual se suma una subida o una bajada. */
    const val THRESHOLD_METERS = 5.0

    /**
     * Calcula el desnivel acumulado de [elevations]. Se toma como referencia la altitud inicial; cuando
     * la altitud difiere de la referencia en más de [threshold] metros, la diferencia se suma como
     * subida o bajada y la altitud pasa a ser la nueva referencia. Las variaciones que no superan el
     * umbral no se suman.
     *
     * @return el desnivel, o `null` si hay menos de 2 altitudes.
     */
    fun calculate(elevations: List<Double>, threshold: Double = THRESHOLD_METERS): ElevationGain? {
        if (elevations.size < 2) return null
        var reference = elevations[0]
        var ascent = 0.0
        var descent = 0.0
        for (i in 1 until elevations.size) {
            val change = elevations[i] - reference
            if (change > threshold) {
                ascent += change
                reference = elevations[i]
            } else if (change < -threshold) {
                descent += -change
                reference = elevations[i]
            }
        }
        return ElevationGain(ascent, descent)
    }
}

object TrackProfileBuilder {

    private const val EARTH_RADIUS_METERS = 6_371_008.8

    /**
     * Construye el perfil de [segments]. La distancia se acumula entre puntos consecutivos de cada
     * segmento; no se suma el salto entre el último punto de un segmento y el primero del siguiente.
     * La altitud del DEM se consulta en [model] para cada punto.
     */
    fun build(segments: List<List<TrackPoint>>, model: ElevationModel): TrackProfile {
        val points = ArrayList<ProfilePoint>()
        var distance = 0.0
        for (segment in segments) {
            var previous: TrackPoint? = null
            for (point in segment) {
                if (previous != null) {
                    distance += distanceMeters(previous.latitude, previous.longitude, point.latitude, point.longitude)
                }
                points.add(
                    ProfilePoint(
                        distanceMeters = distance,
                        demElevation = model.altitudeAt(point.longitude, point.latitude),
                        gpsElevation = point.altitudeMeters,
                    ),
                )
                previous = point
            }
        }
        return TrackProfile(
            points = points,
            totalDistanceMeters = distance,
            demGain = ElevationGainCalculator.calculate(points.mapNotNull { it.demElevation }),
            gpsGain = ElevationGainCalculator.calculate(points.mapNotNull { it.gpsElevation }),
        )
    }

    /** Distancia en metros sobre una esfera de radio medio terrestre (haversine). */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Reduce [points] a como máximo [maxPoints] elementos conservando el primero y el último, para dibujar la gráfica. */
    fun downsample(points: List<ProfilePoint>, maxPoints: Int): List<ProfilePoint> {
        if (points.size <= maxPoints || maxPoints < 2) return points
        val step = (points.size - 1).toDouble() / (maxPoints - 1)
        return List(maxPoints) { i -> points[Math.round(i * step).toInt().coerceAtMost(points.size - 1)] }
    }
}
