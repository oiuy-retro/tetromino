package com.oiuy.tetromino.ui.fx

import com.oiuy.tetromino.game.Cell
import com.oiuy.tetromino.game.GameEvent
import org.junit.Assert.*
import org.junit.Test

class DropRippleTest {
    private fun landing(rows: Int = 10) =
        GameEvent.HardDropLanded(rows, listOf(Cell(4, 0), Cell(5, 0), Cell(4, 1), Cell(5, 1)))

    @Test fun theRingReachesNearBlocksBeforeFarOnes() {
        val r = DropRipple()
        r.onEvent(landing())
        fun peakTime(x: Double, y: Double): Double {
            val rr = DropRipple(); rr.onEvent(landing())
            var best = 0f; var at = 0.0; var t = 0.0
            while (t < DropRipple.DURATION) {
                val g = rr.glow(x, y)
                if (g > best) { best = g; at = t }
                rr.advance(1.0 / 240); t += 1.0 / 240
            }
            return at
        }
        assertTrue(peakTime(7.5, 1.0) < peakTime(9.5, 8.0))
        assertTrue(r.glow(5.0, 1.0) > 0.3f)
    }

    @Test fun nearBlocksLightUpMoreThanFarOnesAndItFades() {
        fun peak(x: Double, y: Double): Float {
            val r = DropRipple(); r.onEvent(landing())
            var best = 0f
            repeat(240) { best = maxOf(best, r.glow(x, y)); r.advance(1.0 / 240) }
            return best
        }
        assertTrue(peak(6.5, 1.0) > peak(9.5, 15.0))
        val r = DropRipple(); r.onEvent(landing())
        repeat(80) { r.advance(1.0 / 60) }
        assertFalse(r.isActive)
        assertEquals(0f, r.glow(5.0, 1.0), 0f)
    }

    @Test fun longerDropsMakeAStrongerRing() {
        assertTrue(DropRipple.strengthFor(15) > DropRipple.strengthFor(2))
        val short = DropRipple().apply { onEvent(landing(0)) }
        val long = DropRipple().apply { onEvent(landing(14)) }
        assertTrue(long.glow(5.0, 1.0) > short.glow(5.0, 1.0))
    }

    @Test fun otherEventsDoNothing() {
        val r = DropRipple()
        r.onEvent(GameEvent.Rotated)
        r.onEvent(GameEvent.HardDropLanded(3))
        assertFalse(r.isActive)
    }
}
