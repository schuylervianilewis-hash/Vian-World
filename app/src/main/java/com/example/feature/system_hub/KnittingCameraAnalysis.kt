package com.example.feature.system_hub

import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

internal object KnittingCameraAnalysis {
    fun calculateFrameMetrics(bufferSource: ByteBuffer, width: Int, height: Int, rowStride: Int, pixelStride: Int): KnittingFrameMetrics {
        val buffer = bufferSource.duplicate()
        val sampleWidth = min(160, width)
        val sampleHeight = min(120, height)
        val stepX = max(1, width / sampleWidth)
        val stepY = max(1, height / sampleHeight)
        val values = IntArray(sampleWidth * sampleHeight)
        var total = 0L
        var clipped = 0
        var index = 0
        for (sampleY in 0 until sampleHeight) {
            val y = min(height - 1, sampleY * stepY)
            for (sampleX in 0 until sampleWidth) {
                val x = min(width - 1, sampleX * stepX)
                val offset = y * rowStride + x * pixelStride
                val value = buffer.get(offset).toInt() and 0xFF
                values[index++] = value
                total += value
                if (value <= 7 || value >= 248) clipped++
            }
        }

        val count = values.size.coerceAtLeast(1)
        var laplacianTotal = 0.0
        var laplacianSquared = 0.0
        var laplacianCount = 0
        for (y in 1 until sampleHeight - 1) {
            for (x in 1 until sampleWidth - 1) {
                val center = values[y * sampleWidth + x]
                val lap = (4 * center) -
                    values[y * sampleWidth + x - 1] -
                    values[y * sampleWidth + x + 1] -
                    values[(y - 1) * sampleWidth + x] -
                    values[(y + 1) * sampleWidth + x]
                laplacianTotal += lap
                laplacianSquared += lap.toDouble() * lap.toDouble()
                laplacianCount++
            }
        }
        val meanLap = if (laplacianCount == 0) 0.0 else laplacianTotal / laplacianCount
        val variance = if (laplacianCount == 0) 0.0 else (laplacianSquared / laplacianCount) - meanLap * meanLap
        return KnittingFrameMetrics(
            meanLuma = total.toFloat() / count,
            clippedFraction = clipped.toFloat() / count,
            sharpness = variance.toFloat()
        )
    }

}
