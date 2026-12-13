package com.oiuy.tetromino.sound

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin

/**
 * Arcade: the sound of late-80s and early-90s FM sound boards, made the way those boards made it.
 *
 * - A four-operator FM voice with the chip's routings ("algorithms"), operator feedback, per-operator
 *   envelopes, and the slightly detuned operator pairs that gave those machines their thick sound.
 * - Pitch and volume change in steps at 60 a second, the way a sound driver updated the chip once a
 *   video frame: arpeggios are frame-quick, bends and vibrato step rather than glide.
 * - Drums are low-rate 8-bit PCM, like the drum sample chips beside the FM chip.
 * - The output runs through a coarse DAC and the warm low-pass of the cabinet's amplifier, which
 *   is a big part of why these machines sounded full rather than shrill.
 *
 * Every phrase is original; nothing is copied from any game.
 */
internal object ArcadeVoices : Voices {
    private const val FRAME = 1.0 / 60.0

    override fun variants(id: SoundId): Int = when (id) {
        SoundId.MOVE -> 2
        SoundId.ROTATE -> 3
        SoundId.CLEAR_1, SoundId.CLEAR_2, SoundId.CLEAR_3, SoundId.CLEAR_4 -> 3
        else -> 1
    }

    override fun level(id: SoundId): Float = when (id) {
        SoundId.MOVE, SoundId.SOFT_DROP -> 0.7f
        SoundId.ROTATE -> 0.8f
        else -> 1f
    }

    // Keys for the three takes of each clear: C, F and G major, so a run of clears moves around.
    private val roots = intArrayOf(60, 65, 67)

    override fun render(id: SoundId, variant: Int): FloatArray {
        val rng = Rng(2000L * id.ordinal + 17L * variant + 11)
        return when (id) {
            SoundId.MOVE -> out(fm(PLUCK, stepped(if (variant == 0) 72 else 74), 0.05, gate = 0.03), 0.35, warm = 4200.0)
            SoundId.ROTATE -> {
                // A two-frame driver arpeggio: the note, then a fifth up.
                val base = intArrayOf(76, 79, 81)[variant]
                out(fm(PLUCK, arp(intArrayOf(base, base + 7), frames = 2), 0.09, gate = 0.06), 0.42, warm = 4500.0)
            }
            SoundId.SOFT_DROP -> out(fm(PLUCK, stepped(55), 0.045, gate = 0.025), 0.35, warm = 3200.0)
            SoundId.LOCK -> out(fm(BASS, bend(43, -2.0, frames = 4), 0.16, gate = 0.08), 0.55, warm = 3000.0)
            SoundId.HARD_DROP -> hardDrop(rng)
            SoundId.HOLD -> out(fm(PLUCK, arp(intArrayOf(67, 71, 74, 79), frames = 1), 0.14, gate = 0.08), 0.45, warm = 4500.0)
            SoundId.CLEAR_1 -> clear(rng, roots[variant], intArrayOf(0, 4, 7), hold = 0.16, size = 1)
            SoundId.CLEAR_2 -> clear(rng, roots[variant], intArrayOf(0, 4, 7, 12), hold = 0.2, size = 2)
            SoundId.CLEAR_3 -> clear(rng, roots[variant], intArrayOf(0, 4, 7, 12, 16, 19), hold = 0.26, size = 3)
            SoundId.CLEAR_4 -> clear(rng, roots[variant] - 12, intArrayOf(0, 4, 7, 12, 16, 19, 24, 28, 31), hold = 0.45, size = 4)
            SoundId.TSPIN -> tSpin()
            SoundId.COMBO -> out(echo(fm(BELL, arp(intArrayOf(84, 91), frames = 3), 0.5, gate = 0.12), 0.1, 0.3), 0.5, warm = 5000.0)
            SoundId.LEVEL_UP -> levelUp(rng)
            SoundId.GAME_OVER -> gameOver(rng)
        }
    }

    // ------------------------------------------------------------------ the FM voice

