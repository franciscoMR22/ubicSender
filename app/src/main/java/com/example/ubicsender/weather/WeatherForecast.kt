package com.example.ubicsender.weather

/** Condiciones actuales. Un valor ausente en la respuesta del servicio es `null`. */
data class CurrentWeather(
    val temperature: Double?,
    val windSpeed: Double?,
    val weatherCode: Int?,
    val precipitation: Double?,
)

/** Pronóstico de una hora. [time] tiene el formato `yyyy-MM-ddTHH:mm`, en la zona horaria del punto consultado. */
data class HourlyWeather(
    val time: String,
    val temperature: Double?,
    val precipitationProbability: Int?,
    val precipitation: Double?,
    val weatherCode: Int?,
    val windSpeed: Double?,
)

/** Pronóstico de un día. [date] tiene el formato `yyyy-MM-dd`, en la zona horaria del punto consultado. */
data class DailyWeather(
    val date: String,
    val weatherCode: Int?,
    val temperatureMax: Double?,
    val temperatureMin: Double?,
    val precipitationSum: Double?,
    val windSpeedMax: Double?,
)

data class WeatherForecast(
    val latitude: Double,
    val longitude: Double,
    val current: CurrentWeather,
    val hourly: List<HourlyWeather>,
    val daily: List<DailyWeather>,
)

class WeatherFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)
