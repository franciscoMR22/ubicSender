package com.example.ubicsender.recording

/**
 * Punto de un recorrido grabado.
 *
 * @property latitude latitud en grados decimales.
 * @property longitude longitud en grados decimales.
 * @property altitudeMeters altitud en metros, o `null` si el proveedor no la entrega.
 * @property timeMillis fecha y hora del punto, en milisegundos desde la época Unix (UTC).
 * @property accuracyMeters precisión horizontal en metros, o `null` si el proveedor no la entrega.
 */
data class TrackPoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val timeMillis: Long,
    val accuracyMeters: Float?,
)

/** Coordenada de un vértice de la línea dibujada sobre el mapa. */
data class LonLat(
    val longitude: Double,
    val latitude: Double,
)
