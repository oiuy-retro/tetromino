package com.oiuy.tetromino.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp

/**
 * How the blocks look. Each level brings the next style, a journey through the looks of
 * arcade and handheld screens over the decades. These are original takes on each era's
 * general look, not copies of any one game's art.
 */
enum class TileStyle(val label: String) {
    /** Green phosphor monitor: one colour, each piece its own brightness, glowing edge. */
    PHOSPHOR("Phosphor"),
    /** Text terminal: each block is a pair of square brackets. */
    TERMINAL("Terminal"),
    /** Vector display: dark blocks with bright glowing outlines. */
    VECTOR("Vector neon"),
    /** Teletext: each block is a mosaic of six chunky sub-blocks. */
    TELETEXT("Teletext"),
    /** Cabinet bevel: raised blocks lit from the top left. */
    BEVEL("Arcade bevel"),
    /** Raster arcade screen: bright blocks with scanlines and a soft bloom. */
    CRT("Raster CRT"),
    /** 8-bit: flat colour, black outline and a single pixel shine. */
    PIXEL("8-bit"),
    /** Handheld LCD: olive greys with an inset square. */
    LCD("Handheld LCD"),
    /** Early 3D: each block is a little cube with a lit top and a shaded side. */
    CUBE("Isometric cube"),
    /** 16-bit gloss: rounded blocks with a shaded body and a shine band. */
    GLOSS("16-bit gloss"),
    /** Faceted gem: four facets around a bright centre. */
    GEM("Faceted gem"),
    /** Frosted glass: see-through blocks with a bright rim and a diagonal shine. */
    GLASS("Glass"),
    /** Today's flat look (the original style). */
    MODERN("Modern"),
    ;

    companion object {
        /** Style for [level] (1 and up): level 1 starts in the 1970s, then one era per level, repeating. */
        fun forLevel(level: Int): TileStyle = entries[Math.floorMod(level - 1, entries.size)]
    }
}

/** Hue of [c] in degrees, 0..360. */
private fun hueOf(c: Color): Float {
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    val d = max - min
    if (d < 1e-4f) return 0f
    val h = when (max) {
        c.red -> ((c.green - c.blue) / d).mod(6f)
        c.green -> (c.blue - c.red) / d + 2f
        else -> (c.red - c.green) / d + 4f
    }
    return (h * 60f).mod(360f)
}

/**
 * For the one-colour screens, each piece keeps its own brightness (from its hue), so
 * pieces stay easy to tell apart.
 */
private fun monoLevel(c: Color): Float {
    // Greys (a held piece that can't be used) stay dim.
    if (maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue) < 0.12f) return 0.28f
    val h = hueOf(c)
    var best = 0
    for (i in MonoHues.indices) {
        val d = minOf(kotlin.math.abs(h - MonoHues[i]), 360f - kotlin.math.abs(h - MonoHues[i]))
        val bd = minOf(kotlin.math.abs(h - MonoHues[best]), 360f - kotlin.math.abs(h - MonoHues[best]))
        if (d < bd) best = i
    }
    return 0.42f + 0.58f * best / (MonoHues.size - 1)
}

/** Red, orange, yellow, green, cyan, blue, purple: one brightness step each. */
private val MonoHues = floatArrayOf(0f, 30f, 60f, 120f, 180f, 240f, 285f)

private val Phosphor = Color(0xFF39FF7A)
private val LcdDark = Color(0xFF1F2A12)
private val LcdLight = Color(0xFF8FA35A)

