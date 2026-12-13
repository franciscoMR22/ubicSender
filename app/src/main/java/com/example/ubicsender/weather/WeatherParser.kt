package com.example.ubicsender.weather

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object WeatherParser {

    /**
     * Convierte [json] en un [WeatherForecast]. Un valor `null`, o un índice fuera de una serie más
     * corta que `time`, se interpreta como dato ausente (`null`).
     *
     * @throws WeatherFormatException si el texto no es JSON o falta alguna sección o serie requerida.
     */
    fun parse(json: String): WeatherForecast {
        try {
            val root = JSONObject(json)
            val current = root.requireObject("current")
            val hourly = root.requireObject("hourly")
            val daily = root.requireObject("daily")

            val hourlyTimes = hourly.requireArray("time")
            val hourlyTemperature = hourly.requireArray("temperature_2m")
            val hourlyProbability = hourly.requireArray("precipitation_probability")
            val hourlyPrecipitation = hourly.requireArray("precipitation")
            val hourlyCode = hourly.requireArray("weather_code")
            val hourlyWind = hourly.requireArray("wind_speed_10m")

            val dailyDates = daily.requireArray("time")
            val dailyCode = daily.requireArray("weather_code")
            val dailyMax = daily.requireArray("temperature_2m_max")
            val dailyMin = daily.requireArray("temperature_2m_min")
            val dailySum = daily.requireArray("precipitation_sum")
            val dailyWind = daily.requireArray("wind_speed_10m_max")

            return WeatherForecast(
                latitude = root.getDouble("latitude"),
                longitude = root.getDouble("longitude"),
                current = CurrentWeather(
                    temperature = current.doubleOrNull("temperature_2m"),
                    windSpeed = current.doubleOrNull("wind_speed_10m"),
                    weatherCode = current.intOrNull("weather_code"),
                    precipitation = current.doubleOrNull("precipitation"),
                ),
                hourly = (0 until hourlyTimes.length()).map { i ->
                    HourlyWeather(
                        time = hourlyTimes.getString(i),
                        temperature = hourlyTemperature.doubleOrNull(i),
                        precipitationProbability = hourlyProbability.intOrNull(i),
                        precipitation = hourlyPrecipitation.doubleOrNull(i),
                        weatherCode = hourlyCode.intOrNull(i),
                        windSpeed = hourlyWind.doubleOrNull(i),
                    )
                },
                daily = (0 until dailyDates.length()).map { i ->
                    DailyWeather(
                        date = dailyDates.getString(i),
                        weatherCode = dailyCode.intOrNull(i),
                        temperatureMax = dailyMax.doubleOrNull(i),
                        temperatureMin = dailyMin.doubleOrNull(i),
                        precipitationSum = dailySum.doubleOrNull(i),
                        windSpeedMax = dailyWind.doubleOrNull(i),
                    )
                },
            )
        } catch (e: JSONException) {
            throw WeatherFormatException("Respuesta del servicio de clima no válida: ${e.message}", e)
        }
    }

    /** Motivo de error informado por el servicio (`{"error":true,"reason":"..."}`), o `null` si [json] no lo trae. */
    fun errorReason(json: String): String? = try {
        val root = JSONObject(json)
        if (root.optBoolean("error", false)) root.optString("reason").takeIf { it.isNotEmpty() } else null
    } catch (e: JSONException) {
        null
    }

    private fun JSONObject.requireObject(name: String): JSONObject =
        optJSONObject(name) ?: throw JSONException("Falta la sección «$name»")

    private fun JSONObject.requireArray(name: String): JSONArray =
        optJSONArray(name) ?: throw JSONException("Falta la serie «$name»")

    private fun JSONObject.doubleOrNull(name: String): Double? =
        if (isNull(name)) null else getDouble(name)

    private fun JSONObject.intOrNull(name: String): Int? =
        if (isNull(name)) null else getInt(name)

    private fun JSONArray.doubleOrNull(index: Int): Double? =
        if (index >= length() || isNull(index)) null else getDouble(index)

    private fun JSONArray.intOrNull(index: Int): Int? =
        if (index >= length() || isNull(index)) null else getInt(index)
}
