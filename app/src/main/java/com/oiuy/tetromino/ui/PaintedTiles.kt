package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.oiuy.tetromino.game.PieceType
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Three detailed styles. Each block takes many small shapes, so it is painted once per piece and
// size into TileSprites and then costs one picture per block. The painters below are only ever
// called for a new picture. Every piece has its own shape or pattern as well as its own colour,
// and grey blocks (garbage and the held piece that can't be used) get a plain, dull version.
//
// All artwork here is original: general looks (cut gems, jelly and dice), not copies of
// any game's or maker's designs.
// ---------------------------------------------------------------------------------------------

/**
 * Which sides of a block touch another block of the same piece, for [drawTile], one bit each,
 * clockwise from the left. Only [TileStyle.JELLY] uses them.
 */
internal object Joins {
    const val LEFT = 1
    const val UP = 2
    const val RIGHT = 4
    const val DOWN = 8
}

/**
 * Gets the next level's style ready while the current level plays: one block's picture per frame
 * for each board, so that a level-up doesn't have to paint them all in a single frame.
 */
internal class StyleWarmUp {
    private var style: TileStyle? = null
    private val done = HashMap<Float, Int>()

    /** Paint the next missing picture for [style], [level] and block size [cell], showing nothing. */
    fun step(scope: DrawScope, style: TileStyle, level: Int, cell: Float) {
        if (style != this.style) {
            this.style = style
            done.clear()
        }
        val i = done[cell] ?: 0
        if (i >= PieceType.entries.size) return
        done[cell] = i + 1
        scope.clipRect(0f, 0f, 0f, 0f) { drawTile(style, Offset.Zero, cell, Color(PieceType.entries[i].argb), level = level) }
    }
}

/** Slightly deeper piece colours than the plain ones, so light and dark details both show on them. */
private val Rich = longArrayOf(0xFFE8283C, 0xFFFF7A12, 0xFFFFDE33, 0xFF2DBE4B, 0xFF27C8EC, 0xFF2F5CF5, 0xFF9C40EE)
    .map { Color(it) }
private val RichGrey = Color(0xFF7A7A86)

private fun rich(slot: Int): Color = if (slot in Rich.indices) Rich[slot] else RichGrey

private fun Color.lighter(t: Float) = lerp(this, Color.White, t)
private fun Color.darker(t: Float) = lerp(this, Color.Black, t)

private val WhiteOnly = ColorFilter.tint(Color.White)

/**
 * Draw a block of one of the painted styles: its picture, with the line-clear flash and the
 * hard-drop glow as a white copy of the same shape on top. The picture never depends on that
 * changing light, so nothing is repainted while it plays.
 */
internal fun DrawScope.drawPainted(style: TileStyle, topLeft: Offset, cell: Float, color: Color, joins: Int = 0) {
    val slot = pieceSlot(color)
    val white = whiteness(color) * color.alpha
    if (style == TileStyle.JELLY && slot >= 0) {
        drawJelly(topLeft, cell, slot, joins, color.alpha, white)
        return
    }
    val sprite = TileSprites.get(style, slot, cell, 0f) { paintTile(style, it, cell, slot) }
    drawSprite(sprite, topLeft, color.alpha)
    if (white > 0.01f) drawImage(sprite.image, topLeft, alpha = white, colorFilter = WhiteOnly)
}

/**
 * One jelly block out of its piece's sheet, which holds the block with every mix of joined
 * sides. Edges are snapped to whole screen pixels so that joined blocks meet with no seam.
 */
