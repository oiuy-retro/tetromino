package com.oiuy.tetromino.sound

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

class HandheldVoicesTest {
    private fun energy(x: FloatArray): Double = x.sumOf { it.toDouble() * it }

    /** Share of [x]'s energy above [hz] (two cascaded high-passes, so about 24 dB per octave). */
    private fun shareAbove(x: FloatArray, hz: Double): Double {
        val hi = Synth.highpass(Synth.highpass(x, hz), hz)
        return energy(hi) / energy(x).coerceAtLeast(1e-12)
    }

    /** Windowed power of [x] (from sample [from] to [to]) at [hz] (a single-bin DFT). */
    private fun powerAt(x: FloatArray, hz: Double, from: Int = 0, to: Int = x.size): Double {
        var re = 0.0
        var im = 0.0
        val n = to - from
        for (i in 0 until n) {
            val w = 0.5 - 0.5 * cos(2 * Math.PI * i / (n - 1))
            val a = 2 * Math.PI * hz * i / Synth.SR
            re += x[from + i] * w * cos(a)
            im -= x[from + i] * w * sin(a)
        }
        return re * re + im * im
    }

    private fun db(ratio: Double) = 10 * log10(ratio.coerceAtLeast(1e-30))

    /** Amplitude-weighted spectral centroid in Hz, from 100 Hz to 12 kHz. */
    private fun centroid(x: FloatArray): Double {
        var num = 0.0
        var den = 0.0
        var f = 100.0
        while (f <= 12_000.0) {
            val a = kotlin.math.sqrt(powerAt(x, f))
            num += a * f
            den += a
            f += 50.0
        }
        return num / den
    }

    @Test fun nothingHarshUpTop() {
        for (id in SoundId.entries) for (v in 0 until HandheldVoices.variants(id)) {
            val share = shareAbove(HandheldVoices.render(id, v), 7000.0)
            assertTrue("$id/$v has ${"%.4f".format(share)} of its energy above 7 kHz", share < 0.01)
        }
    }

    @Test fun rotateIsAShortCleanSquare() {
        val x = HandheldVoices.render(SoundId.ROTATE, 0)
        assertTrue("rotate lasts ${x.size / Synth.SR.toDouble()} s", x.size < Synth.SR * 0.35)
        // The first step (441 Hz, 2 ms to 14 ms in) is a square wave: strong odd harmonics falling as
        // 1/k (the 3rd about -9.5 dB, the 5th about -14 dB) and nothing at even or in-between
        // frequencies. That also rules out hiss and bit-crush grain.
        val a = 88
        val b = 616
        val base = powerAt(x, 441.0, a, b)
        fun rel(hz: Double) = db(powerAt(x, hz, a, b) / base)
        assertTrue("3rd harmonic ${rel(1323.0)} dB", rel(1323.0) in -12.0..-7.0)
        assertTrue("5th harmonic ${rel(2205.0)} dB", rel(2205.0) in -17.0..-11.0)
        for (hz in listOf(882.0, 1102.0, 1984.0, 2425.0)) assertTrue("$hz Hz is ${rel(hz)} dB", rel(hz) < -35.0)
    }

    @Test fun gapsAreSilentNotHissy() {
        // Rotate is silent between its notes and their echo; any noise floor would show here.
        val x = HandheldVoices.render(SoundId.ROTATE, 0)
        val gap = x.slice((Synth.SR * 0.09).toInt() until (Synth.SR * 0.17).toInt())
        val worst = gap.maxOf { kotlin.math.abs(it) }
        assertTrue("noise between rotate and its echo reaches $worst", worst < 0.0005f)
    }

    @Test fun eachSoundIsAsBrightAsItsOwnCharacter() {
        // Spectral centroids (Hz). The sounds were once dulled by a 6.5 kHz roll-off and triangle
        // waves (centroids 1400 to 2200); each has to stay at its own, brighter, square-wave level.
        val floors = mapOf(
            SoundId.MOVE to 2400.0, SoundId.ROTATE to 2300.0, SoundId.SOFT_DROP to 1900.0, SoundId.LOCK to 1650.0,
            SoundId.HOLD to 3300.0, SoundId.CLEAR_1 to 2200.0, SoundId.CLEAR_2 to 2200.0, SoundId.CLEAR_3 to 2200.0,
            SoundId.CLEAR_4 to 2200.0, SoundId.COMBO to 3100.0,
        )
        for ((id, floor) in floors) {
            val c = centroid(HandheldVoices.render(id, 0))
            assertTrue("$id centroid ${c.toInt()} Hz is under $floor", c >= floor)
        }
    }

    @Test fun holdFlipsBetweenNarrowAndWidePulses() {
        // The narrow pulses are bright: a few percent of hold's energy sits above 4 kHz.
        val share = shareAbove(HandheldVoices.render(SoundId.HOLD, 0), 4000.0)
        assertTrue("hold has ${"%.4f".format(share)} of its energy above 4 kHz", share > 0.015)
    }

    @Test fun hardDropIsNotBuzzy() {
        val share = shareAbove(HandheldVoices.render(SoundId.HARD_DROP, 0), 4000.0)
        assertTrue("hard drop has ${"%.3f".format(share)} of its energy above 4 kHz", share < 0.04)
    }

    @Test fun clearsGrowWithSize() {
        val lengths = listOf(SoundId.CLEAR_1, SoundId.CLEAR_2, SoundId.CLEAR_3, SoundId.CLEAR_4)
            .map { HandheldVoices.render(it, 0).size }
        assertTrue("clear lengths $lengths", lengths.zipWithNext().all { (a, b) -> a < b })
    }

    @Test fun labelsAvoidTrademarks() {
        val banned = Regex("""\b(nintendo|ds|tetris|mario|gameboy|game boy)\b""", RegexOption.IGNORE_CASE)
        for (s in Soundscape.entries) {
            assertFalse("${s.name} label", banned.containsMatchIn(s.label))
            assertFalse("${s.name} description", banned.containsMatchIn(s.description))
        }
    }
}
