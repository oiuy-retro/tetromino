package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class HardDropTest {
    private fun dropFrom(y: Int, x: Int = 4): Game {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, x, y))
        g.hardDrop()
        return g
    }

    @Test fun durationScalesWithDistanceAndIsCapped() {
        assertEquals(0.0, HardDropTiming.duration(0), 0.0)
        assertEquals(0.040, HardDropTiming.duration(1), 1e-9)
        assertEquals(0.0415, HardDropTiming.duration(2), 1e-9)
        assertEquals(0.0685, HardDropTiming.duration(20), 1e-9)
        assertEquals(0.070, HardDropTiming.duration(21), 1e-9)
        assertEquals(0.070, HardDropTiming.duration(40), 1e-9)
        for (n in 1..40) {
            assertTrue("n=$n", HardDropTiming.duration(n) in 0.040..0.070)
        }
    }

    @Test fun aZeroRowHardDropHasNoSlideAndSpawnsImmediately() {
        val g = dropFrom(1) // O is already on the ground
        assertNull(g.hardDropEffect)
        assertFalse(g.isHardDropSliding)
        assertNotNull(g.current)
        assertFalse(g.isAwaitingSpawn)
    }

    @Test fun logicLocksImmediatelyButTheNextPieceWaitsForTheSlide() {
        val g = dropFrom(11)
        // O at y=11 drops 10 rows (box top 11 -> 1).
        assertEquals(20L, g.score)
        assertEquals(1, g.piecesPlaced)
        assertNull(g.current)
        assertTrue(g.isAwaitingSpawn)
        assertTrue(g.isHardDropSliding)
        val effect = g.hardDropEffect!!
        assertEquals(10, effect.rows)
        assertEquals(HardDropTiming.duration(10), effect.duration, 1e-9)
        assertEquals(0.0, effect.elapsed, 0.0)
        // The piece is already on the logical board at the landing.
        assertEquals(PieceType.O, g.board[0][4])
        assertEquals(PieceType.O, g.board[1][5])
        // Presentation still shows the empty stack; the piece is in mid-air.
        assertNull(g.displayBoard()[0][4])
        assertNull(g.displayBoard()[1][5])
    }

    @Test fun theSlideEasesInAndFinishesInItsDuration() {
        val g = dropFrom(11)
        val effect = g.hardDropEffect!!
        val start = 11
        assertEquals(start.toDouble(), effect.visualY(start), 1e-9)
        assertEquals(0.0, effect.slideProgress(), 0.0)
        assertEquals(HardDropTiming.TRAIL_ALPHA, effect.trailAlpha(), 1e-5f)

        g.tick(effect.duration / 2)
        assertTrue(g.isHardDropSliding)
        assertNull(g.current)
        val mid = effect.slideProgress()
        assertEquals(0.25, mid, 1e-9) // ease-in: (1/2)^2
        assertTrue("still in the top half at mid-time: ${effect.visualY(start)}", effect.visualY(start) > start - 5)
        assertEquals(start - 10 * mid, effect.visualY(start), 1e-9)

        g.tick(effect.duration / 2 + 1e-9)
        assertFalse(g.isHardDropSliding)
        assertTrue(effect.slideFinished)
        assertEquals(1.0, effect.slideProgress(), 1e-9)
        assertEquals(1.0, effect.visualY(start), 1e-6) // landed: box top at row 1
        assertNotNull("next piece appears as the slide ends", g.current)
        assertFalse(g.isAwaitingSpawn)
        // Trail is still at full strength at the instant of landing, then fades.
        assertNotNull(g.hardDropEffect)
        assertFalse(effect.trailFinished)
        assertEquals(HardDropTiming.TRAIL_ALPHA, effect.trailAlpha(), 1e-4f)
    }

    @Test fun theTrailFadesOver200msAfterLanding() {
        val g = dropFrom(11)
        val effect = g.hardDropEffect!!
        g.tick(effect.duration + 1e-9)
        assertEquals(1f * HardDropTiming.TRAIL_ALPHA, g.hardDropEffect!!.trailAlpha(), 1e-4f)
        g.tick(HardDropTiming.TRAIL_DURATION / 2)
        val mid = g.hardDropEffect!!.trailAlpha()
        assertTrue("half-fade $mid", mid in 0.06f..0.15f) // (0.5^2) * 0.35 = 0.0875
        g.tick(HardDropTiming.TRAIL_DURATION / 2 + 1e-9)
        assertNull(g.hardDropEffect)
    }

    @Test fun aClearingHardDropStartsTheLineClearOnlyAfterTheSlide() {
        val g = newGame(1, 1); g.clearBoard()
        g.fillRow(0, 9)
        g.debugSetCurrent(verticalI(9))
        g.hardDrop()
        assertEquals(1, g.lines)
        assertTrue(g.isHardDropSliding)
        assertNull("line-clear waits for the slide", g.lineClearEffect)
        assertTrue(g.isAwaitingSpawn)
        assertNull(g.current)
        // Logical board has already collapsed.
        assertEquals(PieceType.I, g.board[0][9])

        val left = g.hardDropEffect!!.duration - g.hardDropEffect!!.elapsed
        g.tick(left - 0.01)
        assertNull(g.lineClearEffect)
        assertTrue(g.isHardDropSliding)
        g.tick(0.01 + 1e-12)
        assertFalse(g.isHardDropSliding)
        assertNotNull(g.lineClearEffect)
        assertNull(g.current)
        assertEquals(0.35, g.entryDelayRemaining, 1e-6)
        g.tick(Game.entryDelaySeconds(1) + 0.01)
        assertNotNull(g.current)
        assertNull(g.lineClearEffect)
    }

    @Test fun rotateDuringTheSlideAppliesWhenTheNextPieceSpawns() {
        val g = dropFrom(11)
        assertFalse(g.rotateCw())
        assertNull(g.current)
        g.flushHardDropSlide()
        assertEquals(Rotation.RIGHT, g.current!!.rotation)
    }

    @Test fun holdDuringTheSlideAppliesWhenTheNextPieceSpawns() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 11))
        val incoming = g.nextQueue(1)[0]
        g.hardDrop()
        assertTrue(g.hold())
        g.flushHardDropSlide()
        assertEquals(incoming, g.hold)
        assertNotEquals(incoming, g.current!!.type)
        assertFalse(g.canHold)
    }

    @Test fun pauseFreezesTheSlideAndResumeContinuesIt() {
        val g = dropFrom(11)
        val effect = g.hardDropEffect!!
        g.tick(0.02)
        val elapsed = effect.elapsed
        g.pause()
        assertEquals(GameState.PAUSED, g.state)
        g.tick(1.0)
        assertEquals(elapsed, effect.elapsed, 1e-9)
        assertTrue(g.isHardDropSliding)
        assertNull(g.current)
        g.resume()
        assertEquals(GameState.PLAYING, g.state)
        g.tick(effect.duration)
        assertFalse(g.isHardDropSliding)
        assertNotNull(g.current)
    }

    @Test fun aLockOutHardDropSkipsTheSlideAndShowsGameOver() {
        val g = newGame(); g.clearBoard()
        for (y in 0 until 20) { g.set(0, y); g.set(1, y) }
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 25))
        g.hardDrop()
        assertEquals(GameState.OVER, g.state)
        assertEquals("lock out", g.gameOverReason)
        assertNull(g.hardDropEffect)
        assertFalse(g.isHardDropSliding)
        assertNotNull(g.gameOverEffect)
        assertTrue(g.isGameOverAnimating)
    }

    @Test fun aGravityLockDoesNotSlide() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 1))
        g.tick(Game.LOCK_DELAY + 0.01)
        assertNull(g.hardDropEffect)
        assertNotNull(g.current)
    }
}
