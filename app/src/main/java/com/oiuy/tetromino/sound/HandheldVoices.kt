package com.oiuy.tetromino.sound

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Handheld: the sound of a mid-2000s pocket console puzzle game. Its effects are tiny chip-style
 * tones played by a sample-playback sound chip at a low rate: soft triangle-like blips that step
 * through a few pitches in a few hundredths of a second, quick pitch glides, buzzy low rumbles,
 * and a sequencer echo that repeats each effect once or twice, quieter, about a fifth of a
 * second later.
 *
 * All of it is synthesised here from sine partials, pulse waves and noise:
 * - interface sounds (move, rotate, lock, hold) are short stepped or held tones;
 * - drops are pitch glides (falling for soft drop, a rising buzzy sweep for a hard drop);
 * - clears, T-spins and combos are quick original blip runs with a lower harmony and echoes;
 * - level-up is a swelling low rumble and game over a low, gritty crumble.
 * The output stage adds a light 10-bit grain and rolls everything off above about 6.5 kHz.
 *
 * Every sound and phrase is original; nothing is sampled or copied from any game.
 */
internal object HandheldVoices : Voices {
    private const val SR = Synth.SR.toDouble()

    /** Level of the sample hiss relative to the sound (see [finishHandheld]). */
    private const val GRIT = 0.08

    /** One tick of the 60 Hz sequencer that times the runs. */
    private const val TICK = 1.0 / 60.0

    /** Sequencer echo used by most effects. */
    private const val ECHO = 0.18

    override fun variants(id: SoundId): Int = when (id) {
        SoundId.CLEAR_1, SoundId.CLEAR_2, SoundId.CLEAR_3, SoundId.CLEAR_4 -> 3
        else -> 1
    }

    override fun level(id: SoundId): Float = when (id) {
        SoundId.MOVE, SoundId.SOFT_DROP -> 0.85f
        SoundId.ROTATE -> 0.9f
        else -> 1f
    }

    // Roots (MIDI) for the three takes of each clear: E-flat6, F6 and A-flat6, so runs of clears move around.
    private val roots = intArrayOf(87, 89, 92)

    override fun render(id: SoundId, variant: Int): FloatArray {
        val rng = Rng(5000L * id.ordinal + 41L * variant + 11)
        return when (id) {
            SoundId.MOVE -> move()
            SoundId.ROTATE -> rotate()
            SoundId.SOFT_DROP -> softDrop()
            SoundId.LOCK -> lock()
            SoundId.HARD_DROP -> hardDrop(rng)
            SoundId.HOLD -> hold()
            SoundId.CLEAR_1 -> run(roots[variant], intArrayOf(0, 4, 9), null, weight = 0.75)
            SoundId.CLEAR_2 -> run(roots[variant], intArrayOf(0, 4, 7, 12), null, weight = 0.8)
            SoundId.CLEAR_3 -> run(roots[variant], intArrayOf(0, 4, 7, 9, 12, 16), -9, weight = 0.85)
            SoundId.CLEAR_4 -> tetris(roots[variant])
            SoundId.TSPIN -> run(84, intArrayOf(0, 5, 7, 12, 10, 15), -7, weight = 0.85)
            SoundId.COMBO -> combo()
            SoundId.LEVEL_UP -> levelUp()
            SoundId.GAME_OVER -> gameOver(rng)
        }
    }

    // ------------------------------------------------------------------ interface sounds

    /** Move: a tiny blip that flicks up a few semitones and is gone. */
    private fun move(): FloatArray {
        val len = 0.036
        val x = tri(len, Synth.expRamp(1340.0, 1790.0, 0.022))
        Synth.shape(x) { t -> if (t < 0.0015) t / 0.0015 else if (t < 0.02) 1.0 else Synth.db(-60.0 * (t - 0.02) / 0.03) }
        Synth.fadeOut(x, 0.006)
        return finishHandheld(echo(x, ECHO, -12.0, 1), weight = 0.55)
    }

    /** Rotate: a quick climb through four octave steps, softer at the top. */
    private fun rotate(): FloatArray {
        val x = steps(
            listOf(441.0 to 0.016, 883.0 to 0.016, 1766.0 to 0.015, 3590.0 to 0.016),
            amps = doubleArrayOf(1.0, 0.95, 0.85, 0.6),
        )
        return finishHandheld(echo(x, 0.19, -11.0, 1), weight = 0.6)
    }

