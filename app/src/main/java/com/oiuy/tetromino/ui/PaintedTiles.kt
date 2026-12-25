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
}

// --- Jewel cuts ------------------------------------------------------------------------------

/** Points around an ellipse, starting at the top. */
private fun around(n: Int, rx: Float, ry: Float, turn: Float = 0f): FloatArray = FloatArray(n * 2) { k ->
    val a = (k / 2 + turn) / n * 2f * PI.toFloat() - PI.toFloat() / 2f
    if (k % 2 == 0) 0.5f + rx * cos(a) else 0.5f + ry * sin(a)
}

/** A different cut for each piece: outline points, clockwise from the top. */
private val JewelOutlines: List<FloatArray> = listOf(
    // Z: heart.
    floatArrayOf(.5f, .23f, .62f, .1f, .8f, .08f, .93f, .22f, .93f, .43f, .8f, .65f, .5f, .95f, .2f, .65f, .07f, .43f, .07f, .22f, .2f, .08f, .38f, .1f),
    // L: oval, lying down.
    around(12, .45f, .35f, .5f),
    // O: square step cut.
    floatArrayOf(.22f, .07f, .78f, .07f, .93f, .22f, .93f, .78f, .78f, .93f, .22f, .93f, .07f, .78f, .07f, .22f),
    // S: long step cut, standing up.
    floatArrayOf(.32f, .05f, .68f, .05f, .82f, .19f, .82f, .81f, .68f, .95f, .32f, .95f, .18f, .81f, .18f, .19f),
    // I: round.
    around(16, .44f, .44f, .5f),
    // J: drop.
    floatArrayOf(.5f, .04f, .64f, .22f, .79f, .42f, .85f, .62f, .77f, .82f, .62f, .93f, .38f, .93f, .23f, .82f, .15f, .62f, .21f, .42f, .36f, .22f),
    // T: shield.
    floatArrayOf(.5f, .05f, .72f, .1f, .94f, .2f, .9f, .5f, .74f, .77f, .5f, .95f, .26f, .77f, .1f, .5f, .06f, .2f, .28f, .1f),
    // Grey: rough, uncut stone.
    floatArrayOf(.36f, .12f, .7f, .1f, .9f, .38f, .84f, .74f, .58f, .9f, .24f, .84f, .1f, .56f, .16f, .28f),
)

/** Cut gems on a dark setting. The step cuts (O and S) have nested frames, the others a ring of kite facets. */
private fun Pen.jewel(slot: Int) {
    val grey = slot < 0
    val base = rich(slot)
    val p = JewelOutlines[if (grey) 7 else slot]
    val n = p.size / 2
    round(.02f, .02f, .96f, .96f, .1f, base.darker(.72f))
    frame(.02f, .02f, .96f, .96f, .1f, .045f, base.darker(if (grey) .5f else .35f))
    val cx = .5f
    val cy = if (slot == 0) .46f else if (slot == 5) .56f else .5f
    // Light comes from the top left; [k] makes neighbouring facets differ, like real ones do.
    fun shade(x: Float, y: Float, k: Int): Color {
        val d = hypot(x - cx, y - cy).coerceAtLeast(.001f)
        val lit = -((x - cx) + 1.4f * (y - cy)) / d / 1.72f
        val v = lit * .42f + (if (k % 2 == 0) .1f else -.1f)
        val soft = if (grey) v * .45f else v
        return if (soft >= 0f) base.lighter(soft) else base.darker(-soft)
    }
    fun px(i: Int, s: Float) = cx + (p[2 * Math.floorMod(i, n)] - cx) * s
    fun py(i: Int, s: Float) = cy + (p[2 * Math.floorMod(i, n) + 1] - cy) * s
    if (slot == 2 || slot == 3) {
        for ((ring, s) in floatArrayOf(1f, .76f, .54f).withIndex()) {
            val t = floatArrayOf(.76f, .54f, .34f)[ring]
            for (i in 0 until n) {
                val c = shade((px(i, 1f) + px(i + 1, 1f)) / 2f, (py(i, 1f) + py(i + 1, 1f)) / 2f, ring)
                fill(poly(px(i, s), py(i, s), px(i + 1, s), py(i + 1, s), px(i + 1, t), py(i + 1, t), px(i, t), py(i, t)), c)
            }
        }
        fill(poly(*FloatArray(2 * n) { if (it % 2 == 0) px(it / 2, .34f) else py(it / 2, .34f) }), base.lighter(.5f))
    } else {
        val t = .58f
        fun mx(i: Int) = (px(i, t) + px(i + 1, t)) / 2f
        fun my(i: Int) = (py(i, t) + py(i + 1, t)) / 2f
        fill(poly(*p), base)
        for (i in 0 until n) {
            fill(poly(px(i, 1f), py(i, 1f), px(i + 1, 1f), py(i + 1, 1f), mx(i), my(i)), shade((px(i, 1f) + px(i + 1, 1f)) / 2f, (py(i, 1f) + py(i + 1, 1f)) / 2f, 0))
            fill(poly(px(i + 1, 1f), py(i + 1, 1f), mx(i + 1), my(i + 1), mx(i), my(i)), shade(px(i + 1, 1f), py(i + 1, 1f), 1))
        }
        // The flat top, split into a lit and a shaded half.
        val table = FloatArray(2 * n) { if (it % 2 == 0) mx(it / 2) else my(it / 2) }
        fill(poly(*table), base.lighter(if (grey) .1f else .3f))
        clip(poly(*table)) { fill(poly(0f, 1f, 1f, 0f, 1f, 1f), base.darker(.06f).copy(alpha = .55f)) }
    }
    if (!grey) {
        fill(poly(.36f, .36f, .54f, .34f, .36f, .52f), Color.White.copy(alpha = .85f))
        sparkle(.74f, .24f, .15f)
    }
}

private fun Pen.sparkle(x: Float, y: Float, r: Float) {
    val i = r * .2f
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
