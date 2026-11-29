package com.oiuy.tetromino.game

import kotlin.math.min
import kotlin.math.sqrt

/** A 4-connected group of same-colour cells in the locked stack at game over. */
data class GameOverSection(
    val id: Int,
    val type: PieceType,
    val cells: List<Cell>,
) {
    val leftmost: Int get() = cells.minOf { it.x }
    val bottom: Int get() = cells.minOf { it.y }
    val top: Int get() = cells.maxOf { it.y }
}

enum class GameOverDropKind { FALL, FAILSAFE }

/** One section scheduled to leave the board, starting at [startTime] seconds. */
data class GameOverDrop(
    val section: GameOverSection,
    val startTime: Double,
    val kind: GameOverDropKind = GameOverDropKind.FALL,
)

/**
 * One step of the collapse: a normal single-section drop, or the failsafe
 * remainder that drops together because nothing could fall.
 */
data class GameOverStep(
    val sections: List<GameOverSection>,
    val failsafe: Boolean,
)

/**
 * Presentation-only game-over animation. The floor is gone; sections fall off the
 * bottom with gravity-like acceleration, one at a time from left to right, waiting
 * when another remaining section blocks the path under them.
 *
 * [elapsed] is advanced by [Game.tick] while the game is over and not frozen
 * (pause or background), and a tap can jump it to [duration].
 */
data class GameOverEffect(
    val sections: List<GameOverSection>,
    val drops: List<GameOverDrop>,
    val stagger: Double,
    val duration: Double,
    val accel: Double,
    val failsafeAt: Double? = null,
    var elapsed: Double = 0.0,
) {
    val finished: Boolean get() = elapsed >= duration - 1e-12

    fun hasStarted(drop: GameOverDrop): Boolean = elapsed >= drop.startTime - 1e-12

    fun timeFalling(drop: GameOverDrop): Double = (elapsed - drop.startTime).coerceAtLeast(0.0)

    /** Downward travel in cells after [drop] has started. */
    fun dropDistance(drop: GameOverDrop): Double {
        val t = timeFalling(drop)
        if (t <= 0.0) return 0.0
        return 0.5 * accel * t * t
    }

    /** Visual row of the bottom of [cell] (board coordinates, y-up). */
    fun visualY(cell: Cell, drop: GameOverDrop): Double = cell.y - dropDistance(drop)

    /**
     * 0 until the overlay starts fading in, 1 when the animation is finished
     * (or skipped). Buttons should wait until this is 1.
     */
    fun overlayAlpha(): Float {
        if (finished) return 1f
        val fade = GameOverTiming.OVERLAY_FADE.coerceAtMost(duration)
        if (fade <= 0.0) return 0f
        val start = (duration - fade).coerceAtLeast(0.0)
        if (elapsed <= start) return 0f
        return ((elapsed - start) / fade).coerceIn(0.0, 1.0).toFloat()
    }

    fun skip() { elapsed = duration }
}

object GameOverTiming {
    /** Brief beat after the floor opens, before the first section starts. */
    const val FLOOR_DELAY = 0.12
    /** Preferred delay between successive sections, in seconds (60–120 ms range). */
    const val TARGET_STAGGER = 0.08
    /** A full board should finish in at most this long, including the last fall. */
    const val MAX_TOTAL = 2.8
    /** Downward acceleration in cells per second squared. */
    const val ACCEL = 85.0
    /** A cell is treated as off-screen once its bottom edge reaches this row. */
    const val OFFSCREEN_Y = -10.0
    /** If nothing can fall, wait this long and then drop the rest together. */
    const val FAILSAFE_TIMEOUT = 0.35
    /** The game-over overlay fades in over this window at the end. */
    const val OVERLAY_FADE = 0.40

    /** Seconds for a cell whose bottom starts at row [startY] to reach [OFFSCREEN_Y]. */
    fun fallTime(startY: Int): Double {
        val distance = (startY - OFFSCREEN_Y).toDouble()
        if (distance <= 0.0) return 0.0
        return sqrt(2.0 * distance / ACCEL)
    }
}

/**
 * Builds the game-over collapse: 4-connected same-colour sections and the
 * left-to-right, blocking-aware drop schedule.
 *
 * The board stores only a colour ([PieceType]) per cell, not a locked-piece id,
 * so sections are same-colour 4-connected regions. Two touching pieces of the
 * same type therefore fall as one section.
 */
