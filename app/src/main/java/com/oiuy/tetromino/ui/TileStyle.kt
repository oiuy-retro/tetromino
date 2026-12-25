package com.oiuy.tetromino.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.lerp

/**
 * How the blocks look. Each level brings the next style, a journey through the looks of
 * arcade, console and handheld screens over the decades, followed by a set of craft and
 * material looks, ending on today's flat look. These are original takes on each era's
 * general look, not copies of any one game's art, and no style uses a game's name.
 */
enum class TileStyle(val label: String) {
    /** Green phosphor monitor: filled blocks, each piece its own brightness and surface shading. */
    PHOSPHOR("Phosphor"),
    /** 1984 text terminal: each block is "[]" in a chunky character-ROM font, with scanlines. */
    TERMINAL("Terminal"),
    /** Vector display: filled blocks in bright neon colours with a glowing frame and bloom. */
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
    /** Handheld LCD: olive dot-matrix tiles, a different shading for each piece, light gaps. */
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
    /** Jewel cuts: a gem with a different cut for each piece, on a dark setting. */
    JEWEL("Jewel cuts"),
    /** Jelly blobs: round, shiny jelly that joins up with neighbours of the same piece. */
    JELLY("Jelly blobs"),
    /** Lucky dice: each piece has its own number of pips. */
    DICE("Lucky dice"),
    /** 16-bit world: chunky 16 by 16 pixel-art platformer blocks, a different motif per piece. */
    PLATFORM_16("16-bit world"),
    /** LED marquee: bright circular glowing LED bulb clusters in a dark cabinet housing. */
    LED_MARQUEE("LED marquee"),
    /** Pinball chrome: metallic chrome bezel around a glowing backlit plastic dome. */
    PINBALL("Pinball chrome"),
    /** Arcade steel: heavy bevelled gunmetal steel frame with corner bolts and a glowing core. */
    ARCADE_STEEL("Arcade steel"),
    /** Coin-op '88: chunky 16 by 16 pixel-art arcade tiles with dithered cores and diagonal gleam. */
    COIN_OP("Coin-op '88"),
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
 * only to styles whose palette changes with the level ([TileStyle.CONSOLE_89]). [joins] says
 * which sides touch a block of the same piece (see [Joins]), for the style whose blocks run
 * together ([TileStyle.JELLY]).
 */
fun DrawScope.drawTile(style: TileStyle, topLeft: Offset, cell: Float, color: Color, ghost: Boolean = false, level: Int = 1, joins: Int = 0) {
    if (ghost) {
        drawGhost(style, topLeft, cell, color, level)
        return
    }
    val a = color.alpha
    val inset = Offset(1f, 1f)
    val s = Size(cell - 2f, cell - 2f)
    when (style) {
        TileStyle.PHOSPHOR -> drawPhosphor(topLeft, cell, color)
        TileStyle.VECTOR -> drawVectorNeon(topLeft, cell, color)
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
        TileStyle.LCD -> drawLcd(topLeft, cell, color)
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
        TileStyle.JEWEL, TileStyle.JELLY, TileStyle.DICE, TileStyle.LED_MARQUEE, TileStyle.PINBALL, TileStyle.ARCADE_STEEL ->
            drawPainted(style, topLeft, cell, color, joins)
        TileStyle.PLATFORM_16 -> {
            val slot = pieceSlot(color)
            drawTexture(TileTextures.get(style, slot, 0, Platform16Tiles.SIZE) { Platform16Tiles.pixels(slot) }, topLeft, cell, color, inset = 0f)
        }
        TileStyle.COIN_OP -> {
            val slot = pieceSlot(color)
            drawTexture(TileTextures.get(style, slot, 0, CoinOpTiles.SIZE) { CoinOpTiles.pixels(slot) }, topLeft, cell, color, inset = 0f)
        }
        TileStyle.MODERN -> {
            drawRect(color, topLeft + inset, s)
            drawRect(Color.White.copy(alpha = 0.25f * a), topLeft + inset, Size(cell - 2f, cell * 0.18f))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Readable Phosphor, Vector neon and Handheld LCD.
// Blocks are filled, so an empty cell boxed in on all sides is plainly empty, and each cell is
// inset so neighbouring blocks are separated by a gap. No piece uses a symbol: pieces differ by
// brightness, colour or a surface shading that covers the whole block.
// ---------------------------------------------------------------------------------------------

/** Piece slot 0..6 (Z, L, O, S, I, J, T by hue), or -1 for grey blocks such as garbage. */
private fun slotOf(c: Color): Int = hueBin(c)

private fun DrawScope.bevelEdges(x: Float, y: Float, s: Float, b: Float, light: Color, dark: Color) {
    drawRect(light, Offset(x, y), Size(s, b))
    drawRect(light, Offset(x, y), Size(b, s))
    drawRect(dark, Offset(x, y + s - b), Size(s, b))
    drawRect(dark, Offset(x + s - b, y), Size(b, s))
}

private fun DrawScope.horizontalLines(x: Float, y: Float, s: Float, col: Color, step: Float, lw: Float) {
    var yy = y
    while (yy < y + s) {
        drawRect(col, Offset(x, yy), Size(s, lw.coerceAtMost(y + s - yy)))
        yy += step
    }
}

private fun DrawScope.verticalLines(x: Float, y: Float, s: Float, col: Color, step: Float, lw: Float) {
    var xx = x + step / 2f
    while (xx < x + s) {
        drawRect(col, Offset(xx, y), Size(lw, s))
        xx += step
    }
}

/** Diagonal hatch of "/" lines, clipped to the block. */
private fun DrawScope.diagonalHatch(x: Float, y: Float, s: Float, col: Color, step: Float, lw: Float) {
    clipRect(x, y, x + s, y + s) {
        var k = -s
        while (k < s + s) {
            drawLine(col, Offset(x + k, y + s), Offset(x + k + s, y), strokeWidth = lw)
            k += step
        }
    }
}

private fun DrawScope.checkerShade(x: Float, y: Float, s: Float, col: Color, n: Int) {
    val q = s / n
    for (i in 0 until n) for (j in 0 until n) {
        if ((i + j) % 2 == 0) drawRect(col, Offset(x + i * q, y + j * q), Size(q, q))
    }
}

private fun DrawScope.ditherShade(x: Float, y: Float, s: Float, col: Color, px: Float) {
    var row = 0
    var yy = y
    while (yy < y + s) {
        var xx = x + if (row % 2 == 1) px else 0f
        while (xx < x + s) {
            drawRect(col, Offset(xx, yy), Size(px.coerceAtMost(x + s - xx), px.coerceAtMost(y + s - yy)))
            xx += 2 * px
        }
        yy += px
        row++
    }
}

/** Soft outer bloom: one shared mask per style, tinted to the block's colour. */
private val PhosphorBloom = BloomMask(insetFrac = 0.08f, radiusFrac = 0.05f, strength = 0.4f, passes = 1)
private val NeonBloom = BloomMask(insetFrac = 0.11f, radiusFrac = 0.12f, strength = 0.9f, passes = 3)

private fun DrawScope.drawBloom(topLeft: Offset, cell: Float, bloom: BloomMask, color: Color, alpha: Float) {
    val img = bloom.image
    val block = cell * (1f - 2f * bloom.insetFrac)
    val pad = block * bloom.padFrac
    val x0 = topLeft.x + cell * bloom.insetFrac - pad
    val y0 = topLeft.y + cell * bloom.insetFrac - pad
    val side = block + 2 * pad
    drawImage(
        img, IntOffset.Zero, IntSize(img.width, img.height),
        IntOffset(x0.roundToInt(), y0.roundToInt()), IntSize(side.roundToInt().coerceAtLeast(1), side.roundToInt().coerceAtLeast(1)),
        alpha = alpha, colorFilter = ColorFilter.tint(color.copy(alpha = 1f)), filterQuality = FilterQuality.Low,
    )
}

/**
 * How solid to draw a finished block picture while it fades at alpha [a]. The block's fill lies
 * over a layer of strength [under] (its glow, or the gap colour), and the two fading one over
 * the other look a little more solid than one picture at [a] would.
 */
private fun fadeOver(a: Float, under: Float): Float = 1f - (1f - under * a) * (1f - a)

private val PhosphorLevels = floatArrayOf(0.46f, 0.56f, 0.66f, 0.75f, 0.84f, 0.92f, 1.0f) // Z L O S I J T

private fun DrawScope.drawPhosphor(topLeft: Offset, cell: Float, color: Color) {
    val a = color.alpha
    val slot = slotOf(color)
    drawSprite(TileSprites.get(TileStyle.PHOSPHOR, slot, cell, PhosphorBloom.spill) { paintPhosphor(it, cell, slot) }, topLeft, fadeOver(a, PhosphorBloom.strength))
    // The line-clear flash and hard-drop glow lighten the colour: show that as a white wash.
    val white = whiteness(color)
    val g = cell * 0.08f
    if (white > 0.01f) drawRect(Color.White.copy(alpha = white * a), topLeft + Offset(g, g), Size(cell - 2 * g, cell - 2 * g))
}

/** The whole Phosphor block for one piece, drawn once into [TileSprites]. */
private fun DrawScope.paintPhosphor(topLeft: Offset, cell: Float, slot: Int) {
    val level = if (slot < 0) 0.34f else PhosphorLevels[slot]
    val tone = lerp(Color.Black, Phosphor, level)
    val g = cell * 0.08f
    val x0 = topLeft.x + g
    val y0 = topLeft.y + g
    val s = cell - 2 * g
    drawBloom(topLeft, cell, PhosphorBloom, tone, 1f)
    drawRect(tone, Offset(x0, y0), Size(s, s))
    val dark = lerp(tone, Color.Black, 0.62f).copy(alpha = 0.9f)
    val light = lerp(tone, Color.White, 0.45f).copy(alpha = 0.8f)
    when (slot) {
        0 -> drawRect(lerp(tone, Color.White, 0.08f), Offset(x0, y0), Size(s, s)) // solid bright
        1 -> clipRect(x0, y0, x0 + s, y0 + s) { horizontalLines(x0, y0, s, dark, cell * 0.13f, cell * 0.045f) }
        2 -> diagonalHatch(x0, y0, s, dark, cell * 0.16f, cell * 0.04f)
        3 -> clipRect(x0, y0, x0 + s, y0 + s) { checkerShade(x0, y0, s, lerp(tone, Color.Black, 0.45f).copy(alpha = 0.75f), 6) }
        4 -> bevelEdges(x0, y0, s, cell * 0.11f, Color.Black.copy(alpha = 0.45f), light) // recessed bevel
        5 -> { // double-framed core
            val w = (cell * 0.05f).coerceAtLeast(1.5f)
            drawRect(dark, Offset(x0 + cell * 0.07f + w / 2, y0 + cell * 0.07f + w / 2), Size(s - cell * 0.14f - w, s - cell * 0.14f - w), style = Stroke(w))
            drawRect(dark, Offset(x0 + cell * 0.19f + w / 2, y0 + cell * 0.19f + w / 2), Size(s - cell * 0.38f - w, s - cell * 0.38f - w), style = Stroke(w))
            drawRect(lerp(tone, Color.White, 0.25f), Offset(x0 + cell * 0.27f, y0 + cell * 0.27f), Size(s - cell * 0.54f, s - cell * 0.54f))
        }
        6 -> clipRect(x0, y0, x0 + s, y0 + s) { verticalLines(x0, y0, s, dark, cell * 0.15f, cell * 0.045f) }
        else -> { // grey: dim plain fill with a thin dark edge
            drawRect(Color.Black.copy(alpha = 0.35f), Offset(x0, y0), Size(s, s), style = Stroke((cell * 0.04f).coerceAtLeast(1f)))
        }
    }
}

private fun DrawScope.drawVectorNeon(topLeft: Offset, cell: Float, color: Color) {
    val slot = slotOf(color)
    val col = if (slot < 0) Color(0xFF8A8A96) else color.copy(alpha = 1f)
    if (color.alpha == 1f && (slot < 0 || col == Color(slotColor(slot)))) {
        drawSprite(TileSprites.get(TileStyle.VECTOR, slot, cell, NeonBloom.spill) { paintVectorNeon(it, cell, col, 1f) }, topLeft, 1f)
    } else {
        // Fading, or lit by the hard-drop ring or a flash. That changes every frame, so draw it directly.
        paintVectorNeon(topLeft, cell, col, color.alpha)
    }
}

private fun DrawScope.paintVectorNeon(topLeft: Offset, cell: Float, col: Color, a: Float) {
    val g = cell * 0.11f
    val x0 = topLeft.x + g
    val y0 = topLeft.y + g
    val s = cell - 2 * g
    drawBloom(topLeft, cell, NeonBloom, col, a)
    drawRect(lerp(col, Color.White, 0.12f).copy(alpha = a), Offset(x0, y0), Size(s, s))
    val fw = (cell * 0.07f).coerceAtLeast(2f)
    drawRect(lerp(col, Color.White, 0.62f).copy(alpha = a), Offset(x0 + fw / 2, y0 + fw / 2), Size(s - fw, s - fw), style = Stroke(fw))
}

private val LcdGap = Color(0xFF8A9C5C)
private val LcdDarkOlive = Color(0xFF4A5C2A)

private fun DrawScope.drawLcd(topLeft: Offset, cell: Float, color: Color) {
    val a = color.alpha
    val slot = slotOf(color)
    drawSprite(TileSprites.get(TileStyle.LCD, slot, cell, 0f) { paintLcd(it, cell, slot) }, topLeft, fadeOver(a, 1f))
    val white = whiteness(color)
    val g = cell * 0.08f
    if (white > 0.01f && slot >= 0) drawRect(Color.White.copy(alpha = white * 0.8f * a), topLeft + Offset(g, g), Size(cell - 2 * g, cell - 2 * g))
}

/** The whole Handheld LCD block for one piece, drawn once into [TileSprites]. */
private fun DrawScope.paintLcd(topLeft: Offset, cell: Float, slot: Int) {
    // Light olive gap: the whole picture is painted, up to its last whole pixel so neighbours meet
    // with no seam; the tile is inset.
    drawRect(LcdGap)
    val g = cell * 0.08f
    val x0 = topLeft.x + g
    val y0 = topLeft.y + g
    val s = cell - 2 * g
    fun fill(c: Color) = drawRect(c, Offset(x0, y0), Size(s, s))
    when (slot) {
        0 -> fill(Color(0xFF3E4E24)) // solid dark
        1 -> { // light dither fill
            fill(LcdDarkOlive)
            clipRect(x0, y0, x0 + s, y0 + s) { ditherShade(x0, y0, s, Color(0xFFB4C67C), (cell / 12f).coerceAtLeast(1.5f)) }
        }
        2 -> { // recessed bevel
            fill(Color(0xFF6E8240))
            bevelEdges(x0, y0, s, cell * 0.12f, Color(0xFF2A3618), Color(0xFFB8CA80))
        }
        3 -> { // double border tile
            fill(Color(0xFFA3B56A))
            val w = (cell * 0.06f).coerceAtLeast(1.5f)
            drawRect(LcdDark, Offset(x0 + cell * 0.06f + w / 2, y0 + cell * 0.06f + w / 2), Size(s - cell * 0.12f - w, s - cell * 0.12f - w), style = Stroke(w))
            drawRect(LcdDark, Offset(x0 + cell * 0.18f + w / 2, y0 + cell * 0.18f + w / 2), Size(s - cell * 0.36f - w, s - cell * 0.36f - w), style = Stroke(w))
        }
        4 -> { // fine hatch
            fill(Color(0xFF93A85E))
            diagonalHatch(x0, y0, s, LcdDark, cell * 0.15f, cell * 0.045f)
        }
        5 -> { // medium solid
            fill(Color(0xFF7C9050))
            drawRect(LcdDark.copy(alpha = 0.7f), Offset(x0, y0), Size(s, s), style = Stroke((cell * 0.03f).coerceAtLeast(1f)))
        }
        6 -> { // dark core, light rim
            fill(Color(0xFFA8BA70))
            val b = cell * 0.16f
            drawRect(Color(0xFF46582A), Offset(x0 + b, y0 + b), Size(s - 2 * b, s - 2 * b))
        }
        else -> { // grey blocks: flat slate olive with a dark edge
            fill(Color(0xFF5C6650))
            drawRect(LcdDark.copy(alpha = 0.8f), Offset(x0, y0), Size(s, s), style = Stroke((cell * 0.04f).coerceAtLeast(1f)))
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
            val g = cell * 0.08f
            val w = (cell * 0.055f).coerceAtLeast(2f)
            drawRect(Phosphor.copy(alpha = 0.85f * a), topLeft + Offset(g, g), Size(cell - 2 * g, cell - 2 * g), style = Stroke(w))
        }
        TileStyle.VECTOR -> {
            val g = cell * 0.10f
            val w = (cell * 0.05f).coerceAtLeast(2f)
            drawRect(lerp(color, Color.White, 0.35f).copy(alpha = 0.85f * a), topLeft + Offset(g, g), Size(cell - 2 * g, cell - 2 * g), style = Stroke(w))
        }
        TileStyle.LCD -> {
            val g = cell * 0.08f
            drawRect(LcdLight.copy(alpha = 0.95f * a), topLeft + Offset(g, g), Size(cell - 2 * g, cell - 2 * g), style = Stroke((cell * 0.06f).coerceAtLeast(2f)))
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
        TileStyle.JELLY, TileStyle.DICE, TileStyle.PINBALL -> { // round-cornered blocks cast a round-cornered shadow
            val w = (cell * 0.06f).coerceAtLeast(2f)
            val r = CornerRadius(cell * 0.26f)
            drawRoundRect(lerp(color, Color.White, 0.2f).copy(alpha = 0.3f * a), topLeft + Offset(1f, 1f), Size(cell - 2f, cell - 2f), r)
            drawRoundRect(lerp(color, Color.White, 0.3f).copy(alpha = 0.92f * a), topLeft + Offset(w / 2f + 1f, w / 2f + 1f), Size(cell - w - 2f, cell - w - 2f), r, style = Stroke(w))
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
