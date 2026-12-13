package com.oiuy.tetromino.ui.fx

import com.oiuy.tetromino.game.ClearResult
import com.oiuy.tetromino.game.GameEvent
import com.oiuy.tetromino.game.TSpin
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class FieldKickTest {
    private fun clear(lines: Int, combo: Int = 0) =
        GameEvent.LinesCleared(lines, ClearResult(lines, TSpin.NONE, false, combo, false, 100))

    private fun peaks(event: GameEvent): Pair<Float, Float> {
        val k = FieldKick()
        k.onEvent(event)
        var shake = 0f
        var flash = 0f
        repeat(60) {
            shake = maxOf(shake, abs(k.offsetX()), abs(k.offsetY()))
            flash = maxOf(flash, k.flashAlpha())
            k.advance(1.0 / 120)
        }
        return shake to flash
    }

    @Test fun aSingleDoesNothingAndATetrisHitsHardest() {
        val (s1, f1) = peaks(clear(1))
        val (s2, f2) = peaks(clear(2))
        val (s3, f3) = peaks(clear(3))
        val (s4, f4) = peaks(clear(4))
        assertEquals(0f, s1, 1e-6f)
        assertEquals(0f, f1, 1e-6f)
        assertTrue(f2 > 0f)
        assertTrue(s3 > s2 && f3 > f2)
        assertTrue(s4 > s3 * 1.5f && f4 > f3)
    }

    @Test fun deeperCombosKickHarder() {
        assertTrue(peaks(clear(1, combo = 6)).second > peaks(clear(1, combo = 1)).second)
    }

    @Test fun theKickSettles() {
        val k = FieldKick()
        k.onEvent(clear(4))
        assertTrue(k.active)
        repeat(120) { k.advance(1.0 / 60) }
        assertFalse(k.active)
        k.onEvent(GameEvent.Rotated)
        assertFalse(k.active)
    }
}
