package com.oiuy.tetromino.sound

import kotlin.math.exp
import kotlin.math.sin

/**
 * Arcade: bright two-operator FM blips, zaps and fanfares in the spirit of late-80s and 90s arcade
 * cabinets, with a touch of the grit of their 8-bit-ish sound chips. All original phrases in C major.
 */
internal object ArcadeVoices : Voices {
    override fun render(id: SoundId, variant: Int): FloatArray {
        val rng = Rng(2000L * id.ordinal + variant + 11)
        return when (id) {
            SoundId.MOVE -> done(blip(1568.0, 0.04, ratio = 1.0, index = 2.2), 0.4)
            SoundId.ROTATE -> done(
                Synth.sequence(
                    0.0 to blip(1046.5, 0.03, ratio = 2.0, index = 1.6),
                    0.024 to blip(1568.0, 0.04, ratio = 2.0, index = 1.6),
                ),
                0.5,
            )
            SoundId.SOFT_DROP -> done(blip(392.0, 0.03, ratio = 1.0, index = 3.0, glideTo = 330.0), 0.45)
            SoundId.LOCK -> lockThock(rng)
            SoundId.HARD_DROP -> hardDropBoom(rng)
            SoundId.HOLD -> done(
                Synth.sequence(
                    0.0 to swoop(320.0, 1500.0, 0.1),
                    0.075 to swoop(320.0, 1500.0, 0.1).also { scale(it, 0.35) },
                ),
                0.55,
            )
            SoundId.CLEAR_1 -> arpeggio(intArrayOf(84, 88, 91), 0.045, tail = 0.2)
            SoundId.CLEAR_2 -> arpeggio(intArrayOf(84, 88, 91, 96), 0.045, tail = 0.22)
            SoundId.CLEAR_3 -> arpeggio(intArrayOf(84, 88, 91, 96, 100), 0.042, tail = 0.3, chord = intArrayOf(84, 88, 91))
            SoundId.CLEAR_4 -> arpeggio(
                intArrayOf(72, 76, 79, 84, 88, 91, 96),
                0.034,
                tail = 0.55,
                chord = intArrayOf(84, 88, 91, 96),
            )
            SoundId.TSPIN -> spinZap()
            SoundId.COMBO -> done(coin(), 0.55)
            SoundId.LEVEL_UP -> arpeggio(
                intArrayOf(72, 76, 79, 84, 88, 91, 96, 100),
                0.06,
                tail = 0.45,
                chord = intArrayOf(84, 88, 91, 96),
            )
            SoundId.GAME_OVER -> gameOver()
        }
    }

    // ------------------------------------------------------------------ building blocks

    /** A short FM blip at [freq] that may glide to [glideTo]. */
    private fun blip(freq: Double, seconds: Double, ratio: Double, index: Double, glideTo: Double = freq): FloatArray {
        val f = if (glideTo == freq) ({ _: Double -> freq }) else Synth.glide(freq, glideTo, seconds * 0.3)
        val x = Synth.fm(seconds, f, ratio, { t -> index * exp(-t / 0.012) }, feedback = 0.3)
        return Synth.shape(x, Synth.hit(0.001, seconds))
    }

    /** One FM brass-bell note, the building block of every jingle here. */
    private fun note(midi: Int, seconds: Double, t60: Double = seconds, bright: Double = 2.2, vibrato: Double = 0.0): FloatArray {
        val f0 = Synth.midi(midi.toDouble())
        val freq = if (vibrato > 0.0) ({ t: Double -> f0 * (1.0 + vibrato * sin(2 * Math.PI * 6.0 * t) * (t / (t + 0.12))) }) else ({ _: Double -> f0 })
        val x = Synth.fm(seconds, freq, ratio = 1.0, index = { t -> 0.5 + bright * exp(-t / 0.06) }, feedback = 0.4)
        val octave = Synth.fm(seconds, { t -> freq(t) * 2.0 }, ratio = 2.0, index = { t -> 0.8 * exp(-t / 0.03) })
        Synth.mix(x, octave, gain = 0.25f)
        return Synth.shape(x, Synth.hit(0.002, t60))
    }

    private fun swoop(from: Double, to: Double, seconds: Double): FloatArray {
        val x = Synth.fm(seconds, Synth.expRamp(from, to, seconds), ratio = 1.0, index = { 2.4 }, feedback = 0.4)
        return Synth.shape(x, Synth.gate(0.002, seconds * 0.7, seconds))
    }

    /** Notes one after another, each ringing on, then an optional held [chord] with vibrato. */
    private fun arpeggio(notes: IntArray, step: Double, tail: Double, chord: IntArray? = null): FloatArray {
        val parts = ArrayList<Pair<Double, FloatArray>>()
        notes.forEachIndexed { i, n -> parts += i * step to note(n, step * 3 + 0.12, t60 = step * 3 + 0.1) }
        if (chord != null) {
            val at = notes.size * step
            for (n in chord) parts += at to note(n, tail + 0.25, t60 = tail + 0.3, bright = 2.0, vibrato = 0.006).also { scale(it, 0.5) }
        }
        val out = Synth.sequence(*parts.toTypedArray())
        return done(echo(out, 0.11, 0.28, repeats = 2), 0.75)
    }

