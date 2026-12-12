package com.oiuy.tetromino.ui.fx

import com.oiuy.tetromino.game.ClearStrength
import com.oiuy.tetromino.game.GameEvent
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * A short jolt and flash of the whole playfield on bigger clears, so a Tetris hits much
 * harder than a single. A single does nothing; a double gives a faint flash; a triple a
 * small jolt; a Tetris a strong jolt and a bright flash. Pure state, advanced each
 * unpaused frame.
 */
class FieldKick {
    private var shakeAmp = 0.0
    private var flashAmp = 0.0
    private var age = 10.0

    fun onEvent(event: GameEvent) {
        val strength = when (event) {
            is GameEvent.LinesCleared -> event.strength
            is GameEvent.TSpinScored -> ClearStrength.of(event.result)
            else -> return
        }
        val shake = shakeFor(strength)
        val flash = flashFor(strength)
        // A new kick only ever adds to what is still running.
        shakeAmp = maxOf(shake, currentShakeAmp())
        flashAmp = maxOf(flash, flashAlpha().toDouble())
        age = 0.0
    }

    fun advance(dt: Double) {
        if (dt > 0.0) age += dt
    }

    private fun currentShakeAmp(): Double = shakeAmp * exp(-SHAKE_DECAY * age)

    /** Sideways offset of the playfield in cells. */
    fun offsetX(): Float = (currentShakeAmp() * sin(2 * PI * 23.0 * age)).toFloat()

    /** Vertical offset of the playfield in cells (a downward thump, then wobble). */
    fun offsetY(): Float = (currentShakeAmp() * 0.7 * sin(2 * PI * 17.0 * age + PI / 2)).toFloat()

    /** White flash over the playfield, 0..1. */
    fun flashAlpha(): Float = (flashAmp * exp(-FLASH_DECAY * age)).toFloat().coerceIn(0f, 1f)

    val active: Boolean get() = currentShakeAmp() > 0.002 || flashAlpha() > 0.004f

    companion object {
        const val SHAKE_DECAY = 9.0
        const val FLASH_DECAY = 7.0

        /** Jolt size in cells: 0 up to a double, about 0.14 for a triple, 0.3 for a Tetris. */
        fun shakeFor(strength: Float): Double = (0.1 * (strength - 1.3)).coerceIn(0.0, 0.5)

        /** Flash: none for a single, 0.08 double, 0.17 triple, 0.3 Tetris, up to 0.45. */
        fun flashFor(strength: Float): Double = (0.1 * (strength - 1.0)).coerceIn(0.0, 0.45)
    }
}
