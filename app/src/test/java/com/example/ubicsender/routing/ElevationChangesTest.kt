package com.example.ubicsender.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ElevationChangesTest {

    @Test
    fun compute_sumsPositiveAndNegativeDifferencesSeparately() {
        val change = ElevationChanges.compute(listOf(100.0, 130.0, 120.0, 150.0, 140.0, 140.0))

        assertNotNull(change)
        assertEquals(60.0, change!!.ascentMeters, 1e-9)
        assertEquals(20.0, change.descentMeters, 1e-9)
    }

    @Test
    fun compute_monotonicClimbHasNoDescent() {
        val change = ElevationChanges.compute(listOf(2700.0, 2750.0, 2800.0))!!

        assertEquals(100.0, change.ascentMeters, 1e-9)
        assertEquals(0.0, change.descentMeters, 1e-9)
    }

    @Test
    fun compute_appliesNoFilteringToSmallDifferences() {
        val change = ElevationChanges.compute(listOf(100.0, 100.5, 100.0, 100.5))!!

        assertEquals(1.0, change.ascentMeters, 1e-9)
        assertEquals(0.5, change.descentMeters, 1e-9)
    }

    @Test
    fun compute_skipsPairsWithMissingHeights() {
        val change = ElevationChanges.compute(listOf(100.0, null, 300.0, 310.0, -32768.0, 320.0))!!

        assertEquals(10.0, change.ascentMeters, 1e-9)
        assertEquals(0.0, change.descentMeters, 1e-9)
    }

    @Test
    fun compute_isNullWithoutAPairOfHeights() {
        assertNull(ElevationChanges.compute(emptyList()))
        assertNull(ElevationChanges.compute(listOf(100.0)))
        assertNull(ElevationChanges.compute(listOf(100.0, null, 120.0)))
    }
}