    /**
     * Soft drop: a falling trill. Two descending lines, the upper a little under a third above the
     * lower, alternate every 14 ms, fading as they fall.
     */
    private fun softDrop(): FloatArray {
        val notes = ArrayList<Pair<Double, Double>>()
        for (k in 0..5) {
            val a = 1416.0 * Math.pow(515.0 / 1416.0, k / 5.0)
            notes += a to 0.014
            if (k < 5) notes += a * (if (k == 0) 1.34 else 1.19) to 0.014
        }
        val amps = DoubleArray(notes.size) { Synth.db(-1.0 - 13.0 * it / (notes.size - 1)) }
        return finishHandheld(steps(notes, amps), weight = 0.5)
    }

    /** Lock: two quick upward chirps, back to back, then their echo. */
    private fun lock(): FloatArray {
        val chirp = listOf(460.0 to 0.009, 650.0 to 0.009, 1010.0 to 0.009, 1370.0 to 0.009, 1800.0 to 0.007, 2375.0 to 0.012)
        val x = steps(chirp + chirp)
        return finishHandheld(echo(x, 12 * TICK, -11.0, 1), weight = 0.7)
    }

    /**
     * Hard drop: a low buzzy thud, then a trill that climbs from the bass in four short bursts
     * with silent gaps between them, with a little noise in it.
     */
    private fun hardDrop(rng: Rng): FloatArray {
        val len = 0.21
        val bursts = listOf(0.0 to 0.035, 0.04 to 0.077, 0.083 to 0.127, 0.133 to 0.163, 0.17 to 0.21)
        val climb = Synth.expRamp(148.0, 2230.0, 0.17)
        val f = { t: Double -> if (t < 0.0375) 140.0 else climb(t - 0.04) }
        // After the thud, alternate between the line and a note about a third above it every 10 ms.
        val trill = { t: Double -> f(t) * (if (t > 0.0375 && ((t / 0.01).toInt() and 1) == 1) 1.25 else 1.0) }
        val buzz = Synth.tone(len, trill) { ph -> pulse(ph, 5) }
        val hiss = Synth.svf(Synth.noise(len, rng), Synth.FilterMode.BAND, 1.2) { t -> f(t) * 1.5 }
        val x = mixOf(buzz to 1.0, hiss to 0.35)
        Synth.shape(x) { t ->
            val b = bursts.firstOrNull { t >= it.first && t < it.second } ?: return@shape 0.0
            minOf(1.0, (t - b.first) / 0.001, (b.second - t) / 0.001)
        }
        return finishHandheld(echo(x, 0.21, -12.0, 1), weight = 0.85)
    }

    /** Hold: a held soft-square note with a fast flutter, ringing out. */
    private fun hold(): FloatArray {
        val len = 0.44
        val x = Synth.tone(len, { 1090.0 }) { ph -> sin(ph) + 0.22 * sin(2 * ph) + 0.3 * sin(3 * ph) + 0.14 * sin(5 * ph) }
        Synth.shape(x) { t -> (1.0 + 0.12 * sin(2 * PI * 16.7 * t)) * Synth.hit(0.002, 1.4)(t) }
        Synth.fadeOut(x, 0.04)
        return finishHandheld(x, weight = 0.65)
    }

    // ------------------------------------------------------------------ clears and jingles

    /**
     * A quick run of blips, one every four 60 Hz ticks (67 ms), each 20 ms long, rising through [steps] from [root],
     * with an optional lower harmony [harmony] semitones below, echoed twice.
     */
    private fun run(root: Int, steps: IntArray, harmony: Int?, weight: Double): FloatArray {
        val x = Synth.silence(steps.size * 0.06 + 0.05)
        steps.forEachIndexed { i, s ->
            Synth.mix(x, blip(Synth.midi((root + s).toDouble()), 0.02), i * 4 * TICK)
            if (harmony != null) Synth.mix(x, blip(Synth.midi((root + s + harmony).toDouble()), 0.02), i * 4 * TICK, 0.6f)
        }
        return finishHandheld(echo(x, 12 * TICK, -7.0, 2), weight = weight)
    }

