package com.oiuy.tetromino.game

/** A block from a cleared row, flying toward the viewer. */
data class FallingBlock(val x: Int, val startY: Int, val type: PieceType)

/** A remaining stack block, which eases down by [drop] rows during the collapse. */
data class SettlingBlock(val x: Int, val startY: Int, val drop: Int, val type: PieceType)

/**
 * Presentation pose of a cleared block, in board coordinates. [x] and [y] are the centre of
 * the cell (so an unmoved block at column 3, row 5 has x = 3.5, y = 5.5). [y] grows upward.
 */
data class BlockPose(
    val x: Double,
    val y: Double,
    val scale: Float,
    val alpha: Float,
    val rotationDeg: Float,
)

/**
 * Presentation-only line-clear animation. The game logic has already scored and collapsed the
 * rows; [frozenBoard] is the uncollapsed stack (cleared rows empty). [elapsed] is advanced by
 * [Game.tick] while the game is playing, and is frozen while paused.
 *
 * Cleared blocks fly toward the viewer (scale up, fade, tumble, drift outward) with a
 * left-to-right stagger. Near the end, the remaining stack eases down into place. Both finish
 * at [duration], which is also the entry delay.
 */
data class LineClearEffect(
    val rowsCleared: Int,
    val duration: Double,
    /** Delay between neighbouring columns, in seconds. Column 0 starts at once. */
    val stagger: Double,
    val fallDuration: Double,
    val collapseStart: Double,
    val collapseDuration: Double,
    val falling: List<FallingBlock>,
    val settling: List<SettlingBlock>,
    val frozenBoard: Array<Array<PieceType?>>,
    var elapsed: Double = 0.0,
    /** Scoring of the lock that caused this clear, for popups and haptics. */
    val result: ClearResult? = null,
    /** Middle of the cleared rows in board rows (y-up). */
    val centerRow: Double = 10.0,
    /**
     * Surge: the rows were packed at the bottom rather than cleared. The stack below them rises
     * (negative [SettlingBlock.drop]) and the packed rows come up from under the floor.
     */
    val packed: Boolean = false,
) {
    /** 0 before this column has started, 1 when its fall is finished. */
    fun fallProgress(block: FallingBlock): Double {
        val t = elapsed - block.x * stagger
        if (t <= 0.0) return 0.0
        return (t / fallDuration).coerceAtMost(1.0)
    }

    fun pose(block: FallingBlock): BlockPose {
        val p = fallProgress(block)
        val ease = p * p
        val outward = (block.x + 0.5 - LineClearTiming.BOARD_CENTER_X)
        return BlockPose(
            x = block.x + 0.5 + outward * LineClearTiming.DRIFT * ease,
            y = block.startY + 0.5 - LineClearTiming.DROP * ease,
            scale = 1f + (LineClearTiming.PEAK_SCALE - 1f) * ease.toFloat(),
            alpha = fade(p),
            rotationDeg = spinDir(block) * LineClearTiming.SPIN_DEG * ease.toFloat(),
        )
    }

    /** 0 until [collapseStart], then an ease-out up to 1 at the end of the animation. */
    fun collapseProgress(): Double {
        val t = elapsed - collapseStart
        if (t <= 0.0) return 0.0
        if (t >= collapseDuration) return 1.0
        val p = t / collapseDuration
        val inv = 1.0 - p
        return 1.0 - inv * inv * inv
    }

    /** Visual row (bottom of the cell, board coordinates) of a settling stack block. */
    fun visualY(block: SettlingBlock): Double = block.startY - block.drop * collapseProgress()

    private fun fade(p: Double): Float {
        if (p <= LineClearTiming.FADE_START) return 1f
        val u = ((p - LineClearTiming.FADE_START) / (1.0 - LineClearTiming.FADE_START)).coerceIn(0.0, 1.0)
        return (1.0 - u * u).toFloat()
    }

    private fun spinDir(block: FallingBlock): Float =
        if ((block.x * 2 + block.startY * 5) and 1 == 0) 1f else -1f
}

object LineClearTiming {
    const val MIN_DURATION = 0.35
    const val MAX_DURATION = 0.50
    /** Fraction of the total time used to stagger the ten columns; the rest is the fall itself. */
    const val STAGGER_FRACTION = 0.40
    /** The remaining stack eases down over this window, overlapping the end of the fall. */
    const val COLLAPSE_DURATION = 0.16
    const val PEAK_SCALE = 1.8f
    /** Outward drift at p = 1, as a fraction of the block's distance from the board centre. */
    const val DRIFT = 0.40
    /** Downward travel of a flying block at p = 1, in cells. */
    const val DROP = 0.65
    const val SPIN_DEG = 24f
    const val FADE_START = 0.30
    const val BOARD_CENTER_X = 5.0

    /** A surge clearing its packed pile takes a little longer, so the big clear can be seen. */
    fun surgeDuration(rows: Int): Double = (0.6 + 0.02 * rows).coerceAtMost(1.0)

    /** Entry delay / total animation length for a clear of [rows] lines, never more than [MAX_DURATION]. */
    fun duration(rows: Int): Double {
        if (rows <= 0) return 0.0
        return (MIN_DURATION + 0.05 * (rows - 1)).coerceAtMost(MAX_DURATION)
    }

    fun create(
        falling: List<FallingBlock>,
        frozenBoard: Array<Array<PieceType?>>,
        rowsCleared: Int = falling.map { it.startY }.distinct().size,
        /** Overrides the usual length (a surge's big clear). */
        durationOverride: Double? = null,
    ): LineClearEffect {
        val d = durationOverride ?: duration(rowsCleared)
        val gaps = (Game.WIDTH - 1).coerceAtLeast(1)
        val stagger = if (d <= 0.0) 0.0 else (STAGGER_FRACTION * d) / gaps
        val fallDuration = (d - stagger * gaps).coerceAtLeast(0.0)
        val collapseDuration = COLLAPSE_DURATION.coerceAtMost(d)
        val collapseStart = (d - collapseDuration).coerceAtLeast(0.0)
        val clearedYs = falling.map { it.startY }.toSet()
        val settling = buildList {
            for (y in frozenBoard.indices) for (x in frozenBoard[y].indices) {
                val type = frozenBoard[y][x] ?: continue
                add(SettlingBlock(x, y, drop = clearedYs.count { it < y }, type))
            }
        }
        return LineClearEffect(
            rowsCleared = rowsCleared,
            duration = d,
            stagger = stagger,
            fallDuration = fallDuration,
            collapseStart = collapseStart,
            collapseDuration = collapseDuration,
            falling = falling,
            settling = settling,
            frozenBoard = frozenBoard,
        )
    }
}
