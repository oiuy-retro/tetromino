package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class GameplayTest {
    @Test fun lineClearShiftsRowsDown() {
        val g = newGame(); g.clearBoard()
        g.fillRow(0, 9)
        g.fillRow(1, 9)
        g.set(0, 2); g.set(3, 4)
        g.debugSetCurrent(verticalI(9)) // lands in rows 0..3 at x=9, completing rows 0 and 1
        g.hardDrop()
        assertEquals(2, g.lines)
        assertEquals(PieceType.Z, g.board[0][0]) // was row 2
        assertEquals(PieceType.I, g.board[0][9])
        assertEquals(PieceType.I, g.board[1][9])
        assertEquals(PieceType.Z, g.board[2][3]) // was row 4
        assertTrue((0 until 9).all { g.board[1][it] == null })
    }

    @Test fun clearsNonAdjacentRows() {
        val g = newGame(); g.clearBoard()
        g.fillRow(0, 9); g.fillRow(1, 8, 9); g.fillRow(2, 9); g.fillRow(3, 8, 9)
        g.debugSetCurrent(verticalI(9))
        g.hardDrop()
        assertEquals(2, g.lines)
        // Rows 1 and 3 remain (each missing x=8, x=9 filled by I), shifted to 0 and 1.
        for (y in 0..1) { assertNull(g.board[y][8]); assertEquals(PieceType.I, g.board[y][9]) }
    }

    @Test fun holdOncePerPieceAndSwap() {
        val g = newGame(5)
        val first = g.current!!.type
        val next = g.nextQueue(1)[0]
        assertTrue(g.hold())
        assertEquals(first, g.hold)
        assertEquals(next, g.current!!.type)
        assertFalse(g.hold()) // only once per piece
        g.hardDrop()
        g.flushHardDropSlide()
        val third = g.current!!.type
        assertTrue(g.hold())
        assertEquals(first, g.current!!.type) // swapped out of hold
        assertEquals(Rotation.SPAWN, g.current!!.rotation)
        assertEquals(third, g.hold)
    }

    @Test fun lockDelayHalfSecond() {
        val g = newGame(); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 1))
        val placed = g.piecesPlaced
        g.tick(0.45)
        assertEquals(placed, g.piecesPlaced)
        g.tick(0.06)
        assertEquals(placed + 1, g.piecesPlaced)
    }

    @Test fun movesResetLockDelayUpTo15Times() {
        val g = newGame(); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 1))
        val placed = g.piecesPlaced
        g.tick(0.01) // touches ground
        repeat(15) { i ->
            g.tick(0.4)
            assertEquals("lock before reset $i", placed, g.piecesPlaced)
            assertTrue(if (i % 2 == 0) g.moveLeft() else g.moveRight())
        }
        // 15 resets used: the next tick on the ground locks immediately.
        g.tick(0.01)
        assertEquals(placed + 1, g.piecesPlaced)
    }

    @Test fun gravityCurve() {
        assertEquals(1.0, Scoring.secondsPerRow(1), 1e-9)
        assertEquals(0.793, Scoring.secondsPerRow(2), 1e-3)
        assertEquals(0.6178, Scoring.secondsPerRow(3), 1e-3)
        assertEquals(0.00706, Scoring.secondsPerRow(15), 1e-4)
        val g = newGame(); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 15))
        g.tick(0.99); assertEquals(15, g.current!!.y)
        g.tick(0.02); assertEquals(14, g.current!!.y)
    }

    @Test fun levelUpEveryTenLines() {
        val g = newGame(); g.clearBoard()
        repeat(10) {
            g.clearBoard()
            g.fillRow(0, 9)
            g.debugSetCurrent(verticalI(9, top = 10))
            // I is 4 tall; only row 0 is full -> single
            g.hardDrop()
        }
        assertEquals(10, g.lines)
        assertEquals(2, g.level)
    }

    @Test fun blockOut() {
        val g = newGame(); g.clearBoard()
        for (x in 3..6) for (y in 18..21) g.set(x, y) // spawn area occupied
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 5))
        g.hardDrop() // locks fine at the bottom; the next spawn overlaps
        g.flushHardDropSlide()

        assertEquals(GameState.OVER, g.state)
        assertEquals("block out", g.gameOverReason)
    }

    @Test fun lockOut() {
        val g = newGame(); g.clearBoard()
        for (y in 0 until 20) { g.set(0, y); g.set(1, y) }
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 25))
        g.hardDrop()
        assertEquals(GameState.OVER, g.state)
        assertEquals("lock out", g.gameOverReason)
    }

    @Test fun pauseStopsGravity() {
        val g = newGame(); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 15))
        g.pause()
        g.tick(5.0)
        assertFalse(g.moveLeft())
        assertEquals(15, g.current!!.y)
        g.resume()
        g.tick(1.01)
        assertEquals(14, g.current!!.y)
    }
}
