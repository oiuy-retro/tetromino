package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Small helpers for the styles drawn from little pixel textures (voxel, 1989 console,
 * pocket green, terminal, circuit board, knitted, wood). Every texture is made here from
 * simple rules and hand-made pixel maps, not taken from any game, and is built once and
 * kept in [TileTextures], so nothing loops over pixels while a frame is drawn.
 */
internal object Px {
    /** A fixed pseudo-random value in 0..1 for a pixel, so each texture is the same every time. */
    fun noise(x: Int, y: Int, salt: Int): Float {
        var h = x * 374761393 + y * 668265263 + salt * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f
    }

    /** Smooth value noise in 0..1 at ([x], [y]) on a grid [scale] pixels wide. */
    fun smooth(x: Float, y: Float, scale: Float, salt: Int): Float {
        val gx = x / scale; val gy = y / scale
        val ix = kotlin.math.floor(gx).toInt(); val iy = kotlin.math.floor(gy).toInt()
        val fx = gx - ix; val fy = gy - iy
        val sx = fx * fx * (3 - 2 * fx); val sy = fy * fy * (3 - 2 * fy)
        val top = noise(ix, iy, salt) + (noise(ix + 1, iy, salt) - noise(ix, iy, salt)) * sx
        val bottom = noise(ix, iy + 1, salt) + (noise(ix + 1, iy + 1, salt) - noise(ix, iy + 1, salt)) * sx
        return top + (bottom - top) * sy
    }

    /** Opaque ARGB from a 0xRRGGBB value. */
    fun rgb(hex: Int): Int = hex or (0xFF shl 24)

    /** ARGB between [a] and [b] (0 = a, 1 = b), alpha included. */
    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun ch(s: Int) = (((a ushr s) and 0xFF) + ((((b ushr s) and 0xFF) - ((a ushr s) and 0xFF)) * k)).roundToInt()
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** [c] with its alpha set to [a] (0..1). */
    fun alpha(c: Int, a: Float): Int = (c and 0xFFFFFF) or ((a * 255).roundToInt().coerceIn(0, 255) shl 24)

    /** [c] with its red, green and blue scaled by [f], alpha kept. */
    fun shade(c: Int, f: Float): Int {
        fun ch(s: Int) = (((c ushr s) and 0xFF) * f).roundToInt().coerceIn(0, 255)
        return (c and (0xFF shl 24)) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** One of [shades] for [v] in 0..1: below cuts[0] gives shades[0], and so on. */
    fun pick(v: Float, shades: IntArray, cuts: FloatArray): Int {
        for (i in cuts.indices) if (v < cuts[i]) return shades[i]
        return shades[cuts.size]
    }

    fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float = sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by))

    /** A pixel map: each character of [rows] looks up its colour in [legend]; others are see-through. */
    fun map(rows: List<String>, legend: Map<Char, Int>): IntArray {
        val w = rows[0].length
        require(rows.all { it.length == w }) { "ragged pixel map" }
        val out = IntArray(w * rows.size)
        for (y in rows.indices) for (x in 0 until w) out[y * w + x] = legend[rows[y][x]] ?: 0
        return out
    }
}

/**
 * Which piece a block colour belongs to, 0..6 (red Z, orange L, yellow O, green S, cyan I,
 * blue J, purple T), or -1 for grey (a held piece that can't be used).
 */
internal fun pieceSlot(c: Color): Int = hueBin(c)

/** Each piece's own colour, by [pieceSlot]; [SlotGrey] is the grey. */
internal val SlotColors = intArrayOf(
    0xFFF00000.toInt(), 0xFFF0A000.toInt(), 0xFFF0F000.toInt(), 0xFF00F000.toInt(),
    0xFF00F0F0.toInt(), 0xFF0000F0.toInt(), 0xFFA000F0.toInt(),
)
internal const val SlotGrey = 0xFF7C7C84.toInt()

internal fun slotColor(slot: Int): Int = if (slot in SlotColors.indices) SlotColors[slot] else SlotGrey

/**
 * How far a block colour has been lightened toward white (the line-clear flash and the
 * hard-drop glow do that). Piece colours have no white in them, so the smallest channel
 * tells. Textured styles show it as a white wash over the texture.
 */
