package com.drift.schedule.data

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var liquidGlassEnabled: Boolean
        get() = prefs.getBoolean(KEY_LIQUID_GLASS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_LIQUID_GLASS_ENABLED, value).apply()

    /**
     * Null means auto-detect from school semester / JSON.
     * Non-null (YYYY-MM-DD Monday) means user manually pinned the semester start date.
     */
    var manualSemesterStartOverride: String?
        get() = prefs.getString(KEY_MANUAL_START_OVERRIDE, null)?.takeIf { it.isNotBlank() }
        set(value) {
            val editor = prefs.edit()
            if (value.isNullOrBlank()) {
                editor.remove(KEY_MANUAL_START_OVERRIDE)
            } else {
                editor.putString(KEY_MANUAL_START_OVERRIDE, value.trim())
            }
            editor.apply()
        }

    var lastAutoSyncMillis: Long
        get() = prefs.getLong(KEY_LAST_AUTO_SYNC_MILLIS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_AUTO_SYNC_MILLIS, value).apply()

    var remoteJsonUrl: String
        get() = prefs.getString(KEY_REMOTE_JSON_URL, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_REMOTE_JSON_URL, value.trim()).apply()

    var widgetBgDimAlpha: Float
        get() = prefs.getFloat(KEY_WIDGET_BG_DIM_ALPHA, 0.28f).coerceIn(0f, 0.78f)
        set(value) = prefs.edit().putFloat(KEY_WIDGET_BG_DIM_ALPHA, value.coerceIn(0f, 0.78f)).apply()

    fun clearSyncOverride() {
        prefs.edit()
            .remove(KEY_MANUAL_START_OVERRIDE)
            .remove(KEY_LAST_AUTO_SYNC_MILLIS)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "drift_schedule_app_prefs"
        private const val KEY_LIQUID_GLASS_ENABLED = "liquid_glass_enabled"
        private const val KEY_MANUAL_START_OVERRIDE = "manual_semester_start_override"
        private const val KEY_LAST_AUTO_SYNC_MILLIS = "last_auto_sync_millis"
        private const val KEY_REMOTE_JSON_URL = "remote_json_url"
        private const val KEY_WIDGET_BG_DIM_ALPHA = "widget_bg_dim_alpha"
    }
}
