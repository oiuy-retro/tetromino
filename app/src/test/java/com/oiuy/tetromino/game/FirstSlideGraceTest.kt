package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

/** Hidden accessibility aid: first sideways move per piece keeps it on its row 1.5x as long. */
class FirstSlideGraceTest {
    private fun airborne(): Game {
        val g = newGame(1, 1) // level 1: 1.0 s per row (Scoring.secondsPerRow(1))
        g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 15))
        return g
    }

    @Test fun withoutSlidingThePieceDropsAfterOneRowTime() {
        val g = airborne()
        g.tick(0.99); assertEquals(15, g.current!!.y)
        g.tick(0.02); assertEquals(14, g.current!!.y)
    }

    @Test fun firstSlideKeepsPieceOnRowFor1Point5xGravityInterval() {
        val g = airborne()
        assertTrue(g.moveRight())
        g.tick(1.49); assertEquals(15, g.current!!.y)   // 1.5 * 1.0 = 1.5 s
        g.tick(0.02); assertEquals(14, g.current!!.y)
    }

    @Test fun graceExtendsTheTotalTimeOnTheRowNotJustTheTimeAfterTheSlide() {
        val g = airborne()
        g.tick(0.5)                 // already waited 0.5 of 1.0
        assertTrue(g.moveLeft())
        g.tick(0.99); assertEquals(15, g.current!!.y)   // total 1.49
        g.tick(0.02); assertEquals(14, g.current!!.y)   // total 1.51 > 1.2
    }

    @Test fun onlyTheFirstSlideOfAPieceGetsGrace() {
        val g = airborne()
        assertTrue(g.moveRight())
        g.tick(1.5); assertEquals(14, g.current!!.y)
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
        g.tick(1.49); assertEquals(15, g.current!!.y)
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
        assertTrue(g.moveRight())
        val y = g.current!!.y
        g.tick(1.49); assertEquals(y, g.current!!.y)
        g.tick(0.02); assertEquals(y - 1, g.current!!.y)
    }

    @Test fun graceResetsOnHoldSwap() {
        val g = newGame(3, 1)
        assertTrue(g.moveRight())                       // uses current piece's grace
        assertTrue(g.hold())                            // new piece from the bag
        assertTrue(g.moveRight())
        val y = g.current!!.y
        g.tick(1.49); assertEquals(y, g.current!!.y)
        g.tick(0.02); assertEquals(y - 1, g.current!!.y)
    }

    @Test fun notAppliedDuringSoftDrop() {
        val g = airborne()
        g.setSoftDrop(true)
        assertTrue(g.moveRight())
        g.setSoftDrop(false)
        g.tick(0.99); assertEquals(15, g.current!!.y)
        g.tick(0.02); assertEquals(14, g.current!!.y)   // normal 0.8 s, no 1.5 s dwell
    }

    @Test fun graceLeftOverFromASlideDoesNotDelayASoftDrop() {
        val g = airborne()
        assertTrue(g.moveRight())                       // gravity timer pushed back by 0.5 s
        g.setSoftDrop(true)
        g.tick(0.05)                                    // soft interval at level 1 is 0.04 s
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
}
