package com.example.feature.backup

import android.content.Context
import com.example.core.OverlaySyncManager
import com.example.feature.reader.ReaderEventManager
import com.example.feature.reader.ReaderPreferences
import org.json.JSONObject

/**
 * Backs up only Reader configuration. The Reader database, books, library URI and SAF grants
 * remain outside this module because they are separate data and device-specific permissions.
 */
internal object ReaderSettingsBackupModule {
    const val SCHEMA_VERSION = 1

    fun export(context: Context): JSONObject {
        val prefs = context.getSharedPreferences(ReaderPreferences.PREFS_NAME, Context.MODE_PRIVATE)
        return JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("fontSizeSp", ReaderPreferences.getDefaultFontSizeSp(context).toDouble())
            .put("lineSpacingMultiplier", ReaderPreferences.getLineSpacingMultiplier(context).toDouble())
            .put("themePreset", ReaderPreferences.getThemePreset(context))
            .put("autoScrollSpeed", ReaderPreferences.getAutoScrollSpeed(context).toDouble())
            .put("ttsSpeechRate", ReaderPreferences.getTtsSpeechRate(context).toDouble())
            .put("keepScreenOn", prefs.getBoolean(ReaderPreferences.KEY_KEEP_SCREEN_ON, false))
    }

    fun validate(payload: JSONObject) {
        require(payload.optInt("schemaVersion", -1) == SCHEMA_VERSION) {
            "Unsupported Reader Settings backup schema"
        }
        require(payload.optDouble("fontSizeSp", Double.NaN).let { it.isFinite() && it in 12.0..28.0 }) {
            "Invalid Reader font size"
        }
        require(payload.optDouble("lineSpacingMultiplier", Double.NaN).let { it.isFinite() && it in 1.0..2.2 }) {
            "Invalid Reader line spacing"
        }
        require(payload.optString("themePreset") in setOf(
            ReaderPreferences.THEME_DARK,
            ReaderPreferences.THEME_SEPIA,
            ReaderPreferences.THEME_AMOLED,
            ReaderPreferences.THEME_LIGHT
        )) { "Invalid Reader theme preset" }
        require(payload.optDouble("autoScrollSpeed", Double.NaN).let { it.isFinite() && it in 0.5..3.0 }) {
            "Invalid Reader auto-scroll speed"
        }
        require(payload.optDouble("ttsSpeechRate", Double.NaN).let { it.isFinite() && it in 0.5..2.0 }) {
            "Invalid Reader TTS speech rate"
        }
        require(payload.has("keepScreenOn") && payload.opt("keepScreenOn") is Boolean) {
            "Invalid Reader keep-screen-on setting"
        }
    }

    fun restore(context: Context, payload: JSONObject) {
        validate(payload)
        ReaderPreferences.setDefaultFontSizeSp(context, payload.getDouble("fontSizeSp").toFloat())
        ReaderPreferences.setLineSpacingMultiplier(context, payload.getDouble("lineSpacingMultiplier").toFloat())
        ReaderPreferences.setThemePreset(context, payload.getString("themePreset"))
        ReaderPreferences.setAutoScrollSpeed(context, payload.getDouble("autoScrollSpeed").toFloat())
        ReaderPreferences.setTtsSpeechRate(context, payload.getDouble("ttsSpeechRate").toFloat())
        OverlaySyncManager.syncBoolean(
            context,
            ReaderPreferences.KEY_KEEP_SCREEN_ON,
            payload.getBoolean("keepScreenOn"),
            ReaderPreferences.PREFS_NAME
        )
        ReaderEventManager.notifySettingsChanged()
    }
}
