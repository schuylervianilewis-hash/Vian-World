package com.example.feature.backup

import android.content.Context
import com.example.core.OverlaySyncManager
import org.json.JSONObject

/** Portable screenshot and recording preferences. Android SAF grants themselves are device-bound. */
object ScreenCapBackupModule {
    const val SCHEMA_VERSION = 1
    const val PREFS_NAME = "ScreenCapPrefs"
    private const val DEFAULT_SAVE_LOCATION = "Default (Pictures/Screenshots)"

    fun export(context: Context): JSONObject {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("saveLocation", prefs.getString("save_location", DEFAULT_SAVE_LOCATION) ?: DEFAULT_SAVE_LOCATION)
            .put("screenshotDelaySeconds", prefs.getInt("screenshot_delay", 0))
            .put("recordQuality", prefs.getInt("record_quality", 720))
            .put("recordAudio", prefs.getBoolean("record_audio", false))
    }

    fun validate(payload: JSONObject) {
        require(payload.optInt("schemaVersion", -1) == SCHEMA_VERSION) { "Unsupported Screen Cap backup schema" }
        require(payload.optString("saveLocation", DEFAULT_SAVE_LOCATION).length <= 4096) { "Screen Cap save location is too long" }
        require(payload.optInt("screenshotDelaySeconds", -1) in 0..10) { "Invalid screenshot delay" }
        require(payload.optInt("recordQuality", -1) in setOf(0, 720, 1080)) { "Invalid recording quality" }
        require(payload.opt("recordAudio") is Boolean) { "Invalid recording audio preference" }
    }

    fun restore(context: Context, payload: JSONObject) {
        validate(payload)
        OverlaySyncManager.syncString(context, "save_location", payload.getString("saveLocation"), PREFS_NAME)
        OverlaySyncManager.syncInt(context, "screenshot_delay", payload.getInt("screenshotDelaySeconds"), PREFS_NAME)
        OverlaySyncManager.syncInt(context, "record_quality", payload.getInt("recordQuality"), PREFS_NAME)
        OverlaySyncManager.syncBoolean(context, "record_audio", payload.getBoolean("recordAudio"), PREFS_NAME)
    }
}
