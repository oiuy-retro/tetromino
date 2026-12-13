package com.oiuy.tetromino.ui.fx

import com.oiuy.tetromino.game.ClearNames
import com.oiuy.tetromino.game.ClearResult
import com.oiuy.tetromino.game.ClearStrength
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameEvent
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** One score popup on the playfield: the clear's name, any extras and the points. */
class ScorePopup(
    val title: String,
    val extras: List<String>,
    val points: String,
    /** From [ClearStrength]: 1 for a single, larger for bigger clears and combos. */
    val strength: Float,
    /** Board row of the clear (y-up); the screen shows the popup centred, so only the rise uses it. */
    val row: Double,
    val duration: Double,
    /** How deep into a combo chain this clear is (0 = no combo). */
    val combo: Int = 0,
    var age: Double = 0.0,
) {
    val finished: Boolean get() = age >= duration
}

/** Where and how to draw a popup this frame. Offsets are in cells; rotation in degrees. */
data class PopupPose(
    val centerX: Float,
    val centerRow: Float,
    val scale: Float,
    val rotationDeg: Float,
    val shakeX: Float,
    val shakeY: Float,
    val alpha: Float,
)

/**
 * Score popups for line clears and T-spins. Pure state (no Android), advanced by the game
 * screen each unpaused frame and read when drawing.
 *
 * A popup pops in with a small overshoot, drifts up, wobbles and shakes, then fades. Bigger
 * clears and longer combos (higher [ClearStrength]) make it bigger, wobble and shake harder,
 * and stay a little longer. A new popup hurries older ones out so they do not pile up.
 */
class ScorePopups {
    val items = ArrayList<ScorePopup>(MAX)

    fun onEvent(event: GameEvent) {
        when (event) {
            is GameEvent.LinesCleared -> event.result?.let { add(it, event.centerRow) }
            is GameEvent.TSpinScored -> add(event.result, event.centerRow)
            else -> {}
        }
    }

    fun add(result: ClearResult, row: Double) {
        val strength = ClearStrength.of(result)
        for (p in items) p.age = maxOf(p.age, p.duration - HURRY_OUT)
        if (items.size >= MAX) items.removeAt(0)
        items += ScorePopup(
            title = ClearNames.title(result),
            extras = ClearNames.extras(result),
            points = ClearNames.points(result.points),
            strength = strength,
            row = row.coerceIn(2.0, Game.VISIBLE_HEIGHT - 3.0),
            duration = durationFor(strength),
            combo = result.combo.coerceAtLeast(0),
        )
    }

    fun advance(dt: Double) {
        if (dt <= 0.0) return
        for (p in items) p.age += dt
        items.removeAll { it.finished }
    }

    fun clear() = items.clear()

    companion object {
        const val MAX = 4
        /** Older popups fade out within this many seconds once a new one appears. */
        const val HURRY_OUT = 0.22
        const val POP_IN = 0.16
        /** Total upward drift over the popup's life, in cells. */
        const val RISE = 1.6f

        /** A single is gone in 0.75 s; a Tetris stays about 1.4 s; huge combos up to 2.2 s. */
        fun durationFor(strength: Float): Double = (0.75 + 0.22 * (strength - 1f)).coerceIn(0.7, 2.2)

        /**
         * Size multiplier before the pop-in: a single is small (0.65), a double 0.9, a
         * triple 1.1, a Tetris about 1.4, and long combos up to 1.75.
         */
        fun sizeFor(strength: Float): Float =
            (0.65f * Math.pow(strength.coerceAtLeast(0.5f).toDouble(), 0.55).toFloat()).coerceIn(0.55f, 1.75f)

        /** Peak wobble in degrees: none for a single, about 27 for a Tetris. */
        fun wobbleFor(strength: Float): Float = (9f * (strength - 1f)).coerceIn(0f, 35f)

        /** Peak shake in cells: none for a single, about a fifth of a cell for a Tetris. */
        fun shakeFor(strength: Float): Float = (0.065f * (strength - 1f)).coerceIn(0f, 0.4f)

        /**
         * Colour step for the title, 0..1: white for a single, then yellow, orange and
         * hot pink-red for a Tetris and beyond.
         */
        fun heat(strength: Float): Float = ((strength - 1f) / 3f).coerceIn(0f, 1f)

        /**
         * How far along the combo line's look is, 0..1: it grows and turns from cyan to
         * magenta as the chain gets deeper, full by an 8 combo.
         */
        fun comboHeat(combo: Int): Float = (combo / 8f).coerceIn(0f, 1f)

        /** Size of the combo line relative to a cell: 0.52 at 1 combo, up to 0.95. */
        fun comboTextSize(combo: Int): Float = (0.46f + 0.06f * combo).coerceIn(0.46f, 0.95f)

        fun pose(p: ScorePopup): PopupPose {
            val t = p.age.coerceAtLeast(0.0)
            val life = (t / p.duration).coerceIn(0.0, 1.0)
            // Pop in: ease out with an overshoot (back-out curve).
            val pop = if (t >= POP_IN) 1.0 else {
                val u = t / POP_IN - 1.0
                val k = 1.9
                1.0 + (k + 1) * u * u * u + k * u * u
            }
            val scale = (sizeFor(p.strength) * pop).toFloat().coerceAtLeast(0f)
            // Wobble and shake are strongest early and settle down.
            val settle = exp(-3.2 * t)
            val wobble = wobbleFor(p.strength) * sin(2 * PI * 3.2 * t) * settle
            val shakeAmp = shakeFor(p.strength) * exp(-4.5 * t)
            val sx = shakeAmp * sin(2 * PI * 17.0 * t)
            val sy = shakeAmp * sin(2 * PI * 13.0 * t + 1.3)
            val alpha = when {
                life < 0.6 -> 1.0
                else -> 1.0 - (life - 0.6) / 0.4
            }.coerceIn(0.0, 1.0)
            val rise = RISE * (1.0 - (1.0 - life) * (1.0 - life))
            return PopupPose(
                centerX = Game.WIDTH / 2f,
                centerRow = (p.row + rise).toFloat(),
                scale = scale,
                rotationDeg = wobble.toFloat(),
                shakeX = sx.toFloat(),
                shakeY = sy.toFloat(),
                alpha = alpha.toFloat(),
            )
        }
    }
}
