package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.GameEvent
import com.oiuy.tetromino.game.GameState
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class AiSurgeTest {
    @Test fun simPacksFullRowsUnderThePile() {
        val rows = IntArray(AiBoard.H)
        rows[0] = AiBoard.FULL           // already packed
        rows[1] = AiBoard.FULL xor 1     // gap at column 0
        rows[2] = AiBoard.FULL xor 1
        val b = AiBoard(rows, floor = 1, surging = true)
        // A vertical I in column 0 fills rows 1..4.
        val out = AiSim.lock(b, Placement(com.oiuy.tetromino.game.PieceType.I, 1, -2, 4, false, com.oiuy.tetromino.game.TSpin.NONE))
        assertTrue(out.packed)
        assertEquals(2, out.lines)
        assertEquals(3, out.board.floor)
        for (y in 0 until 3) assertEquals(AiBoard.FULL, out.board.rows[y])
        // The I's top two cells stay where they were (rows 3 and 4).
        assertEquals(1, out.board.rows[3])
        assertEquals(1, out.board.rows[4])
    }

    @Test fun aSurgeEndingClearsThePileInTheSim() {
        val rows = IntArray(AiBoard.H)
        for (y in 0 until 5) rows[y] = AiBoard.FULL
        rows[5] = 1
        val b = AiBoard(rows, floor = 5, surging = false)
        val out = AiSim.lock(b, Placement(com.oiuy.tetromino.game.PieceType.O, 0, 4, 7, false, com.oiuy.tetromino.game.TSpin.NONE))
        assertTrue(out.release)
        assertEquals(5, out.lines)
        assertEquals(0, out.board.floor)
        assertEquals(1, out.board.rows[0])
    }

    @Test fun reachingTheTopInTheSimClearsThePile() {
        val rows = IntArray(AiBoard.H)
        rows[0] = AiBoard.FULL
        rows[1] = AiBoard.FULL
        for (y in 2 until 16) rows[y] = AiBoard.FULL xor (1 shl 9)
        val b = AiBoard(rows, floor = 2, surging = true)
        // An O on columns 0-1 lands on row 16, lifting the stack to 18 rows.
        val out = AiSim.lock(b, Placement(com.oiuy.tetromino.game.PieceType.O, 0, -1, 17, false, com.oiuy.tetromino.game.TSpin.NONE))
        assertTrue(out.release)
        assertFalse(out.lockOut)
        assertEquals(2, out.lines)
        assertEquals(0, out.board.floor)
        assertFalse(out.board.surging)
    }

    @Test fun cpuSurgesInAPanicWhenNearTheTop() {
        val brain = AiBrain(AiLevel.LEVEL_10.profile, scoreAttack = false, Random(1))
        val g = Game(1, Random(2), surgeEnabled = true)
        g.debugSetSurgeCharge(0.5)
        for (y in 0 until 8) for (x in 0 until 9) g.board[y][x] = com.oiuy.tetromino.game.PieceType.Z
        assertFalse("a low stack and half a meter: wait", brain.wantsSurge(g))
        for (y in 8 until AiBrain.PANIC_HEIGHT) for (x in 0 until 9) g.board[y][x] = com.oiuy.tetromino.game.PieceType.Z
        assertTrue("close to the top: surge now", brain.wantsSurge(g))
        g.debugSetSurgeCharge(0.1)
        assertFalse("not enough charge to surge", brain.wantsSurge(g))
    }

    @Test fun aPanicSurgeGoesForLinesOverEverythingElse() {
        val brain = AiBrain(AiLevel.LEVEL_20.profile, scoreAttack = false, Random(1))
        val g = Game(1, Random(2), surgeEnabled = true)
        // A full meter on a low stack is a normal surge.
        g.debugSetSurgeCharge(1.0)
        assertTrue(brain.wantsSurge(g))
        assertFalse(brain.panicSurge)
        // Near the top it is a panic surge.
        for (y in 0 until AiBrain.PANIC_HEIGHT) for (x in 0 until 9) g.board[y][x] = com.oiuy.tetromino.game.PieceType.Z
        assertTrue(brain.wantsSurge(g))
        assertTrue(brain.panicSurge)

        // The evaluator in that mode pays well for every packed line, however high the stack.
        val eval = AiEvaluator(0.5, scoreAttack = false)
        val rows = IntArray(AiBoard.H)
        for (y in 0 until 2) rows[y] = AiBoard.FULL
        for (y in 2 until 16) rows[y] = AiBoard.FULL xor 1
        val packed = LockOutcome(AiBoard(rows, floor = 2, surging = true), 2, com.oiuy.tetromino.game.TSpin.NONE, false, false, packed = true)
        val normal = eval.clear(packed, ChainState(), 16, 0).first
        eval.linesFirst = true
        val panic = eval.clear(packed, ChainState(), 16, 0).first
        assertEquals(0.0, normal, 1e-9)
        assertEquals(2 * AiEvaluator.LINES_FIRST_REWARD, panic, 1e-9)
    }

    @Test fun cpuPanicSurgesFromAHighStackAndPacksLines() {
        var packedTotal = 0
        var survived = 0
        for (seed in 1..4) {
            val g = Game(1, Random(seed), surgeEnabled = true)
            val gaps = Random(seed + 40)
            for (y in 0 until 14) {
                val gap = gaps.nextInt(Game.WIDTH)
                for (x in 0 until Game.WIDTH) if (x != gap) g.board[y][x] = com.oiuy.tetromino.game.PieceType.G
            }
            g.debugSetSurgeCharge(1.0)
            val ai = AiPlayer(AiLevel.LEVEL_15, scoreAttack = false, random = Random(seed + 9))
            var t = 0.0
            var started = false
            var panic = false
            while (t < 40.0 && g.state == GameState.PLAYING) {
                ai.update(g, 1 / 60.0)
                g.tick(1 / 60.0)
                g.events.drain { e ->
                    if (e == GameEvent.SurgeStarted && !started) { started = true; panic = ai.brain.panicSurge }
                    if (e is GameEvent.SurgePacked) packedTotal += e.lines
                }
                t += 1 / 60.0
            }
            assertTrue("seed $seed: panic surge started", started)
            assertTrue("seed $seed: it was a panic surge", panic)
            if (g.state == GameState.PLAYING) survived++
        }
        println("panic surges packed $packedTotal lines, $survived of 4 survived")
        assertTrue("packed plenty of lines ($packedTotal)", packedTotal >= 12)
        assertTrue("most survived ($survived)", survived >= 3)
    }

    @Test fun cpuPlaysABattleWithSurge() {
        val m = com.oiuy.tetromino.versus.VersusMatch(
            com.oiuy.tetromino.versus.VersusRules.BATTLE, AiLevel.LEVEL_15, seed = 4, surge = true,
        )
        var surges = 0
        var t = 0.0
        while (m.result == null && t < 90.0) {
            m.tick(1 / 60.0)
            m.player.events.drain { }
            m.cpu.events.drain { e -> if (e == GameEvent.SurgeStarted) surges++ }
            t += 1 / 60.0
        }
        assertTrue(m.player.surgeEnabled && m.cpu.surgeEnabled)
        assertTrue("the CPU started a surge", surges > 0)
    }

    @Test fun grandmasterSurgesAndSurvives() {
        val g = Game(1, Random(5), surgeEnabled = true)
        val ai = AiPlayer(AiLevel.LEVEL_20.profile, scoreAttack = true, random = Random(6))
        var surges = 0
        var packed = 0
        var t = 0.0
        while (t < 240.0 && g.state == GameState.PLAYING) {
            ai.update(g, 1 / 60.0)
            g.tick(1 / 60.0)
            g.events.drain { e ->
                if (e == GameEvent.SurgeStarted) surges++
                if (e is GameEvent.SurgePacked) packed += e.lines
            }
            t += 1 / 60.0
        }
        assertEquals(GameState.PLAYING, g.state)
        assertTrue("the CPU started a surge", surges > 0)
        assertTrue("the CPU packed lines", packed > 0)
    }
}
