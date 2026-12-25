package com.oiuy.tetromino.ui.background

import com.oiuy.tetromino.game.ClearStrength
import com.oiuy.tetromino.game.GameEvent
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Outline of a background shape. [sides] 0 is a circle; [star] uses alternating radii. */
enum class ShapeKind(
    val sides: Int,
    val star: Boolean = false,
    val angleOffsetDeg: Float = 0f,
    /** Inner radius of a star's points, as a fraction of its outer radius. */
    val innerRatio: Float = 0.45f,
    /** A custom outline as x,y pairs in -1..1 (y down), used instead of [sides]. */
    val outline: FloatArray? = null,
) {
    CIRCLE(0),
    TRIANGLE(3, angleOffsetDeg = -90f),
    SQUARE(4, angleOffsetDeg = 45f),
    DIAMOND(4),
    PENTAGON(5, angleOffsetDeg = -90f),
    HEXAGON(6),
    OCTAGON(8, angleOffsetDeg = 22.5f),
    STAR(5, star = true, angleOffsetDeg = -90f),
    SPARKLE(4, star = true, angleOffsetDeg = -90f, innerRatio = 0.3f),
    CROSS(0, outline = cells(listOf(1 to 0, 0 to 1, 1 to 1, 2 to 1, 1 to 2), 3, 3)),
    BAR(0, outline = floatArrayOf(-1f, -0.25f, 1f, -0.25f, 1f, 0.25f, -1f, 0.25f)),
    TEE(0, outline = cells(listOf(0 to 0, 1 to 0, 2 to 0, 1 to 1), 3, 2)),
    ELL(0, outline = cells(listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2), 2, 3)),
    ZIG(0, outline = cells(listOf(1 to 0, 2 to 0, 0 to 1, 1 to 1), 3, 2)),
}

/**
 * Outline of a block shape made of unit squares ([w] by [h] cells), scaled to fit -1..1.
 * Traces the boundary edges of the cells into one closed polygon.
 */
private fun cells(filled: List<Pair<Int, Int>>, w: Int, h: Int): FloatArray {
    val set = filled.toSet()
    // Directed boundary edges, clockwise around each filled cell (y down).
    val next = HashMap<Pair<Int, Int>, Pair<Int, Int>>()
    for ((cx, cy) in filled) {
        if ((cx to cy - 1) !in set) next[cx to cy] = (cx + 1) to cy
        if ((cx + 1 to cy) !in set) next[(cx + 1) to cy] = (cx + 1) to (cy + 1)
        if ((cx to cy + 1) !in set) next[(cx + 1) to (cy + 1)] = cx to (cy + 1)
        if ((cx - 1 to cy) !in set) next[cx to (cy + 1)] = cx to cy
    }
    val start = next.keys.minWith(compareBy({ it.second }, { it.first }))
    val pts = ArrayList<Pair<Int, Int>>()
    var p = start
    do { pts += p; p = next.getValue(p) } while (p != start && pts.size <= next.size)
    val scale = 2f / maxOf(w, h)
    val out = FloatArray(pts.size * 2)
    for ((k, q) in pts.withIndex()) {
        out[2 * k] = (q.first - w / 2f) * scale
        out[2 * k + 1] = (q.second - h / 2f) * scale
    }
    return out
}

/**
 * The background's look for a level: which shapes appear and their colour range. Each level
 * gets the next theme, matching the playfield's tile era from [com.oiuy.tetromino.ui.TileStyle].
 */
data class BackgroundTheme(val kinds: List<ShapeKind>, val hueStart: Float, val hueSpan: Float, val saturation: Float)

