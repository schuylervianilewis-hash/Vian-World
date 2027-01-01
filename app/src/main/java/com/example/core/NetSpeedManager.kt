package com.example.core

import android.content.Context
import android.net.TrafficStats
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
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
    private val onSpeedUpdate: (SpeedData) -> Unit,
    private val diagnosticsContext: Context? = null
) {

    private val handler = Handler(Looper.getMainLooper())
    private var lastRxBytes: Long = 0L
    private var lastTxBytes: Long = 0L
    private var lastTimestamp: Long = 0L

    private var isRunning = false
    private var isScreenOn = diagnosticsContext?.let { ctx ->
        (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive
    } ?: true

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isRunning) return
            if (isScreenOn) {
                val startedAt = SystemClock.elapsedRealtime()
                var failed = false
                try {
                    calculateSpeed()
                } catch (t: Throwable) {
                    failed = true
                    throw t
                } finally {
                    diagnosticsContext?.let {
                        LogKeeper.recordWorkSample(it, "InternetSpeedMonitor", "visible_tick",
                            SystemClock.elapsedRealtime() - startedAt, failed)
                    }
                }
            } else {
                // A screen-off callback can race with an already queued tick. Do not keep
                // reposting a one-second runnable while the display is off.
                diagnosticsContext?.let {
                    LogKeeper.recordWorkSample(it, "InternetSpeedMonitor", "screen_off_tick")
                }
                return
            }
            if (shouldScheduleNextTick(isRunning, isScreenOn)) {
                handler.postDelayed(this, 1000L)
            }
        }
    }

    fun start() {
        if (isRunning) return
        isRunning = true
        diagnosticsContext?.let { LogKeeper.recordComponentState(it, "InternetSpeedMonitor", "STARTED") }
        lastRxBytes = TrafficStats.getTotalRxBytes()
        lastTxBytes = TrafficStats.getTotalTxBytes()
        lastTimestamp = System.currentTimeMillis()
        if (shouldScheduleNextTick(isRunning, isScreenOn)) {
            handler.postDelayed(tickRunnable, 1000L)
        }
    }

    fun stop() {
        isRunning = false
        handler.removeCallbacks(tickRunnable)
        diagnosticsContext?.let { LogKeeper.recordComponentState(it, "InternetSpeedMonitor", "STOPPED") }
    }

    fun setScreenState(screenOn: Boolean) {
        val changed = this.isScreenOn != screenOn
        this.isScreenOn = screenOn
        if (changed) diagnosticsContext?.let {
            LogKeeper.recordComponentState(it, "InternetSpeedMonitor", if (screenOn) "SCREEN_ON" else "SCREEN_OFF")
        }
        if (!screenOn) {
            // Cancel the pending tick immediately; screen-off monitoring must be fully idle.
            handler.removeCallbacks(tickRunnable)
        } else if (isRunning) {
            // Reset counters so screen-off traffic cannot become a false speed spike.
            lastRxBytes = TrafficStats.getTotalRxBytes()
            lastTxBytes = TrafficStats.getTotalTxBytes()
            lastTimestamp = System.currentTimeMillis()
            handler.removeCallbacks(tickRunnable)
            if (shouldScheduleNextTick(isRunning, isScreenOn)) {
                handler.postDelayed(tickRunnable, 1000L)
            }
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
        internal fun shouldScheduleNextTick(isRunning: Boolean, isScreenOn: Boolean): Boolean =
            isRunning && isScreenOn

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
