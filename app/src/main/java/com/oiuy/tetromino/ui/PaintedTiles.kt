package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.oiuy.tetromino.game.PieceType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Ten detailed styles. Each block takes many small shapes, so it is painted once per piece and
// size into TileSprites and then costs one picture per block. The painters below are only ever
// called for a new picture. Every piece has its own shape or pattern as well as its own colour,
// and grey blocks (garbage and the held piece that can't be used) get a plain, dull version.
//
// All artwork here is original: general looks (cut gems, jelly, sweets and so on), not copies of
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
        TileStyle.SWEETS -> b.sweet(slot)
        TileStyle.PLANETS -> b.planet(slot)
        TileStyle.GLAZED -> b.glazed(slot)
        TileStyle.PATCHWORK -> b.patchwork(slot)
        TileStyle.MOLTEN -> b.pixels(cell) { MoltenPixels.pixels(slot, it) }
        TileStyle.COMIC -> b.comic(slot)
        TileStyle.DICE -> b.dice(slot)
        TileStyle.WATERCOLOUR -> b.pixels(cell) { WatercolourPixels.pixels(slot, it) }
        else -> error("$style is not a painted style")
    }
}

/** Draws in block units: (0, 0) is the block's top left corner and (1, 1) its bottom right. */
private class Pen(val scope: DrawScope, val origin: Offset, val cell: Float) {
    fun at(x: Float, y: Float) = Offset(origin.x + x * cell, origin.y + y * cell)

    /** A line width of [w] blocks, but never too thin to see. */
    fun width(w: Float, min: Float = 1f) = (w * cell).coerceAtLeast(min)

    fun rect(x: Float, y: Float, w: Float, h: Float, c: Color) = scope.drawRect(c, at(x, y), Size(w * cell, h * cell))

