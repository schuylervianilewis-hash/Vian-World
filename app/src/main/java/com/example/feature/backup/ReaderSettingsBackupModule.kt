package com.example.feature.backup

import android.content.Context
import com.example.core.LogKeeper
import com.example.data.AppDatabase
import com.example.data.TrackerBook
import com.example.feature.reader.ReaderPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * Main backup adapter for Reader Settings and Book Tracker records only.
 * EPUB binaries, Reader library/resume state and SAF grants remain excluded.
 * Schema 1 is legacy settings-only; schema 2 adds Book Tracker records.
 */
object ReaderSettingsBackupModule {
    private const val SCHEMA_VERSION = 2
    private const val LEGACY_SCHEMA_VERSION = 1
    private const val TAG = "ReaderSettingsBackup"
    private const val MAX_TRACKER_RECORDS = 100_000
    private const val MAX_TRACKER_CHAPTERS = 10_000_000

    fun export(context: Context): JSONObject {
        val trackers = runBlocking(Dispatchers.IO) {
            AppDatabase.getDatabase(context).trackerDao().getAllBooks()
        }
        val trackerArray = JSONArray()
        trackers.forEach { book ->
            val originKey = book.backupOriginKey.ifBlank {
                "litereader_tracker_" + book.id + "_" + book.addedTimestamp
            }
            trackerArray.put(JSONObject().apply {
                // Used only by exact same-device rollback. Normal import ignores both IDs.
                put("sourceId", book.id)
                put("linkedEpubBookId", book.linkedEpubBookId ?: JSONObject.NULL)
                put("title", book.title)
                put("author", book.author)
                put("totalChapters", book.totalChapters)
                put("readChapters", book.readChapters)
                put("isFinished", book.isFinished)
                put("isWebNovel", book.isWebNovel)
                put("genres", book.genres)
                put("rating", book.rating.toDouble())
                put("comment", book.comment)
                put("addedTimestamp", book.addedTimestamp)
                put("lastUpdatedTimestamp", book.lastUpdatedTimestamp)
                put("lastReadingActivityTimestamp", book.lastReadingActivityTimestamp)
                put("lastMetadataEditTimestamp", book.lastMetadataEditTimestamp)
                put("backupOriginKey", originKey)
            })
        }
        LogKeeper.log(context, TAG, "EXPORT readerSettings=true trackerCount=" + trackers.size)
        return JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("defaultFontSizeSp", ReaderPreferences.getDefaultFontSizeSp(context).toDouble())
            .put("lineSpacingMultiplier", ReaderPreferences.getLineSpacingMultiplier(context).toDouble())
            .put("themePreset", ReaderPreferences.getThemePreset(context))
            .put("autoScrollSpeed", ReaderPreferences.getAutoScrollSpeed(context).toDouble())
            .put("ttsSpeechRate", ReaderPreferences.getTtsSpeechRate(context).toDouble())
            .put("trackerBooks", trackerArray)
    }

