package com.oiuy.tetromino.game

import org.junit.Assert.*
import org.junit.Test

class GameOverTest {

    private fun emptyBoard(): Array<Array<PieceType?>> =
        Array(Game.HEIGHT) { arrayOfNulls<PieceType>(Game.WIDTH) }

    private fun board(vararg cells: Triple<Int, Int, PieceType>): Array<Array<PieceType?>> {
        val b = emptyBoard()
        for ((x, y, type) in cells) b[y][x] = type
        return b
    }

    private fun cell(x: Int, y: Int, type: PieceType) = Triple(x, y, type)

    private fun section(id: Int, type: PieceType, vararg xy: Pair<Int, Int>) =
        GameOverSection(id, type, xy.map { Cell(it.first, it.second) })

    private fun idsInOrder(effect: GameOverEffect) =
        effect.drops.filter { it.kind == GameOverDropKind.FALL }.map { it.section.id }

    // ---------------------------------------------------------------- grouping

    @Test fun emptyBoardHasNoSections() {
        assertTrue(GameOverCollapse.sections(emptyBoard()).isEmpty())
    }

    @Test fun aSingleCellIsOneSection() {
        val s = GameOverCollapse.sections(board(cell(3, 0, PieceType.T)))
        assertEquals(1, s.size)
        assertEquals(PieceType.T, s[0].type)
        assertEquals(listOf(Cell(3, 0)), s[0].cells)
        assertEquals(3, s[0].leftmost)
        assertEquals(0, s[0].bottom)
        assertEquals(0, s[0].top)
    }

    @Test fun fourConnectedSameColourIsOneSection() {
        // A T shape of T blocks.
        val s = GameOverCollapse.sections(
            board(
                cell(4, 1, PieceType.T),
                cell(3, 0, PieceType.T),
                cell(4, 0, PieceType.T),
                cell(5, 0, PieceType.T),
            ),
        )
        assertEquals(1, s.size)
        assertEquals(4, s[0].cells.size)
        assertEquals(3, s[0].leftmost)
        assertEquals(0, s[0].bottom)
        assertEquals(1, s[0].top)
    }

    @Test fun diagonallyTouchingSameColourAreSeparateSections() {
        val s = GameOverCollapse.sections(
            board(
                cell(0, 1, PieceType.Z),
                cell(1, 0, PieceType.Z),
            ),
        )
        assertEquals(2, s.size)
        assertTrue(s.all { it.cells.size == 1 })
    }

    @Test fun adjacentDifferentColoursAreSeparateSections() {
        val s = GameOverCollapse.sections(
            board(
                cell(0, 0, PieceType.I),
                cell(1, 0, PieceType.O),
            ),
        )
        assertEquals(2, s.size)
        assertEquals(setOf(PieceType.I, PieceType.O), s.map { it.type }.toSet())
    }

    @Test fun touchingPiecesOfTheSameTypeMerge() {
        // Two O-like 2x2 squares sharing an edge become one region because the
        // board only stores colour, not a locked-piece id.
        val s = GameOverCollapse.sections(
            board(
                cell(0, 0, PieceType.O), cell(1, 0, PieceType.O),
                cell(0, 1, PieceType.O), cell(1, 1, PieceType.O),
                cell(2, 0, PieceType.O), cell(3, 0, PieceType.O),
                cell(2, 1, PieceType.O), cell(3, 1, PieceType.O),
            ),
        )
        assertEquals(1, s.size)
        assertEquals(8, s[0].cells.size)
    }

    @Test fun hiddenBufferRowsAreIncluded() {
        val s = GameOverCollapse.sections(board(cell(4, 25, PieceType.I)))
        assertEquals(1, s.size)
        assertEquals(Cell(4, 25), s[0].cells.single())
    }

    @Test fun extraCellsStampOnTopOfTheBoard() {
        val b = board(cell(3, 21, PieceType.Z))
        val s = GameOverCollapse.sections(b, extra = listOf(Cell(3, 21) to PieceType.O, Cell(4, 21) to PieceType.O))
        assertEquals(1, s.size)
        assertEquals(PieceType.O, s[0].type)
        assertEquals(setOf(Cell(3, 21), Cell(4, 21)), s[0].cells.toSet())
    }

    // ---------------------------------------------------------------- order and blocking

    @Test fun sideBySideSectionsFallLeftToRight() {
        val left = section(0, PieceType.J, 0 to 0, 1 to 0)
        val right = section(1, PieceType.L, 8 to 0, 9 to 0)
        val effect = GameOverCollapse.plan(listOf(right, left)) // insertion order should not matter
        assertEquals(listOf(0, 1), idsInOrder(effect))
        assertEquals(GameOverTiming.FLOOR_DELAY, effect.drops[0].startTime, 1e-9)
        assertEquals(GameOverTiming.FLOOR_DELAY + effect.stagger, effect.drops[1].startTime, 1e-9)
        assertEquals(GameOverTiming.TARGET_STAGGER, effect.stagger, 1e-9)
        assertNull(effect.failsafeAt)
    }

