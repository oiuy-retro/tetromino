package com.oiuy.tetromino.sound

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

/** Every soundscape can make every sound, cleanly. */
class VoicesTest {
    private val scapes = Soundscape.entries.mapNotNull { s -> s.voices()?.let { s to it } }

    @Test fun everySoundRendersCleanly() {
        for ((scape, voices) in scapes) for (id in SoundId.entries) {
            val takes = voices.variants(id)
            assertTrue("$scape $id takes", takes in 1..6)
            for (take in 0 until takes) {
                val x = voices.render(id, take)
                val name = "$scape $id #$take"
                assertTrue("$name is empty", x.size > Synth.SR / 100)
                assertTrue("$name is too long", x.size < Synth.SR * 5)
                assertTrue("$name has NaN", x.all { it.isFinite() })
                val peak = Synth.peak(x)
                assertTrue("$name peak $peak", peak in 0.02f..Synth.PEAK_CEILING + 1e-4f)
                assertTrue("$name starts with a click", abs(x.first()) < 0.01f)
                assertTrue("$name ends with a click", abs(x.last()) < 0.01f)
            }
        }
    }

    @Test fun rendersAreRepeatable() {
        for ((_, voices) in scapes) {
            assertArrayEquals(voices.render(SoundId.HARD_DROP, 0), voices.render(SoundId.HARD_DROP, 0), 0f)
        }
    }

    @Test fun takesDiffer() {
        val a = ZenVoices.render(SoundId.SOFT_DROP, 0)
        val b = ZenVoices.render(SoundId.SOFT_DROP, 1)
        assertFalse(a.contentEquals(b))
    }

    @Test fun pitchJitterStaysSmall() {
        for ((_, voices) in scapes) for (id in SoundId.entries) assertTrue(voices.pitchJitter(id) in 0f..0.1f)
    }

    @Test fun levelsAndVolumeJitterStayInRange() {
        for ((_, voices) in scapes) for (id in SoundId.entries) {
            assertTrue(voices.level(id) in 0.1f..1f)
            assertTrue(voices.volumeJitter(id) in 0f..0.5f)
        }
    }

    @Test fun walkingSoundsHaveSeveralNotes() {
        for ((_, voices) in scapes) for (id in SoundId.entries) {
            if (voices.walksTakes(id)) assertTrue("$id", voices.variants(id) >= 3)
        }
    }

    @Test fun wavHeaderDescribesMono16Bit() {
        val bytes = Wav.encode(floatArrayOf(0f, 1f, -1f), 44_100)
        assertEquals("RIFF", String(bytes, 0, 4))
        assertEquals("WAVE", String(bytes, 8, 4))
        assertEquals(44 + 6, bytes.size)
        assertEquals(1, bytes[22].toInt()) // one channel
        assertEquals(16, bytes[34].toInt()) // 16 bits
        assertEquals(0x7F, bytes[47].toInt() and 0xFF) // +1.0 -> 32767, high byte
    }
}
