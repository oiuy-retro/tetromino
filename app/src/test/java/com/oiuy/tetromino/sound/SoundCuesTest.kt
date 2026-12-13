package com.oiuy.tetromino.sound

import com.oiuy.tetromino.game.ClearResult
import com.oiuy.tetromino.game.GameEvent
import com.oiuy.tetromino.game.TSpin
import org.junit.Assert.*
import org.junit.Test

class SoundCuesTest {
    private fun clear(lines: Int, combo: Int = 0, tSpin: TSpin = TSpin.NONE) =
        GameEvent.LinesCleared(lines, ClearResult(lines, tSpin, false, combo, false, 100))

    @Test fun eachClearSizeHasItsOwnSound() {
        val c = SoundCues()
        val ids = (1..4).map { c.cues(clear(it), 0.0).first().id }
        assertEquals(listOf(SoundId.CLEAR_1, SoundId.CLEAR_2, SoundId.CLEAR_3, SoundId.CLEAR_4), ids)
    }

    @Test fun biggerClearsAreLouder() {
        val c = SoundCues()
        val volumes = (1..4).map { c.cues(clear(it), 0.0).first().volume }
        assertEquals(volumes.sorted(), volumes)
        assertTrue(volumes.last() > volumes.first())
        assertTrue(volumes.all { it in 0f..1f })
    }

    @Test fun comboNotesClimbTheScaleAndStopAtAnOctave() {
        val c = SoundCues()
        assertTrue(c.cues(clear(1, combo = 0), 0.0).none { it.id == SoundId.COMBO })
        val rates = (1..9).map { n -> c.cues(clear(1, combo = n), 0.0).single { it.id == SoundId.COMBO }.rate }
        for (i in 1 until rates.size) assertTrue(rates[i] >= rates[i - 1])
        assertEquals(1f, rates.first(), 1e-6f)
        assertEquals(2f, rates.last(), 1e-6f)
    }

    @Test fun aTSpinClearAddsTheSpinSound() {
        val cues = SoundCues().cues(clear(2, tSpin = TSpin.FULL), 0.0)
        assertEquals(listOf(SoundId.CLEAR_2, SoundId.TSPIN), cues.map { it.id })
    }

    @Test fun heldSoftDropIsThinnedOut() {
        val c = SoundCues()
        var played = 0
        var t = 0.0
        while (t < 1.0) {
            played += c.cues(GameEvent.SoftDropped, t).size
            t += 1.0 / 60.0
        }
        // A row every frame for a second would be 60 clicks; at most one per gap is played.
        assertTrue("played $played", played in 10..(1.0 / SoundCues.SOFT_DROP_GAP).toInt() + 1)
    }

    @Test fun longerHardDropsLandHarder() {
        val c = SoundCues()
        val short = c.cues(GameEvent.HardDropLanded(1), 0.0).single().volume
        val long = c.cues(GameEvent.HardDropLanded(18), 0.0).single().volume
        assertTrue(long > short)
        assertTrue(long <= 1f)
    }

    @Test fun theLevelUpChimeWaitsForTheClear() {
        val cue = SoundCues().cues(GameEvent.LevelUp(3), 0.0).single()
        assertEquals(SoundId.LEVEL_UP, cue.id)
        assertTrue(cue.delay > 0.0)
    }

    @Test fun savedNamesRoundTripAndUnknownOnesFallBack() {
        for (s in Soundscape.entries) assertEquals(s, Soundscape.fromName(s.name))
        assertEquals(Soundscape.DEFAULT, Soundscape.fromName(null))
        assertEquals(Soundscape.DEFAULT, Soundscape.fromName("NOPE"))
        assertNull(Soundscape.OFF.voices())
    }

    @Test fun hardDropStaysQuiet() {
        // A hard drop happens all game, so even the longest drop plays well below full volume.
        assertTrue(SoundCues.hardDropVolume(16) <= 0.5f)
        assertTrue(SoundCues.hardDropVolume(0) < SoundCues.hardDropVolume(16))
    }
}
