package com.example.core

import android.net.TrafficStats
import android.os.Handler
import android.os.Looper
import java.util.Locale

data class SpeedData(
    val downBytesPerSec: Long,
    val upBytesPerSec: Long,
    val totalBytesPerSec: Long,
    val downFormatted: String,
    val upFormatted: String,
    val downValue: String,
    val downUnit: String,
    val upValue: String,
    val upUnit: String,
    val totalValue: String,
    val totalUnit: String
)

/**
 * NetSpeedManager: Real-time network speed monitor using TrafficStats.
 * Ticks once per second; pauses polling when the screen is turned off to save battery.
 */
class NetSpeedManager(
    private val onSpeedUpdate: (SpeedData) -> Unit
) {

    private val handler = Handler(Looper.getMainLooper())
    private var lastRxBytes: Long = 0L
    private var lastTxBytes: Long = 0L
    private var lastTimestamp: Long = 0L

    private var isRunning = false
    private var isScreenOn = true

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return
            if (isScreenOn) {
                calculateSpeed()
            }
            handler.postDelayed(this, 1000L)
        }
    }

    fun start() {
        if (isRunning) return
        isRunning = true
        lastRxBytes = TrafficStats.getTotalRxBytes()
        lastTxBytes = TrafficStats.getTotalTxBytes()
        lastTimestamp = System.currentTimeMillis()
        handler.postDelayed(tickRunnable, 1000L)
    }

    fun stop() {
        isRunning = false
        handler.removeCallbacks(tickRunnable)
    }

    fun setScreenState(screenOn: Boolean) {
        this.isScreenOn = screenOn
        if (screenOn && isRunning) {
            // Reset base sample counters so we don't calculate a huge artificial spike after sleeping
            lastRxBytes = TrafficStats.getTotalRxBytes()
            lastTxBytes = TrafficStats.getTotalTxBytes()
            lastTimestamp = System.currentTimeMillis()
        }
    }

    private fun calculateSpeed() {
        val currentRx = TrafficStats.getTotalRxBytes()
        val currentTx = TrafficStats.getTotalTxBytes()
        val currentTime = System.currentTimeMillis()

        val timeDiff = (currentTime - lastTimestamp).coerceAtLeast(1L)
        val rxDiff = (currentRx - lastRxBytes).coerceAtLeast(0L)
        val txDiff = (currentTx - lastTxBytes).coerceAtLeast(0L)

        // Bytes per second
        val downSpeed = (rxDiff * 1000L) / timeDiff
        val upSpeed = (txDiff * 1000L) / timeDiff

        lastRxBytes = currentRx
        lastTxBytes = currentTx
        lastTimestamp = currentTime

        val speedData = createSpeedData(downSpeed, upSpeed)

        onSpeedUpdate(speedData)
    }

    companion object {
        private const val ONE_MB = 1024L * 1024L
        private const val ONE_KB = 1024L

        /**
         * Builds direction-specific display values and a separately formatted combined rate.
         * Saturating addition avoids a Long overflow turning an extreme sample into a negative rate.
         */
        internal fun createSpeedData(downBytesPerSec: Long, upBytesPerSec: Long): SpeedData {
            val down = downBytesPerSec.coerceAtLeast(0L)
            val up = upBytesPerSec.coerceAtLeast(0L)
            val total = if (Long.MAX_VALUE - down < up) Long.MAX_VALUE else down + up
            val (downValue, downUnit) = splitSpeed(down)
            val (upValue, upUnit) = splitSpeed(up)
            val (totalValue, totalUnit) = splitSpeed(total)
            return SpeedData(
                downBytesPerSec = down,
                upBytesPerSec = up,
                totalBytesPerSec = total,
                downFormatted = formatSpeed(down),
                upFormatted = formatSpeed(up),
                downValue = downValue,
                downUnit = downUnit,
                upValue = upValue,
                upUnit = upUnit,
                totalValue = totalValue,
                totalUnit = totalUnit
            )
        }

        private fun formatSpeed(bytesPerSec: Long): String =
            if (bytesPerSec >= ONE_MB) {
                String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
            } else {
                String.format(Locale.US, "%d kB/s", bytesPerSec / ONE_KB)
            }

        private fun splitSpeed(bytesPerSec: Long): Pair<String, String> =
            if (bytesPerSec >= ONE_MB) {
                Pair(String.format(Locale.US, "%.1f", bytesPerSec / (1024.0 * 1024.0)), "MB/s")
            } else {
                Pair(String.format(Locale.US, "%d", bytesPerSec / ONE_KB), "kB/s")
            }
    }
}
