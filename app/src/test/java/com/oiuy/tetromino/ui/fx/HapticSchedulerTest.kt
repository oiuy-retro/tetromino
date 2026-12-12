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
        assertEquals(2, pulses.size)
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

    @Test fun biggerClearsAndCombosVibrateLonger() {
        val single = HapticScheduler.clearMillis(clear(1).strength)
        val tetris = HapticScheduler.clearMillis(clear(4).strength)
        val combo = HapticScheduler.clearMillis(clear(4, combo = 4, b2b = true).strength)
        assertTrue(tetris > single)
        assertTrue(combo > tetris)
        assertTrue(combo <= 320)
        assertTrue(HapticScheduler.clearAmplitude(clear(4, combo = 4).strength) >= HapticScheduler.clearAmplitude(clear(1).strength))
    }

    @Test fun pulsesWaitForTheirTimeAndCancelClearsThem() {
        val h = HapticScheduler()
        h.onEvent(GameEvent.HardDropLanded(3), 1.0)
        h.onEvent(clear(2), 1.0)
        val now = ArrayList<Pulse>()
        h.due(1.0) { now += it }
        assertEquals(1, now.size)
        assertEquals(1, h.pending)
        h.cancel()
        assertEquals(0, h.pending)
    }

    @Test fun aLongBacklogIsDroppedInsteadOfPlayingLate() {
        val h = HapticScheduler()
        repeat(20) { h.onEvent(clear(4, combo = 8), 0.0) }
        val pulses = drainAll(h)
        assertTrue(pulses.size < 20)
        assertTrue(pulses.all { it.at <= HapticScheduler.MAX_DELAY + 1e-9 })
        assertNoOverlap(pulses)
    }
}
