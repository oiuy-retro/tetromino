package com.oiuy.tetromino.sound

import com.oiuy.tetromino.sound.Synth.Mode
import kotlin.math.exp
import kotlin.math.pow

/**
 * Zen: a stone game played on a thick wooden board in a garden.
 * Soft drop is two stones clacking, a hard drop is a stone struck down hard on the board, line
 * clears are gravel being raked (1 and 2 lines) or water being moved (3 and 4 lines), and the
 * bigger moments are singing bowls and a bamboo water knocker.
 */
internal object ZenVoices : Voices {
    override fun variants(id: SoundId): Int = when (id) {
        SoundId.SOFT_DROP -> 4
        SoundId.MOVE, SoundId.ROTATE, SoundId.LOCK, SoundId.HARD_DROP -> 3
        else -> 1
    }

    override fun pitchJitter(id: SoundId): Float = when (id) {
        SoundId.MOVE, SoundId.SOFT_DROP, SoundId.HOLD -> 0.05f
        SoundId.ROTATE, SoundId.LOCK, SoundId.HARD_DROP -> 0.025f
        else -> 0f
    }

    override fun render(id: SoundId, variant: Int): FloatArray {
        val rng = Rng(1000L * id.ordinal + variant + 7)
        return when (id) {
            SoundId.MOVE -> sandBrush(rng, variant)
            SoundId.ROTATE -> bambooTok(rng, variant)
            SoundId.SOFT_DROP -> stonesClack(rng, variant)
            SoundId.LOCK -> stoneOnBoard(rng, variant, hard = false)
            SoundId.HARD_DROP -> stoneOnBoard(rng, variant, hard = true)
            SoundId.HOLD -> bowlOfStones(rng)
            SoundId.CLEAR_1 -> gravelRake(rng, strokes = 1)
            SoundId.CLEAR_2 -> gravelRake(rng, strokes = 2)
            SoundId.CLEAR_3 -> water(rng, seconds = 1.1, bubbles = 28, top = 1300.0, gain = 0.8)
            SoundId.CLEAR_4 -> water(rng, seconds = 1.7, bubbles = 60, top = 1900.0, gain = 0.9)
            SoundId.TSPIN -> bambooKnocker(rng)
            SoundId.COMBO -> bowl(rng, Synth.midi(79.0), seconds = 1.8, peak = 0.55)
            SoundId.LEVEL_UP -> Synth.finish(
                Synth.sequence(
                    0.0 to bowl(rng, Synth.midi(67.0), 3.0, 0.6),
                    0.22 to bowl(rng, Synth.midi(74.0), 2.8, 0.45),
                ),
                0.6,
            )
            SoundId.GAME_OVER -> Synth.finish(
                Synth.sequence(
                    0.0 to bowl(rng, Synth.midi(48.0), 4.5, 0.7),
                    0.5 to gravelSettle(rng),
                ),
                0.65,
            )
        }
    }

    // ------------------------------------------------------------------ stones and wood

    /** The bright crack of one stone hitting another: a noise snap and high, fast-dying partials. */
    private fun stoneTick(rng: Rng, k: Double, amp: Double, seconds: Double = 0.07): FloatArray {
        val modes = listOf(
            Mode(1260.0 * k, 0.018, 0.22),
            Mode(3150.0 * k, 0.035, 1.0),
            Mode(4870.0 * k * rng.range(0.98, 1.02), 0.028, 0.7),
            Mode(6920.0 * k, 0.020, 0.45),
            Mode(8400.0 * k * rng.range(0.97, 1.03), 0.014, 0.3),
            Mode(11_200.0 * k, 0.009, 0.15),
        )
        val body = Synth.strike(modes, seconds, rng, attack = 0.0001)
        val snap = Synth.shape(Synth.bandpass(Synth.noise(0.006, rng), 5200.0 * k, 0.9), Synth.hit(0.0002, 0.004))
        Synth.mix(body, snap, gain = 1.4f)
        for (i in body.indices) body[i] *= amp.toFloat()
        return body
    }