    /** One operator: frequency multiple, fixed offset in Hz, output level, and its envelope. */
    private data class Op(
        val ratio: Double,
        val level: Double,
        val attack: Double = 0.0005,
        /** Seconds to fall from full to [sustain]. */
        val decay: Double = 0.1,
        val sustain: Double = 0.5,
        /** After reaching sustain, seconds to fall a further 60 dB. */
        val fade: Double = 2.0,
        /** After the key is released, seconds to fall 60 dB. */
        val release: Double = 0.08,
        val detune: Double = 0.0,
    )

    /**
     * A voice: four operators and how they connect. Algorithms follow the chip's numbering:
     * 0 = 1→2→3→4 in series; 4 = two pairs (1→2) + (3→4); 5 = 1 modulates 2, 3 and 4;
     * 7 = all four heard. Operator 1 feeds back into itself by [feedback].
     */
    private class Patch(val algorithm: Int, val ops: List<Op>, val feedback: Double)

    /** A bright, short pluck: the workhorse of interface sounds. */
    private val PLUCK = Patch(
        4,
        listOf(
            Op(ratio = 3.0, level = 1.6, decay = 0.02, sustain = 0.15, fade = 0.2),
            Op(ratio = 1.0, level = 1.0, decay = 0.05, sustain = 0.4, fade = 0.3),
            Op(ratio = 1.0, level = 1.1, decay = 0.04, sustain = 0.3, fade = 0.3),
            Op(ratio = 1.0, level = 0.6, decay = 0.06, sustain = 0.4, fade = 0.3, detune = 1.8),
        ),
        feedback = 0.4,
    )

    /** A slap bass: a hard, fast-closing modulator with feedback over a round low carrier. */
    private val BASS = Patch(
        4,
        listOf(
            Op(ratio = 1.0, level = 2.6, decay = 0.035, sustain = 0.12, fade = 0.4),
            Op(ratio = 1.0, level = 1.0, decay = 0.2, sustain = 0.6, fade = 0.8),
            Op(ratio = 1.0, level = 0.9, decay = 0.08, sustain = 0.3, fade = 0.6),
            Op(ratio = 0.5, level = 0.7, decay = 0.25, sustain = 0.6, fade = 0.8, detune = 0.7),
        ),
        feedback = 0.7,
    )

    /** FM brass: the modulator opens a little after the note starts, so it "blares" softly in. */
    private val BRASS = Patch(
        4,
        listOf(
            Op(ratio = 1.0, level = 1.7, attack = 0.02, decay = 0.2, sustain = 0.6, fade = 2.0),
            Op(ratio = 1.0, level = 1.0, attack = 0.008, decay = 0.3, sustain = 0.85, fade = 3.0, release = 0.12),
            Op(ratio = 1.0, level = 1.4, attack = 0.025, decay = 0.25, sustain = 0.5, fade = 2.0),
            Op(ratio = 1.0, level = 0.8, attack = 0.01, decay = 0.3, sustain = 0.85, fade = 3.0, release = 0.12, detune = 2.2),
        ),
        feedback = 0.55,
    )

    /** A glassy FM bell with a hint of metal. */
    private val BELL = Patch(
        4,
        listOf(
            Op(ratio = 3.5, level = 1.8, decay = 0.15, sustain = 0.15, fade = 0.8),
            Op(ratio = 1.0, level = 1.0, decay = 0.4, sustain = 0.4, fade = 1.2, release = 0.25),
            Op(ratio = 7.0, level = 0.7, decay = 0.08, sustain = 0.1, fade = 0.5),
            Op(ratio = 2.0, level = 0.35, decay = 0.3, sustain = 0.3, fade = 0.9, release = 0.2, detune = 1.2),
        ),
        feedback = 0.0,
    )

    /** A lead for jingles, between brass and organ: one modulator over three carriers. */
    private val LEAD = Patch(
        5,
        listOf(
            Op(ratio = 1.0, level = 1.3, attack = 0.004, decay = 0.12, sustain = 0.45, fade = 1.5),
            Op(ratio = 1.0, level = 1.0, decay = 0.25, sustain = 0.8, fade = 2.0, release = 0.1),
            Op(ratio = 2.0, level = 0.35, decay = 0.15, sustain = 0.5, fade = 1.5, release = 0.08),
            Op(ratio = 1.0, level = 0.7, decay = 0.25, sustain = 0.8, fade = 2.0, release = 0.1, detune = 2.6),
        ),
        feedback = 0.5,
    )

