package com.oiuy.tetromino.game

/**
 * One number for how big a clear feels, shared by the score popup, the haptics and the
 * background so they all grow together. A plain single is 1. More lines, T-spins,
 * back-to-back, combos and perfect clears push it up, to at most [MAX].
 */
object ClearStrength {
    const val MAX = 10f

    /**
     * Steps are deliberately far apart so every size of clear feels different: a single
     * is 1, a double 1.8, a triple 2.7 and a Tetris 4.
     */
    fun of(r: ClearResult): Float {
        var s = if (r.surge && r.lines > 4) 4.0f + 0.3f * (r.lines - 4) else when (r.lines) {
            0 -> 0.7f
            1 -> 1.0f
            2 -> 1.8f
            3 -> 2.7f
            else -> 4.0f
        }
        s += when (r.tSpin) {
            TSpin.FULL -> 1.5f
            TSpin.MINI -> 0.5f
            TSpin.NONE -> 0f
        }
        if (r.backToBack) s += 0.8f
        s += 0.5f * r.combo.coerceIn(0, 10)
        if (r.perfectClear) s += 2.5f
        return s.coerceIn(0.5f, MAX)
    }

    /** Strength of a plain clear of [lines] rows with no bonus. */
    fun forLines(lines: Int): Float = of(ClearResult(lines.coerceIn(0, 4), TSpin.NONE, false, 0, false, 0))
}

/** Names shown on the playfield for a clear: the main name, then any extras. */
object ClearNames {
    /** Main name, for example "TETRIS", "T-SPIN DOUBLE", "MINI T-SPIN" or "SINGLE". */
    fun title(r: ClearResult): String {
        if (r.surge) return "${r.lines}-LINE SURGE"
        val lines = arrayOf("", "SINGLE", "DOUBLE", "TRIPLE", "TETRIS")[r.lines.coerceIn(0, 4)]
        return when (r.tSpin) {
            TSpin.FULL -> if (r.lines == 0) "T-SPIN" else "T-SPIN $lines"
            TSpin.MINI -> if (r.lines == 0) "MINI T-SPIN" else "MINI T-SPIN $lines"
            TSpin.NONE -> lines
        }
    }

    /** Extra lines under the title: back-to-back, combo count and perfect clear. */
    fun extras(r: ClearResult): List<String> = buildList {
        if (r.perfectClear) add("PERFECT CLEAR")
        if (r.backToBack) add("BACK-TO-BACK")
        if (r.combo > 0) add("${r.combo} COMBO")
    }

    /** Points with thousands separators, for example "+1,200". */
    fun points(points: Int): String {
        val digits = points.coerceAtLeast(0).toString()
        val sb = StringBuilder()
        for ((i, ch) in digits.withIndex()) {
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append(',')
            sb.append(ch)
        }
        return "+$sb"
    }
}
