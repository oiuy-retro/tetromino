package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class GameEventTest {
    private fun drained(g: Game): List<GameEvent> = buildList { g.events.drain { add(it) } }

    @Test fun aTetrisEmitsOneLinesClearedEventWhenTheClearAnimationStarts() {
        val g = newGame(1, 1); g.clearBoard()
        for (y in 0 until 4) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        drained(g)
        g.hardDrop()
        // Still sliding: the clear (and the background reaction) waits for the landing.
        assertTrue(drained(g).isEmpty())
        g.flushHardDropSlide()
        val events = drained(g)
        assertEquals(2, events.size)
        val land = events[0] as GameEvent.HardDropLanded
        assertEquals(16, land.rows)
        assertEquals((0..3).map { Cell(9, it) }.toSet(), land.cells.toSet())
        val clear = events[1] as GameEvent.LinesCleared
        assertEquals(4, clear.lines)
        assertEquals(4, clear.result!!.lines)
        assertEquals(2.0, clear.centerRow, 1e-9) // rows 0..3, middle at 1.5 + 0.5
        assertTrue("drain empties the queue", drained(g).isEmpty())
    }

    @Test fun aDoubleReportsTwoLines() {
        val g = newGame(1, 1); g.clearBoard()
        g.fillRow(0, 8, 9); g.set(9, 0)
        for (y in 1..2) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        g.hardDrop(); g.flushHardDropSlide()
        val clears = drained(g).filterIsInstance<GameEvent.LinesCleared>()
        assertEquals(listOf(2), clears.map { it.lines })
    }

    @Test fun aDropWithoutAClearOnlyReportsTheLanding() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(verticalI(4))
        drained(g)
        g.hardDrop()
        assertTrue("no landing until the slide ends", drained(g).isEmpty())
        g.flushHardDropSlide()
        val events = drained(g)
        assertEquals(1, events.size)
        assertTrue(events[0] is GameEvent.HardDropLanded)
    }

    @Test fun aHardDropThatIsAlreadyDownLandsAtOnce() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(verticalI(4, top = 2)) // cells in rows 0..3, already down
        drained(g)
        g.hardDrop()
        val events = drained(g)
        assertEquals(1, events.size)
        val land = events[0] as GameEvent.HardDropLanded
        assertEquals(0, land.rows)
        assertEquals((0..3).map { Cell(4, it) }.toSet(), land.cells.toSet())
    }

    @Test fun aSuccessfulRotateIsReported() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 3, 10))
        drained(g)
        assertTrue(g.rotateCw())
        assertEquals(listOf<GameEvent>(GameEvent.Rotated), drained(g))
    }

    @Test fun clearStrengthGrowsWithLinesCombosAndBonuses() {
        val single = ClearStrength.forLines(1)
        val tetris = ClearStrength.forLines(4)
        assertEquals(1f, single, 1e-6f)
        assertTrue(tetris > ClearStrength.forLines(3))
        val combo = ClearStrength.of(ClearResult(1, TSpin.NONE, false, 4, false, 0))
        assertTrue(combo > single)
        val big = ClearStrength.of(ClearResult(4, TSpin.NONE, true, 3, false, 0))
        assertTrue(big > tetris)
        assertTrue(ClearStrength.of(ClearResult(4, TSpin.FULL, true, 30, true, 0)) <= ClearStrength.MAX)
    }

    @Test fun clearNamesAreReadable() {
        assertEquals("TETRIS", ClearNames.title(ClearResult(4, TSpin.NONE, false, 0, false, 0)))
        assertEquals("T-SPIN DOUBLE", ClearNames.title(ClearResult(2, TSpin.FULL, false, 0, false, 0)))
        assertEquals("MINI T-SPIN", ClearNames.title(ClearResult(0, TSpin.MINI, false, 0, false, 0)))
        assertEquals(
            listOf("PERFECT CLEAR", "BACK-TO-BACK", "2 COMBO"),
            ClearNames.extras(ClearResult(4, TSpin.NONE, true, 2, true, 0)),
        )
        assertEquals("+1,200", ClearNames.points(1200))
        assertEquals("+100", ClearNames.points(100))
        assertEquals("+1,000,000", ClearNames.points(1_000_000))
    }

    @Test fun theQueueIsBoundedAndKeepsTheNewest() {
        val q = GameEventQueue(capacity = 3)
        for (n in 1..5) q.push(GameEvent.LinesCleared(n))
        assertEquals(3, q.size)
        val out = buildList { q.drain { add((it as GameEvent.LinesCleared).lines) } }
        assertEquals(listOf(3, 4, 5), out)
    }
}