    /** Soft drop: one stone knocks another and taps it again as it settles ("clack-ack"). */
    private fun stonesClack(rng: Rng, variant: Int): FloatArray {
        val k = 1.0 + 0.045 * (variant - 1.5)
        val first = stoneTick(rng, k, 1.0)
        val second = stoneTick(rng, k * rng.range(1.02, 1.07), 0.32)
        val out = Synth.sequence(0.0 to first, rng.range(0.019, 0.028) to second)
        return Synth.finish(Synth.reverb(out, 0.15, size = 0.25, damp = 0.5, wet = 0.1), 0.9)
    }

    /**
     * A stone put down on a thick wooden board on legs. [hard] is the decisive move: a sharp crack,
     * the board ringing, the hollow under the board booming and the room answering.
     */
    private fun stoneOnBoard(rng: Rng, variant: Int, hard: Boolean): FloatArray {
        val k = 1.0 + 0.03 * (variant - 1)
        val ring = if (hard) 1.0 else 0.45
        val wood = listOf(
            150.0, 236.0, 341.0, 467.0, 612.0, 790.0, 1010.0, 1300.0, 1720.0, 2300.0,
        ).mapIndexed { i, f ->
            Mode(
                freq = f * k * rng.range(0.985, 1.015),
                t60 = (0.36 - 0.03 * i).coerceAtLeast(0.05) * ring,
                amp = 0.9 / (1 + 0.35 * i) * if (i % 3 == 1) 1.2 else 1.0,
            )
        }
        val seconds = if (hard) 0.6 else 0.28
        val board = Synth.strike(wood, seconds, rng, attack = 0.0002)
        val hollow = Synth.strike(listOf(Mode(96.0 * k, 0.32 * ring, 1.0), Mode(191.0 * k, 0.2 * ring, 0.35)), seconds, rng, 0.002)
        val crackGain = if (hard) 1.6 else 0.8
        val crack = stoneTick(rng, 0.92 * k, crackGain, 0.06)
        val out = Synth.silence(seconds)
        Synth.mix(out, board, gain = if (hard) 1.25f else 0.5f)
        Synth.mix(out, hollow, gain = if (hard) 0.95f else 0.3f)
        Synth.mix(out, crack)
        if (hard) {
            // The snap of the stone meeting the board, a hair before its ring.
            val slap = Synth.shape(Synth.bandpass(Synth.noise(0.012, rng), 2600.0, 0.6), Synth.hit(0.0003, 0.008))
            Synth.mix(out, slap, gain = 1.2f)
        }
        val wet = if (hard) Synth.reverb(out, 0.8, size = 0.7, damp = 0.45, wet = 0.22)
        else Synth.reverb(out, 0.3, size = 0.4, damp = 0.5, wet = 0.12)
        return Synth.finish(wet, if (hard) 0.92 else 0.8)
    }

    /** Hold: a hand dipping into a wooden bowl of stones. */
    private fun bowlOfStones(rng: Rng): FloatArray {
        val out = Synth.silence(0.3)
        var t = 0.0
        var amp = 1.0
        repeat(7) {
            Synth.mix(out, stoneTick(rng, rng.range(0.85, 1.1), amp * rng.range(0.6, 1.0), 0.05), t)
            t += rng.range(0.012, 0.035)
            amp *= 0.78
        }
        val lid = Synth.strike(listOf(Mode(420.0, 0.08, 1.0), Mode(980.0, 0.05, 0.5), Mode(1710.0, 0.03, 0.3)), 0.2, rng, 0.001)
        Synth.mix(out, lid, gain = 0.25f)
        return Synth.finish(Synth.reverb(out, 0.2, size = 0.3, damp = 0.5, wet = 0.1), 0.7)
    }

    /** Rotate: a light knock on a short length of bamboo. */
    private fun bambooTok(rng: Rng, variant: Int): FloatArray {
        val k = 1.0 + 0.04 * (variant - 1)
        val modes = listOf(
            Mode(612.0 * k, 0.07, 1.0),
            Mode(1505.0 * k, 0.045, 0.45),
            Mode(2640.0 * k, 0.03, 0.25),
            Mode(3870.0 * k, 0.018, 0.12),
        )
        val tok = Synth.strike(modes, 0.14, rng, attack = 0.0008)
        val thump = Synth.shape(Synth.lowpass(Synth.noise(0.01, rng), 1500.0), Synth.hit(0.0005, 0.006))
        Synth.mix(tok, thump, gain = 0.5f)
        return Synth.finish(Synth.reverb(tok, 0.2, size = 0.3, damp = 0.5, wet = 0.1), 0.6)
    }

