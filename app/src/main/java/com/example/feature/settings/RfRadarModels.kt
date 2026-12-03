package com.example.feature.settings

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class RadarKind { WIFI, BLUETOOTH }

internal data class RadarDevice(
    val id: String,
    val name: String,
    val kind: RadarKind,
    val rssi: Int,
    val details: String,
    val isFresh: Boolean
)

internal object RfRadarMath {
    fun radiusForRssi(rssi: Int): Float {
        val strength = ((rssi + 100f) / 70f).coerceIn(0f, 1f)
        return 0.88f - (strength * 0.58f)
    }

    fun position(identifier: String, rssi: Int, index: Int): Pair<Float, Float> {
        val angleDegrees = Math.floorMod(identifier.hashCode() + (index * 37), 360)
        val angle = angleDegrees * PI / 180.0
        val radius = radiusForRssi(rssi) * 0.42f
        val x = 0.5f + (cos(angle) * radius).toFloat()
        val y = 0.5f + (sin(angle) * radius).toFloat()
        return x to y
    }
}

internal enum class PendingScan { WIFI, BLUETOOTH }

