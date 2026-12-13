package com.oiuy.tetromino.sound

import com.oiuy.tetromino.sound.Synth.Mode
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zen: go stones on a thick wooden board in a garden pavilion.
 *
 * Everything here is modelled on how the real things make sound. A knock is a brief contact
 * force (shorter for hard materials) ringing a bank of resonators whose frequencies, levels and
 * decay times follow the material: a dense spread of wooden modes that die faster the higher they
 * are, or the short bright ring of stone. Each sound has several takes struck in slightly
 * different places, and the player varies pitch and level on top, so no two plays are the same.
 *
 * Soft drop is two stones clacking, a hard drop is a stone placed firmly on the board, line
 * clears are gravel being raked (1 and 2 lines) or a gust of wind through leaves (3 and 4 lines),
 * and the bigger moments are singing bowls and a bamboo water knocker.
 */
internal object ZenVoices : Voices {
    override fun variants(id: SoundId): Int = when (id) {
        SoundId.MOVE, SoundId.ROTATE, SoundId.SOFT_DROP, SoundId.LOCK, SoundId.HARD_DROP -> 6
        SoundId.HOLD, SoundId.CLEAR_1, SoundId.CLEAR_2, SoundId.CLEAR_3, SoundId.CLEAR_4 -> 3
        else -> 1
    }

    override fun pitchJitter(id: SoundId): Float = when (id) {
        SoundId.MOVE, SoundId.SOFT_DROP, SoundId.HOLD -> 0.04f
        SoundId.ROTATE, SoundId.LOCK, SoundId.HARD_DROP -> 0.02f
        SoundId.CLEAR_1, SoundId.CLEAR_2, SoundId.CLEAR_3, SoundId.CLEAR_4 -> 0.03f
        else -> 0f
    }

    override fun volumeJitter(id: SoundId): Float = when (id) {
        SoundId.MOVE, SoundId.SOFT_DROP, SoundId.ROTATE -> 0.3f
        SoundId.LOCK, SoundId.HARD_DROP, SoundId.HOLD -> 0.2f
        else -> 0.1f
    }

    override fun render(id: SoundId, variant: Int): FloatArray {
        val rng = Rng(1000L * id.ordinal + 31L * variant + 7)
        return when (id) {
            SoundId.MOVE -> stoneSlide(rng)
            SoundId.ROTATE -> fingerTap(rng)
            SoundId.SOFT_DROP -> stonesClack(rng)
            SoundId.LOCK -> stoneOnBoard(rng, firm = false)
            SoundId.HARD_DROP -> stoneOnBoard(rng, firm = true)
            SoundId.HOLD -> bowlOfStones(rng)
            SoundId.CLEAR_1 -> gravelRake(rng, strokes = 1)
            SoundId.CLEAR_2 -> gravelRake(rng, strokes = 2)
            SoundId.CLEAR_3 -> windInLeaves(rng, seconds = 1.4, leaves = 1.0, peak = 0.7)
            SoundId.CLEAR_4 -> windInLeaves(rng, seconds = 2.1, leaves = 1.6, peak = 0.78)
            SoundId.TSPIN -> bambooKnocker(rng)
            SoundId.COMBO -> Synth.finish(bowl(rng, Synth.midi(79.0), seconds = 1.8), 0.5)
            SoundId.LEVEL_UP -> Synth.finish(
                Synth.sequence(
                    0.0 to bowl(rng, Synth.midi(67.0), 3.0),
                    0.24 to bowl(rng, Synth.midi(74.0), 2.8).also { scale(it, 0.7) },
                ),
                0.45,
            )
            SoundId.GAME_OVER -> Synth.finish(
                Synth.sequence(
                    0.0 to bowl(rng, Synth.midi(48.0), 4.2),
                    0.5 to gravelSettle(rng).also { scale(it, 0.5) },
                ),
                0.5,
            )
        }
    }

    // ------------------------------------------------------------------ materials

