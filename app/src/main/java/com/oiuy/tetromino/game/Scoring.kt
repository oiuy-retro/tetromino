package com.oiuy.tetromino.game

enum class TSpin { NONE, MINI, FULL }

/** Result of locking one piece, used for scoring and the on-screen action text. */
data class ClearResult(
    val lines: Int,
    val tSpin: TSpin,
    val backToBack: Boolean,
    val combo: Int,
    val perfectClear: Boolean,
    val points: Int,
    /** A surge clearing its packed pile ([lines] can be far more than four). */
    val surge: Boolean = false,
)

/** Guideline scoring (tetris.wiki/Scoring, "Recent guideline compatible games"). */
object Scoring {
    fun baseLineScore(lines: Int, tSpin: TSpin): Int = when (tSpin) {
        TSpin.FULL -> intArrayOf(400, 800, 1200, 1600)[lines]
        TSpin.MINI -> intArrayOf(100, 200, 400)[lines.coerceAtMost(2)]
        TSpin.NONE -> intArrayOf(0, 100, 300, 500, 800)[lines]
    }

    /** Tetrises and T-spins (including minis) that clear lines are "difficult" and feed back-to-back. */
    fun isDifficult(lines: Int, tSpin: TSpin): Boolean = lines == 4 || (lines > 0 && tSpin != TSpin.NONE)

    fun perfectClearBonus(lines: Int, backToBackTetris: Boolean): Int = when {
        lines == 4 && backToBackTetris -> 3200
        else -> intArrayOf(0, 800, 1200, 1800, 2000)[lines]
    }

    /** Seconds per row at [level]: (0.8 - (level - 1) * 0.007)^(level - 1), capped at level 20. */
    fun secondsPerRow(level: Int): Double {
        val l = level.coerceIn(1, 20)
        return Math.pow(0.8 - (l - 1) * 0.007, (l - 1).toDouble())
    }
}
