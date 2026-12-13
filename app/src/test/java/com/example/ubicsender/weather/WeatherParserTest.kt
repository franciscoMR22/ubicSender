package com.example.ubicsender.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class WeatherParserTest {

    private val response = """
        {"latitude":19.17,"longitude":-98.64,"generationtime_ms":0.1,"utc_offset_seconds":-21600,
         "timezone":"America/Mexico_City","elevation":5189.0,
         "current_units":{"time":"iso8601","temperature_2m":"°C"},
         "current":{"time":"2026-12-11T14:30","interval":900,"temperature_2m":0.9,"wind_speed_10m":3.9,"weather_code":51,"precipitation":0.03},
         "hourly_units":{"time":"iso8601"},
         "hourly":{"time":["2026-12-11T14:00","2026-12-11T15:00","2026-12-11T16:00"],
                   "temperature_2m":[1.1,0.7,-0.5],
                   "precipitation_probability":[68,88,null],
                   "precipitation":[0.0,0.1,0.2],
                   "weather_code":[3,51,51],
                   "wind_speed_10m":[3.9,4.3,4.3]},
         "daily_units":{"time":"iso8601"},
         "daily":{"time":["2026-12-11","2026-12-12"],
                  "weather_code":[51,45],
                  "temperature_2m_max":[1.7,2.6],
                  "temperature_2m_min":[-9.3,-8.2],
                  "precipitation_sum":[0.5,0.0],
                  "wind_speed_10m_max":[6.4,4.1]}}
    """.trimIndent()

    @Test
    fun parse_readsCurrentHourlyAndDaily() {
        val forecast = WeatherParser.parse(response)
        assertEquals(19.17, forecast.latitude, 1e-9)
        assertEquals(-98.64, forecast.longitude, 1e-9)
        assertEquals(CurrentWeather(0.9, 3.9, 51, 0.03), forecast.current)
        assertEquals(3, forecast.hourly.size)
        assertEquals(HourlyWeather("2026-12-11T14:00", 1.1, 68, 0.0, 3, 3.9), forecast.hourly[0])
        assertEquals(-0.5, forecast.hourly[2].temperature!!, 0.0)
        assertEquals(2, forecast.daily.size)
        assertEquals(DailyWeather("2026-12-12", 45, 2.6, -8.2, 0.0, 4.1), forecast.daily[1])
    }

    @Test
    fun parse_nullValuesBecomeNull() {
        val forecast = WeatherParser.parse(response)
        assertNull(forecast.hourly[2].precipitationProbability)
    }

    @Test
    fun parse_missingSection_throwsFormatException() {
        val withoutDaily = response.replace("\"daily\":", "\"diario\":")
        assertThrows(WeatherFormatException::class.java) { WeatherParser.parse(withoutDaily) }
        assertThrows(WeatherFormatException::class.java) { WeatherParser.parse("{}") }
    }

    @Test
    fun parse_notJson_throwsFormatException() {
        assertThrows(WeatherFormatException::class.java) { WeatherParser.parse("<html>502</html>") }
    }

    @Test
    fun parse_shortSeries_yieldsNullForMissingEntries() {
        val shortSeries = response.replace("\"wind_speed_10m\":[3.9,4.3,4.3]", "\"wind_speed_10m\":[3.9]")
        val forecast = WeatherParser.parse(shortSeries)
        assertEquals(3.9, forecast.hourly[0].windSpeed!!, 0.0)
        assertNull(forecast.hourly[2].windSpeed)
    }

    @Test
    fun errorReason_readsServiceError() {
        assertEquals(
            "Latitude must be in range of -90 to 90°. Given: 200.0.",
            WeatherParser.errorReason("""{"reason":"Latitude must be in range of -90 to 90°. Given: 200.0.","error":true}"""),
        )
        assertNull(WeatherParser.errorReason(response))
        assertNull(WeatherParser.errorReason("no es json"))
    }
}
