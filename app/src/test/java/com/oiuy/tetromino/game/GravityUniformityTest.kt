package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Every piece must fall at exactly the same cells-per-second rate at every level. */
class GravityUniformityTest {
    private fun bottom(g: Game) = g.current!!.cells().minOf { it.y }

    /** Lowest-cell row per tick for a piece placed by the real spawn path of a seeded game. */
    private fun timeline(type: PieceType, level: Int, dts: List<Double>): List<Int> {
        val g = gameStartingWith(type, level)
        val out = ArrayList<Int>()
        for (dt in dts) {
            g.tick(dt); out += bottom(g)
            if (g.isGrounded()) break // stop at the floor: what happens next (lock, next piece) is not gravity
        }
        return out
    }

    private fun gameStartingWith(type: PieceType, level: Int): Game {
        for (seed in 1..500) {
            val g = Game(startLevel = level, random = Random(seed))
            if (g.current!!.type == type) return g
        }
        error("no seed starts with $type")
    }

    private val steady = List(120) { 1.0 / 60.0 }
    private val jittery = Random(7).let { r -> List(200) { 0.002 + r.nextDouble() * 0.03 } }

    @Test fun spawnPlacesEveryPieceWithTheSameBottomRow() {
        val bottoms = PieceType.PLAYABLE.map { bottom(gameStartingWith(it, 1)) }
        assertEquals("all spawn bottoms: $bottoms", 1, bottoms.toSet().size)
    }

    @Test fun allPiecesFallIdenticallyAtEveryLevel() {
        for (level in 1..20) for (dts in listOf(steady, jittery)) {
            val reference = timeline(PieceType.O, level, dts)
            for (t in PieceType.PLAYABLE) {
                assertEquals("level $level piece $t", reference, timeline(t, level, dts))
            }
        }
    }

    @Test fun fallRateMatchesTheGravityCurveForEveryPiece() {
        for (level in listOf(1, 3, 6, 9, 11)) {
            val spr = Scoring.secondsPerRow(level)
            for (t in PieceType.PLAYABLE) {
                val g = gameStartingWith(t, level)
                val start = bottom(g)
                // Fall for at most 15 rows' worth of time, which never reaches the floor.
                val seconds = minOf(3.0, 15 * spr)
                val frames = Math.round(seconds * 600).toInt()
                repeat(frames) { g.tick(1.0 / 600.0) }
                val fell = start - bottom(g)
                val expected = frames / 600.0 / spr
                assertTrue("level $level $t fell $fell, expected ~$expected", kotlin.math.abs(fell - expected) <= 1.0)
            }
        }
    }

    @Test fun frameSizeDoesNotChangeTheRate() {
        // One big step, many tiny steps: the accumulator must keep the remainder.
        val level = 5
        val a = gameStartingWith(PieceType.I, level)
        val b = gameStartingWith(PieceType.I, level)
        a.tick(0.5)
        repeat(500) { b.tick(0.001) }
        assertEquals(bottom(a), bottom(b))
    }

    @Test fun rotatedPiecesFallAtTheSameRateToo() {
        for (level in listOf(2, 8)) {
            for (t in PieceType.PLAYABLE) {
                val rates = Rotation.entries.map { r ->
                    val g = newGame(1, level); g.clearBoard()
                    g.debugSetCurrent(ActivePiece(t, r, 3, 30))
                    val top = g.current!!.cells().maxOf { it.y }
                    repeat(180) { g.tick(1.0 / 60.0) }
                    top - g.current!!.cells().maxOf { it.y }
                }
                assertEquals("level $level $t rotations $rates", 1, rates.toSet().size)
            }
        }
    }
}