    private fun envelope(op: Op, t: Double, gate: Double): Double {
        var e = when {
            t < op.attack -> {
                val u = t / op.attack
                1.0 - (1.0 - u).pow(3.0)
            }
            t < op.attack + op.decay -> exp(ln(op.sustain.coerceAtLeast(1e-4)) * (t - op.attack) / op.decay)
            else -> op.sustain * exp(-6.9 * (t - op.attack - op.decay) / op.fade)
        }
        if (t > gate) e *= exp(-6.9 * (t - gate) / op.release)
        return e
    }

    /**
     * Play [patch] for [seconds], key held for [gate] seconds, at the pitch [freq] gives for each
     * moment (already stepped by the caller where a driver would step it).
     */
    private fun fm(patch: Patch, freq: (Double) -> Double, seconds: Double, gate: Double): FloatArray {
        val out = Synth.silence(seconds)
        val ph = DoubleArray(4)
        val o = DoubleArray(4)
        val e = DoubleArray(4)
        var fb1 = 0.0
        var fb2 = 0.0
        val twoPi = 2.0 * PI
        for (i in out.indices) {
            val t = i.toDouble() / Synth.SR
            val f = freq(t)
            for (k in 0 until 4) e[k] = envelope(patch.ops[k], t, gate) * patch.ops[k].level
            o[0] = sin(ph[0] + patch.feedback * (fb1 + fb2) * 0.5) * e[0]
            fb2 = fb1; fb1 = o[0]
            val sample = when (patch.algorithm) {
                0 -> {
                    o[1] = sin(ph[1] + o[0]) * e[1]
                    o[2] = sin(ph[2] + o[1]) * e[2]
                    o[3] = sin(ph[3] + o[2]) * e[3]
                    o[3]
                }
                5 -> {
                    o[1] = sin(ph[1] + o[0]) * e[1]
                    o[2] = sin(ph[2] + o[0]) * e[2]
                    o[3] = sin(ph[3] + o[0]) * e[3]
                    o[1] + o[2] + o[3]
                }
                7 -> {
                    o[1] = sin(ph[1]) * e[1]
                    o[2] = sin(ph[2]) * e[2]
                    o[3] = sin(ph[3]) * e[3]
                    o[0] + o[1] + o[2] + o[3]
                }
                else -> { // 4
                    o[1] = sin(ph[1] + o[0]) * e[1]
                    o[2] = sin(ph[2]) * e[2]
                    o[3] = sin(ph[3] + o[2]) * e[3]
                    o[1] + o[3]
                }
            }
            out[i] = sample.toFloat()
            for (k in 0 until 4) {
                val op = patch.ops[k]
                ph[k] += twoPi * (f * op.ratio + op.detune) / Synth.SR
                if (ph[k] > twoPi) ph[k] -= twoPi
            }
        }
        return out
    }

    // ------------------------------------------------------------------ the sound driver

    private fun frameOf(t: Double): Int = floor(t / FRAME).toInt()

    private fun stepped(note: Int): (Double) -> Double {
        val f = Synth.midi(note.toDouble())
        return { f }
    }

    /** Notes changing every [frames] video frames, then holding the last. */
    private fun arp(notes: IntArray, frames: Int): (Double) -> Double = { t ->
        val k = (frameOf(t) / frames).coerceAtMost(notes.lastIndex)
        Synth.midi(notes[k].toDouble())
    }

    /** A note bent by [semitones] over [frames] frames, a step per frame. */
    private fun bend(note: Int, semitones: Double, frames: Int): (Double) -> Double = { t ->
        val k = frameOf(t).coerceAtMost(frames)
        Synth.midi(note + semitones * k / frames)
    }

    /** Vibrato the way a driver did it: a few cents up and down, changed once a frame, after a delay. */
    private fun vibrato(note: Int, cents: Double, delayFrames: Int): (Double) -> Double = { t ->
        val k = frameOf(t)
        val wobble = if (k < delayFrames) 0.0 else sin((k - delayFrames) * 2.0 * PI / 9.0) * cents / 100.0
        Synth.midi(note + wobble)
    }

