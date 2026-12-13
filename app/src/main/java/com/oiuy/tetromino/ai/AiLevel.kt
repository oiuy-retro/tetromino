package com.oiuy.tetromino.ai

/**
 * Difficulty levels for the computer opponent. Each level differs in how fast it thinks and
 * presses, how often it settles for a worse spot, whether it uses hold, tucks and T-spins,
 * whether it plans with the next piece, and how ambitious its stacking is.
 */
enum class AiLevel(
    val label: String,
    val description: String,
    /** Seconds before the first input on each new piece. */
    val thinkSeconds: Double,
    /** Seconds between inputs (moves, turns, soft-drop rows). */
    val actionSeconds: Double,
    /** Chance of picking one of the next-best spots instead of the best. */
    val mistakeChance: Double,
    /** How many of the best spots a mistake chooses from. */
    val mistakePool: Int,
    val usesHold: Boolean,
    /** Searches tucks under overhangs and T-spin slots, not only straight drops. */
    val usesSoftDrop: Boolean,
    /** Plans each piece together with the next one. */
    val lookahead: Boolean,
    /** 0 = clears lines as soon as it can; 1 = builds for four-line clears and T-spins. */
    val ambition: Double,
) {
    ROOKIE("Rookie", "Slow and makes plenty of mistakes", 0.85, 0.20, 0.22, 4, false, false, false, 0.0),
    CASUAL("Casual", "Steady, still slips up", 0.55, 0.13, 0.12, 3, false, false, false, 0.0),
    SKILLED("Skilled", "Uses hold, tucks and builds for four-line clears", 0.32, 0.085, 0.07, 3, true, true, false, 0.7),
    EXPERT("Expert", "Quick, plans a piece ahead, takes T-spins it finds", 0.18, 0.055, 0.02, 2, true, true, true, 1.0),
    MASTER("Master", "Very fast and almost never wrong", 0.07, 0.03, 0.0, 1, true, true, true, 1.0);

    companion object {
        fun fromName(name: String?): AiLevel = entries.firstOrNull { it.name == name } ?: CASUAL
    }
}