    /** Move: a quick brush through fine sand. */
    private fun sandBrush(rng: Rng, variant: Int): FloatArray {
        val seconds = 0.075
        val out = grains(rng, seconds, perSecond = 1400.0, env = Synth.swell(0.025, seconds), lo = 2500.0, hi = 9000.0)
        val hiss = Synth.shape(Synth.bandpass(Synth.noise(seconds, rng), 4200.0 + 400.0 * variant, 0.7), Synth.swell(0.03, seconds))
        Synth.mix(out, hiss, gain = 0.25f)
        return Synth.finish(out, 0.45)
    }

    // ------------------------------------------------------------------ gravel

    /**
     * A cloud of tiny noise grains (pebbles rubbing). [env] shapes the density and loudness over
     * time; each grain gets its own pitch between [lo] and [hi] Hz.
     */
    private fun grains(
        rng: Rng,
        seconds: Double,
        perSecond: Double,
        env: (Double) -> Double,
        lo: Double,
        hi: Double,
    ): FloatArray {
        val out = Synth.silence(seconds + 0.01)
        val dt = 1.0 / Synth.SR
        val chance = perSecond * dt
        var i = 0
        while (i < out.size) {
            val t = i * dt
            val e = env(t)
            if (e > 0.0 && rng.unit() < chance * e) {
                val len = rng.range(0.0015, 0.006)
                val center = lo * (hi / lo).pow(rng.unit())
                val g = Synth.shape(Synth.bandpass(Synth.noise(len, rng), center, rng.range(1.5, 4.0)), Synth.swell(len * 0.3, len))
                val a = e * rng.unit().pow(2.0) * 2.5
                Synth.mix(out, g, t, a.toFloat())
            }
            i++
        }
        return out
    }

    /** One or two strokes of a rake through gravel. */
    private fun gravelRake(rng: Rng, strokes: Int): FloatArray {
        val stroke = 0.52
        val gap = 0.34
        val total = stroke + gap * (strokes - 1) + 0.05
        val out = Synth.silence(total)
        for (s in 0 until strokes) {
            val start = s * gap
            val env = Synth.swell(0.16, stroke)
            // The tines catch and release the gravel a little rhythmically.
            val tines = { t: Double -> env(t) * (0.75 + 0.25 * kotlin.math.sin(2 * Math.PI * 17.0 * t)) }
            val g = grains(rng, stroke, perSecond = 2600.0, env = tines, lo = 900.0, hi = 7000.0)
            val scrape = Synth.shape(Synth.bandpass(Synth.noise(stroke, rng), if (s == 0) 2300.0 else 2900.0, 0.6), env)
            val rumble = Synth.shape(Synth.lowpass(Synth.noise(stroke, rng), 380.0), env)
            Synth.mix(g, scrape, gain = 0.3f)
            Synth.mix(g, rumble, gain = 0.22f)
            Synth.mix(out, g, start, if (s == 0) 1f else 0.85f)
        }
        return Synth.finish(Synth.reverb(out, 0.3, size = 0.35, damp = 0.55, wet = 0.08), 0.85)
    }

    /** A few last pebbles sliding down after the game ends. */
    private fun gravelSettle(rng: Rng): FloatArray {
        val env = { t: Double -> if (t < 0.05) t / 0.05 else exp(-(t - 0.05) / 0.45) }
        val out = grains(rng, 1.6, perSecond = 900.0, env = env, lo = 800.0, hi = 5000.0)
        for (i in out.indices) out[i] *= 0.35f
        return out
    }

    // ------------------------------------------------------------------ water

    /** One air bubble: a short sine whose pitch rises as it decays. */
    private fun bubble(rng: Rng, f0: Double): FloatArray {
        val t60 = (0.045 * (900.0 / f0).pow(0.7)).coerceIn(0.015, 0.12)
        val rise = rng.range(1.0, 3.0)
        val b = Synth.tone(t60 * 1.2, { t -> f0 * (1.0 + rise * t / t60) })
        return Synth.shape(b, Synth.hit(0.002, t60))
    }

