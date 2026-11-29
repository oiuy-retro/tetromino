package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class LineClearTest {
    private fun clear(n: Int): Game {
        val g = newGame(1, 1); g.clearBoard()
        for (y in 0 until n) g.fillRow(y, 9)
        if (n == 4) {
            g.debugSetCurrent(verticalI(9))
        } else {
            // Vertical I covers 4 rows; fill only n rows and rest the I on a block beside a hole.
            g.clearBoard()
            g.fillRow(0, 8, 9)
            g.set(9, 0)
            for (y in 1..n) g.fillRow(y, 9)
            g.debugSetCurrent(verticalI(9))
        }
        g.hardDrop()
        return g
    }

    @Test fun durationScalesWithRowCountAndNeverExceeds500ms() {
        assertEquals(0.0, LineClearTiming.duration(0), 0.0)
        assertEquals(0.35, LineClearTiming.duration(1), 1e-9)
        assertEquals(0.40, LineClearTiming.duration(2), 1e-9)
        assertEquals(0.45, LineClearTiming.duration(3), 1e-9)
        assertEquals(0.50, LineClearTiming.duration(4), 1e-9)
        assertEquals(0.50, LineClearTiming.duration(5), 1e-9)
        for (n in 1..8) assertTrue("n=$n", LineClearTiming.duration(n) <= 0.50)
        assertEquals(0.35, Game.entryDelaySeconds(1), 1e-9)
        assertEquals(0.50, Game.entryDelaySeconds(4), 1e-9)
    }

    @Test fun singleClearUses350msEntryDelayAndDoesNotSpawnDuringIt() {
        val g = clear(1)
        assertEquals(1, g.lines)
        assertNull(g.current)
        assertTrue(g.isAwaitingSpawn)
        assertEquals(0.35, g.entryDelayRemaining, 1e-9)
        assertNotNull(g.lineClearEffect)
        g.tick(0.34)
        assertNull("no spawn during the animation", g.current)
        assertTrue(g.isAwaitingSpawn)
        g.tick(0.02)
        assertNotNull(g.current)
        assertFalse(g.isAwaitingSpawn)
        assertEquals(0.0, g.entryDelayRemaining, 0.0)
        assertNull(g.lineClearEffect)
    }

    @Test fun tetrisUses500msEntryDelay() {
        val g = clear(4)
        assertEquals(4, g.lines)
        assertEquals(0.50, g.entryDelayRemaining, 1e-9)
        assertNull(g.current)
        g.tick(0.49)
        assertNull(g.current)
        g.tick(0.02)
        assertNotNull(g.current)
    }

    @Test fun logicalBoardCollapsesImmediately() {
        val g = newGame(1, 1); g.clearBoard()
        g.fillRow(0, 9)
        g.fillRow(1, 8, 9)
        g.set(0, 2)
        g.debugSetCurrent(verticalI(9)) // I in rows 0..3 at x=9, completes row 0
        g.hardDrop()
        assertEquals(1, g.lines)
        assertEquals(PieceType.Z, g.board[0][0]) // leftover of old row 1, already dropped
        assertNull(g.board[0][8])
        assertEquals(PieceType.I, g.board[0][9])
        assertEquals(PieceType.Z, g.board[1][0]) // was row 2
        assertNull(g.current)
        // Presentation still shows the uncollapsed stack.
        val shown = g.displayBoard()
        assertNull("cleared row is empty in the snapshot", shown[0][0])
        assertEquals(PieceType.Z, shown[1][0])
        assertEquals(PieceType.I, shown[1][9])
        assertEquals(PieceType.Z, shown[2][0])
    }

    @Test fun fallingBlocksStartTogetherOnTheLeftAndLeaveTheField() {
        val falling = (0 until 10).map { FallingBlock(it, 0, PieceType.Z) }
        val frozen = Array(Game.HEIGHT) { arrayOfNulls<PieceType>(Game.WIDTH) }
        val effect = LineClearTiming.create(falling, frozen, 1)
        assertEquals(0.35, effect.duration, 1e-9)
        assertEquals(0.35, effect.stagger * 9 + effect.fallDuration, 1e-9)
        // Column 0 starts immediately; column 9 has not started after one stagger.
        effect.elapsed = 0.0
        assertEquals(0.0, effect.visualY(falling[0]), 1e-9)
        effect.elapsed = effect.stagger / 2
        assertTrue(effect.visualY(falling[0]) < 0.0)
        assertEquals(0.0, effect.visualY(falling[9]), 1e-9)
        // When the last column's fall finishes, every block is at or below the off-screen line.
        effect.elapsed = effect.duration
        for (b in falling) {
            assertTrue("col ${b.x} y=${effect.visualY(b)}", effect.visualY(b) <= -LineClearTiming.OFF_SCREEN_CELLS + 1e-6)
        }
    }

    @Test fun pauseFreezesTheEntryDelayAndTheAnimation() {
        val g = clear(1)
        val remaining = g.entryDelayRemaining
        val elapsed = g.lineClearEffect!!.elapsed
        g.pause()
        g.tick(1.0)
        assertEquals(remaining, g.entryDelayRemaining, 1e-9)
        assertEquals(elapsed, g.lineClearEffect!!.elapsed, 1e-9)
        assertNull(g.current)
        g.resume()
        g.tick(remaining + 0.01)
        assertNotNull(g.current)
    }

    @Test fun gravityAndLockDoNotTickDuringTheEntryDelay() {
        val g = clear(1)
        val placed = g.piecesPlaced
        g.tick(0.20)
        assertEquals(placed, g.piecesPlaced)
        assertNull(g.current)
        assertEquals(0.15, g.entryDelayRemaining, 1e-9)
    }

    @Test fun rotateDuringTheEntryDelayAppliesOnSpawn() {
        val g = clear(1)
        assertFalse(g.rotateCw())
        g.tick(0.20) // longer than the usual 120 ms IRS window
        assertFalse(g.rotateCw()) // last rotate wins, still held
        g.tick(0.20)
        assertEquals(Rotation.RIGHT, g.current!!.rotation)
    }

    @Test fun holdDuringTheEntryDelayIsAppliedOnSpawn() {
        val g = newGame(1, 1); g.clearBoard()
        g.fillRow(0, 9)
        g.debugSetCurrent(verticalI(9))
        val incoming = g.nextQueue(1)[0]
        g.hardDrop()
        assertTrue(g.isAwaitingSpawn)
        assertTrue(g.hold())
        g.tick(Game.entryDelaySeconds(1) + 0.01)
        assertEquals(incoming, g.hold)
        assertNotEquals(incoming, g.current!!.type)
        assertFalse(g.canHold)
    }

    @Test fun aLockWithNoClearSpawnsImmediately() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 5))
        g.hardDrop()
        assertNotNull(g.current)
        assertFalse(g.isAwaitingSpawn)
        assertEquals(0.0, g.entryDelayRemaining, 0.0)
    }
}
