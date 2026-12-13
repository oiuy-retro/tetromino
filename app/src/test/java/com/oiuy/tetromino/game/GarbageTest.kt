package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class GarbageTest {
    private fun battleGame(seed: Int = 1) = Game(1, Random(seed), garbageEnabled = true, garbageRandom = Random(9))

    private fun result(lines: Int, tSpin: TSpin = TSpin.NONE, b2b: Boolean = false, combo: Int = 0, perfect: Boolean = false) =
        ClearResult(lines, tSpin, b2b, combo, perfect, 0)

    @Test fun attackTable() {
        assertEquals(0, Attack.rowsSent(result(1)))
        assertEquals(1, Attack.rowsSent(result(2)))
        assertEquals(2, Attack.rowsSent(result(3)))
        assertEquals(4, Attack.rowsSent(result(4)))
        assertEquals(5, Attack.rowsSent(result(4, b2b = true)))
        assertEquals(2, Attack.rowsSent(result(1, TSpin.FULL)))
        assertEquals(4, Attack.rowsSent(result(2, TSpin.FULL)))
        assertEquals(6, Attack.rowsSent(result(3, TSpin.FULL)))
        assertEquals(0, Attack.rowsSent(result(1, TSpin.MINI)))
        assertEquals(1, Attack.rowsSent(result(2, TSpin.MINI)))
        assertEquals(10, Attack.rowsSent(result(1, perfect = true)))
        assertEquals(1, Attack.rowsSent(result(1, combo = 2)))
        assertEquals(5, Attack.rowsSent(result(1, combo = 40)))
        assertEquals(0, Attack.rowsSent(result(0, TSpin.FULL)))
    }

    @Test fun garbageRisesAfterALockThatClearsNothing() {
        val g = battleGame()
        g.clearBoard()
        g.receiveGarbage(3)
        assertEquals(3, g.incomingGarbage)
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 5))
        g.hardDrop()
        g.flushHardDropSlide()
        assertEquals(0, g.incomingGarbage)
        assertEquals(3, g.garbageReceived)
        for (y in 0 until 3) {
            val gaps = (0 until Game.WIDTH).filter { g.board[y][it] == null }
            assertEquals("one gap per garbage row", 1, gaps.size)
            assertTrue((0 until Game.WIDTH).all { it in gaps || g.board[y][it] == PieceType.G })
        }
        // One batch shares one gap column.
        val gap0 = (0 until Game.WIDTH).first { g.board[0][it] == null }
        assertTrue((0 until 3).all { g.board[it][gap0] == null })
        // The O landed on the floor and was lifted with the stack.
        assertEquals(PieceType.O, g.board[3][0])
        assertEquals(PieceType.O, g.board[4][1])
    }

    @Test fun clearsCancelIncomingGarbageThenSend() {
        val g = battleGame()
        g.clearBoard()
        for (y in 0 until 4) g.fillRow(y, 0)
        g.set(5, 4) // so the clear is not a perfect clear
        g.receiveGarbage(1)
        g.debugSetCurrent(verticalI(0))
        g.hardDrop()
        // A four-line clear sends 4: 1 cancels the waiting row, 3 go out.
        assertEquals(0, g.incomingGarbage)
        assertEquals(3, g.takeOutgoingGarbage())
        assertEquals(0, g.takeOutgoingGarbage())
        assertEquals(3, g.garbageSent)
    }

    @Test fun soloGamesIgnoreGarbage() {
        val g = newGame()
        g.receiveGarbage(4)
        assertEquals(0, g.incomingGarbage)
        g.clearBoard()
        for (y in 0 until 4) g.fillRow(y, 0)
        g.debugSetCurrent(verticalI(0))
        g.hardDrop()
        assertEquals(0, g.takeOutgoingGarbage())
    }

    @Test fun garbageThatPushesTheStackOutTopsOut() {
        val g = battleGame()
        g.clearBoard()
        g.set(5, Game.HEIGHT - 1)
        g.receiveGarbage(2)
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 5))
        g.hardDrop()
        g.flushHardDropSlide()
        assertEquals(GameState.OVER, g.state)
        assertEquals("top out", g.gameOverReason)
    }

    @Test fun theBagNeverDealsGarbage() {
        val bag = Bag(Random(3))
        repeat(700) { assertNotEquals(PieceType.G, bag.next()) }
    }
}
