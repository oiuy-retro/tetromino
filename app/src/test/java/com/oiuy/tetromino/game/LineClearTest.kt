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
        g.flushHardDropSlide()
        return g
    }

    private fun effect(rows: Int, stackY: Int = 2): LineClearEffect {
        val falling = (0 until 10).map { FallingBlock(it, 0, PieceType.Z) }
        val frozen = Array(Game.HEIGHT) { arrayOfNulls<PieceType>(Game.WIDTH) }
        frozen[stackY][4] = PieceType.T
        return LineClearTiming.create(falling, frozen, rows)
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

    @Test fun collapseOverlapsTheFallAndFinishesWithIt() {
        for (n in 1..4) {
            val e = effect(n)
            val d = LineClearTiming.duration(n)
            assertEquals(d, e.duration, 1e-9)
            assertEquals(0.16, e.collapseDuration, 1e-9)
            assertEquals(d - 0.16, e.collapseStart, 1e-9)
            assertTrue("fall covers the whole delay", e.stagger * 9 + e.fallDuration > e.collapseStart)
            assertEquals(d, e.collapseStart + e.collapseDuration, 1e-9)
        }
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
        g.flushHardDropSlide()
        assertEquals(1, g.lines)
        assertEquals(PieceType.Z, g.board[0][0]) // leftover of old row 1, already dropped
        assertNull(g.board[0][8])
        assertEquals(PieceType.I, g.board[0][9])
        assertEquals(PieceType.Z, g.board[1][0]) // was row 2
        assertNull(g.current)
        // Presentation still shows the uncollapsed stack at t = 0.
        val shown = g.displayBoard()
        assertNull("cleared row is empty in the snapshot", shown[0][0])
        assertEquals(PieceType.Z, shown[1][0])
        assertEquals(PieceType.I, shown[1][9])
        assertEquals(PieceType.Z, shown[2][0])
        val settling = g.lineClearEffect!!.settling.first { it.x == 0 && it.startY == 2 }
        assertEquals(1, settling.drop)
        assertEquals(2.0, g.lineClearEffect!!.visualY(settling), 1e-9)
    }

    @Test fun flyingBlocksStartLeftToRightAndMoveTowardTheViewer() {
        val e = effect(1)
        val first = e.falling[0]
        val last = e.falling[9]
        assertEquals(0.35, e.duration, 1e-9)
        assertEquals(0.35, e.stagger * 9 + e.fallDuration, 1e-9)
        e.elapsed = 0.0
        val atRest = e.pose(first)
        assertEquals(0.5, atRest.x, 1e-9)
        assertEquals(0.5, atRest.y, 1e-9)
        assertEquals(1f, atRest.scale, 1e-5f)
        assertEquals(1f, atRest.alpha, 1e-5f)
        assertEquals(0f, atRest.rotationDeg, 1e-5f)
        assertEquals(0.0, e.fallProgress(last), 0.0)

        e.elapsed = e.stagger / 2
        assertTrue(e.fallProgress(first) > 0.0)
        assertEquals(0.0, e.fallProgress(last), 0.0)
        val mid = e.pose(first)
        assertTrue("scales up", mid.scale > 1f)
        assertTrue("drifts outward (left)", mid.x < 0.5)
        assertTrue("drops a little", mid.y < 0.5)

        e.elapsed = e.duration
        for (b in e.falling) {
            val pose = e.pose(b)
            assertEquals("col ${b.x} finished", 1.0, e.fallProgress(b), 1e-9)
            assertEquals(LineClearTiming.PEAK_SCALE, pose.scale, 1e-5f)
            assertEquals(0f, pose.alpha, 1e-5f)
            val outward = (b.x + 0.5 - 5.0)
            val expectedX = b.x + 0.5 + outward * LineClearTiming.DRIFT
            assertEquals("col ${b.x} drift", expectedX, pose.x, 1e-6)
            assertEquals(b.startY + 0.5 - LineClearTiming.DROP, pose.y, 1e-6)
            assertTrue(kotlin.math.abs(pose.rotationDeg) > 0f)
        }
        // Left and right sides drift away from the centre, opposite ways.
        assertTrue(e.pose(e.falling[0]).x < e.pose(e.falling[9]).x)
        assertTrue(e.pose(e.falling[0]).rotationDeg != 0f)
    }

    @Test fun remainingRowsEaseOutDownward() {
        val e = effect(1, stackY = 2)
        val block = e.settling.single { it.x == 4 && it.startY == 2 }
        assertEquals(1, block.drop)
        e.elapsed = e.collapseStart
        assertEquals(0.0, e.collapseProgress(), 1e-9)
        assertEquals(2.0, e.visualY(block), 1e-9)
        e.elapsed = e.collapseStart + e.collapseDuration / 2
        val half = e.collapseProgress()
        assertTrue("ease-out has already covered more than half the travel: $half", half > 0.5)
        assertTrue(e.visualY(block) < 2.0)
        assertTrue(e.visualY(block) > 1.0)
        e.elapsed = e.duration
        assertEquals(1.0, e.collapseProgress(), 1e-9)
        assertEquals(1.0, e.visualY(block), 1e-9)
    }

    @Test fun pauseFreezesTheEntryDelayAndTheAnimation() {
        val g = clear(1)
        val remaining = g.entryDelayRemaining
        val elapsed = g.lineClearEffect!!.elapsed
        g.pause()
        assertEquals(GameState.PAUSED, g.state)
        g.tick(1.0)
        assertEquals(remaining, g.entryDelayRemaining, 1e-9)
        assertEquals(elapsed, g.lineClearEffect!!.elapsed, 1e-9)
        assertNull("line-clear is not skipped on pause / background", g.current)
        assertTrue(g.isAwaitingSpawn)
        assertNotNull(g.lineClearEffect)
        g.resume()
        assertEquals(GameState.PLAYING, g.state)
        g.tick(remaining + 0.01)
        assertNotNull(g.current)
        assertFalse(g.isAwaitingSpawn)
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
        g.flushHardDropSlide()
        assertTrue(g.isAwaitingSpawn)
        assertTrue(g.hold())
        g.tick(Game.entryDelaySeconds(1) + 0.01)
        assertEquals(incoming, g.hold)
        assertNotEquals(incoming, g.current!!.type)
        assertFalse(g.canHold)
    }

    @Test fun aLockWithNoClearSpawnsImmediately() {
        val g = newGame(1, 1); g.clearBoard()
        // Already on the ground: a gravity lock, not a hard-drop slide.
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 1))
        g.tick(Game.LOCK_DELAY + 0.01)
        assertNotNull(g.current)
        assertFalse(g.isAwaitingSpawn)
        assertEquals(0.0, g.entryDelayRemaining, 0.0)
        assertNull(g.hardDropEffect)
    }
}
