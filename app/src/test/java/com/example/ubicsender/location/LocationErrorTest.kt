package com.example.ubicsender.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocationErrorTest {

    @Test
    fun resolveLocationError_isNullWhenPermissionGrantedAndProviderEnabled() {
        assertNull(resolveLocationError(preciseGranted = true, providerEnabled = true))
    }

    @Test
    fun resolveLocationError_reportsPermissionWhenNotGranted() {
        assertEquals(
            LocationError.PERMISSION_DENIED,
            resolveLocationError(preciseGranted = false, providerEnabled = true),
        )
    }

    @Test
    fun resolveLocationError_reportsProviderDisabledWhenPermissionGranted() {
        assertEquals(
            LocationError.PROVIDER_DISABLED,
            resolveLocationError(preciseGranted = true, providerEnabled = false),
        )
    }

    @Test
    fun resolveLocationError_givesPrecedenceToPermission() {
        assertEquals(
            LocationError.PERMISSION_DENIED,
            resolveLocationError(preciseGranted = false, providerEnabled = false),
        )
    }

    @Test
    fun locationParameters_haveExpectedValues() {
        assertEquals(3000L, GpsLocationSource.MIN_TIME_MS)
        assertEquals(0f, GpsLocationSource.MIN_DISTANCE_M, 0f)
    }
}
