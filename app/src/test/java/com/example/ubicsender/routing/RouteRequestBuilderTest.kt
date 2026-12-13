package com.example.ubicsender.routing

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteRequestBuilderTest {

    private val origin = RoutePoint(19.2106, -98.7365)
    private val destination = RoutePoint(19.1666662, -98.6379352)

    @Test
    fun build_requestsAPedestrianRouteWithHeightsEvery30Meters() {
        val request = JSONObject(RouteRequestBuilder.build(origin, destination))

        assertEquals("pedestrian", request.getString("costing"))
        assertEquals(30, request.getInt("elevation_interval"))
        assertEquals("kilometers", request.getString("units"))
    }

    @Test
    fun build_listsOriginThenDestination() {
        val locations = JSONObject(RouteRequestBuilder.build(origin, destination)).getJSONArray("locations")

        assertEquals(2, locations.length())
        assertEquals(19.2106, locations.getJSONObject(0).getDouble("lat"), 1e-9)
        assertEquals(-98.7365, locations.getJSONObject(0).getDouble("lon"), 1e-9)
        assertEquals(19.1666662, locations.getJSONObject(1).getDouble("lat"), 1e-9)
        assertEquals(-98.6379352, locations.getJSONObject(1).getDouble("lon"), 1e-9)
    }
}
