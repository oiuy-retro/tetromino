package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.ceil

/**
 * Whole blocks drawn once and reused, for styles whose shading takes many small shapes or a
 * soft glow. A board repeats the same few blocks every frame, so each piece is drawn once at
 * each size it appears at, and from then on a block costs one image draw.
 *
 * The key must stay small: style, piece and size only. Never key it on a colour that changes
 * from frame to frame (the hard-drop glow, the line-clear flash), or every lit block makes a
 * new picture every frame. Draw such lighting over the picture instead.
 */
internal object TileSprites {
    /**
     * More than one style ever needs at once: about 45 with both versus boards, Hold and every
     * Up next size. Past this the least recently used go, such as an earlier level's style.
     */
    const val MAX = 96

    /** A block picture. The block's corner is [margin] pixels in, leaving room for a glow. */
    class Sprite(val image: ImageBitmap, val margin: Int)

    private val cache = object : LinkedHashMap<Long, Sprite>(2 * MAX, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Sprite>): Boolean = size > MAX
    }

    val count: Int get() = cache.size

    /** How many pictures have been drawn so far, so tests can check they are reused. */
    var drawn = 0
        private set

    /**
     * The picture of piece [slot] (see [pieceSlot]) in [style] at [cell] pixels, drawn with
     * [draw] the first time. [spill] is how far a glow reaches past the block, in cells.
     */
    fun get(style: TileStyle, slot: Int, cell: Float, spill: Float, draw: DrawScope.(topLeft: Offset) -> Unit): Sprite {
        val key = ((style.ordinal * 16L + (slot + 1)) shl 32) or (cell.toRawBits().toLong() and 0xFFFFFFFFL)
        return cache.getOrPut(key) {
            drawn++
            val margin = ceil(cell * spill).toInt()
            val side = (ceil(cell).toInt() + 2 * margin).coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            bitmap.density = Bitmap.DENSITY_NONE
            val image = bitmap.asImageBitmap()
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(side.toFloat(), side.toFloat())) {
                draw(Offset(margin.toFloat(), margin.toFloat()))
            }
            Sprite(image, margin)
        }
    }
}

/** Draw a [TileSprites.Sprite] so that its block sits at [topLeft]. */
internal fun DrawScope.drawSprite(sprite: TileSprites.Sprite, topLeft: Offset, alpha: Float) {
    drawImage(sprite.image, Offset(topLeft.x - sprite.margin, topLeft.y - sprite.margin), alpha = alpha)
}

/**
 * The soft glow around a block, as a small white blurred square that is tinted when drawn.
 * The blur is far too slow to do during play, and its shape doesn't depend on the colour, so
 * one mask serves every colour a block can take. [insetFrac] and [radiusFrac] are in cells.
 */
internal class BloomMask(val insetFrac: Float, radiusFrac: Float, private val strength: Float, private val passes: Int) {
    private val block = 1f - 2f * insetFrac
    private val radius = radiusFrac / block * N
    private val pad = (radius * 3f).toInt() + 2

    /** Mask padding as a fraction of the block. */
    val padFrac: Float = pad.toFloat() / N

    /** How far the glow reaches past the cell, in cells. */
    val spill: Float = (block * padFrac - insetFrac).coerceAtLeast(0f)

    val image: ImageBitmap by lazy(LazyThreadSafetyMode.NONE) {
        val size = N + 2 * pad
        val a = alphas()
        val px = IntArray(size * size) { (a[it] shl 24) or 0xFFFFFF }
        Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** The mask's alpha (0..255), row by row. */
    fun alphas(): IntArray {
        val size = N + 2 * pad
        val a0 = (255 * strength).toInt().coerceIn(0, 255).toFloat()
        var cur = FloatArray(size * size)
        for (y in pad until pad + N) for (x in pad until pad + N) cur[y * size + x] = a0
        var next = FloatArray(size * size)
        // Three box blurs approximate a Gaussian; repeat for stronger bloom. Each blur keeps a
        // running sum along the line instead of adding up the whole box for every pixel.
        val r = radius.toInt().coerceAtLeast(1)
        repeat(3 * passes) { pass ->
            val step = if (pass % 2 == 0) 1 else size
            val line = if (pass % 2 == 0) size else 1
            for (l in 0 until size) {
                val start = l * line
                var sum = 0.0
                var n = 0
                for (i in 0 until minOf(r, size)) { sum += cur[start + i * step]; n++ }
                for (i in 0 until size) {
                    if (i + r < size) { sum += cur[start + (i + r) * step]; n++ }
                    if (i - r - 1 >= 0) { sum -= cur[start + (i - r - 1) * step]; n-- }
                    next[start + i * step] = (sum / n).toFloat()
                }
            }
            val t = cur; cur = next; next = t
        }
        return IntArray(size * size) { cur[it].toInt().coerceIn(0, 255) }
    }

    private companion object {
        const val N = 64 // block size in mask pixels
    }
}
