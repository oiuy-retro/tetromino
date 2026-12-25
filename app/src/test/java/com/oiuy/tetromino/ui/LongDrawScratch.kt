package com.oiuy.tetromino.ui
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.*
import com.oiuy.tetromino.ai.*
import com.oiuy.tetromino.game.*
import com.oiuy.tetromino.ui.fx.DropRipple
import com.oiuy.tetromino.versus.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import kotlin.random.Random
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34]) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class LongDrawScratch {
    @Test fun matches() {
        val c = Canvas(android.graphics.Canvas(Bitmap.createBitmap(160, 320, Bitmap.Config.ARGB_8888)))
        fun draw(g: Game, r: DropRipple?, l: Boolean) = CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, c, Size(160f, 320f)) { drawBoard(g, r, l) }
        val end = System.nanoTime() + 300_000_000_000L
        var n = 0; var frames = 0L
        while (System.nanoTime() < end) {
            val s = Random(n * 31L + 7)
            val rules = VersusRules.entries.random(s)
            val m = VersusMatch(rules, AiLevel.entries.random(s), 1 + s.nextInt(15), s.nextLong(), autoPlayer = AiPlayer(AiLevel.entries.random(s), rules == VersusRules.SCORE_ATTACK, s), surge = n % 2 == 0)
            val styles = TileStyleOrder.shuffled(s); val ripple = DropRipple(); var t = 0.0; val v = s.nextInt(1000)
            while (t < 180 && !m.showResult) {
                val dt = if (s.nextInt(30) == 0) 0.1 else 1 / 30.0
                m.tick(dt); m.player.events.drain { ripple.onEvent(it) }; m.cpu.events.drain { }; ripple.advance(dt)
                setFrameTileStyle(styles.styleFor(m.player.level + v), m.player.level)
                draw(m.player, ripple, false); draw(m.cpu, null, true); t += dt; frames++
            }
            n++
        }
        println("LONGDRAW matches=$n frames=$frames")
    }
}
