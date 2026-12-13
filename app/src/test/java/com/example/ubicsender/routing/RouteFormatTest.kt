package com.example.ubicsender.routing

import org.junit.Assert.assertEquals
import org.junit.Test

class RouteFormatTest {

    @Test
    fun distance_usesTwoDecimalsAndKilometers() {
        assertEquals("17.26 km", RouteFormat.distance(17.2634))
        assertEquals("0.50 km", RouteFormat.distance(0.5))
    }

    @Test
    fun duration_underAnHourShowsOnlyMinutes() {
        assertEquals("45 min", RouteFormat.duration(45 * 60.0))
        assertEquals("0 min", RouteFormat.duration(10.0))
    }

    @Test
    fun duration_overAnHourShowsHoursAndPaddedMinutes() {
        assertEquals("2 h 05 min", RouteFormat.duration(125 * 60.0))
        assertEquals("6 h 13 min", RouteFormat.duration(22404.0))
        assertEquals("1 h 00 min", RouteFormat.duration(3600.0))
    }

    @Test
    fun duration_roundsToTheNearestMinute() {
        assertEquals("2 min", RouteFormat.duration(100.0))
        assertEquals("1 min", RouteFormat.duration(89.0))
    }

    @Test
    fun meters_roundsToWholeMeters() {
        assertEquals("2399 m", RouteFormat.meters(2398.6))
        assertEquals("0 m", RouteFormat.meters(0.0))
    }

    @Test
    fun coordinates_usesFiveDecimals() {
        assertEquals("19.18267, -98.64472", RouteFormat.coordinates(RoutePoint(19.182673, -98.644718)))
    }
}
