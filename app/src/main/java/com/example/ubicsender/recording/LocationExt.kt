package com.example.ubicsender.recording

import android.location.Location
import android.os.Build

/**
 * Convierte una ubicación del proveedor GPS en un [TrackPoint].
 *
 * Altitud: en Android 14 (API 34) o superior se usa la altitud sobre el nivel del mar cuando el
 * proveedor la entrega; en caso contrario, la altitud referida al elipsoide WGS84. Altitud y
 * precisión son `null` cuando el proveedor no las entrega.
 */
fun Location.toTrackPoint(): TrackPoint {
    val altitude: Double? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasMslAltitude() -> mslAltitudeMeters
        hasAltitude() -> altitude
        else -> null
    }
    return TrackPoint(
        latitude = latitude,
        longitude = longitude,
        altitudeMeters = altitude,
        timeMillis = time,
        accuracyMeters = if (hasAccuracy()) accuracy else null,
    )
}
