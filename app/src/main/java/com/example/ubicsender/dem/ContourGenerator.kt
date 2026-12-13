package com.example.ubicsender.dem

/** Curva de nivel: altitud en metros y vértices (longitud, latitud) en orden de recorrido. */
class ContourLine(
    val elevation: Int,
    val longitudes: DoubleArray,
    val latitudes: DoubleArray,
) {
    val size: Int get() = longitudes.size
}

/**
 * Genera curvas de nivel con equidistancia fija a partir de un [DemGrid] mediante cuadrados marchantes.
 *
 * Un nodo está «sobre» la curva de nivel L cuando su altitud es mayor o igual que L. Las celdas con algún
 * nodo sin dato no producen segmentos. Los segmentos se unen en polilíneas; las curvas cerradas repiten
 * su primer vértice al final.
 */
object ContourGenerator {

    const val DEFAULT_INTERVAL = 20

    private const val TOP = 0
    private const val RIGHT = 1
    private const val BOTTOM = 2
    private const val LEFT = 3

    /**
     * Segmentos (pares de bordes de celda) de cada configuración de nodos. El índice de configuración es
     * `a·8 + b·4 + c·2 + d`, con a = arriba-izquierda, b = arriba-derecha, c = abajo-derecha y d = abajo-izquierda.
     * Las configuraciones 5 y 10 son ambiguas y se resuelven con el valor medio de la celda.
     */
    private val SEGMENTS: Array<IntArray> = arrayOf(
        intArrayOf(),
        intArrayOf(LEFT, BOTTOM),
        intArrayOf(BOTTOM, RIGHT),
        intArrayOf(LEFT, RIGHT),
        intArrayOf(TOP, RIGHT),
        intArrayOf(), // 5: ambigua
        intArrayOf(TOP, BOTTOM),
        intArrayOf(LEFT, TOP),
        intArrayOf(LEFT, TOP),
        intArrayOf(TOP, BOTTOM),
        intArrayOf(), // 10: ambigua
        intArrayOf(TOP, RIGHT),
        intArrayOf(LEFT, RIGHT),
        intArrayOf(BOTTOM, RIGHT),
        intArrayOf(LEFT, BOTTOM),
        intArrayOf(),
    )

    /**
     * Genera las curvas de nivel de [grid] cada [interval] metros, en múltiplos de [interval].
     *
     * @param onProgress recibe la fracción procesada, entre 0 y 1.
     * @param isCancelled se consulta periódicamente; si devuelve `true`, el proceso se interrumpe con
     * [InterruptedException].
     */
    fun generate(
        grid: DemGrid,
        interval: Int = DEFAULT_INTERVAL,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): List<ContourLine> {
        require(interval > 0) { "La equidistancia debe ser positiva." }
        val width = grid.width
        val height = grid.height
        if (width < 2 || height < 2) return emptyList()

        val segmentsByLevel = HashMap<Int, SegmentList>()

        for (row in 0 until height - 1) {
            if (isCancelled()) throw InterruptedException("Generación de curvas cancelada.")
            for (column in 0 until width - 1) {
                val a = grid.value(column, row) ?: continue
                val b = grid.value(column + 1, row) ?: continue
                val c = grid.value(column + 1, row + 1) ?: continue
                val d = grid.value(column, row + 1) ?: continue

                val low = minOf(minOf(a, b), minOf(c, d))
                val high = maxOf(maxOf(a, b), maxOf(c, d))
                if (low == high) continue

                var level = firstLevelAbove(low, interval)
                while (level <= high) {
                    val index = (if (a >= level) 8 else 0) or (if (b >= level) 4 else 0) or
                        (if (c >= level) 2 else 0) or (if (d >= level) 1 else 0)
                    val list = segmentsByLevel.getOrPut(level) { SegmentList() }
                    when (index) {
                        5 -> {
                            val centerAbove = (a + b + c + d) / 4.0 >= level
                            if (centerAbove) {
                                addSegment(list, width, column, row, TOP, LEFT)
                                addSegment(list, width, column, row, BOTTOM, RIGHT)
                            } else {
                                addSegment(list, width, column, row, TOP, RIGHT)
                                addSegment(list, width, column, row, LEFT, BOTTOM)
                            }
                        }

                        10 -> {
                            val centerAbove = (a + b + c + d) / 4.0 >= level
                            if (centerAbove) {
                                addSegment(list, width, column, row, TOP, RIGHT)
                                addSegment(list, width, column, row, LEFT, BOTTOM)
                            } else {
                                addSegment(list, width, column, row, LEFT, TOP)
                                addSegment(list, width, column, row, BOTTOM, RIGHT)
                            }
                        }

                        else -> {
                            val edges = SEGMENTS[index]
                            if (edges.isNotEmpty()) addSegment(list, width, column, row, edges[0], edges[1])
                        }
                    }
                    level += interval
                }
            }
            onProgress((row + 1).toFloat() / (height - 1) * 0.5f)
        }

        val lines = ArrayList<ContourLine>()
        val levels = segmentsByLevel.keys.sorted()
        for ((done, level) in levels.withIndex()) {
            if (isCancelled()) throw InterruptedException("Generación de curvas cancelada.")
            val list = segmentsByLevel.getValue(level)
            for (chain in joinSegments(list)) {
                lines.add(toLine(grid, level, chain))
            }
            onProgress(0.5f + (done + 1).toFloat() / levels.size * 0.5f)
        }
        return lines
    }