    /**
     * The board: a thick block of wood. Its mode frequencies are fixed (it is the same board every
     * time); where a stone lands only changes how much each one sounds.
     */
    private val boardModes: List<Mode> by lazy {
        Synth.modeCloud(Rng(424_242), count = 40, lo = 320.0, hi = 5200.0, ringAt1k = 0.09, damping = 0.9, tilt = -0.5)
    }

    /** Two go stones: slate and shell, small and hard, so they ring high and briefly. */
    private val stoneA: List<Mode> by lazy { Synth.modeCloud(Rng(77_001), 14, 2400.0, 12_500.0, ringAt1k = 0.3, damping = 1.0) }
    private val stoneB: List<Mode> by lazy { Synth.modeCloud(Rng(77_002), 14, 2700.0, 13_000.0, ringAt1k = 0.26, damping = 1.0) }

    /** The same object struck somewhere else: each mode's level changes, its pitch barely. */
    private fun struckAt(rng: Rng, modes: List<Mode>, spread: Double = 0.6): List<Mode> = modes.map {
        it.copy(freq = it.freq * rng.range(0.996, 1.004), amp = it.amp * rng.range(1.0 - spread, 1.0 + spread * 0.5))
    }

    /** One stone touching another. [force] scales it; a shorter [contact] is a sharper click. */
    private fun clack(rng: Rng, force: Double, contact: Double): FloatArray {
        val hit = Synth.pulse(contact)
        val a = Synth.resonate(hit, struckAt(rng, stoneA), 0.09)
        val b = Synth.resonate(hit, struckAt(rng, stoneB), 0.09)
        Synth.mix(a, b, gain = rng.range(0.6, 1.0).toFloat())
        scale(a, force)
        return a
    }

    // ------------------------------------------------------------------ stones and wood

    /** Soft drop: two stones knocked together in the hand, often with a small second touch. */
    private fun stonesClack(rng: Rng): FloatArray {
        val out = Synth.silence(0.16)
        Synth.mix(out, clack(rng, 1.0, rng.range(0.00004, 0.00007)))
        if (rng.unit() < 0.7) {
            Synth.mix(out, clack(rng, rng.range(0.15, 0.35), rng.range(0.00005, 0.00009)), rng.range(0.016, 0.03))
        }
        return Synth.finish(pavilion(rng, Synth.lowpass(out, 9000.0), wet = 0.06), 0.8)
    }

    /**
     * A stone put down on the board. [firm] is the decisive move: a crisp click and the board's
     * short, woody answer, with no boom. Without it, a lighter placing.
     */
    private fun stoneOnBoard(rng: Rng, firm: Boolean): FloatArray {
        val seconds = if (firm) 0.4 else 0.26
        val contact = if (firm) rng.range(0.00014, 0.0002) else rng.range(0.00025, 0.00035)
        val board = Synth.resonate(Synth.pulse(contact), struckAt(rng, boardModes), seconds)
        // The stone's own click, heard over the board.
        val stone = Synth.resonate(Synth.pulse(contact * 0.5), struckAt(rng, stoneA), 0.08)
        Synth.mix(board, stone, gain = ((if (firm) 0.3 else 0.15) * rmsRatio(board, stone)).toFloat())
        val softened = Synth.lowpass(board, if (firm) 7000.0 else 5500.0)
        return Synth.finish(pavilion(rng, softened, wet = if (firm) 0.1 else 0.07), if (firm) 0.6 else 0.55)
    }

    /** Rotate: a fingertip turning the stone, which taps the board lightly. */
    private fun fingerTap(rng: Rng): FloatArray {
        val board = Synth.resonate(Synth.pulse(rng.range(0.0005, 0.0008)), struckAt(rng, boardModes, 0.8), 0.16)
        val stone = Synth.resonate(Synth.pulse(0.00008), struckAt(rng, stoneB), 0.05)
        Synth.mix(board, stone, gain = (0.08 * rmsRatio(board, stone)).toFloat())
        return Synth.finish(pavilion(rng, Synth.lowpass(board, 4500.0), wet = 0.05), 0.5)
    }