    /** Four lines: a longer two-voice run that climbs and ends on a longer high note. */
    private fun tetris(root: Int): FloatArray {
        val top = intArrayOf(0, 4, 7, 4, 9, 7, 11, 9, 12, 7, 12)
        val x = Synth.silence(top.size * 0.06 + 0.1)
        top.forEachIndexed { i, s ->
            val last = i == top.size - 1
            val len = if (last) 0.05 else 0.02
            Synth.mix(x, blip(Synth.midi((root + s).toDouble()), len), i * 4 * TICK)
            if (i % 2 == 0 || last) Synth.mix(x, blip(Synth.midi((root + s - 9).toDouble()), len), i * 4 * TICK, 0.6f)
        }
        return finishHandheld(echo(x, 12 * TICK, -7.0, 2), weight = 0.9)
    }

    /** Combo: two quick pickup blips into a fluttering high note that rings out. */
    private fun combo(): FloatArray {
        val x = Synth.silence(0.62)
        Synth.mix(x, blip(1568.0, 0.025), 0.0)
        Synth.mix(x, blip(2349.0, 0.03), 0.028)
        val len = 0.56
        val ring = tri(len, { 3136.0 })
        Synth.shape(ring) { t -> (1.0 + 0.25 * sin(2 * PI * 28.0 * t)) * Synth.hit(0.003, 1.1)(t) }
        Synth.fadeOut(ring, 0.05)
        Synth.mix(x, ring, 0.06)
        return finishHandheld(x, weight = 0.7)
    }

    /** Level up: a low buzzing rumble with a slow wobble that swells, holds and drops away. */
    private fun levelUp(): FloatArray {
        val len = 1.1
        val f = { t: Double -> 45.0 * (1.0 + 0.06 * sin(2 * PI * t / 0.3)) }
        val buzz = Synth.lowpass(Synth.lowpass(Synth.tone(len, f) { ph -> pulse(ph, 12) }, 450.0), 600.0)
        Synth.shape(buzz) { t ->
            val db = when {
                t < 0.45 -> -12.0 + 7.0 * t / 0.45
                t < 0.87 -> -5.0 - 3.0 * (t - 0.45) / 0.42
                t < 0.89 -> -8.0 - 12.0 * (t - 0.87) / 0.02
                else -> -20.0 - 4.0 * (t - 0.89) / 0.21
            }
            Synth.db(db)
        }
        Synth.fadeIn(buzz, 0.004)
        Synth.fadeOut(buzz, 0.03)
        // The rumble's fundamental is below what phone speakers play; keep only its upper harmonics.
        val trimmed = Synth.highpass(Synth.highpass(buzz, 140.0), 140.0)
        return finishHandheld(trimmed, weight = 0.85, grit = 0.02)
    }

    /** Game over: a low, gritty crumble of random low tones and noise that sinks away. */
    private fun gameOver(rng: Rng): FloatArray {
        val len = 0.75
        val hop = 0.03
        val freqs = DoubleArray((len / hop).toInt() + 2) { i ->
            val drift = 1.0 - 0.4 * i * hop / len
            val f = rng.range(80.0, 480.0) * drift
            if (rng.unit() < 0.15) f * 2.2 else f
        }
        val tones = Synth.tone(len, { t -> freqs[(t / hop).toInt()] }) { ph -> sin(ph) + sin(3 * ph) / 3 + sin(5 * ph) / 5 }
        val grit = Synth.lowpass(Synth.lowpass(Synth.noise(len, rng), 4500.0), 5000.0)
        val x = mixOf(tones to 0.4, grit to 1.0)
        Synth.shape(x) { t ->
            val db = when {
                t < 0.2 -> -7.0 + 2.0 * t / 0.2
                t < 0.45 -> -5.0 - 4.5 * (t - 0.2) / 0.25
                t < 0.5 -> -9.5 - 11.5 * (t - 0.45) / 0.05
                else -> -21.0 - 9.0 * (t - 0.5) / 0.25
            }
            Synth.db(db)
        }
        Synth.fadeIn(x, 0.003)
        Synth.fadeOut(x, 0.03)
        return finishHandheld(x, weight = 0.8)
    }

    // ------------------------------------------------------------------ building blocks

