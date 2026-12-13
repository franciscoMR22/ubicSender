package com.example.ubicsender.routing

import org.json.JSONArray
import org.json.JSONObject

object RouteRequestBuilder {

    private const val COSTING = "pedestrian"

    /** Intervalo, en metros, entre las alturas de la lista `elevation` que Valhalla devuelve en cada tramo. */
    const val ELEVATION_INTERVAL_METERS = 30

    /** Con esta unidad, `summary.length` de la respuesta está en kilómetros. */
    private const val UNITS = "kilometers"

    fun build(origin: RoutePoint, destination: RoutePoint): String {
        val locations = JSONArray()
            .put(location(origin))
            .put(location(destination))
        return JSONObject()
            .put("locations", locations)
            .put("costing", COSTING)
            .put("elevation_interval", ELEVATION_INTERVAL_METERS)
            .put("units", UNITS)
            .toString()
    }

    private fun location(point: RoutePoint): JSONObject =
        JSONObject()
            .put("lat", point.latitude)
            .put("lon", point.longitude)
}
