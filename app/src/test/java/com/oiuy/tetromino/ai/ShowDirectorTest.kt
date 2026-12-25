package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class ShowDirectorTest {
    /** Play the home-screen show for up to [seconds]; returns the highest stack it piled up. */
    private fun play(show: ShowDirector, game: Game, seconds: Double, stopAfterAllClears: Int = Int.MAX_VALUE): Pair<Int, Double> {
        var t = 0.0
        var highest = 0
        while (t < seconds && game.state == GameState.PLAYING && show.allClears < stopAfterAllClears) {
            show.update(game, 1 / 60.0)
            game.tick(1 / 60.0)
            game.events.drain { show.onEvent(it) }
            highest = maxOf(highest, AiBoard.of(game.board).heights().max())
            t += 1 / 60.0
        }
        return highest to t
    }

    @Test fun pilesUpAMessyStackWithoutClearing() {
        val game = Game(1, Random(4))
        val show = ShowDirector(AiLevel.LEVEL_20.profile, Random(5))
        var t = 0.0
        while (show.phase == ShowDirector.Phase.PILE && t < 60.0 && game.state == GameState.PLAYING) {
            show.update(game, 1 / 60.0)
            game.tick(1 / 60.0)
            game.events.drain { show.onEvent(it) }
            t += 1 / 60.0
        }
        assertEquals(ShowDirector.Phase.DIG, show.phase)
        val board = AiBoard.of(game.board)
        val h = board.heights()
        var holes = 0
        for (x in 0 until AiBoard.W) for (y in 0 until h[x]) if ((board.rows[y] shr x) and 1 == 0) holes++
        assertTrue("piled most of the way up (${h.max()})", h.max() >= ShowDirector.PILE_HEIGHT)
        assertTrue("messy, with holes ($holes)", holes >= 10)
        assertTrue("no lines cleared while piling (${game.lines})", game.lines <= 2)
    }

    @Test fun digsDownToAnAllClear() {
        var total = 0
        for (seed in 1..3) {
            val game = Game(1, Random(seed))
            val show = ShowDirector(AiLevel.LEVEL_20.profile, Random(seed + 20))
            val (highest, _) = play(show, game, 150.0, stopAfterAllClears = 1)
            assertTrue("seed $seed piled up high first ($highest)", highest >= ShowDirector.PILE_HEIGHT)
            total += show.allClears
        }
        assertTrue("all clears in most games ($total of 3)", total >= 2)
    }
}
