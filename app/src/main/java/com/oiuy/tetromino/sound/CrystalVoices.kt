package com.oiuy.tetromino.sound

import com.oiuy.tetromino.sound.Synth.Mode
import kotlin.math.exp

/**
 * Crystal: glass chimes and a soft marimba in a bright hall, every note from the D major
 * pentatonic scale (D E F# A B), so whatever happens together always sounds in tune. Made to go
 * with the game's glass, gem and neon looks.
 */
internal object CrystalVoices : Voices {
    // MIDI note numbers.
    private const val D3 = 50
    private const val D4 = 62
    private const val A4 = 69
    private const val B4 = 71
    private const val D5 = 74
    private const val E5 = 76
    private const val FS5 = 78
    private const val A5 = 81
    private const val B5 = 83
    private const val D6 = 86
    private const val E6 = 88
    private const val FS6 = 90
    private const val A6 = 93
    private const val B6 = 95
    private const val D7 = 98

    override fun variants(id: SoundId): Int = if (id == SoundId.ROTATE || id == SoundId.MOVE) 2 else 1

    override fun render(id: SoundId, variant: Int): FloatArray {
        val rng = Rng(3000L * id.ordinal + variant + 13)
        return when (id) {
            SoundId.MOVE -> Synth.finish(glass(rng, if (variant == 0) A6 else B6, 0.06), 0.3)
            SoundId.ROTATE -> Synth.finish(hall(marimba(rng, if (variant == 0) A5 else FS5, 0.22), 0.4, 0.14), 0.45)
            SoundId.SOFT_DROP -> Synth.finish(glass(rng, D7, 0.045), 0.35)
            SoundId.LOCK -> Synth.finish(
                hall(Synth.sequence(0.0 to marimba(rng, D4, 0.4), 0.0 to glass(rng, D6, 0.3).also { scale(it, 0.3) }), 0.5, 0.16),
                0.6,
            )
            SoundId.HARD_DROP -> hardDrop(rng)
            SoundId.HOLD -> chimes(rng, intArrayOf(A5, B5, D6), 0.04, ring = 0.35, peak = 0.55)
            SoundId.CLEAR_1 -> chimes(rng, intArrayOf(D6, FS6, A6), 0.07, ring = 0.9, peak = 0.72)
            SoundId.CLEAR_2 -> chimes(rng, intArrayOf(D6, FS6, A6, D7), 0.065, ring = 1.0, peak = 0.75)
            SoundId.CLEAR_3 -> chimes(rng, intArrayOf(D6, E6, FS6, A6, B6, D7), 0.06, ring = 1.1, peak = 0.78, bloom = intArrayOf(D5, A5))
            SoundId.CLEAR_4 -> chimes(
                rng,
                intArrayOf(D5, E5, FS5, A5, B5, D6, E6, FS6, A6, B6, D7),
                0.034,
                ring = 1.4,
                peak = 0.82,
                bloom = intArrayOf(D4, A4, FS5, D6),
            )
            SoundId.TSPIN -> Synth.finish(
                hall(Synth.sequence(0.0 to fmBell(A5, 1.3), 0.05 to fmBell(E6, 1.1).also { scale(it, 0.7) }), 1.0, 0.25),
                0.7,
            )
            SoundId.COMBO -> Synth.finish(hall(glass(rng, D6, 0.9), 0.8, 0.22), 0.6)
            SoundId.LEVEL_UP -> chimes(rng, intArrayOf(D5, FS5, A5, D6, FS6, A6, D7), 0.07, ring = 1.4, peak = 0.7, bloom = intArrayOf(D5, A5, D6))
            SoundId.GAME_OVER -> gameOver(rng)
        }
    }

    // ------------------------------------------------------------------ instruments

