package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetSpeedManagerTest {
    @Test
    fun combinesUploadAndDownloadBeforeFormattingTheIndicatorValue() {
        val speed = NetSpeedManager.createSpeedData(
            downBytesPerSec = 12L * 1024L,
            upBytesPerSec = 3L * 1024L
        )

        assertEquals(12L * 1024L, speed.downBytesPerSec)
        assertEquals(3L * 1024L, speed.upBytesPerSec)
        assertEquals(15L * 1024L, speed.totalBytesPerSec)
        assertEquals("12", speed.downValue)
        assertEquals("3", speed.upValue)
        assertEquals("15", speed.totalValue)
        assertEquals("kB/s", speed.totalUnit)
        assertEquals("12 kB/s", speed.downFormatted)
        assertEquals("3 kB/s", speed.upFormatted)
    }

    @Test
    fun combinedRateUsesMegabytesWhenTheTotalCrossesTheExistingThreshold() {
        val speed = NetSpeedManager.createSpeedData(
            downBytesPerSec = 900L * 1024L,
            upBytesPerSec = 200L * 1024L
        )

        assertEquals("1.1", speed.totalValue)
        assertEquals("MB/s", speed.totalUnit)
    }

    @Test
    fun combinedRateSaturatesInsteadOfOverflowing() {
        val speed = NetSpeedManager.createSpeedData(Long.MAX_VALUE, 1L)
        assertEquals(Long.MAX_VALUE, speed.totalBytesPerSec)
        assertTrue(speed.totalValue.toDouble() > 0.0)
        assertEquals("MB/s", speed.totalUnit)
    }
    @Test
    fun screenOffStateDoesNotSchedulePollingAndScreenOnCanResumeIt() {
        assertTrue(NetSpeedManager.shouldScheduleNextTick(isRunning = true, isScreenOn = true))
        assertTrue(NetSpeedManager.shouldScheduleNextTick(isRunning = false, isScreenOn = true).not())
        assertTrue(NetSpeedManager.shouldScheduleNextTick(isRunning = true, isScreenOn = false).not())
        assertTrue(NetSpeedManager.shouldScheduleNextTick(isRunning = false, isScreenOn = false).not())
    }

}
