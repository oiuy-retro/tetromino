package com.oiuy.tetromino.ui.fx

import com.oiuy.tetromino.game.ClearResult
import com.oiuy.tetromino.game.GameEvent
import com.oiuy.tetromino.game.TSpin
import org.junit.Assert.*
import org.junit.Test

class HapticSchedulerTest {
    private fun clear(lines: Int, combo: Int = 0, b2b: Boolean = false, points: Int = 100) =
        GameEvent.LinesCleared(lines, ClearResult(lines, TSpin.NONE, b2b, combo, false, points))

    private fun drainAll(h: HapticScheduler): List<Pulse> = buildList { h.due(Double.MAX_VALUE) { add(it) } }

    private fun assertNoOverlap(pulses: List<Pulse>) {
        for (i in 1 until pulses.size) {
            val prevEnd = pulses[i - 1].at + pulses[i - 1].millis / 1000.0
            assertTrue(
                "pulse $i starts ${pulses[i].at} before ${prevEnd + HapticScheduler.GAP}",
                pulses[i].at >= prevEnd + HapticScheduler.GAP - 1e-9,
            )
        }
    }

    @Test fun rotateIsGentlerThanAHardDropWhichIsGentlerThanAClear() {
        val h = HapticScheduler()
        h.onEvent(GameEvent.Rotated, 0.0)
        h.onEvent(GameEvent.HardDropLanded(10), 1.0)
        h.onEvent(clear(1), 2.0)
        val (rot, land, line) = drainAll(h)
        assertTrue(rot.amplitude < land.amplitude)
        assertTrue(rot.millis < land.millis)
        assertTrue(land.millis < line.millis)
    }

    @Test fun aLandingAndItsClearAreTwoSeparatePulses() {
        val h = HapticScheduler()
        h.onEvent(GameEvent.HardDropLanded(10), 5.0)
        h.onEvent(clear(4), 5.0)
        val pulses = drainAll(h)
        // One knock, then four beats for the four lines.
        assertEquals(5, pulses.size)
        assertTrue(pulses[0].amplitude < pulses[1].amplitude)
        assertNoOverlap(pulses)
    }

    @Test fun fastRotationsNeverSmearIntoABuzz() {
        val h = HapticScheduler()
        var t = 0.0
        val played = ArrayList<Pulse>()
        repeat(40) {
            h.onEvent(GameEvent.Rotated, t)
            h.due(t) { played += it }
            t += 0.02
        }
        assertTrue("some ticks are skipped", played.size < 40)
        assertTrue(played.size >= 5)
        assertNoOverlap(played)
    }

    private fun pattern(e: GameEvent.LinesCleared) =
        HapticScheduler.clearPattern(e.lines, e.result!!.combo, e.strength, e.result!!.perfectClear)

    @Test fun eachClearSizeHasItsOwnNumberOfBeats() {
        val beats = (1..4).map { pattern(clear(it)) }
        assertEquals(listOf(1, 2, 3, 4), beats.map { it.size })
        // Each size also hits harder and longer than the one before.
        for (i in 1 until 4) {
            assertTrue(beats[i][0].second >= beats[i - 1][0].second)
            assertTrue(beats[i][0].first > beats[i - 1][0].first)
        }
        // A Tetris ends on a long, full-strength beat.
        assertTrue(beats[3].last().first >= 160)
        assertEquals(255, beats[3].last().second)
    }

    @Test fun deeperCombosAddMoreAndStrongerTicks() {
        val plain = pattern(clear(1))
        val combo2 = pattern(clear(1, combo = 2))
        val combo5 = pattern(clear(1, combo = 5))
        assertEquals(plain.size + 2, combo2.size)
        assertEquals(plain.size + 5, combo5.size)
        val ticks = combo5.drop(plain.size)
        assertTrue(ticks.all { it.first == HapticScheduler.COMBO_TICK_MS })
        for (i in 1 until ticks.size) assertTrue(ticks[i].second > ticks[i - 1].second)
        // The line beat itself grows a little with the chain too.
        assertTrue(combo5[0].first >= plain[0].first)
        assertTrue(pattern(clear(1, combo = 40)).size <= 1 + HapticScheduler.MAX_COMBO_TICKS)
    }

    @Test fun aWholeComboPatternPlaysWithoutOverlap() {
        val h = HapticScheduler()
        h.onEvent(GameEvent.HardDropLanded(4), 0.0)
        h.onEvent(clear(4, combo = 6, b2b = true), 0.0)
        val pulses = drainAll(h)
        assertEquals(1 + 4 + 6, pulses.size)
        assertNoOverlap(pulses)
    }

    @Test fun pulsesWaitForTheirTimeAndCancelClearsThem() {
        val h = HapticScheduler()
        h.onEvent(GameEvent.HardDropLanded(3), 1.0)
        h.onEvent(clear(2), 1.0)
        val now = ArrayList<Pulse>()
        h.due(1.0) { now += it }
        assertEquals(1, now.size)
        assertEquals(2, h.pending)
        h.cancel()
        assertEquals(0, h.pending)
    }

    @Test fun aLongBacklogIsDroppedInsteadOfPlayingLate() {
        val h = HapticScheduler()
        repeat(20) { h.onEvent(clear(4, combo = 8), 0.0) }
        val pulses = drainAll(h)
        // Only the first whole pattern fits; the rest would start too late and are dropped.
        assertEquals(pattern(clear(4, combo = 8)).size, pulses.size)
        assertNoOverlap(pulses)
    }
}
