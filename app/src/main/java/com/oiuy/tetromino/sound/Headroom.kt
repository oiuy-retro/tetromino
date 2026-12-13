package com.oiuy.tetromino.sound

/**
 * Keeps everything the game plays at once below full scale, so overlapping sounds never clip.
 *
 * Each playing sound is counted by its worst case: its sample's peak times the volume it plays
 * at. A new sound is allowed only while the sum stays within [budget]. An important sound (a
 * clear, a level-up) makes room by ducking what is already playing; a minor one (a move click)
 * is played quieter, or skipped, instead. At most [maxVoices] sounds are counted at once.
 *
 * Pure (time is passed in, in seconds), so it is unit-tested; [GameSounds] applies its answers.
 */
class Headroom(val budget: Float = BUDGET, val maxVoices: Int = MAX_VOICES) {
    /** A sound that is playing: its player stream, when it ends, its volume and its sample's peak. */
    class Voice(val stream: Int, val end: Double, var volume: Float, val peak: Float) {
        val amplitude: Float get() = volume * peak
    }

    /** What to do for a new sound: play it at [volume] (0 = skip), after multiplying what is playing by [duck]. */
    data class Plan(val volume: Float, val duck: Float)

    private val playing = ArrayList<Voice>()

    /** The sounds still playing, oldest first. */
    val active: List<Voice> get() = playing

    /** The worst-case sum of everything still playing. */
    fun used(now: Double): Float {
        prune(now)
        var s = 0f
        for (v in playing) s += v.amplitude
        return s
    }

    /** Decide how a new sound with sample [peak] wanting [volume] may play now. */
    fun plan(now: Double, peak: Float, volume: Float, important: Boolean): Plan {
        if (peak <= 0f || volume <= 0f) return Plan(0f, 1f)
        val want = minOf(volume, budget / peak)
        val used = used(now)
        val full = playing.size >= maxVoices
        if (!full && used + peak * want <= budget) return Plan(want, 1f)
        if (!important) {
            if (full) return Plan(0f, 1f)
            val fits = (budget - used) / peak
            return if (fits >= want * MIN_MINOR_FRACTION) Plan(fits, 1f) else Plan(0f, 1f)
        }
        // Important: if the voices are full the player drops the oldest; then duck the rest.
        val remaining = if (full) used - playing[0].amplitude else used
        val room = budget - peak * want
        val duck = if (remaining <= room || remaining <= 0f) 1f else (room / remaining).coerceIn(0f, 1f)
        return Plan(want, duck)
    }

    /**
     * Record that a planned sound started on [stream], lasting [seconds], after applying the
     * plan's duck to what was playing. Returns the voices whose volume changed, so the player can
     * lower them.
     */
    fun started(now: Double, stream: Int, peak: Float, plan: Plan, seconds: Double): List<Voice> {
        prune(now)
        if (playing.size >= maxVoices) playing.removeAt(0)
        val changed = ArrayList<Voice>()
        if (plan.duck < 1f) for (v in playing) { v.volume *= plan.duck; changed += v }
        if (plan.volume > 0f) playing += Voice(stream, now + seconds, plan.volume, peak)
        return changed
    }

    fun clear() = playing.clear()

    private fun prune(now: Double) {
        playing.removeAll { it.end <= now }
    }

    companion object {
        /** About -1 dBFS: the most all playing sounds may add up to. */
        const val BUDGET = 0.89f
        const val MAX_VOICES = 6
        /** A minor sound that would have to play quieter than this fraction of its volume is skipped. */
        const val MIN_MINOR_FRACTION = 0.35f
    }
}
