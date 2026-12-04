package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Test

class NetSpeedFormatterTest {
    @Test
    fun combinedThroughputAddsDownloadAndUploadSamples() {
        assertEquals(12L * 1024L, NetSpeedFormatter.combinedBytesPerSecond(8L * 1024L, 4L * 1024L))
    }

    @Test
    fun combinedThroughputClampsNegativeSamplesAndSaturatesOverflow() {
        assertEquals(4L, NetSpeedFormatter.combinedBytesPerSecond(-10L, 4L))
        assertEquals(Long.MAX_VALUE, NetSpeedFormatter.combinedBytesPerSecond(Long.MAX_VALUE - 2L, 10L))
    }

    @Test
    fun formatsCombinedUploadAndDownloadThroughputInKilobytes() {
        val combined = NetSpeedFormatter.combinedBytesPerSecond(8L * 1024L, 4L * 1024L)

        assertEquals("12" to "kB/s", NetSpeedFormatter.valueAndUnit(combined))
    }

    @Test
    fun formatsCombinedThroughputAcrossMegabyteBoundary() {
        val downBytesPerSec = 900L * 1024L
        val upBytesPerSec = 200L * 1024L

        assertEquals("1.1" to "MB/s", NetSpeedFormatter.valueAndUnit(downBytesPerSec + upBytesPerSec))
    }

    @Test
    fun clampsNegativeSamplesToZero() {
        assertEquals("0" to "kB/s", NetSpeedFormatter.valueAndUnit(-1L))
    }
}
