package com.oiuy.tetromino.sound

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Handheld: the sound of a mid-2000s pocket console puzzle game. Its effects are tiny chip-style
 * tones: square and narrow-pulse waves that step through a few pitches in a few hundredths of a
 * second, quick glides, a buzzing low rumble, and a sequencer echo that repeats each effect once
 * or twice, quieter, about a fifth of a second later.
 *
 * All of it is synthesised here from band-limited pulse waves (summed from harmonics, so nothing
 * aliases) and a little noise:
 * - interface sounds (move, rotate, lock) are short stepped square tones;
 * - hold is one long square note whose pulse width keeps flipping between narrow and wide;
 * - drops are pitch trills (falling for soft drop, a rising buzzy climb for a hard drop);
 * - clears, T-spins and combos are quick original blip runs with echoes;
 * - level-up is a swelling low buzz and game over a crumble of random low tones.
 * Each sound gets its own roll-off, set to how bright that effect is, and nothing else is added:
 * no hiss, no bit crushing.
 *
 * Every sound and phrase is original; nothing is sampled or copied from any game.
 */
internal object HandheldVoices : Voices {
    private const val SR = Synth.SR.toDouble()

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

    // Roots (MIDI) for the three takes of each clear: F-sharp6, G-sharp6 and B6, so runs of clears move around.
    private val roots = intArrayOf(90, 92, 95)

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
            SoundId.CLEAR_3 -> run(roots[variant], intArrayOf(0, 4, 7, 9, 12, 14), -9, weight = 0.85)
            SoundId.CLEAR_4 -> tetris(roots[variant])
            SoundId.TSPIN -> run(84, intArrayOf(0, 5, 7, 10, 7, 12), -7, weight = 0.85)
            SoundId.COMBO -> combo()
            SoundId.LEVEL_UP -> levelUp()
            SoundId.GAME_OVER -> gameOver(rng)
        }
    }

    // ------------------------------------------------------------------ interface sounds

    /** Move: a tiny square blip that steps up a few semitones and is cut off. */
    private fun move(): FloatArray {
        val x = steps(listOf(1360.0 to 0.008, 1470.0 to 0.004, 1560.0 to 0.004, 1750.0 to 0.006, 1783.0 to 0.008))
        return finishHandheld(echo(x, ECHO, -12.0, 1), weight = 0.55, rolloff = MOVE_ROLLOFF)
    }

    /** Rotate: a quick climb through four octave steps of a square wave. */
    private fun rotate(): FloatArray {
        val x = steps(
            listOf(441.0 to 0.016, 883.0 to 0.016, 1766.0 to 0.015, 3590.0 to 0.016),
            amps = doubleArrayOf(1.0, 1.0, 0.95, 0.9),
        )
        return finishHandheld(echo(x, 0.19, -11.0, 1), weight = 0.6, rolloff = ROTATE_ROLLOFF)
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
        return finishHandheld(steps(notes, amps), weight = 0.5, rolloff = SOFT_DROP_ROLLOFF)
    }

    /** Lock: two quick upward triangle chirps, back to back, then their echo. */
    private fun lock(): FloatArray {
        val chirp = listOf(460.0 to 0.009, 650.0 to 0.009, 1010.0 to 0.009, 1370.0 to 0.009, 1800.0 to 0.007, 2375.0 to 0.012)
        val x = steps(chirp + chirp, triangle = true)
        return finishHandheld(echo(x, 12 * TICK, -11.0, 1), weight = 0.7, rolloff = LOCK_ROLLOFF)
    }

    /**
     * Hard drop: a low thud, then a trill that climbs from the bass in four short bursts with
     * silent gaps between them, with a little noise in it.
     */
    private fun hardDrop(rng: Rng): FloatArray {
        val len = 0.21
        val bursts = listOf(0.0 to 0.035, 0.04 to 0.077, 0.083 to 0.127, 0.133 to 0.163, 0.17 to 0.21)
        val climb = Synth.expRamp(148.0, 2230.0, 0.17)
        val f = { t: Double -> if (t < 0.0375) 140.0 else climb(t - 0.04) }
        // After the thud, alternate between the line and a note about a third above it every 10 ms.
        val trill = { t: Double -> f(t) * (if (t > 0.0375 && ((t / 0.01).toInt() and 1) == 1) 1.25 else 1.0) }
        val buzz = osc(len, trill, { t -> if (t < 0.0375) 0.25 else 0.4375 })
        val hiss = Synth.svf(Synth.noise(len, rng), Synth.FilterMode.BAND, 1.2) { t -> f(t) * 1.5 }
        val x = mixOf(buzz to 1.0, hiss to HARD_DROP_NOISE)
        Synth.shape(x) { t ->
            val b = bursts.firstOrNull { t >= it.first && t < it.second } ?: return@shape 0.0
            minOf(1.0, (t - b.first) / 0.001, (b.second - t) / 0.001)
        }
        return finishHandheld(echo(x, 0.21, -12.0, 1), weight = 0.85, rolloff = HARD_DROP_ROLLOFF)
    }

    /**
     * Hold: one long square note, ringing out, whose pulse width cycles every 60 ms between a
     * bright narrow pulse and a plain square.
     */
    private fun hold(): FloatArray {
        val len = 0.44
        val duty = { t: Double ->
            val p = t % 0.06
            when {
                p < 0.012 -> 0.125
                p < 0.036 -> 0.5
                else -> 0.3 - 0.175 * (p - 0.036) / 0.024
            }
        }
        val x = osc(len, { 1090.0 }, duty)
        Synth.shape(x, Synth.hit(0.001, 1.0))
        Synth.fadeOut(x, 0.012)
        return finishHandheld(x, weight = 0.65, rolloff = HOLD_ROLLOFF)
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
        return finishHandheld(echo(x, 12 * TICK, -7.0, 2), weight = weight, rolloff = CLEAR_ROLLOFF)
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
        return finishHandheld(echo(x, 12 * TICK, -7.0, 2), weight = 0.9, rolloff = CLEAR_ROLLOFF)
    }

    /** Combo: three quick rising pickup blips into a high note that rings out on a slightly narrow pulse. */
    private fun combo(): FloatArray {
        val x = Synth.silence(0.66)
        Synth.mix(x, blip(1568.0, 0.03, duty = 0.25), 0.0)
        Synth.mix(x, blip(1976.0, 0.03, duty = 0.25), 0.034)
        Synth.mix(x, blip(2349.0, 0.03, duty = 0.3125), 0.068)
        val len = 0.52
        val ring = osc(len, { 3520.0 }, { 0.4375 })
        Synth.shape(ring) { t -> (1.0 + 0.1 * sin(2 * PI * 28.0 * t)) * Synth.hit(0.001, 1.1)(t) }
        Synth.fadeOut(ring, 0.05)
        Synth.mix(x, ring, 0.105)
        return finishHandheld(x, weight = 0.7, rolloff = COMBO_ROLLOFF)
    }

    /** Level up: a low buzzing rumble with a slow wobble that swells, holds and drops away. */
    private fun levelUp(): FloatArray {
        val len = 1.1
        val f = { t: Double -> 90.0 * (1.0 + 0.05 * sin(2 * PI * t / 0.3)) }
        val buzz = osc(len, f, { 0.25 })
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
        return finishHandheld(buzz, weight = 0.85, rolloff = LEVEL_UP_ROLLOFF)
    }

    /** Game over: a crumble of random low square tones, in two layers, that sinks away. */
    private fun gameOver(rng: Rng): FloatArray {
        val len = 0.75
        fun layer(hop: Double, lo: Double, hi: Double): FloatArray {
            val freqs = DoubleArray((len / hop).toInt() + 2) { i ->
                val drift = 1.0 - 0.4 * i * hop / len
                val f = rng.range(lo, hi) * drift
                if (rng.unit() < 0.15) f * 2.2 else f
            }
            return osc(len, { t -> freqs[(t / hop).toInt()] }, { 0.5 })
        }
        val x = mixOf(layer(0.03, 80.0, 480.0) to 1.0, layer(0.021, 200.0, 1500.0) to 0.8, layer(0.027, 600.0, 4000.0) to 0.6)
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
        return finishHandheld(x, weight = 0.8, rolloff = GAME_OVER_ROLLOFF)
    }

    // ------------------------------------------------------------------ building blocks

    /**
     * A band-limited pulse (or, with [triangle], triangle) wave, [seconds] long, with frequency [freq] and pulse width [duty]
     * (0.5 is a square) as functions of time. Built from harmonics up to about 12 kHz (with a
     * Lanczos taper against ringing), so it cannot alias. Peaks near +-1 for a square.
     */
    private fun osc(
        seconds: Double,
        freq: (Double) -> Double,
        duty: (Double) -> Double = { 0.5 },
        triangle: Boolean = false,
    ): FloatArray {
        val out = Synth.silence(seconds)
        var ph = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / SR
            val f = freq(t)
            val d = duty(t).coerceIn(0.05, 0.5)
            if (triangle) {
                var tr = 0.0
                var k = 1
                var sign = 1.0
                while (k * f < OSC_LIMIT && k <= 15) {
                    tr += sign * sin(k * ph) / (k * k)
                    sign = -sign
                    k += 2
                }
                out[i] = (tr * 8.0 / (PI * PI)).toFloat()
                ph += 2 * PI * f / SR
                if (ph > 2 * PI) ph -= 2 * PI
                continue
            }
            val n = minOf(80, (OSC_LIMIT / f).toInt()).coerceAtLeast(1)
            val c1 = 2.0 * cos(ph - PI * d)
            var ck = cos(ph - PI * d) // cos(k * theta) by recurrence
            var ckm1 = 1.0
            var s = 0.0
            for (k in 1..n) {
                val taper = if (k == n) 0.0 else sinc(k.toDouble() / (n + 1))
                s += taper * sin(k * PI * d) / k * ck
                val next = c1 * ck - ckm1
                ckm1 = ck
                ck = next
            }
            out[i] = (s * 4.0 / PI).toFloat()
            ph += 2 * PI * f / SR
            if (ph > 2 * PI) ph -= 2 * PI
        }
        return out
    }

    private fun sinc(x: Double): Double = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)

    /** One chip blip of [seconds]: a triangle (or a pulse of width [duty]) with a hard-edged, click-free gate. */
    private fun blip(freq: Double, seconds: Double, duty: Double = 0.5, triangle: Boolean = duty == 0.5): FloatArray {
        val x = osc(seconds + 0.002, { freq }, { duty }, triangle)
        Synth.shape(x) { t -> Synth.gate(0.001, seconds, seconds + 0.002)(t) * Synth.db(-3.0 * t / seconds) }
        return x
    }

    /** Back-to-back stepped square (or triangle) tones, each [freq] for its length, joined without gaps. */
    private fun steps(notes: List<Pair<Double, Double>>, amps: DoubleArray? = null, triangle: Boolean = false): FloatArray {
        val total = notes.sumOf { it.second }
        val bounds = notes.runningFold(0.0) { a, n -> a + n.second }
        fun index(t: Double): Int = bounds.indexOfLast { it <= t }.coerceIn(0, notes.size - 1)
        val x = osc(total + 0.002, { t -> notes[index(t)].first }, triangle = triangle)
        Synth.shape(x) { t -> (amps?.get(index(t)) ?: 1.0) * Synth.gate(0.001, total, total + 0.002)(t) }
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
     * Output stage: a roll-off of [rolloff] Hz (two 2nd-order low-passes, 24 dB per octave) set to
     * how bright each effect should be, then the game's shared finish. Nothing is added to the
     * sound here: no hiss, no bit crushing.
     */
    private fun finishHandheld(x: FloatArray, weight: Double, rolloff: Double): FloatArray =
        Synth.finish(Synth.lowpass(Synth.lowpass(x, rolloff, 0.707), rolloff, 0.707), weight)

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

    /** Highest harmonic the pulse oscillator builds, in Hz. */
    private const val OSC_LIMIT = 12_000.0

    // Roll-off per sound (Hz), set so each effect is as bright as the style needs.
    private const val MOVE_ROLLOFF = 10000.0
    private const val ROTATE_ROLLOFF = 10000.0
    private const val SOFT_DROP_ROLLOFF = 9000.0
    private const val LOCK_ROLLOFF = 9000.0
    private const val HARD_DROP_ROLLOFF = 7500.0
    private const val HOLD_ROLLOFF = 9000.0
    private const val CLEAR_ROLLOFF = 10000.0
    private const val COMBO_ROLLOFF = 9000.0
    private const val LEVEL_UP_ROLLOFF = 4500.0
    private const val GAME_OVER_ROLLOFF = 9000.0
    private const val HARD_DROP_NOISE = 0.3
}
