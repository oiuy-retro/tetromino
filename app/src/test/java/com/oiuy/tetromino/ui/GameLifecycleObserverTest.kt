package com.oiuy.tetromino.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.clearBoard
import com.oiuy.tetromino.game.newGame
import org.junit.Assert.*
import org.junit.Test

/**
 * Drives the same [dispatchGameLifecycleEvent] path as [GameLifecycleEffect],
 * through a real [LifecycleRegistry]. Adding an observer while already RESUMED
 * replays ON_CREATE / ON_START / ON_RESUME — the v0.3.0 skip-on-any-resume
 * policy treated that replay as "the user came back" and cancelled the collapse.
 */
class GameLifecycleObserverTest {
    private class Owner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private fun midCollapse(): Game {
        val g = newGame(); g.clearBoard()
        g.board[0][0] = PieceType.T
        g.board[0][1] = PieceType.T
        g.board[3][5] = PieceType.Z
        g.debugEndGame("block out")
        g.tick(0.20)
        assertTrue(g.isGameOverAnimating)
        assertFalse(g.showGameOverMenu)
        return g
    }

    private fun attach(owner: Owner, game: Game): androidx.lifecycle.LifecycleEventObserver {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            dispatchGameLifecycleEvent(game, event)
        }
        owner.registry.addObserver(observer)
        return observer
    }

    @Test fun addingAnObserverWhileResumedDoesNotSkipARunningCollapse() {
        val g = midCollapse()
        val owner = Owner()
        owner.registry.currentState = Lifecycle.State.RESUMED
        attach(owner, g)
        assertEquals(GameState.OVER, g.state)
        assertFalse(g.showGameOverMenu)
        assertTrue(g.isGameOverAnimating)
        assertFalse(g.leftForegroundDuringGameOver)
    }

    @Test fun reRegisteringAnObserverWhileResumedDoesNotSkipARunningCollapse() {
        val g = midCollapse()
        val owner = Owner()
        owner.registry.currentState = Lifecycle.State.RESUMED
        val first = attach(owner, g)
        assertFalse(g.showGameOverMenu)
        owner.registry.removeObserver(first)
        attach(owner, g)
        assertFalse("replayed ON_RESUME must not skip", g.showGameOverMenu)
        assertTrue(g.isGameOverAnimating)
        g.tick(0.05)
        assertFalse(g.gameOverEffect!!.finished)
    }

    @Test fun aGenuinePauseWhileOverSkipsAndALaterResumeKeepsTheMenu() {
        val g = midCollapse()
        val owner = Owner()
        owner.registry.currentState = Lifecycle.State.RESUMED
        attach(owner, g)
        assertFalse(g.showGameOverMenu)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        assertTrue(g.leftForegroundDuringGameOver)
        assertTrue(g.showGameOverMenu)
        assertEquals(GameState.OVER, g.state)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        assertTrue(g.showGameOverMenu)
        assertEquals(GameState.OVER, g.state)
    }

    @Test fun aGenuineStopWhileOverAlsoSkips() {
        val g = midCollapse()
        val owner = Owner()
        owner.registry.currentState = Lifecycle.State.RESUMED
        attach(owner, g)
        owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        // already skipped on pause; start a fresh collapse to test ON_STOP alone
        val g2 = midCollapse()
        val owner2 = Owner()
        owner2.registry.currentState = Lifecycle.State.STARTED
        attach(owner2, g2)
        assertFalse(g2.showGameOverMenu)
        owner2.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        assertTrue(g2.leftForegroundDuringGameOver)
        assertTrue(g2.showGameOverMenu)
    }
}
