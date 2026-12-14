package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class VictoryTest {
    @Test fun winnersStackLeavesThroughTheTopTopRowFirst() {
        val g = newGame()
        g.clearBoard()
        g.fillRow(0, 9)
        // A different colour on top, so it is its own section.
        for (x in 0 until 4) g.board[1][x] = PieceType.T
        g.endAsWinner()
        assertEquals(GameState.OVER, g.state)
        assertTrue(g.won)
        val effect = g.gameOverEffect!!
        assertTrue(effect.upward)
        // The first section to leave is the top one (row 1), not the bottom row.
        val first = effect.drops.minBy { it.startTime }
        assertTrue(first.section.cells.all { effect.boardY(it) == 1 })
        // Cells start where they are on the board and move up as time passes.
        val cell = first.section.cells.first()
        assertEquals(1.0, effect.displayY(cell, first), 1e-9)
        effect.elapsed = first.startTime + 0.2
        assertTrue(effect.displayY(cell, first) > 1.0)
        effect.skip()
        assertTrue(g.showGameOverMenu)
    }

    @Test fun winningPushesWonNotGameOver() {
        val g = newGame()
        g.events.drain { }
        g.endAsWinner()
        val seen = ArrayList<GameEvent>()
        g.events.drain { seen += it }
        assertTrue(GameEvent.Won in seen)
        assertFalse(GameEvent.GameOver in seen)
    }

    @Test fun losingOnTimePlaysTheUsualCollapse() {
        val g = newGame()
        g.fillRow(0, 4)
        g.endAsLoser("time up")
        assertEquals(GameState.OVER, g.state)
        assertFalse(g.won)
        assertFalse(g.gameOverEffect!!.upward)
    }
}