    /** A struck glass: a slightly inharmonic, airy ring with a tiny tick on top. */
    private fun glass(rng: Rng, midi: Int, t60: Double): FloatArray {
        val f = Synth.midi(midi.toDouble())
        val modes = listOf(
            Mode(f, t60, 1.0),
            Mode(f * 2.32, t60 * 0.6, 0.42),
            Mode(f * 4.25, t60 * 0.38, 0.2),
            Mode(f * 6.63, t60 * 0.22, 0.09),
        )
        val ring = Synth.strike(modes, t60 * 1.1 + 0.02, rng, attack = 0.0005)
        val tick = Synth.shape(Synth.highpass(Synth.noise(0.004, rng), 6000.0), Synth.hit(0.0002, 0.003))
        Synth.mix(ring, tick, gain = 0.25f)
        return ring
    }

    /** A soft marimba bar: tuned fundamental, its 4th and 10th partials, and the felt mallet. */
    private fun marimba(rng: Rng, midi: Int, t60: Double): FloatArray {
        val f = Synth.midi(midi.toDouble())
        val modes = listOf(
            Mode(f, t60, 1.0),
            Mode(f * 3.93, t60 * 0.35, 0.32),
            Mode(f * 9.24, t60 * 0.1, 0.08),
        )
        val bar = Synth.strike(modes, t60 * 1.1, rng, attack = 0.0012)
        val mallet = Synth.shape(Synth.lowpass(Synth.noise(0.008, rng), 1800.0), Synth.hit(0.0005, 0.006))
        Synth.mix(bar, mallet, gain = 0.2f)
        return bar
    }

    /** An FM bell (carrier and modulator at 1 : 3.5), like a small hand bell. */
    private fun fmBell(midi: Int, t60: Double): FloatArray {
        val f = Synth.midi(midi.toDouble())
        val x = Synth.fm(t60, { f }, ratio = 3.5, index = { t -> 3.0 * exp(-t / (t60 * 0.25)) })
        return Synth.shape(x, Synth.hit(0.001, t60))
    }

    // ------------------------------------------------------------------ phrases

    private fun hardDrop(rng: Rng): FloatArray {
        val bar = marimba(rng, D3, 0.7)
        val sub = Synth.shape(Synth.tone(0.25, Synth.glide(110.0, 73.4, 0.03)), Synth.hit(0.001, 0.2))
        val shimmer = Synth.sequence(0.0 to glass(rng, D6, 0.5), 0.012 to glass(rng, A6, 0.4))
        val out = Synth.sequence(0.0 to bar, 0.0 to sub.also { scale(it, 0.6) }, 0.0 to shimmer.also { scale(it, 0.28) })
        return Synth.finish(hall(out, 0.9, 0.24), 0.92)
    }

    /** Glass notes one after another, then an optional soft chord ([bloom]) underneath. */
    private fun chimes(rng: Rng, notes: IntArray, step: Double, ring: Double, peak: Double, bloom: IntArray? = null): FloatArray {
        val parts = ArrayList<Pair<Double, FloatArray>>()
        notes.forEachIndexed { i, n -> parts += i * step to glass(rng, n, ring * (1.0 - 0.02 * i)).also { scale(it, 0.8) } }
        if (bloom != null) {
            val at = notes.size * step * 0.6
            for (n in bloom) parts += at to marimba(rng, n, ring * 1.4).also { scale(it, 0.35) }
        }
        return Synth.finish(hall(Synth.sequence(*parts.toTypedArray()), 1.2, 0.3), peak)
    }

    private fun gameOver(rng: Rng): FloatArray {
        val line = intArrayOf(A5, FS5, E5, D5, B4, A4)
        val parts = ArrayList<Pair<Double, FloatArray>>()
        line.forEachIndexed { i, n -> parts += i * 0.22 to marimba(rng, n, 0.55).also { scale(it, 1.0 - 0.08 * i) } }
        parts += line.size * 0.22 to glass(rng, D5, 1.8).also { scale(it, 0.6) }
        return Synth.finish(hall(Synth.sequence(*parts.toTypedArray()), 1.4, 0.3), 0.7)
    }

    /** The bright hall every crystal sound plays in. */
    private fun hall(x: FloatArray, tail: Double, wet: Double) = Synth.reverb(x, tail, size = 0.85, damp = 0.3, wet = wet)

    private fun scale(x: FloatArray, g: Double) {
        for (i in x.indices) x[i] *= g.toFloat()
    }
}
