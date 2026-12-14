package com.oiuy.tetromino.game

/**
 * How many garbage rows a clear sends to the opponent in a versus battle.
 *
 * - Single 0, double 1, triple 2, four-line clear 4.
 * - T-spin: 2 per row cleared (single 2, double 4, triple 6). Mini T-spin double 1, mini single 0.
 * - Back-to-back difficult clear: +1.
 * - Combo: +1 from the 2nd combo step, rising slowly (see [COMBO_BONUS]).
 * - Perfect clear: 10 rows, whatever the clear was.
 */
object Attack {
    /** Extra rows by combo count (0 = the first clear of a chain). Long chains stay at the last value. */
    private val COMBO_BONUS = intArrayOf(0, 0, 1, 1, 1, 2, 2, 3, 3, 4, 4, 4, 5)

    /** Most garbage rows that rise after one lock; the rest wait for the next lock. */
    const val MAX_RISE_PER_LOCK = 8

    fun rowsSent(c: ClearResult): Int {
        if (c.lines <= 0) return 0
        if (c.perfectClear) return 10
        var rows = when (c.tSpin) {
            TSpin.FULL -> c.lines * 2
            TSpin.MINI -> if (c.lines >= 2) 1 else 0
            TSpin.NONE -> intArrayOf(0, 0, 1, 2, 4)[c.lines.coerceIn(0, 4)]
        }
        if (c.backToBack) rows += 1
        rows += COMBO_BONUS[c.combo.coerceIn(0, COMBO_BONUS.size - 1)]
        return rows
    }
}