    fun rect(x: Float, y: Float, w: Float, h: Float, b: Brush) = scope.drawRect(b, at(x, y), Size(w * cell, h * cell))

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

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, c: Color, cap: StrokeCap = StrokeCap.Round) =
        scope.drawLine(c, at(x0, y0), at(x1, y1), width(w), cap)

    fun path(build: Path.(p: (Float, Float) -> Offset) -> Unit): Path = Path().apply { build(::at) }

    fun poly(vararg p: Float): Path = Path().apply {
        moveTo(at(p[0], p[1]).x, at(p[0], p[1]).y)
        for (k in 2 until p.size step 2) at(p[k], p[k + 1]).let { lineTo(it.x, it.y) }
        close()
    }

    fun fill(p: Path, c: Color) = scope.drawPath(p, c)

    fun stroke(p: Path, w: Float, c: Color) = scope.drawPath(p, c, style = Stroke(width(w), cap = StrokeCap.Round))

    fun boxPath(x: Float, y: Float, w: Float, h: Float, r: Float): Path =
        Path().apply { addRoundRect(RoundRect(Rect(at(x, y), Size(w * cell, h * cell)), CornerRadius(r * cell))) }

    fun circlePath(x: Float, y: Float, r: Float): Path = Path().apply { addOval(Rect(at(x, y), r * cell)) }

    inline fun clip(p: Path, crossinline block: () -> Unit) = scope.clipPath(p) { block() }

    fun down(c: List<Color>): Brush = Brush.verticalGradient(c, startY = origin.y, endY = origin.y + cell)

    fun glow(x: Float, y: Float, r: Float, c: List<Color>): Brush = Brush.radialGradient(c, center = at(x, y), radius = r * cell)

    /** A square picture made from pixels, at the block's own size up to 96 pixels. */
    fun pixels(cell: Float, make: (size: Int) -> IntArray) {
        val n = cell.roundToInt().coerceIn(12, 96)
        val img = Bitmap.createBitmap(make(n), n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
        val side = cell.roundToInt().coerceAtLeast(1)
        scope.drawImage(
            img, IntOffset.Zero, IntSize(n, n),
            IntOffset(origin.x.roundToInt(), origin.y.roundToInt()), IntSize(side, side), filterQuality = FilterQuality.Medium,
        )
    }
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

// --- Sweet shop ------------------------------------------------------------------------------

private val Cream = Color(0xFFFFF8EC)

/** A different sweet for each piece, each in a paper case of its own colour. */
private fun Pen.sweet(slot: Int) {
    val base = rich(slot)
    // The paper case: a scalloped edge around a paler middle.
    round(.02f, .02f, .96f, .96f, .16f, base.darker(.35f))
    val paper = if (slot < 0) Color(0xFF8E8E98) else base.lighter(.6f)
    for (i in 0..4) for (e in floatArrayOf(.14f, .86f)) {
        dot(.14f + i * .18f, e, .095f, paper); dot(e, .14f + i * .18f, .095f, paper)
    }
    rect(.12f, .12f, .76f, .76f, paper)
    // A soft shadow under the sweet.
    val shadow = base.darker(.6f).copy(alpha = .32f)
    if (slot == 5) round(.19f, .21f, .66f, .66f, .07f, shadow) else if (slot != 2 && slot != 4) dot(.52f, .545f, .37f, shadow)
    when (slot) {
        0 -> { // peppermint: curved red blades on white
            dot(.5f, .5f, .37f, Cream)
            clip(circlePath(.5f, .5f, .37f)) { blades(6, .4f, base) }
            ring(.5f, .5f, .355f, .03f, base.darker(.25f))
        }
        1 -> { // orange jelly wheel: peel, pith and segments
            dot(.5f, .5f, .38f, base.darker(.08f))
            dot(.5f, .5f, .31f, Cream)
            for (i in 0 until 7) {
                val a = i / 7f * 2f * PI.toFloat()
                val w = .36f
                fill(
                    poly(
                        .5f + .05f * cos(a), .5f + .05f * sin(a), .5f + .28f * cos(a - w), .5f + .28f * sin(a - w),
                        .5f + .295f * cos(a), .5f + .295f * sin(a), .5f + .28f * cos(a + w), .5f + .28f * sin(a + w),
                    ),
                    base,
                )
            }
        }
        2 -> { // wrapped toffee with twisted ends, on the diagonal
            scope.rotate(-35f, at(.5f, .5f)) {
                for (side in floatArrayOf(-1f, 1f)) {
                    fill(poly(.5f + side * .2f, .5f, .5f + side * .47f, .3f, .5f + side * .41f, .5f, .5f + side * .47f, .7f), base.darker(.14f))
                    line(.5f + side * .24f, .5f, .5f + side * .4f, .42f, .02f, base.darker(.4f))
                    line(.5f + side * .24f, .5f, .5f + side * .4f, .58f, .02f, base.darker(.4f))
                }
                round(.22f, .28f, .56f, .44f, .15f, base)
                rect(.35f, .28f, .08f, .44f, Color(0xFFC8641A))
                rect(.57f, .28f, .08f, .44f, Color(0xFFC8641A))
                frame(.22f, .28f, .56f, .44f, .15f, .03f, base.darker(.45f))
            }
        }
        3 -> { // sugared ring with a hole
            ring(.5f, .5f, .25f, .21f, base.darker(.12f))
            ring(.5f, .5f, .25f, .13f, base.lighter(.18f))
            for (i in 0 until 14) {
                val a = i * 2.4f
                val r = if (i % 2 == 0) .19f else .31f
                dot(.5f + r * cos(a), .5f + r * sin(a), .022f, Color.White.copy(alpha = .9f))
            }
        }
        4 -> { // striped pillow humbug
            val pillow = path { p ->
                val c = listOf(p(.13f, .17f), p(.5f, .25f), p(.87f, .17f), p(.79f, .5f), p(.87f, .83f), p(.5f, .75f), p(.13f, .83f), p(.21f, .5f))
                moveTo(c[0].x, c[0].y)
                for (k in 1..7 step 2) { val e = c[(k + 1) % 8]; quadraticTo(c[k].x, c[k].y, e.x, e.y) }
                close()
            }
            fill(pillow, base)
            clip(pillow) {
                for (k in 0..3) {
                    val x = .16f + k * .2f
                    fill(poly(x, .1f, x + .09f, .1f, x + .14f, .9f, x + .05f, .9f), Cream)
                }
            }
            stroke(pillow, .03f, base.darker(.4f))
        }
        5 -> { // layered square
            round(.17f, .17f, .66f, .66f, .07f, base)
            rect(.17f, .3f, .66f, .11f, Cream)
            rect(.17f, .41f, .66f, .18f, base.darker(.62f))
            rect(.17f, .59f, .66f, .11f, Cream)
            frame(.17f, .17f, .66f, .66f, .07f, .03f, base.darker(.5f))
        }
        6 -> { // swirl lollipop
            dot(.5f, .5f, .37f, base)
            val swirl = Path()
            val turns = 2.4f
            for (i in 0..60) {
                val t = i / 60f
                val a = t * turns * 2f * PI.toFloat()
                val o = at(.5f + .34f * t * cos(a), .5f + .34f * t * sin(a))
                if (i == 0) swirl.moveTo(o.x, o.y) else swirl.lineTo(o.x, o.y)
            }
            stroke(swirl, .065f, Cream)
            ring(.5f, .5f, .36f, .03f, base.darker(.35f))
        }
        else -> { // plain grey mint
            dot(.5f, .5f, .33f, Color(0xFFB9B9C2))
            ring(.5f, .5f, .32f, .03f, Color(0xFF5C5C66))
            ring(.5f, .5f, .19f, .03f, Color(0xFF8A8A95))
            return
        }
    }
    oval(.27f, .23f, .2f, .1f, Color.White.copy(alpha = .75f))
}

/** [n] curved blades turning out from the middle. */
private fun Pen.blades(n: Int, r: Float, c: Color) {
    for (i in 0 until n) {
        val a = i * 2f * PI.toFloat() / n
        val step = PI.toFloat() / n
        val blade = path { p ->
            fun pt(rr: Float, aa: Float) = p(.5f + rr * cos(aa), .5f + rr * sin(aa))
            val m = pt(0f, 0f); val c0 = pt(r * .6f, a - .15f); val e0 = pt(r, a + .75f); val e1 = pt(r * 1.08f, a + .75f + step / 2f)
            val e2 = pt(r, a + .75f + step); val c1 = pt(r * .6f, a - .15f + step)
            moveTo(m.x, m.y); quadraticTo(c0.x, c0.y, e0.x, e0.y); lineTo(e1.x, e1.y); lineTo(e2.x, e2.y); quadraticTo(c1.x, c1.y, m.x, m.y); close()
        }
        fill(blade, c)
    }
}

// --- Little planets --------------------------------------------------------------------------

/** A small world for each piece on a patch of night sky in its own colour. */
private fun Pen.planet(slot: Int) {
    val base = rich(slot)
    val sky = lerp(Color(0xFF10142C), base, if (slot < 0) .1f else .3f)
    round(.02f, .02f, .96f, .96f, .1f, sky)
    frame(.02f, .02f, .96f, .96f, .1f, .035f, lerp(sky, base, .55f))
    for ((x, y) in listOf(.13f to .16f, .87f to .13f, .86f to .87f, .14f to .84f)) dot(x, y, .02f, Color.White.copy(alpha = .8f))
    val r = if (slot == 6) .31f else if (slot == 2) .32f else .4f
    val globe = circlePath(.5f, .5f, r)
    if (slot == 2) { // a sun with rays
        for (i in 0 until 12) {
            val a = i * PI.toFloat() / 6f
            val long = if (i % 2 == 0) .46f else .4f
            fill(poly(.5f + .3f * cos(a - .2f), .5f + .3f * sin(a - .2f), .5f + long * cos(a), .5f + long * sin(a), .5f + .3f * cos(a + .2f), .5f + .3f * sin(a + .2f)), Color(0xFFFFB31A))
        }
        dot(.5f, .5f, r, glow(.45f, .43f, .4f, listOf(Color(0xFFFFFCD6), Color(0xFFFFE23C), Color(0xFFFFC21E))))
        return
    }
    if (slot == 6) ringHalf(base.lighter(.55f), back = true)
    dot(.5f, .5f, r, base)
    clip(globe) {
        when (slot) {
            0 -> { // red desert world with a canyon and a pale cap
                fill(poly(.02f, .3f, .32f, .36f, .56f, .56f, .98f, .62f, .98f, .74f, .52f, .7f, .28f, .48f, .02f, .42f), base.darker(.5f))
                oval(.3f, .03f, .4f, .2f, Color(0xFFFFE3D6))
                oval(.62f, .34f, .26f, .13f, base.lighter(.3f)); oval(.14f, .66f, .26f, .12f, base.lighter(.3f))
            }
            1 -> { // banded gas giant with a storm
                rect(0f, .2f, 1f, .1f, base.lighter(.55f))
                rect(0f, .38f, 1f, .07f, base.darker(.3f))
                rect(0f, .5f, 1f, .13f, base.lighter(.45f))
                rect(0f, .71f, 1f, .09f, base.darker(.35f))
                oval(.52f, .5f, .24f, .15f, Color(0xFFC63A12))
            }
            3 -> { // forest world: dark green lands
                oval(.1f, .16f, .42f, .3f, base.darker(.5f)); oval(.3f, .3f, .3f, .22f, base.darker(.5f))
                oval(.55f, .5f, .38f, .3f, base.darker(.5f)); oval(.2f, .68f, .26f, .16f, base.darker(.5f))
                oval(.62f, .18f, .18f, .1f, base.lighter(.55f))
            }
            4 -> { // ice world: white with blue cracks
                dot(.5f, .5f, r, base.lighter(.55f))
                val crack = base.darker(.25f)
                line(.1f, .4f, .42f, .5f, .04f, crack); line(.42f, .5f, .62f, .3f, .04f, crack); line(.62f, .3f, .74f, .12f, .04f, crack)
                line(.42f, .5f, .5f, .74f, .04f, crack); line(.5f, .74f, .4f, .92f, .04f, crack); line(.5f, .74f, .8f, .68f, .04f, crack)
            }
            5 -> { // ocean world: white cloud bands and one island
                stroke(cloud(.3f), .07f, Color.White.copy(alpha = .95f)); stroke(cloud(.68f), .07f, Color.White.copy(alpha = .95f))
                oval(.46f, .42f, .26f, .15f, Color(0xFF43C46A))
            }
            6 -> { rect(0f, .36f, 1f, .07f, base.lighter(.35f)); rect(0f, .56f, 1f, .09f, base.darker(.3f)) }
            else -> { // grey moon with craters
                for ((x, y, c) in listOf(Triple(.36f, .36f, .1f), Triple(.62f, .58f, .13f), Triple(.34f, .68f, .07f), Triple(.66f, .28f, .06f))) {
                    dot(x, y, c, base.darker(.35f)); dot(x + .015f, y + .02f, c * .75f, base.darker(.18f))
                }
            }
        }
        // Night side.
        dot(.5f, .5f, r * 1.02f, glow(.36f, .34f, r * 1.75f, listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .55f))))
    }
    if (slot == 6) ringHalf(base.lighter(.55f), back = false)
    if (slot >= 0) oval(.32f, .22f, .13f, .08f, Color.White.copy(alpha = .55f))
}

