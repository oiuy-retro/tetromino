package com.oiuy.tetromino.ui.fx

import com.oiuy.tetromino.game.ClearStrength
import com.oiuy.tetromino.game.GameEvent

/** One vibration: start time in seconds (screen clock), length in ms, strength 1..255. */
data class Pulse(val at: Double, val millis: Long, val amplitude: Int)

/**
 * Turns game events into vibration pulses that never run into each other. Pure state with
 * no Android dependencies; the screen feeds it events and plays what [due] returns.
 *
 * - Rotate: a light tick. Skipped if it would land on top of another pulse, so fast taps
 *   never smear into a buzz.
 * - Hard drop landing: a short firm knock.
 * - Line clear or scoring T-spin: a stronger pulse that gets longer (and stronger) with
 *   more lines, bigger combos and higher points. It waits for a clear [GAP] after the
 *   landing knock, so the two are felt as two separate hits.
 */
class HapticScheduler {
    private val queue = ArrayDeque<Pulse>()
    /** End time of the last pulse handed out or queued. */
    private var busyUntil = Double.NEGATIVE_INFINITY

    val pending: Int get() = queue.size

    fun onEvent(event: GameEvent, now: Double) {
        when (event) {
            is GameEvent.Rotated -> rotate(now)
            is GameEvent.HardDropLanded -> schedule(now, LAND_MS, LAND_AMP)
            is GameEvent.LinesCleared -> clear(now, event.strength)
            is GameEvent.TSpinScored -> clear(now, ClearStrength.of(event.result))
        }
    }

    private fun rotate(now: Double) {
        // A tick only when the motor is free; never queue rotations behind other pulses.
        if (now < busyUntil + GAP) return
        schedule(now, ROTATE_MS, ROTATE_AMP)
    }

    private fun clear(now: Double, strength: Float) {
        schedule(now, clearMillis(strength), clearAmplitude(strength))
    }

    private fun schedule(now: Double, millis: Long, amplitude: Int) {
        val start = maxOf(now, busyUntil + GAP)
        // Drop anything that would start uselessly late (a long backlog).
        if (start - now > MAX_DELAY) return
        queue.addLast(Pulse(start, millis, amplitude))
        busyUntil = start + millis / 1000.0
    }

    /** Remove and pass to [play] every pulse whose start time has come. */
    inline fun due(now: Double, play: (Pulse) -> Unit) {
        while (true) {
            val p = peek() ?: return
            if (p.at > now + 1e-9) return
            poll()
            play(p)
        }
    }

    fun peek(): Pulse? = queue.firstOrNull()
    fun poll(): Pulse? = queue.removeFirstOrNull()

    /** Forget pending pulses (pause, restart). */
    fun cancel() {
        queue.clear()
        busyUntil = Double.NEGATIVE_INFINITY
    }

    companion object {
        /** Quiet time between two pulses so each is felt on its own. */
        const val GAP = 0.07
        const val MAX_DELAY = 0.5
        const val ROTATE_MS = 12L
        const val ROTATE_AMP = 60
        const val LAND_MS = 30L
        const val LAND_AMP = 210

        /** A single is about 50 ms; a Tetris about 105 ms; big combos up to 320 ms. */
        fun clearMillis(strength: Float): Long = (50f + 37f * (strength - 1f)).toLong().coerceIn(40L, 320L)

        fun clearAmplitude(strength: Float): Int = (150f + 22f * (strength - 1f)).toInt().coerceIn(120, 255)
    }
}
