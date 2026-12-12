package com.f2l.downloader

import android.content.Context

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("f2l_settings", Context.MODE_PRIVATE)

    var wifiOnly: Boolean
        get() = prefs.getBoolean("wifi_only", false)
        set(v) = prefs.edit().putBoolean("wifi_only", v).apply()

    var notifications: Boolean
        get() = prefs.getBoolean("notifications", true)
        set(v) = prefs.edit().putBoolean("notifications", v).apply()

    var autoResume: Boolean
        get() = prefs.getBoolean("auto_resume", true)
        set(v) = prefs.edit().putBoolean("auto_resume", v).apply()

    var retryAttempts: Int
        get() = prefs.getInt("retry_attempts", 3)
        set(v) = prefs.edit().putInt("retry_attempts", v).apply()

    var defaultConnections: Int
        get() = prefs.getInt("default_connections", 8)
        set(v) = prefs.edit().putInt("default_connections", v).apply()

    /** Download speed cap in KB/s per download. 0 = unlimited. */
    var speedLimitKBps: Int
        get() = prefs.getInt("speed_limit_kbps", 0)
        set(v) = prefs.edit().putInt("speed_limit_kbps", v).apply()

    var defaultFolderUri: String?
        get() = prefs.getString("default_folder", null)
        set(v) = prefs.edit().putString("default_folder", v).apply()

    /** "dark" or "light" */
    var themeMode: String
        get() = prefs.getString("theme_mode", "dark") ?: "dark"
        set(v) = prefs.edit().putString("theme_mode", v).apply()

    var autoUpdateCheck: Boolean
        get() = prefs.getBoolean("auto_update_check", true)
        set(v) = prefs.edit().putBoolean("auto_update_check", v).apply()

    var lastUpdateCheck: Long
        get() = prefs.getLong("last_update_check", 0L)
        set(v) = prefs.edit().putLong("last_update_check", v).apply()

    var guideSeen: Boolean
        get() = prefs.getBoolean("guide_seen", false)
        set(v) = prefs.edit().putBoolean("guide_seen", v).apply()

    // ---- v3.10 ----
    /** ask / 2160 / 1440 / 1080 / 720 / 480 / audio */
    var ytDefaultQuality: String
        get() = prefs.getString("yt_default_quality", "ask") ?: "ask"
        set(v) = prefs.edit().putString("yt_default_quality", v).apply()

    /** How many downloads run at once; the rest wait in the queue. */
    var maxParallel: Int
        get() = prefs.getInt("max_parallel", 3)
        set(v) = prefs.edit().putInt("max_parallel", v).apply()

    /** Finished / failed notifications make no sound and no vibration. */
    var quietNotifications: Boolean
        get() = prefs.getBoolean("quiet_notifications", false)
        set(v) = prefs.edit().putBoolean("quiet_notifications", v).apply()

    /** Do not update the live progress notification; only tell when finished. */
    var notifyOnlyWhenDone: Boolean
        get() = prefs.getBoolean("notify_only_done", false)
        set(v) = prefs.edit().putBoolean("notify_only_done", v).apply()

    /** ocean / aurora / sunset */
    var accentTheme: String
        get() = prefs.getString("accent_theme", "ocean") ?: "ocean"
        set(v) = prefs.edit().putString("accent_theme", v).apply()

    var amoled: Boolean
        get() = prefs.getBoolean("amoled", false)
        set(v) = prefs.edit().putBoolean("amoled", v).apply()

    var defaultUserAgent: String
        get() = prefs.getString("default_ua", "") ?: ""
        set(v) = prefs.edit().putString("default_ua", v).apply()

    var defaultReferer: String
        get() = prefs.getString("default_referer", "") ?: ""
        set(v) = prefs.edit().putString("default_referer", v).apply()

    var clipboardBanner: Boolean
        get() = prefs.getBoolean("clipboard_banner", true)
        set(v) = prefs.edit().putBoolean("clipboard_banner", v).apply()

    var confirmDelete: Boolean
        get() = prefs.getBoolean("confirm_delete", true)
        set(v) = prefs.edit().putBoolean("confirm_delete", v).apply()

    /** Remove half-downloaded data when a download finally fails (retry then starts from 0). */
    var cleanOnFail: Boolean
        get() = prefs.getBoolean("clean_on_fail", false)
        set(v) = prefs.edit().putBoolean("clean_on_fail", v).apply()

    /** Settings as JSON for backup (folder permission can not be moved between installs, so it is left out). */
    fun exportJson(): org.json.JSONObject {
        val o = org.json.JSONObject()
        prefs.all.forEach { (k, v) ->
            if (k != "default_folder" && k != "last_update_check" && v != null) o.put(k, v)
        }
        return o
    }

    fun importJson(o: org.json.JSONObject) {
        val e = prefs.edit()
        o.keys().forEach { k ->
            if (k == "default_folder") return@forEach
            when (val v = o.get(k)) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Long -> e.putLong(k, v)
                is Double -> e.putFloat(k, v.toFloat())
                is String -> e.putString(k, v)
            }
        }
        e.apply()
    }
}
