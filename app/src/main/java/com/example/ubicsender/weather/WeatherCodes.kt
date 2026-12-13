package com.example.ubicsender.weather

/** Descripciones en español de los códigos WMO del campo `weather_code`. */
object WeatherCodes {

    private val descriptions: Map<Int, String> = mapOf(
        0 to "Cielo despejado",
        1 to "Mayormente despejado",
        2 to "Parcialmente nublado",
        3 to "Cielo cubierto",
        45 to "Niebla",
        48 to "Niebla con escarcha depositada",
        51 to "Llovizna ligera",
        53 to "Llovizna moderada",
        55 to "Llovizna densa",
        56 to "Llovizna helada ligera",
        57 to "Llovizna helada densa",
        61 to "Lluvia ligera",
        63 to "Lluvia moderada",
        65 to "Lluvia fuerte",
        66 to "Lluvia helada ligera",
        67 to "Lluvia helada fuerte",
        71 to "Nevada ligera",
        73 to "Nevada moderada",
        75 to "Nevada fuerte",
        77 to "Granos de nieve",
        80 to "Chubascos de lluvia ligeros",
        81 to "Chubascos de lluvia moderados",
        82 to "Chubascos de lluvia violentos",
        85 to "Chubascos de nieve ligeros",
        86 to "Chubascos de nieve fuertes",
        95 to "Tormenta eléctrica",
        96 to "Tormenta eléctrica con granizo ligero",
        97 to "Tormenta eléctrica fuerte",
        99 to "Tormenta eléctrica con granizo fuerte",
    )

    val knownCodes: Set<Int> get() = descriptions.keys

    /** Descripción del [code], o `null` si el código no está en la tabla o no se recibió. */
    fun describe(code: Int?): String? = code?.let { descriptions[it] }
}