    /** Drivers faked echo by playing a note again, quieter, a few frames later. */
    private fun echo(x: FloatArray, delay: Double, gain: Double, repeats: Int = 1): FloatArray {
        val d = Synth.samples(delay)
        val out = FloatArray(x.size + d * repeats)
        var g = 1.0
        for (r in 0..repeats) {
            for (i in x.indices) out[i + r * d] += (x[i] * g).toFloat()
            g *= gain
        }
        return out
    }

    // ------------------------------------------------------------------ PCM drums

    /**
     * A drum as the PCM chips played it: made, then resampled to [rate] Hz (held between samples)
     * and cut to 8 bits, so it has that dusty, punchy edge.
     */
    private fun pcm(x: FloatArray, rate: Double): FloatArray {
        val p = Synth.peak(x).coerceAtLeast(1e-6f)
        val step = Synth.SR / rate
        var next = 0.0
        var held = 0f
        val out = FloatArray(x.size)
        for (i in x.indices) {
            if (i >= next) {
                held = round(x[i] / p * 127f) / 127f
                next += step
            }
            out[i] = held
        }
        return Synth.lowpass(out, rate * 0.45)
    }

    private fun kick(rng: Rng, from: Double, to: Double, seconds: Double): FloatArray {
        val body = Synth.shape(Synth.tone(seconds, Synth.glide(from, to, 0.03)), Synth.hit(0.001, seconds))
        val beater = Synth.shape(Synth.lowpass(Synth.noise(0.01, rng), 2500.0), Synth.hit(0.0005, 0.008))
        Synth.mix(body, beater, gain = 0.3f)
        return body
    }

    private fun cymbal(rng: Rng, seconds: Double): FloatArray =
        Synth.shape(Synth.highpass(Synth.noise(seconds, rng), 3500.0), Synth.hit(0.002, seconds))

    // ------------------------------------------------------------------ phrases

    /** Hard drop: a soft, short PCM tom with a little bass note under it. No crash, no hiss. */
    private fun hardDrop(rng: Rng): FloatArray {
        val tom = pcm(kick(rng, 190.0, 82.0, 0.2), 11_025.0)
        val bass = fm(BASS, bend(36, -1.0, frames = 3), 0.2, gate = 0.08)
        val outBuf = Synth.sequence(0.0 to tom, 0.0 to bass.also { scale(it, 0.45 * peakRatio(tom, it)) })
        return out(outBuf, 0.6, warm = 2600.0)
    }

    /** A clear: a frame-quick arpeggio up the chord, landing on a held note or chord stab. */
    private fun clear(rng: Rng, root: Int, steps: IntArray, hold: Double, size: Int): FloatArray {
        val runFrames = if (size >= 4) 1 else 2
        val runTime = steps.size * runFrames * FRAME
        val notes = IntArray(steps.size) { root + 12 + steps[it] }
        val run = fm(LEAD, arp(notes, runFrames), runTime + hold + 0.15, gate = runTime + hold)
        val parts = ArrayList<Pair<Double, FloatArray>>()
        parts += 0.0 to run
        if (size >= 3) {
            // A brass chord under the last note.
            val top = notes.last()
            for ((k, n) in intArrayOf(top - 12, top - 8, top - 5).withIndex()) {
                val v = fm(BRASS, vibrato(n, 12.0, 8), hold + 0.25, gate = hold)
                parts += runTime to v.also { scale(it, 0.4 - 0.05 * k) }
            }
            val bassNote = fm(BASS, stepped(root - 12), hold + 0.2, gate = hold)
            parts += runTime to bassNote.also { scale(it, 0.5) }
        }
        if (size >= 4) {
            parts += runTime to pcm(cymbal(rng, 0.6), 16_000.0).also { scale(it, 0.12) }
            parts += runTime to pcm(kick(rng, 160.0, 70.0, 0.25), 11_025.0).also { scale(it, 0.5) }
        }
        val mixd = Synth.sequence(*parts.toTypedArray())
        return out(echo(mixd, 0.1, 0.22), 0.48 + 0.03 * size, warm = 4800.0)
    }

