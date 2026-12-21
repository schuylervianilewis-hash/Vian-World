package com.example.feature.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiteReaderBackupManagerTest {
    @Test
    fun alternateFormatsAreTriedOnlyAfterAnExplicitFormatMismatch() {
        assertTrue(
            LiteReaderBackupManager.shouldTryAlternateFormat(
                LiteReaderBackupManager.BackupImportReport(
                    success = false,
                    backupType = "ZIP",
                    errorMessage = "No LiteReader database found",
                    canTryAlternateFormat = true
                )
            )
        )
        assertFalse(
            LiteReaderBackupManager.shouldTryAlternateFormat(
                LiteReaderBackupManager.BackupImportReport(
                    success = false,
                    backupType = "ZIP",
                    errorMessage = "SQLite integrity check failed"
                )
            )
        )
        assertFalse(
            LiteReaderBackupManager.shouldTryAlternateFormat(
                LiteReaderBackupManager.BackupImportReport(
                    success = true,
                    backupType = "ZIP",
                    canTryAlternateFormat = true
                )
            )
        )
    }
}
