package com.oiuy.tetromino.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp

/** Late-90s arcade shine: a hard dark rim, a lit diagonal body, bright top-left edges and a glint. */
internal fun DrawScope.drawArcadeShine(topLeft: Offset, cell: Float, color: Color) {
    val a = color.alpha
    val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
    val body = cell - 2f
    drawRect(lerp(color, Color.Black, 0.6f).copy(alpha = a), Offset(x0, y0), Size(body, body))
    val e = (cell * 0.06f).coerceAtLeast(1f)
    drawRect(
        Brush.linearGradient(
            listOf(lerp(color, Color.White, 0.45f), color, lerp(color, Color.Black, 0.3f)).map { it.copy(alpha = a) },
            start = Offset(x0, y0), end = Offset(x0 + body, y0 + body),
        ),
        Offset(x0 + e, y0 + e), Size(body - 2 * e, body - 2 * e),
    )
    val w = (cell * 0.07f).coerceAtLeast(1f)
    drawRect(Color.White.copy(alpha = 0.75f * a), Offset(x0 + e, y0 + e), Size(body - 2 * e, w))
    drawRect(Color.White.copy(alpha = 0.55f * a), Offset(x0 + e, y0 + e), Size(w, body - 2 * e))
    drawRect(lerp(color, Color.Black, 0.45f).copy(alpha = a), Offset(x0 + e, y0 + body - e - w), Size(body - 2 * e, w))
    drawRect(lerp(color, Color.Black, 0.35f).copy(alpha = a), Offset(x0 + body - e - w, y0 + e), Size(w, body - 2 * e))
    val g = cell * 0.16f
    drawRect(Color.White.copy(alpha = 0.9f * a), Offset(x0 + e + w * 1.6f, y0 + e + w * 1.6f), Size(g, g * 0.6f))
}

/** Dual-screen era gloss: a rounded jelly block with a soft glow inside and a glassy top half. */
internal fun DrawScope.drawDualGloss(topLeft: Offset, cell: Float, color: Color) {
    val a = color.alpha
    val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
    val body = cell - 2f
    val r = CornerRadius(cell * 0.2f, cell * 0.2f)
    drawRoundRect(
        Brush.radialGradient(
            listOf(lerp(color, Color.White, 0.55f), color, lerp(color, Color.Black, 0.35f)).map { it.copy(alpha = a) },
            center = Offset(x0 + body * 0.5f, y0 + body * 0.85f), radius = body * 0.9f,
        ),
        Offset(x0, y0), Size(body, body), r,
    )
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.75f * a), Color.White.copy(alpha = 0.12f * a)),
            startY = y0 + body * 0.06f, endY = y0 + body * 0.5f,
        ),
        Offset(x0 + body * 0.1f, y0 + body * 0.06f), Size(body * 0.8f, body * 0.44f),
        CornerRadius(cell * 0.16f, cell * 0.16f),
    )
    drawRoundRect(lerp(color, Color.Black, 0.5f).copy(alpha = a), Offset(x0 + 0.5f, y0 + 0.5f), Size(body - 1f, body - 1f), r, style = Stroke((cell * 0.04f).coerceAtLeast(1f)))
}

/**
 * Stained-glass panes for each piece, as polygons in 0..1 of the block. Each piece has its own
 * leading pattern, so pieces differ by shape as well as colour.
 */
