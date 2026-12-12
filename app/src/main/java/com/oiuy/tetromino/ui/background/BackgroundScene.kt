package com.oiuy.tetromino.ui.background

import com.oiuy.tetromino.game.GameEvent
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Outline of a background shape. [sides] 0 is a circle; [star] uses alternating radii. */
enum class ShapeKind(val sides: Int, val star: Boolean = false, val angleOffsetDeg: Float = 0f) {
    CIRCLE(0),
    TRIANGLE(3, angleOffsetDeg = -90f),
    SQUARE(4, angleOffsetDeg = 45f),
    DIAMOND(4),
    PENTAGON(5, angleOffsetDeg = -90f),
    HEXAGON(6),
    STAR(5, star = true, angleOffsetDeg = -90f),
}

/**
 * Rotation kick given to every background shape on a line clear.
 *
 * Each shape spins with an angular velocity that decays exponentially (an ease-out). Starting
 * at `v0 = total * DECAY` it turns exactly `total` degrees in the end, about 95% of it in the
 * first second.
 */
object RotationImpulse {
    /** Exponential decay rate of the spin, per second. */
    const val DECAY = 3.0

    /** Total extra turn in degrees for a clear of [lines] rows (more rows, bigger turn). */
    fun totalDegrees(lines: Int): Double = when (lines.coerceIn(0, 4)) {
        0 -> 0.0
        1 -> 50.0
        2 -> 85.0
        3 -> 125.0
        else -> 180.0
    }

    /**
     * Initial angular velocity (degrees per second) for one shape.
     * [clockwise] picks the direction; [variation] in 0..1 scales the turn by 0.8x to 1.2x.
     */
    fun initialVelocity(lines: Int, clockwise: Boolean, variation: Double): Double {
        val v = totalDegrees(lines) * (0.8 + 0.4 * variation.coerceIn(0.0, 1.0)) * DECAY
        return if (clockwise) v else -v
    }

    /** Degrees turned during [dt] seconds by a spin of [velocity], with exact integration. */
    fun turned(velocity: Double, dt: Double): Double = velocity * (1.0 - exp(-DECAY * dt)) / DECAY

    /** Spin left after [dt] seconds. */
    fun decayed(velocity: Double, dt: Double): Double = velocity * exp(-DECAY * dt)
}

/**
 * Timing of the rainbow wave that sweeps up the screen on a line clear. Positions are in
 * screen fractions: the band's center starts half a band below the bottom edge and ends half
 * a band above the top edge, so it enters and leaves smoothly.
 */
object WaveTiming {
    /** Band height as a fraction of the screen height. */
    const val BAND_FRACTION = 0.42f

    /** Seconds the sweep takes: 0.93 s for a single up to 1.17 s for a Tetris. */
    fun duration(lines: Int): Double = 0.85 + 0.08 * lines.coerceIn(1, 4)

    /** Peak brightness of the wave (0..1): very bright for every clear, full for a Tetris. */
    fun intensity(lines: Int): Float = 0.85f + 0.05f * (lines.coerceIn(1, 4) - 1)

    /** Eased 0..1 travel progress (gentle start and finish). */
    fun progress(elapsed: Double, duration: Double): Double {
        if (duration <= 0.0) return 1.0
        val t = (elapsed / duration).coerceIn(0.0, 1.0)
        // Ease-in-out sine, mixed with linear so the middle stays quick.
        val eased = 0.5 - 0.5 * kotlin.math.cos(PI * t)
        return 0.6 * eased + 0.4 * t
    }

    /** Y of the band center in pixels for a screen [height]. Starts below the screen, ends above it. */
    fun bandCenterY(elapsed: Double, duration: Double, height: Float): Float {
        val band = BAND_FRACTION * height
        val p = progress(elapsed, duration).toFloat()
        return height + band / 2f - p * (height + band)
    }

    /** 0..1 opacity: fades in over the first 8%, out over the last 15%. */
    fun alpha(elapsed: Double, duration: Double): Float {
        if (duration <= 0.0 || elapsed < 0.0 || elapsed >= duration) return 0f
        val t = elapsed / duration
        val a = when {
            t < 0.08 -> t / 0.08
            t > 0.85 -> (1.0 - t) / 0.15
            else -> 1.0
        }
        return a.toFloat().coerceIn(0f, 1f)
    }

    fun finished(elapsed: Double, duration: Double): Boolean = elapsed >= duration
}

/**
 * The far-background "plane": a handful of dim shapes that pulse slowly and react to game
 * events. Pure state with no Android dependencies, so it is unit-testable; the composable
 * [BackgroundSceneCanvas] only reads it. All per-shape state lives in primitive arrays so
 * [advance] and drawing do not allocate.
 *
 * The scene only moves when [advance] is called: the game screen calls it every frame except
 * while paused, so pause freezes it and a stalled frame clock simply holds it in place.
 */
