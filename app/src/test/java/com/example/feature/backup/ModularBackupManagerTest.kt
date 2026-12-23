package com.example.feature.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModularBackupManagerTest {
    @Test
    fun oneModuleFailureDoesNotPreventOtherSelectedModulesFromExporting() {
        val attempts = mutableListOf<String>()
        val result = exportModulesIndependently(
            listOf("launcher", "firewall", "sidebar", "reader_settings")
        ) { module ->
            attempts += module
            if (module == "firewall") error("Firewall preferences unavailable")
            "payload:$module"
        }

        assertEquals(listOf("firewall", "launcher", "reader_settings", "sidebar"), attempts)
        assertEquals(setOf("launcher", "reader_settings", "sidebar"), result.exported.keys)
        assertEquals(mapOf("firewall" to "Firewall preferences unavailable"), result.failures)
    }

    @Test
    fun oneModuleValidationFailureIsIsolatedToThatModule() {
        val result = exportModulesIndependently(listOf("broken", "good")) { module ->
            if (module == "broken") throw IllegalArgumentException("Invalid module payload")
            "valid"
        }

        assertEquals(mapOf("good" to "valid"), result.exported)
        assertEquals(mapOf("broken" to "Invalid module payload"), result.failures)
    }

    @Test
    fun allModuleFailuresAreReportedWithoutAnExportedPayload() {
        val result = exportModulesIndependently(listOf("launcher", "sidebar")) {
            throw IllegalStateException("$it failed")
        }

        assertTrue(result.exported.isEmpty())
        assertEquals(setOf("launcher", "sidebar"), result.failures.keys)
    }

    @Test
    fun pwaCaptureFailureDoesNotRemoveOtherSelectedBackupModules() {
        val result = resolveBackupExportSelection(
            requestedModules = setOf("launcher", "firewall", ModularBackupArchive.MODULE_PWAS),
            requestedPwaIds = setOf("pwa-a", "pwa-b"),
            capturedPwaIds = emptySet()
        )

        assertEquals(setOf("launcher", "firewall"), result.modules)
        assertTrue(result.pwaIds.isEmpty())
    }

    @Test
    fun partialPwaCaptureIncludesOnlySuccessfulPwasAndKeepsOtherModules() {
        val result = resolveBackupExportSelection(
            requestedModules = setOf("launcher", ModularBackupArchive.MODULE_PWAS),
            requestedPwaIds = setOf("pwa-a", "pwa-b"),
            capturedPwaIds = setOf("pwa-b", "not-selected")
        )

        assertEquals(setOf("launcher", ModularBackupArchive.MODULE_PWAS), result.modules)
        assertEquals(setOf("pwa-b"), result.pwaIds)
    }
}
