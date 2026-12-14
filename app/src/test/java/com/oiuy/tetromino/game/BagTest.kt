package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class BagTest {
    @Test fun everyGroupOfSevenIsAPermutation() {
        for (seed in 0 until 50) {
            val bag = Bag(Random(seed))
            repeat(100) {
                val group = List(7) { bag.next() }
                assertEquals(PieceType.PLAYABLE.toSet(), group.toSet())
            }
        }
    }

    @Test fun maxGapBetweenSamePieceIsTwelve() {
        val bag = Bag(Random(42))
        val seq = List(7000) { bag.next() }
        for (t in PieceType.PLAYABLE) {
            val idx = seq.indices.filter { seq[it] == t }
            val maxGap = idx.zipWithNext { a, b -> b - a - 1 }.max()
            assertTrue("gap $maxGap for $t", maxGap <= 12)
        }
    }

    @Test fun peekMatchesNext() {
        val bag = Bag(Random(7))
        bag.next(); bag.next()
        val preview = bag.peek(12)
        assertEquals(preview, List(12) { bag.next() })
    }

    @Test fun sequencesAreNotAllTheSame() {
        val a = Bag(Random(1)).let { b -> List(14) { b.next() } }
        val c = Bag(Random(2)).let { b -> List(14) { b.next() } }
        assertNotEquals(a, c)
    }

    @Test fun gameNextQueueShowsFiveAndAdvances() {
        val g = newGame(3)
        val q = g.nextQueue(5)
        assertEquals(5, q.size)
        g.hardDrop()
        g.flushHardDropSlide()
        assertEquals(q[0], g.current!!.type)
        assertEquals(q.drop(1), g.nextQueue(4))
    }
}
