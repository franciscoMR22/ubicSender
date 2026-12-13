package com.example.ubicsender.location

enum class LocationError {
    /** Permiso de ubicación precisa no concedido: negado, o concedida solo la ubicación aproximada. */
    PERMISSION_DENIED,

    PROVIDER_DISABLED,
}

/** El permiso tiene precedencia sobre el estado del proveedor. */
fun resolveLocationError(preciseGranted: Boolean, providerEnabled: Boolean): LocationError? = when {
    !preciseGranted -> LocationError.PERMISSION_DENIED
    !providerEnabled -> LocationError.PROVIDER_DISABLED
    else -> null
}
