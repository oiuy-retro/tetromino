package com.oiuy.tetromino.sound

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Arcade: the sound of a late-90s Japanese arcade puzzle cabinet, whose sound boards played rich
 * multisampled PCM (real percussion, wood and metal hits, orchestra and synth-brass stabs, warm
 * pads) through a big built-in reverb. Those effects felt weighty and produced, not chiptune.
 *
 * The set is built from a few consistent "materials", all synthesised here:
 * - wood and hard-plastic blocks (moves, rotations, locks), made by striking a bank of tuned
 *   resonators with a soft contact, so they have a natural attack and a woody low-mid body;
 * - a padded drum and timpani-like low hit (hard drops, accents);
 * - a warm vibraphone-like mallet bell (clears, combos);
 * - detuned synth brass, an orchestra-style stab and a soft pad (big clears and jingles).
 * Everything goes through the same output stage: mild tape-like saturation, a dip in the harsh
 * 2-5 kHz region, a roll-off above about 8 kHz, and a warm plate-style reverb.
 *
 * Every sound and phrase is original; nothing is sampled or copied from any game.
 */
internal object ArcadeVoices : Voices {
    private const val SR = Synth.SR.toDouble()

    override fun variants(id: SoundId): Int = when (id) {
        SoundId.MOVE -> 2
        SoundId.ROTATE -> 3
        SoundId.CLEAR_1, SoundId.CLEAR_2, SoundId.CLEAR_3, SoundId.CLEAR_4 -> 3
        else -> 1
    }

    override fun level(id: SoundId): Float = when (id) {
        SoundId.MOVE, SoundId.SOFT_DROP -> 0.85f
        SoundId.ROTATE -> 0.9f
        else -> 1f
    }

    override fun pitchJitter(id: SoundId): Float = when (id) {
        SoundId.MOVE, SoundId.ROTATE, SoundId.SOFT_DROP -> 0.015f
        else -> 0f
    }

    // Keys for the three takes of each clear: C, D and F major, so a run of clears moves around.
    private val roots = intArrayOf(60, 62, 65)