internal fun whiteness(c: Color): Float = if (hueBin(c) < 0) 0f else minOf(c.red, c.green, c.blue)

/** The textures, made once for each style, piece and variant, then reused every frame. */
internal object TileTextures {
    private val cache = HashMap<Int, ImageBitmap>()

    fun get(style: TileStyle, slot: Int, variant: Int, width: Int, height: Int = width, pixels: () -> IntArray): ImageBitmap {
        val key = ((style.ordinal * 16) + (slot + 1)) * 64 + variant
        return cache.getOrPut(key) {
            Bitmap.createBitmap(pixels(), width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }
}

/**
 * Draw a texture over one block. The edges are snapped to whole screen pixels so blocks
 * line up with no seams, and pixel textures are scaled with hard edges (no smoothing).
 */
internal fun DrawScope.drawTexture(
    img: ImageBitmap,
    topLeft: Offset,
    cell: Float,
    color: Color,
    inset: Float = 1f,
    smooth: Boolean = false,
) {
    val x0 = (topLeft.x + inset).roundToInt()
    val y0 = (topLeft.y + inset).roundToInt()
    val x1 = (topLeft.x + cell - inset).roundToInt()
    val y1 = (topLeft.y + cell - inset).roundToInt()
    val w = (x1 - x0).coerceAtLeast(1)
    val h = (y1 - y0).coerceAtLeast(1)
    drawImage(
        img,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(img.width, img.height),
        dstOffset = IntOffset(x0, y0),
        dstSize = IntSize(w, h),
        alpha = color.alpha,
        filterQuality = if (smooth) FilterQuality.Low else FilterQuality.None,
    )
    val lit = whiteness(color)
    if (lit > 0.01f) {
        drawRect(Color.White.copy(alpha = (lit * 0.85f * color.alpha).coerceAtMost(1f)), Offset(x0.toFloat(), y0.toFloat()), Size(w.toFloat(), h.toFloat()))
    }
}

/**
 * 1989 console: 8 by 8 tiles in three patterns (white centre, solid with a corner shine,
 * and a two-colour tile), coloured from a palette that changes every level, ten palettes
 * in turn. Each piece has its own pattern and colour pair, so all seven stay different.
 */
object ConsoleTiles {
    const val SIZE = 8

    /** Three colours per level (A, B, C). */
    internal val Palettes: List<IntArray> = listOf(
        intArrayOf(0x0058F8, 0x3CBCFC, 0xF8B800),
        intArrayOf(0x00A800, 0xB8F818, 0xF87858),
        intArrayOf(0xD800CC, 0xF878F8, 0x3CBCFC),
        intArrayOf(0x0058F8, 0x58D854, 0xF8B800),
        intArrayOf(0xE40058, 0x58F898, 0x6888FC),
        intArrayOf(0x58F898, 0x6888FC, 0xF83800),
        intArrayOf(0xF83800, 0xF8B800, 0x0078F8),
        intArrayOf(0x6844FC, 0xA80020, 0x00B800),
        intArrayOf(0x0058F8, 0xF83800, 0xF8B800),
        intArrayOf(0xF83800, 0xFCA044, 0x00A844),
    ).map { p -> IntArray(3) { Px.rgb(p[it]) } }

    enum class Pattern { WHITE_CENTRE, SHINE, TWO_TONE }

    fun paletteFor(level: Int): Int = Math.floorMod(level - 1, Palettes.size)

    /** Pattern and the two palette colours (ring, fill) for a piece. */
    internal fun look(slot: Int, level: Int): Triple<Pattern, Int, Int> {
        val p = Palettes[paletteFor(level)]
        return when (slot) {
            6 -> Triple(Pattern.WHITE_CENTRE, p[0], p[0]) // T
            2 -> Triple(Pattern.WHITE_CENTRE, p[1], p[1]) // O
            4 -> Triple(Pattern.WHITE_CENTRE, p[2], p[2]) // I
            5 -> Triple(Pattern.SHINE, p[0], p[0]) // J
            3 -> Triple(Pattern.SHINE, p[1], p[1]) // S
            0 -> Triple(Pattern.SHINE, p[2], p[2]) // Z
            1 -> Triple(Pattern.TWO_TONE, p[0], p[1]) // L
            else -> Triple(Pattern.SHINE, Px.rgb(0x7C7C7C), Px.rgb(0x7C7C7C))
        }
    }

    /** Main colour of a piece at a level (used for its landing shadow). */
    internal fun mainColor(slot: Int, level: Int): Int = look(slot, level).second

    fun pixels(slot: Int, level: Int): IntArray {
        val (pattern, ring, fill) = look(slot, level)
        val white = Px.rgb(0xFCFCFC)
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until 7) for (x in 0 until 7) {
            val edge = x == 0 || y == 0 || x == 6 || y == 6
            out[y * SIZE + x] = when (pattern) {
                Pattern.WHITE_CENTRE -> if (x == 0 && y == 0) white else if (edge) ring else white
                Pattern.SHINE -> if ((x == 0 && y == 0) || (y == 1 && x in 1..2) || (x == 1 && y == 2)) white else ring
                Pattern.TWO_TONE -> if (x == 0 && y == 0) white else if (edge) ring else if (x == 1 && y == 1) white else fill
            }
        }
        // Row 7 and column 7 stay see-through: the dark gap between tiles.
        return out
    }
}

/**
 * Pocket green: the four shades of a 1989 handheld's green screen, with a different
 * pattern drawn into each piece's 8 by 8 tile.
 */
object PocketTiles {
    const val SIZE = 8
    internal val Shades = intArrayOf(Px.rgb(0x0F380F), Px.rgb(0x306230), Px.rgb(0x8BAC0F), Px.rgb(0x9BBC0F))

