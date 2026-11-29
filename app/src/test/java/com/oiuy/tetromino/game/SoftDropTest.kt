package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class SoftDropTest {
    private fun high(level: Int = 1, y: Int = 30): Game {
        val g = newGame(1, level); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, y))
        return g
    }

    @Test fun softDropIsTwentyTimesGravity() {
        for (level in 1..12) {
            val spr = Scoring.secondsPerRow(level)
            // In one gravity interval, normal gravity drops one row and soft drop drops 20.
            val normal = high(level, 38); val soft = high(level, 38); soft.setSoftDrop(true)
            normal.tick(spr + 1e-6); soft.tick(spr + 1e-6)
            assertEquals("level $level normal", 1, 38 - normal.current!!.y)
            assertEquals("level $level soft", 20, 38 - soft.current!!.y)
        }
    }

    @Test fun oneBeepPerRowScoreWhileSoftDropping() {
        val g = high(1, 30)
        g.setSoftDrop(true)
        g.tick(0.51) // 0.05 s per row at level 1 (1 s / 20) -> 10 rows
        assertEquals(20, g.current!!.y)
        assertEquals(10L, g.score)
    }

    @Test fun softDropScoreEqualsRowsFallen() {
        for (level in listOf(1, 5, 9)) {
            val g = high(level, 30)
            g.setSoftDrop(true)
            repeat(30) { g.tick(1.0 / 60.0) }
            if (g.state == GameState.PLAYING && g.current != null) {
                assertEquals("level $level", (30 - g.current!!.y).toLong(), g.score)
            }
        }
    }

    @Test fun noPointsWithoutSoftDrop() {
        val g = high(1, 30)
        repeat(240) { g.tick(1.0 / 60.0) }
        assertTrue(g.current!!.y < 30)
        assertEquals(0L, g.score)
    }

    @Test fun releasingStopsTheExtraSpeedAndScoring() {
        val g = high(1, 30)
        g.setSoftDrop(true); g.tick(0.21)
        g.setSoftDrop(false)
        val y = g.current!!.y; val score = g.score
        g.tick(0.5)
        assertEquals(y, g.current!!.y)
        assertEquals(score, g.score)
    }

    @Test fun doesNotLockInstantlyAndLockDelayStillApplies() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 5)) // 4 rows above the floor
        g.setSoftDrop(true)
        val placed = g.piecesPlaced
        g.tick(0.21)
        assertTrue("landed", g.isGrounded())
        assertEquals("not locked on landing", placed, g.piecesPlaced)
        assertEquals(4L, g.score)
        g.tick(0.28); assertEquals("still inside lock delay", placed, g.piecesPlaced)
        g.tick(0.05); assertEquals("locked after the 0.5 s delay", placed + 1, g.piecesPlaced)
        assertEquals("only soft-drop rows scored", 4L, g.score)
    }

    @Test fun softDropOnTheGroundScoresNothing() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 1))
        g.setSoftDrop(true)
        g.tick(0.3)
        assertEquals(0L, g.score)
    }

    @Test fun nextPieceNeedsANewSoftDrop() {
        val g = high(1, 30)
        g.setSoftDrop(true)
        g.hardDrop()
        assertFalse(g.softDropping)
    }

    @Test fun pauseStopsSoftDropAndGravity() {
        val g = high(1, 30)
        g.setSoftDrop(true)
        g.pause()
        assertFalse(g.softDropping)
        val y = g.current!!.y
        g.tick(2.0)
        assertEquals(y, g.current!!.y)
        g.resume(); g.tick(0.3)
        assertEquals("resume does not restart soft drop", y, g.current!!.y)
    }

    @Test fun togglingSoftDropCannotStallThePiece() {
        val g = high(1, 30)
        repeat(100) { g.setSoftDrop(true); g.tick(0.03); g.setSoftDrop(false); g.tick(0.03) }
        assertTrue("fell ${30 - g.current!!.y}", g.current!!.y <= 30 - 6)
    }

    @Test fun afterSoftDropLandsThePieceCanSlideAndRotateDuringLockDelay() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 3, 6))
        g.setSoftDrop(true)
        val placed = g.piecesPlaced
        g.tick(0.30)
        assertTrue(g.isGrounded())
        assertEquals(placed, g.piecesPlaced)
        val y = g.current!!.y
        assertTrue("slide after landing", g.moveRight())
        assertEquals(4, g.current!!.x)
        assertEquals(y, g.current!!.y)
        assertTrue("rotate after landing", g.rotateCw())
        assertEquals(Rotation.RIGHT, g.current!!.rotation)
        // Lock delay was reset by the moves; a short wait must not lock.
        g.tick(0.3)
        assertEquals(placed, g.piecesPlaced)
        assertTrue(g.isGrounded())
        g.tick(0.25)
        assertEquals(placed + 1, g.piecesPlaced)
    }

    @Test fun hardDropStillScoresTwoPerRow() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 11))
        g.hardDrop()
        assertEquals(20L, g.score)
    }
}