class BackgroundScene(
    random: Random = Random.Default,
    val count: Int = random.nextInt(MIN_SHAPES, MAX_SHAPES + 1),
) {
    private val rng = random

    val kinds: Array<ShapeKind>
    /** Center in screen fractions (0..1). */
    val x = FloatArray(count)
    val y = FloatArray(count)
    /** Radius as a fraction of the screen's smaller side, before pulsing. */
    val radius = FloatArray(count)
    /** 0.35 (far) .. 1 (near): scales size, brightness, drift and spin. Sorted far to near. */
    val depth = FloatArray(count)
    val hue = FloatArray(count)
    private val pulsePeriod = FloatArray(count)
    private val pulsePhase = FloatArray(count)
    private val pulseAmp = FloatArray(count)
    private val driftPhase = FloatArray(count)
    /** Current rotation in degrees and spin in degrees per second. */
    val rotation = DoubleArray(count)
    val spin = DoubleArray(count)

    /** Seconds of unpaused scene time. */
    var time = 0.0
        private set

    // Rainbow waves in flight (a few can overlap after quick clears).
    val waveElapsed = DoubleArray(MAX_WAVES)
    val waveDuration = DoubleArray(MAX_WAVES)
    val waveLines = IntArray(MAX_WAVES)
    val waveActive = BooleanArray(MAX_WAVES)

    init {
        val order = (0 until count).map { rng.nextFloat() * 0.65f + 0.35f }.sorted()
        val all = ShapeKind.entries
        kinds = Array(count) { all[rng.nextInt(all.size)] }
        for (i in 0 until count) {
            depth[i] = order[i]
            // Most shapes sit toward the sides and bottom so they peek out around the playfield.
            x[i] = if (rng.nextFloat() < 0.6f) {
                if (rng.nextBoolean()) rng.nextFloat() * 0.18f else 0.82f + rng.nextFloat() * 0.18f
            } else {
                rng.nextFloat()
            }
            y[i] = rng.nextFloat()
            radius[i] = 0.09f + rng.nextFloat() * 0.15f
            hue[i] = rng.nextFloat() * 360f
            pulsePeriod[i] = 3f + rng.nextFloat() * 5f
            pulsePhase[i] = rng.nextFloat() * (2f * PI.toFloat())
            pulseAmp[i] = 0.10f + rng.nextFloat() * 0.16f
            driftPhase[i] = rng.nextFloat() * (2f * PI.toFloat())
            rotation[i] = rng.nextDouble() * 360.0
        }
    }

    /** Current size multiplier for shape [i]: slow grow and shrink around 1. */
    fun pulseScale(i: Int): Float =
        1f + pulseAmp[i] * sin((2.0 * PI * time / pulsePeriod[i] + pulsePhase[i]).toFloat())

    /** Small slow drift in screen fractions; nearer shapes drift more (parallax). */
    fun driftX(i: Int): Float = DRIFT * depth[i] * sin((time * 0.11 + driftPhase[i]).toFloat())
    fun driftY(i: Int): Float = DRIFT * 0.6f * depth[i] * sin((time * 0.07 + driftPhase[i] * 1.3).toFloat())

    /** Advance by [dt] seconds of unpaused time. */
    fun advance(dt: Double) {
        if (dt <= 0.0) return
        time += dt
        for (i in 0 until count) {
            val v = spin[i]
            if (v != 0.0) {
                rotation[i] = (rotation[i] + RotationImpulse.turned(v, dt)) % 360.0
                val next = RotationImpulse.decayed(v, dt)
                spin[i] = if (kotlin.math.abs(next) < 0.05) 0.0 else next
            }
        }
        for (w in 0 until MAX_WAVES) {
            if (!waveActive[w]) continue
            waveElapsed[w] += dt
            if (WaveTiming.finished(waveElapsed[w], waveDuration[w])) waveActive[w] = false
        }
    }

    /** React to a game event. New reactions for new event kinds go here. */
    fun onEvent(event: GameEvent) {
        when (event) {
            is GameEvent.LinesCleared -> onLinesCleared(event.lines)
        }
    }

    private fun onLinesCleared(lines: Int) {
        if (lines <= 0) return
        for (i in 0 until count) {
            val v = RotationImpulse.initialVelocity(lines, rng.nextBoolean(), rng.nextDouble())
            spin[i] += v * (0.75 + 0.25 * depth[i])
        }
        startWave(lines)
    }

    private fun startWave(lines: Int) {
        var slot = -1
        for (w in 0 until MAX_WAVES) if (!waveActive[w]) { slot = w; break }
        if (slot < 0) {
            // Replace the oldest wave.
            slot = 0
            for (w in 1 until MAX_WAVES) if (waveElapsed[w] > waveElapsed[slot]) slot = w
        }
        waveActive[slot] = true
        waveElapsed[slot] = 0.0
        waveDuration[slot] = WaveTiming.duration(lines)
        waveLines[slot] = lines
    }

    val activeWaves: Int get() = waveActive.count { it }

    companion object {
        const val MIN_SHAPES = 9
        const val MAX_SHAPES = 13
        const val MAX_WAVES = 3
        /** Maximum drift in screen fractions for the nearest shapes. */
        const val DRIFT = 0.025f
    }
}
