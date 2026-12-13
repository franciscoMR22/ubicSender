package com.example.ubicsender.routing

import kotlin.math.roundToLong

/** Inverso de [PolylineDecoder], para construir polilíneas de prueba. */
object PolylineTestEncoder {

    fun encode(points: List<RoutePoint>, precision: Int = PolylineDecoder.VALHALLA_PRECISION): String {
        val factor = Math.pow(10.0, precision.toDouble())
        val builder = StringBuilder()
        var previousLatitude = 0L
        var previousLongitude = 0L
        for (point in points) {
            val latitude = (point.latitude * factor).roundToLong()
            val longitude = (point.longitude * factor).roundToLong()
            writeValue(builder, latitude - previousLatitude)
            writeValue(builder, longitude - previousLongitude)
            previousLatitude = latitude
            previousLongitude = longitude
        }
        return builder.toString()
    }

    private fun writeValue(builder: StringBuilder, value: Long) {
        var remaining = if (value < 0) (value shl 1).inv() else value shl 1
        while (remaining >= 0x20) {
            builder.append((((remaining and 0x1F) or 0x20) + 63).toInt().toChar())
            remaining = remaining shr 5
        }
        builder.append((remaining + 63).toInt().toChar())
    }
}