object BackgroundThemes {
    /** One theme per [com.oiuy.tetromino.ui.TileStyle], in the same order. */
    val all: List<BackgroundTheme> = listOf(
        // Phosphor screens: soft green dots and squares.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.SQUARE), 105f, 45f, 0.55f),
        // Terminal: amber bars and squares.
        BackgroundTheme(listOf(ShapeKind.BAR, ShapeKind.SQUARE), 30f, 20f, 0.6f),
        // Vector neon: thin, sharp shapes in cyan and magenta.
        BackgroundTheme(listOf(ShapeKind.TRIANGLE, ShapeKind.DIAMOND, ShapeKind.STAR), 180f, 140f, 0.6f),
        // Teletext: chunky blocks in bold primaries.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.TEE, ShapeKind.ZIG), 0f, 360f, 0.7f),
        // Cabinet bevels: chunky polygons in warm colours.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.HEXAGON, ShapeKind.OCTAGON), 5f, 50f, 0.5f),
        // Raster CRT: glowing dots and hexagons in magenta and violet.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.HEXAGON), 270f, 60f, 0.55f),
        // 8-bit: falling blocks in every colour.
        BackgroundTheme(listOf(ShapeKind.TEE, ShapeKind.ELL, ShapeKind.ZIG, ShapeKind.BAR), 0f, 360f, 0.5f),
        // Console 1989: falling pieces and squares in deep blues and reds.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.TEE, ShapeKind.ELL), 220f, 150f, 0.55f),
        // Pocket green: squares, crosses and dots in pea greens.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.CROSS, ShapeKind.CIRCLE), 75f, 20f, 0.5f),
        // Toy bricks: chunky squares, bars and studs in bright toy-box colours.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.BAR, ShapeKind.CIRCLE), 0f, 360f, 0.7f),
        // Handheld LCD: olive crosses, dots and squares.
        BackgroundTheme(listOf(ShapeKind.CROSS, ShapeKind.CIRCLE, ShapeKind.SQUARE), 65f, 25f, 0.45f),
        // Isometric: hexagons and diamonds in cool blues.
        BackgroundTheme(listOf(ShapeKind.HEXAGON, ShapeKind.DIAMOND), 190f, 60f, 0.5f),
        // Voxel world: blocks and crosses in earthy browns and leafy greens.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.CROSS, ShapeKind.ELL), 25f, 95f, 0.45f),
        // 16-bit gloss: sparkles and stars in violet and blue.
        BackgroundTheme(listOf(ShapeKind.SPARKLE, ShapeKind.STAR, ShapeKind.CIRCLE), 220f, 90f, 0.5f),
        // Arcade shine: hexagons, diamonds and sparkles in steel blues and golds.
        BackgroundTheme(listOf(ShapeKind.HEXAGON, ShapeKind.DIAMOND, ShapeKind.SPARKLE), 200f, 160f, 0.45f),
        // Dual-screen gloss: bubbles and stars in bright aqua and lime.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.STAR), 120f, 90f, 0.55f),
        // Candy: round sweets, stars and sparkles in pinks and lemon.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.STAR, ShapeKind.SPARKLE), 300f, 120f, 0.6f),
        // Faceted gem: diamonds, octagons and sparkles in pinks and reds.
        BackgroundTheme(listOf(ShapeKind.DIAMOND, ShapeKind.OCTAGON, ShapeKind.SPARKLE), 320f, 60f, 0.55f),
        // Marble: calm pentagons, octagons and diamonds in pale stone tones.
        BackgroundTheme(listOf(ShapeKind.PENTAGON, ShapeKind.OCTAGON, ShapeKind.DIAMOND), 30f, 40f, 0.15f),
        // Glass: pale circles and pentagons in aqua.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.PENTAGON), 170f, 50f, 0.25f),
        // Wood grain: blocks, bars and rings in warm browns.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.BAR, ShapeKind.CIRCLE), 25f, 25f, 0.4f),
        // Circuit board: squares, crosses and bars in board greens and copper.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.CROSS, ShapeKind.BAR), 90f, 80f, 0.5f),
        // Stained glass: diamonds, triangles and octagons in jewel colours.
        BackgroundTheme(listOf(ShapeKind.DIAMOND, ShapeKind.TRIANGLE, ShapeKind.OCTAGON), 0f, 360f, 0.6f),
        // Knitted: soft round shapes in cosy reds and creams.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.HEXAGON), 350f, 50f, 0.4f),
        // Paper cutout: triangles, stars and squares in craft-paper colours.
        BackgroundTheme(listOf(ShapeKind.TRIANGLE, ShapeKind.STAR, ShapeKind.SQUARE), 30f, 200f, 0.45f),
        // Holo foil: sparkles, stars and diamonds in every colour.
        BackgroundTheme(listOf(ShapeKind.SPARKLE, ShapeKind.STAR, ShapeKind.DIAMOND), 0f, 360f, 0.55f),
        // Jewel cuts: diamonds, hexagons and sparkles in deep violets and blues.
        BackgroundTheme(listOf(ShapeKind.DIAMOND, ShapeKind.HEXAGON, ShapeKind.SPARKLE), 210f, 100f, 0.55f),
        // Jelly blobs: round bubbles in bright greens and aquas.
        BackgroundTheme(listOf(ShapeKind.CIRCLE), 90f, 110f, 0.6f),
        // Sweet shop: round sweets and stars in pinks and peaches.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.STAR), 320f, 70f, 0.5f),
        // Little planets: worlds and stars in night blues.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.SPARKLE, ShapeKind.STAR), 215f, 60f, 0.5f),
        // Glazed tile: squares, diamonds and octagons in blues and terracotta.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.DIAMOND, ShapeKind.OCTAGON), 200f, 180f, 0.4f),
        // Patchwork: squares, triangles and hexagons in soft cloth colours.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.TRIANGLE, ShapeKind.HEXAGON), 340f, 80f, 0.35f),
        // Molten rock: jagged shapes in ember reds and oranges.
        BackgroundTheme(listOf(ShapeKind.PENTAGON, ShapeKind.TRIANGLE, ShapeKind.DIAMOND), 0f, 40f, 0.65f),
        // Comic dots: dots, stars and bursts in bold colours.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.STAR, ShapeKind.TRIANGLE), 0f, 360f, 0.65f),
        // Lucky dice: squares and dots in reds and greens.
        BackgroundTheme(listOf(ShapeKind.SQUARE, ShapeKind.CIRCLE), 350f, 150f, 0.5f),
        // Watercolour: pale round washes.
        BackgroundTheme(listOf(ShapeKind.CIRCLE, ShapeKind.PENTAGON, ShapeKind.HEXAGON), 180f, 160f, 0.25f),
        // Modern: a mix of everything.
        BackgroundTheme(ShapeKind.entries.toList(), 0f, 360f, 0.35f),
    )

