package com.oiuy.tetromino.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp

/**
 * How the blocks look. Each level brings the next style, a journey through the looks of
 * arcade, console and handheld screens over the decades, followed by a set of craft and
 * material looks, ending on today's flat look. These are original takes on each era's
 * general look, not copies of any one game's art, and no style uses a game's name.
 */
enum class TileStyle(val label: String) {
    /** Green phosphor monitor: one colour, each piece its own brightness, glowing edge. */
    PHOSPHOR("Phosphor"),
    /** 1984 text terminal: each block is "[]" in a chunky character-ROM font, with scanlines. */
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
    /**
     * 1989 console: 8 by 8 tiles in three patterns (white centre, solid with a corner shine,
     * two-colour) with a palette that changes every level.
     */
    CONSOLE_89("Console 1989"),
    /** 1989 handheld: the four greens of a pocket screen, with its own pattern in each piece. */
    POCKET("Pocket green"),
    /** Toy brick: solid plastic block with one round stud on top. */
    TOY_BRICK("Toy brick"),
    /** Handheld LCD: olive greys with an inset square. */
    LCD("Handheld LCD"),
    /** Early 3D: each block is a little cube with a lit top and a shaded side. */
    CUBE("Isometric cube"),
    /**
     * Blocky world: crisp 16 by 16 pixel textures, a different block for each piece (TNT, oak
     * planks, gold block, grass block, diamond ore, lapis block, obsidian; cobblestone for grey).
     */
    VOXEL("Block world"),
    /** 16-bit gloss: rounded blocks with a shaded body and a shine band. */
    GLOSS("16-bit gloss"),
    /** Late-90s arcade shine: hard dark rim, lit diagonal body, bright edges and a glint. */
    ARCADE_SHINE("Arcade shine"),
    /** Dual-screen era gloss: rounded jelly blocks with an inner glow and a glassy top. */
    DUAL_GLOSS("Dual-screen gloss"),
    /** Hard candy: rounded solid blocks with diagonal stripes and a shine. */
    CANDY("Candy"),
    /** Faceted gem: four facets around a bright centre. */
    GEM("Faceted gem"),
    /** Polished marble: solid stone with veins, a different vein for each piece. */
    MARBLE("Marble"),
    /** Frosted glass: see-through blocks with a bright rim and a diagonal shine. */
    GLASS("Glass"),
    /** Wood grain: stained wood rings in each piece's colour. */
    WOOD("Wood grain"),
    /** Circuit board: coloured solder mask with traces, gold pads and a chip. */
    CIRCUIT("Circuit board"),
    /** Stained glass: dark leading around coloured panes, a different leading per piece. */
    STAINED_GLASS("Stained glass"),
    /** Knitted: rows of V-shaped yarn stitches. */
    KNIT("Knitted"),
    /** Paper cutout: flat cards lifted off the board, with a folded corner. */
    PAPER("Paper cutout"),
    /** Holographic foil: a rainbow sheen that the pieces move through, and a sparkle. */
    HOLO("Holo foil"),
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
    val bin = hueBin(c)
    // Greys (a held piece that can't be used) stay dim.
    if (bin < 0) return 0.28f
    return 0.42f + 0.58f * bin / (MonoHues.size - 1)
}

/** Which of [MonoHues] the colour is nearest to (0..6), or -1 for a grey. */
internal fun hueBin(c: Color): Int {
    if (maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue) < 0.12f) return -1
    val h = hueOf(c)
    var best = 0
    var bestD = 999f
    for (i in MonoHues.indices) {
        val raw = kotlin.math.abs(h - MonoHues[i])
        val d = minOf(raw, 360f - raw)
        if (d < bestD) { bestD = d; best = i }
    }
    return best
}

/** Red, orange, yellow, green, cyan, blue, purple: one brightness step each. */
private val MonoHues = floatArrayOf(0f, 30f, 60f, 120f, 180f, 240f, 285f)

