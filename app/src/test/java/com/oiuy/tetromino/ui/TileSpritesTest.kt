package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.oiuy.tetromino.game.PieceType
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import kotlin.math.abs

/**
 * The styles with shading or a glow must stay cheap to draw. The hard-drop ring and the
 * game-over flash change block colours on every frame, which once made a new blurred glow for
 * every lit Vector neon block on every frame and stalled the game.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TileSpritesTest {
    private val styles = listOf(TileStyle.PHOSPHOR, TileStyle.VECTOR, TileStyle.LCD)
    private val pieces = PieceType.PLAYABLE.map { Color(it.argb) }
    private val grey = Color(0xFF6A6A74)

    /** Runs [block] on a real canvas and returns how many shapes and pictures it drew. */
    private fun draws(block: DrawScope.() -> Unit): Int {
        val real = Canvas(android.graphics.Canvas(Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)))
        var n = 0
        val counting = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Canvas::class.java)) { _, method, args ->
            if (method.name.startsWith("draw")) n++
            try {
                method.invoke(real, *(args ?: emptyArray()))
            } catch (e: InvocationTargetException) {
                throw e.targetException
            }
        } as Canvas
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, counting, Size(400f, 400f), block)
        return n
    }

    @Test fun aPlainBlockIsOneDrawAndALitOneIsAFew() {
        for (style in styles) for (c in pieces + grey) {
            assertEquals("$style $c", 1, draws { drawTile(style, Offset(100f, 100f), 80f, c) })
            val fading = draws { drawTile(style, Offset(100f, 100f), 80f, c.copy(alpha = 0.4f)) }
            assertTrue("$style $c fading takes $fading draws", fading <= 3)
            val lit = draws { drawTile(style, Offset(100f, 100f), 80f, lerp(c, Color.White, 0.3f)) }
            assertTrue("$style $c lit takes $lit draws", lit <= 3)
        }
    }

    @Test fun lightingThatChangesEveryFrameMakesNoNewPictures() {
        for (style in styles) {
            draws { for (c in pieces + grey) drawTile(style, Offset(100f, 100f), 61f, c) }
            val before = TileSprites.drawn
            for (frame in 0 until 60) draws {
                for ((i, c) in pieces.withIndex()) {
                    val g = (frame * 7 + i) / 430f
                    drawTile(style, Offset(100f, 100f), 61f, lerp(c, Color.White, 0.6f * g))
                    drawTile(style, Offset(100f, 100f), 61f, lerp(c, Color.White, 0.35f * g).copy(alpha = 0.45f * g))
                }
            }
            assertEquals("$style new pictures", 0, TileSprites.drawn - before)
        }
    }

    @Test fun oldPicturesAreDropped() {
        for (px in 10..60) draws { for (c in pieces) drawTile(TileStyle.LCD, Offset(0f, 0f), px.toFloat(), c) }
        assertTrue("${TileSprites.count}", TileSprites.count <= TileSprites.MAX)
    }

    @Test fun theGlowIsTheSameBlurDoneTheSlowWay() {
        for ((inset, radius, strength, passes) in listOf(Look(0.08f, 0.05f, 0.4f, 1), Look(0.11f, 0.12f, 0.9f, 3))) {
            val slow = slowBlur(inset, radius, strength, passes)
            val fast = BloomMask(inset, radius, strength, passes).alphas()
            assertEquals(slow.size, fast.size)
            for (i in slow.indices) assertTrue("pixel $i: ${slow[i]} and ${fast[i]}", abs(slow[i] - fast[i]) <= 1)
        }
    }

    private data class Look(val inset: Float, val radius: Float, val strength: Float, val passes: Int)

    /** Box blurs that add up the whole box for every pixel. */
    private fun slowBlur(insetFrac: Float, radiusFrac: Float, strength: Float, passes: Int): IntArray {
        val n0 = 64
        val radius = radiusFrac / (1f - 2f * insetFrac) * n0
        val pad = (radius * 3f).toInt() + 2
        val size = n0 + 2 * pad
        var cur = FloatArray(size * size)
        for (y in pad until pad + n0) for (x in pad until pad + n0) cur[y * size + x] = (255 * strength).toInt().toFloat()
        val r = radius.toInt().coerceAtLeast(1)
        repeat(3 * passes) { pass ->
            val out = FloatArray(size * size)
            for (y in 0 until size) for (x in 0 until size) {
                var sum = 0f
                var n = 0
                for (d in -r..r) {
                    val xx = if (pass % 2 == 0) x + d else x
                    val yy = if (pass % 2 == 0) y else y + d
                    if (xx in 0 until size && yy in 0 until size) { sum += cur[yy * size + xx]; n++ }
                }
                out[y * size + x] = sum / n
            }
            cur = out
        }
        return IntArray(size * size) { cur[it].toInt().coerceIn(0, 255) }
    }
}
