package com.example.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RfRadarSessionTest {
    private fun device(
        id: String,
        kind: RadarKind,
        rssi: Int,
        fresh: Boolean = true,
        name: String = id
    ) = RadarDevice(
        id = id,
        name = name,
        kind = kind,
        rssi = rssi,
        details = "details",
        isFresh = fresh
    )

    @Test
    fun markingWifiSnapshotStaleDoesNotChangeBluetoothHistory() {
        val wifi = device("wifi:one", RadarKind.WIFI, -48)
        val ble = device("ble:one", RadarKind.BLUETOOTH, -62)

        val merged = RfRadarSession.merge(
            existing = listOf(wifi, ble),
            kind = RadarKind.WIFI,
            updates = emptyList(),
            markExistingStale = true
        ).associateBy { it.id }

        assertFalse(merged.getValue("wifi:one").isFresh)
        assertTrue(merged.getValue("ble:one").isFresh)
    }

    @Test
    fun rediscoveryUpdatesExistingPointWithoutDuplicatingIt() {
        val original = device("wifi:one", RadarKind.WIFI, -78, fresh = false, name = "Old name")
        val updated = device("wifi:one", RadarKind.WIFI, -51, name = "New name")

        val merged = RfRadarSession.merge(
            existing = listOf(original),
            kind = RadarKind.WIFI,
            updates = listOf(updated)
        )

        assertEquals(1, merged.size)
        assertEquals("New name", merged.single().name)
        assertEquals(-51, merged.single().rssi)
        assertTrue(merged.single().isFresh)
    }

    @Test
    fun sessionMergeRetainsPointsMissingFromLaterScan() {
        val first = device("wifi:one", RadarKind.WIFI, -60)
        val second = device("wifi:two", RadarKind.WIFI, -80)

        val merged = RfRadarSession.merge(
            existing = listOf(first, second),
            kind = RadarKind.WIFI,
            updates = listOf(first.copy(rssi = -57)),
            markExistingStale = true
        ).associateBy { it.id }

        assertEquals(2, merged.size)
        assertTrue(merged.getValue("wifi:one").isFresh)
        assertFalse(merged.getValue("wifi:two").isFresh)
    }

    @Test
    fun copyTextDistinguishesLatestAndRetainedObservations() {
        val text = RfRadarSession.formatForClipboard(
            listOf(
                device("wifi:one", RadarKind.WIFI, -52, fresh = true, name = "Home Wi-Fi"),
                device("ble:one", RadarKind.BLUETOOTH, -76, fresh = false, name = "BLE beacon")
            )
        )

        assertTrue(text.contains("Home Wi-Fi"))
        assertTrue(text.contains("Seen in latest scan"))
        assertTrue(text.contains("BLE beacon"))
        assertTrue(text.contains("Retained from an earlier scan"))
        assertTrue(text.contains("Signal: -52 dBm"))
        assertTrue(text.contains("Proximity: Far"))
    }

    @Test
    fun cachedResultsDoNotDowngradeLastSuccessfulObservation() {
        val previouslyConfirmed = device("wifi:one", RadarKind.WIFI, -60, fresh = true)
        val cachedExisting = previouslyConfirmed.copy(rssi = -65, isFresh = false)
        val cachedNew = device("wifi:two", RadarKind.WIFI, -78, fresh = false)

        val merged = RfRadarSession.merge(
            existing = listOf(previouslyConfirmed),
            kind = RadarKind.WIFI,
            updates = listOf(cachedExisting, cachedNew)
        ).associateBy { it.id }

        assertTrue(merged.getValue("wifi:one").isFresh)
        assertEquals(-60, merged.getValue("wifi:one").rssi)
        assertFalse(merged.getValue("wifi:two").isFresh)
    }

    @Test
    fun proximityCategoriesUseRssiOnly() {
        assertEquals("Near", RfRadarSession.proximityLabel(-55))
        assertEquals("Medium", RfRadarSession.proximityLabel(-56))
        assertEquals("Medium", RfRadarSession.proximityLabel(-70))
        assertEquals("Far", RfRadarSession.proximityLabel(-71))
    }
}
