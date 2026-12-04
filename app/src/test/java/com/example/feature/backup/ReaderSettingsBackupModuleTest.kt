package com.example.feature.backup

import com.example.feature.reader.ReaderPreferences
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSettingsBackupModuleTest {
    private fun validPayload() = JSONObject()
        .put("schemaVersion", ReaderSettingsBackupModule.SCHEMA_VERSION)
        .put("fontSizeSp", 16.0)
        .put("lineSpacingMultiplier", 1.35)
        .put("themePreset", ReaderPreferences.THEME_DARK)
        .put("autoScrollSpeed", 1.0)
        .put("ttsSpeechRate", 1.0)
        .put("keepScreenOn", false)

    @Test
    fun acceptsOnlyTheSupportedReaderSettingsPayload() {
        ReaderSettingsBackupModule.validate(validPayload())
    }

    @Test
    fun rejectsUnsupportedSchema() {
        val payload = validPayload().put("schemaVersion", ReaderSettingsBackupModule.SCHEMA_VERSION + 1)
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(payload) }.isFailure)
    }

    @Test
    fun rejectsOutOfRangeAndNonFiniteValues() {
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("fontSizeSp", 40.0))
        }.isFailure)
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("autoScrollSpeed", Double.NaN))
        }.isFailure)
    }

    @Test
    fun rejectsUnknownThemeAndMissingBooleanSetting() {
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("themePreset", "system"))
        }.isFailure)
        val missingKeepScreenOn = validPayload().apply { remove("keepScreenOn") }
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(missingKeepScreenOn)
        }.isFailure)
    }
}
