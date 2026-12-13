package com.oiuy.tetromino.sound

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

/**
 * Arcade: the sound of a late-90s Japanese arcade puzzle cabinet, the era of 32-voice PCM-and-FM
 * sound chips with a built-in effects DSP.
 *
 * - Every instrument is made, then stored the way those boards stored samples: at 22.05 kHz with
 *   a reduced bit depth, and played back with linear interpolation. That gives the bright,
 *   slightly crunchy "sampled" edge of the era.
 * - Tones are band-limited pulse and saw waves (the samples such boards looped) and two-operator
 *   FM chimes (the chip could also modulate one slot with another).
 * - A short room from the effects DSP glues each sound together.
 * - Moves and rotations are crisp clicks, locks and hard drops a solid thunk, clears a sparkly run
 *   that grows with the clear, and a Tetris a big orchestra-hit stinger.
 *
 * Every sound and phrase is original; nothing is sampled or copied from any game.
 */
internal object ArcadeVoices : Voices {
    private const val SR = Synth.SR.toDouble()
    private const val PCM_RATE = 22_050.0

    override fun variants(id: SoundId): Int = when (id) {
        SoundId.MOVE -> 2
        SoundId.ROTATE -> 3
        SoundId.CLEAR_1, SoundId.CLEAR_2, SoundId.CLEAR_3, SoundId.CLEAR_4 -> 3
        else -> 1
    }

    override fun level(id: SoundId): Float = when (id) {
        SoundId.MOVE, SoundId.SOFT_DROP -> 0.8f
        SoundId.ROTATE -> 0.85f
        else -> 1f
    }

    // Keys for the three takes of each clear: C, D and F major, so a run of clears moves around.
    private val roots = intArrayOf(72, 74, 77)