    private fun lockThock(rng: Rng): FloatArray {
        val body = Synth.fm(0.12, Synth.glide(330.0, 110.0, 0.02), ratio = 1.0, index = { t -> 4.0 * exp(-t / 0.015) }, feedback = 0.2)
        Synth.shape(body, Synth.hit(0.001, 0.12))
        val click = Synth.shape(Synth.highpass(Synth.noise(0.008, rng), 3000.0), Synth.hit(0.0003, 0.006))
        Synth.mix(body, click, gain = 0.45f)
        return done(body, 0.7)
    }

    /** A heavy kick sweeping down with a metallic FM crash over it. */
    private fun hardDropBoom(rng: Rng): FloatArray {
        val seconds = 0.45
        val kick = Synth.fm(seconds, Synth.glide(900.0, 52.0, 0.028), ratio = 1.0, index = { t -> 5.0 * exp(-t / 0.02) }, feedback = 0.1)
        Synth.shape(kick, Synth.hit(0.0005, 0.38))
        val metal = Synth.fm(seconds, { 233.0 }, ratio = 1.414, index = { t -> 9.0 * exp(-t / 0.05) }, feedback = 0.9)
        Synth.shape(metal, Synth.hit(0.001, 0.2))
        val hiss = Synth.shape(Synth.highpass(Synth.noise(0.15, rng), 2200.0), Synth.hit(0.0005, 0.09))
        Synth.mix(kick, metal, gain = 0.32f)
        Synth.mix(kick, hiss, gain = 0.22f)
        return done(kick, 0.95)
    }

    private fun spinZap(): FloatArray {
        val seconds = 0.26
        val zap = Synth.fm(
            seconds,
            { t -> (520.0 + 1200.0 * (t / seconds)) * (1.0 + 0.12 * sin(2 * Math.PI * 22.0 * t)) },
            ratio = 2.0,
            index = { 2.0 },
            feedback = 0.5,
        )
        Synth.shape(zap, Synth.gate(0.003, seconds * 0.8, seconds))
        val ding = Synth.fm(0.5, { 2093.0 }, ratio = 3.5, index = { t -> 3.5 * exp(-t / 0.08) })
        Synth.shape(ding, Synth.hit(0.001, 0.45))
        return done(echo(Synth.sequence(0.0 to zap, 0.22 to ding.also { scale(it, 0.7) }), 0.1, 0.25, 2), 0.7)
    }

    /** A bright bell ping that flicks up into its note. The player raises it with the combo. */
    private fun coin(): FloatArray {
        val f0 = Synth.midi(88.0)
        val x = Synth.fm(0.45, Synth.glide(f0 * 0.94, f0, 0.008), ratio = 3.0, index = { t -> 2.5 * exp(-t / 0.06) }, feedback = 0.1)
        return Synth.shape(x, Synth.hit(0.001, 0.42))
    }

    private fun gameOver(): FloatArray {
        val line = intArrayOf(79, 75, 72, 67)
        val parts = ArrayList<Pair<Double, FloatArray>>()
        line.forEachIndexed { i, n ->
            val last = i == line.lastIndex
            val seconds = if (last) 0.9 else 0.22
            val f0 = Synth.midi(n.toDouble())
            val freq = if (last) ({ t: Double -> f0 * (1.0 - 0.06 * (t / seconds)) }) else ({ _: Double -> f0 })
            val x = Synth.fm(seconds, freq, ratio = 1.0, index = { t -> 1.0 + 1.5 * exp(-t / 0.1) }, feedback = 0.45)
            Synth.shape(x, if (last) Synth.gate(0.004, 0.3, seconds) else Synth.gate(0.004, 0.16, seconds))
            parts += i * 0.2 to x
        }
        return done(echo(Synth.sequence(*parts.toTypedArray()), 0.13, 0.25, 2), 0.7)
    }

    // ------------------------------------------------------------------ effects

    /** Simple repeating echo, the cheap trick of the era. */
    private fun echo(x: FloatArray, delay: Double, feedback: Double, repeats: Int): FloatArray {
        val d = Synth.samples(delay)
        val out = FloatArray(x.size + d * repeats)
        var g = 1.0
        for (r in 0..repeats) {
            for (i in x.indices) out[i + r * d] += (x[i] * g).toFloat()
            g *= feedback
        }
        return out
    }

    /** A little sound-chip grit: coarse amplitude steps, held for two samples. */
    private fun crunch(x: FloatArray): FloatArray {
        val steps = 256f
        var held = 0f
        for (i in x.indices) {
            if (i % 2 == 0) held = kotlin.math.round(x[i] * steps) / steps
            x[i] = held
        }
        return x
    }

    private fun scale(x: FloatArray, g: Double) {
        for (i in x.indices) x[i] *= g.toFloat()
    }

    private fun done(x: FloatArray, peak: Double): FloatArray {
        // Keep the top end bright but not hissy: FM sidebands above this only add harshness.
        val normalised = Synth.finish(Synth.lowpass(x, 11_000.0), 1.0)
        return Synth.finish(crunch(normalised), peak)
    }
}
