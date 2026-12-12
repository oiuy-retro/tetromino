package com.oiuy.tetromino.ui.background

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Rainbow stops for the wave band, top (leading edge) to bottom; transparent at both ends. */
private val RainbowStops: List<Color> = listOf(
    Color(0x00FF2D95),
    Color(0xFFFF2DF0),
    Color(0xFF8A3BFF),
    Color(0xFF2D7BFF),
    Color(0xFF00E5FF),
    Color(0xFF2DFF7A),
    Color(0xFFFFF02D),
    Color(0xFFFF9A2D),
    Color(0xFFFF3B3B),
    Color(0x00FF3B3B),
)

/**
 * Draws a [BackgroundScene] full-size in one Canvas. Reads [frame] so it redraws every game
 * frame. Paths, colours, strokes and the rainbow brush are created once; each frame only
 * rewrites the reused paths.
 *
 * The rainbow wave is drawn by filling each shape's own path with the band gradient, so it is
 * only ever visible on the shapes. Anything drawn later (playfield, previews, HUD) covers it.
 */
@Composable
fun BackgroundSceneCanvas(scene: BackgroundScene, frame: Long, modifier: Modifier = Modifier) {
    val paths = remember(scene) { Array(scene.count) { Path() } }
    val fills = remember(scene) {
        Array(scene.count) { i ->
            Color.hsv(scene.hue[i], 0.35f, 0.62f, alpha = 0.07f + 0.09f * scene.depth[i])
        }
    }
    val outlines = remember(scene) {
        Array(scene.count) { i ->
            Color.hsv(scene.hue[i], 0.25f, 0.80f, alpha = 0.08f + 0.10f * scene.depth[i])
        }
    }
    val boundTop = remember(scene) { FloatArray(scene.count) }
    val boundBottom = remember(scene) { FloatArray(scene.count) }
    val cache = remember { BrushCache() }

    Canvas(modifier) {
        frame
        val minDim = size.minDimension
        val outlineStroke = cache.stroke(1.5f * density)
        for (i in 0 until scene.count) {
            val cx = (scene.x[i] + scene.driftX(i)) * size.width
            val cy = (scene.y[i] + scene.driftY(i)) * size.height
            val r = scene.radius[i] * minDim * (0.55f + 0.45f * scene.depth[i]) * scene.pulseScale(i) * scene.pushScale(i)
            buildShape(paths[i], scene.kinds[i], cx, cy, r, scene.rotation[i].toFloat())
            boundTop[i] = cy - r
            boundBottom[i] = cy + r
            drawPath(paths[i], fills[i])
            drawPath(paths[i], outlines[i], style = outlineStroke)
        }

        for (w in 0 until BackgroundScene.MAX_WAVES) {
            if (!scene.waveActive[w]) continue
            val e = scene.waveElapsed[w]
            val d = scene.waveDuration[w]
            val strength = scene.waveStrength[w]
            val a = WaveTiming.alpha(e, d) * WaveTiming.intensityFor(strength)
            if (a <= 0.01f) continue
            val fraction = WaveTiming.bandFractionFor(strength)
            val bandH = fraction * size.height
            val top = WaveTiming.bandCenterY(e, d, size.height, fraction) - bandH / 2f
            drawWave(
                scene, paths, boundTop, boundBottom, cache.rainbow(bandH), top, bandH, a,
                cache.glow(2.5f * density * WaveTiming.glowFor(strength)),
            )
        }

        // Depth haze: darken toward the edges, so the far plane reads as farther back than
        // the playfield, which stays crisp on top.
        drawRect(cache.haze(size.width, size.height))
    }
}

/** Fill (and brighten the edges of) every shape the band overlaps with the rainbow gradient. */
private fun DrawScope.drawWave(
    scene: BackgroundScene,
    paths: Array<Path>,
    boundTop: FloatArray,
    boundBottom: FloatArray,
    brush: Brush,
    top: Float,
    bandH: Float,
    alpha: Float,
    glow: Stroke,
) {
    for (i in 0 until scene.count) {
        val p = paths[i]
        if (boundBottom[i] < top || boundTop[i] > top + bandH) continue
        // The brush spans 0..bandH; shift the path into band space and draw translated back,
        // so the gradient sits at the band without allocating a new brush each frame.
        p.translate(Offset(0f, -top))
        translate(top = top) {
            drawPath(p, brush, alpha = alpha * 0.85f)
            drawPath(p, brush, alpha = alpha, style = glow)
        }
        p.translate(Offset(0f, top))
    }
}

private class BrushCache {
    private var brushHeight = -1f
    private var brush: Brush? = null
    private var strokeWidth = -1f
    private var strokeObj: Stroke? = null
    private var glowWidth = -1f
    private var glowObj: Stroke? = null
    private var hazeW = -1f
    private var hazeH = -1f
    private var hazeObj: Brush? = null

    fun haze(width: Float, height: Float): Brush {
        val cached = hazeObj
        if (cached != null && width == hazeW && height == hazeH) return cached
        return Brush.radialGradient(
            0f to Color.Transparent,
            0.55f to Color(0x22000000),
            1f to Color(0x88000000),
            center = Offset(width / 2f, height * 0.55f),
            radius = maxOf(width, height) * 0.75f,
        ).also { hazeObj = it; hazeW = width; hazeH = height }
    }

    fun rainbow(height: Float): Brush {
        val cached = brush
        if (cached != null && kotlin.math.abs(height - brushHeight) < 0.5f) return cached
        return Brush.verticalGradient(RainbowStops, startY = 0f, endY = height).also {
            brush = it
            brushHeight = height
        }
    }

    fun stroke(width: Float): Stroke {
        val cached = strokeObj
        if (cached != null && width == strokeWidth) return cached
        return Stroke(width).also { strokeObj = it; strokeWidth = width }
    }

    fun glow(width: Float): Stroke {
        val cached = glowObj
        if (cached != null && width == glowWidth) return cached
        return Stroke(width).also { glowObj = it; glowWidth = width }
    }
}

private const val CIRCLE_SEGMENTS = 40

/** Rewrite [path] as [kind] centered at ([cx], [cy]) with radius [r], rotated [rotationDeg]. */
private fun buildShape(path: Path, kind: ShapeKind, cx: Float, cy: Float, r: Float, rotationDeg: Float) {
    path.reset()
    // Circles are a fine polygon so no Rect is allocated per frame.
    val points = when {
        kind.sides == 0 -> CIRCLE_SEGMENTS
        kind.star -> kind.sides * 2
        else -> kind.sides
    }
    val base = (rotationDeg + kind.angleOffsetDeg) * (PI.toFloat() / 180f)
    val step = 2f * PI.toFloat() / points
    for (k in 0 until points) {
        val rr = if (kind.star && k % 2 == 1) r * 0.45f else r
        val ang = base + k * step
        val px = cx + rr * cos(ang)
        val py = cy + rr * sin(ang)
        if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
}
