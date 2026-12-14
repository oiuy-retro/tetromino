package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class TrueRandomTest {
    @Test fun dealsEveryPieceButNotInBags() {
        val src = TrueRandom(Random(5))
        val seq = List(7000) { src.next() }
        assertEquals(PieceType.PLAYABLE.toSet(), seq.toSet())
        // A bag never repeats a piece back to back more than twice; true random does it all the time.
        val repeats = seq.zipWithNext().count { (a, b) -> a == b }
        assertTrue("repeats $repeats", repeats > 700)
        val groupsThatArePermutations = seq.chunked(7).count { it.toSet().size == 7 }
        assertTrue(groupsThatArePermutations < 100)
    }

    @Test fun peekMatchesNext() {
        val src = TrueRandom(Random(9))
        val ahead = src.peek(5)
        assertEquals(ahead, List(5) { src.next() })
    }

    @Test fun gameUsesTheSourceItIsGiven() {
        val src = TrueRandom(Random(3))
        val expected = TrueRandom(Random(3)).peek(6)
        val g = Game(pieceSource = src)
        assertEquals(expected.first(), g.current!!.type)
        assertEquals(expected.drop(1), g.nextQueue(5))
    }
}