private fun Pen.cloud(y: Float) = path { p ->
    val a = p(.08f, y); val b = p(.3f, y - .1f); val c = p(.5f, y); val d = p(.7f, y + .1f); val e = p(.92f, y)
    moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y); quadraticTo(d.x, d.y, e.x, e.y)
}

private fun Pen.ringHalf(c: Color, back: Boolean) = scope.rotate(-20f, at(.5f, .5f)) {
    val tl = at(.045f, .4f)
    drawArc(c, if (back) 180f else 0f, 180f, false, tl, Size(.91f * cell, .2f * cell), style = Stroke(width(.06f, 1.5f)))
}

// --- Glazed tile -----------------------------------------------------------------------------

/** Shiny fired tiles, each piece with its own cream pattern painted on. */
private fun Pen.glazed(slot: Int) {
    val base = rich(slot).darker(if (slot == 2) .06f else .1f)
    val dark = base.darker(.38f)
    rect(.02f, .02f, .96f, .96f, Color(0xFFD9D2C2)) // grout
    round(.05f, .05f, .9f, .9f, .06f, base)
    clip(boxPath(.05f, .05f, .9f, .9f, .06f)) {
        when (slot) {
            0 -> { // eight-pointed star
                val star = FloatArray(32) { k ->
                    val a = (k / 2) * PI.toFloat() / 8f
                    val r = if ((k / 2) % 2 == 0) .4f else .24f
                    if (k % 2 == 0) .5f + r * cos(a) else .5f + r * sin(a)
                }
                fill(poly(*star), Cream); dot(.5f, .5f, .15f, dark); dot(.5f, .5f, .07f, Cream)
            }
            1 -> { // quarter circles that make rings across neighbouring tiles
                for ((x, y) in Corners) { dot(x, y, .42f, Cream); dot(x, y, .29f, dark); dot(x, y, .17f, Cream) }
            }
            2 -> { // four petals
                for (q in 0 until 4) scope.rotate(45f + 90f * q, at(.5f, .5f)) {
                    fill(petal(.5f, .5f, .5f, .02f, .15f), Cream)
                    fill(petal(.5f, .42f, .5f, .12f, .06f), Color(0xFFC7741A))
                }
                dot(.5f, .5f, .08f, Color(0xFFC7741A))
            }
            3 -> { // leaves along a diagonal stem
                line(.1f, .9f, .9f, .1f, .05f, Cream)
                for (k in 0..2) {
                    val t = .3f + k * .22f
                    fill(petal(t, 1f - t, t - .26f, 1f - t - .06f, .09f), Cream); fill(petal(t, 1f - t, t + .06f, 1f - t + .26f, .09f), Cream)
                }
            }
            4 -> { // waves
                for (k in 0..3) stroke(wave(.17f + k * .23f), .08f, if (k % 2 == 0) Cream else dark)
            }
            5 -> { // diamond in a diamond
                fill(poly(.5f, .06f, .94f, .5f, .5f, .94f, .06f, .5f), Cream)
                fill(poly(.5f, .2f, .8f, .5f, .5f, .8f, .2f, .5f), dark)
                fill(poly(.5f, .34f, .66f, .5f, .5f, .66f, .34f, .5f), Cream)
            }
            6 -> { // overlapping scallops
                for (row in 2 downTo 0) for (col in -1..2) {
                    val x = col * .45f + (if (row % 2 == 0) .275f else .05f); val y = .95f - row * .3f
                    dot(x, y, .25f, Cream); dot(x, y, .185f, base); dot(x, y, .1f, Cream)
                }
            }
            else -> { // plain, with fine cracks
                line(.05f, .4f, .4f, .5f, .02f, dark); line(.4f, .5f, .62f, .95f, .02f, dark); line(.4f, .5f, .7f, .28f, .02f, dark); line(.7f, .28f, .8f, .05f, .02f, dark)
            }
        }
        // Glaze: a bright upper edge, a sheen and a shaded lower edge.
        rect(.05f, .05f, .9f, .45f, Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent), startY = at(0f, .05f).y, endY = at(0f, .5f).y))
        rect(.05f, .05f, .9f, .035f, Color.White.copy(alpha = .6f))
        rect(.05f, .89f, .9f, .06f, Color.Black.copy(alpha = .28f))
    }
}

