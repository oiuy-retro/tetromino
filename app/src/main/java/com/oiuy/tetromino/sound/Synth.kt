package com.oiuy.tetromino.sound

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * A small offline synthesiser. Every sound in the game is made here from oscillators, filtered
 * noise and struck "modes" (decaying sine partials), so the app ships no recorded samples.
 * Pure Kotlin with no Android types, so it runs in plain unit tests.
 */
internal object Synth {
    const val SR = 44_100
    private const val TWO_PI = 2.0 * PI
    /** ln(1000): an amplitude falls by 60 dB after `t60` seconds when multiplied by exp(-this * t / t60). */
    private const val LN1000 = 6.907755

    fun samples(seconds: Double): Int = ceil(seconds * SR).toInt().coerceAtLeast(1)

    fun silence(seconds: Double) = FloatArray(samples(seconds))

    /** Add [src] into [dst] starting at [atSeconds], scaled by [gain]. Grows nothing: the tail is cut. */
    fun mix(dst: FloatArray, src: FloatArray, atSeconds: Double = 0.0, gain: Float = 1f) {
        val start = (atSeconds * SR).toInt()
        if (start >= dst.size) return
        val n = minOf(src.size, dst.size - start)
        for (i in 0 until n) dst[start + i] += src[i] * gain
    }

    /** A buffer long enough to hold every (offset, sound) pair, with them mixed in. */
    fun sequence(vararg parts: Pair<Double, FloatArray>, gain: Float = 1f): FloatArray {
        val len = parts.maxOf { (at, s) -> (at * SR).toInt() + s.size }
        val out = FloatArray(len)
        for ((at, s) in parts) mix(out, s, at, gain)
        return out
    }

    // ------------------------------------------------------------------ sources

    /** One partial of a struck object: frequency, time to fall 60 dB, and level. */
    data class Mode(val freq: Double, val t60: Double, val amp: Double)

    /**
     * A struck object as a sum of exponentially decaying partials ("modal synthesis").
     * [attack] is a tiny fade-in in seconds that softens (larger) or sharpens (smaller) the hit.
     */
    fun strike(modes: List<Mode>, seconds: Double, rng: Rng, attack: Double = 0.0004): FloatArray {
        val out = silence(seconds)
        for (m in modes) {
            if (m.freq <= 0.0 || m.freq >= SR / 2.0) continue
            val w = TWO_PI * m.freq / SR
            val decay = exp(-LN1000 / (m.t60 * SR))
            var a = m.amp
            var ph = rng.unit() * TWO_PI
            for (i in out.indices) {
                out[i] += (a * sin(ph)).toFloat()
                ph += w
                a *= decay
                if (a < 1e-5) break
            }
        }
        if (attack > 0.0) fadeIn(out, attack)
        return out
    }

    /**
     * The force of a short contact: a half-sine pulse lasting [contact] seconds. Hard materials
     * meeting touch for a few hundredths of a millisecond and sound bright; softer contacts last
     * longer and sound duller, which is how real knocks get their tone.
     */
    fun pulse(contact: Double, seconds: Double = 0.0): FloatArray {
        val n = (contact * SR).toInt().coerceAtLeast(1)
        val out = FloatArray(maxOf(n + 1, samples(seconds)))
        for (i in 0 until n) out[i] = sin(PI * (i + 0.5) / n).toFloat()
        return out
    }

    /**
     * Drive a bank of resonators (one per [modes] entry) with [excite], like an object being
     * struck by a real contact. Unlike [strike], the excitation's own spectrum sets how much of
     * each mode sounds, and each mode starts in step with the hit, so the result has a natural
     * attack. The output is [seconds] long.
     */
    fun resonate(excite: FloatArray, modes: List<Mode>, seconds: Double): FloatArray {
        val out = silence(seconds)
        for (m in modes) {
            if (m.freq <= 20.0 || m.freq >= SR * 0.45) continue
            val w = TWO_PI * m.freq / SR
            val r = exp(-LN1000 / (m.t60 * SR))
            val c1 = 2.0 * r * kotlin.math.cos(w)
            val c2 = -r * r
            val b = m.amp * sin(w)
            var y1 = 0.0
            var y2 = 0.0
            var quiet = 0
            for (i in out.indices) {
                val x = if (i < excite.size) excite[i].toDouble() else 0.0
                val y = b * x + c1 * y1 + c2 * y2
                y2 = y1; y1 = y
                out[i] += y.toFloat()
                if (i > excite.size && abs(y) < 1e-6 && abs(y2) < 1e-6) { if (++quiet > 64) break } else quiet = 0
            }
        }
        return out
    }

