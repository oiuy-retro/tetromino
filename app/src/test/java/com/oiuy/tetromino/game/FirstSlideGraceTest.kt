package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

/** Hidden accessibility aid: first sideways move per piece keeps it on its row 2x as long. */
class FirstSlideGraceTest {
    private fun airborne(level: Int = 1): Game {
        val g = newGame(1, level)
        g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 15))
        return g
    }

    @Test fun extraTimeIsOneRowWithA500msFloor() {
        assertEquals(1.0, Game.firstSlideExtraSeconds(1), 1e-9)
        assertEquals(Scoring.secondsPerRow(3), Game.firstSlideExtraSeconds(3), 1e-9)
        assertEquals(0.5, Game.firstSlideExtraSeconds(4), 1e-9)
        assertEquals(0.5, Game.firstSlideExtraSeconds(7), 1e-9)
        assertEquals(0.5, Game.firstSlideExtraSeconds(15), 1e-9)
        assertEquals(0.5, Game.firstSlideExtraSeconds(20), 1e-9)
        assertTrue(Scoring.secondsPerRow(4) < 0.5)
        assertTrue(Scoring.secondsPerRow(3) > 0.5)
    }

    @Test fun withoutSlidingThePieceDropsAfterOneRowTime() {
        val g = airborne()
        g.tick(0.99); assertEquals(15, g.current!!.y)
        g.tick(0.02); assertEquals(14, g.current!!.y)
    }

    @Test fun firstSlideKeepsPieceOnRowForTwiceTheGravityInterval() {
        val g = airborne()
        assertTrue(g.moveRight())
        g.tick(1.99); assertEquals(15, g.current!!.y)   // 2.0 * 1.0 = 2.0 s
        g.tick(0.02); assertEquals(14, g.current!!.y)
    }

    @Test fun graceExtendsTheTotalTimeOnTheRowNotJustTheTimeAfterTheSlide() {
        val g = airborne()
        g.tick(0.5)                 // already waited 0.5 of 1.0
        assertTrue(g.moveLeft())
        g.tick(1.49); assertEquals(15, g.current!!.y)   // total 1.99
        g.tick(0.02); assertEquals(14, g.current!!.y)   // total 2.01 > 2.0
    }

    @Test fun onlyTheFirstSlideOfAPieceGetsGrace() {
        val g = airborne()
        assertTrue(g.moveRight())
        g.tick(2.0); assertEquals(14, g.current!!.y)
        assertTrue(g.moveRight())                       // second slide: no grace
        g.tick(0.98); assertEquals(14, g.current!!.y)
        g.tick(0.03); assertEquals(13, g.current!!.y)   // normal 1.0 s per row
        assertTrue(g.moveLeft())
        g.tick(1.0); assertEquals(12, g.current!!.y)
    }

    @Test fun blockedSlideDoesNotUseUpTheGrace() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 15))
        assertFalse(g.moveLeft())
        assertTrue(g.moveRight())
        g.tick(1.99); assertEquals(15, g.current!!.y)
        g.tick(0.02); assertEquals(14, g.current!!.y)
    }

    @Test fun rotationDoesNotTriggerGrace() {
        val g = airborne()
        assertTrue(g.rotateCw())
        val y = g.current!!.y
        g.tick(1.01); assertEquals(y - 1, g.current!!.y)
    }

    @Test fun graceResetsOnSpawn() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 5))
        assertTrue(g.moveRight())                       // uses piece 1's grace
        g.hardDrop()                                    // next piece spawns
        g.flushHardDropSlide()
        assertTrue(g.moveRight())
        val y = g.current!!.y
        g.tick(1.99); assertEquals(y, g.current!!.y)
        g.tick(0.02); assertEquals(y - 1, g.current!!.y)
    }

    @Test fun graceResetsOnHoldSwap() {
        val g = newGame(3, 1)
        assertTrue(g.moveRight())                       // uses current piece's grace
        assertTrue(g.hold())                            // new piece from the bag
        assertTrue(g.moveRight())
        val y = g.current!!.y
        g.tick(1.99); assertEquals(y, g.current!!.y)
        g.tick(0.02); assertEquals(y - 1, g.current!!.y)
    }

    @Test fun notAppliedDuringSoftDrop() {
        val g = airborne()
        g.setSoftDrop(true)
        assertTrue(g.moveRight())
        g.setSoftDrop(false)
        g.tick(0.99); assertEquals(15, g.current!!.y)
        g.tick(0.02); assertEquals(14, g.current!!.y)
    }

    @Test fun graceLeftOverFromASlideDoesNotDelayASoftDrop() {
        val g = airborne()
        assertTrue(g.moveRight())                       // gravity timer pushed back by 1.0 s
        g.setSoftDrop(true)
        g.tick(0.05)                                    // soft interval at level 1 is 0.05 s
        assertTrue("soft drop starts at once", g.current!!.y < 15)
    }

    @Test fun cannotBeUsedToDelayLockingOnTheGround() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 1)) // resting on the floor
        val placed = g.piecesPlaced
        assertTrue(g.moveRight())
        g.tick(0.49); assertEquals(placed, g.piecesPlaced)
        g.tick(0.02); assertEquals("locks 0.5 s after the slide", placed + 1, g.piecesPlaced)
    }

    @Test fun graceNeverStretchesTheFifteenMoveLimit() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 1))
        val placed = g.piecesPlaced
        g.tick(0.01)
        // 15 slides along the floor use all resets; the 16th tick on the ground must lock.
        repeat(7) { assertTrue(g.moveRight()); assertTrue(g.moveLeft()); g.tick(0.01) }
        assertTrue(g.moveRight())
        g.tick(0.01)
        assertEquals(placed + 1, g.piecesPlaced)
    }

    @Test fun extraTimeIsAtLeast500msAtHighLevels() {
        val g = airborne(15)
        assertTrue(g.moveRight())
        val extra = Game.firstSlideExtraSeconds(15)
        assertEquals(0.5, extra, 1e-9)
        val total = Scoring.secondsPerRow(15) + extra
        g.tick(total - 1e-6); assertEquals(15, g.current!!.y)
        g.tick(2e-6); assertEquals(14, g.current!!.y)
    }

    // ------------------------------------------------------------ glide to the next row

    @Test fun noGlideWithoutASlide() {
        val g = airborne()
        assertEquals(0.0, g.graceGlide, 1e-9)
        g.tick(0.5); assertEquals(0.0, g.graceGlide, 1e-9)
        g.tick(0.49); assertEquals(0.0, g.graceGlide, 1e-9)
    }

    @Test fun pieceGlidesEvenlyToTheNextRowDuringTheGrace() {
        val g = airborne()                              // level 1: 1.0 s per row, grace 1.0 s
        assertTrue(g.moveRight())
        assertEquals(0.0, g.graceGlide, 1e-9)
        g.tick(0.5); assertEquals(0.25, g.graceGlide, 1e-9)
        g.tick(0.5); assertEquals(0.5, g.graceGlide, 1e-9)
        g.tick(0.9); assertEquals(0.95, g.graceGlide, 1e-9)
        assertEquals(15, g.current!!.y)                 // still logically on its row
        g.tick(0.11)
        assertEquals(14, g.current!!.y)                 // arrives as gravity moves it
        assertEquals(0.0, g.graceGlide, 1e-9)           // then falls normally, row by row
        g.tick(0.5); assertEquals(0.0, g.graceGlide, 1e-9)
    }

    @Test fun glideCoversTheWholeRemainingTimeWhenTheSlideComesLate() {
        val g = airborne()
        g.tick(0.5)                                     // 0.5 s already on the row
        assertTrue(g.moveLeft())                        // 1.5 s left on the row
        g.tick(0.75); assertEquals(0.5, g.graceGlide, 1e-9)
        g.tick(0.74); assertEquals(15, g.current!!.y)
        g.tick(0.02); assertEquals(14, g.current!!.y)
    }

    @Test fun glideLastsHalfASecondAtHighLevels() {
        val g = airborne(15)
        assertTrue(g.moveRight())
        val total = Scoring.secondsPerRow(15) + 0.5
        g.tick(total / 2); assertEquals(0.5, g.graceGlide, 1e-6)
        assertEquals(15, g.current!!.y)
    }

    @Test fun laterSlidesKeepTheSameGlideGoing() {
        val g = airborne()
        assertTrue(g.moveRight())
        g.tick(1.0); assertEquals(0.5, g.graceGlide, 1e-9)
        assertTrue(g.moveRight())
        assertEquals(0.5, g.graceGlide, 1e-9)
        g.tick(0.5); assertEquals(0.75, g.graceGlide, 1e-9)
    }

    @Test fun noGlideWhenTheRowBelowIsBlocked() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 15))
        // The O fills columns x and x + 1. Block the row below column 6 only.
        val below = g.current!!.cells().minOf { it.y } - 1
        g.board[below][6] = PieceType.T
        assertTrue(g.moveLeft())                        // x = 3: grace starts, row below is free
        g.tick(0.5); assertTrue(g.graceGlide > 0.0)
        assertTrue(g.moveRight())                       // x = 4: still free below
        assertTrue(g.graceGlide > 0.0)
        assertTrue(g.moveRight())                       // x = 5: now over the blocked cell
        assertEquals(0.0, g.graceGlide, 1e-9)           // never drawn inside the stack
    }

    @Test fun noGlideWhenGrounded() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 1))
        assertTrue(g.moveRight())
        g.tick(0.3); assertEquals(0.0, g.graceGlide, 1e-9)
    }

    @Test fun softDropEndsTheGlide() {
        val g = airborne()
        assertTrue(g.moveRight())
        g.tick(0.5); assertTrue(g.graceGlide > 0.0)
        g.setSoftDrop(true)
        assertEquals(0.0, g.graceGlide, 1e-9)
        g.setSoftDrop(false)
        g.tick(0.1); assertEquals(0.0, g.graceGlide, 1e-9)
    }

    @Test fun glideEndsOnHoldAndOnTheNextPiece() {
        val g = newGame(3, 1)
        assertTrue(g.moveRight())
        g.tick(0.5); assertTrue(g.graceGlide > 0.0)
        assertTrue(g.hold())
        assertEquals(0.0, g.graceGlide, 1e-9)
        assertTrue(g.moveRight())
        g.tick(0.5); assertTrue(g.graceGlide > 0.0)
        g.hardDrop(); g.flushHardDropSlide()
        assertEquals(0.0, g.graceGlide, 1e-9)
    }

    @Test fun pauseFreezesTheGlide() {
        val g = airborne()
        assertTrue(g.moveRight())
        g.tick(0.5)
        val before = g.graceGlide
        g.pause(); g.tick(1.0)
        assertEquals(before, g.graceGlide, 1e-9)
    }
}