private fun DrawScope.drawJelly(topLeft: Offset, cell: Float, slot: Int, joins: Int, alpha: Float, white: Float) {
    val side = ceil(cell).toInt()
    val pitch = side + 2 * JELLY_PAD
    val sheet = TileSprites.get(TileStyle.JELLY, slot, 4f * pitch, 0f) { paintJellySheet(side, slot) }
    val src = IntOffset(joins % 4 * pitch + JELLY_PAD, joins / 4 * pitch + JELLY_PAD)
    val x0 = topLeft.x.roundToInt()
    val y0 = topLeft.y.roundToInt()
    val at = IntOffset(x0, y0)
    val size = IntSize((topLeft.x + cell).roundToInt() - x0, (topLeft.y + cell).roundToInt() - y0)
    drawImage(sheet.image, src, IntSize(side, side), at, size, alpha = alpha)
    if (white > 0.01f) drawImage(sheet.image, src, IntSize(side, side), at, size, alpha = white, colorFilter = WhiteOnly)
}

private fun DrawScope.paintTile(style: TileStyle, topLeft: Offset, cell: Float, slot: Int) {
    val b = Pen(this, topLeft, cell)
    when (style) {
        TileStyle.JEWEL -> b.jewel(slot)
        TileStyle.JELLY -> b.greyJelly()
        TileStyle.DICE -> b.dice(slot)
        TileStyle.LED_MARQUEE -> b.ledMarquee(slot)
        TileStyle.PINBALL -> b.pinball(slot)
        TileStyle.ARCADE_STEEL -> b.arcadeSteel(slot)
        else -> error("$style is not a painted style")
    }
}

/** Draws in block units: (0, 0) is the block's top left corner and (1, 1) its bottom right. */
private class Pen(val scope: DrawScope, val origin: Offset, val cell: Float) {
    fun at(x: Float, y: Float) = Offset(origin.x + x * cell, origin.y + y * cell)

    /** A line width of [w] blocks, but never too thin to see. */
    fun width(w: Float, min: Float = 1f) = (w * cell).coerceAtLeast(min)

    fun round(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) =
        scope.drawRoundRect(c, at(x, y), Size(w * cell, h * cell), CornerRadius(r * cell))

    fun round(x: Float, y: Float, w: Float, h: Float, r: Float, b: Brush) =
        scope.drawRoundRect(b, at(x, y), Size(w * cell, h * cell), CornerRadius(r * cell))

    /** The outline of a rounded box, drawn just inside it. */
    fun frame(x: Float, y: Float, w: Float, h: Float, r: Float, line: Float, c: Color) {
        val lw = width(line)
        val i = lw / 2f
        scope.drawRoundRect(
            c, at(x, y) + Offset(i, i), Size(w * cell - lw, h * cell - lw),
            CornerRadius((r * cell - i).coerceAtLeast(0f)), style = Stroke(lw),
        )
    }

    fun dot(x: Float, y: Float, r: Float, c: Color) = scope.drawCircle(c, r * cell, at(x, y))

    fun dot(x: Float, y: Float, r: Float, b: Brush) = scope.drawCircle(b, r * cell, at(x, y))

    fun ring(x: Float, y: Float, r: Float, line: Float, c: Color) = scope.drawCircle(c, r * cell, at(x, y), style = Stroke(width(line)))

    fun oval(x: Float, y: Float, w: Float, h: Float, c: Color) = scope.drawOval(c, at(x, y), Size(w * cell, h * cell))

    fun path(build: Path.(p: (Float, Float) -> Offset) -> Unit): Path = Path().apply { build(::at) }

    fun poly(vararg p: Float): Path = Path().apply {
        moveTo(at(p[0], p[1]).x, at(p[0], p[1]).y)
        for (k in 2 until p.size step 2) at(p[k], p[k + 1]).let { lineTo(it.x, it.y) }
        close()
    }

    fun fill(p: Path, c: Color) = scope.drawPath(p, c)

    fun stroke(p: Path, w: Float, c: Color) = scope.drawPath(p, c, style = Stroke(width(w), cap = StrokeCap.Round))

    inline fun clip(p: Path, crossinline block: () -> Unit) = scope.clipPath(p) { block() }

    fun down(c: List<Color>): Brush = Brush.verticalGradient(c, startY = origin.y, endY = origin.y + cell)

    fun glow(x: Float, y: Float, r: Float, c: List<Color>): Brush = Brush.radialGradient(c, center = at(x, y), radius = r * cell)

