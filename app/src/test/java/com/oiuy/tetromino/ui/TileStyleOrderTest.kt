package com.oiuy.tetromino.ui

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class TileStyleOrderTest {
    private val n = TileStyle.entries.size

    @Test fun shuffledUsesEveryStyleOnceThenRepeatsTheSameOrder() {
        val order = TileStyleOrder.shuffled(Random(7))
        val first = (1..n).map { order.styleFor(it) }
        assertEquals(TileStyle.entries.toSet(), first.toSet())
        assertEquals(first, (n + 1..2 * n).map { order.styleFor(it) })
    }

    @Test fun styleForALevelNeverChangesDuringAGame() {
        val order = TileStyleOrder.shuffled(Random(11))
        val again = (1..40).map { order.styleFor(it) }
        repeat(5) { assertEquals(again, (1..40).map { order.styleFor(it) }) }
    }

    @Test fun neighbouringLevelsNeverShareAStyle() {
        for (seed in 0 until 50) {
            val order = TileStyleOrder.shuffled(Random(seed))
            for (level in 1..3 * n) assertNotEquals(order.styleFor(level), order.styleFor(level + 1))
        }
    }

    @Test fun eachGameGetsItsOwnOrder() {
        val orders = (0 until 10).map { seed -> (1..n).map { TileStyleOrder.shuffled(Random(seed)).styleFor(it) } }.toSet()
        assertTrue(orders.size > 1)
    }

    @Test fun aPickedStyleIsUsedOnEveryLevel() {
        val order = TileStyleOrder.forNewGame(TileStyle.VOXEL, Random(1))
        assertTrue(order.isFixed)
        assertTrue((1..30).all { order.styleFor(it) == TileStyle.VOXEL })
        assertFalse(TileStyleOrder.forNewGame(null, Random(1)).isFixed)
    }
}
