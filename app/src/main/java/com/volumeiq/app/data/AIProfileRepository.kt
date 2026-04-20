package com.volumeiq.app.data

import android.content.Context
import android.content.SharedPreferences

class AIProfileRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("ai_profiles", Context.MODE_PRIVATE)

    fun savePreference(dbRange: String, volumePercent: Float) {
        prefs.edit().putFloat(dbRange, volumePercent).apply()
    }

    fun getPreferredVolume(db: Float): Float? {
        val range = getRangeKey(db)
        return if (prefs.contains(range)) {
            prefs.getFloat(range, -1f)
        } else {
            null
        }
    }

    private fun getRangeKey(db: Float): String {
        val lower = (db / 5).toInt() * 5
        return "range_$lower"
    }
}