    fun diag(c: List<Color>): Brush = Brush.linearGradient(c, start = origin, end = at(1f, 1f))
}

// --- Jewel cuts ------------------------------------------------------------------------------

/** Points around an ellipse, starting at the top. */
private fun around(n: Int, rx: Float, ry: Float, turn: Float = 0f): FloatArray = FloatArray(n * 2) { k ->
    val a = (k / 2 + turn) / n * 2f * PI.toFloat() - PI.toFloat() / 2f
    if (k % 2 == 0) 0.5f + rx * cos(a) else 0.5f + ry * sin(a)
}

/** A different cut for each piece: outline points, clockwise from the top. */
private val JewelOutlines: List<FloatArray> = listOf(
    // Z (red): ruby cushion / chamfered square cut.
    floatArrayOf(.20f, .07f, .80f, .07f, .93f, .20f, .93f, .80f, .80f, .93f, .20f, .93f, .07f, .80f, .07f, .20f),
    // L (orange): topaz hexagon cut.
    around(6, .45f, .44f, 0f),
    // O (yellow): citrine beveled diamond / lozenge cut.
    floatArrayOf(.46f, .05f, .54f, .05f, .95f, .46f, .95f, .54f, .54f, .95f, .46f, .95f, .05f, .54f, .05f, .46f),
    // S (green): emerald octagon step cut.
    floatArrayOf(.28f, .06f, .72f, .06f, .88f, .22f, .88f, .78f, .72f, .94f, .28f, .94f, .12f, .78f, .12f, .22f),
    // I (cyan): aquamarine round brilliant cut.
    around(16, .44f, .44f, .5f),
    // J (blue): sapphire inverted trillion / triangle cut.
    floatArrayOf(.14f, .10f, .86f, .10f, .93f, .22f, .55f, .93f, .45f, .93f, .07f, .22f),
    // T (purple): amethyst royal shield / pentagon cut.
    floatArrayOf(.50f, .05f, .92f, .28f, .82f, .88f, .50f, .95f, .18f, .88f, .08f, .28f),
    // Grey: dark faceted quartz octagon.
    around(8, .42f, .42f, .5f),
)

/**
 * Glossy multi-faceted jewels on a dark setting: deep refractive interior gradient with a warm
 * lower-left internal caustic glow, crisp directional crown facets, translucent specular table
 * sweep, dark girdle rim, and an edge glint on the upper-left crown.
 */