private val GlassPanes: List<List<FloatArray>> = listOf(
    // Z: four triangles meeting in the middle.
    listOf(floatArrayOf(0f, 0f, 1f, 0f, .5f, .5f), floatArrayOf(1f, 0f, 1f, 1f, .5f, .5f), floatArrayOf(1f, 1f, 0f, 1f, .5f, .5f), floatArrayOf(0f, 1f, 0f, 0f, .5f, .5f)),
    // L: four squares.
    listOf(floatArrayOf(0f, 0f, .5f, 0f, .5f, .5f, 0f, .5f), floatArrayOf(.5f, 0f, 1f, 0f, 1f, .5f, .5f, .5f), floatArrayOf(.5f, .5f, 1f, .5f, 1f, 1f, .5f, 1f), floatArrayOf(0f, .5f, .5f, .5f, .5f, 1f, 0f, 1f)),
    // O: a diamond with four corners.
    listOf(floatArrayOf(.5f, 0f, 1f, .5f, .5f, 1f, 0f, .5f), floatArrayOf(0f, 0f, .5f, 0f, 0f, .5f), floatArrayOf(.5f, 0f, 1f, 0f, 1f, .5f), floatArrayOf(1f, .5f, 1f, 1f, .5f, 1f), floatArrayOf(0f, .5f, .5f, 1f, 0f, 1f)),
    // S: three slanted strips.
    listOf(floatArrayOf(0f, 0f, .45f, 0f, .2f, 1f, 0f, 1f), floatArrayOf(.45f, 0f, .8f, 0f, .55f, 1f, .2f, 1f), floatArrayOf(.8f, 0f, 1f, 0f, 1f, 1f, .55f, 1f)),
    // I: three bands.
    listOf(floatArrayOf(0f, 0f, 1f, 0f, 1f, .33f, 0f, .33f), floatArrayOf(0f, .33f, 1f, .33f, 1f, .67f, 0f, .67f), floatArrayOf(0f, .67f, 1f, .67f, 1f, 1f, 0f, 1f)),
    // J: a square in a frame.
    listOf(floatArrayOf(.28f, .28f, .72f, .28f, .72f, .72f, .28f, .72f), floatArrayOf(0f, 0f, 1f, 0f, .72f, .28f, .28f, .28f), floatArrayOf(1f, 0f, 1f, 1f, .72f, .72f, .72f, .28f), floatArrayOf(1f, 1f, 0f, 1f, .28f, .72f, .72f, .72f), floatArrayOf(0f, 1f, 0f, 0f, .28f, .28f, .28f, .72f)),
    // T: split corner to corner, with a small corner pane.
    listOf(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f), floatArrayOf(1f, 0f, 1f, .55f, .55f, 1f, 0f, 1f), floatArrayOf(1f, .55f, 1f, 1f, .55f, 1f)),
    // Grey: one pane.
    listOf(floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)),
)

private val PaneTints = floatArrayOf(0.3f, -0.15f, 0.12f, -0.3f, 0.22f)

/** Stained glass: dark leading around panes of the piece's colour in light and dark tints. */
internal fun DrawScope.drawStainedGlass(topLeft: Offset, cell: Float, color: Color) {
    val a = color.alpha
    val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
    val body = cell - 2f
    val lead = Color(0xFF141414).copy(alpha = a)
    drawRect(lead, Offset(x0, y0), Size(body, body))
    val panes = GlassPanes[pieceSlot(color).let { if (it in 0..6) it else 7 }]
    val lw = (cell * 0.07f).coerceAtLeast(1.5f)
    panes.forEachIndexed { i, p ->
        val path = Path().apply {
            moveTo(x0 + p[0] * body, y0 + p[1] * body)
            var k = 2
            while (k < p.size) { lineTo(x0 + p[k] * body, y0 + p[k + 1] * body); k += 2 }
            close()
        }
        val t = PaneTints[i % PaneTints.size]
        val tint = if (t >= 0) lerp(color, Color.White, t) else lerp(color, Color.Black, -t)
        drawPath(path, tint.copy(alpha = 0.92f * a))
        drawPath(path, lead, style = Stroke(lw))
    }
    // Light coming through: a soft bright spot in the upper left.
    drawRect(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f * a), Color.Transparent), center = Offset(x0 + body * 0.32f, y0 + body * 0.3f), radius = body * 0.45f),
        Offset(x0, y0), Size(body, body),
    )
    drawRect(lead, Offset(x0 + lw / 2f, y0 + lw / 2f), Size(body - lw, body - lw), style = Stroke(lw))
}

