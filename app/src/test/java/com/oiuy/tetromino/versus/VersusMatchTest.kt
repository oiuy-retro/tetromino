package com.oiuy.tetromino.versus

import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.AiPlayer
import com.oiuy.tetromino.game.GameState
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class VersusMatchTest {
    private fun play(m: VersusMatch, maxSeconds: Double): VersusMatch {
        var t = 0.0
        while (m.result == null && t < maxSeconds) {
            m.tick(1 / 60.0)
            m.player.events.drain { }
            m.cpu.events.drain { }
            t += 1 / 60.0
        }
        return m
    }

    @Test fun bothSidesGetTheSamePieces() {
        val m = VersusMatch(VersusRules.BATTLE, AiLevel.CASUAL, seed = 11)
        assertEquals(m.player.current!!.type, m.cpu.current!!.type)
        assertEquals(m.player.nextQueue(5), m.cpu.nextQueue(5))
    }

    @Test fun nothingMovesDuringTheCountdown() {
        val m = VersusMatch(VersusRules.BATTLE, AiLevel.MASTER, seed = 2)
        val y = m.cpu.current!!.y
        repeat(150) { m.tick(1 / 60.0) } // 2.5 s
        assertTrue(m.isCountingDown)
        assertEquals(y, m.cpu.current!!.y)
        assertEquals(0, m.cpu.piecesPlaced)
        repeat(120) { m.tick(1 / 60.0) }
        assertFalse(m.isCountingDown)
    }

    @Test fun pausingThePlayerFreezesTheCpu() {
        val m = VersusMatch(VersusRules.BATTLE, AiLevel.MASTER, seed = 2)
        repeat(60 * 6) { m.tick(1 / 60.0) }
        m.pause()
        val placed = m.cpu.piecesPlaced
        repeat(60 * 5) { m.tick(1 / 60.0) }
        assertEquals(placed, m.cpu.piecesPlaced)
        m.resume()
        repeat(60 * 3) { m.tick(1 / 60.0) }
        assertTrue(m.cpu.piecesPlaced > placed)
    }

    @Test fun scoreAttackEndsWhenTheClockRunsOut() {
        val m = VersusMatch(
            VersusRules.SCORE_ATTACK, AiLevel.SKILLED, seed = 3,
            autoPlayer = AiPlayer(AiLevel.SKILLED, true, Random(8)),
        )
        play(m, 200.0)
        assertNotNull(m.result)
        assertEquals(0.0, m.timeLeft, 1e-9)
        assertTrue(m.resultReason.startsWith("Time's up"))
        assertTrue(m.cpu.score > 0 && m.player.score > 0)
        val expected = when {
            m.player.score > m.cpu.score -> VersusResult.WIN
            m.player.score < m.cpu.score -> VersusResult.LOSS
            else -> VersusResult.DRAW
        }
        assertEquals(expected, m.result)
        // Neither board moves after the whistle.
        val placed = m.cpu.piecesPlaced
        repeat(120) { m.tick(1 / 60.0) }
        assertEquals(placed, m.cpu.piecesPlaced)
    }

    @Test fun anIdlePlayerLosesABattleByToppingOut() {
        val m = play(VersusMatch(VersusRules.BATTLE, AiLevel.EXPERT, seed = 4), 600.0)
        assertEquals(VersusResult.LOSS, m.result)
        assertEquals(GameState.OVER, m.player.state)
        assertTrue("garbage reached the player", m.player.garbageReceived > 0)
        // After the decision only the collapse runs; the result screen follows.
        repeat(60 * 6) { m.tick(1 / 60.0) }
        assertTrue(m.showResult)
    }

    @Test fun masterBeatsRookieInABattle() {
        var masterWins = 0
        for (seed in 1L..3L) {
            val m = VersusMatch(
                VersusRules.BATTLE, AiLevel.MASTER, seed = seed,
                autoPlayer = AiPlayer(AiLevel.ROOKIE, false, Random(seed)),
            )
            play(m, 900.0)
            if (m.result == VersusResult.LOSS) masterWins++
        }
        assertEquals(3, masterWins)
    }
}