    /** T-spin: a stepped upward sweep with feedback buzz, answered by a bell. */
    private fun tSpin(): FloatArray {
        val sweep = fm(
            Patch(4, listOf(Op(1.0, 2.0, sustain = 0.8), Op(1.0, 1.0, sustain = 0.9), Op(2.0, 0.6, sustain = 0.6), Op(1.0, 0.5, sustain = 0.8, detune = 3.0)), 0.9),
            { t -> Synth.midi(62.0 + 2.0 * frameOf(t).coerceAtMost(10)) },
            0.22,
            gate = 0.18,
        )
        val bell = fm(BELL, stepped(86), 0.6, gate = 0.1)
        return out(echo(Synth.sequence(0.0 to sweep.also { scale(it, 0.6) }, 0.18 to bell), 0.1, 0.25), 0.6, warm = 5000.0)
    }

    /** Level up: a short original brass fanfare over a bass and drum. */
    private fun levelUp(rng: Rng): FloatArray {
        val f = 4 * FRAME
        val line = intArrayOf(67, 72, 76, 79)
        val parts = ArrayList<Pair<Double, FloatArray>>()
        line.forEachIndexed { i, n -> parts += i * f to fm(BRASS, stepped(n), f + 0.06, gate = f * 0.8) }
        val end = line.size * f
        for ((k, n) in intArrayOf(72, 76, 79, 84).withIndex()) {
            parts += end to fm(BRASS, vibrato(n, 14.0, 10), 0.75, gate = 0.5).also { scale(it, 0.45 - 0.05 * k) }
        }
        parts += end to fm(BASS, stepped(48), 0.6, gate = 0.4).also { scale(it, 0.5) }
        parts += end to pcm(kick(rng, 170.0, 65.0, 0.25), 11_025.0).also { scale(it, 0.5) }
        parts += end to pcm(cymbal(rng, 0.7), 16_000.0).also { scale(it, 0.1) }
        return out(echo(Synth.sequence(*parts.toTypedArray()), 0.1, 0.2), 0.62, warm = 4800.0)
    }

    /** Game over: a falling minor line ending on a long note that sags, stepped, at the end. */
    private fun gameOver(rng: Rng): FloatArray {
        val f = 9 * FRAME
        val line = intArrayOf(72, 70, 67, 63)
        val parts = ArrayList<Pair<Double, FloatArray>>()
        line.forEachIndexed { i, n ->
            val last = i == line.lastIndex
            val pitch: (Double) -> Double = if (last) {
                { t -> Synth.midi(n - (frameOf(t) - 30).coerceIn(0, 24) * (1.0 / 12.0)) }
            } else {
                stepped(n)
            }
            parts += i * f to fm(BRASS, pitch, if (last) 1.1 else f + 0.1, gate = if (last) 0.8 else f * 0.85)
            parts += i * f to fm(BASS, stepped(n - 24), f + 0.1, gate = f * 0.7).also { scale(it, 0.4) }
        }
        parts += line.lastIndex * f to pcm(kick(rng, 140.0, 55.0, 0.35), 11_025.0).also { scale(it, 0.45) }
        return out(echo(Synth.sequence(*parts.toTypedArray()), 0.12, 0.2), 0.6, warm = 4200.0)
    }

    // ------------------------------------------------------------------ the output stage

    /**
     * The board's output: a 9-bit DAC (a little grit on quiet tails), then the amplifier's warm
     * low-pass at [warm] Hz, then finished to [peak].
     */
    private fun out(x: FloatArray, peak: Double, warm: Double): FloatArray {
        val p = Synth.peak(x).coerceAtLeast(1e-6f)
        val dac = FloatArray(x.size) { round(x[it] / p * 255f) / 255f }
        val warmed = Synth.lowpass(Synth.lowpass(dac, warm, 0.6), warm * 1.6, 0.6)
        return Synth.finish(warmed, peak)
    }

    private fun peakRatio(a: FloatArray, b: FloatArray): Double {
        val pb = Synth.peak(b)
        return if (pb < 1e-9f) 0.0 else (Synth.peak(a) / pb).toDouble()
    }

    private fun scale(x: FloatArray, g: Double) {
        for (i in x.indices) x[i] *= g.toFloat()
    }
}