    private fun frame(vararg inner: String): List<String> =
        listOf("0000000.") + inner.map { "0" + it + "0." } + listOf("0000000.", "........")

    private val Maps: List<List<String>> = listOf(
        frame("11111", "11311", "13331", "11311", "11111"), // Z: cross
        frame("22222", "20002", "20202", "20002", "22222"), // L: ring
        frame("11111", "13331", "13031", "13331", "11111"), // O: inset square
        frame("23232", "32323", "23232", "32323", "23232"), // S: checker
        frame("33333", "33333", "11111", "33333", "33333"), // I: bar
        frame("33333", "31313", "33333", "31313", "33333"), // J: dots
        frame("33332", "32221", "32221", "32221", "21111"), // T: raised
        frame("11111", "11111", "11111", "11111", "11111"), // grey
    )

    fun pixels(slot: Int): IntArray {
        val m = Maps[if (slot in 0..6) slot else 7]
        return Px.map(m, mapOf('0' to Shades[0], '1' to Shades[1], '2' to Shades[2], '3' to Shades[3]))
    }
}

/**
 * Text terminal: each block is the pair of square brackets "[]" in a chunky character-ROM
 * font, with a faint scanline on every other row.
 */
object TerminalTiles {
    const val SIZE = 16
    private val Glyph = listOf(
        "................",
        "................",
        "..####....####..",
        "..####....####..",
        "..##........##..",
        "..##........##..",
        "..##........##..",
        "..##........##..",
        "..##........##..",
        "..##........##..",
        "..##........##..",
        "..##........##..",
        "..####....####..",
        "..####....####..",
        "................",
        "................",
    )

    fun pixels(slot: Int): IntArray {
        val base = slotColor(slot)
        val ink = Px.mix(base, Px.rgb(0xFFFFFF), 0.3f)
        val back = Px.alpha(base, 0.14f)
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val c = if (Glyph[y][x] == '#') ink else back
            out[y * SIZE + x] = if (y % 2 == 1) Px.shade(c, 0.72f) else c
        }
        return out
    }
}

/**
 * Circuit board: solder mask in the piece's colour with light traces, gold pads, vias and a
 * little chip. One hand-made layout, turned and mirrored differently for each piece.
 */
object CircuitTiles {
    const val SIZE = 16
    private val Layout = listOf(
        "......-.........",
        "......-.........",
        "..o---+.....o...",
        "..*...-.....-...",
        "......-.....-...",
        "...lcccccl..-...",
        "...lcccccl..-...",
        "---lcccccl--o...",
        "...lcccccl......",
        "...lcccccl...o--",
        "......-......*..",
        "......-.........",
        ".o----+---o.....",
        ".*.........-....",
        "...........-----",
        "...........-....",
    )

