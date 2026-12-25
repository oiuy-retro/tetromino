package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.Attack
import com.oiuy.tetromino.game.Game
import com.oiuy.tetromino.game.PieceType
import com.oiuy.tetromino.game.TSpin
import com.oiuy.tetromino.versus.VersusMatch
import com.oiuy.tetromino.versus.VersusRules
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class AiAwarenessTest {
    private val sharp = AiLevel.LEVEL_20.profile
    private val blind = sharp.copy(awareness = 0.0)

    private fun side(
        stack: Int = 4, incoming: Int = 0, charge: Double = 0.0, surging: Boolean = false,
        score: Long = 0, alive: Boolean = true,
    ) = SideView(stack, incoming, 0, charge, surging, 0, score, alive)

    /** A stack [height] rows high, each row with one gap, ragged on top, and [garbage] rows waiting. */
    private fun highStack(seed: Int, garbage: Int): Game {
        val r = Random(seed)
        val g = Game(1, Random(seed.toLong()), garbageEnabled = true, garbageRandom = Random(seed.toLong()))
        val height = 9 + r.nextInt(4)
        for (y in 0 until height) {
            val gap = r.nextInt(AiBoard.W)
            for (x in 0 until AiBoard.W) if (x != gap) g.board[y][x] = PieceType.Z
        }
        for (x in 0 until AiBoard.W) for (y in height until height + r.nextInt(3)) g.board[y][x] = PieceType.S
        g.receiveGarbage(garbage)
        g.debugDespawn()
        g.debugSpawn(PLAYABLE[r.nextInt(PLAYABLE.size)])
        return g
    }

    private fun battle(g: Game, opponent: SideView = side()) =
        Situation(MatchMode.BATTLE, SideView.of(g), opponent)

    /** Locking [p] clears nothing, and the waiting garbage then rises into where pieces appear. */
    private fun losesToGarbage(g: Game, p: Placement): Boolean {
        val out = AiSim.lock(AiBoard.of(g), p)
        if (out.lockOut) return true
        val rise = minOf(g.incomingGarbage, Attack.MAX_RISE_PER_LOCK)
        return out.lines == 0 && AiBrain.riseBlocksSpawn(out.board, rise)
    }

    @Test fun withNoAwarenessTheMatchChangesNothing() {
        assertEquals(Tactics.NEUTRAL, Tactician(0.0).tactics(battle(highStack(1, 8), side(stack = 17))))
        for (seed in 0 until 30) {
            val g = highStack(seed, 6)
            val alone = AiBrain(blind, scoreAttack = false, Random(seed)).plan(g)
            val inMatch = AiBrain(blind, scoreAttack = false, Random(seed)).plan(g, battle(g, side(stack = 16)))
            assertEquals("seed $seed", alone, inMatch)
        }
    }

    @Test fun awarenessGrowsWithTheLevel() {
        assertEquals(0.05, AiLevel.LEVEL_1.profile.awareness, 1e-9)
        assertEquals(1.0, AiLevel.LEVEL_20.profile.awareness, 1e-9)
        for ((a, b) in AiLevel.entries.zipWithNext()) assertTrue(b.profile.awareness > a.profile.awareness)
    }

    @Test fun riseBlocksSpawnLooksWhereTheRowsEndUp() {
        val rows = IntArray(AiBoard.H)
        rows[12] = 1 shl 4
        val b = AiBoard(rows)
        assertTrue("8 rows lift row 12 into the spawn rows", AiBrain.riseBlocksSpawn(b, 8))
        assertFalse("6 rows leave it below them", AiBrain.riseBlocksSpawn(b, 6))
        rows[12] = 1 shl 0
        assertFalse("column 0 is clear of where pieces appear", AiBrain.riseBlocksSpawn(AiBoard(rows), 8))
    }

    @Test fun anAwareCpuSeesRisingGarbageComing() {
        var avoidable = 0
        var blindLosses = 0
        var sharpLosses = 0
        for (seed in 0 until 300) {
            val g = highStack(seed, 8)
            val options = PlacementSearch(AiBoard.of(g)).search(g.current!!, true)
            // Only boards where the piece in play has a way out, and not every spot is one.
            if (options.all { losesToGarbage(g, it) } || options.none { losesToGarbage(g, it) }) continue
            avoidable++
            val s = battle(g)
            if (losesToGarbage(g, AiBrain(blind, scoreAttack = false, Random(seed)).plan(g, s)!!.target)) blindLosses++
            if (losesToGarbage(g, AiBrain(sharp, scoreAttack = false, Random(seed)).plan(g, s)!!.target)) sharpLosses++
        }
        println("high stacks with 8 garbage rows waiting and a way out: unaware CPU lets the garbage push it out in $blindLosses of $avoidable, aware in $sharpLosses")
        assertTrue("enough boards to judge ($avoidable)", avoidable >= 30)
        assertTrue("the unaware CPU walks into some ($blindLosses)", blindLosses >= 5)
        assertEquals("the aware CPU always takes the way out", 0, sharpLosses)
    }

    @Test fun aClearThatCanFinishTheOpponentIsWorthMore() {
        val rows = IntArray(AiBoard.H)
        for (y in 0 until 4) rows[y] = AiBoard.FULL xor 1
        rows[4] = 1 shl 5 // so the clear is not a perfect clear
        val tetris = AiSim.lock(AiBoard(rows), Placement(PieceType.I, 1, -2, 3, false, TSpin.NONE))
        assertEquals(4, tetris.lines)
        val eval = AiEvaluator(1.0, scoreAttack = false)
        val chain = ChainState()
        val plain = eval.clear(tetris, chain, 4, 0).first
        eval.tactics = Tactics(killRoom = 4, killBonus = 40.0)
        assertEquals("4 rows sent finish an opponent 4 rows from the top", plain + 40.0, eval.clear(tetris, chain, 4, 0).first, 1e-9)
        eval.tactics = Tactics(killRoom = 5, killBonus = 40.0)
        assertEquals("5 rows from the top it survives", plain, eval.clear(tetris, chain, 4, 0).first, 1e-9)
        eval.tactics = Tactics.NEUTRAL
        val waiting = eval.clear(tetris, chain, 4, 2).first
        eval.tactics = Tactics(killRoom = 4, killBonus = 40.0)
        assertEquals("with 2 rows waiting, only 2 get through", waiting, eval.clear(tetris, chain, 4, 2).first, 1e-9)
    }

    @Test fun opponentNearTheTopMakesGarbageWorthMore() {
        val t = Tactician(1.0).tactics(Situation(MatchMode.BATTLE, side(), side(stack = 15, incoming = 1)))
        assertTrue(t.attackWeight > 1.0)
        assertEquals(4, t.killRoom)
        val calm = Tactician(1.0).tactics(Situation(MatchMode.BATTLE, side(), side(stack = 5)))
        assertEquals(1.0, calm.attackWeight, 1e-9)
        val surging = Tactician(1.0).tactics(Situation(MatchMode.BATTLE, side(), side(stack = 15, surging = true)))
        assertEquals("garbage only waits while it surges", 1.0, surging.attackWeight, 1e-9)
        assertNull(surging.killRoom)
    }

    @Test fun scoreAttackPlaysSaferWithALeadAndBolderWhenBehindLate() {
        val ahead = Tactician(1.0).tactics(Situation(MatchMode.SCORE_ATTACK, side(score = 30_000), side(score = 20_000), 90.0))
        assertTrue(ahead.safety > 1.0)
        val behindEarly = Tactician(1.0).tactics(Situation(MatchMode.SCORE_ATTACK, side(score = 20_000), side(score = 30_000), 90.0))
        assertEquals(1.0, behindEarly.safety, 1e-9)
        assertEquals(0.0, behindEarly.ambitionBoost, 1e-9)
        val behindLate = Tactician(1.0).tactics(Situation(MatchMode.SCORE_ATTACK, side(score = 20_000), side(score = 30_000), 40.0))
        assertTrue(behindLate.ambitionBoost > 0.0)
    }

    @Test fun scoreAttackSurgesOnlyWhenTheyCanFinishBeforeTheClock() {
        val t = Tactics.NEUTRAL
        fun worth(charge: Double, time: Double) =
            SurgeAction.worth(Situation(MatchMode.SCORE_ATTACK, side(charge = charge), side(), time), t)
        assertEquals("full meter with time to spare", 1.0, worth(1.0, 90.0), 1e-9)
        assertEquals("a full surge would still run at the whistle, its lines unscored", 0.0, worth(1.0, 20.0), 1e-9)
        assertEquals("half a meter early on: wait for more", 0.0, worth(0.5, 90.0), 1e-9)
        assertEquals("half a meter near the end: use it while it can still score", 0.5, worth(0.5, 25.0), 1e-9)
        assertEquals("too late even for half", 0.0, worth(0.5, 12.0), 1e-9)
    }

    @Test fun battleSurgesForDefenceAndHoldsBackForTheKill() {
        val t = Tactics.NEUTRAL
        fun worth(self: SideView, opp: SideView) = SurgeAction.worth(Situation(MatchMode.BATTLE, self, opp), t)
        assertEquals("full meter, nothing going on", 1.0, worth(side(charge = 1.0), side()), 1e-9)
        assertEquals("opponent 4 rows from the top: keep sending", 0.0, worth(side(charge = 1.0), side(stack = 14, incoming = 2)), 1e-9)
        assertEquals("6 rows waiting: surge to hold them off", 1.0, worth(side(charge = 0.5, incoming = 6), side()), 1e-9)
        assertEquals("less garbage: no need yet", 0.0, worth(side(charge = 0.5, incoming = 4), side()), 1e-9)
    }

    @Test fun cpuMatchesNeverStartAScoreAttackSurgeTooLateToScore() {
        var surges = 0
        for (seed in 1L..4L) {
            val m = VersusMatch(
                VersusRules.SCORE_ATTACK, AiLevel.LEVEL_20, seed = seed, surge = true,
                autoPlayer = AiPlayer(AiLevel.LEVEL_20.profile, true, Random(seed)),
            )
            var was = false
            while (m.result == null) {
                m.tick(1 / 60.0)
                m.player.events.drain { }
                m.cpu.events.drain { }
                val g = m.cpu
                val now = g.isSurging
                if (now && !was) {
                    surges++
                    val panic = SideView.of(g).let { it.stackHeight + it.incoming >= AiBrain.PANIC_HEIGHT }
                    if (!panic) assertTrue(
                        "seed $seed: surge of ${g.surgeTimeLeft}s with ${m.timeLeft}s left",
                        m.timeLeft >= g.surgeTimeLeft + SurgeAction.END_MARGIN - 0.5,
                    )
                }
                was = now
            }
        }
        assertTrue("the CPU surged at all ($surges)", surges > 0)
    }

    private companion object {
        val PLAYABLE = listOf(PieceType.I, PieceType.O, PieceType.T, PieceType.S, PieceType.Z, PieceType.J, PieceType.L)
    }
}