    /** Water pushed by a hand: a swelling slosh, then bubbles. */
    private fun water(rng: Rng, seconds: Double, bubbles: Int, top: Double, gain: Double): FloatArray {
        val peakAt = seconds * 0.32
        val env = Synth.swell(peakAt, seconds)
        val bottom = 220.0
        // The slosh: noise through a resonant low-pass that opens as the wave rises and closes as it falls.
        val slosh = Synth.svf(Synth.noise(seconds, rng), Synth.FilterMode.LOW, q = 1.6) { t ->
            bottom * (top / bottom).pow(env(t))
        }
        Synth.shape(slosh, env)
        val body = Synth.svf(Synth.noise(seconds, rng), Synth.FilterMode.BAND, q = 0.8) { t -> 500.0 + 600.0 * env(t) }
        Synth.shape(body, env)
        Synth.mix(slosh, body, gain = 0.5f)
        val out = Synth.silence(seconds + 0.2)
        Synth.mix(out, slosh, gain = 0.7f)
        repeat(bubbles) {
            // Most bubbles come as the wave breaks, a few trail after.
            val at = (peakAt * 0.6 + (seconds - peakAt * 0.6) * rng.unit().pow(1.6)).coerceAtMost(seconds)
            val f0 = 380.0 * (2200.0 / 380.0).pow(rng.unit())
            val level = 0.18 * rng.range(0.3, 1.0) * (1.0 - 0.6 * (at / seconds))
            Synth.mix(out, bubble(rng, f0), at, level.toFloat())
        }
        val wet = Synth.reverb(out, 0.6, size = 0.55, damp = 0.5, wet = 0.16)
        return Synth.finish(wet, gain)
    }

    // ------------------------------------------------------------------ bowls and bamboo

    /**
     * A struck singing bowl at [freq]: inharmonic partials, each a pair slightly detuned so it
     * slowly beats, ringing for [seconds].
     */
    private fun bowl(rng: Rng, freq: Double, seconds: Double, peak: Double): FloatArray {
        val ratios = doubleArrayOf(1.0, 2.71, 5.15, 8.39, 12.3)
        val amps = doubleArrayOf(1.0, 0.55, 0.28, 0.14, 0.06)
        val modes = ArrayList<Mode>()
        for (i in ratios.indices) {
            val f = freq * ratios[i]
            val t60 = seconds * (1.0 / (1 + 0.8 * i))
            val beat = 0.6 + 0.5 * i
            modes += Mode(f, t60, amps[i] * 0.55)
            modes += Mode(f + beat, t60, amps[i] * 0.45)
        }
        val ring = Synth.strike(modes, seconds, rng, attack = 0.002)
        val mallet = Synth.shape(Synth.lowpass(Synth.noise(0.02, rng), 2500.0), Synth.hit(0.001, 0.012))
        Synth.mix(ring, mallet, gain = 0.25f)
        return Synth.finish(Synth.reverb(ring, 1.0, size = 0.75, damp = 0.4, wet = 0.2), peak)
    }

    /** T-spin: a bamboo water knocker tipping and striking its stone, then a trickle. */
    private fun bambooKnocker(rng: Rng): FloatArray {
        val modes = listOf(
            Mode(415.0, 0.16, 1.0),
            Mode(1185.0, 0.10, 0.55),
            Mode(2330.0, 0.06, 0.35),
            Mode(3610.0, 0.035, 0.2),
            Mode(5020.0, 0.02, 0.1),
        )
        val kon = Synth.strike(modes, 0.4, rng, attack = 0.0003)
        Synth.mix(kon, stoneTick(rng, 0.7, 0.6, 0.05))
        val out = Synth.silence(1.0)
        Synth.mix(out, kon)
        repeat(10) {
            val at = 0.12 + rng.unit() * 0.55
            Synth.mix(out, bubble(rng, rng.range(900.0, 2100.0)), at, (0.08 * rng.range(0.4, 1.0)).toFloat())
        }
        return Synth.finish(Synth.reverb(out, 1.0, size = 0.8, damp = 0.4, wet = 0.24), 0.8)
    }
}
