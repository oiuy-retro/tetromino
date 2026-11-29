package com.oiuy.tetromino.game

/** A block from a cleared row, falling off the bottom of the playfield. */
data class FallingBlock(val x: Int, val startY: Int, val type: PieceType)

/**
 * Presentation-only line-clear animation. The game logic has already scored and collapsed the
 * rows; [frozenBoard] is how the stack should look until the animation finishes (cleared rows
 * empty, the stack above not yet dropped). [elapsed] is the time advanced by [Game.tick] while
 * the game is playing, and is frozen while paused.
 */
data class LineClearEffect(
    val rowsCleared: Int,
    val duration: Double,
    /** Delay between neighbouring columns, in seconds. Column 0 starts at once. */
    val stagger: Double,
    val fallDuration: Double,
    /** Downward acceleration in cells per second squared, the same for every falling block. */
    val acceleration: Double,
    val falling: List<FallingBlock>,
    val frozenBoard: Array<Array<PieceType?>>,
    var elapsed: Double = 0.0,
) {
    /** Visual board-row of [block] at the current [elapsed] time. Can be below 0 (off the floor). */
    fun visualY(block: FallingBlock): Double {
        val t = elapsed - block.x * stagger
        if (t <= 0.0) return block.startY.toDouble()
        return block.startY - 0.5 * acceleration * t * t
    }
}

object LineClearTiming {
    const val MIN_DURATION = 0.35
    const val MAX_DURATION = 0.50
    /** How far past row 0 a block must travel to be fully off the playfield. */
    const val OFF_SCREEN_CELLS = 2.0
    /** Fraction of the total time used to stagger the ten columns; the rest is the fall itself. */
    const val STAGGER_FRACTION = 0.40

    /** Entry delay / animation length for a clear of [rows] lines, never more than [MAX_DURATION]. */
    fun duration(rows: Int): Double {
        if (rows <= 0) return 0.0
        return (MIN_DURATION + 0.05 * (rows - 1)).coerceAtMost(MAX_DURATION)
    }

    fun create(
        falling: List<FallingBlock>,
        frozenBoard: Array<Array<PieceType?>>,
        rowsCleared: Int = falling.map { it.startY }.distinct().size,
    ): LineClearEffect {
        val d = duration(rowsCleared)
        val gaps = (Game.WIDTH - 1).coerceAtLeast(1)
        val stagger = if (d <= 0.0) 0.0 else (STAGGER_FRACTION * d) / gaps
        val fallDuration = (d - stagger * gaps).coerceAtLeast(0.0)
        val maxY = falling.maxOfOrNull { it.startY } ?: 0
        val distance = maxY + OFF_SCREEN_CELLS
        val acceleration = if (fallDuration > 0.0) 2.0 * distance / (fallDuration * fallDuration) else 0.0
        return LineClearEffect(rowsCleared, d, stagger, fallDuration, acceleration, falling, frozenBoard)
    }
}
