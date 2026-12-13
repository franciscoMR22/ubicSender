package com.example.ubicsender.location

import android.Manifest
import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

data class LocationUiState(
    val location: Location?,
    val error: LocationError?,
)

/**
 * - Solicita `ACCESS_FINE_LOCATION` y `ACCESS_COARSE_LOCATION` en una sola solicitud al mostrarse
 *   por primera vez, si la ubicación precisa no está concedida.
 * - Reevalúa el permiso y el estado del proveedor al volver la pantalla al primer plano.
 * - Mantiene las actualizaciones de ubicación activas mientras la pantalla está visible.
 */
@Composable
fun rememberLocationState(): LocationUiState {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    var preciseGranted by remember { mutableStateOf(GpsLocationSource.isPreciseLocationGranted(context)) }
    var providerEnabled by remember { mutableStateOf(GpsLocationSource.isProviderEnabled(context)) }
    var location by remember { mutableStateOf<Location?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        preciseGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            GpsLocationSource.isPreciseLocationGranted(context)
    }

    LaunchedEffect(Unit) {
        if (!preciseGranted) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                preciseGranted = GpsLocationSource.isPreciseLocationGranted(context)
                providerEnabled = GpsLocationSource.isProviderEnabled(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    DisposableEffect(lifecycle, preciseGranted) {
        if (!preciseGranted) {
            return@DisposableEffect onDispose { }
        }
        val source = GpsLocationSource(
            context = context,
            onLocation = { location = it },
            onProviderEnabledChanged = { providerEnabled = it },
            onPermissionLost = { preciseGranted = false },
        )
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> source.start()
                Lifecycle.Event.ON_STOP -> source.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            source.stop()
        }
    }

    return LocationUiState(
        location = location,
        error = resolveLocationError(preciseGranted = preciseGranted, providerEnabled = providerEnabled),
    )
}
