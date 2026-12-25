package com.oiuy.tetromino.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Picture
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.oiuy.tetromino.Settings
import com.oiuy.tetromino.game.Cell
import com.oiuy.tetromino.game.GameEvent
import com.oiuy.tetromino.game.GameOverSection
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.ui.fx.DropRipple
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import kotlin.math.abs

/** The painted styles: cheap to draw on both versus boards, and every piece easy to tell from the others. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PaintedTilesTest {
    private val styles = listOf(TileStyle.JEWEL, TileStyle.JELLY, TileStyle.DICE, TileStyle.LED_MARQUEE, TileStyle.PINBALL, TileStyle.ARCADE_STEEL, TileStyle.COIN_OP, TileStyle.PLATFORM_16)
    private val colors = PieceType.entries.map { Color(it.argb) }
    private val field = Color(0xFF1A1A26)

    private fun draw(canvas: Canvas, block: DrawScope.() -> Unit) =
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(1080f, 2000f), block)

    /** How many shapes and pictures [block] draws. */
    private fun draws(block: DrawScope.() -> Unit): Int {
        val real = Canvas(android.graphics.Canvas(Bitmap.createBitmap(1080, 2000, Bitmap.Config.ARGB_8888)))
        var n = 0
        val counting = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Canvas::class.java)) { _, method, args ->
            if (method.name.startsWith("draw")) n++
            try {
                method.invoke(real, *(args ?: emptyArray()))
            } catch (e: InvocationTargetException) {
                throw e.targetException
            }
        } as Canvas
        draw(counting, block)
        return n
    }

    private fun picture(style: TileStyle, color: Color, px: Int, under: Color = field): IntArray {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(android.graphics.Canvas(bmp)), Size(px.toFloat(), px.toFloat())) {
            drawRect(under)
            drawTile(style, Offset.Zero, px.toFloat(), color)
        }
        return IntArray(px * px).also { bmp.getPixels(it, 0, px, 0, 0, px, px) }
    }

    /** Mean difference per colour channel, 0..255. */
    private fun difference(a: IntArray, b: IntArray): Double =
        a.indices.sumOf { i -> listOf(0, 8, 16).sumOf { abs((a[i] shr it and 255) - (b[i] shr it and 255)) } } / (3.0 * a.size)

    @Test fun everyPieceStandsOutFromTheOthersAndFromTheFieldAtEverySize() {
        for (style in styles) for (px in listOf(12, 20, 40, 84)) {
            val shots = colors.map { picture(style, it, px) }
            val empty = IntArray(px * px) { 0xFF1A1A26.toInt() }
            for (i in shots.indices) {
                val alone = difference(shots[i], empty)
                assertTrue("$style ${PieceType.entries[i]} at $px px against the field: $alone", alone > 28)
                for (j in 0 until i) {
                    val d = difference(shots[i], shots[j])
                    assertTrue("$style ${PieceType.entries[j]} and ${PieceType.entries[i]} at $px px: $d", d > 22)
                }
            }
        }
    }

    @Test fun theStylesDifferFromEachOtherAndFromTheOlderOnes() {
        val sheets = TileStyle.entries.associateWith { st -> colors.map { picture(st, it, 40) } }
        for (a in styles) for (b in TileStyle.entries) if (a != b) {
            val d = colors.indices.map { difference(sheets.getValue(a)[it], sheets.getValue(b)[it]) }.average()
            assertTrue("$a and $b look alike: $d", d > 12)
        }
    }

    // A tall stack with holes, as in a late versus game, with grey rows at the bottom.
    private fun stack(seed: Int) = Array(20) { y ->
        Array<PieceType?>(10) { x ->
            when {
                y >= 15 || (x * 7 + y * 3 + seed) % 10 == 0 -> null
                y < 4 -> PieceType.G
                else -> PieceType.PLAYABLE[(x / 2 + y * 3 + seed) % 7]
            }
        }
    }

    private val boards = listOf(stack(0), stack(3))
    private val cells = listOf(84f, 25f)

    /** Both versus boards, the way GameScreen draws them, with the hard-drop ring on the player's. */
    private fun DrawScope.versus(style: TileStyle, ripple: DropRipple?) {
        for ((b, board) in boards.withIndex()) translate(left = b * 850f) {
            val cell = cells[b]
            fun each(f: (x: Int, y: Int, type: PieceType, glow: Float) -> Unit) {
                for (y in 0 until 20) for (x in 0 until 10) board[y][x]?.let { f(x, y, it, if (b == 0) ripple?.glow(x + .5, y + .5) ?: 0f else 0f) }
            }
            each { x, y, type, g ->
                val c = Color(type.argb)
                drawTile(style, Offset(x * cell, (19 - y) * cell), cell, if (g <= .01f) c else lerp(c, Color.White, .6f * g), joins = boardJoins(board, x, y))
            }
            each { x, y, type, g ->
                if (g > .05f) {
                    val o = Offset(x * cell, (19 - y) * cell)
                    scale(1f + .5f * g, pivot = o + Offset(cell / 2, cell / 2)) {
                        drawTile(style, o, cell, lerp(Color(type.argb), Color.White, .35f * g).copy(alpha = .45f * g))
                    }
                }
            }
        }
    }

    private fun ripple() = DropRipple().apply {
        onEvent(GameEvent.HardDropLanded(rows = 12, cells = listOf(Cell(4, 14), Cell(5, 14), Cell(4, 15), Cell(5, 15))))
    }

    @Test fun everyBlockIsOnePicture() {
        for (style in styles) for (c in colors) {
            assertEquals("$style", 1, draws { drawTile(style, Offset(100f, 100f), 80f, c) })
            assertEquals("$style fading", 1, draws { drawTile(style, Offset(100f, 100f), 80f, c.copy(alpha = .4f)) })
            assertTrue("$style lit", draws { drawTile(style, Offset(100f, 100f), 80f, lerp(c, Color.White, .3f)) } <= 2)
        }
        val blocks = boards.sumOf { b -> b.sumOf { row -> row.count { it != null } } }
        for (style in styles) assertEquals("$style", blocks, draws { versus(style, null) })
    }

    @Test fun hardDropsMakeNoNewPicturesAndStayFastOnBothVersusBoards() {
        val report = StringBuilder("both versus boards, ${boards.sumOf { b -> b.sumOf { r -> r.count { it != null } } }} blocks\n")
        fun timed(style: TileStyle, ripple: DropRipple?): Double {
            val p = Picture()
            val t0 = System.nanoTime()
            draw(Canvas(p.beginRecording(1080, 2000))) { versus(style, ripple) }
            p.endRecording()
            return (System.nanoTime() - t0) / 1e6
        }
        for (style in styles) {
            val first = timed(style, null) // paints every picture this screen needs
            repeat(30) { timed(style, null) }
            val before = TileSprites.drawn
            val still = (0 until 60).map { timed(style, null) }.sorted()[30]
            val lit = ArrayList<Double>()
            repeat(3) {
                val r = ripple()
                repeat(60) { r.advance(1 / 60.0); lit += timed(style, r) }
            }
            assertEquals("$style: pictures made during hard drops", 0, TileSprites.drawn - before)
            // Getting this style ready while the level before it plays, one picture per frame.
            val warm = StyleWarmUp()
            val ready = (0 until 8).maxOf {
                val p = Picture()
                val c = Canvas(p.beginRecording(1080, 2000))
                val t0 = System.nanoTime()
                draw(c) { warm.step(this, style, 2, 85f) }
                ((System.nanoTime() - t0) / 1e6).also { p.endRecording() }
            }
            report.append("%-12s first %.1f ms, or %.1f ms at most per frame when made ready, still %.2f ms, hard drops mean %.2f ms, 99th percentile %.2f ms, worst %.2f ms\n".format(
                style, first, ready, still, lit.average(), lit.sorted()[lit.size * 99 / 100], lit.max()))
            assertTrue("$style\n$report", lit.sorted()[lit.size / 2] < 8.0)
        }
        println(report)
    }

    @Test fun theNextStyleIsReadyBeforeTheLevelStarts() {
        val cell = 71f
        for (style in styles) {
            val warm = StyleWarmUp()
            for (frame in 0 until 12) {
                val before = TileSprites.drawn
                draw(Canvas(android.graphics.Canvas(Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)))) { warm.step(this, style, 2, cell) }
                assertTrue("$style frame $frame", TileSprites.drawn - before <= 1)
            }
            val before = TileSprites.drawn
            draws { for (c in colors) drawTile(style, Offset.Zero, cell, c) }
            assertEquals("$style pictures left to paint", 0, TileSprites.drawn - before)
        }
        // Nothing of it shows.
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        draw(Canvas(android.graphics.Canvas(bmp))) { StyleWarmUp().step(this, TileStyle.DICE, 2, 70f) }
        assertTrue(IntArray(10000).also { bmp.getPixels(it, 0, 100, 0, 0, 100, 100) }.all { it == 0 })
    }

    @Test fun aLitBlockKeepsItsPiece() {
        // The glow lightens the colour a block is drawn with; it must still find its own picture.
        for (t in PieceType.PLAYABLE) for (k in 0..60) { // the strongest glow is 60%
            val c = Color(t.argb)
            assertEquals("$t $k", pieceSlot(c), pieceSlot(lerp(c, Color.White, k / 100f)))
        }
    }

    @Test fun jellyJoinsOnlyBlocksOfTheSamePiece() {
        val o = PieceType.O
        val board = arrayOf(arrayOf<PieceType?>(o, o, null), arrayOf<PieceType?>(o, PieceType.T, null))
        assertEquals(Joins.RIGHT or Joins.UP, boardJoins(board, 0, 0))
        assertEquals(Joins.LEFT, boardJoins(board, 1, 0))
        assertEquals(0, boardJoins(board, 2, 0))
        assertEquals(Joins.DOWN, boardJoins(board, 0, 1))
        assertEquals(0, boardJoins(board, 1, 1))
        // Grey blobs look the same whatever they touch.
        val grey = Color(PieceType.G.argb)
        fun shot(joins: Int): IntArray {
            val bmp = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
            draw(Canvas(android.graphics.Canvas(bmp))) { drawTile(TileStyle.JELLY, Offset.Zero, 40f, grey, joins = joins) }
            return IntArray(1600).also { bmp.getPixels(it, 0, 40, 0, 0, 40, 40) }
        }
        assertArrayEquals(shot(0), shot(15))
    }

    @Test fun touchingBlocksOfAPieceJoinFromBothSides() {
        for (t in PieceType.PLAYABLE) for (state in t.states) {
            val cells = state.map { (c, r) -> Cell(c, -r) }
            val pairs = cells.indices.sumOf { i -> (0 until i).count { abs(cells[i].x - cells[it].x) + abs(cells[i].y - cells[it].y) == 1 } }
            assertEquals("$t", 2 * pairs, cells.sumOf { Integer.bitCount(pieceJoins(cells, it)) })
            val section = GameOverSection(0, t, cells)
            assertEquals("$t falling", 2 * pairs, cells.sumOf { Integer.bitCount(sectionJoins(section, it)) })
        }
        val column = GameOverSection(0, PieceType.I, listOf(Cell(0, 0), Cell(0, 1)))
        assertEquals(Joins.UP, sectionJoins(column, Cell(0, 0)))
        assertEquals("the win animation stores rows upside down", Joins.DOWN, sectionJoins(column, Cell(0, 0), flipped = true))
        val two = GameOverSection(0, PieceType.O, listOf(Cell(0, 0), Cell(1, 0)), mapOf(Cell(1, 0) to PieceType.T))
        assertEquals("different pieces in one section stay apart", 0, two.cells.sumOf { sectionJoins(two, it) })
    }

    @Test fun joinedJellyHasNoSeamAtAnySize() {
        for (cell in listOf(84f, 37f, 25.4f, 12.7f)) {
            val w = (cell * 2 + 8).toInt()
            val bmp = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888)
            draw(Canvas(android.graphics.Canvas(bmp))) {
                drawTile(TileStyle.JELLY, Offset(3.3f, 3f), cell, colors[0], joins = Joins.RIGHT)
                drawTile(TileStyle.JELLY, Offset(3.3f + cell, 3f), cell, colors[0], joins = Joins.LEFT)
            }
            val y = (3 + cell / 2).toInt()
            for (x in (3 + cell * .5f).toInt()..(3 + cell * 1.5f).toInt()) assertEquals("$cell px, column $x", 255, bmp.getPixel(x, y) ushr 24)
        }
    }

    @Test fun aSavedStyleThatNoLongerExistsGoesBackToTheShuffle() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("tetromino", Context.MODE_PRIVATE)
        prefs.edit().putString("tile_style", "WATERCOLOUR").commit()
        assertNull(Settings(context).fixedTileStyle)
        prefs.edit().putString("tile_style", "JELLY").commit()
        assertEquals(TileStyle.JELLY, Settings(context).fixedTileStyle)
    }
}