    @Test fun sameLeftmostColumnFallsBottomFirst() {
        // Two I columns stacked in the same column, not touching (gap), so two sections.
        val upper = section(0, PieceType.I, 2 to 4, 2 to 5)
        val lower = section(1, PieceType.I, 2 to 0, 2 to 1)
        val effect = GameOverCollapse.plan(listOf(upper, lower))
        // Lower must go first: it shares the column and blocks the upper, and is also bottom-first.
        assertEquals(listOf(1, 0), idsInOrder(effect))
        assertTrue(GameOverCollapse.canFall(lower, listOf(upper, lower)))
        assertFalse(GameOverCollapse.canFall(upper, listOf(upper, lower)))
        assertTrue(GameOverCollapse.canFall(upper, listOf(upper)))
    }

    @Test fun blockedLeftSectionYieldsToTheLeftmostThatCanFall() {
        // A is further left but sits on C; B is to the right and clear.
        val a = section(0, PieceType.T, 0 to 2, 1 to 2)
        val c = section(1, PieceType.S, 0 to 0, 1 to 0)
        val b = section(2, PieceType.J, 8 to 0, 9 to 0)
        assertFalse(GameOverCollapse.canFall(a, listOf(a, b, c)))
        assertTrue(GameOverCollapse.canFall(c, listOf(a, b, c)))
        assertTrue(GameOverCollapse.canFall(b, listOf(a, b, c)))
        val next = GameOverCollapse.nextToFall(listOf(a, b, c))
        assertEquals(1, next!!.id) // C, not B, because C is further left among those that can fall
        val effect = GameOverCollapse.plan(listOf(a, b, c))
        assertEquals(listOf(1, 0, 2), idsInOrder(effect))
    }

    @Test fun aSectionIsBlockedByAnythingOnItsPathToTheFloor() {
        // B sits two rows below A in the same column, with a gap.
        val a = section(0, PieceType.Z, 3 to 3)
        val b = section(1, PieceType.S, 3 to 0)
        assertFalse("path through a gap is still blocked", GameOverCollapse.canFall(a, listOf(a, b)))
        assertTrue(GameOverCollapse.canFall(b, listOf(a, b)))
    }

    @Test fun cellsOfTheSameSectionDoNotBlockIt() {
        val tall = section(0, PieceType.I, 4 to 0, 4 to 1, 4 to 2, 4 to 3)
        assertTrue(GameOverCollapse.canFall(tall, listOf(tall)))
    }

    // ---------------------------------------------------------------- failsafe

    @Test fun mutuallyBlockingSectionsTriggerTheFailsafe() {
        // Two synthetic sections that sit on each other in a cycle. This cannot
        // happen for 4-connected groups on a real board (blocking is downward),
        // but is the guard for interlocking regions.
        val a = section(0, PieceType.T, 0 to 3, 1 to 1)
        val b = section(1, PieceType.J, 1 to 2, 0 to 0)
        assertFalse(GameOverCollapse.canFall(a, listOf(a, b)))
        assertFalse(GameOverCollapse.canFall(b, listOf(a, b)))
        assertNull(GameOverCollapse.nextToFall(listOf(a, b)))

        val steps = GameOverCollapse.dropSequence(listOf(a, b))
        assertEquals(1, steps.size)
        assertTrue(steps[0].failsafe)
        assertEquals(setOf(0, 1), steps[0].sections.map { it.id }.toSet())

        val effect = GameOverCollapse.plan(listOf(a, b))
        assertNotNull(effect.failsafeAt)
        assertEquals(GameOverTiming.FLOOR_DELAY + GameOverTiming.FAILSAFE_TIMEOUT, effect.failsafeAt!!, 1e-9)
        assertEquals(2, effect.drops.size)
        assertTrue(effect.drops.all { it.kind == GameOverDropKind.FAILSAFE })
        assertTrue(effect.drops.all { it.startTime == effect.failsafeAt })
        assertTrue(effect.duration >= effect.failsafeAt!! + GameOverTiming.fallTime(3) - 1e-9)
    }

