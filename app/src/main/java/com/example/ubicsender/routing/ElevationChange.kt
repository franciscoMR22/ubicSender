package com.example.ubicsender.routing

/** Ascenso y descenso acumulados, en metros. */
data class ElevationChange(val ascentMeters: Double, val descentMeters: Double)

object ElevationChanges {

    /** Valor con que Valhalla marca una altura sin dato. */
    private const val NO_DATA = -32768.0

    /**
     * Calcula el desnivel a partir de [heights]: alturas en metros, muestreadas a intervalo constante
     * y en orden de recorrido. Suma las diferencias positivas entre alturas consecutivas como ascenso y
     * las negativas, en valor absoluto, como descenso, sin filtrado. Los pares con alguna altura sin
     * dato se omiten; devuelve `null` si ningún par tiene ambas alturas.
     */
    fun compute(heights: List<Double?>): ElevationChange? {
        var ascent = 0.0
        var descent = 0.0
        var pairs = 0
        for (i in 1 until heights.size) {
            val previous = heights[i - 1]
            val current = heights[i]
            if (!hasData(previous) || !hasData(current)) continue
            val difference = current!! - previous!!
            if (difference > 0) ascent += difference else descent -= difference
            pairs++
        }
        return if (pairs == 0) null else ElevationChange(ascent, descent)
    }

    private fun hasData(height: Double?): Boolean =
        height != null && !height.isNaN() && height != NO_DATA
}
