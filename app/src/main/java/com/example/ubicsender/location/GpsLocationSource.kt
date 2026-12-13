package com.example.ubicsender.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Solicita actualizaciones del proveedor GPS con `minTimeMs` = [MIN_TIME_MS] y `minDistanceM` =
 * [MIN_DISTANCE_M]. Todas las devoluciones se ejecutan en el hilo principal.
 *
 * @param onLocation recibe cada ubicación entregada por el proveedor GPS.
 * @param onProviderEnabledChanged recibe el estado del proveedor GPS al iniciar y cuando cambia.
 * @param onPermissionLost se invoca si el sistema rechaza la solicitud por falta de permiso.
 */
class GpsLocationSource(
    context: Context,
    private val onLocation: (Location) -> Unit,
    private val onProviderEnabledChanged: (Boolean) -> Unit,
    private val onPermissionLost: () -> Unit,
) {

    private val locationManager: LocationManager =
        context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var started = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onLocation(location)
        }

        override fun onProviderEnabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) onProviderEnabledChanged(true)
        }

        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) onProviderEnabledChanged(false)
        }

        @Deprecated("Deprecado desde la API 29; se implementa por compatibilidad con la API 24.")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    /** No hace nada si las actualizaciones ya están iniciadas. */
    fun start() {
        if (started) return
        onProviderEnabledChanged(isProviderEnabled(locationManager))
        try {
            @Suppress("MissingPermission")
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                MIN_TIME_MS,
                MIN_DISTANCE_M,
                listener,
                Looper.getMainLooper(),
            )
            started = true
        } catch (_: SecurityException) {
            onPermissionLost()
        } catch (_: IllegalArgumentException) {
            // El dispositivo no dispone de proveedor GPS.
            onProviderEnabledChanged(false)
        }
    }

    fun stop() {
        if (!started) return
        locationManager.removeUpdates(listener)
        started = false
    }

    companion object {
        const val MIN_TIME_MS = 3000L
        const val MIN_DISTANCE_M = 0f

        fun isProviderEnabled(context: Context): Boolean {
            val manager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            return isProviderEnabled(manager)
        }

        private fun isProviderEnabled(manager: LocationManager): Boolean =
            try {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            } catch (_: SecurityException) {
                false
            }

        fun isPreciseLocationGranted(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
    }
}
