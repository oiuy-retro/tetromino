package com.oiuy.tetromino.ui.fx

import com.oiuy.tetromino.game.ClearResult
import com.oiuy.tetromino.game.GameEvent
import com.oiuy.tetromino.game.TSpin
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class ScorePopupsTest {
    private fun result(lines: Int, combo: Int = 0, b2b: Boolean = false, tSpin: TSpin = TSpin.NONE, points: Int = 100) =
        ClearResult(lines, tSpin, b2b, combo, false, points)

    private fun peak(p: ScorePopup, pick: (PopupPose) -> Float): Float {
        var best = 0f
        var t = 0.0
        while (t < p.duration) { p.age = t; best = maxOf(best, abs(pick(ScorePopups.pose(p)))); t += 0.005 }
        p.age = 0.0
        return best
    }

    @Test fun aClearShowsItsNameAndPoints() {
        val s = ScorePopups()
        s.onEvent(GameEvent.LinesCleared(4, result(4, points = 800), centerRow = 2.0))
        val p = s.items.single()
        assertEquals("TETRIS", p.title)
        assertEquals("+800", p.points)
    }

    @Test fun aComboAddsItsNameUnderTheTitle() {
        val s = ScorePopups()
        s.add(result(2, combo = 3, b2b = false), 5.0)
        assertEquals(listOf("3 COMBO"), s.items.single().extras)
    }

    @Test fun biggerCombosAreBiggerShakeMoreAndLastLonger() {
        val s = ScorePopups()
        s.add(result(1), 5.0)
        s.add(result(4, combo = 5, b2b = true), 5.0)
        val small = s.items[0]
        val big = s.items[1]
        small.age = 0.0
        assertTrue(big.strength > small.strength)
        assertTrue(big.duration > small.duration)
        small.age = 1.0; big.age = 1.0
        assertTrue(ScorePopups.pose(big).scale > ScorePopups.pose(small).scale)
        assertTrue(peak(big) { it.rotationDeg } > peak(small) { it.rotationDeg })
        assertTrue(peak(big) { it.shakeX } > peak(small) { it.shakeX })
    }

    @Test fun everyClearSizeLooksClearlyDifferent() {
        val strengths = (1..4).map { com.oiuy.tetromino.game.ClearStrength.of(result(it)) }
        val sizes = strengths.map { ScorePopups.sizeFor(it) }
        for (i in 1 until 4) assertTrue("size grows a lot", sizes[i] > sizes[i - 1] * 1.15f)
        assertTrue("a Tetris is about twice a single", sizes[3] > sizes[0] * 1.9f)
        assertEquals(0f, ScorePopups.wobbleFor(strengths[0]), 1e-6f)
        assertEquals(0f, ScorePopups.shakeFor(strengths[0]), 1e-6f)
        assertTrue(ScorePopups.wobbleFor(strengths[3]) > 20f)
        assertEquals(0f, ScorePopups.heat(strengths[0]), 1e-6f)
        assertEquals(1f, ScorePopups.heat(strengths[3]), 1e-6f)
    }

    @Test fun deeperCombosGrowTheComboLineAndThePopup() {
        val s = ScorePopups()
        s.add(result(1, combo = 1), 5.0)
        s.add(result(1, combo = 6), 5.0)
        val (shallow, deep) = s.items
        assertEquals(6, deep.combo)
        assertTrue(deep.strength > shallow.strength)
        assertTrue(ScorePopups.sizeFor(deep.strength) > ScorePopups.sizeFor(shallow.strength))
        assertTrue(ScorePopups.comboTextSize(6) > ScorePopups.comboTextSize(1))
        assertTrue(ScorePopups.comboHeat(6) > ScorePopups.comboHeat(1))
    }

    @Test fun popupsPopInRiseAndFadeAway() {
        val s = ScorePopups()
        s.add(result(2), 6.0)
        val p = s.items.single()
        val start = ScorePopups.pose(p)
        assertTrue("starts small", start.scale < 0.2f)
        assertEquals(1f, start.alpha, 1e-6f)
        p.age = p.duration * 0.5
        assertTrue("rises", ScorePopups.pose(p).centerRow > start.centerRow)
        p.age = p.duration * 0.99
        assertTrue("fading", ScorePopups.pose(p).alpha < 0.1f)
        s.advance(p.duration)
        assertTrue("removed", s.items.isEmpty())
    }

    @Test fun aNewPopupHurriesTheOldOneOut() {
        val s = ScorePopups()
        s.add(result(1), 5.0)
        s.add(result(2, combo = 1), 5.0)
        val old = s.items[0]
        assertTrue(old.duration - old.age <= ScorePopups.HURRY_OUT + 1e-9)
        repeat(10) { s.add(result(1), 5.0) }
        assertTrue(s.items.size <= ScorePopups.MAX)
    }

    @Test fun aTSpinWithoutLinesStillPopsUp() {
        val s = ScorePopups()
        s.onEvent(GameEvent.TSpinScored(result(0, tSpin = TSpin.FULL, points = 400), 3.5))
        assertEquals("T-SPIN", s.items.single().title)
    }

    @Test fun otherEventsShowNothing() {
        val s = ScorePopups()
        s.onEvent(GameEvent.Rotated)
        s.onEvent(GameEvent.HardDropLanded(5))
        assertTrue(s.items.isEmpty())
    }
}
