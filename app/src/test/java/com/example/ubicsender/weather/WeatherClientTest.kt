package com.example.ubicsender.weather

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class WeatherClientTest {

    private val validBody = """
        {"latitude":19.17,"longitude":-98.64,
         "current":{"temperature_2m":1.0,"wind_speed_10m":2.0,"weather_code":3,"precipitation":0.0},
         "hourly":{"time":["2026-12-11T14:00"],"temperature_2m":[1.0],"precipitation_probability":[10],
                   "precipitation":[0.0],"weather_code":[3],"wind_speed_10m":[2.0]},
         "daily":{"time":["2026-12-11"],"weather_code":[3],"temperature_2m_max":[2.0],"temperature_2m_min":[-3.0],
                  "precipitation_sum":[0.0],"wind_speed_10m_max":[5.0]}}
    """.trimIndent()

    private fun fetchWith(get: (String) -> HttpResponse): WeatherResult =
        runBlocking { WeatherClient(get).fetch(19.1762506, -98.6406398) }

    @Test
    fun buildUrl_hasSpecParameters() {
        val url = WeatherClient.buildUrl(19.1762506, -98.6406398)
        assertTrue(url.startsWith("https://api.open-meteo.com/v1/forecast?"))
        assertTrue(url.contains("latitude=19.17625"))
        assertTrue(url.contains("longitude=-98.64064"))
        assertTrue(url.contains("current=temperature_2m,wind_speed_10m,weather_code,precipitation"))
        assertTrue(url.contains("hourly=temperature_2m,precipitation_probability,precipitation,weather_code,wind_speed_10m"))
        assertTrue(url.contains("forecast_hours=24"))
        assertTrue(url.contains("daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,wind_speed_10m_max"))
        assertTrue(url.contains("forecast_days=7"))
        assertTrue(url.contains("timezone=auto"))
    }

    @Test
    fun buildUrl_usesDecimalPointRegardlessOfLocale() {
        val previous = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertTrue(WeatherClient.buildUrl(19.5, -98.5).contains("latitude=19.50000"))
        } finally {
            java.util.Locale.setDefault(previous)
        }
    }

    @Test
    fun fetch_success_returnsForecast() {
        val result = fetchWith { HttpResponse(200, validBody) }
        assertTrue(result is WeatherResult.Success)
        assertEquals(3, (result as WeatherResult.Success).forecast.current.weatherCode)
    }

    @Test
    fun fetch_noConnectionExceptions_mapToNoConnection() {
        for (e in listOf<IOException>(UnknownHostException("x"), ConnectException("x"), SocketTimeoutException("x"))) {
            val result = fetchWith { throw e }
            assertEquals(WeatherResult.Failure(WeatherError.NO_CONNECTION), result)
        }
    }

    @Test
    fun fetch_otherIoFailure_mapsToService() {
        assertEquals(
            WeatherResult.Failure(WeatherError.SERVICE),
            fetchWith { throw IOException("conexión interrumpida") },
        )
    }

    @Test
    fun fetch_httpError_mapsToService() {
        assertEquals(
            WeatherResult.Failure(WeatherError.SERVICE),
            fetchWith { HttpResponse(400, """{"reason":"x","error":true}""") },
        )
        assertEquals(WeatherResult.Failure(WeatherError.SERVICE), fetchWith { HttpResponse(500, "") })
    }

    @Test
    fun fetch_malformedBody_mapsToInvalidResponse() {
        assertEquals(WeatherResult.Failure(WeatherError.INVALID_RESPONSE), fetchWith { HttpResponse(200, "<html/>") })
        assertEquals(WeatherResult.Failure(WeatherError.INVALID_RESPONSE), fetchWith { HttpResponse(200, "{}") })
    }
}
