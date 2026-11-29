package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class GameOverLifecycleTest {
    private fun midCollapse(): Game {
        val g = newGame(); g.clearBoard()
        g.board[0][0] = PieceType.T
        g.board[0][1] = PieceType.T
        g.board[3][5] = PieceType.Z
        g.debugEndGame("block out")
        assertTrue(g.isGameOverAnimating)
        assertFalse(g.showGameOverMenu)
        g.tick(0.20)
        assertTrue(g.isGameOverAnimating)
        return g
    }

    @Test fun leavingTheAppMidCollapseFinishesTheMenuState() {
        val g = midCollapse()
        val score = g.score
        g.onLeaveForeground()
        assertEquals(GameState.OVER, g.state)
        assertTrue(g.gameOverEffect!!.finished)
        assertFalse(g.isGameOverAnimating)
        assertTrue(g.showGameOverMenu)
        assertEquals(1f, g.gameOverEffect!!.overlayAlpha(), 1e-5f)
        assertEquals(score, g.score)
        // Coming back is idempotent and must not return to play.
        g.onEnterForeground()
        assertEquals(GameState.OVER, g.state)
        assertTrue(g.showGameOverMenu)
    }

    @Test fun returningWithoutAPriorLeaveAlsoShowsTheMenu() {
        // Simulates ON_PAUSE being missed and only ON_RESUME arriving, or the
        // skip having been composed too late while the frame clock was stopped.
        val g = midCollapse()
        g.onEnterForeground()
        assertEquals(GameState.OVER, g.state)
        assertTrue(g.gameOverEffect!!.finished)
        assertTrue(g.showGameOverMenu)
        assertFalse(g.isGameOverAnimating)
    }

    @Test fun onceEverySectionHasStartedThePlayfieldIsEmptyButTheMenuStillWaitsUntilSkip() {
        val g = midCollapse()
        val effect = g.gameOverEffect!!
        // Jump to just after the last section starts falling, but before duration
        // (and before the overlay fade). This is the stuck screenshot: empty well,
        // no pause button, no Game Over menu.
        val lastStart = effect.drops.maxOf { it.startTime }
        effect.elapsed = (lastStart + 1e-3).coerceAtMost(effect.duration - 0.05)
        assertTrue("all sections have started", effect.drops.all { effect.hasStarted(it) })
        assertFalse("collapse not finished yet", effect.finished)
        assertFalse(g.showGameOverMenu)
        assertTrue(effect.overlayAlpha() < 0.05f)
        g.onLeaveForeground()
        assertTrue(g.showGameOverMenu)
        assertTrue(effect.finished)
    }

    @Test fun leavingDuringAPlayingGameStillPausesAndDoesNotEndIt() {
        val g = newGame(); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 15))
        g.onLeaveForeground()
        assertEquals(GameState.PAUSED, g.state)
        assertFalse(g.showGameOverMenu)
        g.tick(5.0)
        assertEquals(15, g.current!!.y)
        g.onEnterForeground()
        assertEquals("must not auto-resume", GameState.PAUSED, g.state)
        g.resume()
        g.tick(1.01)
        assertEquals(14, g.current!!.y)
    }

    @Test fun leavingDuringAHardDropSlideThatWillBlockOutGoesToThePauseScreen() {
        val g = newGame(); g.clearBoard()
        for (x in 3..6) for (y in 18..21) g.set(x, y)
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 12))
        g.hardDrop()
        assertEquals(GameState.PLAYING, g.state)
        assertTrue(g.isHardDropSliding)
        g.onLeaveForeground()
        assertEquals(GameState.PAUSED, g.state)
        assertFalse(g.showGameOverMenu)
        assertTrue(g.isHardDropSliding)
        g.onEnterForeground()
        assertEquals(GameState.PAUSED, g.state)
        g.resume()
        g.flushHardDropSlide()
        assertEquals(GameState.OVER, g.state)
        assertEquals("block out", g.gameOverReason)
        // Collapse may still be running; a subsequent leave must reveal the menu.
        if (!g.showGameOverMenu) g.onLeaveForeground()
        assertTrue(g.showGameOverMenu)
    }

    @Test fun aLockOutHardDropThenLeavingTheAppShowsTheMenu() {
        val g = newGame(); g.clearBoard()
        for (y in 0 until 20) { g.set(0, y); g.set(1, y) }
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 25))
        g.hardDrop()
        assertEquals(GameState.OVER, g.state)
        assertEquals("lock out", g.gameOverReason)
        assertNull(g.hardDropEffect)
        // Collapse starts immediately on lock-out (the slide is skipped).
        if (g.isGameOverAnimating) {
            assertFalse(g.showGameOverMenu)
            g.onLeaveForeground()
        }
        assertTrue(g.showGameOverMenu)
        assertEquals(GameState.OVER, g.state)
    }
}
