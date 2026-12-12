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

    @Test fun aNormalPlayGameOverKeepsTheCollapseRunningUntilItFinishes() {
        val g = midCollapse()
        val duration = g.gameOverEffect!!.duration
        val elapsed = g.gameOverEffect!!.elapsed
        assertTrue(elapsed < duration)
        assertFalse(g.showGameOverMenu)
        // Time passes in the game with no lifecycle events: the collapse must
        // keep running and the menu must stay hidden.
        g.onEnterForeground()
        assertFalse("a resume without a prior leave must not skip", g.showGameOverMenu)
        assertTrue(g.isGameOverAnimating)
        g.tick(0.10)
        assertEquals(elapsed + 0.10, g.gameOverEffect!!.elapsed, 1e-9)
        assertFalse(g.showGameOverMenu)
        g.tick(duration)
        assertTrue(g.gameOverEffect!!.finished)
        assertTrue(g.showGameOverMenu)
        assertFalse(g.isGameOverAnimating)
    }

    @Test fun enteringForegroundWithoutAPriorLeaveDoesNotSkipTheCollapse() {
        // This is the v0.3.0 regression: a LifecycleEventObserver replays
        // ON_RESUME when it is added, which used to call onEnterForeground()
        // and skip a collapse that had just started in normal play.
        val g = midCollapse()
        val elapsed = g.gameOverEffect!!.elapsed
        g.onEnterForeground()
        assertEquals(GameState.OVER, g.state)
        assertFalse(g.gameOverEffect!!.finished)
        assertFalse(g.showGameOverMenu)
        assertTrue(g.isGameOverAnimating)
        assertEquals(elapsed, g.gameOverEffect!!.elapsed, 0.0)
        assertFalse(g.leftForegroundDuringGameOver)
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