    /** Menor múltiplo de [interval] estrictamente mayor que [value]. */
    private fun firstLevelAbove(value: Int, interval: Int): Int = Math.floorDiv(value, interval) * interval + interval

    /** Identificador único del borde de celda [edge] de la celda ([column], [row]). */
    private fun edgeId(width: Int, column: Int, row: Int, edge: Int): Long {
        val horizontal = edge == TOP || edge == BOTTOM
        val edgeRow = if (edge == BOTTOM) row + 1 else row
        val edgeColumn = if (edge == RIGHT) column + 1 else column
        return 2L * (edgeRow.toLong() * width + edgeColumn) + if (horizontal) 0 else 1
    }

    private fun addSegment(list: SegmentList, width: Int, column: Int, row: Int, from: Int, to: Int) {
        list.add(edgeId(width, column, row, from), edgeId(width, column, row, to))
    }

    /**
     * Une los segmentos de un nivel en cadenas de identificadores de borde. Cada borde pertenece como
     * máximo a dos segmentos, por lo que las cadenas son abiertas o cerradas sin ramificaciones.
     */
    private fun joinSegments(list: SegmentList): List<LongArray> {
        val count = list.size
        val first = HashMap<Long, Int>(count * 2)
        val second = HashMap<Long, Int>(count)
        for (i in 0 until count) {
            for (edge in longArrayOf(list.from(i), list.to(i))) {
                if (first.putIfAbsent(edge, i) != null) second[edge] = i
            }
        }

        val visited = BooleanArray(count)
        val chains = ArrayList<LongArray>()

        fun other(edge: Long, segment: Int): Int {
            val a = first[edge] ?: return -1
            if (a != segment) return a
            return second[edge] ?: -1
        }

        fun walk(start: Int, startEdge: Long): LongArray {
            val chain = ArrayList<Long>()
            chain.add(startEdge)
            var segment = start
            var entering = startEdge
            while (segment != -1 && !visited[segment]) {
                visited[segment] = true
                val leaving = if (list.from(segment) == entering) list.to(segment) else list.from(segment)
                chain.add(leaving)
                entering = leaving
                segment = other(leaving, segment)
            }
            return chain.toLongArray()
        }

        // Cadenas abiertas: se inician en un borde que pertenece a un solo segmento.
        for (i in 0 until count) {
            if (visited[i]) continue
            val a = list.from(i)
            val b = list.to(i)
            if (second[a] == null) chains.add(walk(i, a))
            else if (second[b] == null) chains.add(walk(i, b))
        }
        // Cadenas cerradas: el resto de segmentos.
        for (i in 0 until count) {
            if (!visited[i]) chains.add(walk(i, list.from(i)))
        }
        return chains
    }

    /** Convierte una cadena de bordes en vértices geográficos, interpolando la posición de [level] en cada borde. */
    private fun toLine(grid: DemGrid, level: Int, chain: LongArray): ContourLine {
        val longitudes = DoubleArray(chain.size)
        val latitudes = DoubleArray(chain.size)
        for ((i, id) in chain.withIndex()) {
            val horizontal = id % 2L == 0L
            val cell = id / 2L
            val row = (cell / grid.width).toInt()
            val column = (cell % grid.width).toInt()
            val v0 = grid.value(column, row)!!.toDouble()
            val v1 = (if (horizontal) grid.value(column + 1, row) else grid.value(column, row + 1))!!.toDouble()
            val t = if (v1 == v0) 0.0 else (level - v0) / (v1 - v0)
            val x = if (horizontal) column + t else column.toDouble()
            val y = if (horizontal) row.toDouble() else row + t
            longitudes[i] = grid.longitudeAt(x)
            latitudes[i] = grid.latitudeAt(y)
        }
        return ContourLine(level, longitudes, latitudes)
    }

    private class SegmentList {
        private var data = LongArray(64)
        var size = 0
            private set

        fun add(from: Long, to: Long) {
            if (size * 2 + 2 > data.size) data = data.copyOf(data.size * 2)
            data[size * 2] = from
            data[size * 2 + 1] = to
            size++
        }

        fun from(index: Int): Long = data[index * 2]

        fun to(index: Int): Long = data[index * 2 + 1]
    }
}
