package com.oiuy.tetromino.versus

import com.oiuy.tetromino.ai.AiLevel
import com.oiuy.tetromino.ai.AiPlayer
import com.oiuy.tetromino.ai.AiProfile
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
        val m = VersusMatch(VersusRules.BATTLE, AiLevel.LEVEL_10, seed = 11, cpuProfile = AiProfile.CASUAL)
        assertEquals(m.player.current!!.type, m.cpu.current!!.type)
        assertEquals(m.player.nextQueue(5), m.cpu.nextQueue(5))
    }

    @Test fun nothingMovesDuringTheCountdown() {
        val m = VersusMatch(VersusRules.BATTLE, AiLevel.LEVEL_10, seed = 2, cpuProfile = AiProfile.MASTER)
        val y = m.cpu.current!!.y
        repeat(150) { m.tick(1 / 60.0) } // 2.5 s
        assertTrue(m.isCountingDown)
        assertEquals(y, m.cpu.current!!.y)
        assertEquals(0, m.cpu.piecesPlaced)
        repeat(120) { m.tick(1 / 60.0) }
        assertFalse(m.isCountingDown)
    }

    @Test fun pausingThePlayerFreezesTheCpu() {
        val m = VersusMatch(VersusRules.BATTLE, AiLevel.LEVEL_10, seed = 2, cpuProfile = AiProfile.MASTER)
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
            VersusRules.SCORE_ATTACK, AiLevel.LEVEL_10, seed = 3, cpuProfile = AiProfile.SKILLED,
            autoPlayer = AiPlayer(AiProfile.SKILLED, true, Random(8)),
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
        val m = play(VersusMatch(VersusRules.BATTLE, AiLevel.LEVEL_10, seed = 4, cpuProfile = AiProfile.EXPERT), 600.0)
        assertEquals(VersusResult.LOSS, m.result)
        assertEquals(GameState.OVER, m.player.state)
        assertTrue("garbage reached the player", m.player.garbageReceived > 0)
        // After the decision only the collapse runs; the result screen follows.
        repeat(60 * 6) { m.tick(1 / 60.0) }
        assertTrue(m.showResult)
    }

    @Test fun theWinnersStackFliesOutOfTheTop() {
        val m = play(VersusMatch(VersusRules.BATTLE, AiLevel.LEVEL_10, seed = 4, cpuProfile = AiProfile.EXPERT), 600.0)
        assertEquals(VersusResult.LOSS, m.result)
        assertFalse(m.player.won)
        assertTrue(m.cpu.won)
        assertEquals(GameState.OVER, m.cpu.state)
        assertTrue(m.cpu.gameOverEffect!!.upward)
        assertFalse(m.player.gameOverEffect!!.upward)
        assertFalse(m.showResult)
        repeat(60 * 6) { m.tick(1 / 60.0) }
        assertTrue(m.showResult)
    }

    @Test fun aTapJustAfterTheEndDoesNotSkipTheAnimations() {
        val m = play(VersusMatch(VersusRules.BATTLE, AiLevel.LEVEL_10, seed = 4, cpuProfile = AiProfile.EXPERT), 600.0)
        // A play tap landing as the match is decided changes nothing.
        m.skipToResult()
        assertFalse(m.showResult)
        assertTrue(m.player.isGameOverAnimating || m.cpu.isGameOverAnimating)
        // The result waits until both animations have played out and the boards have been seen.
        var t = 0.0
        while (!m.showResult && t < 10.0) {
            m.tick(1 / 60.0); t += 1 / 60.0
            if (m.showResult) {
                assertFalse(m.player.isGameOverAnimating)
                assertFalse(m.cpu.isGameOverAnimating)
            }
        }
        assertTrue(m.showResult)
        assertTrue(t >= VersusMatch.RESULT_DELAY)
    }

    @Test fun aLaterTapStillSkipsTheEnding() {
        val m = play(VersusMatch(VersusRules.BATTLE, AiLevel.LEVEL_10, seed = 4, cpuProfile = AiProfile.EXPERT), 600.0)
        repeat((VersusMatch.SKIP_LOCKOUT * 60).toInt() + 2) { m.tick(1 / 60.0) }
        assertTrue(m.canSkipEnding)
        m.skipToResult()
        assertTrue(m.showResult)
    }

    @Test fun scoreAttackEndsBothBoards() {
        val m = VersusMatch(
            VersusRules.SCORE_ATTACK, AiLevel.LEVEL_10, seed = 3, cpuProfile = AiProfile.SKILLED,
            autoPlayer = AiPlayer(AiProfile.SKILLED, true, Random(8)),
        )
        play(m, 200.0)
        assertEquals(GameState.OVER, m.player.state)
        assertEquals(GameState.OVER, m.cpu.state)
        when (m.result) {
            VersusResult.WIN -> assertTrue(m.player.won && !m.cpu.won)
            VersusResult.LOSS -> assertTrue(m.cpu.won && !m.player.won)
            else -> assertTrue(!m.cpu.won && !m.player.won)
        }
    }

    @Test fun hypeChangesOnlyThePlayersPieces() {
        val m = VersusMatch(VersusRules.BATTLE, AiLevel.LEVEL_10, seed = 11, cpuProfile = AiProfile.CASUAL, hype = AiLevel.LEVEL_20)
        assertEquals(m.player.current!!.type, m.cpu.current!!.type)
    }

    @Test fun masterBeatsRookieInABattle() {
        var masterWins = 0
        for (seed in 1L..3L) {
            val m = VersusMatch(
                VersusRules.BATTLE, AiLevel.LEVEL_10, seed = seed, cpuProfile = AiProfile.MASTER,
                autoPlayer = AiPlayer(AiProfile.ROOKIE, false, Random(seed)),
            )
            play(m, 900.0)
            if (m.result == VersusResult.LOSS) masterWins++
        }
        assertEquals(3, masterWins)
    }

    @Test fun levelTenBeatsLevelOneInABattle() {
        var wins = 0
        for (seed in 1L..3L) {
            val m = VersusMatch(
                VersusRules.BATTLE, AiLevel.LEVEL_10, seed = seed,
                autoPlayer = AiPlayer(AiLevel.LEVEL_1, false, Random(seed)),
            )
            play(m, 1200.0)
            if (m.result == VersusResult.LOSS) wins++
        }
        assertTrue("level 10 won $wins of 3", wins >= 2)
    }

    @Test fun levelTwentyBeatsLevelTenInABattle() {
        var wins = 0
        for (seed in 1L..3L) {
            val m = VersusMatch(
                VersusRules.BATTLE, AiLevel.LEVEL_20, seed = seed,
                autoPlayer = AiPlayer(AiLevel.LEVEL_10, false, Random(seed)),
            )
            play(m, 900.0)
            if (m.result == VersusResult.LOSS) wins++
        }
        assertTrue("level 20 won $wins of 3", wins >= 2)
    }
}