private fun Pen.jewel(slot: Int) {
    val grey = slot < 0
    val base = rich(slot)
    val p = JewelOutlines[if (grey) 7 else slot]
    val n = p.size / 2
    // No setting behind the gem: it sits straight on the board, and its own outline keeps it apart from its neighbours.

    val cx = .5f
    val cy = when (slot) {
        5 -> .41f // inverted triangle visual center
        6 -> .52f // pentagon visual center
        else -> .5f
    }
    fun px(i: Int, s: Float) = cx + (p[2 * Math.floorMod(i, n)] - cx) * s
    fun py(i: Int, s: Float) = cy + (p[2 * Math.floorMod(i, n) + 1] - cy) * s

    val outer = poly(*p)
    // Deep translucent base gradient + glowing lower-left internal caustic fire.
    clip(outer) {
        scope.drawRect(
            Brush.linearGradient(
                listOf(base.darker(.52f), base.darker(.12f), base.lighter(if (grey) .10f else .28f)),
                start = at(.85f, .15f),
                end = at(.15f, .88f),
            ),
            at(0f, 0f),
            Size(cell, cell),
        )
        if (!grey) {
            scope.drawCircle(
                glow(.34f, .68f, .44f, listOf(base.lighter(.68f).copy(alpha = .75f), base.copy(alpha = .15f), Color.Transparent)),
                .44f * cell,
                at(.34f, .68f),
            )
        }
    }

    // Directional facet shading: top-left catches bright white light, bottom-right holds deep jewel shadow,
    // lower-left catches internal caustic bounce, and [k] alternates neighbouring facet angles.
    fun facetColor(x: Float, y: Float, k: Int): Color {
        val d = hypot(x - cx, y - cy).coerceAtLeast(.001f)
        val nx = (x - cx) / d
        val ny = (y - cy) / d
        val topLit = (-nx * .75f - ny * .95f) / 1.21f
        val caustic = if (!grey) ((-nx * .55f + ny * .75f).coerceAtLeast(0f) * .38f) else 0f
        val alt = if (k % 2 == 0) .13f else -.13f
        val v = (topLit * .46f + caustic + alt) * (if (grey) .55f else 1f)
        return when {
            v >= .35f -> base.lighter(((v - .35f) * 1.15f + .35f).coerceAtMost(.82f))
            v >= 0f -> base.lighter(v)
            else -> base.darker((-v * 1.1f).coerceAtMost(.68f))
        }
    }

    val ridgeCol = Color.White.copy(alpha = if (grey) .18f else .30f)
    val darkRidge = base.darker(.65f).copy(alpha = .45f)

    if (slot == 0 || slot == 3) {
        // Concentric step-cut rings (ruby cushion & emerald octagon).
        val rings = floatArrayOf(1f, .76f, .55f)
        val nexts = floatArrayOf(.76f, .55f, .36f)
        for (ring in rings.indices) {
            val s = rings[ring]
            val t = nexts[ring]
            for (i in 0 until n) {
                val mx = (px(i, 1f) + px(i + 1, 1f)) / 2f
                val my = (py(i, 1f) + py(i + 1, 1f)) / 2f
                val c = facetColor(mx, my, ring + i)
                val quad = poly(px(i, s), py(i, s), px(i + 1, s), py(i + 1, s), px(i + 1, t), py(i + 1, t), px(i, t), py(i, t))
                fill(quad, c.copy(alpha = .86f))
                stroke(quad, .012f, if (ring == 0) darkRidge else ridgeCol)
            }
        }
        val tablePts = FloatArray(2 * n) { if (it % 2 == 0) px(it / 2, .36f) else py(it / 2, .36f) }
        val table = poly(*tablePts)
        clip(table) {
            scope.drawRect(
                Brush.linearGradient(
                    listOf(base.lighter(if (grey) .22f else .56f), base.lighter(if (grey) .05f else .14f), base.darker(.18f)),
                    start = at(.22f, .22f),
                    end = at(.80f, .80f),
                ),
                at(0f, 0f),
                Size(cell, cell),
            )
            if (!grey) {
                fill(poly(0f, 0f, 1f, 0f, 0f, .85f), Color.White.copy(alpha = .34f))
            }
        }
        stroke(table, .018f, ridgeCol)
    } else {
        // Crown kite + star facets around a glossy flat table.
        val t = if (slot == 5) .52f else .56f
        fun mx(i: Int) = (px(i, t) + px(i + 1, t)) / 2f
        fun my(i: Int) = (py(i, t) + py(i + 1, t)) / 2f
        for (i in 0 until n) {
            val f1 = poly(px(i, 1f), py(i, 1f), px(i + 1, 1f), py(i + 1, 1f), mx(i), my(i))
            fill(f1, facetColor((px(i, 1f) + px(i + 1, 1f)) / 2f, (py(i, 1f) + py(i + 1, 1f)) / 2f, i).copy(alpha = .85f))
            stroke(f1, .012f, ridgeCol)
            val f2 = poly(px(i + 1, 1f), py(i + 1, 1f), mx(i + 1), my(i + 1), mx(i), my(i))
            fill(f2, facetColor(px(i + 1, 1f), py(i + 1, 1f), i + 1).copy(alpha = .88f))
            stroke(f2, .012f, darkRidge)
        }
        val tablePts = FloatArray(2 * n) { if (it % 2 == 0) mx(it / 2) else my(it / 2) }
        val table = poly(*tablePts)
        clip(table) {
            scope.drawRect(
                Brush.linearGradient(
                    listOf(base.lighter(if (grey) .22f else .54f), base.lighter(if (grey) .04f else .12f), base.darker(.20f)),
                    start = at(.20f, .18f),
                    end = at(.82f, .82f),
                ),
                at(0f, 0f),
                Size(cell, cell),
            )
            if (!grey) {
                // Crisp diagonal glassy reflection sweep across the upper-left table.
                fill(poly(0f, 0f, .92f, 0f, 0f, .82f), Color.White.copy(alpha = .36f))
            }
        }
        stroke(table, .018f, ridgeCol)
    }

    // Crisp dark girdle outline around the gem silhouette so the cut stands out sharply.
    stroke(outer, .026f, base.darker(.72f))

    // Glossy specular rim gleam & pinpoint sparkle right on the upper-left crown ridge.
    if (!grey) {
        val sx = cx - .16f
        val sy = cy - .16f
        dot(sx, sy, .085f, glow(sx, sy, .085f, listOf(Color.White.copy(alpha = .85f), Color.Transparent)))
        sparkle(sx, sy, .11f)
    }
}