    fun validate(payload: JSONObject) {
        val schema = payload.optInt("schemaVersion", -1)
        require(schema == LEGACY_SCHEMA_VERSION || schema == SCHEMA_VERSION) {
            "Unsupported Reader Settings backup schema"
        }
        requireFiniteRange(payload, "defaultFontSizeSp", 12.0, 28.0)
        requireFiniteRange(payload, "lineSpacingMultiplier", 1.0, 2.2)
        require(payload.optString("themePreset") in allowedThemes) { "Invalid Reader theme preset" }
        requireFiniteRange(payload, "autoScrollSpeed", 0.5, 3.0)
        requireFiniteRange(payload, "ttsSpeechRate", 0.5, 2.0)

        if (schema == SCHEMA_VERSION) {
            val rows = payload.optJSONArray("trackerBooks")
                ?: error("Reader Book Tracker backup data is missing")
            require(rows.length() <= MAX_TRACKER_RECORDS) { "Too many Reader Book Tracker records" }
            val keys = HashSet<String>()
            for (index in 0 until rows.length()) {
                val item = rows.optJSONObject(index) ?: error("Invalid Reader Tracker record at " + index)
                val key = item.optString("backupOriginKey", "").trim()
                require(key.isNotEmpty() && key.length <= 512) { "Invalid Reader Tracker origin key" }
                require(keys.add(key)) { "Duplicate Reader Tracker origin key" }
                require(item.optString("title", "").length <= 1024) { "Reader Tracker title is too long" }
                require(item.optString("author", "").length <= 1024) { "Reader Tracker author is too long" }
                require(item.optString("genres", "").length <= 4096) { "Reader Tracker genres are too long" }
                require(item.optString("comment", "").length <= 100_000) { "Reader Tracker comment is too long" }
                requireIntRange(item, "totalChapters", 0, MAX_TRACKER_CHAPTERS)
                requireIntRange(item, "readChapters", 0, MAX_TRACKER_CHAPTERS)
                requireFiniteRange(item, "rating", 0.0, 5.0)
                requireLongRange(item, "addedTimestamp", 0L, Long.MAX_VALUE)
                requireLongRange(item, "lastUpdatedTimestamp", 0L, Long.MAX_VALUE)
                requireLongRange(item, "lastReadingActivityTimestamp", 0L, Long.MAX_VALUE)
                requireLongRange(item, "lastMetadataEditTimestamp", 0L, Long.MAX_VALUE)
                if (item.has("sourceId")) requireIntRange(item, "sourceId", 0, Int.MAX_VALUE)
                if (item.has("linkedEpubBookId") && !item.isNull("linkedEpubBookId")) {
                    requireIntRange(item, "linkedEpubBookId", 1, Int.MAX_VALUE)
                }
            }
        }
    }

    /** Normal import merges by origin key and ignores foreign EPUB IDs; rollback restores exact local rows. */
    fun restore(context: Context, payload: JSONObject, exactRollback: Boolean = false) {
        validate(payload)
        ReaderPreferences.setDefaultFontSizeSp(context, payload.getDouble("defaultFontSizeSp").toFloat())
        ReaderPreferences.setLineSpacingMultiplier(context, payload.getDouble("lineSpacingMultiplier").toFloat())
        ReaderPreferences.setThemePreset(context, payload.getString("themePreset"))
        ReaderPreferences.setAutoScrollSpeed(context, payload.getDouble("autoScrollSpeed").toFloat())
        ReaderPreferences.setTtsSpeechRate(context, payload.getDouble("ttsSpeechRate").toFloat())

        if (payload.optInt("schemaVersion", -1) != SCHEMA_VERSION) {
            LogKeeper.log(context, TAG, "RESTORE legacySchema=1 trackerUnchanged=true")
            return
        }
        val rows = payload.getJSONArray("trackerBooks")
        val changed = runBlocking(Dispatchers.IO) {
            val dao = AppDatabase.getDatabase(context).trackerDao()
            val items = (0 until rows.length()).map { rows.getJSONObject(it) }
            if (exactRollback) {
                dao.deleteAllBooks()
                items.forEach { dao.insertBook(it.toTrackerBook(exactRollback = true)) }
                items.size
            } else {
                items.forEach { item ->
                    val sourceIdHint = item.optInt("sourceId", 0).takeIf { it > 0 }
                    val existingByOrigin = dao.getByBackupOriginKey(item.getString("backupOriginKey"))
                    val existing = existingByOrigin ?: sourceIdHint?.let { sourceId ->
                        dao.getBookById(sourceId)?.takeIf { local ->
                            local.backupOriginKey.isBlank() &&
                                local.title == item.optString("title", "") &&
                                local.author == item.optString("author", "") &&
                                local.addedTimestamp == item.optLong("addedTimestamp", -1L)
                        }
                    }
                    val imported = item.toTrackerBook(
                        exactRollback = false,
                        localId = existing?.id ?: 0,
                        localLinkedEpubBookId = existing?.linkedEpubBookId
                    )
                    val record = if (existing == null) imported else imported.copy(
                        // Match LiteReader's established high-water merge semantics: restoring
                        // an older archive must not move local tracker progress backwards.
                        totalChapters = maxOf(existing.totalChapters, imported.totalChapters),
                        readChapters = maxOf(existing.readChapters, imported.readChapters),
                        isFinished = existing.isFinished || imported.isFinished,
                        lastUpdatedTimestamp = maxOf(existing.lastUpdatedTimestamp, imported.lastUpdatedTimestamp),
                        lastReadingActivityTimestamp = maxOf(
                            existing.lastReadingActivityTimestamp,
                            imported.lastReadingActivityTimestamp
                        ),
                        lastMetadataEditTimestamp = maxOf(
                            existing.lastMetadataEditTimestamp,
                            imported.lastMetadataEditTimestamp
                        )
                    )
                    if (existing == null) dao.insertBook(record) else dao.updateBook(record)
                }
                items.size
            }
        }
        LogKeeper.log(context, TAG, (if (exactRollback) "ROLLBACK" else "RESTORE") +
            " readerSettings=true trackerCount=" + changed)
    }

