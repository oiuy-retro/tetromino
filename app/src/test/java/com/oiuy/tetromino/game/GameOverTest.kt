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
        assertTrue(effect.drops.none { it.kind == GameOverDropKind.MERGED })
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

    // ---------------------------------------------------------------- stuck sections merge

    @Test fun mutuallyBlockingSectionsMergeAndFallTogether() {
        // Two sections that hold each other up: T has a cell above J in column 0,
        // J has a cell above T in column 1.
        val a = section(0, PieceType.T, 0 to 3, 1 to 1)
        val b = section(1, PieceType.J, 1 to 2, 0 to 0)
        assertFalse(GameOverCollapse.canFall(a, listOf(a, b)))
        assertFalse(GameOverCollapse.canFall(b, listOf(a, b)))
        assertNull(GameOverCollapse.nextToFall(listOf(a, b)))

        val steps = GameOverCollapse.dropSequence(listOf(a, b))
        assertEquals(1, steps.size)
        assertTrue(steps[0].merged)
        val merged = steps[0].sections.single()
        assertEquals(2, merged.mergedCount)
        assertEquals(4, merged.cells.size)
        // Each cell keeps its own colour.
        assertEquals(PieceType.T, merged.typeAt(Cell(0, 3)))
        assertEquals(PieceType.T, merged.typeAt(Cell(1, 1)))
        assertEquals(PieceType.J, merged.typeAt(Cell(1, 2)))
        assertEquals(PieceType.J, merged.typeAt(Cell(0, 0)))

        val effect = GameOverCollapse.plan(listOf(a, b))
        assertEquals(1, effect.drops.size)
        val drop = effect.drops.single()
        assertEquals(GameOverDropKind.MERGED, drop.kind)
        assertEquals(GameOverTiming.FLOOR_DELAY + GameOverTiming.MERGE_BEAT, drop.startTime, 1e-9)
        assertTrue(effect.duration >= drop.startTime + GameOverTiming.fallTime(3) - 1e-9)
    }

    @Test fun onlyTheStuckSectionsMergeAndTheRestStillFallOneByOne() {
        val ground = section(0, PieceType.O, 5 to 0)
        val a = section(1, PieceType.T, 0 to 3, 1 to 1)
        val b = section(2, PieceType.J, 1 to 2, 0 to 0)
        val right = section(3, PieceType.L, 8 to 0)
        val steps = GameOverCollapse.dropSequence(listOf(ground, a, b, right))
        // The free sections fall on their own first, then the stuck pair merges.
        assertEquals(listOf(0, 3), steps.take(2).map { it.sections.single().id })
        assertFalse(steps[0].merged)
        assertFalse(steps[1].merged)
        assertTrue(steps[2].merged)
        assertEquals(setOf(1, 2), steps[2].sections.single().cells.map {
            if (it in a.cells) 1 else 2
        }.toSet())
        assertEquals(3, steps.size)
    }

    @Test fun mergingRepeatsUntilSomethingCanFall() {
        // A ring of three: A rests on B, B rests on C, C rests on A, each in its own column.
        val a = section(0, PieceType.T, 0 to 5, 1 to 1)
        val b = section(1, PieceType.J, 1 to 3, 2 to 0)
        val c = section(2, PieceType.S, 2 to 4, 0 to 2)
        val all = listOf(a, b, c)
        for (s in all) assertFalse(GameOverCollapse.canFall(s, all))
        val steps = GameOverCollapse.dropSequence(all)
        assertEquals(1, steps.size)
        val merged = steps.single().sections.single()
        assertEquals(3, merged.mergedCount)
        assertEquals(6, merged.cells.size)
    }

    @Test fun aSectionRestingOnALockedPairIsNotPulledIn() {
        // Pair A+B lock each other in columns 1-2. C sits left of them and rests on A in
        // column 1, so it is further left than the pair but is not part of the ring.
        val a = section(0, PieceType.T, 1 to 3, 2 to 1)
        val b = section(1, PieceType.J, 2 to 2, 1 to 0)
        val c = section(2, PieceType.Z, 0 to 6, 1 to 6)
        val all = listOf(a, b, c)
        for (s in all) assertFalse(GameOverCollapse.canFall(s, all))
        assertEquals(setOf(0, 1), GameOverCollapse.lockedRing(all).map { it.id }.toSet())
        val steps = GameOverCollapse.dropSequence(all)
        assertEquals(2, steps.size)
        assertTrue(steps[0].merged)
        assertEquals(2, steps[0].sections.single().mergedCount)
        assertEquals(2, steps[1].sections.single().id)
        assertFalse(steps[1].merged)
    }

    @Test fun restsOnListsEverySectionStraightBelow() {
        val top = section(0, PieceType.T, 3 to 6)
        val near = section(1, PieceType.J, 3 to 4)
        val far = section(2, PieceType.S, 3 to 1)
        val side = section(3, PieceType.O, 7 to 0)
        val edges = GameOverCollapse.restsOn(listOf(top, near, far, side))
        assertEquals(setOf(1, 2), edges[0])
        assertEquals(setOf(2), edges[1])
        assertTrue(edges[2].isEmpty())
        assertTrue(edges[3].isEmpty())
    }

    @Test fun aRealBoardNeverDropsEverythingAtOnce() {
        // Interlocked T and J from a real stack, plus an unrelated I on the right.
        // T: (0,3) (0,2) (1,2). J: (0,1) (1,1) (2,1) (2,2) (2,3) (1,3).
        // The T sits on the J in column 0 and the J sits on the T in column 1.
        val b = board(
            cell(0, 3, PieceType.T), cell(0, 2, PieceType.T), cell(1, 2, PieceType.T),
            cell(0, 1, PieceType.J), cell(1, 1, PieceType.J), cell(2, 1, PieceType.J),
            cell(2, 2, PieceType.J), cell(2, 3, PieceType.J), cell(1, 3, PieceType.J),
            cell(9, 0, PieceType.I), cell(9, 1, PieceType.I),
        )
        assertEquals(3, GameOverCollapse.sections(b).size)
        val effect = GameOverCollapse.create(b)
        assertEquals(2, effect.drops.size)
        assertEquals(GameOverDropKind.FALL, effect.drops[0].kind)
        assertEquals(GameOverDropKind.MERGED, effect.drops[1].kind)
        val starts = effect.drops.map { it.startTime }
        assertEquals("every drop has its own start", starts.size, starts.distinct().size)
    }

    @Test fun mergedSectionsFlashJustBeforeTheyFall() {
        val a = section(0, PieceType.T, 0 to 3, 1 to 1)
        val b = section(1, PieceType.J, 1 to 2, 0 to 0)
        val effect = GameOverCollapse.plan(listOf(a, b))
        val drop = effect.drops.single()
        effect.elapsed = drop.startTime - GameOverTiming.MERGE_BEAT - 0.01
        assertEquals(0f, effect.mergeFlash(drop), 1e-6f)
        effect.elapsed = drop.startTime - GameOverTiming.MERGE_BEAT * 0.6
        assertTrue(effect.mergeFlash(drop) > 0.5f)
        effect.elapsed = drop.startTime + 0.01
        assertEquals(0f, effect.mergeFlash(drop), 1e-6f)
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
        assertTrue(effect.drops.none { it.kind == GameOverDropKind.MERGED })
        assertTrue(effect.drops.all { it.kind == GameOverDropKind.FALL })
        assertTrue("full visible board: ${effect.duration}", effect.duration <= GameOverTiming.MAX_TOTAL + 1e-9)
        assertTrue(effect.stagger < GameOverTiming.TARGET_STAGGER)
    }
}