    @Test fun failsafeCanFollowNormalDrops() {
        val ground = section(0, PieceType.O, 5 to 0)
        val a = section(1, PieceType.T, 0 to 3, 1 to 1)
        val b = section(2, PieceType.J, 1 to 2, 0 to 0)
        val steps = GameOverCollapse.dropSequence(listOf(ground, a, b))
        assertFalse(steps[0].failsafe)
        assertEquals(0, steps[0].sections.single().id)
        assertTrue(steps[1].failsafe)
        assertEquals(setOf(1, 2), steps[1].sections.map { it.id }.toSet())

        val effect = GameOverCollapse.plan(listOf(ground, a, b))
        assertEquals(GameOverDropKind.FALL, effect.drops[0].kind)
        assertEquals(0, effect.drops[0].section.id)
        assertTrue(effect.drops.drop(1).all { it.kind == GameOverDropKind.FAILSAFE })
        val expected = GameOverTiming.FLOOR_DELAY + effect.stagger + GameOverTiming.FAILSAFE_TIMEOUT
        assertEquals(expected, effect.failsafeAt!!, 1e-9)
    }

    // ---------------------------------------------------------------- timing and motion

    @Test fun staggerStaysInThePreferredRangeForATypicalStack() {
        val sections = (0 until 8).map { i -> section(i, PieceType.L, i to 0) }
        val effect = GameOverCollapse.plan(sections)
        assertEquals(GameOverTiming.TARGET_STAGGER, effect.stagger, 1e-9)
        assertTrue(effect.stagger in 0.06..0.12)
        assertTrue("typical stack: ${effect.duration}", effect.duration <= GameOverTiming.MAX_TOTAL + 1e-9)
    }

    @Test fun manySectionsShortenTheStaggerToFitTheCap() {
        val sections = (0 until 80).map { i ->
            section(i, PieceType.Z, (i % Game.WIDTH) to (i / Game.WIDTH))
        }
        val effect = GameOverCollapse.plan(sections)
        assertTrue("stagger shortened: ${effect.stagger}", effect.stagger < GameOverTiming.TARGET_STAGGER)
        assertTrue("duration ${effect.duration}", effect.duration <= GameOverTiming.MAX_TOTAL + 1e-9)
        assertEquals(80, effect.drops.size)
        // Starts are evenly spaced after the floor delay.
        for (i in 1 until effect.drops.size) {
            assertEquals(effect.stagger, effect.drops[i].startTime - effect.drops[i - 1].startTime, 1e-9)
        }
    }

    @Test fun fallUsesGravityLikeAcceleration() {
        val s = section(0, PieceType.O, 4 to 10)
        val effect = GameOverCollapse.plan(listOf(s))
        val drop = effect.drops.single()
        effect.elapsed = drop.startTime
        assertEquals(0.0, effect.dropDistance(drop), 1e-9)
        assertEquals(10.0, effect.visualY(Cell(4, 10), drop), 1e-9)

        effect.elapsed = drop.startTime + 0.20
        val d = effect.dropDistance(drop)
        assertEquals(0.5 * GameOverTiming.ACCEL * 0.20 * 0.20, d, 1e-9)
        assertEquals(10.0 - d, effect.visualY(Cell(4, 10), drop), 1e-9)

        val later = drop.startTime + 0.40
        effect.elapsed = later
        assertTrue("distance grows faster than linear", effect.dropDistance(drop) > 2 * d)
        val offScreenAt = drop.startTime + GameOverTiming.fallTime(10)
        effect.elapsed = offScreenAt
        assertEquals(GameOverTiming.OFFSCREEN_Y, effect.visualY(Cell(4, 10), drop), 1e-6)
    }

    @Test fun overlayFadesInAtTheEndAndSkipFinishesIt() {
        val effect = GameOverCollapse.plan(listOf(section(0, PieceType.I, 0 to 0)))
        effect.elapsed = 0.0
        assertEquals(0f, effect.overlayAlpha(), 1e-5f)
        assertFalse(effect.finished)
        val fadeStart = (effect.duration - GameOverTiming.OVERLAY_FADE).coerceAtLeast(0.0)
        effect.elapsed = fadeStart
        assertEquals(0f, effect.overlayAlpha(), 1e-5f)
        effect.elapsed = fadeStart + GameOverTiming.OVERLAY_FADE / 2
        val mid = effect.overlayAlpha()
        assertTrue("mid fade $mid", mid in 0.4f..0.6f)
        effect.elapsed = effect.duration
        assertEquals(1f, effect.overlayAlpha(), 1e-5f)
        assertTrue(effect.finished)

        effect.elapsed = 0.0
        effect.skip()
        assertTrue(effect.finished)
        assertEquals(1f, effect.overlayAlpha(), 1e-5f)
        assertEquals(effect.duration, effect.elapsed, 0.0)
    }

    // ---------------------------------------------------------------- game integration

