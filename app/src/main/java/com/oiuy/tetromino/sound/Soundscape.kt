package com.oiuy.tetromino.sound

/** The sounds the game plays. Each soundscape makes its own version of every one. */
enum class SoundId {
    MOVE,
    ROTATE,
    SOFT_DROP,
    LOCK,
    HARD_DROP,
    HOLD,
    CLEAR_1,
    CLEAR_2,
    CLEAR_3,
    CLEAR_4,
    TSPIN,
    /** Played over a clear that continues a combo; the player raises its pitch with the combo. */
    COMBO,
    LEVEL_UP,
    GAME_OVER,
}

/** A soundscape renders every [SoundId]. Some sounds have several takes so repeats differ. */
internal interface Voices {
    fun variants(id: SoundId): Int = 1

    /** The finished sound (mono, [Synth.SR] Hz, peak below 1). */
    fun render(id: SoundId, variant: Int): FloatArray

    /** How far (as a fraction) the player may randomly shift each play's pitch, for natural sounds. */
    fun pitchJitter(id: SoundId): Float = 0f

    /** How far (as a fraction) the player may randomly lower each play's volume, so repeats differ. */
    fun volumeJitter(id: SoundId): Float = 0f

    /** This set's own loudness for [id], multiplied into the game's volume for it (0..1). */
    fun level(id: SoundId): Float = 1f

    /**
     * True when [id]'s takes are notes in rising order and each play should step to a neighbouring
     * one (a little tune) instead of a random take.
     */
    fun walksTakes(id: SoundId): Boolean = false
}

/** The sound sets offered in Options. [OFF] plays nothing. */
enum class Soundscape(val label: String, val description: String) {
    ZEN("Zen", "Go stones on a wooden board, raked gravel, moving water"),
    ARCADE("Arcade", "Wood blocks, mallets, drums and brass in the style of late-90s arcade cabinets"),
    CRYSTAL("Crystal", "Glass chimes and marimba that wander through one calm scale"),
    HANDHELD("Handheld", "Tiny chip blips, glides and echoes in the style of a mid-2000s pocket console"),
    OFF("Off", "No sound"),
    ;

    internal fun voices(): Voices? = when (this) {
        ZEN -> ZenVoices
        ARCADE -> ArcadeVoices
        CRYSTAL -> CrystalVoices
        HANDHELD -> HandheldVoices
        OFF -> null
    }

    companion object {
        val DEFAULT = ZEN

        /** Parse a saved name, falling back to [DEFAULT] for anything unknown. */
        fun fromName(name: String?): Soundscape = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