private fun Pen.sparkle(x: Float, y: Float, r: Float) {
    val i = r * .18f
    fill(poly(x, y - r, x + i, y - i, x + r, y, x + i, y + i, x, y + r, x - i, y + i, x - r, y, x - i, y - i), Color.White)
}

// --- Jelly blobs -----------------------------------------------------------------------------

private const val JELLY_LINE = .055f
/** Where the middle of the rim runs, in from the block's edge. */
private const val JELLY_EDGE = .03f + JELLY_LINE / 2f
private const val JELLY_CORNER = .34f
/** How far a blob narrows where it joins the next one. */
private const val JELLY_WAIST = .045f
/** Spare pixels around each block in the sheet, so that scaling never picks up the block next to it. */
private const val JELLY_PAD = 2

/** All sixteen mixes of joined sides (see [Joins]) for one piece, four to a row. */
private fun DrawScope.paintJellySheet(side: Int, slot: Int) {
    val pitch = side + 2 * JELLY_PAD
    // The shine and bubbles are the same in all sixteen, so they are painted once and copied.
    val inside = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    CanvasDrawScope().draw(this, layoutDirection, Canvas(inside), Size(side.toFloat(), side.toFloat())) {
        Pen(this, Offset.Zero, side.toFloat()).jellyInside(slot)
    }
    for (joins in 0 until 16) {
        val x = joins % 4 * pitch.toFloat()
        val y = joins / 4 * pitch.toFloat()
        val corner = Offset(x + JELLY_PAD, y + JELLY_PAD)
        clipRect(x, y, x + pitch, y + pitch) {
            val pen = Pen(this, corner, side.toFloat())
            val outline = pen.jellyOutline(joins)
            pen.fill(outline, rich(slot))
            pen.stroke(outline, JELLY_LINE, rich(slot).darker(.42f))
        }
        drawImage(inside, corner)
    }
}

/** A blob's outline. Free corners are round; at a joined side the outline narrows a little and runs on past the edge. */
private fun Pen.jellyOutline(joins: Int): Path = Path().apply {
    val e = JELLY_EDGE
    val w = e + JELLY_WAIST
    val out = -.4f
    var started = false
    for (corner in 0 until 4) {
        // Each corner is drawn as if it were the top left one, going clockwise, then turned into place.
        fun p(x: Float, y: Float): Offset {
            var u = x; var v = y
            repeat(corner) { val t = u; u = 1f - v; v = t }
            return at(u, v)
        }
        fun to(x: Float, y: Float) = p(x, y).let { if (started) lineTo(it.x, it.y) else { moveTo(it.x, it.y); started = true } }
        fun curve(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) {
            val a = p(x1, y1); val b = p(x2, y2); val c = p(x, y)
            cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        }
        val before = joins shr corner and 1 != 0
        val after = joins shr (corner + 1) % 4 and 1 != 0
        val round = JELLY_CORNER
        if (before) { to(out, .5f); to(out, w); to(0f, w) } else to(e, .5f)
        when {
            before && after -> curve(w * .6f, w, w, w * .6f, w, 0f)
            before -> curve(.12f, w, .14f, e, .3f, e)
            after -> { to(e, .3f); curve(e, .14f, w, .12f, w, 0f) }
            else -> { to(e, e + round); curve(e, e + round * .4f, e + round * .4f, e, e + round, e) }
        }
        if (after) { to(w, out); to(.5f, out) } else to(.5f, e)
    }
    close()
}

