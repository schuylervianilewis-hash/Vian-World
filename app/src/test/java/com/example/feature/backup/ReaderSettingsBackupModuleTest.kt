package com.example.feature.backup

import com.example.feature.reader.ReaderPreferences
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSettingsBackupModuleTest {
    private fun validPayload() = JSONObject()
        .put("schemaVersion", 1)
        .put("defaultFontSizeSp", 16.0)
        .put("lineSpacingMultiplier", 1.4)
        .put("themePreset", ReaderPreferences.THEME_SEPIA)
        .put("autoScrollSpeed", 1.5)
        .put("ttsSpeechRate", 1.0)

    @Test
    fun acceptsAllReaderSettingsWithinTheExistingUiRanges() {
        ReaderSettingsBackupModule.validate(validPayload())
    }

    @Test
    fun rejectsUnknownSchema() {
        val payload = validPayload().put("schemaVersion", 2)
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(payload) }.isFailure)
    }

    @Test
    fun rejectsOutOfRangeNumericSettings() {
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("defaultFontSizeSp", 29.0))
        }.isFailure)
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("lineSpacingMultiplier", 0.9))
        }.isFailure)
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("autoScrollSpeed", 3.1))
        }.isFailure)
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("ttsSpeechRate", 0.49))
        }.isFailure)
    }

    @Test
    fun rejectsUnrecognizedThemePreset() {
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("themePreset", "custom"))
        }.isFailure)
    }
}
