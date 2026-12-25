package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import android.graphics.Picture
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.oiuy.tetromino.game.*
import com.oiuy.tetromino.ui.fx.DropRipple
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.lang.reflect.Proxy
import kotlin.math.abs
import com.oiuy.tetromino.ui.pr29.BloomSprites as OldGlow
import com.oiuy.tetromino.ui.pr29.drawTile as drawPr29
import com.oiuy.tetromino.ui.pre29.drawTile as drawPre29

typealias Tile = DrawScope.(TileStyle, Offset, Float, Color) -> Unit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LagMeasure {
    private val report = StringBuilder()
    private fun say(s: String) { report.append(s).append('\n') }
    private val styles = listOf(TileStyle.PHOSPHOR, TileStyle.VECTOR, TileStyle.LCD)
    private val new: Tile = { s, o, c, k -> drawTile(s, o, c, k) }
    private val pr29: Tile = { s, o, c, k -> drawPr29(s, o, c, k) }
    private val pre29: Tile = { s, o, c, k -> drawPre29(s, o, c, k) }

    private val rows = 12
    private fun type(x: Int, y: Int) = if ((x * 7 + y * 3) % 10 == 0) null else PieceType.PLAYABLE[(x / 2 + y * 3) % 7]

    /** What the board and the ripple overlay draw, as in GameScreen. */
    private fun DrawScope.frame(t: Tile, style: TileStyle, ripple: DropRipple?, cell: Float) {
        for (y in 0 until rows) for (x in 0 until 10) {
            val c = Color((type(x, y) ?: continue).argb)
            val g = ripple?.glow(x + .5, y + .5) ?: 0f
            t(style, Offset(x * cell, (19 - y) * cell), cell, if (g <= .01f) c else lerp(c, Color.White, .6f * g))
        }
        if (ripple != null && ripple.isActive) for (y in 0 until rows) for (x in 0 until 10) {
            val c = Color((type(x, y) ?: continue).argb)
            val g = ripple.glow(x + .5, y + .5)
            if (g <= .05f) continue
            val o = Offset(x * cell, (19 - y) * cell)
            scale(1f + .5f * g, pivot = o + Offset(cell / 2, cell / 2)) { t(style, o, cell, lerp(c, Color.White, .35f * g).copy(alpha = .45f * g)) }
        }
    }

    private fun draw(canvas: Canvas, block: DrawScope.() -> Unit) =
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(1080f, 2000f), block)

    private fun timedFrame(block: DrawScope.() -> Unit): Double {
        val p = Picture()
        val t0 = System.nanoTime()
        draw(Canvas(p.beginRecording(1080, 2000)), block)
        p.endRecording()
        return (System.nanoTime() - t0) / 1e6
    }

    private fun ops(block: DrawScope.() -> Unit): Int {
        val real = Canvas(android.graphics.Canvas(Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)))
        var n = 0
        val c = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Canvas::class.java)) { _, m, a ->
            if (m.name.startsWith("draw") || m.name.startsWith("clip")) n++
            m.invoke(real, *(a ?: emptyArray()))
        } as Canvas
        draw(c, block)
        return n
    }

    private fun ripple() = DropRipple().apply {
        onEvent(GameEvent.HardDropLanded(rows = 12, cells = listOf(Cell(4, 11), Cell(5, 11), Cell(4, 12), Cell(5, 12))))
    }

    private fun run(name: String, t: Tile, style: TileStyle, cell: Float) {
        // Warm up the JVM and any fixed caches.
        repeat(60) { timedFrame { frame(t, style, null, cell) } }
        val still = (0 until 60).map { timedFrame { frame(t, style, null, cell) } }.sorted()
        val stillOps = ops { frame(t, style, null, cell) }
        val before = OldGlow.size
        val r = ripple()
        val lit = (0 until 60).map { r.advance(1 / 60.0); timedFrame { frame(t, style, r, cell) } }
        val made = OldGlow.size - before
        val r2 = ripple(); r2.advance(.15)
        val litOps = ops { frame(t, style, r2, cell) }
        say("%-14s %-9s still: median %.2f ms, %d ops | hard drop second: mean %.2f, worst %.2f ms, over 16.7ms: %d/60, %d ops, new glow images %d".format(
            style.name, name, still[30], stillOps, lit.average(), lit.max(), lit.count { it > 16.7 }, litOps, made))
    }

    private fun shot(w: Int, h: Int, block: DrawScope.() -> Unit): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(android.graphics.Canvas(b)), Size(w.toFloat(), h.toFloat()), block)
        return b
    }

    @Test fun measure() {
        // Discard one whole round so JIT order doesn't favour the later ones.
        for (s in styles) { run("x", pre29, s, 84f); run("x", pr29, s, 84f); run("x", new, s, 84f) }
        report.clear(); OldGlow.clear()
        say("== board of 108 blocks, 84 px")
        for (s in styles) { run("before29", pre29, s, 84f); run("PR29", pr29, s, 84f); run("fixed", new, s, 84f) }
        say("== every style with the fix")
        for (s in TileStyle.entries) run("fixed", new, s, 84f)
        val t0 = System.nanoTime(); BloomMask(0.11f, 0.12f, 0.9f, 3).image
        say("one neon mask: %.2f ms".format((System.nanoTime() - t0) / 1e6))
        say("== looks, PR29 against fixed (0..255 per channel)")
        val cols = PieceType.PLAYABLE.map { Color(it.argb) } + Color(0xFF6A6A74)
        for (s in styles) for (cell in listOf(84f, 84.6f, 37f, 25.3f)) for ((label, f) in listOf<Pair<String, (Color) -> Color>>(
            "plain" to { it }, "lit" to { lerp(it, Color.White, .3f) }, "fading" to { it.copy(alpha = .45f) })) {
            var max = 0; var sum = 0L; var n = 0; var big = 0
            for (c in cols) {
                val sc: DrawScope.(Tile) -> Unit = { t -> drawRect(Color(0xFF1A1A26)); for (i in 0..1) for (j in 0..1) t(s, Offset(50f + i * cell, 50f + j * cell), cell, f(c)) }
                val a = shot(280, 280) { sc(pr29) }; val b = shot(280, 280) { sc(new) }
                val pa = IntArray(280 * 280); val pb = IntArray(280 * 280)
                a.getPixels(pa, 0, 280, 0, 0, 280, 280); b.getPixels(pb, 0, 280, 0, 0, 280, 280)
                for (i in pa.indices) for (sh in intArrayOf(0, 8, 16)) {
                    val d = abs((pa[i] shr sh and 255) - (pb[i] shr sh and 255))
                    if (d > max) max = d; if (d > 8) big++; sum += d; n++
                }
            }
            say("%-9s %5.1f px %-6s mean %.3f max %d, share over 8: %.3f%%".format(s.name, cell, label, sum.toDouble() / n, max, 100.0 * big / n))
        }
        say("shading while lit (piece index -> index at glow .1 .3 .6): " + PieceType.PLAYABLE.joinToString { p ->
            val c = Color(p.argb); p.name + hueBin(c) + "->" + listOf(.06f, .18f, .36f, .6f).map { hueBin(lerp(c, Color.White, it)) } })
        File("/tmp/lag").mkdirs()
        File("/tmp/lag/report.txt").writeText(report.toString())
        // Side by side picture: PR29 on the left, fixed on the right.
        val cell = 42f
        val pic = shot(880, 3 * 200) {
            drawRect(Color(0xFF1A1A26))
            for ((k, s) in styles.withIndex()) for ((h, t) in listOf(pr29, new).withIndex()) {
                val ox = 10f + h * 440f; val oy = 10f + k * 200f
                cols.forEachIndexed { i, c ->
                    t(s, Offset(ox + i * cell, oy), cell, c); t(s, Offset(ox + i * cell, oy + cell), cell, cols[(i + 3) % 8])
                    t(s, Offset(ox + i * cell, oy + 2.2f * cell), cell, lerp(c, Color.White, .3f))
                    t(s, Offset(ox + i * cell, oy + 3.4f * cell), cell, c.copy(alpha = .45f))
                }
            }
        }
        File("/tmp/lag/looks.png").outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