/** What shows inside the jelly: a glow, a shine and small trapped bubbles, a different number in each piece. */
private fun Pen.jellyInside(slot: Int) {
    val body = rich(slot)
    // Light gathers low in the jelly.
    dot(.5f, .6f, .31f, glow(.5f, .64f, .31f, listOf(body.lighter(.55f), body.lighter(.3f), body.lighter(.3f).copy(alpha = 0f))))
    val shine = path { p ->
        val a = p(.2f, .42f); val b = p(.19f, .19f); val c = p(.46f, .17f); val d = p(.32f, .24f); val f = p(.28f, .4f)
        moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y); quadraticTo(d.x, d.y, f.x, f.y); close()
    }
    fill(shine, Color.White.copy(alpha = .9f))
    dot(.56f, .2f, .04f, Color.White.copy(alpha = .9f))
    val b = JellyBubbles[slot]
    for (i in b.indices step 3) {
        dot(b[i], b[i + 1], b[i + 2], Color.White.copy(alpha = .35f))
        ring(b[i], b[i + 1], b[i + 2], .025f, Color.White.copy(alpha = .75f))
    }
}

/** Grey blobs are dull and never join. */
private fun Pen.greyJelly() {
    val outline = jellyOutline(0)
    fill(outline, RichGrey)
    stroke(outline, .08f, RichGrey.darker(.42f))
    oval(.24f, .2f, .2f, .12f, Color.White.copy(alpha = .3f))
}

/** Middle and size of each bubble. */
private val JellyBubbles: List<FloatArray> = listOf(
    floatArrayOf(.66f, .62f, .09f),
    floatArrayOf(.4f, .68f, .07f, .67f, .56f, .07f),
    floatArrayOf(.5f, .6f, .13f),
    floatArrayOf(.36f, .7f, .06f, .54f, .58f, .06f, .7f, .7f, .06f),
    floatArrayOf(.62f, .7f, .07f, .7f, .5f, .05f),
    floatArrayOf(.38f, .66f, .1f, .66f, .7f, .05f),
    floatArrayOf(.5f, .74f, .06f, .68f, .6f, .06f, .5f, .5f, .06f),
)

// --- Lucky dice ------------------------------------------------------------------------------

/** Where the pips go, as column and row of a 3 by 3 grid (0, 1, 2), one to seven. */
private val Pips: List<List<Pair<Float, Float>>> = listOf(
    listOf(0f to 0f, 2f to 2f), // Z: two
    listOf(0f to 2f, 1f to 1f, 2f to 0f), // L: three
    listOf(0f to 0f, 2f to 0f, 0f to 2f, 2f to 2f), // O: four
    listOf(0f to 0f, 2f to 0f, 1f to 1f, 0f to 2f, 2f to 2f), // S: five
    listOf(1f to 1f), // I: one
    listOf(0f to 0f, 0f to 1f, 0f to 2f, 2f to 0f, 2f to 1f, 2f to 2f), // J: six
    listOf(0f to 0f, 0f to 1f, 0f to 2f, 1f to 1f, 2f to 0f, 2f to 1f, 2f to 2f), // T: seven
)

