package com.example.ubicsender.routing

import com.valhalla.valhalla.ErrorResponse
import com.valhalla.valhalla.ValhallaException
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteEngineTest {

    private fun internal(code: Int) = ValhallaException.Internal(ErrorResponse(code, "mensaje"))

    @Test
    fun errorFor_noSuitableEdgesMeansNoRoute() {
        assertEquals(RouteError.NO_ROUTE, RouteEngine.errorFor(internal(171)))
    }

    @Test
    fun errorFor_otherCodesAreEngineErrors() {
        assertEquals(RouteError.ENGINE, RouteEngine.errorFor(internal(100)))
        assertEquals(RouteError.ENGINE, RouteEngine.errorFor(internal(442)))
        assertEquals(RouteError.ENGINE, RouteEngine.errorFor(internal(-1)))
    }
}