private val Phosphor = Color(0xFF39FF7A)
private val LcdDark = Color(0xFF1F2A12)
private val LcdLight = Color(0xFF8FA35A)

/**
 * Draw one block of [color] at [topLeft], [cell] pixels square, in [style]. [level] matters
 * only to styles whose palette changes with the level ([TileStyle.CONSOLE_89]).
 */
fun DrawScope.drawTile(style: TileStyle, topLeft: Offset, cell: Float, color: Color, ghost: Boolean = false, level: Int = 1) {
    if (ghost) {
        drawGhost(style, topLeft, cell, color, level)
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
            val slot = pieceSlot(color)
            drawTexture(TileTextures.get(style, slot, 0, TerminalTiles.SIZE) { TerminalTiles.pixels(slot) }, topLeft, cell, color)
        }
        TileStyle.CONSOLE_89 -> {
            val slot = pieceSlot(color)
            val p = ConsoleTiles.paletteFor(level)
            drawTexture(TileTextures.get(style, slot, p, ConsoleTiles.SIZE) { ConsoleTiles.pixels(slot, level) }, topLeft, cell, color, inset = 0f)
        }
        TileStyle.POCKET -> {
            val slot = pieceSlot(color)
            drawTexture(TileTextures.get(style, slot, 0, PocketTiles.SIZE) { PocketTiles.pixels(slot) }, topLeft, cell, color, inset = 0f)
        }
        TileStyle.CIRCUIT -> {
            val slot = pieceSlot(color)
            drawTexture(TileTextures.get(style, slot, 0, CircuitTiles.SIZE) { CircuitTiles.pixels(slot) }, topLeft, cell, color)
        }
        TileStyle.KNIT -> {
            val slot = pieceSlot(color)
            drawTexture(TileTextures.get(style, slot, 0, KnitTiles.SIZE) { KnitTiles.pixels(slot) }, topLeft, cell, color)
        }
        TileStyle.WOOD -> {
            val slot = pieceSlot(color)
            drawTexture(TileTextures.get(style, slot, 0, WoodTiles.SIZE) { WoodTiles.pixels(slot) }, topLeft, cell, color, smooth = true)
        }
        TileStyle.ARCADE_SHINE -> drawArcadeShine(topLeft, cell, color)
        TileStyle.DUAL_GLOSS -> drawDualGloss(topLeft, cell, color)
        TileStyle.STAINED_GLASS -> drawStainedGlass(topLeft, cell, color)
        TileStyle.PAPER -> drawPaperCutout(topLeft, cell, color)
        TileStyle.HOLO -> drawHoloFoil(topLeft, cell, color)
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
        TileStyle.TOY_BRICK -> {
            val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
            val body = cell - 2f
            drawRect(
                Brush.verticalGradient(
                    listOf(lerp(color, Color.White, 0.12f), color, lerp(color, Color.Black, 0.18f)).map { it.copy(alpha = a) },
                    startY = y0, endY = y0 + body,
                ),
                Offset(x0, y0), Size(body, body),
            )
            val edge = (cell * 0.05f).coerceAtLeast(1f)
            drawRect(lerp(color, Color.White, 0.35f).copy(alpha = a), Offset(x0, y0), Size(body, edge))
            drawRect(lerp(color, Color.Black, 0.35f).copy(alpha = a), Offset(x0, y0 + body - edge), Size(body, edge))
            // The stud: a shadow, the round top and a small highlight.
            val c = topLeft + Offset(cell / 2f, cell / 2f)
            val r = cell * 0.24f
            drawCircle(lerp(color, Color.Black, 0.4f).copy(alpha = a), r, c + Offset(cell * 0.04f, cell * 0.05f))
            drawCircle(lerp(color, Color.White, 0.1f).copy(alpha = a), r, c)
            drawCircle(lerp(color, Color.White, 0.3f).copy(alpha = a), r * 0.82f, c - Offset(r * 0.1f, r * 0.1f))
            drawCircle(Color.White.copy(alpha = 0.55f * a), r * 0.22f, c - Offset(r * 0.42f, r * 0.42f))
        }
        TileStyle.VOXEL -> drawVoxel(topLeft, cell, color)
        TileStyle.CANDY -> {
            val r = CornerRadius(cell * 0.28f, cell * 0.28f)
            val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
            val body = cell - 2f
            val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(x0, y0, x0 + body, y0 + body, r)) }
            drawPath(shape, lerp(color, Color.White, 0.08f).copy(alpha = a))
            clipPath(shape) {
                val w = cell * 0.11f
                var k = -cell
                while (k < cell * 1.2f) {
                    drawLine(Color.White.copy(alpha = 0.38f * a), Offset(x0 + k, y0 + body), Offset(x0 + k + body, y0), w)
                    k += cell * 0.32f
                }
                drawRect(lerp(color, Color.Black, 0.3f).copy(alpha = 0.6f * a), Offset(x0, y0 + body * 0.8f), Size(body, body * 0.2f))
            }
            drawOval(Color.White.copy(alpha = 0.7f * a), Offset(x0 + body * 0.16f, y0 + body * 0.12f), Size(body * 0.3f, body * 0.18f))
        }
        TileStyle.MARBLE -> {
            val x0 = topLeft.x + 1f; val y0 = topLeft.y + 1f
            val body = cell - 2f
            drawRect(lerp(color, Color.White, 0.35f).copy(alpha = a), Offset(x0, y0), Size(body, body))
            // Each piece gets its own vein so the pieces still look different from each other.
            val v = Math.floorMod(hueBin(color), MarbleVeins.size)
            val p = MarbleVeins[v]
            fun pt(i: Int) = Offset(x0 + p[i] * body, y0 + p[i + 1] * body)
            val vein = Path().apply {
                moveTo(pt(0).x, pt(0).y)
                quadraticTo(pt(2).x, pt(2).y, pt(4).x, pt(4).y)
                quadraticTo(pt(6).x, pt(6).y, pt(8).x, pt(8).y)
            }
            drawPath(vein, lerp(color, Color.Black, 0.35f).copy(alpha = 0.75f * a), style = Stroke((cell * 0.05f).coerceAtLeast(1f)))
            drawPath(vein, Color.White.copy(alpha = 0.55f * a), style = Stroke((cell * 0.02f).coerceAtLeast(0.8f)))
            val edge = (cell * 0.05f).coerceAtLeast(1f)
            drawRect(Color.White.copy(alpha = 0.45f * a), Offset(x0, y0), Size(body, edge))
            drawRect(Color.White.copy(alpha = 0.3f * a), Offset(x0, y0), Size(edge, body))
            drawRect(lerp(color, Color.Black, 0.45f).copy(alpha = a), Offset(x0, y0 + body - edge), Size(body, edge))
            drawRect(lerp(color, Color.Black, 0.35f).copy(alpha = a), Offset(x0 + body - edge, y0), Size(edge, body))
        }
        TileStyle.MODERN -> {
            drawRect(color, topLeft + inset, s)
            drawRect(Color.White.copy(alpha = 0.25f * a), topLeft + inset, Size(cell - 2f, cell * 0.18f))
        }
    }
}

