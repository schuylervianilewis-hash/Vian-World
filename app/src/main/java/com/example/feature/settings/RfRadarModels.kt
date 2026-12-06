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


/**
 * Session-only RF history helpers. A fresh item means it was observed in the latest
 * completed/active scan for its own radio type; stale items remain noted but are not
 * presented as currently detected.
 */
internal object RfRadarSession {
    fun merge(
        existing: List<RadarDevice>,
        kind: RadarKind,
        updates: List<RadarDevice>,
        markExistingStale: Boolean = false
    ): List<RadarDevice> {
        val merged = LinkedHashMap<String, RadarDevice>()
        existing.forEach { merged[it.id] = it }
        if (markExistingStale) {
            merged.values.filter { it.kind == kind }.forEach { previous ->
                merged[previous.id] = previous.copy(isFresh = false)
            }
        }
        updates.filter { it.kind == kind }.forEach { updated ->
            val previous = merged[updated.id]
            // A cached/non-authoritative read must not downgrade a device that was
            // confirmed in the last successful scan. An authoritative scan first marks
            // the whole radio stale, so old observations still correctly become stale.
            val resolved = if (!markExistingStale && previous?.isFresh == true && !updated.isFresh) {
                previous
            } else {
                updated
            }
            merged[updated.id] = resolved
        }
        return merged.values.toList()
    }

    fun proximityLabel(rssi: Int): String = when {
        rssi >= -55 -> "Near"
        rssi >= -70 -> "Medium"
        else -> "Far"
    }

    fun formatForClipboard(devices: List<RadarDevice>): String {
        if (devices.isEmpty()) return "No devices noted in this RF Scanner session."
        return devices
            .sortedWith(compareBy<RadarDevice> { it.kind.name }.thenBy { it.name.lowercase() }.thenBy { it.id })
            .joinToString(separator = "\n\n") { device ->
                buildString {
                    append(device.name)
                    append("\nType: ").append(if (device.kind == RadarKind.WIFI) "Wi-Fi" else "Bluetooth LE")
                    append("\nSignal: ").append(device.rssi).append(" dBm")
                    append("\nProximity: ").append(proximityLabel(device.rssi)).append(" (approximate RSSI category)")
                    append("\nObservation: ").append(
                        if (device.isFresh) "Seen in latest scan for this radio"
                        else "Retained from an earlier scan; not confirmed in the latest scan"
                    )
                }
            }
    }
}
