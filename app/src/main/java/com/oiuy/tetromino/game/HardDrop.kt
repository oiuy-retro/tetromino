package com.oiuy.tetromino.game

/** A vertical smear in one column of a hard-dropped piece. */
data class HardDropTrail(
    val x: Int,
    /** Highest board row of this column at the start of the drop (y-up). */
    val startTop: Int,
    /** Lowest board row of this column at the start of the drop. */
    val startBottom: Int,
    /** Lowest board row of this column after landing. */
    val endBottom: Int,
)

/**
 * Presentation-only hard-drop slide and motion-blur trail. The game has already
 * locked, scored, and decided any line clear; this only interpolates the piece
 * from its start to its landing and then fades the trail.
 *
 * [elapsed] is advanced by [Game.tick] while the game is playing, and is frozen
 * while paused.
 */
data class HardDropEffect(
    val type: PieceType,
    val rows: Int,
    val startCells: List<Cell>,
    val duration: Double,
    val trailDuration: Double,
    var elapsed: Double = 0.0,
) {
    val trails: List<HardDropTrail> = startCells.groupBy { it.x }.map { (x, cells) ->
        val startTop = cells.maxOf { it.y }
        val startBottom = cells.minOf { it.y }
        HardDropTrail(x, startTop, startBottom, startBottom - rows)
    }

    val slideFinished: Boolean get() = elapsed >= duration - 1e-12

    val trailFinished: Boolean get() = elapsed >= duration + trailDuration - 1e-12

    /**
     * 0 at the start, 1 at landing. Squared so the piece eases in (accelerates),
     * like a short fall.
     */
    fun slideProgress(): Double {
        if (duration <= 0.0) return 1.0
        val p = (elapsed / duration).coerceIn(0.0, 1.0)
        return p * p
    }

    /** Rows already travelled at the current ease-in progress. */
    fun dropDistance(): Double = rows * slideProgress()

    /** Visual row of the bottom of a cell that started at [startY]. */
    fun visualY(startY: Int): Double = startY - dropDistance()

    /**
     * Peak alpha during the slide; after landing it fades to 0 over [trailDuration].
     */
    fun trailAlpha(): Float {
        val peak = HardDropTiming.TRAIL_ALPHA
        if (elapsed <= duration) return peak
        if (trailDuration <= 0.0) return 0f
        val t = ((elapsed - duration) / trailDuration).coerceIn(0.0, 1.0)
        val fade = 1.0 - t
        return (peak * fade * fade).toFloat()
    }

    /** Current bottom of the smear in [trail] (board coordinates, y-up). */
    fun trailBottom(trail: HardDropTrail): Double = trail.startBottom - dropDistance()
}

object HardDropTiming {
    /** Shortest slide, for a one-row hard drop. */
    const val MIN_DURATION = 0.040
    /** Longest slide, even from the top of the field. */
    const val MAX_DURATION = 0.070
    /** Extra seconds per row after the first, before the cap. */
    const val PER_ROW = 0.0015
    /** How long the smear stays after landing, fading as the next piece appears. */
    const val TRAIL_DURATION = 0.320
    /** Peak alpha of the motion-blur trail; kept faint. */
    const val TRAIL_ALPHA = 0.35f

    fun duration(rows: Int): Double {
        if (rows <= 0) return 0.0
        return (MIN_DURATION + PER_ROW * (rows - 1)).coerceAtMost(MAX_DURATION)
    }

    fun create(start: ActivePiece, rows: Int): HardDropEffect =
        HardDropEffect(
            type = start.type,
            rows = rows,
            startCells = start.cells(),
            duration = duration(rows),
            trailDuration = TRAIL_DURATION,
        )
}
