package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class ScoringTest {
    /** Hard drop and return the points from the lock, excluding hard drop points. */
    private fun dropScore(g: Game): Long {
        val rows = g.current!!.y - g.ghost()!!.y
        val before = g.score
        g.hardDrop()
        return g.score - before - 2L * rows
    }

    @Test fun singleDoubleTripleTetris() {
        val expected = mapOf(1 to 100L, 2 to 300L, 3 to 500L, 4 to 800L)
        for ((n, pts) in expected) {
            val g = newGame(); g.clearBoard()
            g.fillRow(0, 8, 9) // stays (two holes)
            for (y in 1..n) g.fillRow(y, 9)
            g.set(9, 0) // I rests on this block, lands in rows 1..4
            g.debugSetCurrent(verticalI(9))
            assertEquals("lines $n", pts, dropScore(g))
            assertEquals(n, g.lines)
        }
    }

    @Test fun levelMultiplierUsesLevelBeforeClear() {
        val g = newGame(level = 3); g.clearBoard()
        g.fillRow(0, 8, 9); g.set(9, 0)
        for (y in 1..4) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        assertEquals(800L * 3, dropScore(g))
    }

    @Test fun hardAndSoftDropPoints() {
        val g = newGame(); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 10))
        assertTrue(g.softDrop()); assertTrue(g.softDrop())
        assertEquals(2L, g.score)
        g.hardDrop() // from y=8 (cells 8,7) to y=1 (cells 1,0): 7 rows
        assertEquals(2L + 14L, g.score)
    }

    @Test fun backToBackTetris() {
        val g = newGame(); g.clearBoard()
        g.fillRow(0, 8, 9); g.set(9, 0)
        for (y in 1..4) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        assertEquals(800L, dropScore(g))
        assertTrue(g.backToBack)
        for (y in 1..4) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        // 800 * 1.5 = 1200, plus combo 1 = 50
        assertEquals(1250L, dropScore(g))
        assertTrue(g.lastClear!!.backToBack)
    }

    @Test fun singleBreaksBackToBack() {
        val g = newGame(); g.clearBoard()
        g.fillRow(0, 8, 9); g.set(9, 0)
        for (y in 1..4) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        dropScore(g)
        // non-clearing lock to reset combo
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 12)); g.hardDrop()
        assertEquals(-1, g.combo)
        g.fillRow(1, 9)
        g.board[1][0] = PieceType.Z
        g.debugSetCurrent(verticalI(9)) // fills rows 1..4 at x9 -> row 1 full -> single
        assertEquals(100L, dropScore(g))
        assertFalse(g.backToBack)
    }

    @Test fun comboBonus() {
        val g = newGame(); g.clearBoard()
        g.fillRow(0, 8, 9); g.set(9, 0)
        g.fillRow(1, 9); g.fillRow(2, 9); g.fillRow(3, 9)
        // Rows 2,3 also miss x=8, so the first I (x=9) only completes row 1.
        g.board[2][8] = null; g.board[3][8] = null
        // Drop 1: I at x9 occupies rows 1..4 -> row1 full (single)
        g.debugSetCurrent(verticalI(9))
        assertEquals(100L, dropScore(g))
        assertEquals(0, g.combo)
        // Rows 0..2 are now each missing only x=8; a vertical I there clears a triple, combo 1.
        g.debugSetCurrent(verticalI(8))
        val pts = dropScore(g)
        assertEquals(500L + 50L, pts)
        assertEquals(1, g.combo)
    }

    @Test fun perfectClear() {
        val g = newGame(); g.clearBoard()
        for (y in 0..3) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        // Tetris 800 + perfect clear tetris 2000
        assertEquals(2800L, dropScore(g))
        assertTrue(g.lastClear!!.perfectClear)
    }

    @Test fun tSpinDoubleViaRealRotations() {
        val g = newGame(); g.clearBoard()
        g.fillRow(0, 4)
        g.fillRow(1, 3, 4, 5)
        g.set(3, 2) // overhang
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 3, 2))
        assertTrue(g.rotateCw())
        assertTrue(g.rotateCw())
        assertEquals(ActivePiece(PieceType.T, Rotation.TWO, 3, 2), g.current)
        assertEquals(TSpin.FULL, g.detectTSpin())
        assertEquals(1200L, dropScore(g))
        assertEquals(2, g.lines)
        assertEquals(TSpin.FULL, g.lastClear!!.tSpin)
        assertTrue(g.backToBack)
    }

    @Test fun tSpinNoLinesAndMini() {
        // Mini: T flat on the floor, rotated last, one front corner filled.
        val g = newGame(); g.clearBoard()
        g.set(0, 1)
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 0, 1), rotated = true, kick = 0)
        assertEquals(TSpin.MINI, g.detectTSpin())
        assertEquals(100L, dropScore(g)) // mini T-spin no lines

        // Same shape with the last (5th) kick -> counts as a full T-spin (400 no lines).
        val h = newGame(); h.clearBoard()
        h.set(0, 1)
        h.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 0, 1), rotated = true, kick = 4)
        assertEquals(TSpin.FULL, h.detectTSpin())
        assertEquals(400L, dropScore(h))

        // Not rotated last -> no T-spin
        val k = newGame(); k.clearBoard()
        k.set(0, 1)
        k.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 0, 1), rotated = false)
        assertEquals(TSpin.NONE, k.detectTSpin())
    }

    @Test fun miniTSpinSingle() {
        val g = newGame(); g.clearBoard()
        g.fillRow(0, 0, 1, 2) // T fills x 0..2 at row 0
        g.set(0, 1)
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 0, 1), rotated = true)
        assertEquals(TSpin.MINI, g.detectTSpin())
        val pts = dropScore(g)
        assertEquals(200L, pts)
        assertTrue(g.backToBack) // mini T-spin single is "difficult"
    }

    @Test fun tSpinWithNoLinesKeepsBackToBack() {
        val g = newGame(); g.clearBoard()
        g.fillRow(0, 8, 9); g.set(9, 0)
        for (y in 1..4) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        dropScore(g)
        assertTrue(g.backToBack)
        g.clearBoard(); g.set(0, 1)
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 0, 1), rotated = true)
        dropScore(g)
        assertTrue(g.backToBack)
    }

    @Test fun tableValues() {
        assertEquals(1600, Scoring.baseLineScore(3, TSpin.FULL))
        assertEquals(800, Scoring.baseLineScore(1, TSpin.FULL))
        assertEquals(400, Scoring.baseLineScore(2, TSpin.MINI))
        assertEquals(3200, Scoring.perfectClearBonus(4, true))
        assertEquals(1800, Scoring.perfectClearBonus(3, false))
    }
}
