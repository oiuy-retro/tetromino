package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.oiuy.tetromino.game.Cell
import com.oiuy.tetromino.game.PieceType
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders a preview PNG of every block style with the real drawing code, for checking the
 * looks by eye. Skipped unless the TILE_PREVIEW_DIR environment variable names a folder:
 *
 *     TILE_PREVIEW_DIR=/tmp/tile-previews ./gradlew testDebugUnitTest --tests '*TilePreviewRender*'
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TilePreviewRender {
    private val board = listOf(
        "...ggg....",
        "....g...I.",
        "L.......IJ",
        "L..ZZ..TIJ",
        "LLSSZZTTIJ",
        "OOSS.OOTJJ",
    )

    private fun color(ch: Char): Color? = when (ch) {
        'I' -> Color(PieceType.I.argb); 'O' -> Color(PieceType.O.argb); 'T', 'g' -> Color(PieceType.T.argb)
        'S' -> Color(PieceType.S.argb); 'Z' -> Color(PieceType.Z.argb); 'J' -> Color(PieceType.J.argb)
        'L' -> Color(PieceType.L.argb); else -> null
    }

    private fun render(w: Int, h: Int, block: DrawScope.() -> Unit): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = androidx.compose.ui.graphics.Canvas(android.graphics.Canvas(bmp))
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat()), block)
        return bmp
    }

    private fun DrawScope.scene(style: TileStyle, level: Int) {
        drawRect(Color(0xFF0E0E16))
        // A row of big blocks: the seven pieces, the grey held piece and a flashing S.
        val big = 72f
        val singles = PieceType.PLAYABLE.map { Color(it.argb) } + Color(0xFF6A6A74) + lerp(Color(PieceType.S.argb), Color.White, 0.5f)
        singles.forEachIndexed { i, c -> drawTile(style, Offset(12f + i * (big + 6f), 40f), big, c, level = level) }
        // A small board with a stack and a landing shadow, at a typical phone cell size.
        val cell = 37f
        val ox = 12f; val oy = 130f
        drawRect(Color(0xFF1A1A26), Offset(ox, oy), Size(cell * 10, cell * board.size))
        for ((r, row) in board.withIndex()) for ((c, ch) in row.withIndex()) {
            val col = color(ch) ?: continue
            drawTile(style, Offset(ox + c * cell, oy + r * cell), cell, col, ghost = ch == 'g', level = level)
        }
        // The same stack at an odd, small cell size, to check pixel styles stay crisp.
        val small = 23f
        val sx = ox + cell * 10 + 20f
        drawRect(Color(0xFF1A1A26), Offset(sx, oy), Size(small * 10, small * board.size))
        for ((r, row) in board.withIndex()) for ((c, ch) in row.withIndex()) {
            val col = color(ch) ?: continue
            drawTile(style, Offset(sx + c * small, oy + r * small), small, col, ghost = ch == 'g', level = level)
        }
    }

    private fun label(bmp: Bitmap, text: String, x: Float, y: Float, size: Float) {
        val p = Paint().apply { this.color = android.graphics.Color.WHITE; textSize = size; isAntiAlias = true }
        android.graphics.Canvas(bmp).drawText(text, x, y, p)
    }

    private fun save(bmp: Bitmap, file: File) {
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun renderEveryStyle() {
        val dir = System.getenv("TILE_PREVIEW_DIR")
        assumeTrue("set TILE_PREVIEW_DIR to render previews", !dir.isNullOrBlank())
        val out = File(dir!!).apply { mkdirs() }
        val w = 720; val h = 360
        val shots = TileStyle.entries.map { style ->
            val bmp = render(w, h) { scene(style, 1) }
            label(bmp, "\u0023" + (style.ordinal + 1) + "  " + style.label + "  (" + style.name + ")", 12f, 28f, 22f)
            save(bmp, File(out, style.name.lowercase() + ".png"))
            bmp
        }
        // Console 1989 at all ten level palettes.
        val levels = render(10 * 8 * 40 + 40, 140) {
            drawRect(Color(0xFF0E0E16))
            for (lv in 1..10) PieceType.PLAYABLE.forEachIndexed { i, p ->
                val x = 12f + (lv - 1) * 8 * 40f + (i % 4) * 36f
                val y = 30f + (i / 4) * 36f
                drawTile(TileStyle.CONSOLE_89, Offset(x, y), 36f, Color(p.argb), level = lv)
            }
        }
        label(levels, "Console 1989, levels 1 to 10", 12f, 22f, 18f)
        save(levels, File(out, "console_89_levels.png"))
        // Block-world close-up: each block at 160 pixels.
        val close = render(8 * 170 + 10, 200) {
            drawRect(Color(0xFF0E0E16))
            val cs = PieceType.PLAYABLE.map { Color(it.argb) } + Color(0xFF6A6A74)
            cs.forEachIndexed { i, c -> drawTile(TileStyle.VOXEL, Offset(10f + i * 170f, 30f), 160f, c) }
        }
        label(close, "Block world close-up", 10f, 22f, 18f)
        save(close, File(out, "voxel_closeup.png"))
        // Contact sheet of every style at half size.
        val cols = 3
        val tw = w / 2; val th = h / 2
        val rows = (shots.size + cols - 1) / cols
        val sheet = Bitmap.createBitmap(cols * tw, rows * th, Bitmap.Config.ARGB_8888)
        val sc = android.graphics.Canvas(sheet)
        sc.drawColor(android.graphics.Color.BLACK)
        val paint = Paint().apply { isFilterBitmap = true }
        shots.forEachIndexed { i, b ->
            val x = (i % cols) * tw; val y = (i / cols) * th
            sc.drawBitmap(b, Rect(0, 0, w, h), Rect(x, y, x + tw, y + th), paint)
        }
        save(sheet, File(out, "all.png"))
        savePictureStyles(File(out, "picture_styles.png"))
    }

    /** The picture styles on one labelled sheet: every piece, then a stack with garbage and a landing shadow. */
    private fun savePictureStyles(file: File) {
        val styles = TileStyle.entries.filter { it >= TileStyle.JEWEL && it != TileStyle.MODERN }
        val stack = listOf(
            "..ggg.....", "...g......", "..........", "L........J", "L.......IJ", "LL.ZZ..TJJ",
            "OO..ZZTTIL", "OOSS.OOTIL", "SSS.IOOILL", "SGGGIGGGGG", "GGG.GGGGGG",
        ).map { it.toCharArray() }
        val tw = 960; val th = 312
        val bmp = render(2 * tw, (styles.size + 1) / 2 * th) {
            drawRect(Color(0xFF0E0E16))
            styles.forEachIndexed { k, style ->
                val x0 = (k % 2) * tw + 20f; val y0 = (k / 2) * th + 50f
                PieceType.entries.forEachIndexed { i, p -> drawTile(style, Offset(x0 + (i % 4) * 116f, y0 + (i / 4) * 124f), 108f, Color(p.argb)) }
                val board = Array(stack.size) { y -> Array(10) { x -> PieceType.entries.firstOrNull { it.name[0] == stack[stack.size - 1 - y][x] } } }
                val cell = 22f
                val bx = x0 + 490f
                drawRect(Color(0xFF1A1A26), Offset(bx, y0), Size(cell * 10, cell * board.size))
                for (y in board.indices) for (x in 0 until 10) {
                    val at = Offset(bx + x * cell, y0 + (board.size - 1 - y) * cell)
                    board[y][x]?.let { drawTile(style, at, cell, Color(it.argb), joins = boardJoins(board, x, y)) }
                    if (stack[stack.size - 1 - y][x] == 'g') drawTile(style, at, cell, Color(PieceType.T.argb), ghost = true)
                }
                // Whole pieces at the size of the falling one, and tiny ones as on the CPU's board.
                PieceType.PLAYABLE.forEachIndexed { i, p ->
                    val cells = p.states[0].map { (c, r) -> Cell(c, -r) }
                    for ((big, ox, oy) in listOf(Triple(22f, 735f + (i % 2) * 92f, (i / 2) * 50f), Triple(12f, 735f + (i % 4) * 50f, 200f + (i / 4) * 26f))) {
                        if (big == 22f && i == 6) continue
                        for (c in cells) drawTile(style, Offset(x0 + ox + c.x * big * .98f, y0 + oy - c.y * big * .98f), big * .98f, Color(p.argb), joins = pieceJoins(cells, c))
                    }
                }
            }
        }
        styles.forEachIndexed { k, style -> label(bmp, style.label, (k % 2) * tw + 20f, (k / 2) * th + 36f, 26f) }
        save(bmp, file)
    }
}
