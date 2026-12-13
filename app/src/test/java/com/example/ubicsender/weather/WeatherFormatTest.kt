package com.example.ubicsender.weather

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherFormatTest {

    @Test
    fun hour_extractsTimeOfDay() {
        assertEquals("14:00", WeatherFormat.hour("2026-12-11T14:00"))
        assertEquals("00:00", WeatherFormat.hour("2026-12-12T00:00"))
        assertEquals("sin formato", WeatherFormat.hour("sin formato"))
    }

    @Test
    fun day_showsWeekdayAndDayMonth() {
        // 11 de diciembre de 2026 es viernes.
        assertEquals("vie 11-12", WeatherFormat.day("2026-12-11").lowercase().replace(".", ""))
        assertEquals("fecha rara", WeatherFormat.day("fecha rara"))
    }

    @Test
    fun number_usesOneDecimalAndPoint() {
        assertEquals("0.9", WeatherFormat.number(0.9))
        assertEquals("-9.3", WeatherFormat.number(-9.3))
        assertEquals("12.0", WeatherFormat.number(12.0))
    }
}
