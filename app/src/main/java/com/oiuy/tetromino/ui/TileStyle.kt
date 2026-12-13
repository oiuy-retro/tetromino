package com.oiuy.tetromino.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    /** Vector display: dark blocks with bright glowing outlines. */
    VECTOR("Vector neon"),
    /** Cabinet bevel: raised blocks lit from the top left. */
    BEVEL("Arcade bevel"),
    /** 8-bit: flat colour, black outline and a single pixel shine. */
    PIXEL("8-bit"),
    /** Handheld LCD: olive greys with an inset square. */
    LCD("Handheld LCD"),
    /** 16-bit gloss: rounded blocks with a shaded body and a shine band. */
    GLOSS("16-bit gloss"),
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
    val a = color.alpha
    val inset = Offset(1f, 1f)
    val s = Size(cell - 2f, cell - 2f)
    when (style) {
        TileStyle.PHOSPHOR -> {
            val tone = lerp(Color.Black, Phosphor, monoLevel(color))
            if (ghost) {
                drawRect(tone.copy(alpha = 0.6f * a), topLeft + inset * 2f, Size(cell - 4f, cell - 4f), style = Stroke(1.5f))
                return
            }
            drawRect(tone.copy(alpha = 0.35f * a), topLeft + inset, s)
            drawRect(tone.copy(alpha = a), topLeft + inset * 2f, Size(cell - 4f, cell - 4f), style = Stroke((cell * 0.09f).coerceAtLeast(1.5f)))
            // Scanline.
            drawRect(Color.Black.copy(alpha = 0.35f * a), topLeft + Offset(1f, cell * 0.5f), Size(cell - 2f, (cell * 0.06f).coerceAtLeast(1f)))
        }
        TileStyle.VECTOR -> {
            val w = (cell * 0.08f).coerceAtLeast(1.5f)
            if (ghost) {
                drawRect(color.copy(alpha = 0.5f * a), topLeft + inset * 3f, Size(cell - 6f, cell - 6f), style = Stroke(w * 0.6f))
                return
            }
            drawRect(color.copy(alpha = 0.12f * a), topLeft + inset, s)
            drawRect(color.copy(alpha = 0.3f * a), topLeft + inset * 2f, Size(cell - 4f, cell - 4f), style = Stroke(w * 2.6f))
            drawRect(lerp(color, Color.White, 0.45f).copy(alpha = a), topLeft + inset * 2f, Size(cell - 4f, cell - 4f), style = Stroke(w))
        }
        TileStyle.BEVEL -> {
            if (ghost) { drawGhost(topLeft, cell, color); return }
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
            if (ghost) { drawGhost(topLeft, cell, color); return }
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
            if (ghost) {
                drawRect(tone.copy(alpha = 0.55f * a), topLeft + inset * 2f, Size(cell - 4f, cell - 4f), style = Stroke(1.5f))
                return
            }
            val m = cell * 0.08f
            drawRect(tone.copy(alpha = a), topLeft + inset, s)
            drawRect(LcdLight.copy(alpha = 0.55f * a), topLeft + Offset(m + 1f, m + 1f), Size(cell - 2 * m - 2f, cell - 2 * m - 2f), style = Stroke((cell * 0.06f).coerceAtLeast(1f)))
            drawRect(tone.copy(alpha = a), topLeft + Offset(cell * 0.32f, cell * 0.32f), Size(cell * 0.36f, cell * 0.36f))
        }
        TileStyle.GLOSS -> {
            if (ghost) { drawGhost(topLeft, cell, color); return }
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
        TileStyle.MODERN -> {
            if (ghost) { drawGhost(topLeft, cell, color); return }
            drawRect(color, topLeft + inset, s)
            drawRect(Color.White.copy(alpha = 0.25f * a), topLeft + inset, Size(cell - 2f, cell * 0.18f))
        }
    }
}

private fun DrawScope.drawGhost(topLeft: Offset, cell: Float, color: Color) {
    drawRect(color.copy(alpha = 0.25f * color.alpha), topLeft + Offset(1f, 1f), Size(cell - 2f, cell - 2f))
    drawRect(color.copy(alpha = 0.7f * color.alpha), topLeft + Offset(2f, 2f), Size(cell - 4f, cell - 4f), style = Stroke(2f))
}