/** Paper cutout: a flat card of the piece's colour lifted off the board, with a folded-over corner. */
internal fun DrawScope.drawPaperCutout(topLeft: Offset, cell: Float, color: Color) {
    val a = color.alpha
    val x0 = topLeft.x + 1.5f; val y0 = topLeft.y + 1.5f
    val body = cell - 3f
    val lift = cell * 0.07f
    drawRect(Color.Black.copy(alpha = 0.4f * a), Offset(x0 + lift, y0 + lift), Size(body - lift * 0.5f, body - lift * 0.5f))
    val paper = lerp(color, Color.White, 0.12f)
    val fold = body * 0.3f
    val card = Path().apply {
        moveTo(x0, y0); lineTo(x0 + body - fold, y0); lineTo(x0 + body, y0 + fold)
        lineTo(x0 + body, y0 + body); lineTo(x0, y0 + body); close()
    }
    drawPath(card, paper.copy(alpha = a))
    val flap = Path().apply { moveTo(x0 + body - fold, y0); lineTo(x0 + body - fold, y0 + fold); lineTo(x0 + body, y0 + fold); close() }
    drawPath(flap, lerp(paper, Color.White, 0.35f).copy(alpha = a))
    drawPath(flap, lerp(paper, Color.Black, 0.35f).copy(alpha = a), style = Stroke((cell * 0.03f).coerceAtLeast(1f)))
    drawPath(card, lerp(paper, Color.Black, 0.25f).copy(alpha = 0.6f * a), style = Stroke((cell * 0.025f).coerceAtLeast(0.8f)))
}

private val HoloRainbow = listOf(
    Color(0xFFFF6FD8), Color(0xFF6FE6FF), Color(0xFF9DFF6F), Color(0xFFFFF36F), Color(0xFFFF9D6F), Color(0xFFB06FFF),
)

/**
 * Holographic foil: the piece's colour under a rainbow sheen that sits still on the screen, so
 * pieces shimmer as they move through it, with a bright rim and a sparkle.
 */
internal fun DrawScope.drawHoloFoil(topLeft: Offset, cell: Float, color: Color) {
    val a = color.alpha
    val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
    val body = cell - 2f
    drawRect(lerp(color, Color.White, 0.08f).copy(alpha = a), Offset(x0, y0), Size(body, body))
    drawRect(
        Brush.linearGradient(
            HoloRainbow.map { it.copy(alpha = 0.26f * a) },
            start = Offset.Zero, end = Offset(cell * 3f, cell * 2f), tileMode = TileMode.Mirror,
        ),
        Offset(x0, y0), Size(body, body),
    )
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.35f * a), Color.Transparent),
            start = Offset(x0, y0 + body), end = Offset(x0 + body, y0),
        ),
        Offset(x0, y0), Size(body, body),
    )
    val w = (cell * 0.05f).coerceAtLeast(1f)
    drawRect(lerp(color, Color.White, 0.6f).copy(alpha = 0.8f * a), Offset(x0 + w / 2f, y0 + w / 2f), Size(body - w, body - w), style = Stroke(w))
    // Four-point sparkle.
    val c = Offset(x0 + body * 0.72f, y0 + body * 0.28f)
    val s = body * 0.16f
    drawPath(
        Path().apply {
            moveTo(c.x, c.y - s); lineTo(c.x + s * 0.25f, c.y - s * 0.25f); lineTo(c.x + s, c.y); lineTo(c.x + s * 0.25f, c.y + s * 0.25f)
            lineTo(c.x, c.y + s); lineTo(c.x - s * 0.25f, c.y + s * 0.25f); lineTo(c.x - s, c.y); lineTo(c.x - s * 0.25f, c.y - s * 0.25f); close()
        },
        Color.White.copy(alpha = 0.9f * a),
    )
}