/** Rounded dice: every piece has its own number of pips, and grey dice are blank. */
private fun Pen.dice(slot: Int) {
    val base = rich(slot)
    round(.02f, .02f, .96f, .96f, .22f, base.darker(.5f))
    round(.02f, .02f, .96f, .9f, .22f, down(listOf(base.lighter(.3f), base, base.darker(.12f))))
    // The slightly dished face.
    round(.09f, .08f, .82f, .78f, .24f, glow(.42f, .36f, .75f, listOf(base.lighter(.26f), base, base.darker(.1f))))
    if (slot < 0) return
    val dark = slot in 1..4
    val pip = if (dark) Color(0xFF1C1420) else Color(0xFFFFFDF5)
    val r = if (slot == 4) .15f else if (slot >= 5) .088f else .1f
    for ((c, w) in Pips[slot]) {
        val x = .27f + c * .23f
        val y = .25f + w * .225f
        dot(x + .012f, y + .02f, r, if (dark) base.lighter(.6f) else base.darker(.45f))
        dot(x, y, r, pip)
    }
}

// --- LED marquee -----------------------------------------------------------------------------

/**
 * Arcade marquee sign: a dark charcoal housing holding a 3 by 3 cluster of bright glowing
 * circular LED bulbs in the piece's colour, each with a soft halo and a hot specular core.
 */
private fun Pen.ledMarquee(slot: Int) {
    val grey = slot < 0
    val base = if (grey) Color(0xFF9EA4B2) else rich(slot)
    // Dark cabinet housing with a tinted bevelled rim and a clean outer gap.
    round(.03f, .03f, .94f, .94f, .14f, if (grey) Color(0xFF1C1E26) else base.darker(.78f))
    round(.06f, .06f, .88f, .88f, .11f, if (grey) Color(0xFF12141B) else base.darker(.82f))
    frame(.03f, .03f, .94f, .94f, .14f, .04f, if (grey) Color(0xFF484D5C) else base.darker(.36f))
    // Soft ambient backlight spilled across the housing interior.
    round(
        .06f, .06f, .88f, .88f, .10f,
        glow(.5f, .5f, .64f, listOf(base.copy(alpha = if (grey) .26f else .56f), base.copy(alpha = if (grey) .06f else .14f))),
    )
    // 3 by 3 grid of glowing circular LED bulbs.
    val coords = floatArrayOf(.225f, .50f, .775f)
    for (cy in coords) for (cx in coords) {
        // Outer halo
        dot(
            cx, cy, .17f,
            glow(cx, cy, .17f, listOf(base.lighter(.22f).copy(alpha = if (grey) .50f else .88f), Color.Transparent)),
        )
        // Lit bulb lens
        dot(
            cx, cy, .122f,
            glow(cx - .02f, cy - .02f, .13f, listOf(base.lighter(if (grey) .55f else .52f), base, base.darker(.18f))),
        )
        // Hot bright centre glint
        dot(cx - .022f, cy - .022f, .038f, base.lighter(.82f).copy(alpha = if (grey) .75f else .95f))
    }
}

// --- Pinball chrome --------------------------------------------------------------------------

/**
 * Shiny chrome-rimmed arcade bumper and translucent backlit pinball plastic dome: a reflective
 * silver bezel around a glowing curved lens with a hot specular arc and star glint.
 */
