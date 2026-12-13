package com.oiuy.tetromino

import android.content.Context
import com.oiuy.tetromino.sound.Soundscape

/** Persisted options (SharedPreferences). */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("tetromino", Context.MODE_PRIVATE)

    var tapRotatesClockwise: Boolean
        get() = prefs.getBoolean("tap_cw", true)
        set(v) = prefs.edit().putBoolean("tap_cw", v).apply()

    var startLevel: Int
        get() = prefs.getInt("start_level", 1)
        set(v) = prefs.edit().putInt("start_level", v.coerceIn(1, 15)).apply()

    var highScore: Long
        get() = prefs.getLong("high_score", 0L)
        set(v) = prefs.edit().putLong("high_score", v).apply()

    /** Chosen sound set; [Soundscape.OFF] for no sound. */
    var soundscape: Soundscape
        get() = Soundscape.fromName(prefs.getString("soundscape", null))
        set(v) = prefs.edit().putString("soundscape", v.name).apply()
}