/**
 * The landing shadow: each style's own outline, as before, made bright enough to see on
 * every board. The one-colour screens use their own tone at near full brightness.
 */
private fun DrawScope.drawGhost(style: TileStyle, topLeft: Offset, cell: Float, color: Color, level: Int) {
    val a = color.alpha
    when (style) {
        TileStyle.PHOSPHOR -> {
            val tone = lerp(Color.Black, Phosphor, maxOf(0.9f, monoLevel(color)))
            val w = (cell * 0.08f).coerceAtLeast(2f)
            drawRect(tone.copy(alpha = 0.16f * a), topLeft + Offset(2f, 2f), Size(cell - 4f, cell - 4f))
            drawRect(tone.copy(alpha = a), topLeft + Offset(w / 2f + 2f, w / 2f + 2f), Size(cell - w - 4f, cell - w - 4f), style = Stroke(w))
        }
        TileStyle.VECTOR -> {
            val w = (cell * 0.08f).coerceAtLeast(1.5f)
            drawRect(lerp(color, Color.White, 0.3f).copy(alpha = 0.8f * a), topLeft + Offset(3f, 3f), Size(cell - 6f, cell - 6f), style = Stroke(w * 0.8f))
        }
        TileStyle.LCD -> {
            val tone = lerp(LcdLight, LcdDark, monoLevel(color))
            drawRect(tone.copy(alpha = 0.85f * a), topLeft + Offset(2f, 2f), Size(cell - 4f, cell - 4f), style = Stroke((cell * 0.07f).coerceAtLeast(2f)))
        }
        TileStyle.POCKET -> {
            val w = (cell * 0.08f).coerceAtLeast(2f)
            drawRect(Color(PocketTiles.Shades[3]).copy(alpha = 0.9f * a), topLeft + Offset(w / 2f + 1f, w / 2f + 1f), Size(cell - w - 2f, cell - w - 2f), style = Stroke(w))
        }
        TileStyle.CONSOLE_89 -> {
            val tone = Color(ConsoleTiles.mainColor(pieceSlot(color), level))
            val w = (cell * 0.07f).coerceAtLeast(2f)
            drawRect(tone.copy(alpha = 0.25f * a), topLeft + Offset(1f, 1f), Size(cell - 2f, cell - 2f))
            drawRect(lerp(tone, Color.White, 0.2f).copy(alpha = 0.95f * a), topLeft + Offset(w / 2f + 1f, w / 2f + 1f), Size(cell - w - 2f, cell - w - 2f), style = Stroke(w))
        }
        else -> {
            val w = (cell * 0.06f).coerceAtLeast(2f)
            drawRect(lerp(color, Color.White, 0.2f).copy(alpha = 0.3f * a), topLeft + Offset(1f, 1f), Size(cell - 2f, cell - 2f))
            drawRect(lerp(color, Color.White, 0.3f).copy(alpha = 0.92f * a), topLeft + Offset(w / 2f + 1f, w / 2f + 1f), Size(cell - w - 2f, cell - w - 2f), style = Stroke(w))
        }
    }
}

