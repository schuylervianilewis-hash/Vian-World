package com.example.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class RfRadarSweepMathTest {
    @Test
    fun sweepStartsAtZeroDegrees() {
        assertEquals(0f, rfRadarSweepAngle(0L), 0.0001f)
    }

    @Test
    fun sweepReachesHalfTurnAfterHalfDuration() {
        assertEquals(180f, rfRadarSweepAngle(1_300_000_000L), 0.0001f)
    }

    @Test
    fun sweepWrapsAtFullDuration() {
        assertEquals(0f, rfRadarSweepAngle(2_600_000_000L), 0.0001f)
    }

    @Test
    fun negativeElapsedTimeIsClampedToStart() {
        assertEquals(0f, rfRadarSweepAngle(-1L), 0.0001f)
    }
}
