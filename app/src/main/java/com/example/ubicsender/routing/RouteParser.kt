package com.example.ubicsender.routing

import org.json.JSONException
import org.json.JSONObject

object RouteParser {

    /**
     * Convierte la respuesta JSON de Valhalla en una [RouteResult]. Asume una petición armada con
     * [RouteRequestBuilder]: la distancia está en kilómetros y el tiempo en segundos. El trazo y las
     * alturas de todos los tramos se concatenan en orden.
     *
     * @throws RouteParseException si falta algún campo requerido o el texto no es JSON.
     */
    fun parse(json: String): RouteResult {
        try {
            val trip = JSONObject(json).getJSONObject("trip")
            val summary = trip.getJSONObject("summary")
            val legs = trip.getJSONArray("legs")

            val shape = ArrayList<RoutePoint>()
            val heights = ArrayList<Double?>()
            for (i in 0 until legs.length()) {
                val leg = legs.getJSONObject(i)
                shape.addAll(PolylineDecoder.decode(leg.getString("shape")))
                val elevation = leg.optJSONArray("elevation")
                if (elevation != null) {
                    for (j in 0 until elevation.length()) {
                        heights.add(if (elevation.isNull(j)) null else elevation.getDouble(j))
                    }
                }
            }
            if (shape.size < 2) throw RouteParseException("El trazo de la ruta tiene menos de dos puntos")

            val change = ElevationChanges.compute(heights)
            return RouteResult(
                distanceKm = summary.getDouble("length"),
                timeSeconds = summary.getDouble("time"),
                ascentMeters = change?.ascentMeters,
                descentMeters = change?.descentMeters,
                shape = shape,
            )
        } catch (e: JSONException) {
            throw RouteParseException("Respuesta de ruta no válida", e)
        } catch (e: IllegalArgumentException) {
            throw RouteParseException("Trazo de ruta no válido", e)
        }
    }
}
