package com.oiuy.tetromino.ui

import com.oiuy.tetromino.game.PieceType
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class PieceFitTest {
    @Test fun outermostCornersTouchTheCircleAndNoneStickOut() {
        for (type in PieceType.PLAYABLE) {
            val fit = PieceFit.of(type)
            val cells = type.states[0]
            val minC = cells.minOf { it.first }; val minR = cells.minOf { it.second }
            val dists = cells.flatMap { (c, r) ->
                val x = (c - minC).toDouble(); val y = (r - minR).toDouble()
                listOf(x to y, x + 1 to y, x to y + 1, x + 1 to y + 1)
            }.map { (x, y) -> hypot(x - fit.centerX, y - fit.centerY) }
            assertTrue("$type sticks out", dists.all { it <= fit.radius + 1e-9 })
            assertTrue("$type touches", dists.count { kotlin.math.abs(it - fit.radius) < 1e-6 } >= 2)
        }
    }

    @Test fun knownSizes() {
        assertEquals(hypot(2.0, 0.5), PieceFit.of(PieceType.I).radius, 1e-9)
        assertEquals(hypot(1.0, 1.0), PieceFit.of(PieceType.O).radius, 1e-9)
        // A 20 px inner radius fits an O with blocks of 20 / sqrt(2) px.
        assertEquals(20f / Math.sqrt(2.0).toFloat(), PieceFit.cellSize(PieceType.O, 20f), 1e-4f)
    }
}