    /** A triangle-like tone: odd partials falling 12 dB per octave, as from a tiny sound chip. */
    private fun tri(seconds: Double, freq: (Double) -> Double): FloatArray =
        Synth.tone(seconds, freq) { ph -> sin(ph) - sin(3 * ph) / 9 + sin(5 * ph) / 25 }

    /** A band-limited 25% pulse wave from [n] harmonics, scaled to about +-1. */
    private fun pulse(ph: Double, n: Int): Double {
        var s = 0.0
        for (k in 1..n) s += sin(k * PI * 0.25) / k * sin(k * ph)
        return s * 0.9
    }

    /** One chip blip of [seconds]: an instant start, a body that sags about 12 dB, and a short release. */
    private fun blip(freq: Double, seconds: Double): FloatArray {
        val x = tri(seconds + 0.004, { freq })
        Synth.shape(x) { t -> Synth.gate(0.0015, seconds * 0.75, seconds + 0.004)(t) * Synth.db(-12.0 * t / seconds) }
        return x
    }

    /** Back-to-back stepped tones, each [freq] for its length, joined without gaps. */
    private fun steps(notes: List<Pair<Double, Double>>, amps: DoubleArray? = null): FloatArray {
        val total = notes.sumOf { it.second }
        val bounds = notes.runningFold(0.0) { a, n -> a + n.second }
        fun index(t: Double): Int = bounds.indexOfLast { it <= t }.coerceIn(0, notes.size - 1)
        val x = tri(total + 0.004) { t -> notes[index(t)].first }
        Synth.shape(x) { t -> (amps?.get(index(t)) ?: 1.0) * Synth.gate(0.0015, total - 0.004, total + 0.004)(t) }
        return x
    }

    /** Add [repeats] echoes, [delay] seconds apart, each [gainDb] quieter than the one before. */
    private fun echo(x: FloatArray, delay: Double, gainDb: Double, repeats: Int): FloatArray {
        val out = FloatArray(x.size + Synth.samples(delay * repeats))
        Synth.mix(out, x)
        var g = 1.0
        for (r in 1..repeats) {
            g *= Synth.db(gainDb)
            Synth.mix(out, x, delay * r, g.toFloat())
        }
        return out
    }

    /**
     * Output stage: a light low-rate hiss that rides on the sound, a 10-bit grain like the
     * low-resolution sound chip (dithered, so quiet tails stay smooth instead of buzzing), a
     * low-rate roll-off (nothing above about 6.5 kHz), and the game's shared finish.
     *
     * [grit] is the hiss's level relative to the sound, about -22 dB at the default. It was once
     * about -8 dB, which sounded crunchy and over-compressed: keep the grain a texture, not a layer.
     */
    private fun finishHandheld(x: FloatArray, weight: Double, grit: Double = GRIT): FloatArray {
        val p0 = Synth.peak(x).coerceAtLeast(1e-9f)
        val rng = Rng(x.size.toLong() * 31 + 7)
        val hiss = Synth.lowpass(Synth.noise(x.size / SR, rng), 5000.0, 0.5)
        var follow = 0.0
        val k = 1.0 - exp(-1.0 / (0.003 * SR))
        val noisy = FloatArray(x.size) { i ->
            follow += (kotlin.math.abs(x[i] / p0) - follow) * k
            (x[i] / p0 + grit * follow * hiss[i]).toFloat()
        }
        val dark = Synth.lowpass(Synth.lowpass(noisy, 6800.0, 0.6), 7200.0, 0.6)
        val p = Synth.peak(dark).coerceAtLeast(1e-9f)
        val steps = 511.0
        val grainy = FloatArray(dark.size) {
            val dither = (rng.unit() - rng.unit()) // triangular, +-1 step
            ((dark[it] / p * steps + dither).roundToInt() / steps).toFloat()
        }
        return Synth.finish(Synth.lowpass(grainy, 6500.0, 0.6), weight)
    }

    /** Mix parts, each first normalised to peak 1 and then scaled by its weight. */
    private fun mixOf(vararg parts: Pair<FloatArray, Double>): FloatArray {
        val out = FloatArray(parts.maxOf { it.first.size })
        for ((x, w) in parts) {
            val p = Synth.peak(x)
            if (p <= 0f) continue
            Synth.mix(out, x, gain = (w / p).toFloat())
        }
        return out
    }
}