    /**
     * A natural-sounding set of [count] modes spread (log-uniformly, with jitter) between [lo] and
     * [hi] Hz. Each decays in t60 = [ringAt1k] * (1000 / f)^[damping] seconds, so higher partials
     * die sooner, as in wood and stone. Levels are random, which is what a real object's are.
     */
    fun modeCloud(rng: Rng, count: Int, lo: Double, hi: Double, ringAt1k: Double, damping: Double = 1.0, tilt: Double = 0.0): List<Mode> =
        List(count) { i ->
            val u = (i + rng.unit()) / count
            val f = lo * (hi / lo).pow(u)
            val t60 = ringAt1k * (1000.0 / f).pow(damping) * rng.range(0.7, 1.3)
            val amp = rng.range(0.25, 1.0) * (1000.0 / f).pow(tilt)
            Mode(f, t60, amp)
        }

    /** Pink-ish noise (about -3 dB per octave), softer and more natural than white. */
    fun pink(seconds: Double, rng: Rng): FloatArray {
        val out = FloatArray(samples(seconds))
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
        for (i in out.indices) {
            val w = rng.next().toDouble()
            b0 = 0.99765 * b0 + w * 0.0990460
            b1 = 0.96300 * b1 + w * 0.2965164
            b2 = 0.57000 * b2 + w * 1.0526913
            out[i] = ((b0 + b1 + b2 + w * 0.1848) * 0.25).toFloat()
        }
        return out
    }

    /** White noise in -1..1. */
    fun noise(seconds: Double, rng: Rng): FloatArray = FloatArray(samples(seconds)) { rng.next() }

