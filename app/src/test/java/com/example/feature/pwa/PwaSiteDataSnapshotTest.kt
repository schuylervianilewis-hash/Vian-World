package com.example.feature.pwa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PwaSiteDataSnapshotTest {
    @Test
    fun captureAndRestorePagesUseTheSameSecurePwaOrigin() {
        assertEquals("https://pwa-test_1.local/__vian_capture__", PwaSiteDataSnapshot.capturePageUrl("pwa-test_1.local"))
        assertEquals("https://pwa-test_1.local/__vian_restore__", PwaSiteDataSnapshot.restorePageUrl("pwa-test_1.local"))
    }

    @Test
    fun rejectsAnUntrustedVirtualHost() {
        assertThrows(IllegalArgumentException::class.java) {
            PwaSiteDataSnapshot.capturePageUrl("attacker.example")
        }
    }
}