    /** Major-pentatonic steps for the mallet runs. */
    private val pent = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24, 26, 28)

    override fun render(id: SoundId, variant: Int): FloatArray {
        val rng = Rng(4000L * id.ordinal + 37L * variant + 9)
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
            SoundId.CLEAR_4 -> tetris(rng, roots[variant])
            SoundId.TSPIN -> tSpin(rng)
            SoundId.COMBO -> combo()
            SoundId.LEVEL_UP -> levelUp(rng)
            SoundId.GAME_OVER -> gameOver(rng)
        }
    }

    // ------------------------------------------------------------------ interface sounds

    /** Move: a light, short tap on a small hard-plastic block. */
    private fun move(rng: Rng, variant: Int): FloatArray {
        val f0 = if (variant == 0) 780.0 else 820.0
        val x = block(rng, f0, ringScale = 0.6, contact = 0.0011, body = 0.25)
        return finishArcade(x, room = 0.12, wet = 0.08, weight = 0.6)
    }

    /**
     * Rotate: a soft, short woody "tok" with some low-mid weight. No pitch movement, the body
     * sits around 500-600 Hz, and each take is tuned a few percent differently.
     */
    private fun rotate(rng: Rng, variant: Int): FloatArray {
        val f0 = doubleArrayOf(540.0, 560.0, 580.0)[variant]
        val x = block(rng, f0, ringScale = 0.8, contact = 0.0014, body = 0.45)
        return finishArcade(x, room = 0.14, wet = 0.09, weight = 0.66)
    }

    /** Soft drop: a muted felt tap, so a held soft drop is a soft patter. */
    private fun softDrop(rng: Rng): FloatArray {
        val x = block(rng, 640.0, ringScale = 0.35, contact = 0.0018, body = 0.3)
        return finishArcade(x, room = 0.08, wet = 0.05, weight = 0.45)
    }

    /** Lock: a solid wooden "thock", a bigger block with a padded low-mid thud under it. */
    private fun lock(rng: Rng): FloatArray {
        val wood = block(rng, 470.0, ringScale = 1.0, contact = 0.0014, body = 0.5)
        val thud = drum(rng, 250.0, 180.0, 0.12)
        return finishArcade(mixOf(wood to 1.0, thud to 0.45), room = 0.2, wet = 0.1, weight = 0.78)
    }

    /** Hard drop: a weighty padded drum and timpani-like hit with a wooden slap on top. */
    private fun hardDrop(rng: Rng): FloatArray {
        val drum = drum(rng, 300.0, 190.0, 0.26)
        val timp = Synth.resonate(
            softContact(0.003),
            listOf(Synth.Mode(176.0, 0.35, 1.0), Synth.Mode(264.0, 0.25, 0.5 / 1.5), Synth.Mode(352.0, 0.18, 0.3 / 2.0), Synth.Mode(440.0, 0.12, 0.2 / 2.5)),
            0.4,
        )
        val slap = block(rng, 460.0, ringScale = 1.1, contact = 0.0012, body = 0.15)
        return finishArcade(mixOf(drum to 0.6, timp to 0.25, slap to 1.0), room = 0.35, wet = 0.14, weight = 0.95)
    }

    /** Hold: a soft two-note mallet "pick-up" with a gentle air swell. */
    private fun hold(rng: Rng): FloatArray {
        val air = Synth.shape(Synth.lowpass(Synth.bandpass(Synth.noise(0.2, rng), 1400.0, 0.8), 3000.0), Synth.swell(0.09, 0.2))
        val x = Synth.sequence(
            0.0 to mallet(67.0, 0.3),
            0.06 to mallet(74.0, 0.35),
            0.0 to air.also { scale(it, 0.1) },
        )
        return finishArcade(x, room = 0.5, wet = 0.16, weight = 0.66)
    }

    // ------------------------------------------------------------------ clears

    /**
     * A clear: a quick mallet run up the pentatonic scale over a soft pad, landing on a ringing
     * chord. Bigger clears run further and ring longer; doubles add synth brass, triples a drum.
     */
    private fun clear(rng: Rng, root: Int, size: Int): FloatArray {
        val count = 2 + size
        val step = 0.05
        val parts = ArrayList<Pair<Double, FloatArray>>()
        for (i in 0 until count) {
            parts += i * step to mallet((root + 12 + pent[i * 2]).toDouble(), 0.4).also { scale(it, 0.55 + 0.3 * i / count) }
        }
        val land = count * step
        val ring = 0.7 + 0.2 * size
        val top = root + 24
        parts += land to mallet(top.toDouble(), ring)
        parts += land to mallet(top - 5.0, ring * 0.9).also { scale(it, 0.55) }
        parts += land to mallet(top - 8.0, ring * 0.9).also { scale(it, 0.45) }
        parts += 0.0 to pad(intArrayOf(root, root + 4, root + 7), land + ring * 0.6).also { scale(it, 0.22 + 0.04 * size) }
        if (size >= 2) parts += land to brass(intArrayOf(root, root + 7, root + 12), 0.1 + 0.06 * size, 0.25).also { scale(it, 0.35 + 0.1 * (size - 2)) }
        if (size >= 3) parts += land to drum(rng, 220.0, 150.0, 0.22).also { scale(it, 0.5) }
        val x = Synth.sequence(*parts.toTypedArray())
        return finishArcade(x, room = 0.9, size = 0.6, wet = 0.2, weight = 0.85 + 0.05 * size)
    }

    /**
     * Tetris: an orchestra-style stab with a timpani and drum, a two-octave mallet run, then a
     * held synth-brass chord over a pad, with a soft cymbal swell.
     */
    private fun tetris(rng: Rng, root: Int): FloatArray {
        val parts = ArrayList<Pair<Double, FloatArray>>()
        parts += 0.0 to orchestraHit(rng, intArrayOf(root - 12, root - 5, root, root + 4, root + 7))
        parts += 0.0 to drum(rng, 200.0, 130.0, 0.35).also { scale(it, 0.6) }
        val run = 0.14
        val step = 0.035
        for (i in 0 until 11) parts += run + i * step to mallet((root + 12 + pent[i]).toDouble(), 0.35).also { scale(it, 0.4 + 0.03 * i) }
        val land = run + 11 * step
        parts += land to brass(intArrayOf(root, root + 4, root + 7, root + 12), 0.6, 0.45).also { scale(it, 0.75) }
        parts += land to pad(intArrayOf(root - 12, root, root + 7), 1.3).also { scale(it, 0.3) }
        parts += land to mallet(root + 24.0, 1.2).also { scale(it, 0.6) }
        parts += land to drum(rng, 210.0, 140.0, 0.3).also { scale(it, 0.5) }
        parts += land - 0.25 to cymbal(rng, 1.4).also { scale(it, 0.1) }
        val x = Synth.sequence(*parts.toTypedArray())
        return finishArcade(x, room = 1.3, size = 0.7, wet = 0.22, weight = 1.05)
    }

    /** T-spin: a soft whoosh into a two-note mallet "kirin". */
    private fun tSpin(rng: Rng): FloatArray {
        val whoosh = Synth.shape(
            Synth.svf(Synth.noise(0.26, rng), Synth.FilterMode.BAND, 1.2, Synth.expRamp(500.0, 2500.0, 0.24)),
            Synth.swell(0.18, 0.26),
        )
        val x = Synth.sequence(
            0.0 to whoosh.also { scale(it, 0.35) },
            0.17 to mallet(79.0, 0.6),
            0.25 to mallet(86.0, 0.7).also { scale(it, 0.8) },
        )
        return finishArcade(x, room = 0.7, wet = 0.2, weight = 0.85)
    }

    /** Combo: a warm mallet ding with a fifth (the player raises its pitch as the combo grows). */
    private fun combo(): FloatArray {
        val x = Synth.sequence(0.0 to mallet(79.0, 0.6), 0.0 to mallet(86.0, 0.5).also { scale(it, 0.4) })
        return finishArcade(x, room = 0.6, wet = 0.18, weight = 0.78)
    }

    // ------------------------------------------------------------------ jingles

    /** Level up: a short original synth-brass fanfare over a pad, drum and timpani. */
    private fun levelUp(rng: Rng): FloatArray {
        val parts = ArrayList<Pair<Double, FloatArray>>()
        val notes = intArrayOf(67, 72, 76, 79)
        val beat = 0.09
        notes.forEachIndexed { i, n -> parts += i * beat to brass(intArrayOf(n, n - 12), 0.07, 0.08).also { scale(it, 0.7) } }
        val end = notes.size * beat
        parts += end to brass(intArrayOf(72, 76, 79, 84), 0.45, 0.35)
        parts += end to pad(intArrayOf(60, 67, 72), 0.9).also { scale(it, 0.3) }
        parts += end to mallet(84.0, 0.8).also { scale(it, 0.35) }
        parts += end to drum(rng, 210.0, 140.0, 0.3).also { scale(it, 0.55) }
        parts += end - 0.2 to cymbal(rng, 1.0).also { scale(it, 0.07) }
        val x = Synth.sequence(*parts.toTypedArray())
        return finishArcade(x, room = 1.0, size = 0.6, wet = 0.2, weight = 0.95)
    }

    /** Game over: a slow falling brass line over a dark pad, ending with a low timpani hit. */
    private fun gameOver(rng: Rng): FloatArray {
        val parts = ArrayList<Pair<Double, FloatArray>>()
        val notes = intArrayOf(67, 63, 60, 55)
        val beat = 0.26
        notes.forEachIndexed { i, n ->
            val last = i == notes.lastIndex
            parts += i * beat to brass(intArrayOf(n + 12, n), if (last) 0.7 else beat * 0.8, if (last) 0.5 else 0.12).also { scale(it, 0.75) }
        }
        parts += 0.0 to pad(intArrayOf(60, 67, 75), notes.size * beat + 0.6).also { scale(it, 0.3) }
        parts += notes.lastIndex * beat to drum(rng, 220.0, 150.0, 0.45).also { scale(it, 0.5) }
        val x = Synth.sequence(*parts.toTypedArray())
        return finishArcade(x, room = 1.2, size = 0.65, wet = 0.2, weight = 0.85)
    }

    // ------------------------------------------------------------------ materials

    /**
     * A struck wood or hard-plastic block: a soft contact exciting a bank of inharmonic
     * resonators (bar-like ratios) around [f0], plus a short padded body thump an octave and a
     * half down. A longer [contact] is a softer, duller strike; [ringScale] lengthens the ring.
     */
    private fun block(rng: Rng, f0: Double, ringScale: Double, contact: Double, body: Double): FloatArray {
        val modes = listOf(
            Synth.Mode(f0, 0.07 * ringScale, 1.0),
            // Levels are divided by the ratio: the resonators respond more strongly the higher they are.
            Synth.Mode(f0 * 1.58, 0.045 * ringScale, 0.45 / 1.58),
            Synth.Mode(f0 * 2.31, 0.03 * ringScale, 0.25 / 2.31),
            Synth.Mode(f0 * 3.47, 0.018 * ringScale, 0.1 / 3.47),
        )
        val tone = Synth.resonate(softContact(contact), modes, 0.25)
        val thump = Synth.shape(Synth.tone(0.08, Synth.glide(f0 * 0.5, f0 * 0.38, 0.01)), Synth.hit(0.0015, 0.05))
        val grain = Synth.shape(Synth.lowpass(Synth.bandpass(Synth.noise(0.012, rng), 1800.0, 0.7), 4000.0), Synth.hit(0.0008, 0.007))
        return mixOf(tone to 1.0, thump to body, grain to 0.14)
    }

    /** A soft contact force: a raised-cosine pulse, gentler in the highs than a half sine. */
    private fun softContact(seconds: Double): FloatArray {
        val n = (seconds * SR).toInt().coerceAtLeast(2)
        return FloatArray(n + 1) { i -> if (i >= n) 0f else (0.5 - 0.5 * kotlin.math.cos(2.0 * PI * i / n)).toFloat() }
    }

    /** A padded drum: a pitched body that settles quickly, with a felt-beater thump. */
    private fun drum(rng: Rng, from: Double, to: Double, seconds: Double): FloatArray {
        val body = Synth.shape(Synth.tone(seconds, Synth.glide(from, to, 0.03)), Synth.hit(0.002, seconds * 0.8))
        val second = Synth.shape(Synth.tone(seconds, Synth.glide(from * 1.5, to * 1.5, 0.03)), Synth.hit(0.002, seconds * 0.4))
        val beater = Synth.shape(Synth.lowpass(Synth.noise(0.03, rng), 1200.0), Synth.hit(0.001, 0.02))
        return mixOf(body to 1.0, second to 0.3, beater to 0.25)
    }

    /**
     * A warm vibraphone-like mallet bell: a strong fundamental, a bar overtone at four times the
     * pitch that dies quickly, and a soft rounded attack.
     */
    private fun mallet(note: Double, seconds: Double): FloatArray {
        val f = Synth.midi(note)
        val modes = listOf(
            Synth.Mode(f, seconds, 1.0),
            Synth.Mode(f * 4.0, seconds * 0.3, if (f * 4.0 < 6000.0) 0.9 / 4.0 else 0.0),
            Synth.Mode(f * 2.0, seconds * 0.35, 0.08 / 2.0),
            // The bar's third mode: a short, quiet sparkle on the attack.
            Synth.Mode(f * 10.0, seconds * 0.06, if (f * 10.0 < 7000.0) 0.12 / 10.0 else 0.0),
        )
        // A short felt-mallet contact: the overtones come through, but softly.
        val x = Synth.resonate(Synth.pulse(min(0.0015, 0.15 / f)), modes, seconds + 0.05)
        val p = Synth.peak(x).coerceAtLeast(1e-9f)
        for (i in x.indices) x[i] /= p
        // A gentle vibraphone-motor shimmer.
        return Synth.shape(x) { t -> 1.0 - 0.08 * (0.5 - 0.5 * kotlin.math.cos(2.0 * PI * 5.5 * t)) }
    }

    /** Detuned synth brass: three saws per note, a filter that swells open, a soft attack. */
    private fun brass(notes: IntArray, hold: Double, release: Double): FloatArray {
        val seconds = hold + release + 0.05
        val sum = Synth.silence(seconds)
        for (n in notes) for (d in doubleArrayOf(-0.0035, 0.0, 0.0035)) {
            val f = Synth.midi(n.toDouble()) * (1.0 + d)
            Synth.mix(sum, saw(seconds, f, 5000.0), gain = 1f / (notes.size * 3))
        }
        val filtered = Synth.svf(sum, Synth.FilterMode.LOW, 0.8) { t ->
            val open = if (t < 0.05) t / 0.05 else 1.0 - 0.35 * min(1.0, (t - 0.05) / 0.3)
            700.0 + 1600.0 * open
        }
        return Synth.shape(filtered) { t ->
            val a = if (t < 0.02) t / 0.02 else 0.85 + 0.15 * exp(-(t - 0.02) / 0.1)
            if (t > hold) a * exp(-(t - hold) / (release / 3.0)) else a
        }
    }

    /** A soft pad: slow-attack detuned saws behind a low filter. */
    private fun pad(notes: IntArray, seconds: Double): FloatArray {
        val sum = Synth.silence(seconds)
        for (n in notes) for (d in doubleArrayOf(-0.004, 0.004)) {
            Synth.mix(sum, saw(seconds, Synth.midi(n.toDouble()) * (1.0 + d), 3000.0), gain = 1f / (notes.size * 2))
        }
        val filtered = Synth.lowpass(Synth.lowpass(sum, 1100.0), 1600.0)
        return Synth.shape(filtered, Synth.swell(min(0.25, seconds * 0.3), seconds))
    }

    /** An orchestra-style stab: brass and string saws with a filter closing, a timpani, a felt thump. */
    private fun orchestraHit(rng: Rng, notes: IntArray): FloatArray {
        val seconds = 0.55
        val sum = Synth.silence(seconds)
        for (n in notes) for (d in doubleArrayOf(-0.005, 0.0, 0.005)) {
            Synth.mix(sum, saw(seconds, Synth.midi(n.toDouble()) * (1.0 + d), 6000.0), gain = 1f / (notes.size * 3))
        }
        val filtered = Synth.svf(sum, Synth.FilterMode.LOW, 0.8) { t -> 800.0 + 2600.0 * exp(-t / 0.07) }
        val stab = Synth.shape(filtered, Synth.hit(0.004, 0.45))
        val timp = Synth.resonate(
            softContact(0.004),
            listOf(Synth.Mode(Synth.midi(notes[0].toDouble()), 0.5, 1.0), Synth.Mode(Synth.midi(notes[0] + 7.0), 0.3, 0.4 / 1.5)),
            0.55,
        )
        val air = Synth.shape(Synth.lowpass(Synth.noise(0.12, rng), 2500.0), Synth.hit(0.002, 0.09))
        return mixOf(stab to 1.0, timp to 0.5, air to 0.15)
    }

    /** A soft, dark cymbal swell (no hiss above about 8 kHz). */
    private fun cymbal(rng: Rng, seconds: Double): FloatArray {
        val n = Synth.lowpass(Synth.highpass(Synth.noise(seconds, rng), 3000.0), 7000.0)
        return Synth.shape(n, Synth.swell(0.25, seconds))
    }

    /** A band-limited sawtooth (harmonics up to [maxHz]), so it stays smooth at any pitch. */
    private fun saw(seconds: Double, f: Double, maxHz: Double): FloatArray {
        val out = Synth.silence(seconds)
        val n = min(40, (maxHz / f).toInt()).coerceAtLeast(1)
        val w = 2.0 * PI * f / SR
        var ph = 0.0
        for (i in out.indices) {
            var s = 0.0
            for (k in 1..n) s += sin(k * ph) / k
            out[i] = s.toFloat()
            ph += w
            if (ph > 2.0 * PI) ph -= 2.0 * PI
        }
        return out
    }

    // ------------------------------------------------------------------ the output stage

    /**
     * The cabinet's output: mild tape-like saturation, a broad dip in the harsh 2-5 kHz region,
     * a roll-off above about 8 kHz, then a warm plate-style reverb whose tail is darker still.
     */
    private fun finishArcade(x: FloatArray, room: Double, size: Double = 0.45, wet: Double = 0.15, weight: Double): FloatArray {
        val p = Synth.peak(x).coerceAtLeast(1e-9f)
        val drive = 1.6
        val norm = tanh(drive)
        val sat = FloatArray(x.size) { (tanh(drive * x[it] / p) / norm).toFloat() }
        val presence = Synth.bandpass(sat, 3300.0, 0.9)
        for (i in sat.indices) sat[i] -= 0.3f * presence[i]
        val dark = Synth.lowpass(Synth.lowpass(sat, 8000.0, 0.6), 9000.0, 0.6)
        val wetBuf = Synth.reverb(dark, room, size = size, damp = 0.65, wet = wet)
        return Synth.finish(Synth.lowpass(wetBuf, 8500.0), weight)
    }

    // ------------------------------------------------------------------ helpers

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
