package com.oiuy.tetromino.sound

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandheldVoicesTest {
    private fun energy(x: FloatArray): Double = x.sumOf { it.toDouble() * it }

    /** Share of [x]'s energy above [hz] (two cascaded high-passes, so about 24 dB per octave). */
    private fun shareAbove(x: FloatArray, hz: Double): Double {
        val hi = Synth.highpass(Synth.highpass(x, hz), hz)
        return energy(hi) / energy(x).coerceAtLeast(1e-12)
    }

    @Test fun nothingHarshUpTop() {
        for (id in SoundId.entries) for (v in 0 until HandheldVoices.variants(id)) {
            val share = shareAbove(HandheldVoices.render(id, v), 7000.0)
            assertTrue("$id/$v has ${"%.4f".format(share)} of its energy above 7 kHz", share < 0.01)
        }
    }

    @Test fun rotateIsShortAndWarm() {
        val x = HandheldVoices.render(SoundId.ROTATE, 0)
        assertTrue("rotate lasts ${x.size / Synth.SR.toDouble()} s", x.size < Synth.SR * 0.35)
        val share = shareAbove(x, 4000.0)
        assertTrue("rotate has ${"%.3f".format(share)} of its energy above 4 kHz", share < 0.08)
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
