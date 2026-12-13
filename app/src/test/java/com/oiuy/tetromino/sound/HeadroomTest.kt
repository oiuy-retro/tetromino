package com.oiuy.tetromino.sound

import com.oiuy.tetromino.game.ClearStrength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10
import kotlin.random.Random

/** Sounds leave headroom, suit small speakers, and never add up past full scale. */
class HeadroomTest {
    private val scapes = Soundscape.entries.mapNotNull { s -> s.voices()?.let { s to it } }

    @Test fun everySoundPeaksAtMinus12DbfsOrLower() {
        for ((scape, voices) in scapes) for (id in SoundId.entries) for (t in 0 until voices.variants(id)) {
            val p = Synth.peak(voices.render(id, t))
            assertTrue("$scape $id #$t peak ${db(p)} dBFS", p <= Synth.PEAK_CEILING + 1e-4f)
        }
    }

    @Test fun noSubBassForSmallSpeakers() {
        for ((scape, voices) in scapes) for (id in SoundId.entries) {
            val x = voices.render(id, 0)
            val low = Synth.lowpass(Synth.lowpass(x, 80.0), 80.0)
            val ratio = energy(low) / energy(x)
            assertTrue("$scape $id has $ratio of its energy below 80 Hz", ratio < 0.02)
        }
    }

    @Test fun soundsInASetAreMatchedByLoudness() {
        for ((scape, voices) in scapes) {
            val louds = SoundId.entries.map { id -> id to Synth.loudness(voices.render(id, 0)) }
            val top = louds.maxOf { it.second }
            for ((id, l) in louds) {
                val below = 20 * log10(top / l)
                assertTrue("$scape $id is $below dB under the loudest", below < 12.0)
            }
        }
    }

    /**
     * The worst pile-up the game makes: a long hard drop that clears a Tetris as a T-spin in a
     * long combo and levels up, every sound at the volume the game gives it. Even with no ducking
     * at all, the sum stays well below full scale, whatever the takes or pitch.
     */
    @Test fun worstCaseOverlapStaysBelowFullScale() {
        var worst = 0f
        for ((scape, voices) in scapes) for (take in 0 until voices.variants(SoundId.CLEAR_4)) {
            fun v(id: SoundId, cueVolume: Float) = cueVolume * voices.level(id)
            val parts = listOf(
                Triple(0.0, voices.render(SoundId.HARD_DROP, 0), v(SoundId.HARD_DROP, SoundCues.hardDropVolume(16))),
                Triple(0.0, voices.render(SoundId.CLEAR_4, take), v(SoundId.CLEAR_4, SoundCues.clearVolume(ClearStrength.MAX))),
                Triple(0.0, voices.render(SoundId.TSPIN, 0), v(SoundId.TSPIN, 0.7f)),
                Triple(SoundCues.COMBO_DELAY, resample(voices.render(SoundId.COMBO, 0), SoundCues.comboRate(20)), v(SoundId.COMBO, 0.7f)),
                Triple(SoundCues.LEVEL_UP_DELAY, voices.render(SoundId.LEVEL_UP, 0), v(SoundId.LEVEL_UP, 0.8f)),
            )
            // Bound for any alignment: the peaks simply added.
            val bound = parts.sumOf { (Synth.peak(it.second) * it.third).toDouble() }
            assertTrue("$scape take $take worst-case bound $bound", bound < Headroom.BUDGET)
            val mix = Synth.sequence(*parts.map { (at, x, vol) -> at to x.map { it * vol }.toFloatArray() }.toTypedArray())
            val peak = Synth.peak(mix)
            assertTrue("$scape take $take summed peak ${db(peak)} dBFS", peak < 0.5f)
            if (peak > worst) worst = peak
        }
        println("Worst-case summed peak: %.3f (%.1f dBFS)".format(worst, db(worst)))
    }

    @Test fun headroomNeverLetsTheSumPassTheBudget() {
        val rng = Random(7)
        val h = Headroom()
        var now = 0.0
        var stream = 1
        repeat(5000) {
            now += rng.nextDouble(0.0, 0.08)
            val important = rng.nextInt(4) == 0
            val peak = rng.nextDouble(0.05, Synth.PEAK_CEILING.toDouble()).toFloat()
            val plan = h.plan(now, peak, rng.nextDouble(0.2, 1.0).toFloat(), important)
            if (important) assertTrue("important sounds always play", plan.volume > 0f)
            if (plan.volume > 0f || plan.duck < 1f) h.started(now, stream++, peak, plan, rng.nextDouble(0.02, 2.0))
            val used = h.used(now)
            assertTrue("sum $used", used <= Headroom.BUDGET + 1e-4f)
            assertTrue(h.active.size <= Headroom.MAX_VOICES)
        }
    }

    @Test fun quietSceneIsUntouched() {
        val h = Headroom()
        assertEquals(Headroom.Plan(0.8f, 1f), h.plan(0.0, 0.25f, 0.8f, important = false))
    }

    @Test fun importantSoundDucksWhatIsPlaying() {
        val h = Headroom()
        for (i in 0 until 3) h.started(0.0, i + 1, 0.25f, Headroom.Plan(1f, 1f), 2.0)
        val plan = h.plan(0.1, 0.25f, 1f, important = true)
        assertEquals(1f, plan.volume, 0f)
        assertTrue(plan.duck < 1f)
        val changed = h.started(0.1, 9, 0.25f, plan, 1.0)
        assertEquals(3, changed.size)
        assertTrue(h.used(0.1) <= Headroom.BUDGET + 1e-4f)
    }

    @Test fun minorSoundIsThinnedWhenFull() {
        val h = Headroom()
        for (i in 0 until Headroom.MAX_VOICES) h.started(0.0, i + 1, 0.1f, Headroom.Plan(1f, 1f), 2.0)
        assertEquals(0f, h.plan(0.1, 0.1f, 1f, important = false).volume, 0f)
        // Once they end there is room again.
        assertEquals(1f, h.plan(3.0, 0.1f, 1f, important = false).volume, 0f)
    }

    @Test fun wavMeasureReadsPeakAndLength() {
        val info = Wav.measure(Wav.encode(floatArrayOf(0f, 0.25f, -0.5f, 0.1f), 4), 4)
        assertEquals(0.5f, info.peak, 1e-3f)
        assertEquals(1.0, info.seconds, 1e-9)
    }

    private fun resample(x: FloatArray, rate: Float): FloatArray {
        val n = (x.size / rate).toInt()
        return FloatArray(n) { i ->
            val pos = i * rate
            val j = pos.toInt().coerceAtMost(x.size - 2)
            val f = pos - j
            x[j] + (x[j + 1] - x[j]) * f
        }
    }

    private fun energy(x: FloatArray): Double = x.sumOf { it.toDouble() * it }

    private fun db(p: Float): Double = 20 * log10(p.toDouble().coerceAtLeast(1e-9))
}
