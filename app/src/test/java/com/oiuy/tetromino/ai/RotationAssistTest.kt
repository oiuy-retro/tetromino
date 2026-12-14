package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class RotationAssistTest {
    private val sure = AiProfile.MASTER

    private fun Game.clearAll() { for (y in 0 until Game.HEIGHT) for (x in 0 until Game.WIDTH) board[y][x] = null }

    /** Four full rows except the right-hand column: only an upright I clears them all. */
    private fun Game.wellOnTheRight() {
        clearAll()
        for (y in 0..3) for (x in 0..8) board[y][x] = PieceType.Z
    }

    private fun assisted(profile: AiProfile = sure, calls: IntArray? = null): Game {
        val assist = RotationAssist(profile, random = Random(3))
        return Game(1, Random(1), spawnRotation = { g -> calls?.let { it[0]++ }; assist.rotationFor(g) })
    }

    @Test fun anIPieceComesInUprightForAWell() {
        val g = assisted()
        g.debugDespawn()
        g.wellOnTheRight()
        g.debugSpawn(PieceType.I)
        assertEquals(Rotation.RIGHT, g.current!!.rotation)
    }

    @Test fun withoutTheAssistPiecesKeepTheirSpawnOrientation() {
        val g = Game(1, Random(1))
        g.debugDespawn()
        g.wellOnTheRight()
        g.debugSpawn(PieceType.I)
        assertEquals(Rotation.SPAWN, g.current!!.rotation)
    }

    @Test fun theAssistOnlyTurnsThePieceAndStillDropsItOneRow() {
        val g = assisted()
        g.debugDespawn()
        g.wellOnTheRight()
        g.debugSpawn(PieceType.I)
        val cur = g.current!!
        // Same column as a normal spawn, one row below the spawn row, as the guideline drop does.
        assertEquals(3, cur.x)
        assertEquals(Game.SPAWN_TOP - 1, cur.y)
    }

    @Test fun aRotateTheyPressedBeforeTheSpawnWins() {
        val calls = IntArray(1)
        val g = assisted(calls = calls)
        g.debugDespawn()
        g.wellOnTheRight()
        val before = calls[0]
        g.rotateCcw() // buffered for the spawn
        g.debugSpawn(PieceType.I)
        assertEquals("the assist was not asked", before, calls[0])
        assertEquals(Rotation.LEFT, g.current!!.rotation)
    }

    @Test fun theyCanStillTurnTheAssistedPiece() {
        val g = assisted()
        g.debugDespawn()
        g.wellOnTheRight()
        g.debugSpawn(PieceType.I)
        assertTrue(g.rotateCw())
        assertEquals(Rotation.TWO, g.current!!.rotation)
    }

    @Test fun holdAsksAgainForTheSwappedInPiece() {
        val calls = IntArray(1)
        val g = assisted(calls = calls)
        val before = calls[0]
        assertTrue(g.hold())
        assertEquals(before + 1, calls[0])
    }

    @Test fun oPiecesAreLeftAlone() {
        val g = Game(1, Random(1))
        g.debugDespawn()
        g.clearAll()
        g.debugSpawn(PieceType.O)
        assertNull(RotationAssist(sure).rotationFor(g))
    }

    @Test fun halfTurnPiecesOnlyComeFlatOrUpright() {
        for (t in listOf(PieceType.I, PieceType.S, PieceType.Z)) {
            assertEquals(Rotation.SPAWN, RotationAssist.simplest(t, Rotation.TWO))
            assertEquals(Rotation.RIGHT, RotationAssist.simplest(t, Rotation.LEFT))
        }
        assertEquals(Rotation.LEFT, RotationAssist.simplest(PieceType.T, Rotation.LEFT))
    }

    @Test fun everyLevelGivesAnOrientationForEveryPiece() {
        for (level in AiLevel.entries) {
            val g = Game(1, Random(5))
            val assist = RotationAssist(level, random = Random(9))
            for (t in PieceType.PLAYABLE) {
                g.debugDespawn()
                g.debugSpawn(t)
                val r = assist.rotationFor(g)
                if (t == PieceType.O) assertNull(r) else assertNotNull("$level $t", r)
            }
        }
    }
}
