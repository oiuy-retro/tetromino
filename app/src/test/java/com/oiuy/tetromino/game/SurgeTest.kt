package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SurgeTest {
    private fun surgeGame(battle: Boolean = false) =
        Game(1, Random(3), garbageEnabled = battle, garbageRandom = Random(9), surgeEnabled = battle || true)

    /** Run line-clear and spawn delays out until a piece is in play again. */
    private fun Game.settle() {
        flushHardDropSlide()
        var t = 0.0
        while (current == null && state == GameState.PLAYING && t < 5.0) { tick(1 / 60.0); t += 1 / 60.0 }
        events.drain { }
    }

    @Test fun offByDefaultAndNeedsAQuarterOfTheMeter() {
        val plain = newGame()
        plain.debugSetSurgeCharge(1.0)
        assertFalse(plain.canSurge)
        assertFalse(plain.activateSurge())

        val g = surgeGame()
        g.debugSetSurgeCharge(0.2)
        assertFalse(g.activateSurge())
        g.debugSetSurgeCharge(0.5)
        assertTrue(g.activateSurge())
        assertTrue(g.isSurging)
        assertEquals(10.0, g.surgeTimeLeft, 1e-9)
        assertEquals(0.0, g.surgeCharge, 1e-9)
        assertFalse("no second surge while one runs", g.activateSurge())
    }

    @Test fun clearingLinesFillsTheMeter() {
        val g = surgeGame()
        g.clearBoard()
        for (y in 0 until 3) g.fillRow(y, 0)
        g.set(5, 3)
        g.debugSetCurrent(verticalI(0))
        g.hardDrop()
        g.settle()
        assertEquals(3.0 / Game.SURGE_LINES_TO_FILL, g.surgeCharge, 1e-9)
    }

    @Test fun linesPackAtTheBottomAndTheStackKeepsItsPlace() {
        val g = surgeGame()
        g.clearBoard()
        // Row 0 has a hole at column 9; row 1 is full but for column 0, which the I fills.
        g.fillRow(0, 9)
        g.fillRow(1, 0)
        g.set(4, 2)
        g.debugSetSurgeCharge(1.0)
        g.activateSurge()
        g.debugSetCurrent(ActivePiece(PieceType.I, Rotation.RIGHT, -2, 5)) // vertical I in column 0
        g.hardDrop()
        g.settle()
        assertEquals(1, g.packedRows)
        assertEquals(0, g.lines)
        assertNull("packing scores nothing", g.lastClear)
        // The full row went to the very bottom; the holed row rose above it.
        assertTrue((0 until Game.WIDTH).all { g.board[0][it] != null })
        assertNull(g.board[1][9])
        assertNotNull(g.board[1][0])
        // Nothing above row 1 moved: the stack keeps its height.
        assertNotNull(g.board[2][4])
        assertNotNull(g.board[3][0]) // the I's upper cells
    }

    @Test fun theEndClearsThePileAsOneBigScore() {
        val g = surgeGame()
        g.clearBoard()
        g.debugSetSurgeCharge(1.0)
        g.activateSurge()
        // Pack six lines, one I at a time into a well at column 0... faster: four, then two.
        for (y in 0 until 4) g.fillRow(y, 0)
        g.debugSetCurrent(verticalI(0))
        g.hardDrop()
        g.settle()
        assertEquals(4, g.packedRows)
        for (y in 4 until 6) g.fillRow(y, 0)
        g.set(5, 6)
        g.debugSetCurrent(ActivePiece(PieceType.I, Rotation.RIGHT, -2, 9))
        g.hardDrop()
        g.settle()
        assertEquals(6, g.packedRows)
        assertEquals(0, g.lines)
        // Let the surge run out, then lock anything: the pile clears.
        g.debugSetSurgeTime(0.0)
        assertFalse(g.isSurging)
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 6, 12))
        g.hardDrop()
        g.settle()
        assertEquals(0, g.packedRows)
        assertEquals(6, g.lines)
        assertTrue(g.lastClear!!.surge)
        assertEquals(6, g.lastClear!!.lines)
        assertEquals(Game.surgePoints(6), g.lastClear!!.points)
        assertTrue("no full rows left", (0 until Game.HEIGHT).none { y -> g.board[y].all { it != null } })
    }

    /** Pack four lines with a vertical I into a well at column 0. */
    private fun Game.packFour() {
        for (y in 0 until 4) fillRow(y, 0)
        debugSetCurrent(verticalI(0))
        hardDrop()
        settle()
    }

    @Test fun reachingTheTopEndsTheSurgeAndClearsThePileAtOnce() {
        val g = surgeGame()
        g.clearBoard()
        g.debugSetSurgeCharge(1.0)
        g.activateSurge()
        g.packFour()
        assertEquals(4, g.packedRows)
        // A tall stack with a gap in every row, up to row 15 (16 rows).
        for (y in 4 until 16) g.fillRow(y, 9)
        assertTrue(g.isSurging)
        // An O on top lifts it to 18 rows: the top. The pile clears on this lock, not later.
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 19))
        g.hardDrop()
        g.settle()
        assertEquals(GameState.PLAYING, g.state)
        assertFalse(g.surgeActive)
        assertEquals(0, g.packedRows)
        assertEquals(4, g.lines)
        assertTrue(g.lastClear!!.surge)
        assertEquals(4, g.lastClear!!.lines)
        // Everything above the pile dropped four rows.
        assertNull(g.board[11][9])
        assertNotNull(g.board[11][0])
        assertTrue((14 until Game.HEIGHT).all { y -> g.board[y].all { it == null } })
    }

    @Test fun topOutDuringASurgeWithNothingPackedStillLoses() {
        val g = surgeGame()
        g.clearBoard()
        g.debugSetSurgeCharge(1.0)
        g.activateSurge()
        for (y in 0 until 21) g.fillRow(y, 9)
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 3, 23))
        g.hardDrop()
        g.settle()
        assertEquals(GameState.OVER, g.state)
    }

    @Test fun aHighStackWithNothingToClearKeepsTheSurgeGoing() {
        val g = surgeGame()
        g.clearBoard()
        g.debugSetSurgeCharge(1.0)
        g.activateSurge()
        for (y in 0 until 17) g.fillRow(y, 9)
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 20))
        g.hardDrop()
        g.settle()
        assertEquals(GameState.PLAYING, g.state)
        assertTrue("nothing packed, nothing to clear: the surge goes on", g.isSurging)
    }

    @Test fun garbageWaitsDuringASurge() {
        val g = surgeGame(battle = true)
        g.clearBoard()
        g.debugSetSurgeCharge(1.0)
        g.activateSurge()
        g.receiveGarbage(3)
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 5))
        g.hardDrop()
        g.settle()
        assertEquals(3, g.incomingGarbage)
        assertEquals(0, g.garbageReceived)
    }

    @Test fun bigSurgesSendRows() {
        val small = ClearResult(3, TSpin.NONE, false, 0, false, 0, surge = true)
        val big = ClearResult(9, TSpin.NONE, false, 0, false, 0, surge = true)
        val huge = ClearResult(30, TSpin.NONE, false, 0, false, 0, surge = true)
        assertEquals(2, Attack.rowsSent(small))
        assertEquals(9, Attack.rowsSent(big))
        assertEquals(Attack.SURGE_MAX, Attack.rowsSent(huge))
    }

    @Test fun packingDuringAHardDropSlideWaitsForTheSlide() {
        val g = surgeGame()
        g.clearBoard()
        g.fillRow(0, 0)
        g.debugSetSurgeCharge(1.0)
        g.activateSurge()
        g.debugSetCurrent(verticalI(0))
        g.hardDrop()
        g.settle()
        assertEquals(1, g.packedRows)
        assertTrue((0 until Game.WIDTH).all { g.board[0][it] != null })
    }
}