    fun pixels(slot: Int): IntArray {
        val base = slotColor(slot)
        val mask = Px.mix(base, Px.rgb(0x000000), 0.5f)
        val trace = Px.mix(base, Px.rgb(0xFFFFFF), 0.45f)
        val t = if (slot in 0..6) slot else 7
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            // Turn and mirror the layout: bit 0 mirrors left-right, bit 1 top-bottom, bit 2 swaps the axes.
            var sx = if (t and 1 != 0) SIZE - 1 - x else x
            var sy = if (t and 2 != 0) SIZE - 1 - y else y
            if (t and 4 != 0) { val k = sx; sx = sy; sy = k }
            val n = Px.noise(x, y, 70 + t)
            out[y * SIZE + x] = when (Layout[sy][sx]) {
                '-', '+' -> trace
                'o' -> Px.rgb(0xE8C35A)
                '*' -> Px.rgb(0x16120C)
                'c' -> if (n > 0.8f) Px.rgb(0x34343A) else Px.rgb(0x26262B)
                'l' -> Px.rgb(0xC8C8CC)
                else -> Px.mix(mask, Px.rgb(0x000000), 0.12f * n)
            }
        }
        return out
    }
}

/**
 * Knitted: columns of V-shaped stitches, each V two leaning loops of yarn in the piece's
 * colour (the left loop lit, the right one shaded), with dark gaps between rows.
 */
object KnitTiles {
    const val SIZE = 24
    private val Stitch = listOf(
        "LL....RR",
        "LLL..RRR",
        ".LLLRRR.",
        "..LLRR..",
        "...LR...",
        "........",
    )

    fun pixels(slot: Int): IntArray {
        val base = slotColor(slot)
        val light = Px.mix(base, Px.rgb(0xFFFFFF), 0.4f)
        val mid = Px.mix(base, Px.rgb(0xFFFFFF), 0.1f)
        val dark = Px.mix(base, Px.rgb(0x000000), 0.3f)
        val gap = Px.mix(base, Px.rgb(0x000000), 0.72f)
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val u = x % 8; val v = y % 6
            val n = Px.noise(x, y, 80 + slot)
            out[y * SIZE + x] = when (Stitch[v][u]) {
                'L' -> {
                    val c = if (v <= 1) light else mid
                    if (n > 0.85f) Px.mix(c, Px.rgb(0xFFFFFF), 0.2f) else c
                }
                'R' -> {
                    val c = if (v <= 1) mid else dark
                    if (n > 0.85f) Px.mix(c, Px.rgb(0xFFFFFF), 0.15f) else c
                }
                else -> if (n > 0.8f) dark else gap
            }
        }
        return out
    }
}

/** Wood grain: stained wood rings in the piece's colour, with a bevelled edge. Drawn smooth. */
object WoodTiles {
    const val SIZE = 32

    fun pixels(slot: Int): IntArray {
        val base = slotColor(slot)
        val k = if (slot in 0..6) slot else 7
        val light = Px.mix(Px.rgb(0xD6A86C), base, 0.5f)
        val dark = Px.mix(Px.mix(Px.rgb(0x7A4A22), base, 0.4f), Px.rgb(0x000000), 0.15f)
        val cx = -14f + k * 6f
        val cy = 46f - k * 5f
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val dx = x - cx; val dy = (y - cy) * 2.4f
            val warp = Px.smooth(x.toFloat(), y.toFloat(), 9f, 90 + k) * 4f
            val r = sqrt(dx * dx + dy * dy) + warp
            val ring = (r / 7f) % 1f
            val band = if (ring < 0.28f) 1f - kotlin.math.abs(ring - 0.14f) / 0.14f else 0f
            val fibre = Px.noise(x / 4, y, 95 + k) * 0.18f
            var c = Px.mix(light, dark, (band * 0.9f + fibre).coerceIn(0f, 1f))
            if (x == 0 || y == 0) c = Px.mix(c, Px.rgb(0xFFFFFF), 0.25f)
            if (x == SIZE - 1 || y == SIZE - 1) c = Px.mix(c, Px.rgb(0x000000), 0.3f)
            out[y * SIZE + x] = c
        }
        return out
    }
}
