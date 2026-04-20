package com.volumeiq.app.data

import android.content.Context
import android.content.SharedPreferences

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("volumeiq_prefs", Context.MODE_PRIVATE)

    var isActive: Boolean
        get() = prefs.getBoolean("is_active", false)
        set(value) = prefs.edit().putBoolean("is_active", value).apply()

    var sensitivity: Int
        get() = prefs.getInt("sensitivity", 50)
        set(value) = prefs.edit().putInt("sensitivity", value).apply()

    var reactionSpeed: Int
        get() = prefs.getInt("reaction_speed", 50)
        set(value) = prefs.edit().putInt("reaction_speed", value).apply()

    var mode: String
        get() = prefs.getString("mode", "balanced") ?: "balanced"
        set(value) = prefs.edit().putString("mode", value).apply()

    var runInBackground: Boolean
        get() = prefs.getBoolean("run_in_background", true)
        set(value) = prefs.edit().putBoolean("run_in_background", value).apply()
        
    var lastKnownState: String
        get() = prefs.getString("last_known_state", "NORMAL") ?: "NORMAL"
        set(value) = prefs.edit().putString("last_known_state", value).apply()

    var activeMode: String
        get() = prefs.getString("active_mode", "COLLEGE") ?: "COLLEGE"
        set(value) = prefs.edit().putString("active_mode", value).apply()
}
