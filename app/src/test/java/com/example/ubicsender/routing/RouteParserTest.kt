package com.example.ubicsender.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteParserTest {

    private val shape = listOf(
        RoutePoint(19.2106, -98.7365),
        RoutePoint(19.2000, -98.7000),
        RoutePoint(19.1667, -98.6379),
    )

    private fun response(
        length: Double = 17.26,
        time: Double = 22404.0,
        elevation: String = "[2707.2, 2750.0, 2740.0, 2800.0]",
        encodedShape: String = PolylineTestEncoder.encode(shape),
    ): String = """
        {"trip":{"status_message":"Found route between points","summary":{"length":$length,"time":$time},
        "legs":[{"elevation_interval":30.0,"elevation":$elevation,"shape":"${encodedShape.replace("\\", "\\\\")}",
        "summary":{"length":$length,"time":$time},"maneuvers":[]}]}}
    """.trimIndent()

    @Test
    fun parse_readsDistanceTimeAndShape() {
        val result = RouteParser.parse(response())

        assertEquals(17.26, result.distanceKm, 1e-9)
        assertEquals(22404.0, result.timeSeconds, 1e-9)
        assertEquals(shape.size, result.shape.size)
        assertEquals(shape[1].latitude, result.shape[1].latitude, 1e-9)
        assertEquals(shape[1].longitude, result.shape[1].longitude, 1e-9)
    }

    @Test
    fun parse_computesAscentAndDescentFromTheHeights() {
        val result = RouteParser.parse(response())

        assertEquals(42.8 + 60.0, result.ascentMeters!!, 1e-9)
        assertEquals(10.0, result.descentMeters!!, 1e-9)
    }

    @Test
    fun parse_withoutHeightsLeavesTheElevationChangeUndefined() {
        val result = RouteParser.parse(response(elevation = "[]"))

        assertNull(result.ascentMeters)
        assertNull(result.descentMeters)
    }

    @Test
    fun parse_nullHeightsAreSkipped() {
        val result = RouteParser.parse(response(elevation = "[100.0, null, 200.0, 230.0]"))

        assertEquals(30.0, result.ascentMeters!!, 1e-9)
        assertEquals(0.0, result.descentMeters!!, 1e-9)
    }

    @Test
    fun parse_concatenatesTheLegs() {
        val first = PolylineTestEncoder.encode(shape.take(2))
        val second = PolylineTestEncoder.encode(shape.drop(1))
        val json = """
            {"trip":{"summary":{"length":3.0,"time":600.0},"legs":[
            {"elevation":[100.0,110.0],"shape":"${first.replace("\\", "\\\\")}"},
            {"elevation":[120.0,125.0],"shape":"${second.replace("\\", "\\\\")}"}]}}
        """.trimIndent()

        val result = RouteParser.parse(json)

        assertEquals(4, result.shape.size)
        assertEquals(25.0, result.ascentMeters!!, 1e-9)
    }

    @Test(expected = RouteParseException::class)
    fun parse_rejectsTextThatIsNotJson() {
        RouteParser.parse("no es json")
    }

    @Test(expected = RouteParseException::class)
    fun parse_rejectsAResponseWithoutTrip() {
        RouteParser.parse("""{"error_code":171,"error":"No suitable edges near location"}""")
    }

    @Test(expected = RouteParseException::class)
    fun parse_rejectsAShapeWithFewerThanTwoPoints() {
        RouteParser.parse(response(encodedShape = PolylineTestEncoder.encode(shape.take(1))))
    }
}
