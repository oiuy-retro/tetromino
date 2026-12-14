package com.oiuy.tetromino.ai

/**
 * What the player's AI assistance (the rotation assist and hype mode) aims for. The CPU opponent
 * always plays [BALANCED].
 */
enum class AssistStyle(val label: String, val description: String) {
    BALANCED("Balanced", "Plays it safe and clears whatever helps most, as before."),
    TSPIN("T-spin", "Builds slots a T piece can spin into, and saves T pieces for them."),
    TETRIS("Tetris", "Keeps the right-hand column open and holds out for four-line clears."),
    COMBO("Combo", "Keeps rows nearly full and clears one after another without a break."),
    FULL_CLEAR("Full clear", "Keeps the stack low, flat and gap-free, aiming to empty the whole board.");

    companion object {
        fun fromName(name: String?): AssistStyle = entries.firstOrNull { it.name == name } ?: BALANCED
    }
}
