package com.example.ubicsender.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.Locale

enum class WeatherError {
    /** Servidor no alcanzable: sin resolución de nombre, sin ruta, conexión rechazada o tiempo de espera agotado. */
    NO_CONNECTION,

    /** Respuesta HTTP fuera de 200-299 o error de E/S distinto de los anteriores. */
    SERVICE,

    INVALID_RESPONSE,
}

sealed interface WeatherResult {
    data class Success(val forecast: WeatherForecast) : WeatherResult
    data class Failure(val error: WeatherError) : WeatherResult
}

data class HttpResponse(val status: Int, val body: String)

/**
 * Cliente de la API de pronóstico de Open-Meteo.
 *
 * @param httpGet obtiene la respuesta HTTP de una URL; por defecto usa [HttpURLConnection].
 */
class WeatherClient(private val httpGet: (String) -> HttpResponse = ::defaultHttpGet) {

    /**
     * Se ejecuta en `Dispatchers.IO`.
     * Los fallos de red, de servicio y de formato se devuelven como [WeatherResult.Failure].
     */
    suspend fun fetch(latitude: Double, longitude: Double): WeatherResult = withContext(Dispatchers.IO) {
        val response = try {
            httpGet(buildUrl(latitude, longitude))
        } catch (e: UnknownHostException) {
            return@withContext WeatherResult.Failure(WeatherError.NO_CONNECTION)
        } catch (e: SocketTimeoutException) {
            return@withContext WeatherResult.Failure(WeatherError.NO_CONNECTION)
        } catch (e: NoRouteToHostException) {
            return@withContext WeatherResult.Failure(WeatherError.NO_CONNECTION)
        } catch (e: java.net.ConnectException) {
            return@withContext WeatherResult.Failure(WeatherError.NO_CONNECTION)
        } catch (e: IOException) {
            return@withContext WeatherResult.Failure(WeatherError.SERVICE)
        }
        if (response.status !in 200..299) {
            return@withContext WeatherResult.Failure(WeatherError.SERVICE)
        }
        try {
            WeatherResult.Success(WeatherParser.parse(response.body))
        } catch (e: WeatherFormatException) {
            WeatherResult.Failure(WeatherError.INVALID_RESPONSE)
        }
    }

    companion object {
        private const val ENDPOINT = "https://api.open-meteo.com/v1/forecast"
        private const val TIMEOUT_MILLIS = 15_000

        /**
         * URL de la consulta: condiciones actuales, 24 horas de pronóstico horario y 7 días de pronóstico
         * diario. Con `timezone=auto`, las horas y fechas de la respuesta están en la zona horaria del punto.
         */
        fun buildUrl(latitude: Double, longitude: Double): String {
            val lat = String.format(Locale.US, "%.5f", latitude)
            val lon = String.format(Locale.US, "%.5f", longitude)
            return "$ENDPOINT?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,wind_speed_10m,weather_code,precipitation" +
                "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,wind_speed_10m" +
                "&forecast_hours=24" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,wind_speed_10m_max" +
                "&forecast_days=7" +
                "&timezone=auto"
        }

        private fun defaultHttpGet(url: String): HttpResponse {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MILLIS
                connection.readTimeout = TIMEOUT_MILLIS
                connection.requestMethod = "GET"
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                return HttpResponse(status, body)
            } finally {
                connection.disconnect()
            }
        }
    }
}
