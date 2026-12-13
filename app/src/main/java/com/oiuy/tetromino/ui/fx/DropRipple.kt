package com.oiuy.tetromino.ui.fx

import com.oiuy.tetromino.game.GameEvent
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * A ring that spreads out from where a hard-dropped piece lands. As the ring passes a
 * block it lights up for a moment and lifts toward the player, so the hit travels across
 * the stack. A longer drop makes a stronger ring. Pure state; the screen advances it each
 * unpaused frame and reads [glow] for every block it draws.
 */
class DropRipple {
    private val originX = DoubleArray(MAX)
    private val originY = DoubleArray(MAX)
    private val age = DoubleArray(MAX)
    private val amp = DoubleArray(MAX)
    private val active = BooleanArray(MAX)

    fun onEvent(event: GameEvent) {
        if (event !is GameEvent.HardDropLanded || event.cells.isEmpty()) return
        var slot = active.indexOfFirst { !it }
        if (slot < 0) slot = (0 until MAX).maxBy { age[it] }
        originX[slot] = event.cells.sumOf { it.x + 0.5 } / event.cells.size
        originY[slot] = event.cells.sumOf { it.y + 0.5 } / event.cells.size
        age[slot] = 0.0
        amp[slot] = strengthFor(event.rows)
        active[slot] = true
    }

    fun advance(dt: Double) {
        if (dt <= 0.0) return
        for (i in 0 until MAX) {
            if (!active[i]) continue
            age[i] += dt
            if (age[i] >= DURATION) active[i] = false
        }
    }

    val isActive: Boolean get() = active.any { it }

    /**
     * 0..1 for the block whose centre is at ([x], [y]) in board cells (y-up): how bright it
     * is and how far it lifts toward the player right now.
     */
    fun glow(x: Double, y: Double): Float {
        var best = 0.0
        for (i in 0 until MAX) {
            if (!active[i]) continue
            val dx = x - originX[i]
            val dy = y - originY[i]
            val d = sqrt(dx * dx + dy * dy)
            val front = SPEED * age[i]
            val off = (d - front) / WIDTH
            // The ring fades as it travels and over its lifetime.
            val v = amp[i] * exp(-off * off) * exp(-d / REACH) * fade(age[i])
            if (v > best) best = v
        }
        return best.toFloat().coerceIn(0f, 1f)
    }

    companion object {
        const val MAX = 3
        /** Ring speed in cells per second. */
        const val SPEED = 24.0
        /** Ring thickness in cells. */
        const val WIDTH = 1.3
        /** Distance in cells over which the ring dies down. */
        const val REACH = 14.0
        const val DURATION = 1.0

        /** 0.55 for a drop that was already down, up to 1 for a drop of 12 rows or more. */
        fun strengthFor(rows: Int): Double = 0.55 + 0.45 * (rows.coerceIn(0, 12) / 12.0)

        private fun fade(t: Double): Double = (1.0 - t / DURATION).coerceIn(0.0, 1.0)
    }
}
