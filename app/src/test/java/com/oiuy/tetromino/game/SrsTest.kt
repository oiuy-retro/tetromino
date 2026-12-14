package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class SrsTest {
    private val R = Rotation.entries

    // Offset tables from tetris.wiki "How Guideline SRS Really Works".
    private val jlstzOffsets = listOf(
        listOf(0 to 0, 0 to 0, 0 to 0, 0 to 0, 0 to 0),
        listOf(0 to 0, 1 to 0, 1 to -1, 0 to 2, 1 to 2),
        listOf(0 to 0, 0 to 0, 0 to 0, 0 to 0, 0 to 0),
        listOf(0 to 0, -1 to 0, -1 to -1, 0 to 2, -1 to 2),
    )
    private val iOffsets = listOf(
        listOf(0 to 0, -1 to 0, 2 to 0, -1 to 0, 2 to 0),
        listOf(-1 to 0, 0 to 0, 0 to 0, 0 to 1, 0 to -2),
        listOf(-1 to 1, 1 to 1, -2 to 1, 1 to 0, -2 to 0),
        listOf(0 to 1, 0 to 1, 0 to 1, 0 to -1, 0 to 2),
    )

    /** Kicks relative to basic rotation = offset differences, re-based on the first test. */
    private fun derived(off: List<List<Pair<Int, Int>>>, from: Int, to: Int): List<Cell> {
        val raw = (0 until 5).map { i -> Cell(off[from][i].first - off[to][i].first, off[from][i].second - off[to][i].second) }
        return raw.map { Cell(it.x - raw[0].x, it.y - raw[0].y) }
    }

    @Test fun kickTablesMatchOffsetDerivation() {
        for (from in 0 until 4) for (to in listOf((from + 1) % 4, (from + 3) % 4)) {
            for (t in listOf(PieceType.J, PieceType.L, PieceType.S, PieceType.T, PieceType.Z))
                assertEquals("$t $from->$to", derived(jlstzOffsets, from, to), Srs.kicks(t, R[from], R[to]))
            assertEquals("I $from->$to", derived(iOffsets, from, to), Srs.kicks(PieceType.I, R[from], R[to]))
        }
    }

    @Test fun spotCheckPublishedValues() {
        assertEquals(Cell(-1, -2), Srs.kicks(PieceType.T, Rotation.SPAWN, Rotation.RIGHT)[4])
        assertEquals(Cell(1, -2), Srs.kicks(PieceType.J, Rotation.SPAWN, Rotation.LEFT)[4])
        assertEquals(Cell(-2, -1), Srs.kicks(PieceType.I, Rotation.SPAWN, Rotation.RIGHT)[3])
        assertEquals(Cell(2, -1), Srs.kicks(PieceType.I, Rotation.SPAWN, Rotation.LEFT)[4])
        assertEquals(listOf(Cell(0, 0)), Srs.kicks(PieceType.O, Rotation.SPAWN, Rotation.RIGHT))
    }

    @Test fun rotationStatesMatchSrsDiagram() {
        fun cells(t: PieceType, r: Rotation) = t.states[r.ordinal].toSet()
        assertEquals(setOf(2 to 0, 2 to 1, 2 to 2, 2 to 3), cells(PieceType.I, Rotation.RIGHT))
        assertEquals(setOf(0 to 2, 1 to 2, 2 to 2, 3 to 2), cells(PieceType.I, Rotation.TWO))
        assertEquals(setOf(1 to 0, 1 to 1, 1 to 2, 2 to 1), cells(PieceType.T, Rotation.RIGHT))
        assertEquals(setOf(1 to 0, 2 to 0, 1 to 1, 1 to 2), cells(PieceType.J, Rotation.RIGHT))
        assertEquals(setOf(1 to 0, 1 to 1, 1 to 2, 2 to 2), cells(PieceType.L, Rotation.RIGHT))
        assertEquals(setOf(1 to 0, 1 to 1, 2 to 1, 2 to 2), cells(PieceType.S, Rotation.RIGHT))
        assertEquals(setOf(2 to 0, 1 to 1, 2 to 1, 1 to 2), cells(PieceType.Z, Rotation.RIGHT))
        for (r in Rotation.entries) assertEquals(setOf(0 to 0, 1 to 0, 0 to 1, 1 to 1), cells(PieceType.O, r))
    }

    @Test fun spawnPositions() {
        for (t in PieceType.PLAYABLE) {
            val p = ActivePiece(t, Rotation.SPAWN, if (t == PieceType.O) 4 else 3, Game.SPAWN_TOP)
            val xs = p.cells().map { it.x }.toSet()
            when (t) {
                PieceType.I -> assertEquals(setOf(3, 4, 5, 6), xs)
                PieceType.O -> assertEquals(setOf(4, 5), xs)
                else -> assertEquals(setOf(3, 4, 5), xs)
            }
            assertTrue(p.cells().all { it.y in 20..21 })
        }
        // A freshly spawned piece immediately drops one row into view.
        val g = newGame()
        assertTrue(g.current!!.cells().any { it.y == 19 })
    }

    @Test fun wallKickOffLeftWall() {
        val g = newGame(); g.clearBoard()
        // T in state R with its empty box column hanging off the left wall.
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.RIGHT, -1, 10))
        assertTrue(g.rotateCw()) // R->2: basic rotation blocked by wall, test 2 (+1,0) succeeds
        assertEquals(ActivePiece(PieceType.T, Rotation.TWO, 0, 10), g.current)
    }

    @Test fun iWallKickAtRightWall() {
        val g = newGame(); g.clearBoard()
        // Vertical I (state R) flush with right wall: cells at x = 9.
        g.debugSetCurrent(ActivePiece(PieceType.I, Rotation.RIGHT, 7, 10))
        assertTrue(g.rotateCw()) // R->2 basic rotation would occupy x 7..10; tests (-1,0) works
        assertEquals(ActivePiece(PieceType.I, Rotation.TWO, 6, 10), g.current)
        assertEquals(setOf(6, 7, 8, 9), g.current!!.cells().map { it.x }.toSet())
    }

    @Test fun floorKickUsesUpwardTest() {
        val g = newGame(); g.clearBoard()
        // Flat I on the floor; 0->R basic rotation pokes below the floor, so test 5 (+1,+2) kicks it up.
        g.debugSetCurrent(ActivePiece(PieceType.I, Rotation.SPAWN, 3, 1))
        assertTrue(g.current!!.cells().all { it.y == 0 })
        assertTrue(g.rotateCw())
        assertEquals(ActivePiece(PieceType.I, Rotation.RIGHT, 4, 3), g.current)
    }

    @Test fun rotationFailsWhenAllTestsBlocked() {
        val g = newGame(); g.clearBoard()
        // Vertical I in a 1-wide well of height 6: cannot rotate anywhere.
        for (y in 0 until 8) for (x in 0 until 10) if (x != 4) g.set(x, y)
        g.debugSetCurrent(ActivePiece(PieceType.I, Rotation.RIGHT, 2, 3))
        val before = g.current
        assertFalse(g.rotateCw())
        assertFalse(g.rotateCcw())
        assertEquals(before, g.current)
    }

    @Test fun oDoesNotMoveOnRotate() {
        val g = newGame(); g.clearBoard()
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 4, 10))
        val cells = g.current!!.cells().toSet()
        assertTrue(g.rotateCw())
        assertEquals(cells, g.current!!.cells().toSet())
    }
}