    /** Major-pentatonic steps for the sparkle runs. */
    private val pent = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24, 26, 28, 31, 33, 36)

    override fun render(id: SoundId, variant: Int): FloatArray {
        val rng = Rng(3000L * id.ordinal + 31L * variant + 5)
        return when (id) {
            SoundId.MOVE -> move(rng, variant)
            SoundId.ROTATE -> rotate(rng, variant)
            SoundId.SOFT_DROP -> softDrop(rng)
            SoundId.LOCK -> lock(rng)
            SoundId.HARD_DROP -> hardDrop(rng)
            SoundId.HOLD -> hold(rng)
            SoundId.CLEAR_1 -> clear(rng, roots[variant], 1)
            SoundId.CLEAR_2 -> clear(rng, roots[variant], 2)
            SoundId.CLEAR_3 -> clear(rng, roots[variant], 3)
            SoundId.CLEAR_4 -> tetris(rng, roots[variant] - 12)
            SoundId.TSPIN -> tSpin(rng)
            SoundId.COMBO -> combo()
            SoundId.LEVEL_UP -> levelUp(rng)
            SoundId.GAME_OVER -> gameOver(rng)
        }
    }

    // ------------------------------------------------------------------ interface sounds

    /** Move: a short, crisp pulse click with a bright tick on top. */
    private fun move(rng: Rng, variant: Int): FloatArray {
        val f = Synth.midi(if (variant == 0) 91.0 else 92.0)
        val blip = env(osc(0.03, { f }, PULSE25), 0.0004, 0.022)
        val tick = env(Synth.bandpass(Synth.noise(0.015, rng), 4800.0, 1.4), 0.0002, 0.008)
        val x = mixOf(blip to 0.7, tick to 0.6)
        return Synth.finish(pcm(drive(x, 2.5), bits = 10), 0.62)
    }

    /** Rotate: a quick downward "chik", pitched a little differently each take. */
    private fun rotate(rng: Rng, variant: Int): FloatArray {
        val base = intArrayOf(88, 89, 91)[variant]
        val hi = Synth.midi(base + 7.0)
        val lo = Synth.midi(base.toDouble())
        val blip = env(osc(0.05, Synth.glide(hi, lo, 0.008), PULSE25), 0.0004, 0.04)
        val tick = env(Synth.bandpass(Synth.noise(0.012, rng), 6000.0, 1.2), 0.0002, 0.006)
        val x = mixOf(blip to 0.75, tick to 0.45)
        return Synth.finish(pcm(drive(x, 2.5), bits = 10), 0.66)
    }

    /** Soft drop: a tiny dry tick, so a held soft drop is a light patter. */
    private fun softDrop(rng: Rng): FloatArray {
        val tick = env(Synth.bandpass(Synth.noise(0.02, rng), 2600.0, 1.6), 0.0003, 0.012)
        val blip = env(osc(0.02, { Synth.midi(81.0) }, SQUARE), 0.0004, 0.012)
        return Synth.finish(pcm(drive(mixOf(tick to 0.7, blip to 0.35), 2.5), bits = 10), 0.42)
    }

    /** Lock: a solid, short wooden thunk, a tom-like body with a block knock on top. */
    private fun lock(rng: Rng): FloatArray {
        val body = env(Synth.tone(0.12, Synth.glide(460.0, 230.0, 0.016)), 0.0006, 0.08)
        val knock = Synth.resonate(
            Synth.pulse(0.0005),
            listOf(Synth.Mode(640.0, 0.06, 1.0), Synth.Mode(1180.0, 0.035, 0.55), Synth.Mode(1930.0, 0.02, 0.3)),
            0.1,
        )
        val click = env(Synth.bandpass(Synth.noise(0.01, rng), 3200.0, 1.0), 0.0002, 0.005)
        val x = mixOf(body to 1.0, knock to 0.9, click to 0.35)
        return Synth.finish(room(pcm(drive(x, 2.0), bits = 12), 0.12, wet = 0.08), 0.72)
    }

    /** Hard drop: a punchy "dosh", tom and a snare-like crunch through the 8-bit drum sample path. */
    private fun hardDrop(rng: Rng): FloatArray {
        val body = env(Synth.tone(0.22, Synth.glide(560.0, 200.0, 0.022)), 0.0004, 0.15)
        // A boxy mid "knock" so the thunk carries on small speakers, which barely play the body.
        val knock = Synth.resonate(
            Synth.pulse(0.0007),
            listOf(Synth.Mode(520.0, 0.07, 1.0), Synth.Mode(890.0, 0.05, 0.6), Synth.Mode(1460.0, 0.03, 0.35)),
            0.12,
        )
        val snap = env(Synth.bandpass(Synth.noise(0.12, rng), 1900.0, 0.9), 0.0004, 0.06)
        val click = env(Synth.highpass(Synth.noise(0.008, rng), 5000.0), 0.0001, 0.004)
        val x = mixOf(body to 1.0, knock to 0.7, snap to 0.6, click to 0.3)
        return Synth.finish(room(pcm(drive(x, 2.2), bits = 8), 0.25, wet = 0.12), 0.9)
    }

    /** Hold: a rising FM "shwip" with an airy swish. */
    private fun hold(rng: Rng): FloatArray {
        val sweep = env(
            Synth.fm(0.13, Synth.expRamp(760.0, 1900.0, 0.1), ratio = 2.0, index = { t -> 1.8 - 6.0 * t }),
            0.002, 0.11,
        )
        val swish = Synth.shape(
            Synth.svf(Synth.noise(0.13, rng), Synth.FilterMode.BAND, 2.0, Synth.expRamp(1500.0, 7000.0, 0.12)),
            Synth.swell(0.06, 0.13),
        )
        return Synth.finish(room(pcm(mixOf(sweep to 0.8, swish to 0.35), bits = 12), 0.2, wet = 0.12), 0.6)
    }

    // ------------------------------------------------------------------ clears

    /**
     * A clear: a quick sparkly run of FM chimes up the pentatonic scale, landing on a ringing
     * chime with a shimmer. Bigger clears run further, ring longer and add a brass stab and drum.
     */
    private fun clear(rng: Rng, root: Int, size: Int): FloatArray {
        val count = 2 + size
        val step = 0.042
        val parts = ArrayList<Pair<Double, FloatArray>>()
        for (i in 0 until count) {
            val n = root + pent[i * 2]
            parts += i * step to chime(n.toDouble(), 0.3).also { scale(it, 0.55 + 0.3 * i / count) }
        }
        val land = count * step
        val ring = 0.5 + 0.18 * size
        val top = root + 12 + if (size >= 2) 4 else 0
        parts += land to chime(top.toDouble(), ring)
        parts += land to chime(top + 7.0, ring * 0.8).also { scale(it, 0.45) }
        parts += 0.0 to shimmer(rng, land + 0.25 + 0.1 * size).also { scale(it, 0.16 + 0.03 * size) }
        if (size >= 2) {
            parts += land to brassChord(intArrayOf(root - 12, root - 5, root), 0.12 + 0.06 * size, 0.18).also { scale(it, 0.35 + 0.1 * (size - 2)) }
        }
        if (size >= 3) parts += land to tom(rng, 300.0, 150.0, 0.18).also { scale(it, 0.5) }
        val x = Synth.sequence(*parts.toTypedArray())
        return Synth.finish(room(pcm(x, bits = 12), 0.5, size = 0.5, wet = 0.22), 0.8 + 0.06 * size)
    }

    /**
     * Tetris: a big orchestra hit with a drum and crash, a two-octave chime glissando, then a held
     * brass chord with a bell ringing over it.
     */
    private fun tetris(rng: Rng, root: Int): FloatArray {
        val parts = ArrayList<Pair<Double, FloatArray>>()
        // The hit: a stack of detuned saws, filter snapping shut, plus a noise burst and a tom.
        parts += 0.0 to orchestraHit(rng, intArrayOf(root - 12, root - 5, root, root + 4, root + 7, root + 12))
        parts += 0.0 to tom(rng, 360.0, 140.0, 0.28).also { scale(it, 0.6) }
        parts += 0.0 to crash(rng, 1.0).also { scale(it, 0.14) }
        // The glissando.
        val gl = 0.1
        val step = 0.028
        for (i in 0 until 12) parts += gl + i * step to chime((root + 12 + pent[i]).toDouble(), 0.28).also { scale(it, 0.45 + 0.03 * i) }
        // The landing.
        val land = gl + 12 * step
        parts += land to brassChord(intArrayOf(root, root + 4, root + 7, root + 12), 0.55, 0.35).also { scale(it, 0.75) }
        parts += land to chime(root + 36.0, 1.1).also { scale(it, 0.7) }
        parts += land to chime(root + 31.0, 0.9).also { scale(it, 0.4) }
        parts += land to tom(rng, 300.0, 150.0, 0.2).also { scale(it, 0.45) }
        parts += land to crash(rng, 1.1).also { scale(it, 0.12) }
        parts += 0.0 to shimmer(rng, land + 0.6).also { scale(it, 0.12) }
        val x = Synth.sequence(*parts.toTypedArray())
        return Synth.finish(room(pcm(x, bits = 12), 0.9, size = 0.6, wet = 0.25), 1.05)
    }

    /** T-spin: a rising whoosh answered by a two-note "kirin" chime. */
    private fun tSpin(rng: Rng): FloatArray {
        val whoosh = Synth.shape(
            Synth.svf(Synth.noise(0.24, rng), Synth.FilterMode.BAND, 2.5, Synth.expRamp(700.0, 6500.0, 0.22)),
            Synth.swell(0.16, 0.24),
        )
        val x = Synth.sequence(
            0.0 to whoosh.also { scale(it, 0.5) },
            0.16 to chime(91.0, 0.4),
            0.24 to chime(98.0, 0.5).also { scale(it, 0.8) },
        )
        return Synth.finish(room(pcm(x, bits = 12), 0.4, wet = 0.2), 0.85)
    }

    /** Combo: a bright ding (the player raises its pitch as the combo grows). */
    private fun combo(): FloatArray {
        val x = Synth.sequence(0.0 to chime(88.0, 0.4), 0.0 to chime(100.0, 0.25).also { scale(it, 0.35) })
        return Synth.finish(room(pcm(x, bits = 12), 0.3, wet = 0.18), 0.75)
    }

    // ------------------------------------------------------------------ jingles

    /** Level up: a cheerful original pulse-lead jingle with a brass chord and sparkle to finish. */
    private fun levelUp(rng: Rng): FloatArray {
        val parts = ArrayList<Pair<Double, FloatArray>>()
        val notes = doubleArrayOf(72.0, 76.0, 79.0, 84.0, 79.0, 84.0)
        val times = doubleArrayOf(0.0, 0.075, 0.15, 0.225, 0.33, 0.405)
        for (i in notes.indices) {
            val last = i == notes.lastIndex
            val len = if (last) 0.45 else 0.07
            parts += times[i] to lead(notes[i], len + 0.1, len, vibrato = last)
            if (last) parts += times[i] to lead(notes[i] - 5.0, len + 0.1, len, vibrato = true).also { scale(it, 0.55) }
        }
        val end = times.last()
        parts += end to brassChord(intArrayOf(60, 64, 67, 72), 0.4, 0.25).also { scale(it, 0.5) }
        parts += end to chime(96.0, 0.6).also { scale(it, 0.4) }
        parts += 0.225 to tom(rng, 280.0, 150.0, 0.15).also { scale(it, 0.35) }
        parts += end to tom(rng, 300.0, 150.0, 0.18).also { scale(it, 0.45) }
        parts += end to crash(rng, 0.7).also { scale(it, 0.08) }
        val x = Synth.sequence(*parts.toTypedArray())
        return Synth.finish(room(pcm(x, bits = 12), 0.5, wet = 0.2), 0.95)
    }

    /** Game over: a falling minor line on the pulse lead, the last note sagging, and a low thud. */
    private fun gameOver(rng: Rng): FloatArray {
        val parts = ArrayList<Pair<Double, FloatArray>>()
        val notes = doubleArrayOf(79.0, 75.0, 72.0, 67.0)
        val beat = 0.2
        for (i in notes.indices) {
            val last = i == notes.lastIndex
            val len = if (last) 0.75 else beat * 0.85
            val n = notes[i]
            val pitch: (Double) -> Double = if (last) {
                { t -> Synth.midi(n - ((t - 0.3).coerceIn(0.0, 0.5) * 2.0)) }
            } else {
                { _ -> Synth.midi(n) }
            }
            parts += i * beat to leadWith(pitch, len + 0.15, len)
            parts += i * beat to lead(n - 12.0, beat, beat * 0.6).also { scale(it, 0.35) }
        }
        parts += notes.lastIndex * beat to tom(rng, 240.0, 140.0, 0.3).also { scale(it, 0.55) }
        val x = Synth.sequence(*parts.toTypedArray())
        return Synth.finish(room(pcm(x, bits = 12), 0.6, wet = 0.2), 0.85)
    }

    // ------------------------------------------------------------------ instruments

    private val SQUARE: (Int) -> Double = { k -> if (k % 2 == 1) 1.0 / k else 0.0 }
    private val PULSE25: (Int) -> Double = { k -> sin(PI * k * 0.25) / k }
    private val SAW: (Int) -> Double = { k -> 1.0 / k }

    /**
     * A band-limited oscillator built from harmonics (amplitude of harmonic k by [harm]), so it
     * stays clean at any pitch. [freq] gives the pitch at each moment.
     */
    private fun osc(seconds: Double, freq: (Double) -> Double, harm: (Int) -> Double, maxHz: Double = 10_000.0): FloatArray {
        val out = Synth.silence(seconds)
        val amps = DoubleArray(64) { if (it == 0) 0.0 else harm(it) }
        var ph = 0.0
        for (i in out.indices) {
            val f = freq(i / SR)
            val n = min(63, (maxHz / f).toInt())
            var s = 0.0
            for (k in 1..n) {
                val a = amps[k]
                if (a != 0.0) s += a * sin(k * ph)
            }
            out[i] = s.toFloat()
            ph += 2.0 * PI * f / SR
            if (ph > 2.0 * PI) ph -= 2.0 * PI
        }
        return out
    }

    /** A two-operator FM chime: bright, glassy attack that mellows as it rings. */
    private fun chime(note: Double, seconds: Double): FloatArray {
        val f = Synth.midi(note)
        // High notes get less modulation, so the sidebands stay below the Nyquist limit.
        val depth = min(1.0, 1400.0 / f)
        val bright = Synth.fm(seconds, { f }, ratio = 3.5, index = { t -> depth * (0.4 + 2.6 * exp(-t / 0.05)) })
        val body = Synth.fm(seconds, { f * 2.0 }, ratio = 1.0, index = { t -> 0.8 * exp(-t / 0.1) })
        val x = mixOf(bright to 1.0, body to 0.25)
        return Synth.shape(x, Synth.hit(0.0008, seconds))
    }

    /** The pulse lead for jingles, with a soft attack and a driver-style delayed vibrato. */
    private fun lead(note: Double, seconds: Double, gate: Double, vibrato: Boolean = false): FloatArray {
        val f = Synth.midi(note)
        val pitch: (Double) -> Double = if (vibrato) {
            { t -> if (t < 0.12) f else f * (1.0 + 0.006 * sin(2.0 * PI * 6.0 * (t - 0.12))) }
        } else {
            { _ -> f }
        }
        return leadWith(pitch, seconds, gate)
    }

    private fun leadWith(pitch: (Double) -> Double, seconds: Double, gate: Double): FloatArray {
        val x = osc(seconds, pitch, PULSE25, maxHz = 7000.0)
        Synth.shape(x) { t ->
            val a = if (t < 0.004) t / 0.004 else 0.65 + 0.35 * exp(-(t - 0.004) / 0.06)
            if (t > gate) a * exp(-(t - gate) / 0.035) else a
        }
        return Synth.lowpass(x, 6000.0)
    }

    /** Sampled-brass style chord: saws with a filter that opens on the attack. */
    private fun brassChord(notes: IntArray, hold: Double, release: Double): FloatArray {
        val seconds = hold + release + 0.05
        val sum = Synth.silence(seconds)
        for ((k, n) in notes.withIndex()) {
            val f = Synth.midi(n.toDouble()) * (1.0 + 0.002 * (k - notes.size / 2.0))
            Synth.mix(sum, osc(seconds, { f }, SAW, maxHz = 8000.0), gain = 1f / notes.size)
        }
        val filtered = Synth.svf(sum, Synth.FilterMode.LOW, 0.9) { t -> 1200.0 + 3000.0 * exp(-t / 0.08) }
        return Synth.shape(filtered) { t ->
            val a = if (t < 0.012) t / 0.012 else 0.75 + 0.25 * exp(-(t - 0.012) / 0.08)
            if (t > hold) a * exp(-(t - hold) / (release / 3.0)) else a
        }
    }

    /** An orchestra-hit style stab: detuned saw stack, a filter snapping shut, a noise burst. */
    private fun orchestraHit(rng: Rng, notes: IntArray): FloatArray {
        val seconds = 0.5
        val sum = Synth.silence(seconds)
        for (n in notes) for (d in doubleArrayOf(-0.004, 0.004)) {
            val f = Synth.midi(n.toDouble()) * (1.0 + d)
            Synth.mix(sum, osc(seconds, { f }, SAW, maxHz = 9000.0), gain = 1f / (notes.size * 2))
        }
        val filtered = Synth.svf(sum, Synth.FilterMode.LOW, 1.1) { t -> 900.0 + 6000.0 * exp(-t / 0.06) }
        val shaped = Synth.shape(filtered, Synth.hit(0.002, 0.4))
        val burst = env(Synth.bandpass(Synth.noise(0.1, rng), 1600.0, 0.8), 0.0005, 0.07)
        return mixOf(shaped to 1.0, burst to 0.35)
    }

    private fun tom(rng: Rng, from: Double, to: Double, seconds: Double): FloatArray {
        val body = env(Synth.tone(seconds, Synth.glide(from, to, 0.025)), 0.0005, seconds * 0.8)
        val stick = env(Synth.bandpass(Synth.noise(0.01, rng), 2500.0, 1.0), 0.0002, 0.006)
        return pcm(mixOf(body to 1.0, stick to 0.25), bits = 8)
    }

    private fun crash(rng: Rng, seconds: Double): FloatArray {
        val n = Synth.highpass(Synth.highpass(Synth.noise(seconds, rng), 5500.0), 5500.0)
        return pcm(env(n, 0.002, seconds), bits = 8)
    }

    /** A soft high sparkle wash that rises in brightness. */
    private fun shimmer(rng: Rng, seconds: Double): FloatArray {
        val n = Synth.svf(Synth.noise(seconds, rng), Synth.FilterMode.BAND, 3.0, Synth.expRamp(3500.0, 9000.0, seconds))
        return Synth.shape(n, Synth.swell(seconds * 0.4, seconds))
    }

    // ------------------------------------------------------------------ the board

    /**
     * Store [x] the way the sound board stored a sample: at [rate] Hz and [bits] bits, played back
     * with linear interpolation. The level is normalised first, so quantising always has the same
     * grain.
     */
    private fun pcm(x: FloatArray, rate: Double = PCM_RATE, bits: Int = 12): FloatArray {
        val pre = Synth.lowpass(Synth.lowpass(x, rate * 0.42), rate * 0.42)
        val p = Synth.peak(pre).coerceAtLeast(1e-9f)
        val q = ((1 shl (bits - 1)) - 1).toFloat()
        val step = SR / rate
        val nSrc = (x.size / step).toInt() + 2
        val src = FloatArray(nSrc) { j ->
            val idx = min(x.size - 1, (j * step).toInt())
            round(pre[idx] / p * q) / q
        }
        val out = FloatArray(x.size)
        for (i in out.indices) {
            val pos = i / step
            val j = pos.toInt()
            val frac = (pos - j).toFloat()
            val a = src[min(j, nSrc - 1)]
            val b = src[min(j + 1, nSrc - 1)]
            out[i] = (a + (b - a) * frac) * p
        }
        return out
    }

    /** The effects DSP's short room. */
    private fun room(x: FloatArray, seconds: Double, size: Double = 0.35, wet: Double = 0.15): FloatArray =
        Synth.reverb(x, seconds, size = size, damp = 0.45, wet = wet)

    // ------------------------------------------------------------------ helpers

    /**
     * Gentle saturation, like a drum sample recorded hot: rounds off the very first peak so short
     * hits sound punchier at the same peak level.
     */
    private fun drive(x: FloatArray, amount: Double): FloatArray {
        val p = Synth.peak(x).coerceAtLeast(1e-9f)
        val norm = kotlin.math.tanh(amount)
        return FloatArray(x.size) { (kotlin.math.tanh(amount * x[it] / p) / norm).toFloat() }
    }

    private fun env(x: FloatArray, attack: Double, t60: Double): FloatArray = Synth.shape(x, Synth.hit(attack, t60))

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

    private fun scale(x: FloatArray, g: Double) {
        for (i in x.indices) x[i] *= g.toFloat()
    }
}
