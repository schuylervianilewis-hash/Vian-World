package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Test

class NetSpeedFormatterTest {
    @Test
    fun formatsCombinedUploadAndDownloadThroughputInKilobytes() {
        val downBytesPerSec = 8L * 1024L
        val upBytesPerSec = 4L * 1024L
        val combined = downBytesPerSec + upBytesPerSec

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
