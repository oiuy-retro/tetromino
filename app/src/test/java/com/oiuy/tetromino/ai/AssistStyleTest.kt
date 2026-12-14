package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class AssistStyleTest {
    /** Bottom row missing column 4, next row missing 3-5, roof over column 3: a T-spin double slot. */
    private fun slotRows() = IntArray(AiBoard.H) { y ->
        when (y) {
            0 -> AiBoard.FULL and (1 shl 4).inv()
            1 -> AiBoard.FULL and (0b111 shl 3).inv()
            2 -> 0b1111
            else -> 0
        }
    }

    private val empty = AiBoard(IntArray(AiBoard.H))
    private fun outcome(lines: Int, tSpin: TSpin = TSpin.NONE) = LockOutcome(empty, lines, tSpin, false, false)

    @Test fun findsTheTSpinDoubleSlot() {
        val eval = AiEvaluator(0.0, false, AssistStyle.TSPIN)
        assertEquals(16, eval.tSlot(AiBoard(slotRows())))
        assertEquals(-1, eval.tSlot(empty))
        // Without the roof there is nothing to spin under.
        val open = slotRows().also { it[2] = 0 }
        assertEquals(-1, eval.tSlot(AiBoard(open)))
    }

    @Test fun tSpinStyleValuesTheSlotAndTheSpin() {
        val balanced = AiEvaluator(0.5, false)
        val tspin = AiEvaluator(0.5, false, AssistStyle.TSPIN)
        val slot = AiBoard(slotRows())
        assertTrue(tspin.board(slot) > balanced.board(slot) + 5.0)
        val spin = outcome(2, TSpin.FULL)
        assertTrue(tspin.clear(spin, ChainState(), 3, 0).first > balanced.clear(spin, ChainState(), 3, 0).first)
    }

    @Test fun tetrisStyleWantsFourLinesAndNotSingles() {
        val balanced = AiEvaluator(0.0, true)
        val tetris = AiEvaluator(0.0, true, AssistStyle.TETRIS)
        assertTrue(tetris.clear(outcome(4), ChainState(), 6, 0).first > balanced.clear(outcome(4), ChainState(), 6, 0).first)
        assertTrue(tetris.clear(outcome(1), ChainState(), 2, 0).first < balanced.clear(outcome(1), ChainState(), 2, 0).first)
    }

    @Test fun comboStyleRewardsKeepingTheComboGoing() {
        val balanced = AiEvaluator(1.0, false)
        val combo = AiEvaluator(1.0, false, AssistStyle.COMBO)
        val running = ChainState(combo = 3)
        assertTrue(combo.clear(outcome(1), running, 4, 0).first > balanced.clear(outcome(1), running, 4, 0).first + 5.0)
        // Rows one block short of full are worth keeping for the next clears.
        val ready = AiBoard(IntArray(AiBoard.H) { y -> if (y < 3) AiBoard.FULL and (1 shl 9).inv() else 0 })
        assertTrue(combo.board(ready) > AiEvaluator(0.0, false).board(ready))
    }

    @Test fun fullClearStyleWantsAnEmptyBoardAndALowFlatStack() {
        val balanced = AiEvaluator(0.0, true)
        val full = AiEvaluator(0.0, true, AssistStyle.FULL_CLEAR)
        val pc = LockOutcome(empty, 2, TSpin.NONE, true, false)
        assertTrue(full.clear(pc, ChainState(), 2, 0).first > balanced.clear(pc, ChainState(), 2, 0).first + 20.0)
        // Two flat rows with a gap at the right end: a good start for a full clear.
        val low = AiBoard(IntArray(AiBoard.H) { y -> if (y < 2) 0b0011111111 else 0 })
        // The same blocks stacked six high: no full clear from here.
        val tall = AiBoard(IntArray(AiBoard.H) { y -> if (y < 6) 0b0000000111 else 0 })
        assertTrue(full.board(low) - full.board(tall) > balanced.board(low) - balanced.board(tall))
    }

    @Test fun fullClearHypeDealsThePieceThatEmptiesTheBoard() {
        val dealer = HypeDealer(Bag(Random(8)), AiLevel.LEVEL_20, random = Random(1), style = AssistStyle.FULL_CLEAR)
        // One row missing its left four blocks: only a flat I empties the board.
        val rows = IntArray(AiBoard.H) { y -> if (y == 0) AiBoard.FULL and 0b1111.inv() else 0 }
        assertEquals(PieceType.I, dealer.bestOfAll(AiBoard(rows)))
    }

    @Test fun balancedIsTheDefaultAndUnchanged() {
        val a = AiEvaluator(0.7, false)
        val b = AiEvaluator(0.7, false, AssistStyle.BALANCED)
        val slot = AiBoard(slotRows())
        assertEquals(a.board(slot), b.board(slot), 0.0)
        assertEquals(a.clear(outcome(2), ChainState(), 3, 0).first, b.clear(outcome(2), ChainState(), 3, 0).first, 0.0)
        assertEquals(AssistStyle.BALANCED, AssistStyle.fromName(null))
        assertEquals(AssistStyle.COMBO, AssistStyle.fromName("COMBO"))
    }

    @Test fun tSpinHypeDealsTheTForTheSlot() {
        val dealer = HypeDealer(Bag(Random(8)), AiLevel.LEVEL_20, random = Random(1), style = AssistStyle.TSPIN)
        assertEquals(PieceType.T, dealer.bestOfAll(AiBoard(slotRows())))
    }

    @Test fun tetrisHypeDealsTheIForTheWell() {
        val dealer = HypeDealer(Bag(Random(8)), AiLevel.LEVEL_20, random = Random(1), style = AssistStyle.TETRIS)
        val rows = IntArray(AiBoard.H) { y -> if (y < 4) AiBoard.FULL and (1 shl 9).inv() else 0 }
        assertEquals(PieceType.I, dealer.bestOfAll(AiBoard(rows)))
    }

    @Test fun everyStyleSurvivesWithTheAssist() {
        for (style in AssistStyle.entries) {
            val assist = RotationAssist(AiLevel.LEVEL_20, scoreAttack = true, random = Random(2), style = style)
            val g = Game(1, Random(4), spawnRotation = { assist.rotationFor(it) })
            val cpu = AiPlayer(AiProfile.MASTER, true, Random(5))
            var t = 0.0
            while (g.state == GameState.PLAYING && g.piecesPlaced < 80 && t < 300.0) {
                cpu.update(g, 1 / 30.0); g.tick(1 / 30.0); g.events.drain { }
                t += 1 / 30.0
            }
            assertTrue("$style placed ${g.piecesPlaced}", g.piecesPlaced >= 40)
        }
    }
}
