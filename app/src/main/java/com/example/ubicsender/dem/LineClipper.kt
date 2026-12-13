package com.example.ubicsender.dem

object LineClipper {

    /**
     * Devuelve las partes de [line] contenidas en el rectángulo [west], [south], [east], [north], bordes
     * incluidos. Una curva que sale y vuelve a entrar al rectángulo produce varias partes. Los puntos de corte
     * se calculan sobre el borde del rectángulo, por lo que dos rectángulos contiguos obtienen el mismo punto
     * sobre su borde común. Las partes con menos de 2 vértices distintos se omiten.
     */
    fun clip(line: ContourLine, west: Double, south: Double, east: Double, north: Double): List<ContourLine> {
        val parts = ArrayList<ContourLine>()
        val xs = ArrayList<Double>()
        val ys = ArrayList<Double>()

        fun flush() {
            if (xs.size >= 2) {
                parts.add(ContourLine(line.elevation, xs.toDoubleArray(), ys.toDoubleArray()))
            }
            xs.clear()
            ys.clear()
        }

        val range = DoubleArray(2)
        for (i in 0 until line.size - 1) {
            val x0 = line.longitudes[i]
            val y0 = line.latitudes[i]
            val x1 = line.longitudes[i + 1]
            val y1 = line.latitudes[i + 1]
            if (!clipSegment(x0, y0, x1, y1, west, south, east, north, range) || range[0] == range[1]) {
                flush()
                continue
            }
            val dx = x1 - x0
            val dy = y1 - y0
            if (xs.isEmpty()) {
                xs.add(x0 + range[0] * dx)
                ys.add(y0 + range[0] * dy)
            }
            if (range[1] == 1.0) {
                xs.add(x1)
                ys.add(y1)
            } else {
                xs.add(x0 + range[1] * dx)
                ys.add(y0 + range[1] * dy)
                flush()
            }
        }
        flush()
        return parts
    }

    /**
     * Recorta el segmento (x0, y0)–(x1, y1) con el método de Liang-Barsky. Devuelve `false` si queda fuera del
     * rectángulo; si no, escribe en [range] los parámetros de entrada y de salida, entre 0 y 1.
     */
    private fun clipSegment(
        x0: Double,
        y0: Double,
        x1: Double,
        y1: Double,
        west: Double,
        south: Double,
        east: Double,
        north: Double,
        range: DoubleArray,
    ): Boolean {
        var t0 = 0.0
        var t1 = 1.0
        val dx = x1 - x0
        val dy = y1 - y0
        val p = doubleArrayOf(-dx, dx, -dy, dy)
        val q = doubleArrayOf(x0 - west, east - x0, y0 - south, north - y0)
        for (k in 0 until 4) {
            if (p[k] == 0.0) {
                if (q[k] < 0.0) return false
            } else {
                val r = q[k] / p[k]
                if (p[k] < 0.0) {
                    if (r > t1) return false
                    if (r > t0) t0 = r
                } else {
                    if (r < t0) return false
                    if (r < t1) t1 = r
                }
            }
        }
        range[0] = t0
        range[1] = t1
        return true
    }
}
