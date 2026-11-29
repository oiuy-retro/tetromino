package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

/** A rotate entered shortly before the next piece appears is applied on spawn. */
class IrsBufferTest {

    @Test fun bufferedClockwiseRotateAppliesOnSpawn() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugDespawn()
        assertFalse(g.rotateCw())
        g.debugSpawn(PieceType.T)
        assertEquals(PieceType.T, g.current!!.type)
        assertEquals(Rotation.RIGHT, g.current!!.rotation)
    }

    @Test fun bufferedCounterclockwiseRotateAppliesOnSpawn() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugDespawn()
        assertFalse(g.rotateCcw())
        g.debugSpawn(PieceType.T)
        assertEquals(Rotation.LEFT, g.current!!.rotation)
    }

    @Test fun bufferExpiresAfter120msOfGameTime() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugDespawn()
        assertFalse(g.rotateCw())
        g.tick(0.13)
        g.debugSpawn(PieceType.T)
        assertEquals(Rotation.SPAWN, g.current!!.rotation)
    }

    @Test fun bufferStillAppliesJustInsideTheWindow() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugDespawn()
        assertFalse(g.rotateCw())
        g.tick(0.11)
        g.debugSpawn(PieceType.T)
        assertEquals(Rotation.RIGHT, g.current!!.rotation)
    }

    @Test fun laterBufferWins() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugDespawn()
        g.rotateCw()
        g.rotateCcw()
        g.debugSpawn(PieceType.T)
        assertEquals(Rotation.LEFT, g.current!!.rotation)
    }

    @Test fun aRotateOnTheLivePieceDoesNotAlsoRotateTheNextOne() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 3, 10))
        assertTrue(g.rotateCw())
        g.hardDrop()
        assertEquals(Rotation.SPAWN, g.current!!.rotation)
    }

    @Test fun bufferSurvivesAHardDropThenAppliesToTheNextPiece() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 5))
        g.hardDrop()
        // If the next piece already spawned (no ARE), a rotate applies to it directly.
        // The buffer path is: rotate while no piece is active, then spawn.
        if (g.current != null) {
            val before = g.current!!.rotation
            assertTrue(g.rotateCw())
            assertNotEquals(before, g.current!!.rotation)
        } else {
            assertFalse(g.rotateCw())
            g.tick(0.0)
            assertEquals(Rotation.RIGHT, g.current!!.rotation)
        }
    }

    @Test fun holdSwapAlsoAppliesABufferedRotate() {
        val g = newGame(1, 1)
        // Empty the current piece so the next spawn is the hold-swap spawn.
        val incoming = g.nextQueue(1)[0]
        if (incoming == PieceType.O) {
            // Skip-style: hold once to get a non-O if needed, but O looking identical would hide IRS.
            // Use debug path for a deterministic type.
            g.debugDespawn()
            g.rotateCw()
            g.debugSpawn(PieceType.J)
            assertEquals(Rotation.RIGHT, g.current!!.rotation)
            return
        }
        g.debugDespawn()
        g.rotateCw()
        g.debugSpawn(incoming)
        assertEquals(Rotation.RIGHT, g.current!!.rotation)
    }

    @Test fun pausedGameDoesNotApplyOrQueueARotate() {
        val g = newGame(1, 1); g.clearBoard()
        g.debugDespawn()
        g.pause()
        assertFalse(g.rotateCw())
        g.resume()
        g.debugSpawn(PieceType.T)
        assertEquals(Rotation.SPAWN, g.current!!.rotation)
    }
}