    /**
     * A sine (or [shape]d) tone whose frequency follows [freq] (Hz as a function of seconds).
     * The phase is accumulated, so sweeps are smooth.
     */
    fun tone(seconds: Double, freq: (Double) -> Double, shape: (Double) -> Double = ::sinOf): FloatArray {
        val out = silence(seconds)
        var ph = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / SR
            out[i] = shape(ph).toFloat()
            ph += TWO_PI * freq(t) / SR
            if (ph > TWO_PI) ph -= TWO_PI
        }
        return out
    }

    fun sinOf(ph: Double): Double = sin(ph)

    /**
     * Two-operator FM: a modulator at [ratio] times the carrier frequency, with modulation depth
     * [index] (radians) over time, and optional modulator self-[feedback] (0..1.5). This is the
     * family of sound the classic FM arcade sound chips made.
     */
    fun fm(
        seconds: Double,
        freq: (Double) -> Double,
        ratio: Double,
        index: (Double) -> Double,
        feedback: Double = 0.0,
        detune: Double = 0.0,
    ): FloatArray {
        val out = silence(seconds)
        var pc = 0.0
        var pm = 0.0
        var prev1 = 0.0
        var prev2 = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / SR
            val f = freq(t)
            val fb = feedback * (prev1 + prev2) * 0.5
            val mod = sin(pm + fb)
            prev2 = prev1; prev1 = mod
            out[i] = sin(pc + index(t) * mod).toFloat()
            pc += TWO_PI * f / SR
            pm += TWO_PI * (f * ratio + detune) / SR
            if (pc > TWO_PI) pc -= TWO_PI
            if (pm > TWO_PI) pm -= TWO_PI
        }
        return out
    }

    // ------------------------------------------------------------------ shaping

    /** Multiply by an envelope given as a function of seconds. */
    fun shape(x: FloatArray, env: (Double) -> Double): FloatArray {
        for (i in x.indices) x[i] = (x[i] * env(i.toDouble() / SR)).toFloat()
        return x
    }

    /** Envelope: linear rise over [attack], then a fall of 60 dB over [t60]. */
    fun hit(attack: Double, t60: Double): (Double) -> Double = { t ->
        if (t < attack) t / attack else exp(-LN1000 * (t - attack) / t60)
    }

    /** Envelope: rise over [attack], hold flat to [hold], then fall linearly to 0 by [end]. */
    fun gate(attack: Double, hold: Double, end: Double): (Double) -> Double = { t ->
        when {
            t < attack -> t / attack
            t < hold -> 1.0
            t < end -> 1.0 - (t - hold) / (end - hold)
            else -> 0.0
        }
    }

    /** Raised-cosine swell from 0 up to 1 at [peak] and back to 0 at [end]. Good for strokes and waves. */
    fun swell(peak: Double, end: Double): (Double) -> Double = { t ->
        when {
            t <= 0.0 || t >= end -> 0.0
            t < peak -> 0.5 - 0.5 * kotlin.math.cos(PI * t / peak)
            else -> 0.5 + 0.5 * kotlin.math.cos(PI * (t - peak) / (end - peak))
        }
    }

    fun fadeIn(x: FloatArray, seconds: Double) {
        val n = minOf(x.size, (seconds * SR).toInt().coerceAtLeast(1))
        for (i in 0 until n) x[i] *= i.toFloat() / n
    }

    fun fadeOut(x: FloatArray, seconds: Double) {
        val n = minOf(x.size, (seconds * SR).toInt().coerceAtLeast(1))
        for (i in 0 until n) x[x.size - 1 - i] *= i.toFloat() / n
    }

    // ------------------------------------------------------------------ filters

    /**
     * State-variable filter (topology-preserving form). [cutoff] may change over time.
     * Returns low-pass, band-pass (unity peak) or high-pass by [mode].
     */
    fun svf(x: FloatArray, mode: FilterMode, q: Double = 0.707, cutoff: (Double) -> Double): FloatArray {
        val out = FloatArray(x.size)
        var ic1 = 0.0
        var ic2 = 0.0
        val k = 1.0 / q
        for (i in x.indices) {
            val fc = cutoff(i.toDouble() / SR).coerceIn(10.0, SR * 0.45)
            val g = tan(PI * fc / SR)
            val a1 = 1.0 / (1.0 + g * (g + k))
            val a2 = g * a1
            val a3 = g * a2
            val v0 = x[i].toDouble()
            val v3 = v0 - ic2
            val v1 = a1 * ic1 + a2 * v3
            val v2 = ic2 + a2 * ic1 + a3 * v3
            ic1 = 2 * v1 - ic1
            ic2 = 2 * v2 - ic2
            out[i] = when (mode) {
                FilterMode.LOW -> v2
                FilterMode.BAND -> k * v1
                FilterMode.HIGH -> v0 - k * v1 - v2
            }.toFloat()
        }
        return out
    }

    enum class FilterMode { LOW, BAND, HIGH }

    fun lowpass(x: FloatArray, hz: Double, q: Double = 0.707) = svf(x, FilterMode.LOW, q) { hz }
    fun highpass(x: FloatArray, hz: Double, q: Double = 0.707) = svf(x, FilterMode.HIGH, q) { hz }
    fun bandpass(x: FloatArray, hz: Double, q: Double) = svf(x, FilterMode.BAND, q) { hz }

    /**
     * A small Schroeder/Freeverb-style room: eight damped combs into four all-passes. The result
     * is [x] plus [seconds] of tail, with [wet] of the room mixed over the dry sound.
     */
    fun reverb(x: FloatArray, seconds: Double, size: Double = 0.6, damp: Double = 0.4, wet: Double = 0.25): FloatArray {
        val out = FloatArray(x.size + samples(seconds))
        val combLens = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        val apLens = intArrayOf(556, 441, 341, 225)
        val scale = 0.6 + 0.6 * size
        val combs = combLens.map { FloatArray((it * scale).toInt()) }
        val combIdx = IntArray(combs.size)
        val combStore = FloatArray(combs.size)
        val aps = apLens.map { FloatArray(it) }
        val apIdx = IntArray(aps.size)
        val feedback = (0.7 + 0.28 * size).toFloat()
        val d = damp.toFloat()
        for (i in out.indices) {
            val input = (if (i < x.size) x[i] else 0f) * 0.015f
            var acc = 0f
            for (c in combs.indices) {
                val buf = combs[c]
                val y = buf[combIdx[c]]
                combStore[c] = y * (1 - d) + combStore[c] * d
                buf[combIdx[c]] = input + combStore[c] * feedback
                if (++combIdx[c] >= buf.size) combIdx[c] = 0
                acc += y
            }
            for (a in aps.indices) {
                val buf = aps[a]
                val b = buf[apIdx[a]]
                val y = -acc + b
                buf[apIdx[a]] = acc + b * 0.5f
                if (++apIdx[a] >= buf.size) apIdx[a] = 0
                acc = y
            }
            val dry = if (i < x.size) x[i] else 0f
            out[i] = dry + acc * wet.toFloat()
        }
        return out
    }

    // ------------------------------------------------------------------ finishing

    fun peak(x: FloatArray): Float = x.maxOfOrNull { abs(it) } ?: 0f

    /** Every finished sound peaks at or below this: -12 dBFS, leaving room for several to overlap. */
    const val PEAK_CEILING = 0.25f

    /** Small phone speakers can't move air below about this; energy under it only makes them distort. */
    const val SPEAKER_HIGH_PASS = 130.0

    /** Short-term loudness (RMS over [LOUDNESS_WINDOW]) that a sound with weight 0.8 is matched to. */
    const val TARGET_LOUDNESS = 0.065

    const val LOUDNESS_WINDOW = 0.05

    /**
     * Short-term loudness: the RMS of the loudest [LOUDNESS_WINDOW]-second stretch. Sounds are
     * matched on this rather than on their peaks, so a click and a chord sound about as loud.
     */
    fun loudness(x: FloatArray): Double {
        val w = samples(LOUDNESS_WINDOW).coerceAtMost(x.size).coerceAtLeast(1)
        val hop = (w / 5).coerceAtLeast(1)
        var sum = 0.0
        for (i in 0 until w) sum += x[i].toDouble() * x[i]
        var best = sum
        var i = 0
        while (i + w + hop <= x.size) {
            for (j in 0 until hop) {
                val out = x[i + j].toDouble()
                val inn = x[i + w + j].toDouble()
                sum += inn * inn - out * out
            }
            i += hop
            if (sum > best) best = sum
        }
        return kotlin.math.sqrt(best.coerceAtLeast(0.0) / w)
    }

    /**
     * Ready a sound for playback. Every soundscape goes through here, so this is where the game
     * protects small speakers and keeps headroom:
     * - a steep high-pass at [SPEAKER_HIGH_PASS] removes sub-bass (and DC) that phone speakers
     *   only distort on;
     * - the sound is matched by loudness, not peak: [weight] (about 0.3 to 1; 0.8 is a normal
     *   sound) scales [TARGET_LOUDNESS];
     * - the peak is then capped at [PEAK_CEILING] (-12 dBFS), so several sounds can play at once
     *   without the sum clipping;
     * - trailing near-silence is cut and short fades are added so nothing clicks.
     */
    fun finish(x: FloatArray, weight: Double = 0.8): FloatArray {
        val hp = highpass(highpass(x, SPEAKER_HIGH_PASS), SPEAKER_HIGH_PASS)
        val p = peak(hp)
        if (p <= 0f) return hp.copyOf(minOf(hp.size, samples(0.02)))
        for (i in hp.indices) hp[i] /= p
        // Trim below about -70 dB of the sound's own peak, keeping 20 ms of tail.
        var end = hp.size
        while (end > 1 && abs(hp[end - 1]) < 3e-4f) end--
        end = minOf(hp.size, end + samples(0.02))
        val out = hp.copyOf(end)
        fadeIn(out, 0.0001)
        fadeOut(out, 0.008)
        val loud = loudness(out)
        var gain = if (loud > 1e-9) TARGET_LOUDNESS * (weight / 0.8) / loud else 1.0
        val outPeak = peak(out)
        if (outPeak * gain > PEAK_CEILING) gain = PEAK_CEILING / outPeak.toDouble()
        val g = gain.toFloat()
        for (i in out.indices) out[i] *= g
        return out
    }

    // ------------------------------------------------------------------ music helpers

    /** Frequency of a MIDI note number (69 = A4 = 440 Hz). */
    fun midi(note: Double): Double = 440.0 * 2.0.pow((note - 69.0) / 12.0)

    fun db(decibels: Double): Double = 10.0.pow(decibels / 20.0)

    /** Exponential glide from [from] to [to] Hz with time constant [tau] seconds. */
    fun glide(from: Double, to: Double, tau: Double): (Double) -> Double = { t -> to + (from - to) * exp(-t / tau) }

    /** Exponential interpolation from [from] to [to] across [seconds] (then holds [to]). */
    fun expRamp(from: Double, to: Double, seconds: Double): (Double) -> Double = { t ->
        val u = (t / seconds).coerceIn(0.0, 1.0)
        from * exp(ln(to / from) * u)
    }
}

/** Small, fast, seeded noise source so every render is identical. */
internal class Rng(seed: Long) {
    private var s = seed * -7046029254386353131L + 0x2545F4914F6CDD1DL

    private fun bits(): Long {
        s = s xor (s shl 13)
        s = s xor (s ushr 7)
        s = s xor (s shl 17)
        return s
    }

    /** Uniform in [0, 1). */
    fun unit(): Double = (bits() ushr 11).toDouble() / (1L shl 53).toDouble()

    /** Uniform in [-1, 1). */
    fun next(): Float = (unit() * 2.0 - 1.0).toFloat()

    fun range(lo: Double, hi: Double): Double = lo + (hi - lo) * unit()
}