    private fun JSONObject.toTrackerBook(
        exactRollback: Boolean,
        localId: Int = 0,
        localLinkedEpubBookId: Int? = null
    ): TrackerBook {
        val id = if (exactRollback) optInt("sourceId", 0) else localId
        val linkedId = if (exactRollback) {
            if (isNull("linkedEpubBookId")) null else optInt("linkedEpubBookId", -1).takeIf { it > 0 }
        } else localLinkedEpubBookId
        return TrackerBook(
            id = id.coerceAtLeast(0),
            title = optString("title", ""),
            author = optString("author", ""),
            totalChapters = optInt("totalChapters", 0).coerceAtLeast(0),
            readChapters = optInt("readChapters", 0).coerceAtLeast(0),
            isFinished = optBoolean("isFinished", false),
            isWebNovel = optBoolean("isWebNovel", false),
            genres = optString("genres", ""),
            rating = optDouble("rating", 0.0).toFloat(),
            comment = optString("comment", ""),
            addedTimestamp = optLong("addedTimestamp", 0L).coerceAtLeast(0L),
            lastUpdatedTimestamp = optLong("lastUpdatedTimestamp", 0L).coerceAtLeast(0L),
            linkedEpubBookId = linkedId,
            lastReadingActivityTimestamp = optLong("lastReadingActivityTimestamp", 0L).coerceAtLeast(0L),
            lastMetadataEditTimestamp = optLong("lastMetadataEditTimestamp", 0L).coerceAtLeast(0L),
            backupOriginKey = optString("backupOriginKey", "")
        )
    }

    private fun requireFiniteRange(payload: JSONObject, key: String, min: Double, max: Double) {
        val value = payload.optDouble(key, Double.NaN)
        require(value.isFinite() && value in min..max) { "Invalid Reader setting or tracker field: " + key }
    }

    private fun requireIntRange(payload: JSONObject, key: String, min: Int, max: Int) {
        val value = payload.optLong(key, Long.MIN_VALUE)
        require(value in min.toLong()..max.toLong()) { "Invalid Reader Tracker field: " + key }
    }

    private fun requireLongRange(payload: JSONObject, key: String, min: Long, max: Long) {
        val value = payload.optLong(key, Long.MIN_VALUE)
        require(value in min..max) { "Invalid Reader Tracker field: " + key }
    }

    private val allowedThemes = setOf(
        ReaderPreferences.THEME_DARK,
        ReaderPreferences.THEME_SEPIA,
        ReaderPreferences.THEME_AMOLED,
        ReaderPreferences.THEME_LIGHT
    )
}
