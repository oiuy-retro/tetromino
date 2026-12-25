package com.oiuy.tetromino.sound

import com.oiuy.tetromino.game.ClearStrength
import com.oiuy.tetromino.game.GameEvent
import com.oiuy.tetromino.game.TSpin
import kotlin.math.pow

/**
 * One sound to play: which, how loud (0..1), at what playback rate (pitch, 0.5..2) and how many
 * seconds from now.
 */
data class Cue(val id: SoundId, val volume: Float, val rate: Float = 1f, val delay: Double = 0.0)

/**
 * Turns game events into [Cue]s. Pure, so it is unit-tested; the Android player only plays what
 * this returns. Fast repeats (sideways moves, held soft drop) are thinned so they never become
 * a buzz.
 */
class SoundCues {
    private val lastPlayed = HashMap<SoundId, Double>()

    fun cues(event: GameEvent, now: Double): List<Cue> = when (event) {
        GameEvent.Moved -> throttled(SoundId.MOVE, now, MOVE_GAP, 0.35f)
        GameEvent.Rotated -> throttled(SoundId.ROTATE, now, ROTATE_GAP, 0.5f)
        GameEvent.SoftDropped -> throttled(SoundId.SOFT_DROP, now, SOFT_DROP_GAP, 0.5f)
        GameEvent.Locked -> listOf(Cue(SoundId.LOCK, 0.75f))
        GameEvent.Held -> listOf(Cue(SoundId.HOLD, 0.6f))
        is GameEvent.HardDropLanded -> listOf(Cue(SoundId.HARD_DROP, hardDropVolume(event.rows)))
        is GameEvent.LinesCleared -> clear(event)
        is GameEvent.TSpinScored -> listOf(Cue(SoundId.TSPIN, 0.8f))
        is GameEvent.LevelUp -> listOf(Cue(SoundId.LEVEL_UP, 0.8f, delay = LEVEL_UP_DELAY))
        GameEvent.GameOver -> listOf(Cue(SoundId.GAME_OVER, 0.9f))
        // Versus win: the level-up fanfare while the stack flies away.
        GameEvent.Won -> listOf(Cue(SoundId.LEVEL_UP, 0.9f))
        // Versus: rising garbage lands with a heavy knock; sending has its own clear sound already.
        is GameEvent.GarbageRisen -> listOf(Cue(SoundId.LOCK, 1.0f))
        is GameEvent.GarbageSent -> emptyList()
        // Surge: the fanfare as it starts; packed lines thud softly into the pile.
        GameEvent.SurgeStarted -> listOf(Cue(SoundId.LEVEL_UP, 0.7f))
        is GameEvent.SurgePacked -> listOf(Cue(packId(event.lines), 0.5f))
    }

    private fun throttled(id: SoundId, now: Double, gap: Double, volume: Float): List<Cue> {
        val last = lastPlayed[id]
        if (last != null && now - last < gap && now >= last) return emptyList()
        lastPlayed[id] = now
        return listOf(Cue(id, volume))
    }

    private fun packId(lines: Int): SoundId = when (lines.coerceIn(1, 4)) {
        1 -> SoundId.CLEAR_1
        2 -> SoundId.CLEAR_2
        3 -> SoundId.CLEAR_3
        else -> SoundId.CLEAR_4
    }

    private fun clear(event: GameEvent.LinesCleared): List<Cue> {
        val id = when (event.lines.coerceIn(1, 4)) {
            1 -> SoundId.CLEAR_1
            2 -> SoundId.CLEAR_2
            3 -> SoundId.CLEAR_3
            else -> SoundId.CLEAR_4
        }
        val out = ArrayList<Cue>(3)
        out += Cue(id, clearVolume(event.strength))
        val result = event.result ?: return out
        if (result.tSpin != TSpin.NONE) out += Cue(SoundId.TSPIN, 0.7f)
        if (result.combo >= 1) out += Cue(SoundId.COMBO, 0.7f, comboRate(result.combo), COMBO_DELAY)
        return out
    }

    companion object {
        const val MOVE_GAP = 0.035
        const val ROTATE_GAP = 0.03
        /** Held soft drop moves a row every few frames; at most this often a stone click. */
        const val SOFT_DROP_GAP = 0.075
        const val COMBO_DELAY = 0.09
        /** Lets the clear sound speak first. */
        const val LEVEL_UP_DELAY = 0.35

        /** Semitones above the combo sound's own pitch for combo 1, 2, 3...; tops out an octave up. */
        val COMBO_STEPS = intArrayOf(0, 2, 4, 7, 9, 12)

        fun comboRate(combo: Int): Float {
            val step = COMBO_STEPS[(combo - 1).coerceIn(0, COMBO_STEPS.size - 1)]
            return 2.0.pow(step / 12.0).toFloat()
        }

        /** A longer drop lands a little harder, but a hard drop is never loud: it happens all game. */
        fun hardDropVolume(rows: Int): Float = 0.32f + 0.13f * (rows.coerceIn(0, 16) / 16f)

        /** Bigger clears are louder, from about 0.75 for a single up to 1. */
        fun clearVolume(strength: Float): Float {
            val u = ((strength - 1f) / (ClearStrength.MAX - 1f)).coerceIn(0f, 1f)
            return 0.75f + 0.25f * u.pow(0.6f)
        }
    }
}