    @Test fun blockOutStartsACollapseThatIncludesTheCurrentPiece() {
        val g = newGame(); g.clearBoard()
        for (x in 3..6) for (y in 18..21) g.board[y][x] = PieceType.Z
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 5))
        g.hardDrop()
        g.flushHardDropSlide()
        assertEquals(GameState.OVER, g.state)
        assertEquals("block out", g.gameOverReason)
        val effect = g.gameOverEffect
        assertNotNull(effect)
        assertTrue(g.isGameOverAnimating)
        val types = effect!!.sections.map { it.type }.toSet()
        assertTrue("the blocked spawn piece is in the snapshot", g.current!!.type in types)
        assertTrue(PieceType.Z in types)
        assertTrue(PieceType.O in types) // the piece that locked just before the failed spawn
        val score = g.score
        g.tick(0.20)
        assertEquals(0.20, effect.elapsed, 1e-9)
        assertEquals(score, g.score)
        assertEquals(GameState.OVER, g.state)
    }

    @Test fun lockOutStartsACollapseFromTheBoard() {
        val g = newGame(); g.clearBoard()
        for (y in 0 until 20) { g.board[y][0] = PieceType.J; g.board[y][1] = PieceType.J }
        g.debugSetCurrent(ActivePiece(PieceType.O, Rotation.SPAWN, 0, 25))
        g.hardDrop()
        assertEquals(GameState.OVER, g.state)
        assertEquals("lock out", g.gameOverReason)
        assertNotNull(g.gameOverEffect)
        assertTrue(g.gameOverEffect!!.sections.isNotEmpty())
    }

    @Test fun pausingDuringGameOverSkipsStraightToTheGameOverScreen() {
        val g = newGame(); g.clearBoard()
        g.board[0][0] = PieceType.T
        g.debugEndGame("block out")
        val effect = g.gameOverEffect!!
        g.tick(0.20)
        assertTrue(g.isGameOverAnimating)
        assertFalse(effect.finished)
        val score = g.score

        // Auto-pause on background uses pause(); it must not move the game to PAUSED
        // (the pause button is already hidden) and must reveal Restart/Menu at once.
        g.pause()
        assertEquals(GameState.OVER, g.state)
        assertTrue(effect.finished)
        assertFalse(g.isGameOverAnimating)
        assertEquals(1f, effect.overlayAlpha(), 1e-5f)
        assertEquals(score, g.score)

        g.resume()
        assertEquals("resume must not return a finished game to play", GameState.OVER, g.state)
        assertTrue(effect.finished)
        assertFalse(g.isGameOverAnimating)
        assertEquals(score, g.score)
    }

    @Test fun pausingWhenGameOverHasAlreadyFinishedIsANoOp() {
        val g = newGame(); g.clearBoard()
        g.board[0][4] = PieceType.L
        g.debugEndGame("lock out")
        g.skipGameOverAnimation()
        val effect = g.gameOverEffect!!
        val end = effect.elapsed
        val score = g.score
        val lines = g.lines
        g.pause()
        g.resume()
        assertEquals(GameState.OVER, g.state)
        assertEquals(end, effect.elapsed, 0.0)
        assertTrue(effect.finished)
        assertEquals(score, g.score)
        assertEquals(lines, g.lines)
    }

    @Test fun skipAndPauseDoNotChangeTheScore() {
        val g = newGame(); g.clearBoard()
        g.board[0][4] = PieceType.L
        g.debugEndGame("lock out")
        val score = g.score
        val lines = g.lines
        g.tick(0.3)
        g.pause()
        g.tick(0.3)
        g.resume()
        g.skipGameOverAnimation()
        assertEquals(score, g.score)
        assertEquals(lines, g.lines)
        assertEquals(GameState.OVER, g.state)
        assertTrue(g.gameOverEffect!!.finished)
    }

    @Test fun aRealBoardNeverNeedsTheFailsafe() {
        // Checkerboard of two colours: 200 one-cell sections, no interlocking.
        val b = emptyBoard()
        for (y in 0 until Game.VISIBLE_HEIGHT) for (x in 0 until Game.WIDTH) {
            b[y][x] = if ((x + y) % 2 == 0) PieceType.Z else PieceType.S
        }
        val effect = GameOverCollapse.create(b)
        assertEquals(Game.VISIBLE_HEIGHT * Game.WIDTH, effect.sections.size)
        assertNull(effect.failsafeAt)
        assertTrue(effect.drops.all { it.kind == GameOverDropKind.FALL })
        assertTrue("full visible board: ${effect.duration}", effect.duration <= GameOverTiming.MAX_TOTAL + 1e-9)
        assertTrue(effect.stagger < GameOverTiming.TARGET_STAGGER)
    }
}
