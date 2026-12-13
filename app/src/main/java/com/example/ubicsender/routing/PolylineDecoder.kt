package com.example.ubicsender.routing

object PolylineDecoder {

    /** Dígitos decimales con que Valhalla codifica el trazo de una ruta. */
    const val VALHALLA_PRECISION = 6

    /**
     * Decodifica [encoded] con [precision] dígitos decimales. Cada punto se codifica como la diferencia
     * de latitud y de longitud, en ese orden, respecto al punto anterior.
     *
     * @throws IllegalArgumentException si el texto termina en medio de un valor.
     */
    fun decode(encoded: String, precision: Int = VALHALLA_PRECISION): List<RoutePoint> {
        val factor = Math.pow(10.0, precision.toDouble())
        val points = ArrayList<RoutePoint>()
        var index = 0
        var latitude = 0L
        var longitude = 0L

        while (index < encoded.length) {
            val latitudeDelta = readValue(encoded, index)
            index = latitudeDelta.next
            val longitudeDelta = readValue(encoded, index)
            index = longitudeDelta.next
            latitude += latitudeDelta.value
            longitude += longitudeDelta.value
            points.add(RoutePoint(latitude / factor, longitude / factor))
        }
        return points
    }

    private class Value(val value: Long, val next: Int)

    private fun readValue(encoded: String, start: Int): Value {
        var index = start
        var result = 0L
        var shift = 0
        while (true) {
            require(index < encoded.length) { "Polilínea incompleta" }
            val chunk = encoded[index++].code - 63
            result = result or ((chunk and 0x1F).toLong() shl shift)
            shift += 5
            if (chunk < 0x20) break
        }
        val value = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        return Value(value, index)
    }
}