private val Corners = listOf(.05f to .05f, .95f to .05f, .95f to .95f, .05f to .95f)

private fun Pen.petal(x0: Float, y0: Float, x1: Float, y1: Float, bulge: Float) = path { p ->
    val dx = x1 - x0; val dy = y1 - y0
    val d = hypot(dx, dy).coerceAtLeast(.001f)
    val nx = -dy / d * bulge * 2f; val ny = dx / d * bulge * 2f
    val mx = (x0 + x1) / 2f; val my = (y0 + y1) / 2f
    val a = p(x0, y0); val b = p(mx + nx, my + ny); val c = p(x1, y1); val e = p(mx - nx, my - ny)
    moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y); quadraticTo(e.x, e.y, a.x, a.y); close()
}

/** Two full waves across the block, so that rows of tiles line up. */
private fun Pen.wave(y: Float) = path { p ->
    val a = p(0f, y)
    moveTo(a.x, a.y)
    for (k in 0 until 4) {
        val c = p(k * .25f + .125f, y + if (k % 2 == 0) -.13f else .13f); val e = p((k + 1) * .25f, y)
        quadraticTo(c.x, c.y, e.x, e.y)
    }
}

// --- Patchwork -------------------------------------------------------------------------------

/** Quilt squares: a different printed cloth for each piece, with a running stitch around the edge. */
private fun Pen.patchwork(slot: Int) {
    val base = lerp(rich(slot), Color(0xFF8A6A50), .06f)
    val pale = lerp(base, Cream, .78f)
    val dark = base.darker(.35f)
    round(.015f, .015f, .97f, .97f, .1f, dark.darker(.25f))
    val cloth = boxPath(.035f, .035f, .93f, .93f, .09f)
    fill(cloth, base)
    clip(cloth) {
        when (slot) {
            0 -> for (i in 0..3) for (j in 0..3) if ((i + j) % 2 == 0) dot(.2f + i * .2f, .2f + j * .2f, .075f, pale) // spots
            1 -> { // gingham
                for (i in 0..2) { rect(.14f + i * .28f, 0f, .14f, 1f, pale.copy(alpha = .32f)); rect(0f, .14f + i * .28f, 1f, .14f, pale.copy(alpha = .32f)) }
            }
            2 -> for (k in -2..5) line(k * .25f, 1.05f, k * .25f + .55f, -.05f, .085f, if (k % 2 == 0) pale else Color(0xFFC08F12), StrokeCap.Butt) // stripes
            3 -> { // argyle
                fill(poly(.5f, .06f, .78f, .5f, .5f, .94f, .22f, .5f), pale.copy(alpha = .85f))
                for (d in floatArrayOf(-.5f, .5f)) { fill(poly(.5f + d, .06f, .78f + d, .5f, .5f + d, .94f, .22f + d, .5f), dark.copy(alpha = .8f)) }
                line(0f, .1f, 1f, .9f, .025f, Cream); line(0f, .9f, 1f, .1f, .025f, Cream)
            }
            4 -> for (k in -1..4) { // zigzag
                val y = .1f + k * .24f
                val z = path { p ->
                    p(0f, y + .12f).let { moveTo(it.x, it.y) }
                    for (i in 1..4) p(i * .25f, y + if (i % 2 == 1) -.04f else .12f).let { lineTo(it.x, it.y) }
                }
                stroke(z, .075f, if (k % 2 == 0) pale else dark)
            }
            5 -> for ((x, y) in listOf(.3f to .3f, .7f to .3f, .5f to .52f, .3f to .74f, .7f to .74f)) { // little stars
                val s = FloatArray(20) { k ->
                    val a = (k / 2) * PI.toFloat() / 5f - PI.toFloat() / 2f
                    val r = if ((k / 2) % 2 == 0) .13f else .06f
                    if (k % 2 == 0) x + r * cos(a) else y + r * sin(a)
                }
                fill(poly(*s), pale)
            }
            6 -> for ((x, y) in listOf(.32f to .33f, .68f to .67f)) { // two flowers
                for (i in 0 until 5) { val a = i * 2f * PI.toFloat() / 5f - 1.57f; dot(x + .1f * cos(a), y + .1f * sin(a), .075f, pale) }
                dot(x, y, .055f, Color(0xFFFFC93C))
            }
            else -> for (i in 0..6) { line(.08f + i * .14f, 0f, .08f + i * .14f, 1f, .03f, dark.copy(alpha = .55f)); line(0f, .08f + i * .14f, 1f, .08f + i * .14f, .03f, dark.copy(alpha = .35f)) }
        }
    }
    // The stitches, over a puckered seam.
    frame(.035f, .035f, .93f, .93f, .09f, .05f, dark.copy(alpha = .55f))
    val thread = if (slot < 0) Color(0xFFB4B4BC) else Cream
    for (i in 0 until 5) {
        val a = .14f + i * .165f
        for (e in floatArrayOf(.09f, .91f)) { line(a, e, a + .08f, e, .035f, thread); line(e, a, e, a + .08f, .035f, thread) }
    }
}

