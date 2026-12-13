package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

/** The game events the soundscapes listen to. */
class SoundEventTest {
    private fun drained(g: Game): List<GameEvent> = buildList { g.events.drain { add(it) } }

    @Test fun aSidewaysMoveIsReported() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 3, 10))
        drained(g)
        assertTrue(g.moveLeft())
        assertEquals(listOf<GameEvent>(GameEvent.Moved), drained(g))
    }

    @Test fun aBlockedMoveIsSilent() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 0, 10))
        drained(g)
        assertFalse(g.moveLeft())
        assertTrue(drained(g).isEmpty())
    }

    @Test fun eachSoftDropRowIsReported() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 3, 10))
        drained(g)
        assertTrue(g.softDrop())
        assertEquals(listOf<GameEvent>(GameEvent.SoftDropped), drained(g))
        g.setSoftDrop(true)
        g.tick(Scoring.secondsPerRow(1) / Game.SOFT_DROP_FACTOR * 3.5)
        val rows = drained(g).count { it == GameEvent.SoftDropped }
        assertTrue("held soft drop reports its rows, got $rows", rows in 3..4)
    }

    @Test fun aPieceThatLocksByItselfReportsLocked() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(verticalI(4, top = 2)) // already resting on the floor
        drained(g)
        g.tick(Game.LOCK_DELAY + 0.05)
        assertTrue(GameEvent.Locked in drained(g))
    }

    @Test fun aHardDropReportsItsLandingButNotAPlainLock() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(verticalI(4))
        drained(g)
        g.hardDrop(); g.flushHardDropSlide()
        val events = drained(g)
        assertTrue(events.any { it is GameEvent.HardDropLanded })
        assertFalse(GameEvent.Locked in events)
        // The next piece locking by itself is a plain lock again.
        g.debugSetCurrent(verticalI(0, top = 2))
        g.tick(Game.LOCK_DELAY + 0.05)
        assertTrue(GameEvent.Locked in drained(g))
    }

    @Test fun holdIsReported() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 3, 10))
        drained(g)
        assertTrue(g.hold())
        assertEquals(listOf<GameEvent>(GameEvent.Held), drained(g))
    }

    @Test fun reachingANewLevelIsReportedRightAfterItsClear() {
        val g = newGame(1, 1)
        val levelUps = ArrayList<GameEvent.LevelUp>()
        repeat(3) {
            g.clearBoard()
            for (y in 0 until 4) g.fillRow(y, 9)
            g.debugSetCurrent(verticalI(9))
            g.hardDrop(); g.flushHardDropSlide()
            val events = drained(g)
            val up = events.indexOfFirst { it is GameEvent.LevelUp }
            if (up >= 0) {
                assertTrue("level-up follows the clear", events[up - 1] is GameEvent.LinesCleared)
                levelUps += events[up] as GameEvent.LevelUp
            }
        }
        assertEquals(12, g.lines)
        assertEquals(listOf(GameEvent.LevelUp(2)), levelUps)
    }

    @Test fun theEndOfTheGameIsReportedOnce() {
        val g = newGame(1, 1)
        drained(g)
        g.debugEndGame()
        g.debugEndGame()
        assertEquals(1, drained(g).count { it == GameEvent.GameOver })
    }
}
