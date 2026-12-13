package com.example.ubicsender.routing

/** Punto geográfico en grados decimales. */
data class RoutePoint(val latitude: Double, val longitude: Double)

/**
 * @property distanceKm longitud de la ruta, en kilómetros.
 * @property timeSeconds tiempo estimado, en segundos.
 * @property ascentMeters suma de las subidas, en metros; `null` si no hay alturas suficientes.
 * @property descentMeters suma de las bajadas, en metros; `null` si no hay alturas suficientes.
 * @property shape vértices del trazo de la ruta, en orden de recorrido.
 */
data class RouteResult(
    val distanceKm: Double,
    val timeSeconds: Double,
    val ascentMeters: Double?,
    val descentMeters: Double?,
    val shape: List<RoutePoint>,
)

enum class RouteError {
    /** No existe una ruta a pie entre el origen y el destino, o alguno queda fuera del área cubierta. */
    NO_ROUTE,

    /** El motor de rutas no pudo iniciarse o devolvió un error distinto de la falta de ruta. */
    ENGINE,
}

sealed interface RouteOutcome {
    data class Success(val result: RouteResult) : RouteOutcome
    data class Failure(val error: RouteError) : RouteOutcome
}

class RouteParseException(message: String, cause: Throwable? = null) : Exception(message, cause)