// --- Comic dots ------------------------------------------------------------------------------

/** Printed comic panels: a thick ink outline, flat colour, a printed tone that differs per piece and a white shine. */
private fun Pen.comic(slot: Int) {
    val base = rich(slot)
    val ink = Color(0xFF101014)
    val tone = if (slot == 2) Color(0xFFFF9A1A) else base.darker(.48f)
    val light = base.lighter(.6f)
    round(.01f, .01f, .98f, .98f, .1f, ink)
    val panel = boxPath(.06f, .06f, .88f, .88f, .06f)
    fill(panel, base)
    clip(panel) {
        when (slot) {
            0 -> for (i in 0..5) for (j in 0..5) { // dots growing toward the bottom right
                val x = .1f + i * .16f + (if (j % 2 == 0) 0f else .08f); val y = .1f + j * .16f
                val r = .012f + .058f * ((x + y) - .5f)
                if (r > .012f) dot(x, y, r, tone)
            }
            1 -> for (i in 0 until 9) { // sunburst
                val a = i * 2f * PI.toFloat() / 9f
                fill(poly(.5f, .5f, .5f + cos(a), .5f + sin(a), .5f + cos(a + .35f), .5f + sin(a + .35f)), light)
            }
            2 -> { // big and small dots
                for (i in 0..3) for (j in 0..3) dot(.2f + i * .2f, .2f + j * .2f, if ((i + j) % 2 == 0) .07f else .035f, tone)
            }
            3 -> for (k in 0..5) line(.04f + k * .17f, 1f, 1f, .04f + k * .17f, .065f, tone, StrokeCap.Butt) // shading lines in the lower half
            4 -> { // speed lines
                for ((k, x) in floatArrayOf(.45f, .15f, .55f, .3f, .6f).withIndex()) {
                    val y = .24f + k * .13f
                    fill(poly(x, y, 1f, y - .035f, 1f, y + .035f), if (k % 2 == 0) Color.White else tone)
                }
            }
            5 -> { // cross hatching in the corner
                for (k in 0..5) { line(.3f + k * .15f, 1f, 1f, .3f + k * .15f, .045f, light, StrokeCap.Butt); line(.3f + k * .15f, .3f, 1.05f, 1.05f - k * .15f, .045f, light, StrokeCap.Butt) }
            }
            6 -> { // burst
                val s = FloatArray(40) { k ->
                    val a = (k / 2) * PI.toFloat() / 10f
                    val r = if ((k / 2) % 2 == 0) .37f else .23f
                    if (k % 2 == 0) .54f + r * cos(a) else .54f + r * sin(a)
                }
                fill(poly(*s), light)
                fill(poly(*FloatArray(40) { if (it % 2 == 0) .54f + (s[it] - .54f) * .58f else .54f + (s[it] - .54f) * .58f }), tone)
            }
            else -> for (i in 0..4) for (j in 0..4) dot(.18f + i * .16f, .18f + j * .16f, .025f, tone)
        }
        rect(.06f, .875f, .88f, .065f, ink.copy(alpha = .28f))
    }
    if (slot >= 0) {
        // The shine: a bent white stroke in the top left, with a full stop after it.
        val shine = path { p ->
            val a = p(.17f, .42f); val b = p(.16f, .17f); val c = p(.4f, .17f)
            moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y)
        }
        stroke(shine, .07f, Color.White)
        dot(.52f, .17f, .035f, Color.White)
    }
}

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

