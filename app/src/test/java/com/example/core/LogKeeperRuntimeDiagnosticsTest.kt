package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogKeeperRuntimeDiagnosticsTest {
    @Test
    fun emptyServiceSnapshotIsExplicit() {
        assertEquals("ownServices=0", LogKeeper.formatServiceDiagnosticSummary(emptyList<LogKeeper.ServiceDiagnosticSnapshot>()))
    }

    @Test
    fun serviceSnapshotIncludesOnlyOperationalMetadata() {
        val summary = LogKeeper.formatServiceDiagnosticSummary(
            listOf(
                LogKeeper.ServiceDiagnosticSnapshot(
                    name = "FirewallService",
                    process = "com.example",
                    foreground = true,
                    started = true,
                    activeSinceMs = 1234L
                )
            )
        )
        assertTrue(summary.contains("ownServices=1"))
        assertTrue(summary.contains("FirewallService"))
        assertTrue(summary.contains("foreground=true"))
        assertTrue(summary.contains("started=true"))
        assertTrue(summary.contains("activeSinceElapsedMs=1234"))
    }
}