/** Draw one block of [color] at [topLeft], [cell] pixels square, in [style]. */
fun DrawScope.drawTile(style: TileStyle, topLeft: Offset, cell: Float, color: Color, ghost: Boolean = false) {
    if (ghost) {
        drawGhost(topLeft, cell, ghostColor(style, color))
        return
    }
    val a = color.alpha
    val inset = Offset(1f, 1f)
    val s = Size(cell - 2f, cell - 2f)
    when (style) {
        TileStyle.PHOSPHOR -> {
            val tone = lerp(Color.Black, Phosphor, monoLevel(color))
            drawRect(tone.copy(alpha = 0.35f * a), topLeft + inset, s)
            drawRect(tone.copy(alpha = a), topLeft + inset * 2f, Size(cell - 4f, cell - 4f), style = Stroke((cell * 0.09f).coerceAtLeast(1.5f)))
            // Scanline.
            drawRect(Color.Black.copy(alpha = 0.35f * a), topLeft + Offset(1f, cell * 0.5f), Size(cell - 2f, (cell * 0.06f).coerceAtLeast(1f)))
        }
        TileStyle.VECTOR -> {
            val w = (cell * 0.08f).coerceAtLeast(1.5f)
            drawRect(color.copy(alpha = 0.12f * a), topLeft + inset, s)
            drawRect(color.copy(alpha = 0.3f * a), topLeft + inset * 2f, Size(cell - 4f, cell - 4f), style = Stroke(w * 2.6f))
            drawRect(lerp(color, Color.White, 0.45f).copy(alpha = a), topLeft + inset * 2f, Size(cell - 4f, cell - 4f), style = Stroke(w))
        }
        TileStyle.BEVEL -> {
            val b = (cell * 0.16f).coerceAtLeast(2f)
            val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
            val x1 = topLeft.x + cell - 1f; val y1 = topLeft.y + cell - 1f
            drawRect(color, topLeft + inset, s)
            val light = lerp(color, Color.White, 0.5f).copy(alpha = a)
            val dark = lerp(color, Color.Black, 0.45f).copy(alpha = a)
            drawRect(light, Offset(x0, y0), Size(x1 - x0, b))
            drawRect(light, Offset(x0, y0), Size(b, y1 - y0))
            drawRect(dark, Offset(x0, y1 - b), Size(x1 - x0, b))
            drawRect(dark, Offset(x1 - b, y0 + b), Size(b, y1 - y0 - b))
            drawRect(lerp(color, Color.White, 0.12f).copy(alpha = a), Offset(x0 + b, y0 + b), Size(x1 - x0 - 2 * b, y1 - y0 - 2 * b))
        }
        TileStyle.PIXEL -> {
            val px = (cell / 8f).coerceAtLeast(1.5f)
            drawRect(Color.Black.copy(alpha = a), topLeft, Size(cell, cell))
            drawRect(color, topLeft + Offset(px, px), Size(cell - 2 * px, cell - 2 * px))
            drawRect(Color.White.copy(alpha = 0.9f * a), topLeft + Offset(px * 2, px * 2), Size(px, px))
            drawRect(Color.White.copy(alpha = 0.6f * a), topLeft + Offset(px * 3, px * 2), Size(px, px))
            drawRect(Color.White.copy(alpha = 0.6f * a), topLeft + Offset(px * 2, px * 3), Size(px, px))
            drawRect(lerp(color, Color.Black, 0.4f).copy(alpha = a), topLeft + Offset(px, cell - 2 * px), Size(cell - 2 * px, px))
        }
        TileStyle.LCD -> {
            val tone = lerp(LcdLight, LcdDark, monoLevel(color))
            val m = cell * 0.08f
            drawRect(tone.copy(alpha = a), topLeft + inset, s)
            drawRect(LcdLight.copy(alpha = 0.55f * a), topLeft + Offset(m + 1f, m + 1f), Size(cell - 2 * m - 2f, cell - 2 * m - 2f), style = Stroke((cell * 0.06f).coerceAtLeast(1f)))
            drawRect(tone.copy(alpha = a), topLeft + Offset(cell * 0.32f, cell * 0.32f), Size(cell * 0.36f, cell * 0.36f))
        }
        TileStyle.GLOSS -> {
            val r = CornerRadius(cell * 0.2f, cell * 0.2f)
            drawRoundRect(
                Brush.verticalGradient(
                    listOf(lerp(color, Color.White, 0.25f), color, lerp(color, Color.Black, 0.35f)).map { it.copy(alpha = a) },
                    startY = topLeft.y, endY = topLeft.y + cell,
                ),
                topLeft + inset, s, r,
            )
            drawRoundRect(
                Color.White.copy(alpha = 0.45f * a),
                topLeft + Offset(cell * 0.16f, cell * 0.1f),
                Size(cell * 0.68f, cell * 0.22f),
                CornerRadius(cell * 0.11f, cell * 0.11f),
            )
        }
        TileStyle.TERMINAL -> {
            val ink = lerp(color, Color.White, 0.25f).copy(alpha = a)
            val w = (cell * 0.1f).coerceAtLeast(1.5f)
            drawRect(color.copy(alpha = 0.16f * a), topLeft + inset, s)
            val top = topLeft.y + cell * 0.16f
            val bottom = topLeft.y + cell * 0.84f
            val l = topLeft.x + cell * 0.2f
            val r = topLeft.x + cell * 0.8f
            val arm = cell * 0.17f
            // "[" on the left and "]" on the right.
            drawLine(ink, Offset(l, top), Offset(l, bottom), w)
            drawLine(ink, Offset(l, top), Offset(l + arm, top), w)
            drawLine(ink, Offset(l, bottom), Offset(l + arm, bottom), w)
            drawLine(ink, Offset(r, top), Offset(r, bottom), w)
            drawLine(ink, Offset(r, top), Offset(r - arm, top), w)
            drawLine(ink, Offset(r, bottom), Offset(r - arm, bottom), w)
        }
        TileStyle.TELETEXT -> {
            val bw = (cell - 2f) / 2f
            val bh = (cell - 2f) / 3f
            val shade = lerp(color, Color.Black, 0.3f).copy(alpha = a)
            for (row in 0 until 3) for (col in 0 until 2) {
                val c = if ((row + col) % 2 == 0) color else shade
                drawRect(c, topLeft + Offset(1f + col * bw, 1f + row * bh), Size(bw - 0.5f, bh - 0.5f))
            }
        }
        TileStyle.CRT -> {
            drawRect(color.copy(alpha = 0.22f * a), topLeft - inset, Size(cell + 2f, cell + 2f))
            drawRect(lerp(color, Color.White, 0.15f).copy(alpha = a), topLeft + inset, s)
            val line = (cell * 0.06f).coerceAtLeast(1f)
            var y = topLeft.y + cell * 0.12f
            while (y < topLeft.y + cell - 1f) {
                drawRect(Color.Black.copy(alpha = 0.28f * a), Offset(topLeft.x + 1f, y), Size(cell - 2f, line))
                y += cell * 0.2f
            }
        }
        TileStyle.CUBE -> {
            val d = cell * 0.24f
            val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
            val x1 = topLeft.x + cell - 1f; val y1 = topLeft.y + cell - 1f
            // Front face, then the lit top and the shaded right side.
            drawRect(color, Offset(x0, y0 + d), Size(x1 - x0 - d, y1 - y0 - d))
            drawPath(
                Path().apply { moveTo(x0, y0 + d); lineTo(x0 + d, y0); lineTo(x1, y0); lineTo(x1 - d, y0 + d); close() },
                lerp(color, Color.White, 0.45f).copy(alpha = a),
            )
            drawPath(
                Path().apply { moveTo(x1 - d, y0 + d); lineTo(x1, y0); lineTo(x1, y1 - d); lineTo(x1 - d, y1); close() },
                lerp(color, Color.Black, 0.4f).copy(alpha = a),
            )
        }
        TileStyle.GEM -> {
            val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
            val x1 = topLeft.x + cell - 1f; val y1 = topLeft.y + cell - 1f
            val m = cell * 0.28f
            val ix0 = x0 + m; val iy0 = y0 + m; val ix1 = x1 - m; val iy1 = y1 - m
            fun facet(c: Color, vararg p: Float) = drawPath(
                Path().apply {
                    moveTo(p[0], p[1])
                    var k = 2
                    while (k < p.size) { lineTo(p[k], p[k + 1]); k += 2 }
                    close()
                },
                c.copy(alpha = a),
            )
            facet(lerp(color, Color.White, 0.5f), x0, y0, x1, y0, ix1, iy0, ix0, iy0)
            facet(lerp(color, Color.White, 0.15f), x0, y0, ix0, iy0, ix0, iy1, x0, y1)
            facet(lerp(color, Color.Black, 0.25f), x1, y0, x1, y1, ix1, iy1, ix1, iy0)
            facet(lerp(color, Color.Black, 0.45f), x0, y1, ix0, iy1, ix1, iy1, x1, y1)
            drawRect(lerp(color, Color.White, 0.3f).copy(alpha = a), Offset(ix0, iy0), Size(ix1 - ix0, iy1 - iy0))
            drawRect(Color.White.copy(alpha = 0.7f * a), Offset(ix0 + 1f, iy0 + 1f), Size((ix1 - ix0) * 0.35f, (iy1 - iy0) * 0.35f))
        }
        TileStyle.GLASS -> {
            val r = CornerRadius(cell * 0.12f, cell * 0.12f)
            drawRoundRect(color.copy(alpha = 0.42f * a), topLeft + inset, s, r)
            drawRoundRect(lerp(color, Color.White, 0.6f).copy(alpha = 0.85f * a), topLeft + inset * 1.5f, Size(cell - 3f, cell - 3f), r, style = Stroke((cell * 0.06f).coerceAtLeast(1f)))
            drawPath(
                Path().apply {
                    moveTo(topLeft.x + cell * 0.2f, topLeft.y + cell * 0.82f)
                    lineTo(topLeft.x + cell * 0.82f, topLeft.y + cell * 0.2f)
                    lineTo(topLeft.x + cell * 0.82f, topLeft.y + cell * 0.38f)
                    lineTo(topLeft.x + cell * 0.38f, topLeft.y + cell * 0.82f)
                    close()
                },
                Color.White.copy(alpha = 0.3f * a),
            )
        }
        TileStyle.MODERN -> {
            drawRect(color, topLeft + inset, s)
            drawRect(Color.White.copy(alpha = 0.25f * a), topLeft + inset, Size(cell - 2f, cell * 0.18f))
        }
    }
}

/** Colour of the landing shadow: the style's own tone for the one-colour screens, else a lighter piece colour. */
private fun ghostColor(style: TileStyle, color: Color): Color = when (style) {
    TileStyle.PHOSPHOR -> lerp(Color.Black, Phosphor, maxOf(0.75f, monoLevel(color)))
    TileStyle.LCD -> LcdLight
    else -> lerp(color, Color.White, 0.35f)
}

/**
 * The landing shadow, the same in every style so it is always easy to find: a soft
 * see-through fill and a bold dashed border, which no block style uses, so it never
 * looks like a placed piece even in the outline styles.
 */
private fun DrawScope.drawGhost(topLeft: Offset, cell: Float, color: Color) {
    val w = (cell * 0.11f).coerceAtLeast(2f)
    val dash = cell * 0.2f
    drawRect(color.copy(alpha = 0.22f), topLeft + Offset(1f, 1f), Size(cell - 2f, cell - 2f))
    drawRect(
        color.copy(alpha = 0.95f),
        topLeft + Offset(w / 2f + 1f, w / 2f + 1f),
        Size(cell - w - 2f, cell - w - 2f),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.6f), dash * 0.3f)),
    )
}
