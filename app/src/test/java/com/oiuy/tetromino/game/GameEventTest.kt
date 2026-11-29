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
        assertEquals(listOf<GameEvent>(GameEvent.LinesCleared(4)), drained(g))
        assertTrue("drain empties the queue", drained(g).isEmpty())
    }

    @Test fun aDoubleReportsTwoLines() {
        val g = newGame(1, 1); g.clearBoard()
        g.fillRow(0, 8, 9); g.set(9, 0)
        for (y in 1..2) g.fillRow(y, 9)
        g.debugSetCurrent(verticalI(9))
        g.hardDrop(); g.flushHardDropSlide()
        assertEquals(listOf<GameEvent>(GameEvent.LinesCleared(2)), drained(g))
    }

    @Test fun aDropWithoutAClearEmitsNothing() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(verticalI(4))
        g.hardDrop(); g.flushHardDropSlide()
        assertTrue(drained(g).isEmpty())
    }

    @Test fun theQueueIsBoundedAndKeepsTheNewest() {
        val q = GameEventQueue(capacity = 3)
        for (n in 1..5) q.push(GameEvent.LinesCleared(n))
        assertEquals(3, q.size)
        val out = buildList { q.drain { add((it as GameEvent.LinesCleared).lines) } }
        assertEquals(listOf(3, 4, 5), out)
    }
}
