package com.example.ubicsender.dem

/** Simplificación de curvas de nivel con el algoritmo de Douglas-Peucker. */
object LineSimplifier {

    /**
     * Devuelve [line] sin los vértices cuya distancia a la línea simplificada no supera [toleranceDegrees]
     * (distancia plana en grados). El primer y el último vértice se conservan siempre, por lo que las curvas
     * que continúan en una franja contigua conservan su punto de unión.
     */
    fun simplify(line: ContourLine, toleranceDegrees: Double): ContourLine {
        val count = line.size
        if (count <= 2) return line

        val keep = BooleanArray(count)
        keep[0] = true
        keep[count - 1] = true

        val pending = ArrayDeque<IntArray>()
        pending.addLast(intArrayOf(0, count - 1))
        while (pending.isNotEmpty()) {
            val (first, last) = pending.removeLast()
            var farthest = -1
            var farthestDistance = toleranceDegrees
            for (i in first + 1 until last) {
                val distance = distanceToSegment(line, i, first, last)
                if (distance > farthestDistance) {
                    farthestDistance = distance
                    farthest = i
                }
            }
            if (farthest != -1) {
                keep[farthest] = true
                pending.addLast(intArrayOf(first, farthest))
                pending.addLast(intArrayOf(farthest, last))
            }
        }

        val kept = keep.count { it }
        if (kept == count) return line
        val longitudes = DoubleArray(kept)
        val latitudes = DoubleArray(kept)
        var next = 0
        for (i in 0 until count) {
            if (keep[i]) {
                longitudes[next] = line.longitudes[i]
                latitudes[next] = line.latitudes[i]
                next++
            }
        }
        return ContourLine(line.elevation, longitudes, latitudes)
    }

    /** Distancia plana del vértice [point] al segmento entre los vértices [start] y [end]. */
    private fun distanceToSegment(line: ContourLine, point: Int, start: Int, end: Int): Double {
        val px = line.longitudes[point]
        val py = line.latitudes[point]
        val ax = line.longitudes[start]
        val ay = line.latitudes[start]
        val dx = line.longitudes[end] - ax
        val dy = line.latitudes[end] - ay
        val lengthSquared = dx * dx + dy * dy
        val t = if (lengthSquared == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        val cx = ax + t * dx
        val cy = ay + t * dy
        return Math.hypot(px - cx, py - cy)
    }
}
