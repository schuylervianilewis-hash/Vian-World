package com.example.feature.backup

import android.content.Context
import com.example.feature.reader.ReaderPreferences
import org.json.JSONObject

/**
 * Independently restorable allowlisted Reader Settings adapter.
 * Book/library files, reading progress, Book Tracker data and SAF folder grants are deliberately
 * outside this module's contract.
 */
object ReaderSettingsBackupModule {
    private const val SCHEMA_VERSION = 1

    fun export(context: Context): JSONObject =
        JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("defaultFontSizeSp", ReaderPreferences.getDefaultFontSizeSp(context).toDouble())
            .put("lineSpacingMultiplier", ReaderPreferences.getLineSpacingMultiplier(context).toDouble())
            .put("themePreset", ReaderPreferences.getThemePreset(context))
            .put("autoScrollSpeed", ReaderPreferences.getAutoScrollSpeed(context).toDouble())
            .put("ttsSpeechRate", ReaderPreferences.getTtsSpeechRate(context).toDouble())

    fun validate(payload: JSONObject) {
        require(payload.optInt("schemaVersion", -1) == SCHEMA_VERSION) {
            "Unsupported Reader Settings backup schema"
        }
        requireFiniteRange(payload, "defaultFontSizeSp", 12.0, 28.0)
        requireFiniteRange(payload, "lineSpacingMultiplier", 1.0, 2.2)
        require(payload.optString("themePreset") in allowedThemes) {
            "Invalid Reader theme preset"
        }
        requireFiniteRange(payload, "autoScrollSpeed", 0.5, 3.0)
        requireFiniteRange(payload, "ttsSpeechRate", 0.5, 2.0)
    }

    fun restore(context: Context, payload: JSONObject) {
        validate(payload)
        ReaderPreferences.setDefaultFontSizeSp(context, payload.getDouble("defaultFontSizeSp").toFloat())
        ReaderPreferences.setLineSpacingMultiplier(context, payload.getDouble("lineSpacingMultiplier").toFloat())
        ReaderPreferences.setThemePreset(context, payload.getString("themePreset"))
        ReaderPreferences.setAutoScrollSpeed(context, payload.getDouble("autoScrollSpeed").toFloat())
        ReaderPreferences.setTtsSpeechRate(context, payload.getDouble("ttsSpeechRate").toFloat())
    }

    private fun requireFiniteRange(payload: JSONObject, key: String, min: Double, max: Double) {
        val value = payload.optDouble(key, Double.NaN)
        require(value.isFinite() && value in min..max) {
            "Invalid Reader setting: $key"
        }
    }

    private val allowedThemes = setOf(
        ReaderPreferences.THEME_DARK,
        ReaderPreferences.THEME_SEPIA,
        ReaderPreferences.THEME_AMOLED,
        ReaderPreferences.THEME_LIGHT
    )
}
