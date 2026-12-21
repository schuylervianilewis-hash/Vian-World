package com.example.feature.backup

import com.example.feature.reader.ReaderPreferences
import com.example.data.TrackerBook
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun crossDeviceRestoreNeverTrustsArchivedEpubIdsAndRollbackValidatesLocalIds() {
        assertEquals(44, ReaderSettingsBackupModule.resolveTrackerEpubLink(
            exactRollback = false,
            archivedLinkedEpubBookId = 999,
            localLinkedEpubBookId = 44
        ))
        assertNull(ReaderSettingsBackupModule.resolveTrackerEpubLink(
            exactRollback = false,
            archivedLinkedEpubBookId = 44,
            localLinkedEpubBookId = null
        ))
        assertEquals(44, ReaderSettingsBackupModule.resolveTrackerEpubLink(
            exactRollback = true,
            archivedLinkedEpubBookId = 44,
            localLinkedEpubBookId = 99,
            availableLocalEpubIds = setOf(44)
        ))
        assertNull(ReaderSettingsBackupModule.resolveTrackerEpubLink(
            exactRollback = true,
            archivedLinkedEpubBookId = 44,
            localLinkedEpubBookId = 99,
            availableLocalEpubIds = setOf(99)
        ))
    }

    @Test fun rejectsUnrecognizedThemePreset() {
        assertTrue(runCatching { ReaderSettingsBackupModule.validate(validPayload().put("themePreset", "custom")) }.isFailure)
    }

    @Test fun restoreUsesArchivedProgressAndMetadataForMatchingRecord() {
        val local = TrackerBook(
            id = 12,
            title = "Local title",
            author = "Local author",
            totalChapters = 40,
            readChapters = 27,
            genres = "Local genre",
            rating = 4.8f,
            comment = "Local comment",
            addedTimestamp = 100L,
            lastUpdatedTimestamp = 500L,
            linkedEpubBookId = 77,
            lastReadingActivityTimestamp = 450L,
            lastMetadataEditTimestamp = 400L,
            backupOriginKey = "same-origin"
        )
        val olderArchive = local.copy(
            id = 0,
            title = "Old title",
            author = "Old author",
            totalChapters = 35,
            readChapters = 18,
            genres = "Old genre",
            rating = 3.0f,
            comment = "Old comment",
            isFinished = true,
            lastUpdatedTimestamp = 300L,
            linkedEpubBookId = null,
            lastReadingActivityTimestamp = 250L,
            lastMetadataEditTimestamp = 200L
        )

        val restored = ReaderSettingsBackupModule.mergeTrackerRecords(local, olderArchive)
        assertEquals(12, restored.id)
        assertEquals("Old title", restored.title)
        assertEquals("Old author", restored.author)
        assertEquals("Old genre", restored.genres)
        assertEquals(3.0f, restored.rating, 0.001f)
        assertEquals("Old comment", restored.comment)
        assertEquals(35, restored.totalChapters)
        assertEquals(18, restored.readChapters)
        assertTrue(restored.isFinished)
        assertEquals(77, restored.linkedEpubBookId)
        assertEquals(300L, restored.lastUpdatedTimestamp)
        assertEquals(250L, restored.lastReadingActivityTimestamp)
        assertEquals(200L, restored.lastMetadataEditTimestamp)
    }

    @Test fun restorePreservesLocalEpubLinkButUsesArchivedChapterProgress() {
        val local = TrackerBook(
            id = 9,
            title = "Before",
            author = "Old author",
            totalChapters = 20,
            readChapters = 15,
            isFinished = true,
            genres = "Old genre",
            rating = 2.0f,
            comment = "Old comment",
            addedTimestamp = 200L,
            lastUpdatedTimestamp = 250L,
            linkedEpubBookId = 44,
            lastReadingActivityTimestamp = 240L,
            lastMetadataEditTimestamp = 250L,
            backupOriginKey = "stable-origin"
        )
        val newerArchive = local.copy(
            id = 0,
            title = "After",
            author = "New author",
            totalChapters = 18,
            readChapters = 10,
            isFinished = false,
            genres = "New genre",
            rating = 4.5f,
            comment = "New comment",
            isWebNovel = true,
            lastUpdatedTimestamp = 500L,
            linkedEpubBookId = null,
            lastReadingActivityTimestamp = 450L,
            lastMetadataEditTimestamp = 400L
        )

        val merged = ReaderSettingsBackupModule.mergeTrackerRecords(local, newerArchive)
        assertEquals("After", merged.title)
        assertEquals("New author", merged.author)
        assertEquals("New genre", merged.genres)
        assertEquals(4.5f, merged.rating, 0.001f)
        assertEquals("New comment", merged.comment)
        assertTrue(merged.isWebNovel)
        assertEquals(18, merged.totalChapters)
        assertEquals(10, merged.readChapters)
        assertFalse(merged.isFinished)
        assertEquals(44, merged.linkedEpubBookId)
        assertEquals("stable-origin", merged.backupOriginKey)
    }

}