private fun Pen.pinball(slot: Int) {
    val grey = slot < 0
    val base = if (grey) Color(0xFF8E94A2) else rich(slot)
    // Subtle dark drop-ring so adjacent chrome bumpers never fuse.
    dot(.5f, .5f, .475f, Color(0xFF0A0B12))
    // Metallic silver chrome bezel with multi-stop diagonal reflection and subtle coloured bounce.
    val tint = if (grey) 0f else .38f
    dot(
        .5f, .5f, .472f,
        diag(
            listOf(Color(0xFFF6F9FF), Color(0xFFB4BDCB), Color(0xFF4F5766), Color(0xFFE6ECF5), Color(0xFF3E4554))
                .map { lerp(it, base, tint) },
        ),
    )
    // Coloured bounce on the inner bevel + dark socket shadow.
    ring(.5f, .5f, .435f, .028f, base.lighter(.25f).copy(alpha = if (grey) .35f else .80f))
    dot(.5f, .5f, .424f, base.darker(.45f))
    // Translucent backlit dome lens.
    dot(
        .5f, .5f, .420f,
        glow(.45f, .43f, .44f, listOf(base.lighter(if (grey) .45f else .30f), base.lighter(.10f), base, base.darker(.24f))),
    )
    // Internal concentric diffuser ring (classic pinball plastic lens detail).
    ring(.5f, .5f, .25f, .020f, base.lighter(.70f).copy(alpha = if (grey) .22f else .40f))
    // Curved upper-left specular arc.
    val arc = path { p ->
        val a = p(.22f, .43f); val b = p(.22f, .21f); val c = p(.46f, .19f)
        val d = p(.34f, .25f); val e = p(.29f, .40f)
        moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y); quadraticTo(d.x, d.y, e.x, e.y); close()
    }
    fill(arc, Color.White.copy(alpha = if (grey) .55f else .76f))
    dot(.54f, .22f, .032f, Color.White.copy(alpha = if (grey) .5f else .88f))
    // Lower-right rim bounce light.
    val rim = path { p ->
        val a = p(.76f, .56f); val b = p(.76f, .76f); val c = p(.54f, .78f)
        val d = p(.68f, .72f); val e = p(.71f, .58f)
        moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y); quadraticTo(d.x, d.y, e.x, e.y); close()
    }
    fill(rim, base.lighter(.70f).copy(alpha = if (grey) .35f else .60f))
}

// --- Arcade steel ----------------------------------------------------------------------------

/**
 * Heavy late-1990s speed-stacker cabinet block: a thick gunmetal bevelled steel frame with four
 * corner bolts surrounding a vivid recessed glowing coloured core plate.
 */
private fun Pen.arcadeSteel(slot: Int) {
    val grey = slot < 0
    val base = if (grey) Color(0xFF8C92A0) else rich(slot)
    // Outer dark seam + gunmetal steel body with subtle coloured bounce from the lit core.
    val tint = if (grey) 0f else .42f
    round(.025f, .025f, .95f, .95f, .10f, Color(0xFF141720))
    round(
        .04f, .04f, .92f, .92f, .09f,
        diag(listOf(Color(0xFFA2AAB8), Color(0xFF606776), Color(0xFF3E4452), Color(0xFF262A35)).map { lerp(it, base, tint) }),
    )
    // Crisp metallic outer edge highlight (top/left) and dark bevel (bottom/right).
    frame(.04f, .04f, .92f, .92f, .09f, .026f, lerp(Color(0xFFCFD6E2), base, tint).copy(alpha = .50f))
    // Recessed dark groove + coloured bounce on the inner steel lip.
    round(.125f, .125f, .75f, .75f, .06f, Color(0xFF10131B))
    frame(.115f, .115f, .77f, .77f, .065f, .024f, base.copy(alpha = if (grey) .30f else .68f))
    // Vivid backlit recessed core plate.
    round(
        .145f, .145f, .71f, .71f, .05f,
        diag(listOf(base.lighter(if (grey) .42f else .28f), base, base.darker(.18f))),
    )
    // Inner glowing highlight rim on the core plate.
    frame(.155f, .155f, .69f, .69f, .045f, .026f, base.lighter(.65f).copy(alpha = if (grey) .45f else .78f))
    // Diagonal glass sheen slashing across the core plate.
    val sheen = path { p ->
        val a = p(.18f, .52f); val b = p(.52f, .18f); val c = p(.64f, .18f); val d = p(.18f, .64f)
        moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
    }
    fill(sheen, Color.White.copy(alpha = if (grey) .22f else .34f))
    // Four corner bolts on the gunmetal frame.
    val bolts = arrayOf(.095f to .095f, .905f to .095f, .095f to .905f, .905f to .905f)
    for ((bx, by) in bolts) {
        dot(bx, by, .038f, Color(0xFF1A1E28))
        dot(bx - .006f, by - .006f, .024f, Color(0xFFD0D7E4))
    }
}