object GameOverCollapse {
    private val ORTHO = arrayOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)

    /**
     * 4-connected same-colour groups on [board], after optionally stamping
     * [extra] (the active piece on a block-out) on top.
     */
    fun sections(
        board: Array<Array<PieceType?>>,
        extra: List<Pair<Cell, PieceType>> = emptyList(),
    ): List<GameOverSection> {
        val grid = Array(board.size) { y -> board[y].copyOf() }
        for ((cell, type) in extra) {
            if (cell.y in grid.indices && cell.x in 0 until Game.WIDTH) {
                grid[cell.y][cell.x] = type
            }
        }
        val seen = Array(grid.size) { BooleanArray(Game.WIDTH) }
        val out = ArrayList<GameOverSection>()
        for (y in 0 until grid.size) for (x in 0 until Game.WIDTH) {
            val type = grid[y][x] ?: continue
            if (seen[y][x]) continue
            val cells = ArrayList<Cell>()
            val stack = ArrayDeque<Cell>()
            stack.add(Cell(x, y))
            seen[y][x] = true
            while (stack.isNotEmpty()) {
                val c = stack.removeLast()
                cells.add(c)
                for ((dx, dy) in ORTHO) {
                    val nx = c.x + dx
                    val ny = c.y + dy
                    if (ny in grid.indices && nx in 0 until Game.WIDTH &&
                        !seen[ny][nx] && grid[ny][nx] == type
                    ) {
                        seen[ny][nx] = true
                        stack.add(Cell(nx, ny))
                    }
                }
            }
            cells.sortWith(compareBy({ it.x }, { it.y }))
            out += GameOverSection(out.size, type, cells)
        }
        return out
    }

    /**
     * A section may fall when every cell's path straight down to the (gone) floor
     * is free of any *other* remaining section.
     */
    fun canFall(section: GameOverSection, remaining: Collection<GameOverSection>): Boolean {
        val mine = section.cells.toHashSet()
        val occupied = HashSet<Cell>(remaining.sumOf { it.cells.size })
        for (s in remaining) occupied.addAll(s.cells)
        for (c in section.cells) {
            for (y in 0 until c.y) {
                val below = Cell(c.x, y)
                if (below in occupied && below !in mine) return false
            }
        }
        return true
    }

    /** Leftmost remaining section that can fall; ties break bottom-first. */
    fun nextToFall(remaining: Collection<GameOverSection>): GameOverSection? =
        remaining.filter { canFall(it, remaining) }.minWithOrNull(dropOrder)

    private val dropOrder: Comparator<GameOverSection> =
        compareBy<GameOverSection> { it.leftmost }.thenBy { it.bottom }

    /**
     * The collapse order. Each normal step is a single section. If at some point
     * nothing can fall, the leftover is one failsafe step.
     */
    fun dropSequence(sections: List<GameOverSection>): List<GameOverStep> {
        val remaining = sections.toMutableList()
        val sequence = ArrayList<GameOverStep>()
        while (remaining.isNotEmpty()) {
            val next = nextToFall(remaining)
            if (next == null) {
                sequence += GameOverStep(remaining.toList(), failsafe = true)
                break
            }
            sequence += GameOverStep(listOf(next), failsafe = false)
            remaining.remove(next)
        }
        return sequence
    }

    fun create(
        board: Array<Array<PieceType?>>,
        extra: List<Pair<Cell, PieceType>> = emptyList(),
    ): GameOverEffect = plan(sections(board, extra))

    fun plan(sections: List<GameOverSection>): GameOverEffect {
        val sequence = dropSequence(sections)
        val failsafeIndex = sequence.indexOfFirst { it.failsafe }
        val maxFall = sections.maxOfOrNull { GameOverTiming.fallTime(it.top) } ?: 0.0
        val normalCount = if (failsafeIndex >= 0) failsafeIndex else sequence.size
        val laterBudget = if (failsafeIndex >= 0) {
            GameOverTiming.FAILSAFE_TIMEOUT + (
                sequence[failsafeIndex].sections.maxOfOrNull { GameOverTiming.fallTime(it.top) } ?: maxFall
            )
        } else {
            maxFall
        }
        val stagger = staggerFor(normalCount, laterBudget)

        val drops = ArrayList<GameOverDrop>()
        var t = GameOverTiming.FLOOR_DELAY
        var failsafeAt: Double? = null
        for (step in sequence) {
            if (step.failsafe) {
                t += GameOverTiming.FAILSAFE_TIMEOUT
                failsafeAt = t
                for (section in step.sections.sortedWith(dropOrder)) {
                    drops += GameOverDrop(section, t, GameOverDropKind.FAILSAFE)
                }
                break
            }
            drops += GameOverDrop(step.sections.single(), t, GameOverDropKind.FALL)
            t += stagger
        }
        val lastEnd = drops.maxOfOrNull { it.startTime + GameOverTiming.fallTime(it.section.top) }
            ?: GameOverTiming.FLOOR_DELAY
        val duration = lastEnd.coerceAtLeast(GameOverTiming.OVERLAY_FADE)
        return GameOverEffect(
            sections = sections,
            drops = drops,
            stagger = stagger,
            duration = duration,
            accel = GameOverTiming.ACCEL,
            failsafeAt = failsafeAt,
        )
    }

    private fun staggerFor(normalCount: Int, tailSeconds: Double): Double {
        if (normalCount <= 1) return 0.0
        val gaps = normalCount - 1
        val budget = (GameOverTiming.MAX_TOTAL - GameOverTiming.FLOOR_DELAY - tailSeconds)
            .coerceAtLeast(0.0)
        return min(GameOverTiming.TARGET_STAGGER, budget / gaps).coerceAtLeast(0.0)
    }
}
