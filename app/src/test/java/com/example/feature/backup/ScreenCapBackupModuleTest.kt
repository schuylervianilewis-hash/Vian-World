package com.example.feature.backup

import org.json.JSONObject
import org.junit.Assert.assertThrows
import org.junit.Test

class ScreenCapBackupModuleTest {
    private fun payload() = JSONObject()
        .put("schemaVersion", ScreenCapBackupModule.SCHEMA_VERSION)
        .put("saveLocation", "Default (Pictures/Screenshots)")
        .put("screenshotDelaySeconds", 3)
        .put("recordQuality", 1080)
        .put("recordAudio", true)

    @Test
    fun acceptsAllSupportedScreenshotAndRecordingSettings() {
        ScreenCapBackupModule.validate(payload())
    }

    @Test
    fun rejectsInvalidDelayQualityAndNonBooleanAudio() {
        assertThrows(IllegalArgumentException::class.java) {
            ScreenCapBackupModule.validate(payload().put("screenshotDelaySeconds", 11))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ScreenCapBackupModule.validate(payload().put("recordQuality", 480))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ScreenCapBackupModule.validate(payload().put("recordAudio", "yes"))
        }
    }
}