    /** Move: a stone pushed a short way across the wood, a dry little rasp. */
    private fun stoneSlide(rng: Rng): FloatArray {
        val seconds = rng.range(0.05, 0.075)
        val length = seconds + 0.04
        // Stick-slip: a run of tiny catches, each nudging the board and the stone.
        val excite = Synth.silence(length)
        val env = Synth.swell(seconds * 0.35, seconds)
        val wobble = rng.range(0.0, 6.28)
        var t = 0.0
        while (t < seconds) {
            val a = env(t) * rng.range(0.2, 1.0) * (0.75 + 0.25 * sin(wobble + 90.0 * t))
            Synth.mix(excite, Synth.pulse(rng.range(0.00005, 0.0001)), t, a.toFloat())
            t += rng.range(0.0012, 0.0035)
        }
        val board = Synth.resonate(excite, struckAt(rng, boardModes.filter { it.freq > 700.0 }, 0.8), length)
        val stone = Synth.resonate(excite, struckAt(rng, stoneA), length)
        Synth.mix(board, stone, gain = (0.35 * rmsRatio(board, stone)).toFloat())
        val grit = Synth.shape(Synth.bandpass(Synth.pink(seconds, rng), 3200.0, 0.8), env)
        Synth.mix(board, grit, gain = (0.5 * rmsRatio(board, grit)).toFloat())
        return Synth.finish(Synth.lowpass(board, 6000.0), 0.4)
    }

    /** Hold: a hand dipping into a wooden bowl of stones, which shift against each other. */
    private fun bowlOfStones(rng: Rng): FloatArray {
        val out = Synth.silence(0.32)
        var t = 0.0
        var force = 1.0
        repeat(9) {
            Synth.mix(out, clack(rng, force * rng.range(0.4, 1.0), rng.range(0.00004, 0.0001)), t)
            t += rng.range(0.008, 0.03)
            force *= 0.8
        }
        // The wooden bowl answering underneath.
        val bowlModes = Synth.modeCloud(Rng(5150), 16, 380.0, 3000.0, ringAt1k = 0.05, damping = 0.8)
        val wood = Synth.resonate(Synth.pulse(0.0006), struckAt(rng, bowlModes), 0.12)
        Synth.mix(out, wood, gain = (0.4 * rmsRatio(out, wood)).toFloat())
        return Synth.finish(pavilion(rng, Synth.lowpass(out, 8000.0), wet = 0.06), 0.55)
    }

    // ------------------------------------------------------------------ gravel

    /**
     * Pebbles knocking: each collision is its own tiny stone ring (a few random high modes), at a
     * rate and loudness that follow [density] over time.
     */
    private fun pebbles(rng: Rng, seconds: Double, perSecond: Double, density: (Double) -> Double, lo: Double, hi: Double): FloatArray {
        val out = Synth.silence(seconds + 0.03)
        val dt = 1.0 / Synth.SR
        for (i in 0 until Synth.samples(seconds)) {
            val t = i * dt
            val d = density(t)
            if (d <= 0.0 || rng.unit() >= perSecond * dt * d) continue
            // Bigger pebbles are rarer, lower and louder.
            val size = rng.unit().pow(2.5)
            val f = hi * (lo / hi).pow(size) * rng.range(0.9, 1.1)
            val modes = List(3) { k ->
                val fk = f * (1.0 + k * rng.range(0.6, 1.4))
                Mode(fk, rng.range(0.004, 0.012) * (3000.0 / fk).pow(0.5), rng.range(0.3, 1.0) / (1 + k))
            }
            val tick = Synth.resonate(Synth.pulse(rng.range(0.00004, 0.00012)), modes, 0.025)
            Synth.mix(out, tick, t, (d * (0.25 + 0.75 * size) * rng.range(0.2, 1.0)).toFloat())
        }
        return out
    }