/**
 * Marble veins as five points in 0..1 of the block: start, bend, middle, bend, end.
 * One per piece colour (see [hueBin]); greys use the last.
 */
private val MarbleVeins = listOf(
    floatArrayOf(0f, 0.2f, 0.35f, 0.1f, 0.5f, 0.45f, 0.7f, 0.85f, 1f, 0.7f),
    floatArrayOf(0.1f, 1f, 0.2f, 0.6f, 0.5f, 0.55f, 0.85f, 0.5f, 0.9f, 0f),
    floatArrayOf(0f, 0.6f, 0.3f, 0.75f, 0.55f, 0.4f, 0.75f, 0.1f, 1f, 0.25f),
    floatArrayOf(0.3f, 0f, 0.15f, 0.35f, 0.45f, 0.55f, 0.8f, 0.7f, 0.65f, 1f),
    floatArrayOf(0f, 0.85f, 0.4f, 0.95f, 0.55f, 0.6f, 0.65f, 0.25f, 1f, 0.15f),
    floatArrayOf(0.7f, 0f, 0.9f, 0.35f, 0.6f, 0.5f, 0.3f, 0.65f, 0f, 0.95f),
    floatArrayOf(0f, 0.4f, 0.25f, 0.55f, 0.5f, 0.3f, 0.8f, 0.05f, 1f, 0.45f),
    floatArrayOf(0.2f, 0f, 0.4f, 0.3f, 0.35f, 0.6f, 0.3f, 0.85f, 0.55f, 1f),
)
