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
 * - Line clear or scoring T-spin: one beat per line (a single is one beat, a Tetris is
 *   four, the last one long), each beat stronger and longer for bigger clears, combos and
 *   higher points. Counting beats makes every clear size easy to tell apart. In a combo
 *   chain, quick ticks follow the beats, one per step of the chain and each a little
 *   stronger, so a 5 combo feels deeper than a 2 combo. The pattern
 *   waits for a clear [GAP] after the landing knock, and every beat has a [GAP] before the
 *   next, so nothing blurs together.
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
            is GameEvent.LinesCleared -> clear(
                now, event.lines, event.result?.combo ?: 0, event.strength, event.result?.perfectClear == true,
            )
            is GameEvent.TSpinScored -> clear(now, 0, event.result.combo, ClearStrength.of(event.result), false)
            // Versus: garbage pushing the stack up is a firm, longer knock.
            is GameEvent.GarbageRisen -> schedule(now, GARBAGE_MS, GARBAGE_AMP)
            else -> {}
        }
    }

    private fun rotate(now: Double) {
        // A tick only when the motor is free; never queue rotations behind other pulses.
        if (now < busyUntil + GAP) return
        schedule(now, ROTATE_MS, ROTATE_AMP)
    }

    private fun clear(now: Double, lines: Int, combo: Int, strength: Float, perfect: Boolean) {
        val beats = clearPattern(lines, combo, strength, perfect)
        // The whole pattern goes or none of it, so a clear is never cut short.
        if (maxOf(now, busyUntil + GAP) - now > MAX_DELAY) return
        for ((ms, amp) in beats) schedule(now, ms, amp, force = true)
    }

    private fun schedule(now: Double, millis: Long, amplitude: Int, force: Boolean = false) {
        val start = maxOf(now, busyUntil + GAP)
        // Drop anything that would start uselessly late (a long backlog).
        if (!force && start - now > MAX_DELAY) return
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
        const val LAND_MS = 25L
        const val LAND_AMP = 150
        const val GARBAGE_MS = 45L
        const val GARBAGE_AMP = 210

        /** Beat length in ms: 55 for a single, 85 for a Tetris, longer with combos (max 140). */
        fun beatMillis(strength: Float): Long = (55f + 10f * (strength - 1f)).toLong().coerceIn(45L, 140L)

        /** Beat strength: 190 for a single up to full (255) by a Tetris. */
        fun beatAmplitude(strength: Float): Int = (190f + 22f * (strength - 1f)).toInt().coerceIn(170, 255)

        /** The long final beat of a Tetris (and of anything at least that big). */
        fun finaleMillis(strength: Float): Long = (160f + 30f * (strength - 4f)).toLong().coerceIn(160L, 320L)

        /** Combo ticks: short, so they read as a different feel from the line beats. */
        const val COMBO_TICK_MS = 22L
        const val MAX_COMBO_TICKS = 7

        /** Strength of combo tick [i] (0-based): each step of the chain hits a bit harder. */
        fun comboTickAmplitude(i: Int): Int = (130 + 18 * i).coerceAtMost(255)

        /**
         * The pulses for a clear, as (ms, amplitude): one beat per line (a scoring T-spin with
         * no lines gets one). From Tetris strength up the last beat is long. Then one quick
         * tick per combo step, up to [MAX_COMBO_TICKS], each stronger than the last. A
         * perfect clear ends with one more long beat.
         */
        fun clearPattern(lines: Int, combo: Int, strength: Float, perfect: Boolean = false): List<Pair<Long, Int>> {
            val count = lines.coerceIn(1, 4)
            val ms = beatMillis(strength)
            val amp = beatAmplitude(strength)
            val out = ArrayList<Pair<Long, Int>>(count + MAX_COMBO_TICKS + 1)
            repeat(count) { out += ms to amp }
            if (strength >= 4f) out[out.lastIndex] = finaleMillis(strength) to 255
            repeat(combo.coerceIn(0, MAX_COMBO_TICKS)) { out += COMBO_TICK_MS to comboTickAmplitude(it) }
            if (perfect) out += 300L to 255
            return out
        }
    }
}