    /** One or two strokes of a wooden rake through gravel. */
    private fun gravelRake(rng: Rng, strokes: Int): FloatArray {
        val stroke = rng.range(0.48, 0.56)
        val gap = rng.range(0.32, 0.38)
        val out = Synth.silence(stroke + gap * (strokes - 1) + 0.06)
        for (s in 0 until strokes) {
            val swell = Synth.swell(stroke * rng.range(0.28, 0.38), stroke)
            // The tines catch and let go unevenly as the rake is pulled.
            val rate = rng.range(11.0, 16.0)
            val ph = rng.range(0.0, 6.28)
            val density = { t: Double -> swell(t) * (0.7 + 0.3 * sin(ph + 2 * Math.PI * rate * t)) }
            val stones = pebbles(rng, stroke, perSecond = 2400.0, density = density, lo = 1500.0, hi = 9500.0)
            // Gravel shifting under the rake: a soft, low crunch.
            val crunch = Synth.shape(Synth.lowpass(Synth.pink(stroke, rng), 900.0), density)
            Synth.mix(stones, crunch, gain = (0.35 * rmsRatio(stones, crunch)).toFloat())
            Synth.mix(out, stones, s * gap, if (s == 0) 1f else 0.8f)
        }
        return Synth.finish(pavilion(rng, Synth.lowpass(out, 8000.0), wet = 0.05), 0.75)
    }

    /** A few last pebbles sliding down after the game ends. */
    private fun gravelSettle(rng: Rng): FloatArray {
        val env = { t: Double -> if (t < 0.05) t / 0.05 else exp(-(t - 0.05) / 0.4) }
        return pebbles(rng, 1.4, perSecond = 700.0, density = env, lo = 1200.0, hi = 7000.0)
    }

    // ------------------------------------------------------------------ wind

    /**
     * A slow, smooth random wander around 0 (low-passed noise), for things that drift: the pitch
     * of the wind and the strength of a gust.
     */
    private fun drift(rng: Rng, seconds: Double, hz: Double): FloatArray {
        val x = Synth.lowpass(Synth.lowpass(Synth.noise(seconds, rng), hz), hz)
        val p = Synth.peak(x).coerceAtLeast(1e-6f)
        for (i in x.indices) x[i] /= p
        return x
    }

    /**
     * A gust of wind through a tree: the air's soft, wandering rush, and the leaves rustling,
     * which is many tiny dry flicks that come thicker as the gust peaks. [leaves] scales how much
     * rustle there is.
     */
    private fun windInLeaves(rng: Rng, seconds: Double, leaves: Double, peak: Double): FloatArray {
        val peakAt = seconds * rng.range(0.38, 0.48)
        val swell = Synth.swell(peakAt, seconds)
        val gustiness = drift(rng, seconds, 3.0)
        val gust = { t: Double ->
            val i = (t * Synth.SR).toInt().coerceIn(0, gustiness.lastIndex)
            (swell(t) * (0.8 + 0.2 * gustiness[i])).coerceAtLeast(0.0)
        }
        // The air: pink noise through a broad band-pass whose centre rises with the gust and wanders.
        val pitch = drift(rng, seconds, 1.5)
        val air = Synth.svf(Synth.pink(seconds, rng), Synth.FilterMode.BAND, q = 0.55) { t ->
            val i = (t * Synth.SR).toInt().coerceIn(0, pitch.lastIndex)
            (300.0 + 700.0 * gust(t)) * exp(0.25 * pitch[i])
        }
        Synth.shape(air, gust)
        val out = Synth.silence(seconds + 0.1)
        Synth.mix(out, Synth.lowpass(air, 2500.0))
        // The leaves: each flick is a few milliseconds of papery noise, high and dry.
        val flicks = Synth.silence(seconds + 0.02)
        val dt = 1.0 / Synth.SR
        val rate = 900.0 * leaves
        for (i in 0 until Synth.samples(seconds)) {
            val t = i * dt
            val g = gust(t)
            // Leaves only start to move once the wind has some strength.
            val stir = ((g - 0.15) / 0.85).coerceAtLeast(0.0).pow(1.5)
            if (stir <= 0.0 || rng.unit() >= rate * dt * stir) continue
            val len = rng.range(0.002, 0.007)
            val flick = Synth.shape(Synth.noise(len, rng), Synth.hit(len * 0.15, len))
            Synth.mix(flicks, flick, t, (stir * rng.range(0.1, 1.0).pow(1.5)).toFloat())
        }
        val rustle = Synth.lowpass(Synth.highpass(flicks, 1800.0), 7500.0)
        Synth.mix(out, rustle, gain = (0.55 * leaves.coerceAtMost(1.2) * rmsRatio(air, rustle)).toFloat())
        return Synth.finish(out, peak)
    }

