package com.oiuy.tetromino.ai

/**
 * How one computer opponent plays: how fast it thinks and presses, how often it settles for a
 * worse spot, whether it uses hold, tucks and T-spins, whether it plans with the next piece,
 * and how ambitious its stacking is.
 */
data class AiProfile(
    /** Seconds before the first input on each new piece. */
    val thinkSeconds: Double,
    /** Seconds between inputs (moves, turns, soft-drop rows). */
    val actionSeconds: Double,
    /** Chance of picking one of the next-best spots instead of the best. */
    val mistakeChance: Double,
    /** How many of the best spots a mistake chooses from. */
    val mistakePool: Int,
    val usesHold: Boolean = false,
    /** Searches tucks under overhangs and T-spin slots, not only straight drops. */
    val usesSoftDrop: Boolean = false,
    /** Plans each piece together with the next one. */
    val lookahead: Boolean = false,
    /** 0 = clears lines as soon as it can; 1 = builds for four-line clears and T-spins. */
    val ambition: Double = 0.0,
) {
    companion object {
        /** The gentlest of the first set of levels; now the top of the ten levels players pick from. */
        val ROOKIE = AiProfile(0.85, 0.20, 0.22, 4)

        // Stronger players the engine can be, kept for tests and possible harder levels later.
        val CASUAL = AiProfile(0.55, 0.13, 0.12, 3)
        val SKILLED = AiProfile(0.32, 0.085, 0.07, 3, usesHold = true, usesSoftDrop = true, ambition = 0.7)
        val EXPERT = AiProfile(0.18, 0.055, 0.02, 2, usesHold = true, usesSoftDrop = true, lookahead = true, ambition = 1.0)
        val MASTER = AiProfile(0.07, 0.03, 0.0, 1, usesHold = true, usesSoftDrop = true, lookahead = true, ambition = 1.0)
    }
}

/**
 * The ten CPU levels a player picks from. Level 10 plays like the first version's easiest
 * level; every level below it thinks longer, presses more slowly and slips up more often.
 */
enum class AiLevel(val label: String, val description: String, val profile: AiProfile) {
    LEVEL_1("Dozy", "Very slow, often puts pieces in odd places", AiProfile(3.2, 0.60, 0.55, 8)),
    LEVEL_2("Sleepy", "Very slow, makes lots of mistakes", AiProfile(2.8, 0.52, 0.50, 7)),
    LEVEL_3("Easy", "Slow, makes lots of mistakes", AiProfile(2.4, 0.46, 0.45, 7)),
    LEVEL_4("Relaxed", "Slow and careless", AiProfile(2.1, 0.40, 0.40, 6)),
    LEVEL_5("Steady", "Unhurried, slips up often", AiProfile(1.8, 0.35, 0.36, 6)),
    LEVEL_6("Keen", "A little quicker, still slips up often", AiProfile(1.55, 0.31, 0.32, 5)),
    LEVEL_7("Sharp", "Quicker, fewer slips", AiProfile(1.35, 0.27, 0.29, 5)),
    LEVEL_8("Quick", "Quick, still makes mistakes", AiProfile(1.15, 0.24, 0.26, 5)),
    LEVEL_9("Tough", "Quick and fairly steady", AiProfile(1.0, 0.22, 0.24, 4)),
    LEVEL_10("Fierce", "The quickest, with the fewest slips", AiProfile.ROOKIE);

    companion object {
        /** Saved choice, or level 3. The first version's easiest level, Rookie, is level 10. */
        fun fromName(name: String?): AiLevel = when (name) {
            "ROOKIE" -> LEVEL_10
            else -> entries.firstOrNull { it.name == name } ?: LEVEL_3
        }
    }
}
