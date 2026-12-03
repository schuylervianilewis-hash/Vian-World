package com.example.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RfRadarMathTest {
    @Test
    fun strongerSignalIsDrawnCloserToRadarCenter() {
        assertTrue(RfRadarMath.radiusForRssi(-35) < RfRadarMath.radiusForRssi(-90))
    }

    @Test
    fun dotPositionsAreDeterministicAndRemainInsideRadarBounds() {
        val first = RfRadarMath.position("wifi:example", -58, 2)
        val second = RfRadarMath.position("wifi:example", -58, 2)

        assertEquals(first.first, second.first, 0.0001f)
        assertEquals(first.second, second.second, 0.0001f)
        assertTrue(first.first in 0.1f..0.9f)
        assertTrue(first.second in 0.1f..0.9f)
    }
}
