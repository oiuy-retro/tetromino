package com.oiuy.tetromino.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.oiuy.tetromino.EmptyComposeActivity
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.clearBoard
import com.oiuy.tetromino.game.newGame
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class GameLifecycleEffectTest {
    @get:Rule val compose = createAndroidComposeRule<EmptyComposeActivity>()

    private class Owner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private fun midCollapse(): Game {
        val g = newGame(); g.clearBoard()
        g.board[0][0] = PieceType.T
        g.board[3][5] = PieceType.Z
        g.debugEndGame("block out")
        g.tick(0.20)
        assertTrue(g.isGameOverAnimating)
        assertFalse(g.showGameOverMenu)
        return g
    }

    @Test fun remountingTheEffectOnAResumedOwnerDoesNotSkipTheCollapse() {
        val g = midCollapse()
        val owner = Owner()
        owner.registry.currentState = Lifecycle.State.RESUMED
        var remount by mutableIntStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                key(remount) { GameLifecycleEffect(game = g) }
            }
        }
        compose.waitForIdle()
        assertFalse(g.showGameOverMenu)
        assertTrue(g.isGameOverAnimating)

        remount = 1
        compose.waitForIdle()
        assertFalse("re-registering the observer must not skip", g.showGameOverMenu)
        assertTrue(g.isGameOverAnimating)
        assertFalse(g.leftForegroundDuringGameOver)
    }

    @Test fun aPauseOnTheOwnerWhileOverShowsTheMenu() {
        val g = midCollapse()
        val owner = Owner()
        owner.registry.currentState = Lifecycle.State.RESUMED
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                GameLifecycleEffect(game = g)
            }
        }
        compose.waitForIdle()
        assertFalse(g.showGameOverMenu)
        compose.runOnIdle { owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
        compose.waitForIdle()
        assertTrue(g.showGameOverMenu)
        assertTrue(g.leftForegroundDuringGameOver)
    }
}