// --- Pixel-made pictures ---------------------------------------------------------------------

/** Smooth noise, 0..1, from [Px.noise] at whole points. */
private fun softNoise(x: Float, y: Float, salt: Int): Float {
    val xi = kotlin.math.floor(x).toInt(); val yi = kotlin.math.floor(y).toInt()
    val u = (x - xi).let { it * it * (3 - 2 * it) }; val v = (y - yi).let { it * it * (3 - 2 * it) }
    val top = Px.noise(xi, yi, salt) * (1 - u) + Px.noise(xi + 1, yi, salt) * u
    val low = Px.noise(xi, yi + 1, salt) * (1 - u) + Px.noise(xi + 1, yi + 1, salt) * u
    return top * (1 - v) + low * v
}

private fun smooth(a: Float, b: Float, v: Float): Float = ((v - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun argb(r: Float, g: Float, b: Float, a: Float = 1f): Int {
    fun ch(v: Float) = (v * 255f + .5f).toInt().coerceIn(0, 255)
    return (ch(a) shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}

/** Dark plates of rock floating on something glowing. Each piece cracks in its own way; grey rock has gone cold. */
internal object MoltenPixels {
    /** Middles of the plates for each piece, in block units. */
    private val Plates: List<FloatArray> = listOf(
        floatArrayOf(.25f, .25f, .75f, .3f, .3f, .75f, .78f, .78f),
        floatArrayOf(.5f, .15f, .15f, .55f, .85f, .55f, .5f, .9f, .5f, .5f),
        floatArrayOf(.5f, .5f, -.05f, -.05f, 1.05f, -.05f, -.05f, 1.05f, 1.05f, 1.05f),
        floatArrayOf(.1f, .3f, .5f, .3f, .9f, .3f, .3f, .72f, .7f, .72f),
        floatArrayOf(.5f, .1f, .5f, .37f, .5f, .64f, .5f, .92f),
        floatArrayOf(.12f, .5f, .5f, .5f, .88f, .5f, .3f, .05f, .7f, .05f, .3f, .95f, .7f, .95f),
        floatArrayOf(.2f, .2f, .55f, .38f, .85f, .15f, .2f, .65f, .6f, .75f, .92f, .6f),
        floatArrayOf(.3f, .3f, .75f, .5f, .3f, .8f),
    )

    fun pixels(slot: Int, size: Int): IntArray {
        val base = rich(slot)
        val p = Plates[if (slot < 0) 7 else slot]
        val salt = 40 + slot
        return IntArray(size * size) { i ->
            val x = (i % size + .5f) / size; val y = (i / size + .5f) / size
            // Wobble the plates so that the cracks aren't straight.
            val wx = x + (softNoise(x * 5f, y * 5f, salt) - .5f) * .16f
            val wy = y + (softNoise(x * 5f + 9f, y * 5f, salt) - .5f) * .16f
            var d1 = 9f; var d2 = 9f
            for (k in p.indices step 2) {
                val d = hypot(wx - p[k], wy - p[k + 1])
                if (d < d1) { d2 = d1; d1 = d } else if (d < d2) d2 = d
            }
            val rim = minOf(minOf(x, y), minOf(1f - x, 1f - y))
            val crack = (d2 - d1) * .9f + (softNoise(x * 16f, y * 16f, salt + 5) - .5f) * .05f
            // The glow also shows all round the block, so its edge is always plain to see.
            val gap = minOf(crack, (rim - .045f) * 1.7f)
            val rock = .5f + .5f * softNoise(x * 11f, y * 11f, salt + 3)
            if (slot < 0) {
                val v = if (gap < .05f) .14f else .4f * rock + .08f
                return@IntArray argb(v, v, v * 1.08f)
            }
            val plate = smooth(.06f, .09f, gap)
            val hot = smooth(.075f, -.01f, crack) * smooth(.02f, .1f, rim)
            // The plate keeps a good deal of the glow's colour, most of it near the cracks.
            val tint = .3f + .34f * smooth(.34f, .08f, gap)
            fun ch(c: Float): Float = mix(mix(c, 1f, .06f + .68f * hot), (.07f + c * tint) * rock, plate)
            argb(ch(base.red), ch(base.green), ch(base.blue))
        }
    }
}

/** Paint on white paper: an uneven wash with a darker line where it dried, laid down differently for each piece. */
internal object WatercolourPixels {
    fun pixels(slot: Int, size: Int): IntArray {
        val base = rich(slot)
        val salt = 70 + slot
        return IntArray(size * size) { i ->
            val x = (i % size + .5f) / size; val y = (i / size + .5f) / size
            val grain = softNoise(x * 24f, y * 24f, salt)
            val rim = minOf(minOf(x, y), minOf(1f - x, 1f - y))
            val edge = rim - .07f + (softNoise(x * 6f, y * 6f, salt + 1) - .5f) * .08f
            val wet = smooth(-.01f, .02f, edge)
            val dried = smooth(.075f, .02f, edge)
            val cloud = softNoise(x * 3.2f, y * 3.2f, salt + 2) - .5f
            // How much paint lies here: 0 is bare paper, 1 the full colour, more is darker.
            val paint = wet * (lay(slot, x, y, cloud, salt) + .22f * cloud + .4f * dried - .12f * grain)
            val paper = .97f - .05f * grain
            fun ch(c: Float): Float = if (paint <= 1f) mix(paper, c, paint) else c * (1f - .55f * (paint - 1f))
            val off = smooth(0f, .03f, rim) // the paper's own soft edge
            argb(ch(base.red), ch(base.green), ch(base.blue) * .99f, off)
        }
    }

    /** How the paint was laid down, for each piece. */
    private fun lay(slot: Int, x: Float, y: Float, cloud: Float, salt: Int): Float = when (slot) {
        0 -> { // a drop of water pushed the paint into a ring
            val d = hypot(x - .5f, y - .5f) + cloud * .1f
            .98f - .55f * smooth(.27f, .16f, d) + .55f * smooth(.06f, 0f, abs(d - .27f))
        }
        1 -> mix(1.35f, .5f, smooth(.1f, .85f, y + cloud * .25f)) // dark at the top, fading down
        2 -> { // two broad strokes that overlap in the middle
            val u = (x + y) / 2f + cloud * .06f
            .72f + .62f * smooth(.4f, .43f, u) * smooth(.61f, .58f, u)
        }
        3 -> .62f + .8f * smooth(.42f, .62f, softNoise(x * 2.2f, y * 13f, salt + 6)) // streaks of a dry brush
        4 -> .72f + .55f * smooth(-.25f, .5f, sin((x + cloud * .22f) * 6.2832f * 2.5f)) // runs down the page
        5 -> { // salt: pale spots where grains soaked it up
            var d = 9f
            for (k in 0 until SaltGrains.size / 2) d = minOf(d, hypot(x - SaltGrains[2 * k], y - SaltGrains[2 * k + 1]))
            1.22f - .75f * smooth(.105f, .04f, d + cloud * .05f)
        }
        6 -> mix(.55f, 1.45f, smooth(-.03f, .03f, x - y + cloud * .35f)) // two washes meeting corner to corner
        else -> .8f
    }

    private val SaltGrains = floatArrayOf(.28f, .3f, .55f, .24f, .76f, .38f, .42f, .52f, .24f, .7f, .63f, .62f, .47f, .78f, .8f, .74f)
}
