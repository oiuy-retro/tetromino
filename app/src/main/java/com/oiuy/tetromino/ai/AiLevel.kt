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
    /**
     * 0 to 1: how much it notices beyond its own stack (see [Tactician]): when garbage will rise,
     * how close the opponent is to the top and what it is about to send, the clock and the
     * scores in score attack, and when a surge pays off. 0 plays as the first versions did.
     */
    val awareness: Double = 0.0,
) {
    companion object {
        /** The gentlest of the first set of levels; now level 10 of the twenty. */
        val ROOKIE = AiProfile(0.85, 0.20, 0.22, 4)

        // The rest of the first set, now levels 13, 16, 18 and 19.
        val CASUAL = AiProfile(0.55, 0.13, 0.12, 3)
        val SKILLED = AiProfile(0.32, 0.085, 0.07, 3, usesHold = true, usesSoftDrop = true, ambition = 0.7)
        val EXPERT = AiProfile(0.18, 0.055, 0.02, 2, usesHold = true, usesSoftDrop = true, lookahead = true, ambition = 1.0)
        val MASTER = AiProfile(0.07, 0.03, 0.0, 1, usesHold = true, usesSoftDrop = true, lookahead = true, ambition = 1.0)
    }
}

/** Awareness each CPU level adds (see [AiLevel]). */
private const val AWARENESS_STEP = 0.05

/**
 * The twenty CPU levels a player picks from. Level 10 plays like the first version's easiest
 * level. Levels 1 to 9 think longer, press more slowly and slip up more often than it; levels
 * 11 to 20 step up through the stronger players (hold, tucks, T-spins, planning a piece ahead)
 * to a level 20 that is quicker than the first version's Master. Awareness of the match around
 * it (see [AiProfile.awareness]) grows with the level, 0.05 a level, so level 20 notices
 * everything and level 1 next to nothing.
 */
enum class AiLevel(val label: String, val description: String, base: AiProfile) {
    LEVEL_1("Dozy", "Very slow, often puts pieces in odd places", AiProfile(3.2, 0.60, 0.55, 8)),
    LEVEL_2("Sleepy", "Very slow, makes lots of mistakes", AiProfile(2.8, 0.52, 0.50, 7)),
    LEVEL_3("Easy", "Slow, makes lots of mistakes", AiProfile(2.4, 0.46, 0.45, 7)),
    LEVEL_4("Relaxed", "Slow and careless", AiProfile(2.1, 0.40, 0.40, 6)),
    LEVEL_5("Steady", "Unhurried, slips up often", AiProfile(1.8, 0.35, 0.36, 6)),
    LEVEL_6("Keen", "A little quicker, still slips up often", AiProfile(1.55, 0.31, 0.32, 5)),
    LEVEL_7("Sharp", "Quicker, fewer slips", AiProfile(1.35, 0.27, 0.29, 5)),
    LEVEL_8("Quick", "Quick, still makes mistakes", AiProfile(1.15, 0.24, 0.26, 5)),
    LEVEL_9("Tough", "Quick and fairly steady", AiProfile(1.0, 0.22, 0.24, 4)),
    LEVEL_10("Fierce", "Quick, still slips up now and then", AiProfile.ROOKIE),
    LEVEL_11("Bold", "Faster, fewer slips", AiProfile(0.72, 0.17, 0.18, 4)),
    LEVEL_12("Bright", "Faster again, clears lines as they come", AiProfile(0.62, 0.145, 0.14, 3)),
    LEVEL_13("Fast", "Steady and fast", AiProfile.CASUAL),
    LEVEL_14("Clever", "Starts using hold and tucks pieces under overhangs",
        AiProfile(0.45, 0.11, 0.10, 3, usesHold = true, usesSoftDrop = true, ambition = 0.3)),
    LEVEL_15("Skilled", "Builds for four-line clears now and then",
        AiProfile(0.38, 0.095, 0.08, 3, usesHold = true, usesSoftDrop = true, ambition = 0.6)),
    LEVEL_16("Expert", "Builds for four-line clears", AiProfile.SKILLED),
    LEVEL_17("Cunning", "Plans a piece ahead",
        AiProfile(0.25, 0.07, 0.045, 2, usesHold = true, usesSoftDrop = true, lookahead = true, ambition = 0.9)),
    LEVEL_18("Ace", "Very quick, takes T-spins it finds", AiProfile.EXPERT),
    LEVEL_19("Master", "Very fast and never settles for a worse spot", AiProfile.MASTER),
    LEVEL_20("Grandmaster", "The fastest there is",
        AiProfile(0.035, 0.018, 0.0, 1, usesHold = true, usesSoftDrop = true, lookahead = true, ambition = 1.0));

    /** How this level plays: its base profile, with awareness set by the level. */
    val profile: AiProfile = base.copy(awareness = (ordinal + 1) * AWARENESS_STEP)

    companion object {
        /** Saved choice, or level 3. The first version's five levels map onto their place in the twenty. */
        fun fromName(name: String?): AiLevel = when (name) {
            "ROOKIE" -> LEVEL_10
            "CASUAL" -> LEVEL_13
            "SKILLED" -> LEVEL_16
            "EXPERT" -> LEVEL_18
            "MASTER" -> LEVEL_19
            else -> entries.firstOrNull { it.name == name } ?: LEVEL_3
        }
    }
}
