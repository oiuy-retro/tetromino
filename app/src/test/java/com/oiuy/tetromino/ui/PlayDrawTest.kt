package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.AiPlayer
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import com.oiuy.tetromino.game.clearBoard
import com.oiuy.tetromino.game.fillRow
import com.oiuy.tetromino.game.verticalI
import com.oiuy.tetromino.ui.fx.DropRipple
import com.oiuy.tetromino.versus.VersusMatch
import com.oiuy.tetromino.versus.VersusRules
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/** Plays real games and draws the board every frame, so no moment of play can crash the drawing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayDrawTest {
    private val w = 160
    private val h = 320
    private val canvas = Canvas(android.graphics.Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))

    private fun draw(game: Game, ripple: DropRipple? = null, leaving: Boolean = false) =
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            drawBoard(game, ripple, leaving)
        }

    /** Tick and draw until the next piece is in play; returns how many frames showed lines packing. */
    private fun drawUntilNextPiece(g: Game): Int {
        var packing = 0
        var frames = 0
        do {
            g.tick(1 / 60.0)
            if (g.lineClearEffect?.packed == true) packing++
            draw(g)
        } while (g.current == null && g.state == GameState.PLAYING && frames++ < 300)
        return packing
    }

    /** The crash in 0.4.2-pre.11 and pre.12: the packed rows come up from under the floor. */
    @Test fun linesPackingInASurgeAreDrawnInEveryStyle() {
        for (style in TileStyle.entries) {
            setFrameTileStyle(style, 1)
            for (lines in 1..4) {
                val g = Game(1, Random(3), surgeEnabled = true)
                g.clearBoard()
                for (y in 0 until lines) g.fillRow(y, 0)
                g.debugSetSurgeCharge(1.0)
                assertTrue(g.activateSurge())
                g.debugSetCurrent(verticalI(0))
                g.hardDrop()
                assertTrue("$style, $lines", drawUntilNextPiece(g) > 5)
                assertEquals(lines, g.packedRows)
            }
        }
    }

    private fun play(surge: Boolean, seconds: Int, seed: Int) {
        var t = 0.0
        var games = 0
        while (t < seconds) {
            val g = Game(1, Random(seed + games++), surgeEnabled = surge)
            val ai = AiPlayer(AiLevel.LEVEL_20, scoreAttack = true, random = Random(seed + games))
            val ripple = DropRipple()
            var over = 0
            while (t < seconds && over < 200) {
                setFrameTileStyle(TileStyle.entries[(t / 2.0).toInt() % TileStyle.entries.size], g.level)
                ai.update(g, DT)
                g.tick(DT)
                g.events.drain { ripple.onEvent(it) }
                ripple.advance(DT)
                draw(g, ripple)
                if (g.state == GameState.OVER) over++
                t += DT
            }
        }
    }

    @Test fun aLongGameIsDrawnWithoutSurge() = play(surge = false, seconds = 90, seed = 5)

    @Test fun aLongGameIsDrawnWithSurge() = play(surge = true, seconds = 90, seed = 6)

    @Test fun wholeMatchesAreDrawnOnBothBoards() {
        for (rules in VersusRules.entries) for (surge in listOf(false, true)) {
            val m = VersusMatch(rules, AiLevel.LEVEL_20, seed = 11, autoPlayer = AiPlayer(AiLevel.LEVEL_18, rules == VersusRules.SCORE_ATTACK, Random(4)), surge = surge)
            var t = 0.0
            var after = 0
            while (t < 60 && after < 150) {
                setFrameTileStyle(TileStyle.entries[(t / 1.5).toInt() % TileStyle.entries.size], m.player.level)
                m.tick(DT)
                m.player.events.drain { }
                m.cpu.events.drain { }
                draw(m.player)
                draw(m.cpu, leaving = true)
                if (m.result != null) after++
                t += DT
            }
        }
    }

    private companion object {
        const val DT = 1 / 30.0
    }
}
