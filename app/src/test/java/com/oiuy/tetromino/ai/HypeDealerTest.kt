package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Bag
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameState
import com.oiuy.tetromino.game.PieceSource
import com.oiuy.tetromino.game.PieceType
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class HypeDealerTest {
    @Test fun firstUpNextIsAlwaysThePieceDealt() {
        for (level in AiLevel.entries) {
            val dealer = HypeDealer(Bag(Random(1)), level, random = Random(2))
            val g = Game(pieceSource = dealer)
            repeat(40) {
                if (g.state != GameState.PLAYING) return@repeat
                val shown = g.nextQueue(1).first()
                val placed = g.piecesPlaced
                g.hardDrop()
                // Small steps, so a piece that spawns already resting is checked before it locks.
                var guard = 600
                while (g.current == null || g.piecesPlaced == placed) {
                    if (g.state != GameState.PLAYING || guard-- <= 0) break
                    g.tick(1 / 120.0)
                }
                if (g.current != null && g.piecesPlaced == placed + 1) assertEquals("level $level", shown, g.current!!.type)
            }
        }
    }

    /**
     * Every piece dealt, in a whole game played by a CPU that also uses hold, is the piece that
     * was first in Up next just before. Checked at the source, so no timing can hide a mismatch.
     */
    @Test fun everyPieceDealtWasFirstInUpNext() {
        for (level in AiLevel.entries) {
            val honest = Honest(HypeDealer(Bag(Random(5)), level, random = Random(level.ordinal + 7L)))
            play(honest)
            assertTrue("level $level dealt ${honest.dealt}", honest.dealt >= 30)
        }
        val classic = Honest(com.oiuy.tetromino.game.TrueRandom(Random(12)))
        play(classic)
        assertTrue(classic.dealt >= 30)
    }

    private fun play(source: PieceSource) {
        val g = Game(pieceSource = source)
        val cpu = AiPlayer(AiProfile.MASTER, true, Random(3))
        var t = 0.0
        while (g.state == GameState.PLAYING && g.piecesPlaced < 60 && t < 600.0) {
            g.nextQueue() // what the screen shows each frame
            cpu.update(g, 1 / 30.0); g.tick(1 / 30.0); g.events.drain { }
            t += 1 / 30.0
        }
    }

    /** Fails the test if a dealt piece differs from the first one shown just before. */
    private class Honest(val inner: PieceSource) : PieceSource {
        var dealt = 0
        override fun next(): PieceType {
            val shown = inner.peek(1).first()
            val got = inner.next()
            assertEquals("piece ${dealt + 1}", shown, got)
            dealt++
            return got
        }
        override fun peek(count: Int) = inner.peek(count)
        override fun attach(game: Game) = inner.attach(game)
    }

    /** Passes pieces through and remembers every one dealt. */
    private class Recorder(val inner: PieceSource) : PieceSource {
        val dealt = ArrayList<PieceType>()
        override fun next(): PieceType = inner.next().also { dealt += it }
        override fun peek(count: Int) = inner.peek(count)
        override fun attach(game: Game) = inner.attach(game)
    }

    @Test fun belowLevel13EveryBagStaysWhole() {
        for (level in AiLevel.entries.take(12)) {
            val rec = Recorder(HypeDealer(Bag(Random(4)), level, random = Random(6)))
            val g = Game(pieceSource = rec)
            val cpu = AiPlayer(AiProfile.MASTER, true, Random(3))
            var t = 0.0
            while (rec.dealt.size < 70 && g.state == GameState.PLAYING && t < 600.0) {
                cpu.update(g, 1 / 30.0); g.tick(1 / 30.0); g.events.drain { }
                t += 1 / 30.0
            }
            assertTrue("level $level played ${rec.dealt.size}", rec.dealt.size >= 21)
            for (group in rec.dealt.chunked(7).filter { it.size == 7 }) {
                assertEquals("level $level", PieceType.PLAYABLE.toSet(), group.toSet())
            }
        }
    }

    @Test fun theBestOfAllSevenForAFourRowWellIsTheI() {
        val dealer = HypeDealer(Bag(Random(8)), AiLevel.LEVEL_20, random = Random(1))
        // Four full rows with column 9 open: only an I clears them all.
        val rows = IntArray(AiBoard.H) { y -> if (y < 4) AiBoard.FULL and (1 shl 9).inv() else 0 }
        assertEquals(PieceType.I, dealer.bestOfAll(AiBoard(rows)))
    }

    @Test fun chancesFollowTheLevel() {
        assertTrue(HypeDealer(Bag(), AiLevel.LEVEL_1).bestChance < 0.5)
        assertEquals(1.0, HypeDealer(Bag(), AiLevel.LEVEL_12).bestChance, 1e-9)
        assertEquals(0.0, HypeDealer(Bag(), AiLevel.LEVEL_12).freeChance, 1e-9)
        assertTrue(HypeDealer(Bag(), AiLevel.LEVEL_13).freeChance > 0.0)
        assertEquals(1.0, HypeDealer(Bag(), AiLevel.LEVEL_20).freeChance, 1e-9)
    }
}