    /** Theme for [level] (1 and up), cycling through [all]. */
    fun forLevel(level: Int): BackgroundTheme = all[Math.floorMod(level - 1, all.size)]

    /** Theme that goes with a block style. */
    fun forStyle(style: com.oiuy.tetromino.ui.TileStyle): BackgroundTheme = all[style.ordinal]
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

    /**
     * Total extra turn in degrees for a clear of [lines] rows. Each size doubles the last,
     * so a single is a small nudge and a Tetris spins the shapes all the way round.
     */
    fun totalDegrees(lines: Int): Double = when (lines.coerceIn(0, 4)) {
        0 -> 0.0
        1 -> 30.0
        2 -> 90.0
        3 -> 180.0
        else -> 360.0
    }

    /**
     * Initial angular velocity (degrees per second) for one shape.
     * [clockwise] picks the direction; [variation] in 0..1 scales the turn by 0.8x to 1.2x.
     */
    fun initialVelocity(lines: Int, clockwise: Boolean, variation: Double): Double {
        val v = totalDegrees(lines) * (0.8 + 0.4 * variation.coerceIn(0.0, 1.0)) * DECAY
        return if (clockwise) v else -v
    }

    /**
     * Extra turn for a bigger clear: 1 for a plain clear of that many lines, up to 3 for
     * long combos, back-to-backs, T-spins and perfect clears.
     */
    fun boost(lines: Int, strength: Float): Double =
        (1.0 + 0.55 * (strength - ClearStrength.forLines(lines))).coerceIn(1.0, 3.0)

    /**
     * How much longer the spin lasts: 1 for a single, growing with [strength]. The decay
     * rate is divided by this, so a Tetris or a long combo keeps turning noticeably longer.
     */
    fun lengthScale(strength: Float): Double = (1.0 + 0.3 * (strength - 1f)).coerceIn(1.0, 2.5)

    /** Degrees turned during [dt] seconds by a spin of [velocity], with exact integration. */
    fun turned(velocity: Double, dt: Double, decay: Double = DECAY): Double =
        velocity * (1.0 - exp(-decay * dt)) / decay

    /** Spin left after [dt] seconds. */
    fun decayed(velocity: Double, dt: Double, decay: Double = DECAY): Double = velocity * exp(-decay * dt)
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

    /** Sweep length: a quick 0.7 s for a single, about 1.5 s for a Tetris, up to 2.6 s. */
    fun durationFor(strength: Float): Double = (0.7 + 0.28 * (strength - 1f)).coerceIn(0.6, 2.6)

    /** Brightness: soft for a single (0.55), then 0.67, 0.8 and full by a Tetris. */
    fun intensityFor(strength: Float): Float = (0.55f + 0.15f * (strength - 1f)).coerceIn(0.5f, 1f)

