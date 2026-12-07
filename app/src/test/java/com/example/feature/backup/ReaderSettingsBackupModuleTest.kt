package com.example.feature.backup

import com.example.feature.reader.ReaderPreferences
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSettingsBackupModuleTest {
    private fun validPayload(schema: Int = 2) = JSONObject()
        .put("schemaVersion", schema)
        .put("defaultFontSizeSp", 16.0)
        .put("lineSpacingMultiplier", 1.4)
        .put("themePreset", ReaderPreferences.THEME_SEPIA)
        .put("autoScrollSpeed", 1.5)
        .put("ttsSpeechRate", 1.0)
        .apply { if (schema >= 2) put("trackerBooks", JSONArray()) }

    private fun tracker(key: String = "tracker-source-1", readChapters: Int = 12) = JSONObject()
        .put("sourceId", 8)
        .put("linkedEpubBookId", JSONObject.NULL)
        .put("title", "A book")
        .put("author", "An author")
        .put("totalChapters", 30)
        .put("readChapters", readChapters)
        .put("isFinished", false)
        .put("isWebNovel", true)
        .put("genres", "Fantasy")
        .put("rating", 4.5)
        .put("comment", "Notes")
        .put("addedTimestamp", 100L)
        .put("lastUpdatedTimestamp", 200L)
        .put("lastReadingActivityTimestamp", 150L)
        .put("lastMetadataEditTimestamp", 175L)
        .put("backupOriginKey", key)

    @Test fun acceptsSchemaTwoSettingsAndTrackerRecords() {
        ReaderSettingsBackupModule.validate(validPayload().put("trackerBooks", JSONArray().put(tracker())))
    }

    @Test fun acceptsLegacySchemaOneSettingsOnlyArchives() {
        ReaderSettingsBackupModule.validate(validPayload(schema = 1))
    }

    @Test fun rejectsUnknownSchema() {
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(validPayload(schema = 3)) }.isFailure)
    }

    @Test fun rejectsMissingTrackerArrayInSchemaTwo() {
        val payload = validPayload()
        payload.remove("trackerBooks")
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(payload) }.isFailure)
    }

    @Test fun rejectsDuplicateTrackerOriginKeys() {
        val rows = JSONArray().put(tracker()).put(tracker(readChapters = 18))
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(validPayload().put("trackerBooks", rows)) }.isFailure)
    }

    @Test fun rejectsInvalidTrackerProgressAndRating() {
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("trackerBooks", JSONArray().put(tracker(readChapters = -1))))
        }.isFailure)
        assertTrue(runCatching {
            ReaderSettingsBackupModule.validate(validPayload().put("trackerBooks", JSONArray().put(tracker().put("rating", 5.1))))
        }.isFailure)
    }

    @Test fun rejectsOutOfRangeNumericSettings() {
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(validPayload().put("defaultFontSizeSp", 29.0)) }.isFailure)
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(validPayload().put("lineSpacingMultiplier", 0.9)) }.isFailure)
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(validPayload().put("autoScrollSpeed", 3.1)) }.isFailure)
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(validPayload().put("ttsSpeechRate", 0.49)) }.isFailure)
    }

    @Test fun rejectsUnrecognizedThemePreset() {
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(validPayload().put("themePreset", "custom")) }.isFailure)
    }
}