    // ------------------------------------------------------------------ bowls and bamboo

    /**
     * A singing bowl at [freq], struck with a padded mallet: inharmonic partials, each a pair
     * slightly detuned so it slowly beats, ringing for [seconds].
     */
    private fun bowl(rng: Rng, freq: Double, seconds: Double): FloatArray {
        val ratios = doubleArrayOf(1.0, 2.71, 5.15, 8.39, 12.3)
        val amps = doubleArrayOf(1.0, 0.7, 0.35, 0.15, 0.06)
        val modes = ArrayList<Mode>()
        for (i in ratios.indices) {
            val f = freq * ratios[i] * rng.range(0.998, 1.002)
            val t60 = seconds / (1 + 0.8 * i)
            val beat = rng.range(0.4, 0.9) + 0.5 * i
            modes += Mode(f, t60, amps[i] * 0.55)
            modes += Mode(f + beat, t60, amps[i] * 0.45)
        }
        val ring = Synth.resonate(Synth.pulse(0.0015), modes, seconds)
        return Synth.reverb(ring, 0.9, size = 0.6, damp = 0.55, wet = 0.12)
    }

    /**
     * T-spin: a bamboo water knocker tipping to strike its stone ("kon"), then a softer knock as
     * it settles back.
     */
    private fun bambooKnocker(rng: Rng): FloatArray {
        val f = 415.0
        val modes = listOf(
            Mode(f, 0.16, 1.0),
            Mode(f * 2.86, 0.09, 0.5),
            Mode(f * 5.6, 0.05, 0.3),
            Mode(f * 8.7, 0.03, 0.15),
        ) + Synth.modeCloud(Rng(9090), 10, 900.0, 4500.0, ringAt1k = 0.05, damping = 0.8).map { it.copy(amp = it.amp * 0.25) }
        val kon = Synth.resonate(Synth.pulse(0.0003), modes, 0.45)
        val settle = Synth.resonate(Synth.pulse(0.0006), struckAt(rng, modes, 0.4), 0.3)
        val out = Synth.sequence(0.0 to kon, rng.range(0.3, 0.36) to settle.also { scale(it, 0.22 * rmsRatio(kon, it)) })
        return Synth.finish(pavilion(rng, Synth.lowpass(out, 6000.0), wet = 0.12), 0.65)
    }

    // ------------------------------------------------------------------ space and helpers

    /**
     * An open wooden pavilion: a handful of early reflections off the floor and posts, softened,
     * and only a trace of tail. Far drier than a hall, so knocks stay close and natural.
     */
    private fun pavilion(rng: Rng, x: FloatArray, wet: Double): FloatArray {
        val taps = doubleArrayOf(0.0061, 0.0097, 0.0143, 0.0189, 0.0262, 0.0347)
        val out = FloatArray(x.size + Synth.samples(0.25))
        x.copyInto(out)
        val soft = Synth.lowpass(x, 3500.0)
        for ((k, d) in taps.withIndex()) {
            val g = wet * 2.2 * 0.72.pow(k) * rng.range(0.8, 1.1)
            Synth.mix(out, soft, d, g.toFloat())
        }
        return Synth.reverb(out, 0.15, size = 0.3, damp = 0.7, wet = wet * 0.5)
    }

    private fun rms(x: FloatArray): Double {
        var s = 0.0
        for (v in x) s += v.toDouble() * v
        return sqrt(s / x.size.coerceAtLeast(1))
    }

    /** How much to scale [b] so its level matches [a]'s. */
    private fun rmsRatio(a: FloatArray, b: FloatArray): Double {
        val rb = rms(b)
        return if (rb < 1e-12) 0.0 else rms(a) / rb
    }

    private fun scale(x: FloatArray, g: Double) {
        for (i in x.indices) x[i] *= g.toFloat()
    }
}
