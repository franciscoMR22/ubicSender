package com.example.ubicsender.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolylineDecoderTest {

    @Test
    fun decode_knownPrecision5Polyline() {
        val points = PolylineDecoder.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@", precision = 5)

        assertEquals(3, points.size)
        assertEquals(38.5, points[0].latitude, 1e-9)
        assertEquals(-120.2, points[0].longitude, 1e-9)
        assertEquals(40.7, points[1].latitude, 1e-9)
        assertEquals(-120.95, points[1].longitude, 1e-9)
        assertEquals(43.252, points[2].latitude, 1e-9)
        assertEquals(-126.453, points[2].longitude, 1e-9)
    }

    @Test
    fun decode_roundTripPrecision6() {
        val original = listOf(
            RoutePoint(19.210600, -98.736500),
            RoutePoint(19.200123, -98.700456),
            RoutePoint(19.166666, -98.637935),
            RoutePoint(19.176251, -98.640640),
        )

        val decoded = PolylineDecoder.decode(PolylineTestEncoder.encode(original))

        assertEquals(original.size, decoded.size)
        original.zip(decoded).forEach { (expected, actual) ->
            assertEquals(expected.latitude, actual.latitude, 1e-9)
            assertEquals(expected.longitude, actual.longitude, 1e-9)
        }
    }

    @Test
    fun decode_emptyTextGivesNoPoints() {
        assertTrue(PolylineDecoder.decode("").isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun decode_truncatedTextIsRejected() {
        val encoded = PolylineTestEncoder.encode(listOf(RoutePoint(19.2106, -98.7365)))

        PolylineDecoder.decode(encoded.dropLast(1))
    }
}
