package com.oiuy.tetromino

import android.content.Context
import com.oiuy.tetromino.sound.Soundscape

/** Persisted options (SharedPreferences). */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("tetromino", Context.MODE_PRIVATE)

    var tapRotatesClockwise: Boolean
        get() = prefs.getBoolean("tap_cw", true)
        set(v) = prefs.edit().putBoolean("tap_cw", v).apply()

    /** The block style picked in Options, used on every level; null shuffles the styles each game. */
    var fixedTileStyle: com.oiuy.tetromino.ui.TileStyle?
        get() = prefs.getString("tile_style", null)?.let { name ->
            com.oiuy.tetromino.ui.TileStyle.entries.firstOrNull { it.name == name }
        }
        set(v) = prefs.edit().putString("tile_style", v?.name).apply()

    var startLevel: Int
        get() = prefs.getInt("start_level", 1)
        set(v) = prefs.edit().putInt("start_level", v.coerceIn(1, 15)).apply()

    var highScore: Long
        get() = prefs.getLong("high_score", 0L)
        set(v) = prefs.edit().putLong("high_score", v).apply()

    /** Rules last picked for a match against the computer. */
    var versusRules: com.oiuy.tetromino.versus.VersusRules
        get() = com.oiuy.tetromino.versus.VersusRules.fromName(prefs.getString("versus_rules", null))
        set(v) = prefs.edit().putString("versus_rules", v.name).apply()

    /** CPU level last picked for a match against the computer. */
    var aiLevel: com.oiuy.tetromino.ai.AiLevel
        get() = com.oiuy.tetromino.ai.AiLevel.fromName(prefs.getString("ai_level", null))
        set(v) = prefs.edit().putString("ai_level", v.name).apply()

    /** One-hand rotation assist: the CPU picks each new piece's orientation. Off by default. */
    var rotationAssistOn: Boolean
        get() = prefs.getBoolean("assist_on", false)
        set(v) = prefs.edit().putBoolean("assist_on", v).apply()

    /** How strong the rotation assist is, as a CPU level; the strongest level until one is picked. */
    var rotationAssistLevel: com.oiuy.tetromino.ai.AiLevel
        get() = prefs.getString("assist_level", null)
            ?.let { name -> com.oiuy.tetromino.ai.AiLevel.entries.firstOrNull { it.name == name } }
            ?: com.oiuy.tetromino.ai.AiLevel.entries.last()
        set(v) = prefs.edit().putString("assist_level", v.name).apply()

    /** The assist level to play with, or null when the assist is off. */
    val rotationAssist: com.oiuy.tetromino.ai.AiLevel?
        get() = if (rotationAssistOn) rotationAssistLevel else null

    /** Hype mode: the CPU deals pieces in the order it thinks helps most. Off by default. */
    var hypeOn: Boolean
        get() = prefs.getBoolean("hype_on", false)
        set(v) = prefs.edit().putBoolean("hype_on", v).apply()

    /** How strong hype mode is, as a CPU level; starts at the rotation assist's level. */
    var hypeLevel: com.oiuy.tetromino.ai.AiLevel
        get() = prefs.getString("hype_level", null)
            ?.let { name -> com.oiuy.tetromino.ai.AiLevel.entries.firstOrNull { it.name == name } }
            ?: rotationAssistLevel
        set(v) = prefs.edit().putString("hype_level", v.name).apply()

    /** The hype level to play with, or null when hype mode is off. */
    val hype: com.oiuy.tetromino.ai.AiLevel?
        get() = if (hypeOn) hypeLevel else null

    /** What the rotation assist and hype mode aim for. Balanced (as before) until one is picked. */
    var assistStyle: com.oiuy.tetromino.ai.AssistStyle
        get() = com.oiuy.tetromino.ai.AssistStyle.fromName(prefs.getString("assist_style", null))
        set(v) = prefs.edit().putString("assist_style", v.name).apply()

    /** Best score in Classic (true random) games, kept apart from the main high score. */
    /** Surge (Options > Gameplay): cleared lines can pack at the bottom into one big clear. Off by default. */
    var surgeOn: Boolean
        get() = prefs.getBoolean("surge_on", false)
        set(v) = prefs.edit().putBoolean("surge_on", v).apply()

    var classicHighScore: Long
        get() = prefs.getLong("classic_high_score", 0L)
        set(v) = prefs.edit().putLong("classic_high_score", v).apply()

    /** Chosen sound set; [Soundscape.OFF] for no sound. */
    var soundscape: Soundscape
        get() = Soundscape.fromName(prefs.getString("soundscape", null))
        set(v) = prefs.edit().putString("soundscape", v.name).apply()
}