    /** Band height (fraction of the screen): a thin band for a single, most of the screen for a Tetris. */
    fun bandFractionFor(strength: Float): Float = (0.26f + 0.11f * (strength - 1f)).coerceIn(0.24f, 0.8f)

    /** Glow edge width multiplier: thin for a single, thick for a Tetris and combos. */
    fun glowFor(strength: Float): Float = (0.7f + 0.7f * (strength - 1f)).coerceIn(0.7f, 4f)

    /**
     * Extra trailing waves after the first: none up to a triple, one for a Tetris, and one
     * more for each extra point of strength from combos and bonuses, up to 3.
     */
    fun echoes(strength: Float): Int = (strength - 3f).toInt().coerceIn(0, 3)

    /** Delay in seconds between a wave and its echo. */
    const val ECHO_DELAY = 0.2

    /** Eased 0..1 travel progress (gentle start and finish). */
    fun progress(elapsed: Double, duration: Double): Double {
        if (duration <= 0.0) return 1.0
        val t = (elapsed / duration).coerceIn(0.0, 1.0)
        // Ease-in-out sine, mixed with linear so the middle stays quick.
        val eased = 0.5 - 0.5 * kotlin.math.cos(PI * t)
        return 0.6 * eased + 0.4 * t
    }

    /** Y of the band center in pixels for a screen [height]. Starts below the screen, ends above it. */
    fun bandCenterY(elapsed: Double, duration: Double, height: Float, bandFraction: Float = BAND_FRACTION): Float {
        val band = bandFraction * height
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

    var kinds: Array<ShapeKind>
        private set
    /** Shapes of the previous level's theme, fading out while [themeFade] rises to 1. */
    var previousKinds: Array<ShapeKind>
        private set
    val previousHue = FloatArray(count)
    /** 0..1 cross-fade from the previous theme to the current one; 1 when settled. */
    var themeFade = 1f
        private set
    var saturation = 0.35f
        private set
    var previousSaturation = 0.35f
        private set
    private val hueSeed = FloatArray(count)
    private val idleSpin = DoubleArray(count)
    private var level = 0
    private var themeIndex = -1

    /** How fast the far plane moves: 1 at level 1, faster each level, eased between levels. */
    var motion = 1.0
        private set
    private var motionTarget = 1.0
    /** Scene time scaled by [motion]: drives the pulse and the drift. */
    private var motionTime = 0.0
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
    /** Per-shape spin decay rate; lower after big clears so the spin lasts longer. */
    val spinDecay = DoubleArray(count) { RotationImpulse.DECAY }

    /**
     * Camera push toward the playfield on clears (a brief zoom of the far plane), 0 at rest.
     * Far shapes move less than near ones, which reads as depth.
     */
    var push = 0.0
        private set
    private var pushVelocity = 0.0

    /** Smoothed sideways parallax, -1..1, following the active piece across the board. */
    var parallax = 0f
        private set
    private var parallaxTarget = 0f

    /** Seconds of unpaused scene time. */
    var time = 0.0
        private set

    // Rainbow waves in flight (a few can overlap after quick clears).
    val waveElapsed = DoubleArray(MAX_WAVES)
    val waveDuration = DoubleArray(MAX_WAVES)
    val waveLines = IntArray(MAX_WAVES)
    val waveStrength = FloatArray(MAX_WAVES)
    val waveActive = BooleanArray(MAX_WAVES)

    init {
        val order = (0 until count).map { rng.nextFloat() * 0.65f + 0.35f }.sorted()
        val all = ShapeKind.entries
        kinds = Array(count) { all[rng.nextInt(all.size)] }
        previousKinds = kinds.copyOf()
        val spots = Placement.spread(count, rng)
        for (i in 0 until count) {
            depth[i] = order[i]
            // Spread evenly over the whole screen; the see-through playfield shows the middle ones.
            x[i] = spots[i].first
            y[i] = spots[i].second
            radius[i] = 0.09f + rng.nextFloat() * 0.15f
            hueSeed[i] = rng.nextFloat()
            hue[i] = hueSeed[i] * 360f
            idleSpin[i] = (if (rng.nextBoolean()) 1.0 else -1.0) * (8.0 + rng.nextDouble() * 12.0)
            pulsePeriod[i] = 3f + rng.nextFloat() * 5f
            pulsePhase[i] = rng.nextFloat() * (2f * PI.toFloat())
            pulseAmp[i] = 0.10f + rng.nextFloat() * 0.16f
            driftPhase[i] = rng.nextFloat() * (2f * PI.toFloat())
            rotation[i] = rng.nextDouble() * 360.0
        }
    }

    /** Current size multiplier for shape [i]: slow grow and shrink around 1. */
    fun pulseScale(i: Int): Float =
        1f + pulseAmp[i] * sin((2.0 * PI * motionTime / pulsePeriod[i] + pulsePhase[i]).toFloat())

    /** Drift reach grows with level: 1 at level 1, up to 2.5 times wider. */
    private fun driftReach(): Float = (1.0 + 0.5 * (motion - 1.0)).toFloat()

    /** Small slow drift in screen fractions; nearer shapes drift more (parallax). */
    fun driftX(i: Int): Float =
        DRIFT * driftReach() * depth[i] * sin((motionTime * 0.11 + driftPhase[i]).toFloat()) - PARALLAX * depth[i] * parallax
    fun driftY(i: Int): Float =
        DRIFT * 0.6f * driftReach() * depth[i] * sin((motionTime * 0.07 + driftPhase[i] * 1.3).toFloat())

    /**
     * Set the game's level. The far plane moves faster and wider at higher levels, and each
     * level brings the next shape theme, cross-faded in over about a second.
     */
    fun setLevel(newLevel: Int, themeIndex: Int = Math.floorMod(newLevel - 1, BackgroundThemes.all.size)) {
        if (newLevel == level && themeIndex == this.themeIndex) return
        val first = level == 0
        level = newLevel
        motionTarget = motionFor(newLevel)
        val sameTheme = !first && themeIndex == this.themeIndex
        this.themeIndex = themeIndex
        if (sameTheme) return
        val theme = BackgroundThemes.all[Math.floorMod(themeIndex, BackgroundThemes.all.size)]
        if (first) {
            motion = motionTarget
        } else {
            previousKinds = kinds.copyOf()
            hue.copyInto(previousHue)
            previousSaturation = saturation
            themeFade = 0f
        }
        kinds = Array(count) { theme.kinds[(hueSeed[it] * 997).toInt() % theme.kinds.size] }
        for (i in 0 until count) hue[i] = (theme.hueStart + hueSeed[i] * theme.hueSpan) % 360f
        saturation = theme.saturation
        if (first) {
            previousKinds = kinds.copyOf()
            hue.copyInto(previousHue)
            previousSaturation = saturation
        }
    }

    /** Zoom of shape [i] from the camera push: near shapes grow more than far ones. */
    fun pushScale(i: Int): Float = 1f + (PUSH_ZOOM * push * (0.35 + 0.65 * depth[i])).toFloat()

    /**
     * Where the active piece is, -1 (left edge) .. 1 (right edge); the far plane slides the
     * other way a little, so the playfield seems to float above it.
     */
    fun setParallaxTarget(target: Float) {
        parallaxTarget = target.coerceIn(-1f, 1f)
    }

    /** Advance by [dt] seconds of unpaused time. */
    fun advance(dt: Double) {
        if (dt <= 0.0) return
        time += dt
        motion += (motionTarget - motion) * (1.0 - exp(-2.0 * dt))
        motionTime += dt * motion
        if (themeFade < 1f) themeFade = (themeFade + (dt / THEME_FADE).toFloat()).coerceAtMost(1f)
        // From level 2 up the shapes keep turning on their own, faster each level.
        val idle = (motion - 1.0) * dt
        for (i in 0 until count) {
            if (idle > 0.0) rotation[i] = (rotation[i] + idleSpin[i] * depth[i] * idle) % 360.0
            val v = spin[i]
            if (v != 0.0) {
                val k = spinDecay[i]
                rotation[i] = (rotation[i] + RotationImpulse.turned(v, dt, k)) % 360.0
                val next = RotationImpulse.decayed(v, dt, k)
                spin[i] = if (kotlin.math.abs(next) < 0.05) 0.0 else next
            }
        }
        // Damped spring back to rest for the camera push.
        val stiffness = 60.0
        val damping = 11.0
        pushVelocity += (-stiffness * push - damping * pushVelocity) * dt
        push += pushVelocity * dt
        if (kotlin.math.abs(push) < 1e-4 && kotlin.math.abs(pushVelocity) < 1e-3) { push = 0.0; pushVelocity = 0.0 }
        val follow = 1.0 - exp(-4.0 * dt)
        parallax += ((parallaxTarget - parallax) * follow).toFloat()
        for (w in 0 until MAX_WAVES) {
            if (!waveActive[w]) continue
            waveElapsed[w] += dt
            if (WaveTiming.finished(waveElapsed[w], waveDuration[w])) waveActive[w] = false
        }
    }

    /** React to a game event. New reactions for new event kinds go here. */
    fun onEvent(event: GameEvent) {
        when (event) {
            is GameEvent.LinesCleared -> onLinesCleared(event.lines, event.strength)
            else -> {}
        }
    }

    private fun onLinesCleared(lines: Int, strength: Float) {
        if (lines <= 0) return
        val boost = RotationImpulse.boost(lines, strength)
        val length = RotationImpulse.lengthScale(strength)
        val decay = RotationImpulse.DECAY / length
        for (i in 0 until count) {
            // Same total turn at the new (slower) decay: v0 = total * decay.
            val v = RotationImpulse.initialVelocity(lines, rng.nextBoolean(), rng.nextDouble()) / length
            spin[i] += v * boost * (0.75 + 0.25 * depth[i])
            spinDecay[i] = decay
        }
        pushVelocity += pushKickFor(strength)
        startWave(lines, strength, delay = 0.0)
        for (e in 1..WaveTiming.echoes(strength)) {
            startWave(lines, strength * (1f - 0.18f * e), delay = WaveTiming.ECHO_DELAY * e)
        }
    }

    private fun startWave(lines: Int, strength: Float = ClearStrength.forLines(lines), delay: Double = 0.0) {
        var slot = -1
        for (w in 0 until MAX_WAVES) if (!waveActive[w]) { slot = w; break }
        if (slot < 0) {
            // Replace the oldest wave.
            slot = 0
            for (w in 1 until MAX_WAVES) if (waveElapsed[w] > waveElapsed[slot]) slot = w
        }
        waveActive[slot] = true
        // A delayed echo starts with negative elapsed time; it is invisible until it reaches 0.
        waveElapsed[slot] = -delay
        waveDuration[slot] = WaveTiming.durationFor(strength)
        waveLines[slot] = lines
        waveStrength[slot] = strength
    }

    val activeWaves: Int get() = waveActive.count { it }

    companion object {
        const val MIN_SHAPES = 9
        const val MAX_SHAPES = 13
        const val MAX_WAVES = 5
        /** Seconds to cross-fade to a new level's shapes. */
        const val THEME_FADE = 1.2

        /** Motion speed for [level]: 1 at level 1, +0.25 per level, at most 4 (level 13 up). */
        fun motionFor(level: Int): Double = (1.0 + 0.25 * (level - 1)).coerceIn(1.0, 4.0)
        /** Maximum drift in screen fractions for the nearest shapes. */
        const val DRIFT = 0.025f
        /** Sideways parallax in screen fractions for the nearest shapes at full offset. */
        const val PARALLAX = 0.035f
        /** Zoom of the nearest shapes per unit of push. */
        const val PUSH_ZOOM = 0.06
        /** Push velocity added by a clear of strength 1. */
        const val PUSH_KICK = 4.0

        /** Push into the far plane: grows faster than the clear (single 4, Tetris about 24). */
        fun pushKickFor(strength: Float): Double =
            (PUSH_KICK * Math.pow(strength.coerceAtLeast(0.5f).toDouble(), 1.3)).coerceAtMost(34.0)
    }
}

/** Even, natural-looking placement of the background shapes. */
object Placement {
    /** Screen height over width assumed for spacing (most phones are about this tall in portrait). */
    const val ASPECT = 1.9f
    const val CANDIDATES = 24

    /**
     * Best-candidate sampling: each new shape takes, out of [CANDIDATES] random spots, the
     * one farthest from the shapes already placed. That spreads them evenly with no grid
     * look. Positions are screen fractions in 0.06..0.94 so shapes are not cut in half.
     */
    fun spread(count: Int, rng: Random): List<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>(count)
        repeat(count) {
            var best = 0f to 0f
            var bestD = -1f
            repeat(CANDIDATES) {
                val cx = 0.06f + rng.nextFloat() * 0.88f
                val cy = 0.06f + rng.nextFloat() * 0.88f
                var d = Float.MAX_VALUE
                for ((px, py) in out) d = minOf(d, distance(cx, cy, px, py))
                if (d > bestD) { bestD = d; best = cx to cy }
            }
            out += best
        }
        return out
    }

    /** Distance in screen-width units, so vertical gaps count for their real size. */
    fun distance(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = ax - bx
        val dy = (ay - by) * ASPECT
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
